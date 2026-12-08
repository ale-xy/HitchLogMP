# Open Items

_Compiled: 2026-11-27, from `done/architecture-review-status.md` and `done/modularization-proposal.md`, checked against the current code._

---

## Technical debt

### Moscow time is only applied on export — HIGH
Competition rules require chronicle times in Moscow time (UTC+3). Records are still stored and displayed in device-local time (`Utils.kt` — `toTimestamp()` uses `TimeZone.currentSystemDefault()`). CSV/HTML/XLSX exporters convert to `Europe/Moscow` at export time, but the in-app chronicle shows local time.

**Decide:** convert on display as well, or keep storage local and treat export as the source of truth.

### `getRecord()` is a one-shot cache read — MEDIUM
`FirestoreRepository.getRecord()` (`FirestoreRepository.kt:217`) does `.get(Source.CACHE)`, while `getLog()` / `getLogRecords()` / `getRecordHistory()` use real-time `.snapshots`. EditRecordScreen won't reflect changes made elsewhere while editing, and fails if the record isn't cached.

**Fix:** switch to `.snapshots`, or document why a one-shot read is intended.

### Timestamp nanoseconds always zero — LOW
`LocalDateTime.toTimestamp()` / `Instant.toTimestamp()` in `Utils.kt` always pass `nanoseconds = 0`. Collision resolution in `getNextTime()` now shifts by whole minutes (`addMinute()`), so this may be intentional.

**Fix:** preserve nanos, or add a comment documenting minute precision as intentional.

---

## Features not yet built

### Checkpoint info / control marks
Design spec: `CHECKPOINT_INFO_SCREEN_DESIGN.md` + `CheckpointInfoScreen.html`. Needs `Screen.CheckpointInfo` route, `CheckpointMark` model (or JSON in `text` as interim), and the screen itself.

### Email verification gate
`sendEmailVerification()` is called on registration, but there is no screen that blocks unverified users (re-send, reload, poll `isEmailVerified`).

### Race / checkpoint / participant data
New domain vertical (Race, Checkpoint, Participant models + repository + screens). Pure Kotlin, fits in `:composeApp`.

### GPS location
Needs `expect/actual` bridges (`FusedLocationProviderClient` on Android, `CLLocationManager` on iOS) plus runtime permissions. Background tracking would need an Android foreground service.

### Photos
Needs platform photo pickers (`PickVisualMedia` / `PHPickerViewController`), Firebase Storage, and image loading (Coil KMP).

### Phone auth (optional)
Platform-specific verification callbacks; considered low value vs. complexity. Do last or skip.

---

## Deferred architecture decision

### `:platform` module
When GPS/photos are started, consider extracting a thin `:platform` KMP module (no Compose dependency) holding the `expect/actual` hardware bridges (`LocationProvider`, `PhotoPicker`, `PhoneAuthHandler`). Everything else stays in `:composeApp`. Don't create feature modules until a feature's scope and data model are stable. Export ended up pure common Kotlin, so it doesn't need this module.
