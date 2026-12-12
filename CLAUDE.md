# HitchlogMP — Developer Guide

## Project Overview

**Kotlin Multiplatform** mobile/web app for logging hitchhiking race activity during Guild competitions. Records lifts, walks, checkpoints, rest periods, and race events in real time. Syncs via Firebase Firestore.

**Platforms:** Android (API 24+), iOS (Arm64, X64, Simulator), Web (JS)

**Tech Stack:** Kotlin 2.0.21 | Compose Multiplatform 1.6.11 | Firebase (GitLive SDK 2.4.0) | Koin 4.0.0 | Navigation 2.8.0-alpha10

---

## Race service — progress tracking

Work on the race service (web console, races, legends, judging) follows `docs/RACE_SERVICE_ARCHITECTURE.md`.
Progress is tracked in `docs/ROADMAP.md`:
- Before starting a task, read `docs/ROADMAP.md`, find the task, set it to 🔄 with the branch name.
- When done, set ✅ with the date and a one-line summary (what was done, what is left), and add a line to the log at the bottom.
- If the task changes scope or decisions, update `docs/RACE_SERVICE_ARCHITECTURE.md` too.

---

## Architecture

### Module Structure
```
:shared        KMP library (Android, iOS, JS) — domain + data, no UI
:composeApp    Compose Multiplatform app — UI, ViewModels, navigation, export, platform entry points
:webConsole    Web console for organizers/judges — Kotlin/JS + React + MUI (kotlin-wrappers), JS only
```
Dependency direction: `:composeApp → :shared`, `:webConsole → :shared`. `:shared` must never depend on
`:composeApp`/`:webConsole`, Compose, React or resources (see `docs/RACE_SERVICE_ARCHITECTURE.md`).

```
shared/src/
  commonMain/kotlin/org/gmautostop/hitchlogmp/
    domain/     # Models, Repository, Response, AppError, User, RaceLogic, RecordTime, HistoryDataBuilder
    data/       # AuthService, FirestoreRepository (internal), DTOs (internal), FirestoreSyncTracker, LastOpenedLogPreferences
    di/         # dataModule — Koin bindings for the data layer
    Utils.kt    # Timestamp/LocalDateTime conversions, date/time formats
    FirebasePublicConfig.kt    # public Firebase values of prod/dev (shared by app and console)
    FirestorePendingWrites.kt  # expect awaitFirestorePendingWrites()
  commonTest/   # Domain unit tests (RaceLogic, RecordTime)
  androidMain/ iosMain/ jsMain/  # actuals for awaitFirestorePendingWrites
composeApp/src/
  commonMain/kotlin/org/gmautostop/hitchlogmp/
    di/         # appModule (ViewModels, formatters, SortPreferences), initKoin = dataModule + appModule + platformModule
    export/     # ChronicleFormatter, FileSaver, createZipArchive (expect)
    ui/         # Screens, ViewModels, Navigation
    ui/timezone/  # TimeZoneNames (expect/actual: names + collator — Android ICU, iOS NSTimeZone/NSString, JS Intl) + pure option/label/search functions (TimeZoneOptions, TimeZoneSearch);
                  # name and sort language come from the time_zone_names_language string resource (UI language, not the device locale)
  androidMain/  # Android entry point
  iosMain/      # iOS entry point
  jsMain/       # Web entry point
webConsole/
  src/jsMain/kotlin/org/gmautostop/hitchlogmp/console/
    main.kt, ConsoleFirebase.kt   # entry point; Firebase init (FIREBASE_ENV, secrets from webpack)
    Strings.kt  # ALL user-visible strings (Russian) — components never hardcode text
    di/         # consoleModule, initKoin = dataModule + consoleModule, inject<T>() for components
    session/    # ConsoleAuth (seam over AuthService), SessionStore, SignInStore — plain Kotlin + StateFlow
    logs/       # LogListState/LogListItem mapping, LogListStore (cold flow from Repository)
    routing/    # ConsoleRoute (hash URLs, #/logs), Router
    ui/         # React components (FC), hooks useStateFlow/useFlow, theme
  src/jsTest/   # state/mapping tests (Karma + ChromeHeadless)
  src/jsMain/resources/index.html
```
- Package names are unchanged by the split (`org.gmautostop.hitchlogmp.domain/data` live in `:shared`).
- Data-source internals (`FirestoreRepository`, Firestore DTOs) are `internal`; consumers use `Repository` via Koin.
- New domain/data code goes to `:shared`; UI-only types (e.g. `SortConfig`/`SortPreferences`) stay in `:composeApp`.
- Tests: `./gradlew :shared:testDebugUnitTest :shared:jsTest :composeApp:testDebugUnitTest :composeApp:jsTest :webConsole:jsTest`
  (`jsTest` runs in headless Chrome). On JS named zones (`TimeZone.of`) need the js-joda database: tests
  call `loadTimeZoneDatabase()` (a test helper in `:shared` and `:composeApp`) first, as `main()` does in the apps.
