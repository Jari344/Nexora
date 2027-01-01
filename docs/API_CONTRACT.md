# NEXORA 2.0 Backend API Contract

Remote hosts require `https://`. Plain `http://` is permitted only for `localhost`, `127.0.0.1`, and `10.0.2.2`.
When `NEXORA_APP_TOKEN` is set on the server, all `/api/*` routes except `GET /api/health` require header `X-Nexora-Token`.

- `GET /api/health` — Returns `version: "2.0.0"`, `provider`, `liveAiEnabled`, `authRequired`, `streamingEnabled`, `voiceEnabled`, `supportedRuntimes`, `syncEnabled`, `communityEnabled`, and modes.
- `GET /api/gemini/discover` & `POST /api/gemini/discover` — Dynamically queries Gemini `models.list`, filters `generateContent` models, probes candidates with `maxOutputTokens: 256` (skipping `thought: true` parts), and returns verified `fastModel` and `strongModel`.
- `POST /api/gemini/test` — Runs live model discovery & verification probe.
- `POST /api/courses/discover` — Generates dynamic AI course suggestions for any topic (`{ query, level, goal }`).
- `POST /api/courses/generate` — Generates a validated structured course blueprint (`{ topic, level, goal }`).
- `POST /api/courses/lesson/generate` — Generates full lesson content (`sections`, `quickTip`, `tryItCode`, `practice`, 4-type `questions`).
- `POST /api/tutor/stream` — SSE streaming (`meta`, `delta`, `done`, `error`).
- `POST /api/tutor/chat` — Non-streaming tutor completion with image vision support and LRU cache; returns `503 AI_UNCONFIGURED` when `AI_API_KEY` is unset.
- `POST /api/documents/analyze` — Source-grounded Q&A (`[From Document]` vs `[AI Explanation]`).
- `POST /api/lesson/explain`, `POST /api/lesson/questions`, `POST /api/lesson/generate`, `POST /api/practice/generate`, `POST /api/practice/evaluate` — Structured AI orchestration endpoints.
- `POST /api/sync/push` & `GET /api/sync/pull?installationId=...` — Anonymous installation-ID cloud progress snapshot sync with monotonic merge.
- `GET /api/community/rooms`, `GET /api/community/posts`, `POST /api/community/posts`, `POST /api/community/report` — Moderated study discussions.
- `POST /api/voice/speak` — Provider TTS (`501` fallback to Android `TextToSpeech` when unconfigured).
- `POST /api/code/run` — Isolated Python runner; returns `unsupported: true` honestly for non-Python runtimes.
