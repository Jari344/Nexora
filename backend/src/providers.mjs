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
} from "./prompts.mjs";

const ALLOWED_IMAGE_MIME = new Set(["image/jpeg", "image/png", "image/webp"]);

function redactSecret(text, secret) {
  let out = String(text || "");
  if (secret && secret.length >= 6) out = out.replaceAll(secret, "[REDACTED]");
  return out.replace(/AIza[0-9A-Za-z_\-]{16,}/g, "[REDACTED_KEY]").replace(/AQ\.[0-9A-Za-z_\-]{16,}/g, "[REDACTED_KEY]");
}

function mapGeminiError(status, rawBody, model, apiKey) {
  let msg = "";
  try {
    msg = JSON.parse(rawBody)?.error?.message || "";
  } catch { /* ignore */ }
  const safe = redactSecret(msg.slice(0, 180), apiKey);
  const lower = safe.toLowerCase();
  if (status === 401 || status === 403 || (status === 400 && lower.includes("api key"))) {
    return Object.assign(new Error(safe ? `Invalid Gemini API key: ${safe}` : "Invalid Gemini API key."), { statusCode: 401, code: "INVALID_KEY" });
  }
  if (status === 404 || (lower.includes("model") && lower.includes("not found"))) {
    return Object.assign(new Error(`Gemini model "${model}" is unavailable.`), { statusCode: 404, code: "MODEL_UNAVAILABLE" });
  }
  if (status === 429 || lower.includes("quota")) {
    return Object.assign(new Error("Gemini quota or rate limit exceeded (HTTP 429)."), { statusCode: 429, code: "QUOTA_EXCEEDED" });
  }
  return Object.assign(new Error(`Gemini upstream HTTP ${status}${safe ? `: ${safe}` : ""}`), { statusCode: 502, code: "UPSTREAM_ERROR" });
}

