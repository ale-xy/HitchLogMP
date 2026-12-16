# Firestore

## Firestore Structure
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
  ├── publicParticipants/{pid}
  └── publishedChronicles/{participantId} → public crew chronicle snapshot
```
- Logs: query by `userId`, order by `creationTime DESC`
- Records: order by `timestamp ASC`

## Queries and access

**Firebase:** Every query must be allowed by the rules as a whole: logs by `userId` / `memberUids array-contains` / `raceId` (arbiter); races by `createdBy` / `arbiters`; `publicRaces/{id}` — get without sign-in; collection group `members` by `uid == me` («Мои гонки»)

**Firestore rules:** `firestore.rules` (tests in `firestore-tests/`, `rules.test.js` + `races.test.js`).
Personal logs, records and history are owner-only (`userId`); race chronicles — members (`memberUids`) write, members + race arbiters read; records are soft-deleted, history is append-only.
Races: «managers» = creator (`createdBy`) + `arbiters` write races and subcollections; participants (membership `races/{id}/members/{uid}`) read the race, checkpoints and published list; participant uids are never in the race document; races are never public — the public page reads the snapshot `publicRaces/{raceId}` (everyone reads; managers write while `publicPage`, rebuilt by `RaceRepository` after each change); crew phone (`private/contact`) — managers only.
Accounts get into `arbiters`/`memberUids`/`members` only by invite code (managers-only `races/{id}/private/linkProof` → existing `userCodes/{code}`, checked with `getAfter`; the code never goes into documents participants or the public read), anonymous accounts can't have codes.
Full table: `docs/RACE_SERVICE_ARCHITECTURE.md` §5.9.
`roles/{uid}` is readable only by its owner and is never written by clients — roles are set in the Firebase Console or via Admin SDK.
Any new collection is closed until rules and tests are added.
Published chronicle snapshots are looked up by participant ID after the race's server-managed publication marker. Reads also require `publicPage` and a matching publication generation. Server code writes the snapshots and publication metadata. After `chroniclesPublishedAt`, linked race chronicles are read-only for both crew members. Record and history writes, metadata edits that affect how records are shown, and new race links are denied. Member synchronization and the derived date cache remain writable under existing checks. Personal chronicles use their usual owner permissions.
CI deploys rules and indexes to dev on pushes to `develop`. For manual rules deployment, verify in dev first: `firebase deploy --only firestore:rules --project dev`, then `--project prod` (aliases in `.firebaserc`; the default project is dev).
`scripts/firebase-setup/setup.sh --env prod|dev --check --only rules` shows whether the deployed rules match the file.

## Rules tests

- Firestore rules tests: `cd firestore-tests && npm install && npm test` (needs Java 21+, starts the Firestore emulator)
