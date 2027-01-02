// Tests for ../firestore.rules. Run with `npm test` (starts the Firestore emulator).
// RULES_FILE=../firestore.previous.rules npm test — runs the same tests against the old rules
// (the deny tests are expected to fail there).
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import {
  Timestamp,
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  orderBy,
  query,
  setDoc,
  updateDoc,
  where,
} from "firebase/firestore";
import { afterAll, beforeAll, beforeEach, describe, test } from "vitest";

const OWNER = "owner-uid";
const ANON = "anon-uid";
const STRANGER = "stranger-uid";
const LOG = "log-1";
const RECORD = "record-1";
const HISTORY = "history-1";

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

const logData = (userId) => ({
  id: LOG,
  userId,
  raceId: "",
  teamId: "",
  name: "Москва → Петербург",
  creationTime: Timestamp.now(),
  team: null,
  comment: null,
  startDate: null,
  endDate: null,
  color: "BLUE",
});

const recordData = () => ({
  id: RECORD,
  timestamp: Timestamp.now(),
  type: "LIFT",
  text: "",
  deleted: false,
  edited: false,
});

const historyData = () => ({
  historyId: HISTORY,
  editedAt: Timestamp.now(),
  changeType: "EDIT",
  timestamp: Timestamp.now(),
  type: "LIFT",
  text: "",
});

const logPath = `logs/${LOG}`;
const recordPath = `${logPath}/records/${RECORD}`;
const historyPath = `${recordPath}/history/${HISTORY}`;

// Seeds a log owned by `owner` with one record and one history entry, bypassing rules.
async function seed(owner = OWNER) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, logPath), logData(owner));
    await setDoc(doc(db, recordPath), recordData());
    await setDoc(doc(db, historyPath), historyData());
  });
}

async function seedRole(uid) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), `roles/${uid}`), { organizer: true });
  });
}

const signedIn = (uid, anonymous = false) =>
  env
    .authenticatedContext(uid, anonymous ? { firebase: { sign_in_provider: "anonymous" } } : {})
    .firestore();

beforeEach(async () => {
  await env.clearFirestore();
});

describe.each([
  ["owner", OWNER, false],
  ["anonymous owner", ANON, true],
])("%s: full app flow", (_, uid, anonymous) => {
  test("creates, lists, reads, edits and deletes a log with records and history", async () => {
    const db = signedIn(uid, anonymous);
    const log = doc(db, logPath);
    const record = doc(db, recordPath);
    const history = doc(db, historyPath);

    // addLog
    await assertSucceeds(setDoc(log, logData(uid)));
    // getLogs: where userId == uid orderBy creationTime desc
    await assertSucceeds(
      getDocs(query(collection(db, "logs"), where("userId", "==", uid), orderBy("creationTime", "desc"))),
    );
    // getLog
    await assertSucceeds(getDoc(log));
    // updateLog: set() of the whole document with the same userId
    await assertSucceeds(setDoc(log, { ...logData(uid), name: "Новое имя" }));

    // addRecord, updateRecord
    await assertSucceeds(setDoc(record, recordData()));
    await assertSucceeds(setDoc(record, { ...recordData(), text: "правка", edited: true }));
    // getRecords: orderBy timestamp; updateDateCache: plain get of the collection
    await assertSucceeds(getDocs(query(collection(db, `${logPath}/records`), orderBy("timestamp"))));
    await assertSucceeds(getDocs(collection(db, `${logPath}/records`)));
    // getRecord
    await assertSucceeds(getDoc(record));
    // range query used by getNextTime
    await assertSucceeds(
      getDocs(
        query(
          collection(db, `${logPath}/records`),
          where("timestamp", ">=", Timestamp.fromMillis(0)),
          where("timestamp", "<", Timestamp.now()),
        ),
      ),
    );

    // writeHistory, getRecordHistory, getLogHistory
    await assertSucceeds(setDoc(history, historyData()));
    await assertSucceeds(
      getDocs(query(collection(db, `${recordPath}/history`), orderBy("editedAt", "asc"))),
    );
    await assertSucceeds(getDocs(collection(db, `${recordPath}/history`)));

    // deleteRecord: soft delete
    await assertSucceeds(updateDoc(record, { deleted: true, edited: true }));
    // updateDateCache
    await assertSucceeds(updateDoc(log, { startDate: Timestamp.now(), endDate: Timestamp.now() }));

    // deleteLog
    await assertSucceeds(deleteDoc(log));
    // A deleted log reads as "not found", not "permission denied"
    await assertSucceeds(getDoc(log));
  });
});

