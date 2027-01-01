# NEXORA 2.0 — AI-Powered Learning Platform

NEXORA 2.0 (`com.nexora.learning`, `versionName 2.0.0`) is a native Android application combining a **premium obsidian & orange UI**, **automatic Gemini model discovery & verification**, **100% AI-generated courses (zero preloaded static catalogues)**, **strict sequential lesson journeys** (`LEARN → PRACTICE → QUESTIONS → DOUBTS → COMPLETED`), **salted PBKDF2 local accounts**, **offline-ready Room v5 persistence**, and a **private Node.js backend API proxy**.

## Key Capabilities
- **Visual Identity**: Obsidian `#08090B`, surface `#121316`, cards `#17191D`, primary orange `#FF7900`, secondary orange `#FF9D32`, custom Canvas brand artwork (glowing ribbon `N`, cosmic horizon arc, 3D microchip hero, circular progress ring, orbital course hero), 4-tab phone bottom bar (`Home / Courses / Explore / Profile`), adaptive tablet `NavigationRail` + 2-column grids.
- **Gemini API Repair & Dynamic Model Discovery**:
  - Calls `GET https://generativelanguage.googleapis.com/v1beta/models` (paginated, `x-goog-api-key` header only).
  - Filters `generateContent`-capable models and excludes specialty non-text models (`embedding`, `imagen`, `veo`, `tts`, `aqa`, etc.).
  - Probes candidates with a real `generateContent` call (`maxOutputTokens = 256`), filtering `thought: true` parts and diagnosing `finishReason` / `blockReason`.
  - Checks candidate hints (`gemini-helium`, `gemini-4-hydrogen`, `gemini-4-argon`, `gemini-3.8-flash`) **only** if returned by the live API and verified working.
  - Persists verified `fastModel` and `strongModel`, and auto-rediscovers once if a saved model stops responding (`HTTP 404`).
- **100% AI-Generated Courses**: All static JSON curriculum files were removed from the APK. Searching any topic dynamically generates course suggestions and full validated course blueprints (chapters, lesson outlines, roadmap, final project). Opening a lesson generates complete sections, quick tip, interactive Python snippet, progressive practice exercises, and 4-type assessment questions — persisted in Room v5 for offline reuse.
- **Strict Sequential Learning**: `LEARN → PRACTICE → QUESTIONS → DOUBTS → COMPLETED`, one active stage at a time, with context-aware text + image doubt solving.
- **Security**: Zero hardcoded API keys. Direct BYOK keys and optional `NEXORA_APP_TOKEN` are encrypted with Android Keystore (`AES-256-GCM`) in `noBackupFilesDir`. Production uses the private backend proxy (`backend/.env.example`: `AI_API_KEY=YOUR_NEW_API_KEY`).

## Build & Verify
- **Installable APK**: [release/NEXORA.apk](release/NEXORA.apk) (`versionName 2.0.0`, `minSdk 26`, `targetSdk 35`)
- **Android Build & Tests**:
  ```bash
  JAVA_HOME=/data/data/com.termux/files/usr/lib/jvm/java-21-openjdk \
  ANDROID_HOME="$HOME/.nexora-toolchain/android-sdk" \
  "$HOME/.nexora-toolchain/gradle-8.11.1/bin/gradle" testDebugUnitTest assembleDebug --no-daemon \
    -Pkotlin.compiler.execution.strategy=in-process -Pkotlin.incremental=false \
    -Pandroid.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2
  ```
- **Backend Proxy**:
  ```bash
  export AI_API_KEY="YOUR_NEW_API_KEY"
  cd backend && npm start
  npm test
  ```
See [docs/API_CONTRACT.md](docs/API_CONTRACT.md) and [docs/QA_REPORT.md](docs/QA_REPORT.md).