- Firestore rules tests: `cd firestore-tests && npm install && npm test` (needs Java 21+, starts the Firestore emulator)
- `FirestoreRaceRepository` on the emulators: `shared/emulator-tests/run.sh` (Firebase CLI, Java 21+, Chrome) — starts
  Firestore + Auth emulators (`firebase.emulator-tests.json`, ports 8180/9199, demo project, real `firestore.rules`) and
  runs `:shared:jsBrowserEmulatorTest`: jsTest classes `*EmulatorTest`, excluded from `:shared:jsTest`. Each test user is
  its own Firebase app signed in to the Auth emulator; seeding/checks go through an admin app with the emulator's `owner` token
- Cloud Functions (`functions/`, TypeScript — not a Gradle module): `cd functions && npm test`, `npm run test:emulator`

### Web console (`:webConsole`)
- State lives in plain Kotlin stores (StateFlow / cold Flow), React components only render it
  (`useStateFlow`, `useFlow`). New screen = route in `ConsoleRoute` + branch in `ConsoleScreen` (`ui/App.kt`) + store if needed.
- kotlin-wrappers BOM `2026.6.1` is the last one built with Kotlin 2.3.x; newer need Kotlin 2.4 — upgrade together.
  Missing bindings (e.g. MUI `createTheme`) are declared as own `external`s (`ui/theme/createTheme.kt`).
- Run locally: `FIREBASE_ENV=dev ./gradlew :webConsole:jsBrowserDevelopmentRun` (dev server, http://localhost:8080).
- Production bundle: `FIREBASE_ENV=dev ./gradlew :webConsole:jsBrowserDistribution` → `webConsole/build/dist/js/productionExecutable`.
- Deploy: CI (`.github/workflows/deploy.yml`) — push to `develop` → https://gma-gonki-test.web.app, `master` → https://gma-gonki.web.app. Manual dev deploy: `./deploy-console-dev.sh`.
- Sign-in: email/password only. Google sign-in needs the Google provider in the project's Auth
  (`AUTH_IDPS` in `scripts/firebase-setup/env/*.conf`) plus a button calling `signInWithPopup`.
- Adding npm dependencies changes `kotlin-js-store/yarn.lock`: run `./gradlew kotlinUpgradeYarnLock` and commit it.

### Domain Model
- **HitchLog:** id, userId, raceId, teamId, name, creationTime, timeZone (IANA id, optional — null = device zone),
  participantId?, memberUids[] — race chronicle when raceId is not empty (personal chronicles: raceId "", no members)
- **Races (stage 2, `domain/model/race/`):** Race (stored status DRAFT/PUBLISHED/CLOSED, startAt, controlEndsAt, legend,
  arbiters + arbiterInfo{name, contact}; no participant uids), RaceMembership (`races/{id}/members/{uid}`), Checkpoint, Participant/CrewMember, ParticipantContact (phone),
  PublicParticipant, UserProfile, invite code (`domain/logic/InviteCode.kt`). RUNNING/JUDGING are derived:
  `effectiveStatus(race, now)`, `controlEndsAt()` in `domain/logic/RaceTiming.kt`.
  Repositories: `RaceRepository`, `ProfileRepository` (impl. `data/race/`, shared flow helpers `data/FirestoreFlows.kt`)
- **HitchLogRecord:** id, time (LocalDateTime), type, text
- **Record types:** START, LIFT, GET_OFF, WALK, WALK_END, CHECKPOINT, MEET, REST_ON, REST_OFF, OFFSIDE_ON, OFFSIDE_OFF, FINISH, RETIRE, FREE_TEXT

### Firestore Structure
```
logs/{logId} → HitchLog fields (+ raceId, participantId, memberUids for race chronicles)
  └── records/{recordId} → FirestoreHitchLogRecord
        └── history/{historyId}
roles/{uid}                        organizer: bool (Console / Admin SDK only)
users/{uid}                        displayName, inviteCode (owner only)
userCodes/{code}                   uid, displayName (get by code, no list)
races/{raceId}                     FirestoreRace (createdBy, arbiters, arbiterInfo, status, legend, ...) — no participant uids
  ├── members/{uid}                uid, raceId, participantId (membership; that uid + managers)
  ├── private/linkProof            uid, code (managers only)
publicRaces/{raceId}               public page snapshot: race, legend, checkpoints, published list (no uids)
  ├── checkpoints/{cpId}
  ├── participants/{pid}           members[], memberUids[]
  │     └── private/contact        phone (race managers only)
  └── publicParticipants/{pid}
```
- Logs: query by `userId`, order by `creationTime DESC`
- Records: order by `timestamp ASC`
- Snapshot listeners (`authenticatedSnapshot` in `FirestoreRepository`) re-subscribe on PERMISSION_DENIED with a
  bounded backoff (`data/RetryWithBackoff.kt`: 0.25 s doubling to 4 s, 10 retries ≈ 28 s, then the error goes to the
  UI as before). Needed because rules check the log document: a listener on a new log's records can reach the server
  before the log write (also after offline). Other errors are not retried.
- `getNextTime()` handles timestamp collisions (adds 1 second if same minute), in the chronicle's zone
- **Time zones:** Firestore stores moments (Timestamp). `HitchLogRecord.time` (LocalDateTime) is wall-clock
  time in the chronicle's zone — `HitchLog.chronicleTimeZone` (`timeZone` field; old chronicles without it use
  the device zone, no data migration). All conversions take the zone explicitly (`Utils.kt`, `domain/logic/ChronicleTimeZone.kt`);
  never use `TimeZone.currentSystemDefault()` for chronicle times. New chronicles get the device zone; the zone is
  changed on the EditLog screen and changes only how times are shown. Moscow for race chronicles — stage 2.

