import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import { Timestamp, deleteDoc, deleteField, doc, getDoc, serverTimestamp, setDoc, updateDoc, writeBatch } from "firebase/firestore";
import { afterAll, beforeAll, beforeEach, expect, test } from "vitest";

const crewUid = "record-owner";
const partnerUid = "record-partner";
const recordPath = "logs/log/records/record";
const legacy = {
  id: "record",
  timestamp: Timestamp.fromMillis(0),
  type: "CHECKPOINT",
  text: "КП 1",
  deleted: false,
  edited: false,
};
const structured = {
  ...legacy,
  checkpointId: "checkpoint-1",
  checkpointCode: "1А",
  checkpointDescription: "Мост",
  marks: [{ rawNumber: "12?" }],
};
let env;

beforeAll(async () => {
  const rulesFile = process.env.RULES_FILE ?? "../firestore.rules";
  env = await initializeTestEnvironment({
    projectId: "demo-hitchlogmp",
    firestore: { rules: readFileSync(resolve(rulesFile), "utf8") },
  });
});

afterAll(async () => {
  await env?.cleanup();
});

beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const batch = writeBatch(db);
    batch.set(doc(db, "races/race"), {
      createdBy: "race-organizer",
      status: "PUBLISHED",
      arbiters: [],
      publicPage: false,
    });
    batch.set(doc(db, "races/race/participants/crew"), {
      memberUids: [crewUid, partnerUid], members: [{ uid: crewUid }, { uid: partnerUid }],
      chronicleReservationsReady: true,
    });
    batch.set(doc(db, "logs/log"), {
      userId: crewUid,
      raceId: "race",
      participantId: "crew",
      memberUids: [crewUid, partnerUid],
    });
    await batch.commit();
  });
});

const memberRecord = () => doc(env.authenticatedContext(crewUid).firestore(), recordPath);

test("old clients can create and replace documents without structured fields", async () => {
  const record = memberRecord();
  await assertSucceeds(setDoc(record, legacy));
  await assertSucceeds(setDoc(record, { ...legacy, text: "Новая заметка" }));
});

test("replacing a structured document must preserve or explicitly clear its fields", async () => {
  const record = memberRecord();
  await assertSucceeds(setDoc(record, structured));
  await assertFails(setDoc(record, { ...legacy, text: "Старый редактор" }));
  await assertSucceeds(updateDoc(record, { text: "Заметка участника" }));
  expect((await getDoc(record)).data().marks).toEqual(structured.marks);
  await assertSucceeds(setDoc(record, { ...legacy, checkpointId: null, checkpointCode: null, checkpointDescription: null, marks: [] }));
  await assertSucceeds(setDoc(record, legacy));
});

test("meeting fallback survives old whole-document edits", async () => {
  const record = memberRecord();
  const meeting = { ...legacy, type: "MEET" };
  await assertSucceeds(setDoc(record, { ...meeting, meetRawNumber: "12?" }));
  await assertFails(setDoc(record, meeting));
  await assertSucceeds(setDoc(record, { ...meeting, meetRawNumber: null, meetParticipantId: "crew-12" }));
  await assertFails(setDoc(record, meeting));
});

test("record and history writes validate top-level structured field types", async () => {
  const db = env.authenticatedContext(crewUid).firestore();
  const record = doc(db, recordPath);
  const version = doc(db, recordPath, "history", "version");
  await assertFails(setDoc(record, { ...legacy, checkpointId: 1 }));
  await assertFails(setDoc(record, { ...legacy, meetNames: ["Анна"] }));
  await assertSucceeds(setDoc(record, structured));
  await assertFails(setDoc(version, { ...structured, finishCondition: true }));
  await assertFails(setDoc(version, { ...structured, marks: "12?" }));
  await assertSucceeds(setDoc(version, structured));
});

test("authored records require the writer's uid and a server timestamp", async () => {
  const record = memberRecord();
  await assertFails(setDoc(record, { ...legacy, authorUid: partnerUid, serverCreatedAt: serverTimestamp() }));
  await assertFails(setDoc(record, { ...legacy, authorUid: crewUid, serverCreatedAt: Timestamp.fromMillis(0) }));
  await assertFails(setDoc(record, { ...legacy, authorUid: crewUid }));
  await assertFails(setDoc(record, { ...legacy, serverCreatedAt: serverTimestamp() }));
  await assertSucceeds(setDoc(record, { ...legacy, authorUid: crewUid, serverCreatedAt: serverTimestamp() }));
});

