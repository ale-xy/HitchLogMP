#!/usr/bin/env bash
# Tests of FirestoreRaceRepository on the Firestore + Auth emulators (:shared:jsBrowserEmulatorTest,
# classes *EmulatorTest in shared/src/jsTest). Starts the emulators of the demo project with the real
# firestore.rules (ports: firebase.emulator-tests.json), runs the tests in headless Chrome and
# stops the emulators. Needs the Firebase CLI and Java 21+ (the emulators), Chrome (Karma).
#
#   shared/emulator-tests/run.sh            # all emulator tests
#   shared/emulator-tests/run.sh --info     # extra arguments go to Gradle
# (--tests does not narrow the run: the build script's include pattern is added to it.)
set -euo pipefail
cd "$(dirname "$0")/../.."

gradle_args=""
for arg in "$@"; do gradle_args+=" $(printf '%q' "$arg")"; done

exec firebase emulators:exec \
  --config firebase.emulator-tests.json \
  --only firestore,auth \
  --project demo-hitchlogmp \
  "./gradlew :shared:jsBrowserEmulatorTest$gradle_args"
