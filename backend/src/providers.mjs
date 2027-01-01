import { resolveProvider, isProviderVoiceAvailable } from "./config.mjs";
import {
  buildSystemPrompt,
  extractFollowUps,
  normalizeMode,
  buildLessonGenerationPrompt,
  buildPracticeGenerationPrompt,
  buildEvaluationPrompt,
  buildSequentialExplainPrompt,
  buildSequentialQuestionsPrompt,
  buildCourseDiscoveryPrompt,
  buildCourseBlueprintPrompt,
  buildFullLessonPrompt,
} from "./prompts.mjs";

const ALLOWED_IMAGE_MIME = new Set(["image/jpeg", "image/png", "image/webp"]);

const CANDIDATE_MODEL_HINTS = [
  "gemini-helium",
  "gemini-4-hydrogen",
  "gemini-4-argon",
  "gemini-3.8-flash",
];

const NON_TEXT_KEYWORDS = [
  "embedding", "embed-", "imagen", "veo", "aqa", "tts", "audio",
  "lyria", "robotics", "computer-use", "whisper", "transcribe",
  "image-generation", "native-audio", "live",
];

let discoveredCache = {
  apiKeyPrefix: "",
  fastModel: "",
  strongModel: "",
  verifiedModels: [],
  availableModels: [],
  verifiedAtMs: 0,
};

function redactSecret(text, secret) {
  let out = String(text || "");
  if (secret && secret.length >= 6) out = out.replaceAll(secret, "[REDACTED]");
  return out
    .replace(/AIza[0-9A-Za-z_\-]{16,}/g, "[REDACTED_KEY]")
    .replace(/AQ\.[0-9A-Za-z_\-]{16,}/g, "[REDACTED_KEY]");
}

export function extractGeminiVisibleText(data) {
  const blockReason = data?.promptFeedback?.blockReason || null;
  const candidate = data?.candidates?.[0];
  const finishReason = candidate?.finishReason || "";
  const parts = Array.isArray(candidate?.content?.parts) ? candidate.content.parts : [];
  const text = parts
    .filter((p) => p && p.thought !== true)
    .map((p) => p.text || "")
    .join("")
    .trim();
  return { text, finishReason, blockReason };
}

