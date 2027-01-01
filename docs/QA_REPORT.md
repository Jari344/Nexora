# NEXORA 2.0 — QA & Verification Report

## Build Summary
- **Command**: `gradle testDebugUnitTest assembleDebug --no-daemon -Pkotlin.compiler.execution.strategy=in-process -Pkotlin.incremental=false -Pandroid.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2`
- **Result**: `BUILD SUCCESSFUL` (zero errors)
- **Output APK**: `release/NEXORA.apk` (`12 MB`, debug-signed installable APK)
- **Application ID**: `com.nexora.learning` | **versionCode**: `2` | **versionName**: `2.0.0` | **minSdk**: `26` | **targetSdk**: `35`

## Automated Verification Passed
| Check | Result |
|---|---|
| Android JVM unit tests (`testDebugUnitTest`) | **34 / 34 passed** (0 failed, 0 skipped) — `SecureCredentialAndGeminiTest`: 8, `LessonJourneyEngineTest`: 6, `Nexora2CoreTest`: 2, `PracticeGraderTest`: 4, `ProgressAnalyticsTest`: 4, `SafeCodeEvaluatorTest`: 4, `LearningMemoryAndVoiceTest`: 2, `Sm2SchedulerTest`: 2 |
| Backend Node.js tests (`node --test backend/test/backend.test.mjs`) | **8 / 8 passed** (0 failed) — including thought-part filtering, dynamic model discovery ranking, `X-Nexora-Token` authentication, and AI course discovery/generation routes |
| Room schema migrations | `1.json` (25K) → `2.json` (29K) → `3.json` (37K) → `4.json` (43K) → `5.json` (67K); non-destructive `MIGRATION_4_5` adding `user_accounts`, `ai_courses`, `ai_chapters`, `ai_lessons`, `ai_practice_items`, `ai_questions`, `user_answers`, `ai_model_configs` |
| Static curriculum removal check | **CLEAN** — zero static curriculum JSON files inside `app/src/main/assets/` or `release/NEXORA.apk` |
| `aapt2 dump badging release/NEXORA.apk` | Verified `com.nexora.learning`, `versionCode='2'`, `versionName='2.0.0'`, `minSdkVersion='26'`, `targetSdkVersion='35'`, `INTERNET`, `ACCESS_NETWORK_STATE`, `RECORD_AUDIO`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED` |
| `apksigner verify --verbose release/NEXORA.apk` | **Verifies** (APK Signature Scheme v2: `true`) |
| Strict secret scan | **CLEAN** — zero leaked API keys in `app/src/`, `backend/src/`, `backend/.env.example`, `docs/`, or `README.md` |

## Honest Live-API & On-Device Testing Notes
- **Live Gemini API Key Required**: No live Google Gemini API key exists in this workspace (by design — never hardcoded). Therefore, real live HTTP calls against `generativelanguage.googleapis.com` could **not** be executed here; model discovery parsing, `thought: true` stripping, ranking, error classification (`401/403/404/429/503`), and JSON validation were rigorously verified through unit and mock HTTP server tests.
- **Physical Device Verification Needed**: After installing [release/NEXORA.apk](file:///data/data/com.termux/files/home/storage/shared/Nexora/release/NEXORA.apk), enter your own API key (or deploy `backend/` with `AI_API_KEY`) in **Profile → AI Configuration**, tap **Save & Discover**, and run through: (1) dynamic course discovery, (2) full course creation & chapter/lesson generation, (3) strict `LEARN → PRACTICE → QUESTIONS → DOUBTS → COMPLETED` stages incl. image doubt upload, (4) airplane-mode offline access to saved content, and (5) phone + tablet layouts.
