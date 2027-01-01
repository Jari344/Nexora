import http from "node:http";
import crypto from "node:crypto";
import { loadDotEnv, loadConfig, resolveProvider, isProviderVoiceAvailable } from "./config.mjs";
import { SlidingWindowLimiter } from "./rateLimit.mjs";
import { TEACHING_MODES } from "./prompts.mjs";
import {
  generateTutorReply,
  streamTutorReply,
  generateStructuredLesson,
  generateAdaptivePractice,
  evaluateOpenAnswer,
  generateSequentialExplain,
  generateSequentialQuestions,
  discoverGeminiModels,
  discoverCourses,
  generateCourseBlueprint,
  generateFullLessonContent,
  testProviderConnection,
  synthesizeSpeech,
} from "./providers.mjs";
import { runCodeTests } from "./codeRunner.mjs";
import { NexoraStore } from "./storage.mjs";

const COMMUNITY_ROOMS = [
  { id: "ai-ml", title: "AI & Machine Learning", description: "Transformers, RAG, evaluation, and model intuition." },
  { id: "programming", title: "Programming & DSA", description: "Python, Kotlin, JavaScript, C++, and clean code." },
  { id: "math-science", title: "Math & Physics", description: "Calculus, linear algebra, mechanics, and proofs." },
  { id: "law-business", title: "Law, Finance & Strategy", description: "IRAC analysis, unit economics, and compliance." },
  { id: "cybersecurity", title: "Cybersecurity", description: "Defensive engineering, threat modeling, and crypto." },
];

const UNSAFE_PATTERNS = [
  /\b(doxx|swat|kill yourself|send me your password|credit card number)\b/i,
];

function isValidInstallationId(id) {
  return /^[a-zA-Z0-9_-]{12,80}$/.test(String(id || ""));
}

function readJson(req, maxBytes) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      size += chunk.length;
      if (size > maxBytes) {
        reject(Object.assign(new Error("Payload too large"), { statusCode: 413 }));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      try {
        const text = Buffer.concat(chunks).toString("utf8");
        resolve(text ? JSON.parse(text) : {});
      } catch {
        reject(Object.assign(new Error("Invalid JSON body"), { statusCode: 400 }));
      }
    });
    req.on("error", reject);
  });
}

function sendJson(res, status, data, corsOrigin) {
  const payload = JSON.stringify(data);
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Content-Length": Buffer.byteLength(payload),
    "X-Content-Type-Options": "nosniff",
    "Cache-Control": "no-store",
    "Access-Control-Allow-Origin": corsOrigin,
    "Access-Control-Allow-Methods": "GET,POST,OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type,X-Installation-Id,X-Nexora-Token",
  });
  res.end(payload);
}

