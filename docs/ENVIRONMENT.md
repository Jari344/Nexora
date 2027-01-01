# NEXORA 2.0 Environment Variables & Secrets

> [!CAUTION]
> **Never** hardcode API keys into Kotlin, JavaScript, Gradle, APK assets, or Git commits. Do **not** store live `.env` files on Android shared storage (`/storage/emulated/0`).

## Primary Backend Variable
| Variable | Default | Description |
|---|---|---|
| `AI_API_KEY` | *(empty)* | Canonical server-side API key. With `AI_PROVIDER=auto`: `sk-ant-...` → Anthropic, `AIza...` / `AQ.` → Gemini, `sk-...` → OpenAI-compatible. |
| `AI_PROVIDER` | `auto` | `auto`, `gemini`, `openai`, `anthropic`, `ollama`, `unconfigured` |
| `AI_MODEL` | *(provider default)* | Override model ID |
| `AI_BASE_URL` | *(provider default)* | Override API base URL (e.g., compatible gateway or Vertex express endpoint) |

## Additional Backend Variables
| Variable | Default | Description |
|---|---|---|
| `PORT` / `HOST` | `8787` / `0.0.0.0` | Server bind address |
| `OPENAI_API_KEY` / `GEMINI_API_KEY` / `ANTHROPIC_API_KEY` | *(empty)* | Optional provider-specific overrides |
| `OLLAMA_BASE_URL` / `OLLAMA_MODEL` | *(empty)* / `llama3.2` | Local Ollama server |
| `VOICE_PROVIDER` | `auto` | `auto` or `disabled` (uses OpenAI audio APIs when `OPENAI_API_KEY` is set; otherwise Android falls back to on-device `SpeechRecognizer` & `TextToSpeech`) |
| `TTS_MODEL` / `TTS_VOICE` | `gpt-4o-mini-tts` / `alloy` | Optional provider TTS settings |
| `RATE_LIMIT_MAX` / `RATE_LIMIT_WINDOW_MS` | `40` / `60000` | Sliding-window rate limit per IP |
| `CACHE_MAX_ENTRIES` | `120` | In-memory LRU response cache cap |
| `ENABLE_CODE_RUNNER` / `CODE_RUNNER_TIMEOUT_MS` | `true` / `2500` | Isolated Python runner settings |

## Android Release Signing
Export `NEXORA_KEYSTORE_PATH`, `NEXORA_KEYSTORE_PASSWORD`, `NEXORA_KEY_ALIAS`, and `NEXORA_KEY_PASSWORD` outside the repo before running `assembleRelease`.
