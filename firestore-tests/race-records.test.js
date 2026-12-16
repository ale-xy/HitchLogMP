import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import { Timestamp, doc, getDoc, serverTimestamp, setDoc, updateDoc, writeBatch } from "firebase/firestore";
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
    batch.set(doc(db, "races/race/participants/crew"), { memberUids: [crewUid, partnerUid] });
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
  await assertSucceeds(setDoc(record, { ...legacy, checkpointId: null, marks: [] }));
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
  await assertSucceeds(setDoc(record, structured));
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