function writeSse(res, event, data) {
  if (res.writableEnded || res.destroyed) return;
  res.write(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`);
}

function logEvent(event, meta = {}) {
  if (process.env.NEXORA_QUIET_LOGS === "true") return;
  console.log(JSON.stringify({ ts: new Date().toISOString(), event, ...meta }));
}

export function createNexoraServer(config = loadConfig(), deps = {}) {
  const limiter = new SlidingWindowLimiter(config.rateLimitMax, config.rateLimitWindowMs);
  const store = deps.store || new NexoraStore();
  const cache = new Map();
  const tutorImpl = deps.generateTutorReply || generateTutorReply;
  const streamImpl = deps.streamTutorReply || streamTutorReply;
  const lessonImpl = deps.generateStructuredLesson || generateStructuredLesson;
  const practiceImpl = deps.generateAdaptivePractice || generateAdaptivePractice;
  const evalImpl = deps.evaluateOpenAnswer || evaluateOpenAnswer;
  const explainImpl = deps.generateSequentialExplain || generateSequentialExplain;
  const questionsImpl = deps.generateSequentialQuestions || generateSequentialQuestions;
  const discoverModelsImpl = deps.discoverGeminiModels || discoverGeminiModels;
  const discoverCoursesImpl = deps.discoverCourses || discoverCourses;
  const courseBlueprintImpl = deps.generateCourseBlueprint || generateCourseBlueprint;
  const fullLessonImpl = deps.generateFullLessonContent || generateFullLessonContent;
  const testImpl = deps.testProviderConnection || testProviderConnection;
  const codeImpl = deps.runCodeTests || runCodeTests;

  return http.createServer(async (req, res) => {
    const startMs = Date.now();
    const url = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
    if (req.method === "OPTIONS") {
      sendJson(res, 204, {}, config.corsOrigin);
      return;
    }

    const clientIp = String(req.headers["x-forwarded-for"] || req.socket.remoteAddress || "local").split(",")[0].trim();

    if (req.method === "GET" && url.pathname === "/api/health") {
      const activeProvider = resolveProvider(config);
      sendJson(res, 200, {
        status: "ok",
        version: "2.0.0",
        provider: activeProvider,
        liveAiEnabled: activeProvider !== "unconfigured",
        streamingEnabled: activeProvider !== "unconfigured",
        authRequired: Boolean(config.appToken),
        voiceEnabled: isProviderVoiceAvailable(config),
        codeRunnerEnabled: config.enableCodeRunner,
        supportedRuntimes: ["python"],
        syncEnabled: true,
        communityEnabled: true,
        modes: TEACHING_MODES,
      }, config.corsOrigin);
      return;
    }

    // Authenticate protected API requests when NEXORA_APP_TOKEN is configured.
    if (config.appToken && url.pathname.startsWith("/api/")) {
      const provided = String(req.headers["x-nexora-token"] || "");
      const expectedBuf = Buffer.from(config.appToken);
      const providedBuf = Buffer.from(provided);
      const valid = expectedBuf.length === providedBuf.length && crypto.timingSafeEqual(expectedBuf, providedBuf);
      if (!valid) {
        sendJson(res, 401, { error: "Missing or invalid X-Nexora-Token header.", code: "UNAUTHORIZED" }, config.corsOrigin);
        return;
      }
    }

    if (req.method === "GET" && url.pathname === "/api/models") {
      sendJson(res, 200, {
        activeProvider: resolveProvider(config),
        models: [
          { provider: "gemini", model: config.geminiModel, configured: Boolean(config.geminiApiKey) },
          { provider: "openai", model: config.openaiModel, configured: Boolean(config.openaiApiKey) },
          { provider: "anthropic", model: config.anthropicModel, configured: Boolean(config.anthropicApiKey) },
          { provider: "ollama", model: config.ollamaModel, configured: Boolean(config.ollamaBaseUrl) },
        ],
      }, config.corsOrigin);
      return;
    }

    if (req.method === "GET" && url.pathname === "/api/usage") {
      sendJson(res, 200, store.getUsage(), config.corsOrigin);
      return;
    }

    if (req.method === "GET" && url.pathname === "/api/community/rooms") {
      sendJson(res, 200, { rooms: COMMUNITY_ROOMS }, config.corsOrigin);
      return;
    }

    const rl = limiter.check(clientIp);
    if (!rl.allowed) {
      res.setHeader("Retry-After", String(rl.retryAfterSec));
      sendJson(res, 429, { error: "Rate limit exceeded. Please wait before retrying." }, config.corsOrigin);
      return;
    }

    try {
      if (req.method === "POST" && url.pathname === "/api/tutor/chat") {
        const body = await readJson(req, config.maxBodyBytes);
        const message = String(body.message || "").trim();
        if (!message || message.length > 3500) {
          sendJson(res, 400, { error: "message must be 1–3500 characters." }, config.corsOrigin);
          return;
        }
        const key = crypto.createHash("sha256").update(JSON.stringify({ m: message.toLowerCase(), mode: body.mode, eli5: Boolean(body.eli5), doc: body.documentContext?.title || "", img: Boolean(body.imageBase64), h: (body.history || []).length })).digest("hex");
        if (!body.bypassCache && !body.imageBase64 && (!body.history || body.history.length === 0) && cache.has(key)) {
          sendJson(res, 200, { ...cache.get(key), cached: true }, config.corsOrigin);
          return;
        }
        const ac = new AbortController();
        res.on("close", () => { if (!res.writableEnded) ac.abort(); });
        const reply = await tutorImpl(config, { ...body, message }, undefined, ac.signal);
        if (!body.imageBase64 && (!body.history || body.history.length === 0)) {
          cache.set(key, reply);
          if (cache.size > config.cacheMaxEntries) cache.delete(cache.keys().next().value);
        }
        store.recordUsage({ mode: reply.mode, provider: reply.provider, charsIn: message.length, charsOut: reply.reply.length });
        logEvent("tutor_chat", { mode: reply.mode, provider: reply.provider, ms: Date.now() - startMs });
        sendJson(res, 200, reply, config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/tutor/stream") {
        const body = await readJson(req, config.maxBodyBytes);
        const message = String(body.message || "").trim();
        if (!message || message.length > 3500) {
          sendJson(res, 400, { error: "message must be 1–3500 characters." }, config.corsOrigin);
          return;
        }
        const ac = new AbortController();
        req.on("close", () => { if (!res.writableEnded) ac.abort(); });
        res.writeHead(200, {
          "Content-Type": "text/event-stream; charset=utf-8",
          "Cache-Control": "no-cache, no-transform",
          Connection: "keep-alive",
          "X-Accel-Buffering": "no",
          "Access-Control-Allow-Origin": config.corsOrigin,
        });
        writeSse(res, "meta", { provider: resolveProvider(config, body.providerHint), mode: body.mode || "learning_tutor" });
        try {
          const finalObj = await streamImpl(config, { ...body, message }, (delta) => writeSse(res, "delta", { text: delta }), ac.signal);
          store.recordUsage({ mode: finalObj.mode, provider: finalObj.provider, charsIn: message.length, charsOut: (finalObj.reply || "").length });
          writeSse(res, "done", finalObj);
        } catch (err) {
          if (err?.name !== "AbortError") {
            writeSse(res, "error", { error: err?.message || "Streaming error", code: err?.code || "STREAM_ERROR", statusCode: err?.statusCode || 502 });
          }
        } finally {
          if (!res.writableEnded) res.end();
        }
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/documents/analyze") {
        const body = await readJson(req, config.maxBodyBytes);
        const docText = String(body.text || "").trim();
        const question = String(body.question || "Summarize this document, extract key concepts, and list 2 quiz questions with answers separated from source quotes.").trim();
        if (!docText) {
          sendJson(res, 400, { error: "Document text is required." }, config.corsOrigin);
          return;
        }
        const reply = await tutorImpl(config, {
          message: question,
          mode: "document",
          action: "ask",
          documentContext: { title: String(body.title || "Uploaded Document"), text: docText },
          providerHint: body.providerHint,
        });
        store.recordUsage({ mode: "document", provider: reply.provider, charsIn: docText.length, charsOut: reply.reply.length });
        sendJson(res, 200, { analysis: reply.reply, provider: reply.provider, followUps: reply.suggestedNext }, config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/sync/push") {
        const body = await readJson(req, config.maxBodyBytes);
        const id = String(body.installationId || req.headers["x-installation-id"] || "");
        if (!isValidInstallationId(id)) {
          sendJson(res, 400, { error: "Valid anonymous installationId (12–80 chars) is required." }, config.corsOrigin);
          return;
        }
        const saved = store.saveSyncSnapshot(id, body.snapshot || {});
        sendJson(res, 200, { ok: true, updatedAtMs: saved.updatedAtMs }, config.corsOrigin);
        return;
      }

      if (req.method === "GET" && url.pathname === "/api/sync/pull") {
        const id = String(url.searchParams.get("installationId") || req.headers["x-installation-id"] || "");
        if (!isValidInstallationId(id)) {
          sendJson(res, 400, { error: "Valid installationId required." }, config.corsOrigin);
          return;
        }
        sendJson(res, 200, { snapshot: store.getSyncSnapshot(id) }, config.corsOrigin);
        return;
      }

      if (req.method === "GET" && url.pathname === "/api/community/posts") {
        const roomId = url.searchParams.get("roomId") || "all";
        sendJson(res, 200, { posts: store.listCommunityPosts(roomId) }, config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/community/posts") {
        const body = await readJson(req, config.maxBodyBytes);
        const content = String(body.content || "").trim();
        const title = String(body.title || "").trim();
        if (!title || !content || content.length > 1500) {
          sendJson(res, 400, { error: "Title and content (<= 1500 chars) required." }, config.corsOrigin);
          return;
        }
        if (UNSAFE_PATTERNS.some((re) => re.test(`${title} ${content}`))) {
          sendJson(res, 400, { error: "Post blocked by community safety filter." }, config.corsOrigin);
          return;
        }
        const post = store.addCommunityPost({
          id: `post_${crypto.randomUUID().slice(0, 8)}`,
          roomId: String(body.roomId || "ai-ml"),
          authorName: String(body.authorName || "Learner").slice(0, 32),
          title: title.slice(0, 120),
          content,
          createdAtMs: Date.now(),
          reportCount: 0,
          hidden: false,
        });
        sendJson(res, 201, { post }, config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/community/report") {
        const body = await readJson(req, config.maxBodyBytes);
        if (!body.postId) {
          sendJson(res, 400, { error: "postId is required." }, config.corsOrigin);
          return;
        }
        store.addReport({ postId: String(body.postId), reason: String(body.reason || "inappropriate").slice(0, 200), atMs: Date.now() });
        sendJson(res, 200, { ok: true }, config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/gemini/test") {
        const result = await testImpl(config);
        sendJson(res, 200, result, config.corsOrigin);
        return;
      }

      if ((req.method === "GET" || req.method === "POST") && url.pathname === "/api/gemini/discover") {
        const force = req.method === "POST" || url.searchParams.get("refresh") === "true";
        const result = await discoverModelsImpl(config, undefined, force);
        sendJson(res, 200, result, config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/courses/discover") {
        const body = await readJson(req, config.maxBodyBytes);
        const query = String(body.query || "").trim();
        if (!query || query.length > 200) {
          sendJson(res, 400, { error: "query must be 1–200 characters." }, config.corsOrigin);
          return;
        }
        sendJson(res, 200, await discoverCoursesImpl(config, { ...body, query }), config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/courses/generate") {
        const body = await readJson(req, config.maxBodyBytes);
        const topic = String(body.topic || "").trim();
        if (!topic || topic.length > 200) {
          sendJson(res, 400, { error: "topic must be 1–200 characters." }, config.corsOrigin);
          return;
        }
        sendJson(res, 200, await courseBlueprintImpl(config, { ...body, topic }), config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/courses/lesson/generate") {
        const body = await readJson(req, config.maxBodyBytes);
        if (!String(body.lessonTitle || "").trim()) {
          sendJson(res, 400, { error: "lessonTitle is required." }, config.corsOrigin);
          return;
        }
        sendJson(res, 200, await fullLessonImpl(config, body), config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/lesson/explain") {
        const body = await readJson(req, config.maxBodyBytes);
        if (!String(body.lessonTitle || "").trim()) {
          sendJson(res, 400, { error: "lessonTitle is required." }, config.corsOrigin);
          return;
        }
        sendJson(res, 200, await explainImpl(config, body), config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/lesson/questions") {
        const body = await readJson(req, config.maxBodyBytes);
        if (!String(body.lessonTitle || "").trim()) {
          sendJson(res, 400, { error: "lessonTitle is required." }, config.corsOrigin);
          return;
        }
        sendJson(res, 200, await questionsImpl(config, body), config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/lesson/generate") {
        const body = await readJson(req, config.maxBodyBytes);
        if (!String(body.topic || "").trim()) {
          sendJson(res, 400, { error: "topic is required." }, config.corsOrigin);
          return;
        }
        sendJson(res, 200, await lessonImpl(config, body), config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/practice/generate") {
        sendJson(res, 200, await practiceImpl(config, await readJson(req, config.maxBodyBytes)), config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/practice/evaluate") {
        const body = await readJson(req, config.maxBodyBytes);
        if (!String(body.userAnswer || "").trim()) {
          sendJson(res, 400, { error: "userAnswer is required." }, config.corsOrigin);
          return;
        }
        sendJson(res, 200, await evalImpl(config, body), config.corsOrigin);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/voice/speak") {
        const audio = await synthesizeSpeech(config, await readJson(req, config.maxBodyBytes));
        res.writeHead(200, {
          "Content-Type": "audio/mpeg",
          "Content-Length": audio.length,
          "Cache-Control": "no-store",
          "Access-Control-Allow-Origin": config.corsOrigin,
        });
        res.end(audio);
        return;
      }

      if (req.method === "POST" && url.pathname === "/api/code/run") {
        if (!config.enableCodeRunner) {
          sendJson(res, 403, { error: "Code runner is disabled on this server." }, config.corsOrigin);
          return;
        }
        sendJson(res, 200, await codeImpl(await readJson(req, config.maxBodyBytes), config.codeRunnerTimeoutMs), config.corsOrigin);
        return;
      }

      sendJson(res, 404, { error: "Route not found." }, config.corsOrigin);
    } catch (err) {
      const code = err?.statusCode || 502;
      logEvent("api_error", { path: url.pathname, code, msg: err?.message });
      sendJson(res, code, { error: err?.message || "Internal server error.", code: err?.code || "ERROR" }, config.corsOrigin);
    }
  });
}

if (import.meta.url === `file://${process.argv[1]}`) {
  loadDotEnv();
  const config = loadConfig();
  const server = createNexoraServer(config);
  server.listen(config.port, config.host, () => {
    console.log(`NEXORA 2.0 backend listening on http://${config.host}:${config.port} (provider=${resolveProvider(config)})`);
  });
}