### Navigation
`Screen` sealed interface: Auth, LogList, EditLog, Log, EditRecord

### ViewModels
All use `ViewState<T>`: Loading, Show(value), Error(error)
- `AuthViewModel`, `LogListViewModel`, `EditLogViewModel`, `HitchLogViewModel`, `RecordViewModel`
- Date format: `dd.MM.yyyy`, Time format: `HH:mm`

---

## Development Guidelines

**Code Style:** Kotlin official, JVM 17, shared code in `commonMain`

**Strings:** Use `stringResource(Res.string.*)` — never hardcode. Include `contentDescription` for all icons/images.

**Firebase:** Every query must be allowed by the rules as a whole: logs by `userId` / `memberUids array-contains` / `raceId` (arbiter); races by `createdBy` / `arbiters`; `publicRaces/{id}` — get without sign-in; collection group `members` by `uid == me` («Мои гонки»)

**Firestore rules:** `firestore.rules` (tests in `firestore-tests/`, `rules.test.js` + `races.test.js`). Personal logs, records and history are owner-only (`userId`); race chronicles — members (`memberUids`) write, members + race arbiters read; records are soft-deleted, history is append-only. Races: «managers» = creator (`createdBy`) + `arbiters` write races and subcollections; participants (membership `races/{id}/members/{uid}`) read the race, checkpoints and published list; participant uids are never in the race document; races are never public — the public page reads the snapshot `publicRaces/{raceId}` (everyone reads; managers write while `publicPage`, rebuilt by `RaceRepository` after each change); crew phone (`private/contact`) — managers only. Accounts get into `arbiters`/`memberUids`/`members` only by invite code (managers-only `races/{id}/private/linkProof` → existing `userCodes/{code}`, checked with `getAfter`; the code never goes into documents participants or the public read), anonymous accounts can't have codes. Full table: `docs/RACE_SERVICE_ARCHITECTURE.md` §5.9. `roles/{uid}` is readable only by its owner and is never written by clients — roles are set in the Firebase Console or via Admin SDK. Any new collection is closed until rules and tests are added. Rules are deployed manually, dev first: `firebase deploy --only firestore:rules --project dev`, then `--project prod` (aliases in `.firebaserc`; the default project is dev). `scripts/firebase-setup/setup.sh --env prod|dev --check --only rules` shows whether the deployed rules match the file.

**Cloud Functions:** `functions/` — TypeScript, firebase-functions v2, Node.js 24, region `europe-west1` (details: `functions/README.md`). `billingKillSwitch` (Pub/Sub `billing-alerts`: unlinks billing at 100% of the budget; runs as `billing-kill-switch@<project>`), `publishChronicles` (hourly; skeleton, not exported/deployed until stage 2). Params live in `functions/.env.<projectId>` (no secrets) and must match `scripts/firebase-setup/env/*.conf`. Billing API is behind `BillingClient`; the emulator uses a fake, never the real API.
- `cd functions && npm install && npm run lint && npm run build && npm test` — lint, build, unit tests
- `cd functions && npm run test:emulator` — kill switch end-to-end on the emulator (demo project, Java 21+)
- Deploy by hand, dev first: `firebase deploy --only functions --project hitchlogmp-dev`. Test the kill switch for real only in dev, never in prod.