export function normalizeGeminiModelId(raw) {
  const cleaned = String(raw || "").trim().replace(/^models\//, "");
  return /^[a-zA-Z0-9._-]{3,80}$/.test(cleaned) ? cleaned : "";
}

function versionBonus(lowerId) {
  const m = lowerId.match(/gemini-(\d+)(?:\.(\d+))?/);
  if (!m) return 0;
  return (Number.parseInt(m[1], 10) || 0) * 10 + (Number.parseInt(m[2] || "0", 10) || 0);
}

function penaltyForOldOrPreview(lowerId) {
  let p = 0;
  if (lowerId.includes("deprecated") || lowerId.includes("legacy")) p += 40;
  if (lowerId.includes("exp") || lowerId.includes("experimental")) p += 8;
  if (lowerId.includes("-001")) p += 4;
  if (lowerId.includes("tuning")) p += 30;
  if (lowerId.includes("gemini-1.0")) p += 35;
  return p;
}

export function filterAndRankGeminiModels(rawModels) {
  const available = [];
  for (const m of Array.isArray(rawModels) ? rawModels : []) {
    const id = normalizeGeminiModelId(m?.name);
    if (!id) continue;
    const methods = Array.isArray(m?.supportedGenerationMethods) ? m.supportedGenerationMethods : [];
    if (!methods.includes("generateContent")) continue;
    const lower = id.toLowerCase();
    const display = String(m?.displayName || id);
    const lowerDisplay = display.toLowerCase();
    if (NON_TEXT_KEYWORDS.some((kw) => lower.includes(kw) || lowerDisplay.includes(kw))) continue;
    if (!lower.startsWith("gemini") && !lower.startsWith("gemma")) continue;
    available.push({
      id,
      displayName: display,
      description: String(m?.description || ""),
      inputTokenLimit: Number(m?.inputTokenLimit) || 0,
      outputTokenLimit: Number(m?.outputTokenLimit) || 0,
      supportedMethods: methods,
      isCandidateHint: CANDIDATE_MODEL_HINTS.some((h) => lower === h || lower.startsWith(`${h}-`)),
    });
  }

  const scoreFast = (id) => {
    const l = id.toLowerCase();
    let base = 20;
    if (l === "gemini-3.8-flash") base = 220;
    else if (l === "gemini-helium") base = 215;
    else if (l === "gemini-4-hydrogen") base = 210;
    else if (l === "gemini-4-argon") base = 205;
    else if (l.includes("flash") && !l.includes("lite") && !l.includes("exp") && !l.includes("preview")) base = 95;
    else if (l.includes("flash") && !l.includes("lite")) base = 88;
    else if (l.includes("flash-lite")) base = 78;
    else if (l.includes("pro") && !l.includes("preview") && !l.includes("exp")) base = 70;
    else if (l.includes("pro")) base = 62;
    else if (l.startsWith("gemini-")) base = 50;
    return base + versionBonus(l) - penaltyForOldOrPreview(l);
  };

  const scoreStrong = (id) => {
    const l = id.toLowerCase();
    let base = 20;
    if (l === "gemini-4-argon") base = 225;
    else if (l === "gemini-helium") base = 220;
    else if (l === "gemini-4-hydrogen") base = 215;
    else if (l === "gemini-3.8-flash") base = 205;
    else if (l.includes("pro") && !l.includes("exp") && !l.includes("preview")) base = 96;
    else if (l.includes("pro")) base = 88;
    else if (l.includes("flash") && !l.includes("lite") && !l.includes("preview") && !l.includes("exp")) base = 80;
    else if (l.includes("flash")) base = 72;
    else if (l.startsWith("gemini-")) base = 50;
    return base + versionBonus(l) - penaltyForOldOrPreview(l);
  };

  const fastRanked = [...available].sort((a, b) => scoreFast(b.id) - scoreFast(a.id)).map((m) => m.id);
  const strongRanked = [...available].sort((a, b) => scoreStrong(b.id) - scoreStrong(a.id)).map((m) => m.id);
  return { available, fastRanked, strongRanked };
}

function mapGeminiError(status, rawBody, model, apiKey) {
  let msg = "";
  let apiStatus = "";
  try {
    const errObj = JSON.parse(rawBody)?.error;
    msg = errObj?.message || "";
    apiStatus = errObj?.status || "";
  } catch { /* ignore */ }
  const safe = redactSecret(msg.slice(0, 240), apiKey);
  const lower = safe.toLowerCase();
  if (status === 401 || (status === 400 && (lower.includes("api key") || lower.includes("api_key") || apiStatus === "UNAUTHENTICATED"))) {
    return Object.assign(new Error(safe ? `Authentication failed: ${safe}` : "Invalid Gemini API key."), { statusCode: 401, code: "INVALID_KEY" });
  }
  if (status === 403) {
    return Object.assign(new Error(safe ? `Permission denied (HTTP 403): ${safe}` : "Permission denied (HTTP 403). Enable Generative Language API."), { statusCode: 403, code: "PERMISSION_DENIED" });
  }
  if (status === 404 || (lower.includes("model") && lower.includes("not found"))) {
    return Object.assign(new Error(safe ? `Model "${model}" unavailable: ${safe}` : `Gemini model "${model}" is unavailable.`), { statusCode: 404, code: "MODEL_UNAVAILABLE" });
  }
  if (status === 429 || lower.includes("quota") || lower.includes("resource exhausted") || apiStatus === "RESOURCE_EXHAUSTED") {
    return Object.assign(new Error(safe ? `Gemini quota exceeded (HTTP 429): ${safe}` : "Gemini quota or rate limit exceeded (HTTP 429)."), { statusCode: 429, code: "QUOTA_EXCEEDED" });
  }
  return Object.assign(new Error(`Gemini upstream HTTP ${status}${safe ? `: ${safe}` : ""}`), { statusCode: status >= 500 ? 502 : status, code: "UPSTREAM_ERROR" });
}

function parseJsonLoose(raw) {
  const cleaned = String(raw || "").trim()
    .replace(/^```(?:json|JSON)?\s*/i, "")
    .replace(/\s*```$/i, "")
    .trim();
  if ((cleaned.startsWith("{") && cleaned.endsWith("}")) || (cleaned.startsWith("[") && cleaned.endsWith("]"))) {
    return JSON.parse(cleaned);
  }
  const fi = cleaned.indexOf("{");
  const li = cleaned.lastIndexOf("}");
  const fa = cleaned.indexOf("[");
  const la = cleaned.lastIndexOf("]");
  if (fa >= 0 && la > fa && (fi < 0 || fa < fi)) return JSON.parse(cleaned.slice(fa, la + 1));
  if (fi >= 0 && li > fi) return JSON.parse(cleaned.slice(fi, li + 1));
  return JSON.parse(cleaned);
}

function unconfiguredError() {
  const err = new Error(
    "Live AI provider is not configured on this server. Set AI_API_KEY in the backend environment (never in Android source code or APKs)."
  );
  err.statusCode = 503;
  err.code = "AI_UNCONFIGURED";
  return err;
}

export async function discoverGeminiModels(config, fetchImpl = fetch, forceRefresh = false) {
  if (!config.geminiApiKey) {
    return {
      ok: false,
      provider: "unconfigured",
      errorKind: "UNCONFIGURED",
      availableModels: [],
      verifiedModels: [],
      fastModel: "",
      strongModel: "",
      probeFailures: [],
      message: "Set AI_API_KEY in the backend environment to discover Gemini models.",
    };
  }
  const keyPrefix = config.geminiApiKey.slice(0, 8);
  if (!forceRefresh && discoveredCache.fastModel && discoveredCache.apiKeyPrefix === keyPrefix && Date.now() - discoveredCache.verifiedAtMs < 30 * 60_000) {
    return {
      ok: true,
      provider: "gemini",
      availableModels: discoveredCache.availableModels,
      verifiedModels: discoveredCache.verifiedModels,
      fastModel: discoveredCache.fastModel,
      strongModel: discoveredCache.strongModel,
      probeFailures: [],
      message: `Cached verified Gemini models. Fast: ${discoveredCache.fastModel} · Strong: ${discoveredCache.strongModel}`,
    };
  }

  let rawModels = [];
  let pageToken = "";
  let pages = 0;
  try {
    do {
      const sep = pageToken ? `?pageSize=100&pageToken=${encodeURIComponent(pageToken)}` : "?pageSize=100";
      const res = await fetchImpl(`${config.geminiBaseUrl}/models${sep}`, {
        method: "GET",
        headers: { "x-goog-api-key": config.geminiApiKey },
      });
      if (!res.ok) {
        const body = await res.text().catch(() => "");
        const err = mapGeminiError(res.status, body, "", config.geminiApiKey);
        return {
          ok: false,
          provider: "gemini",
          errorKind: err.code || "UPSTREAM_ERROR",
          availableModels: [],
          verifiedModels: [],
          fastModel: "",
          strongModel: "",
          probeFailures: [],
          message: err.message,
        };
      }
      const data = await res.json();
      rawModels = rawModels.concat(Array.isArray(data?.models) ? data.models : []);
      pageToken = String(data?.nextPageToken || "");
      pages += 1;
    } while (pageToken && pages < 4);
  } catch (err) {
    return {
      ok: false,
      provider: "gemini",
      errorKind: "NETWORK_ERROR",
      availableModels: [],
      verifiedModels: [],
      fastModel: "",
      strongModel: "",
      probeFailures: [],
      message: redactSecret(err?.message || "Network error listing Gemini models.", config.geminiApiKey),
    };
  }

  const { available, fastRanked, strongRanked } = filterAndRankGeminiModels(rawModels);
  if (available.length === 0) {
    return {
      ok: false,
      provider: "gemini",
      errorKind: "MODEL_UNAVAILABLE",
      availableModels: [],
      verifiedModels: [],
      fastModel: "",
      strongModel: "",
      probeFailures: [],
      message: "Gemini models.list returned zero generateContent-capable models for this API key.",
    };
  }

  const prefFast = normalizeGeminiModelId(config.geminiModel);
  const probeOrder = [];
  if (prefFast && available.some((m) => m.id === prefFast)) probeOrder.push(prefFast);
  for (const id of [...fastRanked.slice(0, 4), ...strongRanked.slice(0, 3)]) {
    if (!probeOrder.includes(id)) probeOrder.push(id);
  }

  const verified = [];
  const probeFailures = [];
  for (const candidate of probeOrder.slice(0, 6)) {
    if (verified.length >= 2) break;
    try {
      const url = `${config.geminiBaseUrl}/models/${encodeURIComponent(candidate)}:generateContent`;
      const res = await fetchImpl(url, {
        method: "POST",
        headers: { "Content-Type": "application/json", "x-goog-api-key": config.geminiApiKey },
        body: JSON.stringify({
          systemInstruction: { parts: [{ text: "Reply briefly with OK." }] },
          contents: [{ role: "user", parts: [{ text: "Ping" }] }],
          generationConfig: { temperature: 0, maxOutputTokens: 256 },
        }),
      });
      if (!res.ok) {
        const body = await res.text().catch(() => "");
        const err = mapGeminiError(res.status, body, candidate, config.geminiApiKey);
        probeFailures.push({ modelId: candidate, errorKind: err.code || "UPSTREAM_ERROR", message: err.message });
        if (err.code === "INVALID_KEY" || err.code === "PERMISSION_DENIED") {
          return {
            ok: false,
            provider: "gemini",
            errorKind: err.code,
            availableModels: available,
            verifiedModels: [],
            fastModel: "",
            strongModel: "",
            probeFailures,
            message: err.message,
          };
        }
        continue;
      }
      const data = await res.json();
      const { text, finishReason, blockReason } = extractGeminiVisibleText(data);
      if (text) {
        verified.push(candidate);
      } else {
        probeFailures.push({
          modelId: candidate,
          errorKind: "INVALID_RESPONSE",
          message: blockReason ? `Blocked (${blockReason})` : `Empty response (finishReason=${finishReason || "unknown"})`,
        });
      }
    } catch (err) {
      probeFailures.push({
        modelId: candidate,
        errorKind: "NETWORK_ERROR",
        message: redactSecret(err?.message || "Probe error", config.geminiApiKey),
      });
    }
  }

  if (verified.length === 0) {
    return {
      ok: false,
      provider: "gemini",
      errorKind: probeFailures[0]?.errorKind || "MODEL_UNAVAILABLE",
      availableModels: available,
      verifiedModels: [],
      fastModel: "",
      strongModel: "",
      probeFailures,
      message: `Listed ${available.length} model(s), but none passed live generation test. First error: ${probeFailures[0]?.message || "unknown"}`,
    };
  }

  const fastModel = fastRanked.find((id) => verified.includes(id)) || verified[0];
  const strongModel = strongRanked.find((id) => verified.includes(id)) || fastModel;
  discoveredCache = {
    apiKeyPrefix: keyPrefix,
    fastModel,
    strongModel,
    verifiedModels: verified,
    availableModels: available,
    verifiedAtMs: Date.now(),
  };

  return {
    ok: true,
    provider: "gemini",
    availableModels: available,
    verifiedModels: verified,
    fastModel,
    strongModel,
    probeFailures,
    message: `Verified ${verified.length} working model(s) from ${available.length} available. Fast: ${fastModel} · Strong: ${strongModel}`,
  };
}

async function resolveGeminiActiveModel(config, preferStrong, fetchImpl) {
  const override = preferStrong ? normalizeGeminiModelId(config.geminiStrongModel || config.geminiModel) : normalizeGeminiModelId(config.geminiModel);
  if (override) return override;
  const keyPrefix = config.geminiApiKey.slice(0, 8);
  if (discoveredCache.fastModel && discoveredCache.apiKeyPrefix === keyPrefix) {
    return preferStrong ? (discoveredCache.strongModel || discoveredCache.fastModel) : discoveredCache.fastModel;
  }
  const disc = await discoverGeminiModels(config, fetchImpl, false);
  if (!disc.ok || !disc.fastModel) {
    throw Object.assign(new Error(disc.message || "No verified Gemini model available."), {
      statusCode: disc.errorKind === "INVALID_KEY" ? 401 : disc.errorKind === "QUOTA_EXCEEDED" ? 429 : 502,
      code: disc.errorKind || "MODEL_UNAVAILABLE",
    });
  }
  return preferStrong ? (disc.strongModel || disc.fastModel) : disc.fastModel;
}

function buildMessages(systemPrompt, history, userText) {
  const trimmedHistory = Array.isArray(history) ? history.slice(-10) : [];
  return [
    { role: "system", content: systemPrompt },
    ...trimmedHistory.map((h) => ({
      role: h.role === "assistant" ? "assistant" : "user",
      content: String(h.content || "").slice(0, 2400),
    })),
    { role: "user", content: userText },
  ];
}

export async function generateCompletion(config, { systemPrompt, history = [], userText, imageBase64 = null, imageMimeType = null, temperature = 0.35, maxTokens = 2800, expectJson = false, preferStrong = false, signal, providerHint = "auto" }, fetchImpl = fetch) {
  const provider = resolveProvider(config, providerHint);
  if (provider === "unconfigured") throw unconfiguredError();
  const validImage = imageBase64 && ALLOWED_IMAGE_MIME.has(String(imageMimeType || "").toLowerCase()) ? { data: String(imageBase64), mimeType: String(imageMimeType).toLowerCase() } : null;

  if (provider === "openai") {
    const res = await fetchImpl(`${config.openaiBaseUrl}/chat/completions`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${config.openaiApiKey}` },
      body: JSON.stringify({ model: config.openaiModel, messages: buildMessages(systemPrompt, history, userText), temperature, max_tokens: maxTokens }),
      signal,
    });
    if (!res.ok) throw Object.assign(new Error(`OpenAI upstream HTTP ${res.status}`), { statusCode: res.status === 429 ? 429 : 502 });
    const data = await res.json();
    const text = data?.choices?.[0]?.message?.content?.trim();
    if (!text) throw new Error("Empty response from OpenAI-compatible upstream.");
    return { text, provider: "openai", model: config.openaiModel };
  }

  if (provider === "gemini") {
    const invoke = async (modelId) => {
      const userParts = [];
      if (validImage) {
        userParts.push({ inlineData: { mimeType: validImage.mimeType, data: validImage.data } });
      }
      userParts.push({ text: userText });
      const contents = [
        ...(Array.isArray(history) ? history.slice(-10) : []).map((h) => ({
          role: h.role === "assistant" ? "model" : "user",
          parts: [{ text: String(h.content || "").slice(0, 2400) }],
        })),
        { role: "user", parts: userParts },
      ];
      const genConfig = { temperature, maxOutputTokens: maxTokens };
      if (expectJson) genConfig.responseMimeType = "application/json";
      const url = `${config.geminiBaseUrl}/models/${encodeURIComponent(modelId)}:generateContent`;
      const res = await fetchImpl(url, {
        method: "POST",
        headers: { "Content-Type": "application/json", "x-goog-api-key": config.geminiApiKey },
        body: JSON.stringify({
          systemInstruction: { parts: [{ text: systemPrompt }] },
          contents,
          generationConfig: genConfig,
        }),
        signal,
      });
      if (!res.ok) {
        const errText = await res.text().catch(() => "");
        throw mapGeminiError(res.status, errText, modelId, config.geminiApiKey);
      }
      const data = await res.json();
      const { text, finishReason, blockReason } = extractGeminiVisibleText(data);
      if (!text) {
        const reason = blockReason ? `Blocked (${blockReason})` : finishReason ? `finishReason=${finishReason}` : "empty content";
        throw Object.assign(new Error(`Gemini returned empty text (${reason}).`), { statusCode: 502, code: "INVALID_RESPONSE" });
      }
      return { text, provider: "gemini", model: modelId };
    };

    const primaryModel = await resolveGeminiActiveModel(config, preferStrong, fetchImpl);
    try {
      return await invoke(primaryModel);
    } catch (err) {
      if (err?.code === "MODEL_UNAVAILABLE" && !config.geminiModel) {
        const rediscovered = await discoverGeminiModels(config, fetchImpl, true);
        if (rediscovered.ok && rediscovered.fastModel && rediscovered.fastModel !== primaryModel) {
          return await invoke(preferStrong ? (rediscovered.strongModel || rediscovered.fastModel) : rediscovered.fastModel);
        }
      }
      throw err;
    }
  }

  if (provider === "anthropic") {
    const messages = [
      ...(Array.isArray(history) ? history.slice(-10) : []).map((h) => ({
        role: h.role === "assistant" ? "assistant" : "user",
        content: String(h.content || "").slice(0, 2400),
      })),
      { role: "user", content: userText },
    ];
    const res = await fetchImpl("https://api.anthropic.com/v1/messages", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-api-key": config.anthropicApiKey, "anthropic-version": "2023-06-01" },
      body: JSON.stringify({ model: config.anthropicModel, max_tokens: maxTokens, temperature, system: systemPrompt, messages }),
      signal,
    });
    if (!res.ok) throw Object.assign(new Error(`Anthropic upstream HTTP ${res.status}`), { statusCode: res.status === 429 ? 429 : 502 });
    const data = await res.json();
    const text = data?.content?.map((c) => c.text || "").join("").trim();
    if (!text) throw new Error("Empty response from Anthropic upstream.");
    return { text, provider: "anthropic", model: config.anthropicModel };
  }

  if (provider === "ollama") {
    const res = await fetchImpl(`${config.ollamaBaseUrl}/api/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ model: config.ollamaModel, messages: buildMessages(systemPrompt, history, userText), stream: false }),
      signal,
    });
    if (!res.ok) throw Object.assign(new Error(`Ollama upstream HTTP ${res.status}`), { statusCode: 502 });
    const data = await res.json();
    const text = data?.message?.content?.trim();
    if (!text) throw new Error("Empty response from Ollama upstream.");
    return { text, provider: "ollama", model: config.ollamaModel };
  }

  throw unconfiguredError();
}

