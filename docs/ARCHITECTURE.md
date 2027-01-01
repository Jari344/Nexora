# NEXORA Architecture

## Overview
NEXORA follows **MVVM + Unidirectional Data Flow** with clean manual dependency injection (`AppContainer` in `NexoraApplication.kt`) to eliminate Hilt/KAPT overhead and keep builds fast and APK footprint lean.

## Layer Responsibilities
| Package | Responsibility |
|---|---|
| `core/designsystem` | Semantic dark/light colors, typography scale, spacing tokens, custom `NexoraIcons`, reusable components, Canvas visual diagrams |
| `core/database` | Room v1 schema (`14` entities), reactive `Flow` DAOs, exported schemas |
| `core/datastore` | `PreferencesManager` storing theme, daily goals, reminder schedule, tutor defaults, and backend URL |
| `core/network` | Retrofit 2 + OkHttp 4 + Kotlinx Serialization client, strict HTTPS policy (cleartext limited to localhost/127.0.0.1/10.0.2.2) |
| `core/reminders` | `AlarmManager` daily scheduler + `BroadcastReceiver` + notification channel + boot reschedule |
| `core/engine` | Pure Kotlin, unit-tested engines: `PracticeGrader`, `SafeCodeEvaluator`, `Sm2Scheduler`, `ProgressAnalytics`, `OfflineTutorEngine` |
| `data/model` | `@Immutable @Serializable` curriculum and career models |
| `data/repository` | `CurriculumRepository`, `ProgressRepository`, `TutorRepository`, `CareerRepository` |
| `ui/navigation` | Persistent 5-tab navigation (`BottomBar` < 600dp, `NavigationRail` >= 600dp) and typed route builders |
| `feature/*` | Screen modules: onboarding, home, explore, search, course, practice, tutor, career, profile |

## Performance Practices
- Lazy off-main-thread JSON asset loading behind a `Mutex` guard (instant cold start).
- Zero oversized bitmaps; all icons, diagrams, and charts are pure vector XML or Compose `Canvas`.
- Stable `LazyColumn` keys and `@Immutable` state models prevent redundant recompositions.
- `collectAsStateWithLifecycle` cancels stream collection automatically when backgrounded.
- Zero unsolicited network requests on startup: `DEFAULT_API_BASE_URL` defaults to empty string `""`.
- Bounded `SafeCodeEvaluator` enforces a 12,000-step budget and 48-frame call depth limit to stop infinite loops.

## Persistence Entities (Room `nexora.db`)
`user_profile`, `course_enrollments`, `lesson_progress`, `study_sessions`, `assessment_attempts`, `practice_attempts`, `bookmarks`, `notes`, `recently_viewed`, `flashcard_progress`, `career_enrollments`, `career_milestones`, `chat_messages`, `daily_challenges`.