function parseJsonLoose(raw) {
  const cleaned = String(raw || "").trim()
    .replace(/^```(?:json)?\s*/i, "")
    .replace(/\s*```$/i, "")
    .trim();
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

export async function generateCompletion(config, { systemPrompt, history = [], userText, imageBase64 = null, imageMimeType = null, temperature = 0.35, maxTokens = 1400, signal, providerHint = "auto" }, fetchImpl = fetch) {
  const provider = resolveProvider(config, providerHint);
  if (provider === "unconfigured") throw unconfiguredError();
  const validImage = imageBase64 && ALLOWED_IMAGE_MIME.has(String(imageMimeType || "").toLowerCase()) ? { data: String(imageBase64), mimeType: String(imageMimeType).toLowerCase() } : null;

  if (provider === "openai") {
    const res = await fetchImpl(`${config.openaiBaseUrl}/chat/completions`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${config.openaiApiKey}`,
      },
      body: JSON.stringify({
        model: config.openaiModel,
        messages: buildMessages(systemPrompt, history, userText),
        temperature,
        max_tokens: maxTokens,
      }),
      signal,
    });
    if (!res.ok) throw Object.assign(new Error(`OpenAI upstream HTTP ${res.status}`), { statusCode: res.status === 429 ? 429 : 502 });
    const data = await res.json();
    const text = data?.choices?.[0]?.message?.content?.trim();
    if (!text) throw new Error("Empty response from OpenAI-compatible upstream.");
    return { text, provider: "openai", model: config.openaiModel };
  }

  if (provider === "gemini") {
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
    const url = `${config.geminiBaseUrl}/models/${encodeURIComponent(config.geminiModel)}:generateContent`;
    const res = await fetchImpl(url, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": config.geminiApiKey,
      },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: systemPrompt }] },
        contents,
        generationConfig: { temperature, maxOutputTokens: maxTokens },
      }),
      signal,
    });
    if (!res.ok) {
      const errText = await res.text().catch(() => "");
      throw mapGeminiError(res.status, errText, config.geminiModel, config.geminiApiKey);
    }
    const data = await res.json();
    const text = data?.candidates?.[0]?.content?.parts?.map((p) => p.text || "").join("").trim();
    if (!text) throw new Error("Empty response from Gemini upstream.");
    return { text, provider: "gemini", model: config.geminiModel };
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
      headers: {
        "Content-Type": "application/json",
        "x-api-key": config.anthropicApiKey,
        "anthropic-version": "2023-06-01",
      },
      body: JSON.stringify({
        model: config.anthropicModel,
        max_tokens: maxTokens,
        temperature,
        system: systemPrompt,
        messages,
      }),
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
      body: JSON.stringify({
        model: config.ollamaModel,
        messages: buildMessages(systemPrompt, history, userText),
        stream: false,
      }),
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
      maxTokens: 1600,
      signal,
      providerHint: req.providerHint,
    },
    fetchImpl,
  );
  const { cleanText, followUps } = extractFollowUps(raw.text);
  return {
    reply: cleanText,
    provider: raw.provider,
    model: raw.model,
    mode,
    eli5: Boolean(req.eli5),
    suggestedNext: followUps,
  };
}

/**
 * Streams real incremental token deltas via callback `onDelta(chunk)`.
 */
export async function streamTutorReply(config, req, onDelta, signal, fetchImpl = fetch) {
  const provider = resolveProvider(config, req.providerHint);
  if (provider === "unconfigured") throw unconfiguredError();

  const mode = normalizeMode(req.mode);
  const systemPrompt = buildSystemPrompt({ ...req, mode });
  const temperature = req.eli5 ? 0.55 : mode === "university_professor" ? 0.3 : 0.4;

  let res;
  if (provider === "openai") {
    res = await fetchImpl(`${config.openaiBaseUrl}/chat/completions`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${config.openaiApiKey}` },
      body: JSON.stringify({ model: config.openaiModel, messages: buildMessages(systemPrompt, req.history, req.message), temperature, max_tokens: 1600, stream: true }),
      signal,
    });
  } else if (provider === "gemini") {
    const contents = [
      ...(Array.isArray(req.history) ? req.history.slice(-10) : []).map((h) => ({ role: h.role === "assistant" ? "model" : "user", parts: [{ text: String(h.content || "").slice(0, 2400) }] })),
      { role: "user", parts: [{ text: req.message }] },
    ];
    const url = `${config.geminiBaseUrl}/models/${encodeURIComponent(config.geminiModel)}:streamGenerateContent?alt=sse`;
    res = await fetchImpl(url, {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": config.geminiApiKey },
      body: JSON.stringify({ systemInstruction: { parts: [{ text: systemPrompt }] }, contents, generationConfig: { temperature, maxOutputTokens: 1600 } }),
      signal,
    });
  } else if (provider === "anthropic") {
    const messages = [
      ...(Array.isArray(req.history) ? req.history.slice(-10) : []).map((h) => ({ role: h.role === "assistant" ? "assistant" : "user", content: String(h.content || "").slice(0, 2400) })),
      { role: "user", content: req.message },
    ];
    res = await fetchImpl("https://api.anthropic.com/v1/messages", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-api-key": config.anthropicApiKey, "anthropic-version": "2023-06-01" },
      body: JSON.stringify({ model: config.anthropicModel, max_tokens: 1600, temperature, system: systemPrompt, messages, stream: true }),
      signal,
    });
  } else if (provider === "ollama") {
    res = await fetchImpl(`${config.ollamaBaseUrl}/api/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ model: config.ollamaModel, messages: buildMessages(systemPrompt, req.history, req.message), stream: true }),
      signal,
    });
  }

  if (!res || !res.ok || !res.body) {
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
        else if (provider === "gemini") chunk = obj?.candidates?.[0]?.content?.parts?.map((p) => p.text || "").join("") || "";
        else if (provider === "anthropic") chunk = obj?.type === "content_block_delta" ? (obj?.delta?.text || "") : "";
        if (chunk) { fullText += chunk; onDelta(chunk); }
      } catch { /* ignore heartbeat */ }
    }
  }

  const { cleanText, followUps } = extractFollowUps(fullText);
  const model = provider === "gemini" ? config.geminiModel : provider === "anthropic" ? config.anthropicModel : provider === "ollama" ? config.ollamaModel : config.openaiModel;
  return { reply: cleanText, provider, model, mode, eli5: Boolean(req.eli5), suggestedNext: followUps };
}

export async function generateStructuredLesson(config, req, fetchImpl = fetch) {
  const raw = await generateCompletion(
    config,
    {
      systemPrompt: "You are a senior university curriculum designer. Output strict valid JSON only.",
      userText: buildLessonGenerationPrompt(req),
      temperature: 0.3,
      maxTokens: 2800,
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
      maxTokens: 2200,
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
      maxTokens: 700,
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
      maxTokens: 2200,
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
      maxTokens: 2600,
    },
    fetchImpl,
  );
  return { items: parseJsonLoose(raw.text), provider: raw.provider, model: raw.model };
}

export async function testProviderConnection(config, fetchImpl = fetch) {
  const provider = resolveProvider(config);
  if (provider === "unconfigured") {
    return { ok: false, provider: "unconfigured", model: "", message: "No AI_API_KEY / GEMINI_API_KEY configured on the server." };
  }
  try {
    const raw = await generateCompletion(
      config,
      { systemPrompt: "Reply strictly with OK.", userText: "Ping", temperature: 0, maxTokens: 8 },
      fetchImpl,
    );
    return { ok: true, provider: raw.provider, model: raw.model, message: `Connected to ${raw.provider} (${raw.model}).` };
  } catch (err) {
    return { ok: false, provider, model: "", message: err?.message || "Connection test failed." };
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
