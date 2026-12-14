# Shared domain and data

```text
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
```

## Domain Model
- **HitchLog:** id, userId, raceId, teamId, name, creationTime, timeZone (IANA id, optional — null = device zone),
  participantId?, memberUids[] — race chronicle when raceId is not empty (personal chronicles: raceId "", no members)
- **Races (stage 2, `domain/model/race/`):** Race (stored status DRAFT/PUBLISHED/CLOSED, startAt, controlEndsAt, legend,
  arbiters + arbiterInfo{name, contact}; no participant uids), RaceMembership (`races/{id}/members/{uid}`), Checkpoint, Participant/CrewMember, ParticipantContact (phone),
  PublicParticipant, UserProfile, invite code (`domain/logic/InviteCode.kt`). RUNNING/JUDGING are derived:
  `effectiveStatus(race, now)`, `controlEndsAt()` in `domain/logic/RaceTiming.kt`.
  Repositories: `RaceRepository`, `ProfileRepository` (impl. `data/race/`, shared flow helpers `data/FirestoreFlows.kt`)
- **HitchLogRecord:** id, time (LocalDateTime), type, text
- **Record types:** START, LIFT, GET_OFF, WALK, WALK_END, CHECKPOINT, MEET, REST_ON, REST_OFF, OFFSIDE_ON, OFFSIDE_OFF, FINISH, RETIRE, FREE_TEXT

## Chronicle time

- `getNextTime()` handles timestamp collisions (adds 1 second if same minute), in the chronicle's zone
- **Time zones:** Firestore stores moments (Timestamp). `HitchLogRecord.time` (LocalDateTime) is wall-clock
  time in the chronicle's zone — `HitchLog.chronicleTimeZone` (`timeZone` field; old chronicles without it use
  the device zone, no data migration). All conversions take the zone explicitly (`Utils.kt`, `domain/logic/ChronicleTimeZone.kt`);
  never use `TimeZone.currentSystemDefault()` for chronicle times. New chronicles get the device zone; the zone is
  changed on the EditLog screen and changes only how times are shown. Moscow for race chronicles — stage 2.

## Firestore

Read [Firestore](../docs/FIRESTORE.md) before changing persistence or queries.

- Snapshot listeners (`authenticatedSnapshot` in `FirestoreRepository`) re-subscribe on PERMISSION_DENIED with a
  bounded backoff (`data/RetryWithBackoff.kt`: 0.25 s doubling to 4 s, 10 retries ≈ 28 s, then the error goes to the
  UI as before). Needed because rules check the log document: a listener on a new log's records can reach the server
  before the log write (also after offline). Other errors are not retried.

## Integration tests

- `FirestoreRaceRepository` on the emulators: `shared/emulator-tests/run.sh` (Firebase CLI, Java 21+, Chrome) — starts
  Firestore + Auth emulators (`firebase.emulator-tests.json`, ports 8180/9199, demo project, real `firestore.rules`) and
  runs `:shared:jsBrowserEmulatorTest`: jsTest classes `*EmulatorTest`, excluded from `:shared:jsTest`. Each test user is
  its own Firebase app signed in to the Auth emulator; seeding/checks go through an admin app with the emulator's `owner` token