export async function generateTutorReply(config, req, fetchImpl = fetch, signal) {
  const mode = normalizeMode(req.mode);
  const systemPrompt = buildSystemPrompt({ ...req, mode });
  const raw = await generateCompletion(
    config,
    {
      systemPrompt,
      history: req.history,
      userText: req.message,
      imageBase64: req.imageBase64,
      imageMimeType: req.imageMimeType,
      temperature: req.eli5 ? 0.55 : mode === "university_professor" ? 0.3 : 0.4,
      maxTokens: 2400,
      preferStrong: Boolean(req.imageBase64) || mode === "university_professor",
      signal,
      providerHint: req.providerHint,
    },
    fetchImpl,
  );
  const { cleanText, followUps } = extractFollowUps(raw.text);
  return { reply: cleanText, provider: raw.provider, model: raw.model, mode, eli5: Boolean(req.eli5), suggestedNext: followUps };
}

export async function streamTutorReply(config, req, onDelta, signal, fetchImpl = fetch) {
  const provider = resolveProvider(config, req.providerHint);
  if (provider === "unconfigured") throw unconfiguredError();

  const mode = normalizeMode(req.mode);
  const systemPrompt = buildSystemPrompt({ ...req, mode });
  const temperature = req.eli5 ? 0.55 : mode === "university_professor" ? 0.3 : 0.4;
  let activeModel = provider === "gemini" ? await resolveGeminiActiveModel(config, false, fetchImpl) : "";

  let res;
  if (provider === "openai") {
    activeModel = config.openaiModel;
    res = await fetchImpl(`${config.openaiBaseUrl}/chat/completions`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${config.openaiApiKey}` },
      body: JSON.stringify({ model: activeModel, messages: buildMessages(systemPrompt, req.history, req.message), temperature, max_tokens: 2000, stream: true }),
      signal,
    });
  } else if (provider === "gemini") {
    const contents = [
      ...(Array.isArray(req.history) ? req.history.slice(-10) : []).map((h) => ({ role: h.role === "assistant" ? "model" : "user", parts: [{ text: String(h.content || "").slice(0, 2400) }] })),
      { role: "user", parts: [{ text: req.message }] },
    ];
    const url = `${config.geminiBaseUrl}/models/${encodeURIComponent(activeModel)}:streamGenerateContent?alt=sse`;
    res = await fetchImpl(url, {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": config.geminiApiKey },
      body: JSON.stringify({ systemInstruction: { parts: [{ text: systemPrompt }] }, contents, generationConfig: { temperature, maxOutputTokens: 2000 } }),
      signal,
    });
  } else if (provider === "anthropic") {
    activeModel = config.anthropicModel;
    const messages = [
      ...(Array.isArray(req.history) ? req.history.slice(-10) : []).map((h) => ({ role: h.role === "assistant" ? "assistant" : "user", content: String(h.content || "").slice(0, 2400) })),
      { role: "user", content: req.message },
    ];
    res = await fetchImpl("https://api.anthropic.com/v1/messages", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-api-key": config.anthropicApiKey, "anthropic-version": "2023-06-01" },
      body: JSON.stringify({ model: activeModel, max_tokens: 2000, temperature, system: systemPrompt, messages, stream: true }),
      signal,
    });
  } else if (provider === "ollama") {
    activeModel = config.ollamaModel;
    res = await fetchImpl(`${config.ollamaBaseUrl}/api/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ model: activeModel, messages: buildMessages(systemPrompt, req.history, req.message), stream: true }),
      signal,
    });
  }

  if (!res || !res.ok || !res.body) {
    const errText = res ? await res.text().catch(() => "") : "";
    if (provider === "gemini" && res) {
      throw mapGeminiError(res.status, errText, activeModel, config.geminiApiKey);
    }
    const status = res?.status === 429 ? 429 : 502;
    throw Object.assign(new Error(`${provider} streaming HTTP ${res?.status || 502}`), { statusCode: status });
  }

  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let fullText = "";

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    const lines = buffer.split(/\r?\n/);
    buffer = lines.pop() || "";

    for (const rawLine of lines) {
      const line = rawLine.trim();
      if (!line) continue;
      if (provider === "ollama") {
        try {
          const obj = JSON.parse(line);
          const chunk = obj?.message?.content || "";
          if (chunk) { fullText += chunk; onDelta(chunk); }
        } catch { /* partial chunk */ }
        continue;
      }
      if (!line.startsWith("data:")) continue;
      const dataStr = line.slice(5).trim();
      if (!dataStr || dataStr === "[DONE]") continue;
      try {
        const obj = JSON.parse(dataStr);
        let chunk = "";
        if (provider === "openai") chunk = obj?.choices?.[0]?.delta?.content || "";
        else if (provider === "gemini") chunk = extractGeminiVisibleText(obj).text;
        else if (provider === "anthropic") chunk = obj?.type === "content_block_delta" ? (obj?.delta?.text || "") : "";
        if (chunk) { fullText += chunk; onDelta(chunk); }
      } catch { /* ignore heartbeat */ }
    }
  }

  const { cleanText, followUps } = extractFollowUps(fullText);
  return { reply: cleanText, provider, model: activeModel, mode, eli5: Boolean(req.eli5), suggestedNext: followUps };
}