test("either crew member can edit an authored record while its creator and server time stay unchanged", async () => {
  const record = memberRecord();
  await assertSucceeds(setDoc(record, { ...legacy, authorUid: crewUid, serverCreatedAt: serverTimestamp() }));
  const partnerRecord = doc(env.authenticatedContext(partnerUid).firestore(), recordPath);
  await assertSucceeds(updateDoc(partnerRecord, { text: "Поправка" }));
  await assertFails(updateDoc(partnerRecord, { authorUid: partnerUid }));
  await assertFails(updateDoc(partnerRecord, { serverCreatedAt: serverTimestamp() }));
  await assertFails(setDoc(partnerRecord, legacy));
  expect((await getDoc(partnerRecord)).data().authorUid).toBe(crewUid);
});

test("history authors are the editing users and entries remain append-only", async () => {
  const partnerDb = env.authenticatedContext(partnerUid).firestore();
  const version = doc(partnerDb, recordPath, "history", "version");
  await assertSucceeds(setDoc(memberRecord(), legacy));
  await assertFails(setDoc(version, { ...legacy, authorUid: crewUid }));
  await assertSucceeds(setDoc(version, { ...legacy, authorUid: partnerUid }));
  await assertFails(updateDoc(version, { text: "Перезапись" }));
});

test("an unlinked creator can read log metadata and loses access to content", async () => {
  const ownerDb = env.authenticatedContext(crewUid).firestore();
  const version = doc(ownerDb, recordPath, "history", "version");
  await assertSucceeds(setDoc(memberRecord(), legacy));
  await assertSucceeds(setDoc(version, legacy));
  await env.withSecurityRulesDisabled((context) =>
    updateDoc(doc(context.firestore(), "races/race/participants/crew"), { memberUids: [partnerUid] }),
  );
  await assertSucceeds(getDoc(doc(ownerDb, "logs/log")));
  await assertFails(getDoc(doc(ownerDb, recordPath)));
  await assertFails(getDoc(version));
});

test.each([{ deleting: true }, { cancellation: "IN_PROGRESS" }, { cancellation: "COMPLETED" }])(
  "blocks changes to race records and history during lifecycle transition %j",
  async (transition) => {
    const record = memberRecord();
    await assertSucceeds(setDoc(record, legacy));
    await env.withSecurityRulesDisabled((context) =>
      updateDoc(doc(context.firestore(), "races/race"), transition),
    );
    await assertFails(updateDoc(record, { text: "Поправка" }));
    await assertFails(setDoc(doc(record.firestore, "logs/log/records/new"), { ...legacy, id: "new" }));
    await assertFails(setDoc(doc(record, "history", "revision"), legacy));
  },
);

test("sharing ACLs and bearer token lookups are server-only", async () => {
  const paths = ["chronicleShares/log", "chronicleShareLinks/test-token"];
  await env.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    for (const path of paths) {
      await setDoc(doc(db, path), { mode: "LINK", viewerUids: [partnerUid], logId: "log" });
    }
  });
  const contexts = [env.authenticatedContext(crewUid), env.authenticatedContext(partnerUid), env.unauthenticatedContext()];
  for (const context of contexts) {
    for (const path of paths) {
      const ref = doc(context.firestore(), path);
      await assertFails(getDoc(ref));
      await assertFails(setDoc(ref, { mode: "PRIVATE" }));
    }
  }
});

