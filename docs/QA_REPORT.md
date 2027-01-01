# NEXORA 3.0 — QA & Verification Report

## Build Summary
- **Build command**: `gradle testDebugUnitTest assembleDebug --no-daemon -Dkotlin.compiler.execution.strategy=in-process -Pkotlin.incremental=false -Pandroid.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2`
- **Result**: `BUILD SUCCESSFUL` (zero errors)
- **Output APK**: `release/NEXORA.apk` (`12 MB`, debug-signed installable APK)
- **Application ID**: `com.nexora.learning` | **App Name**: `NEXORA` | **minSdk 26** | **targetSdk 35**

## Automated Verification Passed
| Check | Result |
|---|---|
| Android JVM unit tests (`testDebugUnitTest`) | **18 / 18 passed** (`LearningMemoryAndVoiceTest`: 2, `OfflineTutorEngineTest`: 2, `PracticeGraderTest`: 4, `ProgressAnalyticsTest`: 4 incl. XP/Level, `SafeCodeEvaluatorTest`: 4, `Sm2SchedulerTest`: 2) |
| Backend tests (`node --test backend/test/backend.test.mjs`) | **6 / 6 passed** (`AI_API_KEY` auto-detection, 9 workspace modes + document grounding tags, follow-up extraction, Python runner + honest unsupported-runtime flag, HTTP v3 health/models/sync/documents/community/usage routes, unconfigured 503 honesty) |
| Room schema migrations | `1.json` (25K) → `2.json` (29K) → `3.json` (37K) generated cleanly; non-destructive `MIGRATION_1_2` and `MIGRATION_2_3` |
| `aapt2 dump badging release/NEXORA.apk` | Verified `com.nexora.learning`, `NEXORA`, `minSdkVersion 26`, `targetSdkVersion 35`, `RECORD_AUDIO` + minimal permissions |
| `apksigner verify --verbose release/NEXORA.apk` | **Verifies** (APK Signature Scheme v2: `true`) |
| Strict secret scan | **Clean** — zero API keys or credentials anywhere in `app/`, `backend/`, `docs/`, `tests/`, `README.md`, or `.env.example` |

## Honest External Infrastructure Notes
- **Live AI & Document OCR**: Requires exporting `AI_API_KEY` in a private server/shell environment and connecting the backend URL in Settings. Plain text/Markdown/CSV extract on-device; scanned PDFs and image OCR require a server-side parser/vision model.
- **Coding Studio Runtimes**: Python executes safely via bounded offline evaluator or isolated backend subprocess (`-I`). JavaScript, HTML, CSS, Java, and C++ honestly display unsupported-runtime messages until isolated container sandboxes (e.g., gVisor/Firecracker) are attached.
- **Community Rooms**: Local moderated preview in Room until connected to a live moderated backend.
- **Anonymous Sync**: Uses random `installationId` (`nx_...`); email/account recovery is intentionally deferred to an optional future auth layer.
- **On-Device QA Needed**: Verify physical phone/tablet layout (expandable sidebar >=600dp, Bento scrolling, keyboard resizing, reduced motion, real mic/TTS playback, and live SSE streaming against a running backend).