export async function discoverCourses(config, req, fetchImpl = fetch) {
  const raw = await generateCompletion(
    config,
    {
      systemPrompt: "You are NEXORA's AI curriculum discovery engine. Output strict valid JSON array only. Do not use preset demo catalogs.",
      userText: buildCourseDiscoveryPrompt(req),
      temperature: 0.45,
      maxTokens: 2000,
      expectJson: true,
    },
    fetchImpl,
  );
  return { suggestions: parseJsonLoose(raw.text), provider: raw.provider, model: raw.model };
}

export async function generateCourseBlueprint(config, req, fetchImpl = fetch) {
  const raw = await generateCompletion(
    config,
    {
      systemPrompt: "You are NEXORA's senior curriculum architect. Design complete accurate structured courses. Output strict valid JSON object only.",
      userText: buildCourseBlueprintPrompt(req),
      temperature: 0.35,
      maxTokens: 4200,
      expectJson: true,
      preferStrong: true,
    },
    fetchImpl,
  );
  return { course: parseJsonLoose(raw.text), provider: raw.provider, model: raw.model };
}

export async function generateFullLessonContent(config, req, fetchImpl = fetch) {
  const raw = await generateCompletion(
    config,
    {
      systemPrompt: "You are NEXORA's AI teacher. Output strict valid JSON object only containing sections, practice, and 4-type questions.",
      userText: buildFullLessonPrompt(req),
      temperature: 0.35,
      maxTokens: 4500,
      expectJson: true,
    },
    fetchImpl,
  );
  return { lessonContent: parseJsonLoose(raw.text), provider: raw.provider, model: raw.model };
}