test("only a record change with fresh history can move the server acceptance time", async () => {
  const db = env.authenticatedContext(crewUid).firestore();
  const log = doc(db, "logs/log");
  const record = doc(db, recordPath);
  const first = doc(record, "history", "first");
  const accepted = { acceptedAt: serverTimestamp(), recordId: "record", historyId: first.id };

  await assertFails(updateDoc(log, { lastRecordSync: accepted }));
  await assertFails(setDoc(record, { ...legacy, lastHistoryId: first.id }));
  await assertFails(writeBatch(db)
    .set(record, { ...legacy, lastHistoryId: first.id })
    .update(log, { lastRecordSync: accepted })
    .commit());
  expect((await getDoc(record)).exists()).toBe(false);

  await assertFails(writeBatch(db)
    .set(record, { ...legacy, lastHistoryId: first.id })
    .set(first, { ...legacy, historyId: first.id, changeType: "CREATE" })
    .update(log, { lastRecordSync: { ...accepted, acceptedAt: Timestamp.fromMillis(0) } })
    .commit());
  await assertSucceeds(writeBatch(db)
    .set(record, { ...legacy, lastHistoryId: first.id, serverCreatedAt: serverTimestamp(), authorUid: crewUid })
    .set(first, { ...legacy, historyId: first.id, changeType: "CREATE" })
    .update(log, { lastRecordSync: accepted })
    .commit());
  const original = (await getDoc(log)).data().lastRecordSync;
  expect(original.acceptedAt).toEqual((await getDoc(record)).data().serverCreatedAt);
  expect(original.historyId).toBe(first.id);
  await assertFails(updateDoc(log, { lastRecordSync: accepted }));
  await assertFails(updateDoc(log, { lastRecordSync: null }));

  const partnerDb = env.authenticatedContext(partnerUid).firestore();
  const partnerLog = doc(partnerDb, log.path);
  const partnerRecord = doc(partnerDb, record.path);
  const second = doc(partnerRecord, "history", "second");
  const secondMarker = { acceptedAt: serverTimestamp(), recordId: record.id, historyId: second.id };
  await assertFails(writeBatch(partnerDb)
    .set(second, { ...legacy, historyId: second.id, changeType: "UPDATE" })
    .update(partnerLog, { lastRecordSync: secondMarker })
    .commit());
  await assertSucceeds(writeBatch(partnerDb)
    .update(partnerRecord, { deleted: true, lastHistoryId: second.id })
    .set(second, { ...legacy, historyId: second.id, changeType: "DELETE" })
    .update(partnerLog, { lastRecordSync: secondMarker })
    .commit());
  const latest = (await getDoc(log)).data().lastRecordSync;
  expect(latest.historyId).toBe(second.id);
  expect(latest.acceptedAt.toMillis()).toBeGreaterThanOrEqual(original.acceptedAt.toMillis());
  await assertSucceeds(updateDoc(log, { name: "Название" }));
  await assertSucceeds(updateDoc(record, { text: "Редакция старым клиентом" }));
  expect((await getDoc(log)).data().lastRecordSync).toEqual(latest);

  const outsiderDb = env.authenticatedContext("outsider").firestore();
  await assertFails(updateDoc(doc(outsiderDb, log.path), { lastRecordSync: accepted }));
});

test("a chronicle cannot be created with a client-supplied acceptance time", async () => {
  const db = env.authenticatedContext(crewUid).firestore();
  await assertFails(setDoc(doc(db, "logs/new"), {
    userId: crewUid,
    lastRecordSync: { acceptedAt: serverTimestamp(), recordId: "new", historyId: "new" },
  }));
});

const personalPath = "logs/personal";
const personalCreated = Timestamp.fromMillis(1000);
const grantPath = "chronicleShares/personal";
const personalGrant = {
  mode: "USERS", viewerUids: ["reader", "editor"], editorUids: ["editor"],
  scope: { ownerUid: crewUid, createdAt: personalCreated, raceId: "", participantId: "" },
};

async function personalFixture() {
  await env.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await setDoc(doc(db, personalPath), {
      userId: crewUid, creationTime: personalCreated, raceId: "", memberUids: [],
    });
    await setDoc(doc(db, grantPath), personalGrant);
    await setDoc(doc(db, personalPath + "/records/original"), legacy);
  });
  return env.authenticatedContext("editor").firestore();
}

function editorBatch(db, id, versionId, fields, authorUid = "editor") {
  const record = doc(db, personalPath + "/records/" + id);
  const batch = writeBatch(db);
  const data = { ...fields, lastHistoryId: versionId };
  if (id === "original") batch.update(record, data);
  else batch.set(record, { ...legacy, ...data, authorUid, serverCreatedAt: serverTimestamp() });
  return batch.set(doc(record, "history", versionId), { ...legacy, historyId: versionId, authorUid })
    .update(doc(db, personalPath), {
      lastRecordSync: { acceptedAt: serverTimestamp(), recordId: id, historyId: versionId },
    });
}

