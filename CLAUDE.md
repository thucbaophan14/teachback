# CLAUDE.md

Project: **Viva**, a Kotlin Multiplatform app (Android, iOS, Desktop + Ktor server) for the Kotlin Multiplatform Contest. Full spec: `SPEC.md`. Read it before starting any milestone.

## Module layout (wizard skeleton, mapped to the spec)

| SPEC name | Gradle module | Contents |
|---|---|---|
| `shared` | `:core` | Models, scoring, evidence validation, lint, API client. Used by the apps and the server |
| `composeApp` | `:app:shared` | Compose screens, view models, platform audio. Builds the iOS `Shared` framework |
| (desktop entry) | `:app:desktopApp` | `main()` for desktop only |
| (Android entry) | `:app:androidApp` | `Application` + `MainActivity` only |
| `iosApp` | `app/iosApp` | Xcode wrapper |
| `server` | `:server` | Ktor server |

When SPEC says "`shared`", read `:core`; when it says "`composeApp`", read `:app:shared`.

## How the project is judged

- 40% creativity of the idea
- 40% use of Kotlin Multiplatform and the share of Kotlin code in common source sets
- 20% alignment with Kotlin coding conventions

Every decision should be checked against these. Concretely: put logic in `commonMain` whenever possible, keep platform code thin, and keep lint at zero warnings.

## Rules

- Everything in the repository is in English: code, comments, UI strings, docs, commit messages.
- Kotlin official code style. Run `./gradlew ktlintFormat` (or the configured formatter) and `./gradlew check` before saying a task is done. Fix warnings instead of suppressing them.
- Platform code: interface in `commonMain`, implementations in platform source sets, `expect fun` only for factories. Do not add `expect class` unless there is no other way.
- No business logic in composables. One view model per screen exposing `StateFlow<UiState>`.
- No DI framework. Use one `AppContainer` per platform with constructor injection.
- Request/response models live in `:shared` and are used by both apps and the server. Do not duplicate them in `:server`.
- Never hardcode AI model names or API keys. Read them from environment variables (see SPEC 3.5).
- Audio is WAV, 16 kHz, mono, 16-bit on every platform (SPEC 3.2). Do not introduce other formats.
- The AI never computes scores. Scores and evidence validation are done in shared code (SPEC 5.1, 5.2).
- Every function in `shared` that contains logic gets a test in `commonTest`.
- Do not add libraries beyond SPEC 3.1 without saying why in the PR/commit message.
- Keep the server in `AI_MODE=mock` by default so it runs without keys.

## Commands

```bash
./gradlew :app:desktopApp:run             # desktop app
./gradlew :server:run                     # server (mock mode unless AI_MODE=live)
./gradlew ktlintFormat                    # auto-format
./gradlew check                           # ktlint, detekt, Android lint, tests (JVM, Android host, iOS simulator)
# iOS: open app/iosApp/iosApp.xcodeproj in Xcode and run on a simulator
./gradlew :app:androidApp:installDebug   # Android (emulator running)
scripts/code-share.sh                     # Kotlin lines per source set, for the README
```

## Workflow

Work milestone by milestone (SPEC 13). At the start of a milestone, list the tasks you plan and the files you will touch. At the end, report what was done, what was skipped, and the result of `./gradlew check`.
