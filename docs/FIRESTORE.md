# Firestore

## Firestore Structure
```
logs/{logId} → HitchLog fields (+ raceId, participantId, memberUids for race chronicles)
  └── records/{recordId} → FirestoreHitchLogRecord
        └── history/{historyId}
chronicleShares/{logId}             Admin-only sharing policy, scoped to log owner and race context
chronicleShareLinks/{token}         Admin-only bearer-token lookup
roles/{uid}                        organizer: bool (Console / Admin SDK only)
users/{uid}                        displayName, inviteCode (owner only)
userCodes/{code}                   uid, displayName (get by code, no list)
races/{raceId}                     FirestoreRace (createdBy, arbiters, arbiterInfo, status, legend, ...) — no participant uids
  ├── members/{uid}                uid, raceId, participantId (membership; that uid + managers)
  ├── private/linkProof            uid, code (managers only)
  ├── checkpoints/{cpId}
  ├── participants/{pid}           members[], memberUids[]
  │     └── private/contact        phone (race managers only)
  ├── publicParticipants/{pid}
  ├── publishedChronicles/{participantId} → public crew chronicle snapshot
  └── publicChronicleDirectory/current → crew IDs in the completed publication generation
publicRaces/{raceId}               public page snapshot: race, legend, checkpoints, published list (no uids)
```
- Logs: query by `userId`, order by `creationTime DESC`
- Records: order by `timestamp ASC`. Необязательные поля `checkpointCode`, `checkpointDescription`, `finishCondition`, `meetNumber`, `meetNames` и `marks[].crewNumber` хранят подписи на момент выбора. В `meetNames` публичные имена разделены переводом строки. Подписи сохраняются в версиях истории и серверном снимке публикации.

## Queries and access

**Firebase:** Every query must be allowed by the rules as a whole: logs by `userId` / `memberUids array-contains` / `raceId` (arbiter); races by `createdBy` / `arbiters`; `publicRaces/{id}` — get without sign-in; collection group `members` by `uid == me` («Мои гонки»)

**Firestore rules:** `firestore.rules` (tests in `firestore-tests/`, `rules.test.js` + `races.test.js`).
Personal logs belong to `userId`. Invited editors may get a specific personal log and read its records and history; race chronicles — members (`memberUids`) write, members + race arbiters read; records are soft-deleted, history is append-only.

The optional `logs/{logId}.lastRecordSync` contains `acceptedAt` (a server timestamp) and the record and history IDs. An updated client writes it together with the record and the new history entry in one batch. Rules check `request.time`, that the record's `lastHistoryId` changed to the marker's history ID, and that the linked history entry is new. This link distinguishes even concurrent writes whose record content is identical. The timestamp exists only on the log; reads and metadata updates do not advance it. A pending timestamp is read using the previous accepted value, if any.

Older clients can still write records and history without the linkage fields, so those writes do not advance the marker. Rules protect an existing marker from omission, including full-document log settings saves sent by older clients. Updated clients save only the editable log settings. Logs without a marker need no migration.
Races: «managers» = creator (`createdBy`) + `arbiters` write races and subcollections; participants (membership `races/{id}/members/{uid}`) read the race, checkpoints and published list; participant uids are never in the race document; races are never public — the public page reads the snapshot `publicRaces/{raceId}` (everyone reads; managers write while `publicPage`, rebuilt by `RaceRepository` after each change); crew phone (`private/contact`) — managers only.
Accounts get into `arbiters`/`memberUids`/`members` only by invite code (managers-only `races/{id}/private/linkProof` → existing `userCodes/{code}`, checked with `getAfter`; the code never goes into documents participants or the public read), anonymous accounts can't have codes.
Full table: `docs/RACE_SERVICE_ARCHITECTURE.md` §5.9.
`roles/{uid}` is readable only by its owner and is never written by clients — roles are set in the Firebase Console or via Admin SDK.
Any new collection is closed until rules and tests are added.
Published chronicle snapshots and their directory (`publicChronicleDirectory/current`) are read by document ID. Only the current completed generation is public and only while `publicPage` is enabled. Race arbiters can read the completed generation when the page is disabled. The directory lists participant IDs and the public page gets names from `publicRaces/{raceId}`. The server writes snapshots, their directory, and publication metadata. The authenticated `chroniclePublication` callable handles schedule and republish requests from arbiters. Server-only fields include chroniclesDirectoryRunId, chroniclesEffectiveAt, chroniclesTaskId, chroniclesTaskAt and chroniclesTaskPending. Rules compare request.time to chroniclesEffectiveAt and refuse changes after publication even when the page is hidden.