**Explicit Backing Fields (Kotlin 2.3+):**

Use the `field` keyword to create a backing field with a different type than the public property. This is perfect for exposing read-only types backed by mutable implementations.

**✅ CORRECT Usage:**
```kotlin
// StateFlow backed by MutableStateFlow
val state: StateFlow<T>
    field = MutableStateFlow(value)

// SharedFlow backed by MutableSharedFlow
val events: SharedFlow<T>
    field = MutableSharedFlow()

// List backed by MutableList
val items: List<String>
    field = mutableListOf()
```

**❌ WRONG - Don't add type annotation to field:**
```kotlin
// ❌ WRONG - field should not have type annotation
val state: StateFlow<T>
    field: MutableStateFlow<T> = MutableStateFlow(value)
```

**❌ WRONG - Don't use with transformations:**
```kotlin
// ❌ WRONG - use traditional backing property instead
val events: Flow<T>
    field = Channel<T>().receiveAsFlow()  // Transformation applied!

// ✅ CORRECT - use traditional backing property
private val _events = Channel<T>()
val events: Flow<T> = _events.receiveAsFlow()
```

**When to use explicit backing fields:**
- ✅ Simple type narrowing (MutableStateFlow → StateFlow)
- ✅ Direct assignment without transformation
- ✅ Same underlying object, different interface

**When NOT to use:**
- ❌ Any transformation (`.receiveAsFlow()`, `.asSharedFlow()`, `.asStateFlow()`)
- ❌ Computed properties
- ❌ Delegated properties

**Git:** After completing implementation, immediately run `git add composeApp/src/ shared/ webConsole/` (plus any changed build files: `settings.gradle.kts`, `gradle/libs.versions.toml`, `*/build.gradle.kts`) and show `git status --short`. Never commit unless requested.

---

## CI/CD & Deployment

### Firebase projects
| Env | Project | Branch | Hosting sites (`.firebaserc` targets) |
|---|---|---|---|
| prod | `hitchlogmp` | `master` | `prod` → `hitchlog`, `console-prod` → `gma-gonki` |
| dev | `hitchlogmp-dev` | `develop` | `dev` → `hitchlog-test`, `console-dev` → `gma-gonki-test` |

