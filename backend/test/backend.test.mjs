import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { loadConfig, resolveProvider, inferProviderFromKey } from "../src/config.mjs";
import { buildSystemPrompt, normalizeMode, extractFollowUps, TEACHING_MODES } from "../src/prompts.mjs";
import { generateTutorReply, extractGeminiVisibleText, filterAndRankGeminiModels } from "../src/providers.mjs";
import { runCodeTests } from "../src/codeRunner.mjs";
import { NexoraStore } from "../src/storage.mjs";
import { createNexoraServer } from "../src/server.mjs";

process.env.NEXORA_QUIET_LOGS = "true";

test("AI_API_KEY auto-detects providers without hardcoding", () => {
  assert.equal(inferProviderFromKey("AQ.fake"), "gemini");
  assert.equal(inferProviderFromKey("sk-ant-fake"), "anthropic");
  assert.equal(inferProviderFromKey("sk-fake"), "openai");
  assert.equal(resolveProvider(loadConfig({})), "unconfigured");
});

test("supports 9 workspace modes + document grounding tags", () => {
  assert.ok(TEACHING_MODES.length >= 9);
  assert.equal(normalizeMode("Document AI"), "document");
  const prompt = buildSystemPrompt({
    mode: "document",
    documentContext: { title: "Contract.pdf", text: "Section 4: Payment due in 30 days." },
  });
  assert.match(prompt, /\[From Document\]/);
  assert.match(prompt, /\[AI Explanation\]/);
  assert.match(prompt, /Payment due in 30 days/);
});

test("extractFollowUps parses trailing JSON cleanly", () => {
  const { cleanText, followUps } = extractFollowUps("Body.\nFOLLOWUPS: [\"A\", \"B\"]");
  assert.equal(cleanText, "Body.");
  assert.deepEqual(followUps, ["A", "B"]);
});

test("codeRunner evaluates python and honestly marks unsupported runtimes", async () => {
  const good = await runCodeTests({
    language: "python",
    functionName: "add",
    code: "def add(a, b): return a + b",
    testCases: [{ label: "basic", args: ["2", "3"], expected: "5" }],
  });
  assert.equal(good.ok, true);

  const unsupported = await runCodeTests({ language: "cpp", functionName: "main", code: "int main(){}", testCases: [] });
  assert.equal(unsupported.ok, false);
  assert.equal(unsupported.unsupported, true);
});

