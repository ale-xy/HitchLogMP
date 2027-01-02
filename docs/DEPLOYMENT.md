# CI/CD & Deployment

## Firebase projects
| Env | Project | Branch | Hosting sites (`.firebaserc` targets) |
|---|---|---|---|
| prod | `hitchlogmp` | `master` | `prod` → `hitchlog`, `console-prod` → `gma-gonki` |
| dev | `hitchlogmp-dev` | `develop` | `dev` → `hitchlog-test`, `console-dev` → `gma-gonki-test` |

- `.firebaserc` aliases: `dev`, `prod`; `default` is dev. Always pass `--project dev|prod` explicitly.
- Old dev sites `hitchlog-dev` / `gma-gonki-dev` stay in the prod project (site IDs can't move or be reused); they only redirect to the `-test` sites and are no longer `.firebaserc` targets.
- Project setup (APIs, billing budget, Pub/Sub, Storage, Hosting sites, Auth, organizer) is scripted: `scripts/firebase-setup/setup.sh --env prod|dev --check` (read-only) / `--apply`. See `scripts/firebase-setup/README.md` for what stays manual.
- Web build target project (app and console): `FIREBASE_ENV=dev|prod` (default `prod`) picks `FirebasePublicConfig.dev/prod` and the matching secrets (`firebase.dev.*` keys in `local.properties` for dev). Shared webpack logic: `scripts/web/firebase-env.js`.
- Android debug builds use dev when `composeApp/src/debug/google-services.json` exists (app `org.gmautostop.hitchlogmp.debug` in `hitchlogmp-dev`, not in git; download command and SHA registration in `scripts/firebase-setup/README.md`), otherwise prod. The Google sign-in client follows (`GOOGLE_SERVER_CLIENT_ID` in `composeApp/build.gradle.kts`). Release builds and iOS use prod.

## Before merging into master

Backward compatibility is a required release check. People who have not updated the app
must still be able to use their chronicles after the release.

- [ ] Run the currently released app version against the proposed backend and Firestore
  rules in dev or an isolated test environment. If necessary, build the released tag
  with only the Firebase target changed. Use isolated test accounts and data.
- [ ] Sign in, open existing personal and race chronicles, and create, edit and delete
  records where permitted. Verify offline changes sync after reconnecting and reopening.
- [ ] Open a chronicle updated by the new client in the old version. Save a permitted
  change, then reopen it in the new client. Check for lost fields, missing history,
  silent write failures and changes to access restrictions.
- [ ] Record the old app version, backend revision, environment and results in the release PR.
  Do not merge into `master` if verification is incomplete or a regression remains.

## Web Deployment
- CI: `.github/workflows/deploy.yml`, unit tests first, then by branch:
  - push to `develop` → dev project: app (development build) https://hitchlog-test.web.app, console https://gma-gonki-test.web.app, Firestore rules + indexes, Cloud Functions;
  - push to `master` → prod project: app https://hitchlog.web.app and console https://gma-gonki.web.app **only**. Firestore rules, indexes and functions go to prod by hand, after they ran in dev.
- CI signs in to Google Cloud without keys (Workload Identity Federation): service account `github-deploy@<project>`, trusted only for this repository and the project's branch. Set up and checked by `setup.sh --only ci`; GitHub environments `dev` / `prod` hold variables `GCP_WIF_PROVIDER`, `GCP_SERVICE_ACCOUNT` (from the `ci` section's INFO output). Missing permission in a deploy → add a role to `CI_ROLES` / `CI_ACT_AS` in `env/*.conf`, then `--apply --only ci`.
- Manual: `./deploy-dev.sh` (dev project → https://hitchlog-test.web.app), `./deploy-prod.sh` (prod), `./deploy-both.sh` (both, one after another)
- Console: `./deploy-console-dev.sh` (dev project → https://gma-gonki-test.web.app)

## Android Release (Tag-triggered)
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

## GitHub Secrets Required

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

## Firestore rules and Cloud Functions

See [Firestore](FIRESTORE.md) and [Cloud Functions](../functions/CLAUDE.md) for manual deployment commands. Deploy to dev first.

## Cloud Tasks

Before the first deployment, an administrator provisions the existing publication account
as described in [functions/README.md](../functions/README.md#права), then runs
`scripts/firebase-setup/publication-tasks.sh --env dev --apply` once. Review IAM changes
before applying. The script enables Cloud Tasks and Eventarc, creates the regional queue,
allows the publisher to sign requests as itself and delete obsolete tasks, and configures
Eventarc delivery. It grants the dev deploy identity access to manage this queue's settings
and policy. The existing deploy identity also needs actAs on the publisher and permission to
set the invoker policy on the new Cloud Run service. Use the normal setup.sh CI section
for actAs. The Firebase CLI configures queue enqueue and function invocation for
`publish-chronicles@` during deployment. No public task endpoint is required.

Merge into develop for CI deployment. Check a new dev race with a future deadline,
reschedule it, verify a single current task, the write cutoff, the published generation
and public directory. Existing races are reconciled on the next hourly sweep.
The emulator suite uses a fake queue and disables automatic publication triggers for its
fixtures. Real IAM, Eventarc and Cloud Tasks delivery require the dev check.
Provision prod separately only after dev verification.

### Dev callable functions

After creating the dev CI account, an administrator runs
`scripts/firebase-setup/dev-callable-iam.sh --env dev --apply` once. Omit `--apply`
to verify the role and binding. This grants github-deploy permission to read and
change IAM policies on **every Cloud Run service in dev**, including internal
services. Keep this provisioning step outside CI. Production is unchanged.

Firebase CLI configures invoker access on first deployment. A failed IAM update
can leave a function deployed but unreachable, and later deploys can skip it.
After deployment, `scripts/firebase-setup/check-dev-callables.sh` discovers the
built callable exports and sends a request without the required data field.
The Firebase SDK rejects it before invoking application code. Expect HTTP 400
with INVALID_ARGUMENT. HTTP 403 can indicate missing Cloud Run invoker access.
Inspect the affected service before granting public invocation. Only client
callables should accept these requests. Verify user permissions separately.