export async function generateStructuredLesson(config, req, fetchImpl = fetch) {
  const raw = await generateCompletion(
    config,
    {
      systemPrompt: "You are a senior university curriculum designer. Output strict valid JSON only.",
      userText: buildLessonGenerationPrompt(req),
      temperature: 0.3,
      maxTokens: 3200,
      expectJson: true,
    },
    fetchImpl,
  );
  return { lesson: parseJsonLoose(raw.text), provider: raw.provider, model: raw.model };
}

export async function generateAdaptivePractice(config, req, fetchImpl = fetch) {
  const raw = await generateCompletion(
    config,
    {
      systemPrompt: "You are an expert assessment author. Output strict valid JSON array only.",
      userText: buildPracticeGenerationPrompt(req),
      temperature: 0.4,
      maxTokens: 2600,
      expectJson: true,
    },
    fetchImpl,
  );
  return { items: parseJsonLoose(raw.text), provider: raw.provider, model: raw.model };
}

export async function evaluateOpenAnswer(config, req, fetchImpl = fetch) {
  const raw = await generateCompletion(
    config,
    {
      systemPrompt: "You are a fair, rigorous academic grader. Output strict valid JSON only.",
      userText: buildEvaluationPrompt(req),
      temperature: 0.15,
      maxTokens: 800,
      expectJson: true,
    },
    fetchImpl,
  );
  return { evaluation: parseJsonLoose(raw.text), provider: raw.provider, model: raw.model };
}

