# Verification & Test Guide

## Automated Test Suites

### 1. Android JVM Unit Tests
Located in `app/src/test/java/com/nexora/learning/`:
- `PracticeGraderTest` — MCQ, True/False, Fill-in-the-Blank normalization, numeric Math/Physics tolerance, Short-Answer keyword rubric.
- `SafeCodeEvaluatorTest` — Python coding challenges (`sum_even`, `is_palindrome`, `find_max`), infinite-loop step cap, blocked imports.
- `Sm2SchedulerTest` — expanding spaced-repetition intervals, reset on "Again", ease-factor floor.
- `ProgressAnalyticsTest` — current/longest streak math, zero-fake-data badge rules, duration & accuracy formatting.
- `OfflineTutorEngineTest` — ELI5 analogy mode, spoiler-free hints, revision summaries, quiz prompts.

### 2. Backend Tests
Located in `backend/test/backend.test.mjs`:
```bash
cd backend && npm test
```
Covers provider fallback resolution, pedagogical system prompt generation, sliding-window rate limiter, OpenAI-compatible mock adapter, isolated Python code runner + forbidden-import guard, and live HTTP routes (`/api/health`, `/api/tutor/chat` 400/200/429).

### 3. Curriculum Integrity Check
Validates all 7 JSON asset files (`33` subjects, `20` practice items, `20` flashcards, `11` career roadmaps) and confirms every career/practice subject link resolves.

### 4. APK Binary Verification
After compiling:
- `aapt2 dump badging release/NEXORA.apk` — confirms package name `com.nexora.learning`, label `NEXORA`, `minSdkVersion 26`, `targetSdkVersion 35`.
- `apksigner verify --verbose release/NEXORA.apk` — confirms valid APK signature.
- Secret scan across `app/src/` and `backend/src/` confirming zero hardcoded API keys.