describe("owner: forbidden operations", () => {
  beforeEach(() => seed());

  test("cannot create a log for another user", async () => {
    await assertFails(setDoc(doc(signedIn(OWNER), "logs/log-2"), { ...logData(STRANGER), id: "log-2" }));
  });

  test("cannot create a log without userId", async () => {
    const { userId, ...noUser } = logData(OWNER);
    await assertFails(setDoc(doc(signedIn(OWNER), "logs/log-2"), noUser));
  });

  test("cannot hand the log over to another user", async () => {
    await assertFails(updateDoc(doc(signedIn(OWNER), logPath), { userId: STRANGER }));
  });

  test("cannot remove userId from the log", async () => {
    const { userId, ...noUser } = logData(OWNER);
    await assertFails(setDoc(doc(signedIn(OWNER), logPath), noUser));
  });

  test("cannot hard-delete a record", async () => {
    await assertFails(deleteDoc(doc(signedIn(OWNER), recordPath)));
  });

  test("cannot edit or delete history", async () => {
    const db = signedIn(OWNER);
    await assertFails(updateDoc(doc(db, historyPath), { text: "подделка" }));
    await assertFails(setDoc(doc(db, historyPath), { ...historyData(), text: "подделка" }));
    await assertFails(deleteDoc(doc(db, historyPath)));
  });

  test("cannot list all logs without the userId filter", async () => {
    await assertFails(getDocs(collection(signedIn(OWNER), "logs")));
  });
});

describe("stranger (another signed-in user)", () => {
  beforeEach(() => seed());

  test("cannot read the log or list it", async () => {
    const db = signedIn(STRANGER);
    await assertFails(getDoc(doc(db, logPath)));
    await assertFails(getDocs(query(collection(db, "logs"), where("userId", "==", OWNER))));
  });

  test("cannot change or delete the log", async () => {
    const db = signedIn(STRANGER);
    await assertFails(updateDoc(doc(db, logPath), { name: "чужое" }));
    await assertFails(setDoc(doc(db, logPath), logData(STRANGER)));
    await assertFails(deleteDoc(doc(db, logPath)));
  });

  test("cannot read or write records", async () => {
    const db = signedIn(STRANGER);
    await assertFails(getDoc(doc(db, recordPath)));
    await assertFails(getDocs(collection(db, `${logPath}/records`)));
    await assertFails(setDoc(doc(db, `${logPath}/records/record-2`), recordData()));
    await assertFails(updateDoc(doc(db, recordPath), { deleted: true }));
  });

  test("cannot read or write history", async () => {
    const db = signedIn(STRANGER);
    await assertFails(getDoc(doc(db, historyPath)));
    await assertFails(getDocs(collection(db, `${recordPath}/history`)));
    await assertFails(setDoc(doc(db, `${recordPath}/history/history-2`), historyData()));
  });

  test("cannot add records to a log that does not exist", async () => {
    await assertFails(setDoc(doc(signedIn(STRANGER), "logs/missing/records/r"), recordData()));
  });
});