test("personal editor can contribute records but cannot administer the original", async () => {
  const db = await personalFixture();
  const log = doc(db, personalPath);
  const original = doc(log, "records/original");
  await assertSucceeds(getDoc(log));
  await assertSucceeds(getDoc(original));
  await assertFails(updateDoc(log, { name: "replace" }));
  await assertFails(updateDoc(log, { userId: "editor" }));
  await assertFails(updateDoc(log, { raceId: "race" }));
  await assertFails(deleteDoc(log));
  await assertFails(getDoc(doc(db, grantPath)));
  await assertFails(updateDoc(doc(db, grantPath), { editorUids: ["reader"] }));
  await assertFails(updateDoc(original, { text: "missing history" }));
  await assertFails(editorBatch(db, "new", "a", {}, crewUid).commit());
  await assertSucceeds(editorBatch(db, "new", "a", {}).commit());
  await assertSucceeds(editorBatch(db, "original", "b", { text: "edited" }).commit());
  await assertSucceeds(getDoc(doc(original, "history/b")));
  await assertFails(updateDoc(doc(original, "history/b"), { text: "rewrite" }));
  await assertSucceeds(editorBatch(db, "original", "c", { deleted: true }).commit());
  await assertFails(deleteDoc(original));
  await assertSucceeds(updateDoc(log, { startDate: personalCreated, endDate: null }));
});

test("read-only, revoked, link and stale editor grants never authorize direct access", async () => {
  const db = await personalFixture();
  const reader = env.authenticatedContext("reader").firestore();
  await assertFails(getDoc(doc(reader, personalPath)));
  await assertFails(updateDoc(doc(reader, personalPath + "/records/original"), { deleted: true }));
  const pending = editorBatch(db, "original", "late", { text: "late" });
  for (const patch of [
    { editorUids: [] }, { mode: "LINK" }, { mode: "PRIVATE" },
    { scope: { ...personalGrant.scope, ownerUid: "someone-else" } },
    { scope: { ...personalGrant.scope, createdAt: Timestamp.fromMillis(2000) } },
    { scope: { ...personalGrant.scope, sharingResetAt: Timestamp.fromMillis(3000) } },
  ]) {
    await env.withSecurityRulesDisabled(ctx => setDoc(doc(ctx.firestore(), grantPath), { ...personalGrant, ...patch }));
    await assertFails(getDoc(doc(db, personalPath)));
    await assertFails(getDoc(doc(db, personalPath + "/records/original")));
  }
  await assertFails(pending.commit());
  await env.withSecurityRulesDisabled(async ctx => {
    const admin = ctx.firestore();
    await setDoc(doc(admin, grantPath), personalGrant);
    await updateDoc(doc(admin, personalPath), { raceId: "race", participantId: "crew" });
  });
  await assertFails(getDoc(doc(db, personalPath)));
  await assertFails(editorBatch(db, "original", "race-edit", {}).commit());
});

test.each(["current", "legacy"])("returning a %s attachment does not restore editors", async (kind) => {
  const editor = await personalFixture();
  const owner = env.authenticatedContext(crewUid).firestore();
  const log = doc(owner, personalPath);
  const reserve = doc(owner, "races/race/participants/crew/raceChronicle/reservation");
  const attach = (db, extra) => writeBatch(db)
    .set(doc(db, reserve.path), { logId: "personal", participantId: "crew" })
    .update(doc(db, personalPath), { raceId: "race", participantId: "crew", memberUids: [crewUid, partnerUid],
      chronicleReservationId: "crew", ...extra })
    .commit();
  if (kind === "legacy") {
    // An old attachment after backfilling its reservation, still without a sharing reset.
    await env.withSecurityRulesDisabled(ctx => attach(ctx.firestore(), {}));
  } else {
    await assertFails(attach(owner, {}));
    await assertSucceeds(attach(owner, { sharingResetAt: serverTimestamp() }));
  }
  await assertFails(getDoc(doc(editor, personalPath)));
  const organizer = env.authenticatedContext("race-organizer").firestore();
  const unlink = extra => writeBatch(organizer)
    .update(doc(organizer, "races/race/participants/crew"), {
      memberUids: [partnerUid], members: [{ uid: null }, { uid: partnerUid }],
    })
    .update(doc(organizer, personalPath), {
      raceId: "", participantId: deleteField(), chronicleReservationId: deleteField(), memberUids: deleteField(), ...extra,
    })
    .delete(doc(organizer, reserve.path));
  await assertFails(unlink({}).commit());
  await assertSucceeds(unlink({ sharingResetAt: serverTimestamp() }).commit());
  await assertSucceeds(getDoc(doc(owner, personalPath + "/records/original")));
  await assertSucceeds(updateDoc(log, { name: "Returned" }));
  await assertFails(editorBatch(editor, "original", "after-return", {}).commit());
  await assertFails(getDoc(doc(editor, personalPath)));
  await assertFails(updateDoc(log, { sharingResetAt: null }));
});
