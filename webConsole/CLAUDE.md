# Web console

```text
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

## Development
- State lives in plain Kotlin stores (StateFlow / cold Flow), React components only render it
  (`useStateFlow`, `useFlow`). New screen = route in `ConsoleRoute` + branch in `ConsoleScreen` (`ui/App.kt`) + store if needed.
- kotlin-wrappers BOM `2026.6.1` is the last one built with Kotlin 2.3.x; newer need Kotlin 2.4 — upgrade together.
  Missing bindings (e.g. MUI `createTheme`) are declared as own `external`s (`ui/theme/createTheme.kt`).
- Run locally: `FIREBASE_ENV=dev ./gradlew :webConsole:jsBrowserDevelopmentRun` (dev server, http://localhost:8080).
- Optimized bundle targeting dev: `FIREBASE_ENV=dev ./gradlew :webConsole:jsBrowserDistribution` → `webConsole/build/dist/js/productionExecutable`.
- Deploy: CI (`.github/workflows/deploy.yml`) — push to `develop` → https://gma-gonki-test.web.app, `master` → https://gma-gonki.web.app. Manual dev deploy: `./deploy-console-dev.sh`.
- Sign-in: email/password only. Google sign-in needs the Google provider in the project's Auth
  (`AUTH_IDPS` in `scripts/firebase-setup/env/*.conf`) plus a button calling `signInWithPopup`.
- Adding npm dependencies changes `kotlin-js-store/yarn.lock`: run `./gradlew kotlinUpgradeYarnLock` and include it in the next requested commit.