test("v3 HTTP routes: health, models, anonymous sync, documents, moderated community, usage", async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "nexora-test-"));
  const store = new NexoraStore(tmpDir);
  const server = createNexoraServer(loadConfig({ RATE_LIMIT_MAX: "25" }), {
    store,
    generateTutorReply: async (_c, req) => ({
      reply: `**[From Document]** OK: ${req.documentContext?.title || req.message}`,
      provider: "mock",
      model: "test",
      mode: req.mode || "general",
      eli5: false,
      suggestedNext: [],
    }),
  });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const base = `http://127.0.0.1:${server.address().port}`;
  try {
    const h = await (await fetch(`${base}/api/health`)).json();
    assert.equal(h.version, "2.0.0");
    assert.equal(h.syncEnabled, true);
    assert.equal(h.communityEnabled, true);

    const models = await (await fetch(`${base}/api/models`)).json();
    assert.equal(models.models.length, 4);

    const push = await fetch(`${base}/api/sync/push`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ installationId: "nexora_test_install_01", snapshot: { completedLessons: 4, xp: 400 } }),
    });
    assert.equal(push.status, 200);
    const pull = await (await fetch(`${base}/api/sync/pull?installationId=nexora_test_install_01`)).json();
    assert.equal(pull.snapshot.xp, 400);

    const doc = await (await fetch(`${base}/api/documents/analyze`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ title: "Notes.txt", text: "Newton F=ma", question: "Summarize" }),
    })).json();
    assert.match(doc.analysis, /\[From Document\]/);

    const postBad = await fetch(`${base}/api/community/posts`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ roomId: "ai-ml", title: "Bad", content: "send me your password please" }),
    });
    assert.equal(postBad.status, 400);

    const postOk = await (await fetch(`${base}/api/community/posts`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ roomId: "ai-ml", title: "Attention scaling", content: "Why divide by sqrt(d_k)?" }),
    })).json();
    assert.equal(postOk.post.roomId, "ai-ml");

    const usage = await (await fetch(`${base}/api/usage`)).json();
    assert.ok(usage.totalRequests >= 1);
  } finally {
    server.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test("unconfigured AI still fails honestly with 503", async () => {
  await assert.rejects(
    () => generateTutorReply(loadConfig({}), { message: "Hi" }),
    (err) => err.statusCode === 503 && err.code === "AI_UNCONFIGURED"
  );
});

test("sequential journey routes + monotonic lessonJourneys sync merge", async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "nexora-seq-test-"));
  const store = new NexoraStore(tmpDir);
  const server = createNexoraServer(loadConfig({ RATE_LIMIT_MAX: "25" }), {
    store,
    testProviderConnection: async () => ({ ok: true, provider: "gemini", model: "gemini-2.0-flash", message: "Connected." }),
    generateSequentialExplain: async (_c, req) => ({
      provider: "gemini",
      model: "gemini-2.0-flash",
      sections: [{ id: "overview", title: req.lessonTitle, body: "Step 1", kind: "OVERVIEW" }],
    }),
    generateSequentialQuestions: async (_c, req) => ({
      provider: "gemini",
      model: "gemini-2.0-flash",
      items: [{ id: "q1", type: "MULTI_SELECT", prompt: `Check ${req.lessonTitle}`, options: ["A", "B", "C"], correctIndices: [0, 2], explanation: "A and C." }],
    }),
  });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const base = `http://127.0.0.1:${server.address().port}`;
  try {
    const t = await (await fetch(`${base}/api/gemini/test`, { method: "POST" })).json();
    assert.equal(t.ok, true);
    assert.equal(t.provider, "gemini");

    const ex = await (await fetch(`${base}/api/lesson/explain`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ courseTitle: "AI", lessonTitle: "Gradient Descent", difficulty: "Beginner" }),
    })).json();
    assert.equal(ex.sections.length, 1);

    const qs = await (await fetch(`${base}/api/lesson/questions`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ courseTitle: "AI", lessonTitle: "Gradient Descent", count: 6 }),
    })).json();
    assert.equal(qs.items[0].type, "MULTI_SELECT");

    // Push completed stage first, then push an older incomplete snapshot -> must NOT downgrade
    await fetch(`${base}/api/sync/push`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        installationId: "nexora_seq_install_01",
        snapshot: {
          completedLessons: 1,
          xp: 140,
          lessonJourneys: [{ lessonId: "ml-1-1", courseId: "machine-learning", learnCompleted: true, practiceCompleted: true, questionsBestScore: 90, currentStage: "QUESTIONS" }],
        },
      }),
    });
    await fetch(`${base}/api/sync/push`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        installationId: "nexora_seq_install_01",
        snapshot: {
          completedLessons: 0,
          xp: 50,
          lessonJourneys: [{ lessonId: "ml-1-1", courseId: "machine-learning", learnCompleted: false, practiceCompleted: false, questionsBestScore: 40, currentStage: "LEARN" }],
        },
      }),
    });
    const pulled = await (await fetch(`${base}/api/sync/pull?installationId=nexora_seq_install_01`)).json();
    assert.equal(pulled.snapshot.xp, 140);
    assert.equal(pulled.snapshot.lessonJourneys[0].practiceCompleted, true);
    assert.equal(pulled.snapshot.lessonJourneys[0].questionsBestScore, 90);
    assert.equal(pulled.snapshot.lessonJourneys[0].currentStage, "QUESTIONS");
  } finally {
    server.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test("NEXORA 2.0: thought filtering, model discovery ranking, token auth, and course routes", async () => {
  const visible = extractGeminiVisibleText({
    candidates: [{
      finishReason: "STOP",
      content: { parts: [{ thought: true, text: "thinking..." }, { text: "{\"ok\":true}" }] },
    }],
  });
  assert.equal(visible.text, "{\"ok\":true}");
  assert.equal(visible.finishReason, "STOP");

  const ranked = filterAndRankGeminiModels([
    { name: "models/embedding-001", supportedGenerationMethods: ["embedContent"] },
    { name: "models/gemini-2.5-flash", displayName: "Flash", supportedGenerationMethods: ["generateContent"] },
    { name: "models/gemini-helium", displayName: "Helium", supportedGenerationMethods: ["generateContent"] },
    { name: "models/gemini-2.5-pro", displayName: "Pro", supportedGenerationMethods: ["generateContent"] },
  ]);
  assert.equal(ranked.available.length, 3);
  assert.equal(ranked.fastRanked[0], "gemini-helium");
  assert.equal(ranked.strongRanked[0], "gemini-helium");

  const server = createNexoraServer(loadConfig({ NEXORA_APP_TOKEN: "secret-app-token-123", RATE_LIMIT_MAX: "25" }), {
    discoverGeminiModels: async () => ({ ok: true, provider: "gemini", fastModel: "gemini-2.5-flash", strongModel: "gemini-2.5-pro", verifiedModels: ["gemini-2.5-flash", "gemini-2.5-pro"], availableModels: [], message: "OK" }),
    discoverCourses: async (_c, req) => ({ provider: "gemini", model: "gemini-2.5-flash", suggestions: [{ topic: req.query, title: `${req.query} Mastery`, category: "Technology", difficulty: "Beginner", estimatedHours: 8 }] }),
    generateCourseBlueprint: async (_c, req) => ({ provider: "gemini", model: "gemini-2.5-pro", course: { title: `${req.topic} Course`, chapters: [{ title: "Ch 1", lessons: [{ title: "Intro" }] }] } }),
    generateFullLessonContent: async (_c, req) => ({ provider: "gemini", model: "gemini-2.5-flash", lessonContent: { sections: [{ id: "s1", title: req.lessonTitle, body: "Clear explanation", kind: "OVERVIEW" }], practice: [], questions: [] } }),
  });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const base = `http://127.0.0.1:${server.address().port}`;
  try {
    const h = await (await fetch(`${base}/api/health`)).json();
    assert.equal(h.authRequired, true);

    const denied = await fetch(`${base}/api/gemini/discover`);
    assert.equal(denied.status, 401);

    const headers = { "Content-Type": "application/json", "X-Nexora-Token": "secret-app-token-123" };
    const disc = await (await fetch(`${base}/api/gemini/discover`, { headers })).json();
    assert.equal(disc.ok, true);
    assert.equal(disc.fastModel, "gemini-2.5-flash");

    const found = await (await fetch(`${base}/api/courses/discover`, { method: "POST", headers, body: JSON.stringify({ query: "Python" }) })).json();
    assert.equal(found.suggestions[0].title, "Python Mastery");

    const course = await (await fetch(`${base}/api/courses/generate`, { method: "POST", headers, body: JSON.stringify({ topic: "Python" }) })).json();
    assert.equal(course.course.chapters.length, 1);

    const lesson = await (await fetch(`${base}/api/courses/lesson/generate`, { method: "POST", headers, body: JSON.stringify({ courseTitle: "Python", lessonTitle: "Variables" }) })).json();
    assert.equal(lesson.lessonContent.sections[0].title, "Variables");
  } finally {
    server.close();
  }
});
