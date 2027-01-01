import fs from "node:fs";
import path from "node:path";

/**
 * Loads key=value pairs from a local .env file only if not already present in process.env.
 * Never logs secret values.
 */
export function loadDotEnv(filePath = path.resolve(process.cwd(), ".env"), env = process.env) {
  if (!fs.existsSync(filePath)) return env;
  const content = fs.readFileSync(filePath, "utf8");
  for (const rawLine of content.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line || line.startsWith("#")) continue;
    const eq = line.indexOf("=");
    if (eq <= 0) continue;
    const key = line.slice(0, eq).trim();
    let val = line.slice(eq + 1).trim();
    if ((val.startsWith("\"") && val.endsWith("\"")) || (val.startsWith("'") && val.endsWith("'"))) {
      val = val.slice(1, -1);
    }
    if (!env[key]) env[key] = val;
  }
  return env;
}

export function inferProviderFromKey(apiKey) {
  const k = String(apiKey || "").trim();
  if (!k) return "";
  if (k.startsWith("sk-ant-")) return "anthropic";
  if (k.startsWith("AIza") || k.startsWith("AQ.")) return "gemini";
  if (k.startsWith("sk-")) return "openai";
  return "openai";
}

export function loadConfig(env = process.env) {
  const primaryKey = String(env.AI_API_KEY || "").trim();
  const inferred = inferProviderFromKey(primaryKey);
  const rawProvider = String(env.AI_PROVIDER || "auto").toLowerCase().trim();
  const aiModel = String(env.AI_MODEL || "").trim();
  const aiBaseUrl = String(env.AI_BASE_URL || "").trim().replace(/\/+$/, "");

  return {
    port: Number.parseInt(env.PORT || "8787", 10),
    host: env.HOST || "0.0.0.0",
    aiProvider: rawProvider,
    aiApiKey: primaryKey,
    inferredProvider: inferred,
    openaiApiKey: String(env.OPENAI_API_KEY || (inferred === "openai" || rawProvider === "openai" ? primaryKey : "")).trim(),
    openaiBaseUrl: (aiBaseUrl && (rawProvider === "openai" || inferred === "openai") ? aiBaseUrl : (env.OPENAI_BASE_URL || "https://api.openai.com/v1")).replace(/\/+$/, ""),
    openaiModel: aiModel || env.OPENAI_MODEL || "gpt-4o-mini",
    geminiApiKey: String(env.GEMINI_API_KEY || (inferred === "gemini" || rawProvider === "gemini" ? primaryKey : "")).trim(),
    geminiBaseUrl: (aiBaseUrl && (rawProvider === "gemini" || inferred === "gemini") ? aiBaseUrl : (env.GEMINI_BASE_URL || "https://generativelanguage.googleapis.com/v1beta")).replace(/\/+$/, ""),
    geminiModel: aiModel || env.GEMINI_MODEL || "",
    geminiStrongModel: String(env.GEMINI_STRONG_MODEL || "").trim(),
    appToken: String(env.NEXORA_APP_TOKEN || "").trim(),
    anthropicApiKey: String(env.ANTHROPIC_API_KEY || (inferred === "anthropic" || rawProvider === "anthropic" ? primaryKey : "")).trim(),
    anthropicModel: aiModel || env.ANTHROPIC_MODEL || "claude-3-5-haiku-latest",
    ollamaBaseUrl: String(env.OLLAMA_BASE_URL || "").replace(/\/+$/, ""),
    ollamaModel: aiModel || env.OLLAMA_MODEL || "llama3.2",
    voiceProvider: String(env.VOICE_PROVIDER || "auto").toLowerCase(),
    ttsModel: env.TTS_MODEL || "gpt-4o-mini-tts",
    ttsVoice: env.TTS_VOICE || "alloy",
    sttModel: env.STT_MODEL || "gpt-4o-mini-transcribe",
    rateLimitMax: Number.parseInt(env.RATE_LIMIT_MAX || "40", 10),
    rateLimitWindowMs: Number.parseInt(env.RATE_LIMIT_WINDOW_MS || "60000", 10),
    corsOrigin: env.CORS_ORIGIN || "*",
    maxBodyBytes: Number.parseInt(env.MAX_BODY_BYTES || "4194304", 10),
    cacheMaxEntries: Number.parseInt(env.CACHE_MAX_ENTRIES || "120", 10),
    codeRunnerTimeoutMs: Number.parseInt(env.CODE_RUNNER_TIMEOUT_MS || "2500", 10),
    enableCodeRunner: String(env.ENABLE_CODE_RUNNER || "true").toLowerCase() === "true",
  };
}

export function resolveProvider(config, hint = "auto") {
  const pref = String(hint && hint !== "auto" ? hint : config.aiProvider).toLowerCase();
  const available = {
    openai: Boolean(config.openaiApiKey),
    gemini: Boolean(config.geminiApiKey),
    anthropic: Boolean(config.anthropicApiKey),
    ollama: Boolean(config.ollamaBaseUrl),
  };
  if (pref === "unconfigured" || pref === "fallback") return "unconfigured";
  if (pref !== "auto") return available[pref] ? pref : "unconfigured";
  if (config.inferredProvider && available[config.inferredProvider]) return config.inferredProvider;
  if (available.gemini) return "gemini";
  if (available.openai) return "openai";
  if (available.anthropic) return "anthropic";
  if (available.ollama) return "ollama";
  return "unconfigured";
}

export function isProviderVoiceAvailable(config) {
  return Boolean(config.openaiApiKey && config.voiceProvider !== "disabled");
}