`chronicleSharing` mediates all share operations. The callable checks source ownership/active crew membership for race owners on
management writes and checks both the current grant and race end on reads. A named viewer uses their signed-in UID.
A link reader supplies the token without signing in. Switching away from link mode deletes its token in the same
transaction. Changing a log's source context invalidates its old settings. Clients cannot read the grant or token collections.
Read-only viewers receive active records through the callable. Named editors use the original record editor.
Rules check editorUids against the current owner, creation time, personal scope and sharingResetAt.
Editor writes require a fresh history entry, attribution and a sync marker in the same batch.
Only the owner may change settings or attach a log. Attachment sets sharingResetAt to server time.
An old client cannot attach a log with editors until their access is revoked. Returning the original to personal
status always sets a fresh server timestamp, including for backfilled reservations. This invalidates previous
links and invitations even when an older client omitted the marker on attachment. Ordinary edits preserve it.
Deploy #68 and #69 before enabling the new client.

CI deploys rules and indexes to dev on pushes to `develop`. For manual rules deployment, verify in dev first: `firebase deploy --only firestore:rules --project dev`, then `--project prod` (aliases in `.firebaserc`; the default project is dev).
`scripts/firebase-setup/setup.sh --env prod|dev --check --only rules` shows whether the deployed rules match the file.

## Rules tests

- Firestore rules tests: `cd firestore-tests && npm install && npm test` (needs Java 21+, starts the Firestore emulator)

## Миграция резервов хроник (3.10–3.11)

Новый экипаж получает `chronicleReservationsReady: true` при создании. Для существующего экипажа этот признак выставляет Admin SDK только после проверки его хроники и резерва. Пока признак отсутствует, правила отклоняют изменение связанных аккаунтов, удаление экипажа и создание нового резерва.

Перед выпуском оцените объём миграции из `functions/` с учётными данными Admin SDK. Режим просмотра выполняет только чтение и используется по умолчанию.

```sh
node scripts/backfillChronicleReservations.mjs --project hitchlogmp-dev --dry-run
```

После успешного деплоя правил и клиента запустите миграцию. Она проверит каждую привязку заново перед записью.

```sh
node scripts/backfillChronicleReservations.mjs --project hitchlogmp-dev --apply
```

Для local emulator передать `FIRESTORE_EMULATOR_HOST` и ID demo-проекта. Операция повторяемая. При неоднозначном оригинале, несогласованном резерве или уже отвязанном владельце экипаж остаётся закрытым для смены состава. Такие экипажи нужно сверить по пути документа и повторить миграцию. Скрипт не меняет записи и историю. Списки хроник экипажа читаются по копии `memberUids`, которая меняется в той же транзакции, что и состав.

## Отмена и удаление гонки (3.15)

Создатель гонки вызывает серверную функцию `manageRaceLifecycle`. Правила Firestore запрещают прямое удаление и запись служебных полей `cancellation` и `deleting`. Сервер проверяет `logs` по `raceId`, включая старые хроники без резерва. Проверка отсутствия привязок, скрытие публичной страницы и установка признака удаления проходят в одной транзакции. После установки признака правила блокируют новые привязки.

Отмена сразу скрывает публичную страницу и останавливает публикацию. Пока `cancellation == "IN_PROGRESS"`, повтор команды продолжает обработку. Отдельная транзакция возвращает каждый оригинал владельцу и освобождает его резерв, сохраняя путь хроники, записи и историю. Сервер обновляет поле `sharingResetAt`, чтобы прежние разрешения на чтение и редактирование не восстанавливались даже у старых хроник. Завершение отмечает `cancellation == "COMPLETED"`. При удалении очищаются вложенные коллекции гонки, затем удаляется её документ.
