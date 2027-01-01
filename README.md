# NEXORA 3.0 — AI-Powered Learning Ecosystem

NEXORA 3.0 (`com.nexora.learning`) is a modular Android ecosystem combining a **digital university**, **animated 3D AI workspace**, **multi-file Coding Studio**, **Document Intelligence**, **interactive Skill Tree**, **Practice Studio**, **moderated Community rooms**, **XP/gamification**, and **anonymous cloud progress sync** — backed by a provider-agnostic Node.js 24 server.

## Ecosystem Modules
| Section | Capabilities |
|---|---|
| **Home (Bento)** | Asymmetrical solid multicolour Bento dashboard, customizable widget visibility & order, XP/Level bar, streak, AI learning insights, Continue Learning, 3D subject objects |
| **Explore** | 33 structured courses across Technology (incl. Cybersecurity), AI, Science, and Other Fields; search, filters, offline save, honest content provenance |
| **My Learning** | Enrolled courses, progress bars, bookmarks, notes, and offline saved courses |
| **AI Workspace** | Central shaded **3D AI Orb** (`Idle / Listening / Thinking / Responding`), **9 specialized modes** + legacy teacher modes, SSE streaming, Stop generation, Markdown, syntax highlighting, math typography, Voice AI (`SpeechRecognizer` + `TextToSpeech`), history & Learning Memory |
| **Practice Studio** | 10 formats (incl. **Scenario** & **Python coding lab**), adaptive hints, weak-topic detection, SM-2 flashcards, Revision Mode |
| **Coding Studio** | Multi-file project IDE (`.py`, `.js`, `.html`, `.css`, `.java`, `.cpp`), explorer, syntax editor, Python live runner, **honest unsupported-runtime messages** for non-Python runtimes (never fakes execution), AI Explain |
| **Roadmaps & Skill Tree** | 11 career roadmaps + interactive prerequisite dependency graph (`Completed` / `Unlocked` / `Locked`) |
| **Documents** | Upload PDF/TXT/MD/CSV/Images or paste notes, local extraction, search, AI analysis clearly separating `[From Document]` vs `[AI Explanation]` |
| **Community** | Moderated subject study rooms, post composer, safety keyword filter, report/hide controls (clearly marked local preview when offline) |
| **Profile & Achievements** | Real XP/Levels, Canvas analytics charts, streak tracking, dynamically unlocked badges |
| **Settings** | Dark/Light/System theme, **Reduced Motion** accessibility toggle, daily goal, reminders, `AI_API_KEY` backend URL & health check, **Anonymous Cloud Sync**, Learning Memory inspector, privacy deletion controls |

## Security & External Infrastructure Honesty
- **Zero hardcoded API keys**: `AI_API_KEY` lives strictly server-side in your private shell/container environment (never in Kotlin, JS, Gradle, APK assets, or Git).
- **Non-destructive Room v1 → v2 → v3 migration** preserves existing user data.
- **Anonymous sync**: uses a random local `installationId` (`nx_...`); email/account recovery and cross-device login are planned future layers.
- **Code execution**: Python runs safely inside the bounded offline evaluator or isolated backend subprocess (`-I`). Java, C++, JavaScript, and HTML runtimes are **honestly marked unavailable** until you attach isolated container sandboxes (e.g., gVisor/Firecracker).
- **PDF/Image OCR**: Plain text/markdown/CSV extract directly on-device; scanned PDFs and images require connecting a server-side parser/vision provider.

## Build & Run
### Android APK
Install [release/NEXORA.apk](release/NEXORA.apk) on Android 8.0+ (API 26+).
```bash
JAVA_HOME=/data/data/com.termux/files/usr/lib/jvm/java-21-openjdk \
ANDROID_HOME="$HOME/.nexora-toolchain/android-sdk" \
gradle testDebugUnitTest assembleDebug --no-daemon \
  -Dkotlin.compiler.execution.strategy=in-process \
  -Pandroid.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2
```

### Companion Backend (`backend/`)
```bash
export AI_API_KEY="YOUR_KEY_HERE"
cd backend && npm start
# Run tests:
npm test
```
See [docs/API_CONTRACT.md](docs/API_CONTRACT.md), [docs/ENVIRONMENT.md](docs/ENVIRONMENT.md), and [docs/QA_REPORT.md](docs/QA_REPORT.md).
