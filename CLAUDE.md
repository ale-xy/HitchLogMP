# HitchlogMP — Developer Guide

## Project Overview

**Kotlin Multiplatform** mobile/web app for logging hitchhiking race activity during Guild competitions. Records lifts, walks, checkpoints, rest periods, and race events in real time. Syncs via Firebase Firestore.

**Platforms:** Android (API 24+), iOS (Arm64, X64, Simulator), Web (JS)

See [the version catalog](gradle/libs.versions.toml) for Kotlin and dependency versions.

## Module guides

Read the relevant guide before editing a module. Run commands from the repository root unless indicated.

- [shared](shared/CLAUDE.md) — KMP domain, repositories, persistence and time zones.
- [composeApp](composeApp/CLAUDE.md) — Android, iOS and JS app, Compose UI, navigation and export.
- [webConsole](webConsole/CLAUDE.md) — Kotlin/JS, React and MUI for organizers and judges.
- [functions](functions/CLAUDE.md) — TypeScript Cloud Functions outside Gradle.

Dependency direction: `:composeApp → :shared`, `:webConsole → :shared`. `:shared` must never depend on
`:composeApp`/`:webConsole`, Compose, React or resources (see `docs/RACE_SERVICE_ARCHITECTURE.md`).

- Package names are unchanged by the split (`org.gmautostop.hitchlogmp.domain/data` live in `:shared`).
- Data-source internals (`FirestoreRepository`, Firestore DTOs) are `internal`; consumers use `Repository` via Koin.
- New domain/data code goes to `:shared`; UI-only types (e.g. `SortConfig`/`SortPreferences`) stay in `:composeApp`.

## Race service — progress tracking

Work on the race service (web console, races, legends, judging) follows `docs/RACE_SERVICE_ARCHITECTURE.md`.
Progress is tracked in `docs/ROADMAP.md`:
- Before starting a task, read `docs/ROADMAP.md`, find the task, set it to 🔄 with the branch name.
- When done, set ✅ with the date and a one-line summary (what was done, what is left), and add a line to the log at the bottom.
- If the task changes scope or decisions, update `docs/RACE_SERVICE_ARCHITECTURE.md` too.

## Development

**Code Style:** Kotlin official, JVM 17, shared code in `commonMain`

Keep `commonMain` platform-independent. Put platform-specific logic, SDK calls, UI and dependencies
in the corresponding source sets (`jsMain`, `androidMain`, `iosMain`, or `mobileMain` for Android and iOS).
Use `expect`/`actual` or platform-neutral interfaces for shared behavior. Keep APIs used by only one
platform in its source set. Avoid platform checks in common code and stubs on unrelated platforms.

Use available skills relevant to the task.
Use explicit backing fields only for simple type narrowing. Omit the field type.

```kotlin
val state: StateFlow<T>
    field = MutableStateFlow(value)
```

Use a separate private property for transformations such as `receiveAsFlow()`, `asSharedFlow()`
and `asStateFlow()`. Avoid explicit backing fields for computed and delegated properties.

## Firebase and deployment

- Read [Firestore](docs/FIRESTORE.md) before changing queries, schema or rules. Rules must allow the entire query.
  Keep new collections closed until rules and tests are in place.
- Read [Deployment](docs/DEPLOYMENT.md) for environment setup, CI, secrets and releases.
- Never commit `hitchlog-release.jks` or `local.properties`.
- Pass `--project dev` or `--project prod` explicitly. CI deploys rules, indexes and functions to dev on pushes to `develop`.
  Verify in dev before deploying these manually to prod.
  Never test the real billing kill switch in production.
- Web builds default to production. Set `FIREBASE_ENV=dev` for development.
  Android debug falls back to production without `composeApp/src/debug/google-services.json`.

## Tests

- Batch related edits and run the smallest relevant test suite once before handoff. Run tests
  earlier when diagnosing a specific failure. Run the full suite for changes that cut across
  modules or when the task or project requires it.
- In Codex, delegate each test batch to the `test_runner` agent using `gpt-6-luna` with `low`
  reasoning effort. Pass the exact commands and working directory without additional task history
  when supported. If the custom agent is unavailable, spawn a test-only subagent with the same
  model and effort. If delegation is unavailable, run the commands directly with bounded output.
- Report the commands, outcomes, and relevant failure lines. Keep full logs out of the chat.

- Tests: `./gradlew :shared:testDebugUnitTest :shared:jsTest :composeApp:testDebugUnitTest :composeApp:jsTest :webConsole:jsTest`
  (`jsTest` runs in headless Chrome). On JS named zones (`TimeZone.of`) need the js-joda database: tests
  call `loadTimeZoneDatabase()` (a test helper in `:shared` and `:composeApp`) first, as `main()` does in the apps.
- Firestore rules tests: `cd firestore-tests && npm install && npm test` (needs Java 21+, starts the Firestore emulator)
- Cloud Functions (`functions/`, TypeScript — not a Gradle module): `cd functions && npm test`, `npm run test:emulator`

## Git

After completing implementation, immediately run `git add composeApp/src/ shared/ webConsole/` (plus any changed build files: `settings.gradle.kts`, `gradle/libs.versions.toml`, `*/build.gradle.kts`) and show `git status --short`. Never commit unless requested.