export async function generateSequentialExplain(config, req, fetchImpl = fetch) {
  const raw = await generateCompletion(
    config,
    {
      systemPrompt: "You are NEXORA, a calm structured personal AI tutor. Output strict valid JSON array only.",
      userText: buildSequentialExplainPrompt(req),
      temperature: 0.3,
      maxTokens: 2800,
      expectJson: true,
    },
    fetchImpl,
  );
  return { sections: parseJsonLoose(raw.text), provider: raw.provider, model: raw.model };
}

export async function generateSequentialQuestions(config, req, fetchImpl = fetch) {
  const raw = await generateCompletion(
    config,
    {
      systemPrompt: "You are NEXORA's assessment author. Output strict valid JSON array only covering MCQ, MULTI_SELECT, TRUE_FALSE, and SHORT_ANSWER.",
      userText: buildSequentialQuestionsPrompt(req),
      temperature: 0.35,
      maxTokens: 3000,
      expectJson: true,
    },
    fetchImpl,
  );
  return { items: parseJsonLoose(raw.text), provider: raw.provider, model: raw.model };
}

export async function testProviderConnection(config, fetchImpl = fetch) {
  const provider = resolveProvider(config);
  if (provider === "unconfigured") {
    return { ok: false, provider: "unconfigured", model: "", errorKind: "UNCONFIGURED", message: "No AI_API_KEY configured on the server." };
  }
  if (provider === "gemini") {
    const disc = await discoverGeminiModels(config, fetchImpl, true);
    return {
      ok: disc.ok,
      provider: "gemini",
      model: disc.fastModel,
      strongModel: disc.strongModel,
      verifiedModels: disc.verifiedModels,
      errorKind: disc.errorKind || null,
      message: disc.message,
    };
  }
  try {
    const raw = await generateCompletion(
      config,
      { systemPrompt: "Reply strictly with OK.", userText: "Ping", temperature: 0, maxTokens: 256 },
      fetchImpl,
    );
    return { ok: true, provider: raw.provider, model: raw.model, message: `Connected to ${raw.provider} (${raw.model}).` };
  } catch (err) {
    return { ok: false, provider, model: "", errorKind: err?.code || "UPSTREAM_ERROR", message: err?.message || "Connection test failed." };
  }
}

export async function synthesizeSpeech(config, { text, speed = 1.0, voice }, fetchImpl = fetch) {
  if (!isProviderVoiceAvailable(config)) {
    throw Object.assign(new Error("Provider TTS not configured. Use Android TextToSpeech fallback."), { statusCode: 501 });
  }
  const res = await fetchImpl(`${config.openaiBaseUrl}/audio/speech`, {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${config.openaiApiKey}` },
    body: JSON.stringify({
      model: config.ttsModel,
      voice: voice || config.ttsVoice,
      input: String(text || "").slice(0, 3500),
      speed: Math.min(2.0, Math.max(0.5, Number(speed) || 1.0)),
      response_format: "mp3",
    }),
  });
  if (!res.ok) throw Object.assign(new Error(`Provider TTS HTTP ${res.status}`), { statusCode: 502 });
  return Buffer.from(await res.arrayBuffer());
}