- `.firebaserc` aliases: `dev`, `prod`; `default` is dev. Always pass `--project dev|prod` explicitly.
- Old dev sites `hitchlog-dev` / `gma-gonki-dev` stay in the prod project (site IDs can't move or be reused); they only redirect to the `-test` sites and are no longer `.firebaserc` targets.
- Project setup (APIs, billing budget, Pub/Sub, Storage, Hosting sites, Auth, organizer) is scripted: `scripts/firebase-setup/setup.sh --env prod|dev --check` (read-only) / `--apply`. See `scripts/firebase-setup/README.md` for what stays manual.
- Web build target project (app and console): `FIREBASE_ENV=dev|prod` (default `prod`) picks `FirebasePublicConfig.dev/prod` and the matching secrets (`firebase.dev.*` keys in `local.properties` for dev). Shared webpack logic: `scripts/web/firebase-env.js`.
- Android debug builds use dev when `composeApp/src/debug/google-services.json` exists (app `org.gmautostop.hitchlogmp.debug` in `hitchlogmp-dev`, not in git; download command and SHA registration in `scripts/firebase-setup/README.md`), otherwise prod. The Google sign-in client follows (`GOOGLE_SERVER_CLIENT_ID` in `composeApp/build.gradle.kts`). Release builds and iOS use prod.

### Web Deployment
- CI: `.github/workflows/deploy.yml`, unit tests first, then by branch:
  - push to `develop` → dev project: app (development build) https://hitchlog-test.web.app, console https://gma-gonki-test.web.app, Firestore rules + indexes, Cloud Functions;
  - push to `master` → prod project: app https://hitchlog.web.app and console https://gma-gonki.web.app **only**. Firestore rules, indexes and functions go to prod by hand, after they ran in dev.
- CI signs in to Google Cloud without keys (Workload Identity Federation): service account `github-deploy@<project>`, trusted only for this repository and the project's branch. Set up and checked by `setup.sh --only ci`; GitHub environments `dev` / `prod` hold variables `GCP_WIF_PROVIDER`, `GCP_SERVICE_ACCOUNT` (from the `ci` section's INFO output). Missing permission in a deploy → add a role to `CI_ROLES` / `CI_ACT_AS` in `env/*.conf`, then `--apply --only ci`.
- Manual: `./deploy-dev.sh` (dev project → https://hitchlog-test.web.app), `./deploy-prod.sh` (prod), `./deploy-both.sh` (both, one after another)
- Console: `./deploy-console-dev.sh` (dev project → https://gma-gonki-test.web.app)

### Android Release (Tag-triggered)
1. Push tag: `git tag v0.2.0 && git push origin v0.2.0`
2. GitHub Actions builds signed APKs with ProGuard
3. Creates release at: https://github.com/ale-xy/HitchLogMP/releases

**Version format:** `v{MAJOR}.{MINOR}.{PATCH}` → versionCode = `MAJOR * 10000 + MINOR * 100 + PATCH`
- `v0.1.0` → `100`, `v1.2.3` → `10203`, `v2.0.15` → `20015`

**APK variants:** arm64-v8a (modern), armeabi-v7a (older), x86_64 (emulators)

**Local build:**
```bash
export VERSION_NAME="0.2.0" VERSION_CODE="200"
./gradlew :composeApp:assembleRelease
```

### GitHub Secrets Required

**Web deployment** (`deploy.yml`; no service account keys — see WIF above):
- `FIREBASE_WEB_API_KEY` - Browser key (HTTP referrer restrictions), `FIREBASE_GCM_SENDER_ID`:
  prod — repository secrets (`FIREBASE_GCM_SENDER_ID` = `869765129540`); dev — secrets of the `dev` environment (dev project's values)
- Environment variables (not secrets) `GCP_WIF_PROVIDER`, `GCP_SERVICE_ACCOUNT` in environments `dev` and `prod`

**Android release:**
- `ANDROID_KEYSTORE_BASE64` - Base64-encoded `hitchlog-release.jks`
- `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`
- `FIREBASE_API_KEY` - Android key (SHA fingerprint restrictions)
- `FIREBASE_GCM_SENDER_ID` = `869765129540`
- `FIREBASE_APPLICATION_ID` - Android app ID

**Firebase config architecture:**
- Public values (authDomain, projectId, storageBucket) in `FirebasePublicConfig.kt` in `:shared` (committed)
- Secret values (apiKey, gcmSenderId, applicationId) in `local.properties` (local) or GitHub Secrets (CI)
- Platform-specific: Web uses `FIREBASE_WEB_API_KEY`, Android uses `FIREBASE_API_KEY`

**Security:**
- Never commit `hitchlog-release.jks` or `local.properties`
- Backup keystore securely - required for all future app updates
- Release keystore SHA-1: `BC:7D:B1:1F:A8:C7:98:C1:B2:27:7B:87:62:A0:44:0B:88:5E:8D:94`
- Must be registered in Firebase Console for Android app authentication

---

## Skills

Use the appropriate skill when working on specific aspects of the codebase:

**Architecture & Structure:**
- `android-module-structure` — module layout, dependency rules, Gradle conventions
- `kotlin-project-modularization` — module boundaries, visibility control
- `kotlin-project-architecture-review` — architecture review, layer boundaries

**Implementation:**
- `kotlin-project-feature-implementation` — implementing/extending features
- `android-presentation-mvi` — ViewModels, State/Action/Event, UI models
- `android-compose-ui` — Composables, recomposition, animations, previews
- `android-navigation` — type-safe navigation, nav graphs
- `android-data-layer` — repositories, data sources, DTOs, mappers
- `android-di-koin` — Koin DI setup and module definitions
- `android-error-handling` — Result wrapper, error types, error flows
- `kotlin-explicit-backing-fields` — Kotlin 2.3+ explicit backing field syntax for read-only/mutable type pairs

**Quality & Maintenance:**
- `kotlin-project-code-review` — code review for architecture, correctness
- `kotlin-project-bugfix` — diagnosing and fixing bugs
- `android-testing` — ViewModel tests, Compose UI tests, test doubles
- `kotlin-kmp-refactor-safety` — safe refactoring discipline

**Platform & Integration:**
- `kotlin-platform-kmp-bridges` — expect/actual, platform-specific code
- `kotlin-ui-compose-multiplatform` — shared UI in Compose Multiplatform
- `kotlin-data-kmp-data-layer` — KMP data layer patterns