// Records/history are readable only once the log exists on the server (ownsLog). The app's
// listener on a new log's records can be denied at first and re-subscribes (task 1.11).
describe("log not on the server yet", () => {
  test("even the future owner cannot read records and history of a log that does not exist", async () => {
    const db = signedIn(OWNER);
    await assertFails(getDocs(query(collection(db, "logs/new-log/records"), orderBy("timestamp"))));
    await assertFails(getDocs(collection(db, "logs/new-log/records/r/history")));
    await assertFails(getDoc(doc(db, "logs/new-log/records/r")));
  });

  test("the owner can read records once the log exists; a stranger still cannot", async () => {
    const db = signedIn(OWNER);
    await assertSucceeds(setDoc(doc(db, "logs/new-log"), { ...logData(OWNER), id: "new-log" }));
    await assertSucceeds(getDocs(query(collection(db, "logs/new-log/records"), orderBy("timestamp"))));
    await assertSucceeds(setDoc(doc(db, "logs/new-log/records/r"), recordData()));
    await assertSucceeds(getDocs(collection(db, "logs/new-log/records/r/history")));
    await assertFails(setDoc(doc(signedIn(STRANGER), "logs/new-log/records/r2"), recordData()));
    await assertFails(getDocs(collection(signedIn(STRANGER), "logs/new-log/records")));
  });

  test("records of a deleted log are not readable by anyone", async () => {
    await seed();
    const owner = signedIn(OWNER);
    await assertSucceeds(deleteDoc(doc(owner, logPath)));
    await assertFails(getDocs(collection(owner, `${logPath}/records`)));
    await assertFails(getDocs(collection(signedIn(STRANGER), `${logPath}/records`)));
    await assertFails(getDoc(doc(signedIn(STRANGER), recordPath)));
  });

  test("nobody can add records or history to a log that does not exist", async () => {
    const db = signedIn(OWNER);
    await assertFails(setDoc(doc(db, "logs/missing/records/r"), recordData()));
    await assertFails(setDoc(doc(db, "logs/missing/records/r/history/h"), historyData()));
  });

  test("unauthenticated users cannot read records of a missing log", async () => {
    const db = env.unauthenticatedContext().firestore();
    await assertFails(getDocs(collection(db, "logs/missing/records")));
  });
});

describe("unauthenticated", () => {
  beforeEach(() => seed());

  test("cannot read or write anything", async () => {
    const db = env.unauthenticatedContext().firestore();
    await assertFails(getDoc(doc(db, logPath)));
    await assertFails(getDoc(doc(db, "logs/missing")));
    await assertFails(getDocs(query(collection(db, "logs"), where("userId", "==", OWNER))));
    await assertFails(setDoc(doc(db, "logs/log-2"), logData(OWNER)));
    await assertFails(getDoc(doc(db, recordPath)));
    await assertFails(setDoc(doc(db, `${logPath}/records/record-2`), recordData()));
    await assertFails(getDoc(doc(db, historyPath)));
    await assertFails(getDoc(doc(db, `roles/${OWNER}`)));
  });
});

describe("roles", () => {
  test("even an organizer cannot list roles or grant a role directly", async () => {
    await seedRole(OWNER);
    const db = signedIn(OWNER);
    await assertFails(getDocs(collection(db, "roles")));
    await assertFails(setDoc(doc(db, `roles/${STRANGER}`), { organizer: true }));
  });

  test("a user can read their own role", async () => {
    await seedRole(OWNER);
    await assertSucceeds(getDoc(doc(signedIn(OWNER), `roles/${OWNER}`)));
  });

  test("a user cannot read another user's role or list roles", async () => {
    await seedRole(STRANGER);
    const db = signedIn(OWNER);
    await assertFails(getDoc(doc(db, `roles/${STRANGER}`)));
    await assertFails(getDocs(collection(db, "roles")));
  });

  test("a user cannot make themselves an organizer", async () => {
    const db = signedIn(OWNER);
    await assertFails(setDoc(doc(db, `roles/${OWNER}`), { organizer: true }));
  });

  test("a user cannot change or delete their existing role", async () => {
    await seedRole(OWNER);
    const db = signedIn(OWNER);
    await assertFails(updateDoc(doc(db, `roles/${OWNER}`), { organizer: false }));
    await assertFails(deleteDoc(doc(db, `roles/${OWNER}`)));
  });

  test("a user cannot write another user's role", async () => {
    await assertFails(setDoc(doc(signedIn(OWNER), `roles/${STRANGER}`), { organizer: true }));
  });
});

describe("other collections", () => {
  test("are closed for signed-in users", async () => {
    const db = signedIn(OWNER);
    for (const path of [`users/${STRANGER}`, "anything/else", "races/race-1/results/p1"]) {
      await assertFails(getDoc(doc(db, path)));
      await assertFails(setDoc(doc(db, path), { a: 1 }));
    }
    // Races: no plain list, no create without the organizer role (details: races.test.js)
    await assertFails(getDocs(collection(db, "races")));
    await assertFails(setDoc(doc(db, "races/race-1"), { a: 1 }));
  });
});
