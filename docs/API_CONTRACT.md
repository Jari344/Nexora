# NEXORA 3.0 Backend API Contract

Remote hosts require `https://`. Plain `http://` is permitted only for `localhost`, `127.0.0.1`, and `10.0.2.2`.

- `GET /api/health` — Returns `version: "3.0.0"`, `provider`, `liveAiEnabled`, `streamingEnabled`, `voiceEnabled`, `supportedRuntimes`, `syncEnabled`, `communityEnabled`, and all workspace modes.
- `GET /api/models` — Lists configured provider/model pairs.
- `GET /api/usage` — Returns request count, breakdown by mode/provider, and estimated tokens.
- `POST /api/tutor/stream` — SSE streaming (`meta`, `delta`, `done`, `error`). Socket close aborts upstream fetch immediately.
- `POST /api/tutor/chat` — Non-streaming tutor completion with LRU cache; returns `503 AI_UNCONFIGURED` when `AI_API_KEY` is unset.
- `POST /api/documents/analyze` — Source-grounded Q&A instructing explicit `[From Document]` vs `[AI Explanation]` labeling.
- `POST /api/sync/push` & `GET /api/sync/pull?installationId=...` — Anonymous installation-ID cloud progress snapshot sync.
- `GET /api/community/rooms`, `GET /api/community/posts`, `POST /api/community/posts`, `POST /api/community/report` — Moderated subject discussions with safety filter and auto-hide after 3 reports.
- `POST /api/lesson/generate`, `POST /api/practice/generate`, `POST /api/practice/evaluate` — Structured AI orchestration endpoints.
- `POST /api/voice/speak` — Provider TTS (`501` fallback to Android `TextToSpeech` when unconfigured).
- `POST /api/code/run` — Isolated Python runner; returns `unsupported: true` honestly for non-Python runtimes without container sandboxes.
