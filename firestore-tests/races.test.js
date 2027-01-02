// Tests for the race service part of ../firestore.rules (stage 2, task 2.1):
// users, userCodes, races and subcollections, race chronicles in logs.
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
  collectionGroup,
  deleteDoc,
  deleteField,
  doc,
  getDoc,
  getDocs,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
} from "firebase/firestore";
import { afterAll, beforeAll, beforeEach, describe, expect, test } from "vitest";

const ORG = "org-uid"; // organizer, created the race
const ORG2 = "org2-uid"; // another organizer, not related to the race
const ARB = "arbiter-uid";
const MEMBER = "member-uid"; // crew leader, linked
const PARTNER = "partner-uid"; // crew follower, linked later
const STRANGER = "stranger-uid";
const ANON = "anon-uid";

const CODES = {
  [ARB]: "ARB2CDEF",
  [MEMBER]: "MEMB2345",
  [PARTNER]: "PART6789",
  [STRANGER]: "STRA2345",
};

const RACE = "race-1";
const racePath = `races/${RACE}`;
const PID = "participant-1";
const participantPath = `${racePath}/participants/${PID}`;
const contactPath = `${participantPath}/private/contact`;
const LOG = "race-log-1";
const logPath = `logs/${LOG}`;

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
});

const as = (uid) =>
  env.authenticatedContext(uid, { firebase: { sign_in_provider: "password" } }).firestore();
const asAnon = (uid = ANON) =>
  env.authenticatedContext(uid, { firebase: { sign_in_provider: "anonymous" } }).firestore();
const unauth = () => env.unauthenticatedContext().firestore();

const hoursFromNow = (h) => Timestamp.fromMillis(Date.now() + h * 3600 * 1000);

describe("published race chronicles", () => {
  const publishedPath = `${racePath}/publishedChronicles/${PID}`;
  const directoryPath = `${racePath}/publicChronicleDirectory/current`;
  const snapshot = { runId: "completed-run", participantId: PID, records: [] };

  test("until the trusted completion marker the public and arbiters cannot see staged records", async () => {
    await seedBase({ race: { status: "PUBLISHED", publicPage: true, chroniclesPublicAt: hoursFromNow(-1) } });
    const missing = await assertSucceeds(getDoc(doc(unauth(), directoryPath)));
    expect(missing.exists()).toBe(false);
    await seed({ [publishedPath]: snapshot, [directoryPath]: { runId: snapshot.runId, participantIds: [PID] } });
    await assertFails(getDoc(doc(unauth(), directoryPath)));
    await assertFails(getDoc(doc(unauth(), publishedPath)));
    await assertFails(getDoc(doc(as(ARB), publishedPath)));
    await assertFails(updateDoc(doc(as(ARB), racePath), {
      chroniclesPublishedAt: hoursFromNow(-1), chroniclesPublishedRunId: snapshot.runId,
    }));
    for (const field of ["chroniclesEffectiveAt", "chroniclesTaskAt", "chroniclesTaskId", "chroniclesTaskPending"]) {
      await assertFails(updateDoc(doc(as(ORG), racePath), { [field]: null }));
    }
    await assertFails(updateDoc(doc(as(ORG), racePath), { chroniclesPublicAt: hoursFromNow(-2) }));
  });

  test("only the completed generation is public on a visible race after the due date", async () => {
    const published = {
      status: "PUBLISHED",
      publicPage: true,
      chroniclesPublicAt: hoursFromNow(-2),
      chroniclesPublishedAt: hoursFromNow(-1),
      chroniclesPublishedRunId: snapshot.runId,
    };
    await seedBase({ race: published, withLog: true });
    await seed({
      [publishedPath]: snapshot,
      [directoryPath]: { runId: snapshot.runId, participantIds: [PID] },
      [`${racePath}/publishedChronicles/stale`]: { ...snapshot, runId: "failed-run" },
    });
    await assertSucceeds(getDoc(doc(unauth(), publishedPath)));
    await assertSucceeds(getDoc(doc(unauth(), directoryPath)));
    await assertFails(getDocs(collection(unauth(), `${racePath}/publicChronicleDirectory`)));
    await assertFails(updateDoc(doc(as(ARB), directoryPath), { participantIds: ["forged"] }));
    await assertFails(updateDoc(doc(as(ARB), racePath), { chroniclesDirectoryRunId: snapshot.runId }));
    await assertFails(getDoc(doc(unauth(), `${racePath}/publishedChronicles/stale`)));
    await assertFails(getDocs(collection(unauth(), `${racePath}/publishedChronicles`)));
    await assertFails(getDoc(doc(unauth(), logPath)));
    await assertFails(setDoc(doc(as(ARB), publishedPath), { ...snapshot, records: ["forged"] }));
    await assertFails(deleteDoc(doc(as(ORG), publishedPath)));

    await seed({ [racePath]: raceData({ ...published, publicPage: false, arbiters: [ARB] }) });
    await assertFails(getDoc(doc(unauth(), directoryPath)));
    await assertFails(getDoc(doc(unauth(), publishedPath)));
    await assertSucceeds(getDoc(doc(as(ARB), directoryPath)));
    await assertSucceeds(getDoc(doc(as(ARB), publishedPath)));
    await assertFails(getDoc(doc(as(ARB), `${racePath}/publishedChronicles/stale`)));
    await assertFails(getDoc(doc(as(ORG), publishedPath)));
    await seed({ [racePath]: raceData({ ...published, chroniclesPublicAt: hoursFromNow(1) }) });
    await assertFails(getDoc(doc(unauth(), publishedPath)));
  });
});

const raceData = (overrides = {}) => ({
  id: RACE,
  number: 186,
  name: "186 соревнования Гильдии",
  kind: "PAIR",
  status: "DRAFT",
  timeZone: "Europe/Moscow",
  createdBy: ORG,
  arbiters: [],
  arbiterInfo: {},
  snapshotVersion: 0,
  publicPage: false,
  startAt: hoursFromNow(24),
  controlEndsAt: hoursFromNow(24 + 50),
  legend: { freeText: "", restMinutes: 540, restParts: 9, controlTimeMinutes: 2400 },
  ...overrides,
});

const participantData = (memberUids, overrides = {}) => ({
  id: PID,
  raceNumber: 7,
  members: [
    { role: "LEADER", name: "Иван", sex: "M", uid: memberUids[0] ?? null },
    { role: "FOLLOWER", name: "Мария", sex: "F", uid: memberUids[1] ?? null },
  ],
  memberUids,
  chronicleMode: "APP",
  chronicleReservationsReady: true,
  ...overrides,
});

const raceLogData = (userId, memberUids, overrides = {}) => ({
  id: LOG,
  userId,
  raceId: RACE,
  participantId: PID,
  memberUids,
  teamId: "",
  name: "186 гонка",
  creationTime: Timestamp.now(),
  color: "BLUE",
  timeZone: "Europe/Moscow",
  ...overrides,
});

const recordData = () => ({
  id: "r1",
  timestamp: Timestamp.now(),
  type: "LIFT",
  text: "",
  deleted: false,
  edited: false,
});

const proof = (uid) => ({ uid, code: CODES[uid] });
const memberPath = (uid) => `${racePath}/members/${uid}`;
const membershipData = (uid, participantId = PID) => ({ uid, raceId: RACE, participantId });
const proofPath = `${racePath}/private/linkProof`;

async function updateRaceWithFence(db, fields) {
  const current = await getDoc(doc(db, racePath));
  return updateDoc(doc(db, racePath), {
    ...fields,
    snapshotVersion: (current.data().snapshotVersion ?? 0) + 1,
  });
}

// A link by invite code: the proof goes to the managers-only races/{id}/private/linkProof in the
// same batch as the writes that add the uid (rules check it with getAfter).
async function linkBatch(db, proofData, addWrites, createdAt = serverTimestamp()) {
  const batch = writeBatch(db);
  if (proofData) batch.set(doc(db, proofPath), { ...proofData, createdAt });
  const current = await getDoc(doc(db, racePath));
  addWrites(batch, db, current.data().snapshotVersion ?? 0);
  return batch.commit();
}

async function seed(paths) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    for (const [path, data] of Object.entries(paths)) {
      await setDoc(doc(db, path), data);
    }
  });
}

async function seedBase({ race = {}, participantUids = [MEMBER], withLog = false } = {}) {
  const docs = {
    [`roles/${ORG}`]: { organizer: true },
    [`roles/${ORG2}`]: { organizer: true },
    [racePath]: raceData({
      arbiters: [ARB],
      arbiterInfo: { [ARB]: { name: "Арбитр", contact: "@arbiter в Telegram" } },
      ...race,
    }),
    [participantPath]: participantData(participantUids),
    [contactPath]: { phone: "+7 900 000-00-00" },
    [`${racePath}/checkpoints/cp1`]: { id: "cp1", code: "1", group: 1, description: "Тосно" },
    [`${racePath}/publicParticipants/${PID}`]: { id: PID, raceNumber: 7, leaderName: "Иван" },
  };
  for (const [uid, code] of Object.entries(CODES)) {
    docs[`userCodes/${code}`] = { uid, displayName: `Имя ${uid}` };
  }
  for (const uid of participantUids) {
    docs[memberPath(uid)] = membershipData(uid);
  }
  if (withLog) {
    docs[logPath] = raceLogData(MEMBER, participantUids);
    docs[`${logPath}/records/r1`] = recordData();
  }
  await seed(docs);
}

describe("users", () => {
  test("owner writes and reads own profile; others cannot read it", async () => {
    await seed({ [`userCodes/${CODES[MEMBER]}`]: { uid: MEMBER, displayName: "Иван" } });
    const db = as(MEMBER);
    await assertSucceeds(setDoc(doc(db, `users/${MEMBER}`), { displayName: "Иван", inviteCode: null }));
    await assertSucceeds(
      setDoc(doc(db, `users/${MEMBER}`), { displayName: "Иван", inviteCode: CODES[MEMBER] }),
    );
    await assertSucceeds(getDoc(doc(db, `users/${MEMBER}`)));
    await assertFails(getDoc(doc(as(ARB), `users/${MEMBER}`)));
    await assertFails(getDoc(doc(as(ORG), `users/${MEMBER}`)));
    await assertFails(setDoc(doc(as(STRANGER), `users/${MEMBER}`), { displayName: "x" }));
  });

  test("inviteCode must be the owner's own existing code", async () => {
    await seed({ [`userCodes/${CODES[STRANGER]}`]: { uid: STRANGER, displayName: "x" } });
    const db = as(MEMBER);
    await assertFails(setDoc(doc(db, `users/${MEMBER}`), { displayName: "Иван", inviteCode: "ABCD2345" }));
    await assertFails(
      setDoc(doc(db, `users/${MEMBER}`), { displayName: "Иван", inviteCode: CODES[STRANGER] }),
    );
  });

  test("anonymous user has a profile without an invite code", async () => {
    const db = asAnon();
    await assertSucceeds(setDoc(doc(db, `users/${ANON}`), { displayName: "Аноним", inviteCode: null }));
    await seed({ "userCodes/ANON2345": { uid: ANON, displayName: "x" } });
    await assertFails(setDoc(doc(db, `users/${ANON}`), { displayName: "Аноним", inviteCode: "ANON2345" }));
  });
});

describe("userCodes", () => {
  test("an account creates its code, reissues it, and others get it by code", async () => {
    const db = as(MEMBER);
    await assertSucceeds(setDoc(doc(db, "userCodes/K7QF2MXA"), { uid: MEMBER, displayName: "Иван" }));
    await assertSucceeds(setDoc(doc(db, `users/${MEMBER}`), { displayName: "Иван", inviteCode: "K7QF2MXA" }));
    // rename
    await assertSucceeds(updateDoc(doc(db, "userCodes/K7QF2MXA"), { displayName: "Иван П." }));
    // get by code (arbiter), and the result is the uid + name
    const snap = await assertSucceeds(getDoc(doc(as(ARB), "userCodes/K7QF2MXA")));
    expect(snap.data()).toEqual({ uid: MEMBER, displayName: "Иван П." });

    // reissue: delete old + create new + update profile, one batch
    const batch = writeBatch(db);
    batch.delete(doc(db, "userCodes/K7QF2MXA"));
    batch.set(doc(db, "userCodes/Z9W8V7U6"), { uid: MEMBER, displayName: "Иван П." });
    batch.set(doc(db, `users/${MEMBER}`), { displayName: "Иван П.", inviteCode: "Z9W8V7U6" });
    await assertSucceeds(batch.commit());
    const old = await assertSucceeds(getDoc(doc(as(ARB), "userCodes/K7QF2MXA")));
    expect(old.exists()).toBe(false);
  });

  test("anonymous accounts cannot create or read codes", async () => {
    await assertFails(setDoc(doc(asAnon(), "userCodes/K7QF2MXA"), { uid: ANON, displayName: "x" }));
    await seed({ "userCodes/K7QF2MXA": { uid: MEMBER, displayName: "Иван" } });
    await assertFails(getDoc(doc(asAnon(), "userCodes/K7QF2MXA")));
    await assertFails(getDoc(doc(unauth(), "userCodes/K7QF2MXA")));
  });

  test("codes cannot be listed", async () => {
    await seed({ "userCodes/K7QF2MXA": { uid: MEMBER, displayName: "Иван" } });
    await assertFails(getDocs(collection(as(ORG), "userCodes")));
    await assertFails(getDocs(query(collection(as(ORG), "userCodes"), where("uid", "==", MEMBER))));
  });

  test("wrong format, someone else's uid or extra fields are rejected", async () => {
    const db = as(MEMBER);
    for (const bad of ["k7qf2mxa", "K7QF-2MXA", "K7QF2MX", "K7QF2MXA9", "K7QF2MX0", "K7QF2MXI", "K7QF2MXL", "K7QF2MXO"]) {
      await assertFails(setDoc(doc(db, `userCodes/${bad}`), { uid: MEMBER, displayName: "x" }));
    }
    await assertFails(setDoc(doc(db, "userCodes/K7QF2MXA"), { uid: STRANGER, displayName: "x" }));
    await assertFails(setDoc(doc(db, "userCodes/K7QF2MXA"), { uid: MEMBER, displayName: "x", email: "a@b" }));
  });

  test("someone else's code cannot be taken over or deleted", async () => {
    await seed({ "userCodes/K7QF2MXA": { uid: STRANGER, displayName: "x" } });
    const db = as(MEMBER);
    await assertFails(setDoc(doc(db, "userCodes/K7QF2MXA"), { uid: MEMBER, displayName: "Иван" }));
    await assertFails(deleteDoc(doc(db, "userCodes/K7QF2MXA")));
  });
});

describe("races: create, update, delete", () => {
  beforeEach(() => seedBase());

  test("an organizer creates a draft race of their own", async () => {
    await assertSucceeds(setDoc(doc(as(ORG2), "races/race-2"), raceData({ id: "race-2", createdBy: ORG2 })));
  });

  test("non-organizers cannot create races; organizers only as DRAFT, own, without people", async () => {
    await assertFails(setDoc(doc(as(STRANGER), "races/race-2"), raceData({ createdBy: STRANGER })));
    await assertFails(setDoc(doc(as(ARB), "races/race-2"), raceData({ createdBy: ARB })));
    const db = as(ORG2);
    await assertFails(setDoc(doc(db, "races/race-2"), raceData({ createdBy: ORG })));
    await assertFails(setDoc(doc(db, "races/race-2"), raceData({ createdBy: ORG2, status: "PUBLISHED" })));
    await assertFails(setDoc(doc(db, "races/race-2"), raceData({ createdBy: ORG2, arbiters: [ARB] })));
    await assertFails(setDoc(doc(db, "races/race-2"), raceData({ createdBy: ORG2, memberUids: [MEMBER] })));
  });

  test("the creator and arbiters update the race; others cannot", async () => {
    await assertSucceeds(updateRaceWithFence(as(ORG), { name: "Новое имя" }));
    await assertSucceeds(updateRaceWithFence(as(ARB), { "legend.freeText": "Легенда" }));
    await assertFails(updateDoc(doc(as(ORG2), racePath), { name: "чужое" }));
    await assertFails(updateDoc(doc(as(MEMBER), racePath), { name: "чужое" }));
    await assertFails(updateDoc(doc(as(STRANGER), racePath), { name: "чужое" }));
    await assertFails(updateDoc(doc(as(ARB), racePath), { createdBy: ARB }));
    await assertFails(updateDoc(doc(as(ORG), racePath), { startAt: "завтра" }));
  });

  test("snapshot source changes require advancing the fence", async () => {
    const db = as(ORG);
    await assertFails(updateDoc(doc(db, racePath), { name: "stale client" }));
    await assertSucceeds(updateRaceWithFence(db, { name: "fenced update" }));
    await assertFails(setDoc(doc(db, `${racePath}/checkpoints/cp2`), { code: "2" }));
    const current = await getDoc(doc(db, racePath));
    const batch = writeBatch(db);
    batch.update(doc(db, racePath), { snapshotVersion: current.data().snapshotVersion + 1 });
    batch.set(doc(db, `${racePath}/checkpoints/cp2`), { code: "2" });
    await assertSucceeds(batch.commit());
  });

  test("a started race permits only additional information changes in the legend", async () => {
    const startAt = hoursFromNow(-1);
    await seedBase({ race: { startAt } });
    const db = as(ARB);
    await assertFails(updateRaceWithFence(db, { startAt: hoursFromNow(1) }));
    await assertFails(updateRaceWithFence(db, { controlEndsAt: hoursFromNow(4) }));
    await assertFails(updateRaceWithFence(db, { "legend.restMinutes": 600 }));
    await assertFails(updateRaceWithFence(db, { legend: { freeText: "Хвост легенды" } }));
    await assertSucceeds(updateRaceWithFence(db, { "legend.freeText": "Хвост легенды" }));
    await assertSucceeds(updateRaceWithFence(db, { publicPage: true }));
    await assertFails(updateRaceWithFence(as(MEMBER), { "legend.freeText": "Чужая правка" }));
  });

  test("a started race's checkpoints cannot be changed even if the snapshot fence advances", async () => {
    await seedBase({ race: { status: "PUBLISHED", startAt: hoursFromNow(-1) } });
    const db = as(ORG);
    const race = doc(db, racePath);
    const version = (await getDoc(race)).data().snapshotVersion;
    const checkpoint = doc(db, `${racePath}/checkpoints/cp1`);
    const batch = writeBatch(db);
    batch.update(race, { snapshotVersion: version + 1 });
    batch.update(checkpoint, { description: "Другой КП" });
    await assertFails(batch.commit());

    const deletion = writeBatch(db);
    deletion.update(race, { snapshotVersion: version + 1 });
    deletion.delete(checkpoint);
    await assertFails(deletion.commit());
    await assertFails(updateDoc(race, { deleting: true }));
  });

  test("arbiters are added one at a time by invite code (private linkProof)", async () => {
    const db = as(ARB);
    const addArbiters = (arbiters, extra = {}) => (batch, _db, version) =>
      batch.update(doc(db, racePath), { arbiters, ...extra, snapshotVersion: version + 1 });
    // without proof
    await assertFails(updateDoc(doc(db, racePath), { arbiters: [ARB, STRANGER] }));
    await assertFails(linkBatch(db, null, addArbiters([ARB, STRANGER])));
    // proof on someone else's code: uid of STRANGER, code of PARTNER
    await assertFails(linkBatch(db, { uid: STRANGER, code: CODES[PARTNER] }, addArbiters([ARB, STRANGER])));
    // proof of another account
    await assertFails(linkBatch(db, proof(PARTNER), addArbiters([ARB, STRANGER])));
    // code that does not exist
    await assertFails(linkBatch(db, { uid: STRANGER, code: "ZZZZ2222" }, addArbiters([ARB, STRANGER])));
    // two at once
    await assertFails(linkBatch(db, proof(STRANGER), addArbiters([ARB, STRANGER, PARTNER])));
    await assertFails(linkBatch(db, proof(STRANGER), addArbiters([ARB, STRANGER]), Timestamp.now()));
    // anonymous accounts have no code
    await assertFails(linkBatch(db, { uid: ANON, code: "ANON2345" }, addArbiters([ARB, ANON])));
    // the proof must not be stored in the race document (it is readable by participants/public)
    await assertFails(updateDoc(doc(db, racePath), { arbiters: [ARB, STRANGER], linkProof: proof(STRANGER) }));
    await assertFails(
      linkBatch(db, proof(STRANGER), addArbiters([ARB, STRANGER], { linkProof: proof(STRANGER) })),
    );
    // correct
    await assertSucceeds(
      linkBatch(db, proof(STRANGER), addArbiters([ARB, STRANGER], { "arbiterInfo.stranger-uid": { name: "Имя", contact: null } })),
    );
    // removal needs no proof (the card goes together with the uid)
    await assertFails(updateDoc(doc(as(ORG), racePath), { arbiters: [STRANGER] }));
    await assertSucceeds(
      updateRaceWithFence(as(ORG), { arbiters: [STRANGER], arbiterInfo: { [STRANGER]: { name: "Имя" } } }),
    );
  });

  test("a race profile cannot be added to both roles even in one write", async () => {
    const db = as(ORG);
    const addArbiter = (uid) => (batch, _, version) =>
      batch.update(doc(db, racePath), { arbiters: [ARB, uid], snapshotVersion: version + 1 });
    const addParticipant = (uid) => (batch) => {
      batch.update(doc(db, participantPath), {
        memberUids: [MEMBER, uid],
        members: participantData([MEMBER, uid]).members,
      });
      batch.set(doc(db, memberPath(uid)), membershipData(uid));
    };

    await assertFails(linkBatch(db, proof(MEMBER), addArbiter(MEMBER)));
    await assertFails(linkBatch(db, proof(ARB), addParticipant(ARB)));
    await assertFails(linkBatch(db, proof(STRANGER), (batch, client, version) => {
      addArbiter(STRANGER)(batch, client, version);
      addParticipant(STRANGER)(batch);
    }));
  });

  test("a previous linkProof cannot be replayed to relink an arbiter", async () => {
    const db = as(ARB);
    const addStranger = (batch, db, version) => batch.update(doc(db, racePath), {
      snapshotVersion: version + 1,
      arbiters: [ARB, STRANGER],
      arbiterInfo: { [ARB]: { name: "Арбитр" }, [STRANGER]: { name: "Новое имя" } },
    });
    await assertSucceeds(linkBatch(db, proof(STRANGER), addStranger));
    await assertSucceeds(updateRaceWithFence(db, {
      arbiters: [ARB],
      arbiterInfo: { [ARB]: { name: "Арбитр" } },
    }));
    await assertFails(updateRaceWithFence(db, {
      arbiters: [ARB, STRANGER],
      arbiterInfo: { [ARB]: { name: "Арбитр" }, [STRANGER]: { name: "Новое имя" } },
    }));
  });

  test("the invite code of a link is seen only by managers", async () => {
    await seedBase({ race: { publicPage: true } });
    await assertSucceeds(
      linkBatch(as(ARB), proof(PARTNER), (batch, db) => {
        batch.update(doc(db, participantPath), {
          memberUids: [MEMBER, PARTNER],
          members: participantData([MEMBER, PARTNER]).members,
        });
        batch.set(doc(db, memberPath(PARTNER)), membershipData(PARTNER));
      }),
    );
    const code = CODES[PARTNER];
    // participants: the race, their crew and the published list have no code
    for (const db of [unauth(), as(STRANGER)]) {
      await assertFails(getDoc(doc(db, racePath)));
      await assertFails(getDoc(doc(db, proofPath)));
    }
    for (const db of [as(MEMBER), as(PARTNER)]) {
      const race = await assertSucceeds(getDoc(doc(db, racePath)));
      expect(JSON.stringify(race.data())).not.toContain(code);
      expect(race.data().linkProof).toBeUndefined();
      await assertFails(getDoc(doc(db, proofPath)));
      await assertFails(getDocs(collection(db, `${racePath}/private`)));
    }
    for (const uid of [MEMBER, PARTNER]) {
      const crew = await assertSucceeds(getDoc(doc(as(uid), participantPath)));
      expect(JSON.stringify(crew.data())).not.toContain(code);
      const membership = await assertSucceeds(getDoc(doc(as(uid), memberPath(uid))));
      expect(JSON.stringify(membership.data())).not.toContain(code);
    }
    await assertFails(getDoc(doc(as(ORG2), proofPath)));
    await assertFails(getDoc(doc(as(STRANGER), proofPath)));
    // managers read it (they typed the code themselves)
    await assertSucceeds(getDoc(doc(as(ORG), proofPath)));
    await assertSucceeds(getDoc(doc(as(ARB), proofPath)));
    // nobody else writes it
    await assertFails(setDoc(doc(as(MEMBER), proofPath), proof(MEMBER)));
  });

  test("arbiter cards (name, contact): managers write them, only for the race's arbiters", async () => {
    await assertSucceeds(
      updateRaceWithFence(as(ARB), { [`arbiterInfo.${ARB}`]: { name: "Арбитр", contact: "+7 911 000-00-00" } }),
    );
    await assertSucceeds(
      updateRaceWithFence(as(ORG), { [`arbiterInfo.${ARB}.contact`]: "https://t.me/arbiter" }),
    );
    await assertFails(updateDoc(doc(as(ARB), racePath), { [`arbiterInfo.${STRANGER}`]: { name: "Не арбитр" } }));
    await assertFails(updateDoc(doc(as(ARB), racePath), { arbiterInfo: "строка" }));
    await assertFails(updateDoc(doc(as(MEMBER), racePath), { [`arbiterInfo.${ARB}.contact`]: "подделка" }));
    await assertFails(updateDoc(doc(as(ORG2), racePath), { [`arbiterInfo.${ARB}.contact`]: "подделка" }));
    // visible to members; the public sees the cards in the publicRaces snapshot, not the race
    const seen = await assertSucceeds(getDoc(doc(as(MEMBER), racePath)));
    expect(seen.data().arbiterInfo[ARB].contact).toBe("https://t.me/arbiter");
    await assertSucceeds(updateRaceWithFence(as(ORG), { publicPage: true }));
    await assertFails(getDoc(doc(unauth(), racePath)));
  });

  test("membership documents are created only by invite code", async () => {
    const db = as(ARB);
    const addMembership = (uid, data = membershipData(uid)) => (batch) =>
      batch.set(doc(db, memberPath(uid)), data);
    // participant uids are never stored in the race document
    await assertFails(updateDoc(doc(db, racePath), { memberUids: [MEMBER] }));
    await assertFails(setDoc(doc(db, memberPath(PARTNER)), membershipData(PARTNER)));
    await assertFails(linkBatch(db, { uid: PARTNER, code: CODES[STRANGER] }, addMembership(PARTNER)));
    await assertFails(linkBatch(db, { uid: ANON, code: "ANON2345" }, addMembership(ANON)));
    // the proof of PARTNER does not create a membership for someone else
    await assertFails(linkBatch(db, proof(PARTNER), addMembership(STRANGER)));
    await assertFails(
      linkBatch(db, proof(PARTNER), addMembership(PARTNER, { ...membershipData(PARTNER), uid: STRANGER })),
    );
    await assertFails(
      linkBatch(db, proof(PARTNER), addMembership(PARTNER, { ...membershipData(PARTNER), raceId: "race-2" })),
    );
    await assertFails(
      linkBatch(db, proof(PARTNER), addMembership(PARTNER, { ...membershipData(PARTNER), code: CODES[PARTNER] })),
    );
    // the account itself or another organizer cannot link
    await assertFails(linkBatch(as(PARTNER), proof(PARTNER), (batch, d) => batch.set(doc(d, memberPath(PARTNER)), membershipData(PARTNER))));
    await assertFails(linkBatch(as(ORG2), proof(PARTNER), (batch, d) => batch.set(doc(d, memberPath(PARTNER)), membershipData(PARTNER))));
    await assertFails(linkBatch(db, proof(PARTNER), addMembership(PARTNER)));
    await assertSucceeds(linkBatch(db, proof(PARTNER), (batch) => {
      batch.update(doc(db, participantPath), participantData([MEMBER, PARTNER]));
      addMembership(PARTNER)(batch);
    }));
    await assertSucceeds(updateDoc(doc(db, memberPath(PARTNER)), { raceNumber: 7 }));
    await assertFails(updateDoc(doc(db, memberPath(PARTNER)), { raceNumber: -1 }));
    await assertFails(updateDoc(doc(db, memberPath(PARTNER)), { raceNumber: 8 }));
    await assertFails(setDoc(doc(db, memberPath(PARTNER)), membershipData(PARTNER, "p2")));
    await assertFails(deleteDoc(doc(as(ORG), memberPath(PARTNER))));
    const unlink = writeBatch(db);
    unlink.update(doc(db, participantPath), participantData([MEMBER]));
    unlink.delete(doc(db, memberPath(PARTNER)));
    await assertSucceeds(unlink.commit());
    await assertFails(deleteDoc(doc(as(MEMBER), memberPath(MEMBER))));
  });

  test("a previous linkProof cannot be replayed to relink a crew account", async () => {
    const db = as(ARB);
    const addPartner = (batch) => {
      batch.update(doc(db, participantPath), {
        memberUids: [MEMBER, PARTNER],
        members: participantData([MEMBER, PARTNER]).members,
      });
      batch.set(doc(db, memberPath(PARTNER)), membershipData(PARTNER));
    };
    await assertSucceeds(linkBatch(db, proof(PARTNER), addPartner));

    const unlink = writeBatch(db);
    unlink.update(doc(db, participantPath), {
      memberUids: [MEMBER],
      members: participantData([MEMBER]).members,
    });
    unlink.delete(doc(db, memberPath(PARTNER)));
    await assertSucceeds(unlink.commit());

    // The old proof still exists and its invite code is valid, but it was not written now.
    await assertFails(linkBatch(db, null, addPartner));
  });

  test("status: DRAFT → PUBLISHED → CLOSED → PUBLISHED; never back to DRAFT", async () => {
    const db = as(ORG);
    await assertFails(updateDoc(doc(db, racePath), { status: "RUNNING" }));
    await assertFails(updateDoc(doc(db, racePath), { status: "CLOSED" }));
    await assertSucceeds(updateRaceWithFence(db, { status: "PUBLISHED" }));
    await assertFails(updateDoc(doc(db, racePath), { status: "DRAFT" }));
    await assertSucceeds(updateRaceWithFence(as(ARB), { status: "CLOSED" }));
    await assertFails(updateDoc(doc(db, racePath), { status: "DRAFT" }));
    await assertSucceeds(updateRaceWithFence(db, { status: "PUBLISHED" }));
  });

  test("direct race deletion is denied for all clients", async () => {
    await assertFails(deleteDoc(doc(as(ARB), racePath)));
    await assertFails(deleteDoc(doc(as(ORG2), racePath)));
    await assertFails(deleteDoc(doc(as(ORG), racePath)));
    await seedBase({ race: { status: "PUBLISHED" } });
    await assertFails(deleteDoc(doc(as(ORG), racePath)));
  });
});

describe("races: read", () => {
  beforeEach(() => seedBase());

  test("managers and members read the race; others cannot (non-public race)", async () => {
    for (const uid of [ORG, ARB, MEMBER]) {
      await assertSucceeds(getDoc(doc(as(uid), racePath)));
    }
    for (const uid of [ORG2, STRANGER, PARTNER]) {
      await assertFails(getDoc(doc(as(uid), racePath)));
    }
    await assertFails(getDoc(doc(asAnon(), racePath)));
    await assertFails(getDoc(doc(unauth(), racePath)));
  });

  test("a public race is not readable by everyone: the public page uses the publicRaces snapshot", async () => {
    await seedBase({ race: { publicPage: true } });
    for (const db of [unauth(), as(STRANGER), asAnon()]) {
      await assertFails(getDoc(doc(db, racePath)));
      await assertFails(getDocs(collection(db, `${racePath}/checkpoints`)));
      await assertFails(getDocs(collection(db, `${racePath}/publicParticipants`)));
      await assertFails(getDocs(query(collection(db, "races"), where("publicPage", "==", true))));
      await assertFails(getDocs(collection(db, `${racePath}/participants`)));
      await assertFails(getDoc(doc(db, contactPath)));
    }
  });

  test("participant uids are seen only by managers and by the participants themselves", async () => {
    await seedBase({ race: { publicPage: true }, participantUids: [MEMBER, PARTNER] });
    // the race document carries no participant uids (even for those who may read it)
    const race = await assertSucceeds(getDoc(doc(as(ARB), racePath)));
    expect(JSON.stringify(race.data())).not.toContain(MEMBER);
    expect(JSON.stringify(race.data())).not.toContain(PARTNER);
    // public reader / stranger: no race, no memberships
    for (const db of [unauth(), as(STRANGER)]) {
      await assertFails(getDoc(doc(db, racePath)));
      await assertFails(getDocs(collection(db, `${racePath}/members`)));
      await assertFails(getDoc(doc(db, memberPath(MEMBER))));
      await assertFails(getDocs(query(collectionGroup(db, "members"), where("uid", "==", MEMBER))));
    }
    // a participant sees their own membership, not the others'
    await assertSucceeds(getDoc(doc(as(MEMBER), memberPath(MEMBER))));
    await assertFails(getDoc(doc(as(MEMBER), memberPath(PARTNER))));
    await assertFails(getDocs(collection(as(MEMBER), `${racePath}/members`)));
    // managers see all
    await assertSucceeds(getDocs(collection(as(ARB), `${racePath}/members`)));
    await assertSucceeds(getDocs(collection(as(ORG), `${racePath}/members`)));
    await assertFails(getDocs(collection(as(ORG2), `${racePath}/members`)));
  });

  test("a missing race reads as not found for signed-in users", async () => {
    const snap = await assertSucceeds(getDoc(doc(as(STRANGER), "races/missing")));
    expect(snap.exists()).toBe(false);
  });

  test("console queries: races where I am an arbiter / which I created", async () => {
    const byArbiter = await assertSucceeds(
      getDocs(query(collection(as(ARB), "races"), where("arbiters", "array-contains", ARB))),
    );
    expect(byArbiter.size).toBe(1);
    const byCreator = await assertSucceeds(
      getDocs(query(collection(as(ORG), "races"), where("createdBy", "==", ORG))),
    );
    expect(byCreator.size).toBe(1);
    await assertFails(getDocs(query(collection(as(ORG2), "races"), where("createdBy", "==", ORG))));
    await assertFails(getDocs(collection(as(ORG), "races")));
  });

  test("app query «Мои гонки»: my memberships (collection group), then the races and my crew", async () => {
    const db = as(MEMBER);
    const memberships = await assertSucceeds(
      getDocs(query(collectionGroup(db, "members"), where("uid", "==", MEMBER))),
    );
    expect(memberships.docs.map((d) => d.data().raceId)).toEqual([RACE]);
    // the membership opens the non-public race, its legend and the published list
    await assertSucceeds(getDoc(doc(db, racePath)));
    const crews = await assertSucceeds(
      getDocs(query(collection(db, `${racePath}/participants`), where("memberUids", "array-contains", MEMBER))),
    );
    expect(crews.docs.map((d) => d.id)).toEqual([PID]);
    await assertSucceeds(getDoc(doc(db, participantPath)));
    await assertSucceeds(getDocs(collection(db, `${racePath}/checkpoints`)));
    await assertSucceeds(getDocs(collection(db, `${racePath}/publicParticipants`)));
    // not all participants, not the contacts
    await assertFails(getDocs(collection(db, `${racePath}/participants`)));
    await assertFails(getDoc(doc(db, contactPath)));
    // a stranger: no membership, no access to the non-public race
    const stranger = as(STRANGER);
    await assertFails(getDocs(query(collectionGroup(stranger, "members"), where("uid", "==", MEMBER))));
    await assertFails(getDocs(collectionGroup(stranger, "members")));
    const none = await assertSucceeds(
      getDocs(query(collectionGroup(stranger, "members"), where("uid", "==", STRANGER))),
    );
    expect(none.size).toBe(0);
    await assertFails(getDoc(doc(stranger, racePath)));
    await assertFails(getDocs(collection(stranger, `${racePath}/checkpoints`)));
    await assertFails(getDocs(collection(stranger, `${racePath}/publicParticipants`)));
    // an unlinked member loses access together with the membership
    const manager = as(ARB);
    const unlink = writeBatch(manager);
    unlink.update(doc(manager, participantPath), participantData([]));
    unlink.delete(doc(manager, memberPath(MEMBER)));
    await assertSucceeds(unlink.commit());
    await assertFails(getDoc(doc(db, racePath)));
  });
});

describe("race subcollections: write", () => {
  beforeEach(() => seedBase());

  test("managers write checkpoints and the published list; members and others cannot", async () => {
    for (const uid of [ORG, ARB]) {
      const db = as(uid);
      let current = await getDoc(doc(db, racePath));
      let batch = writeBatch(db);
      batch.update(doc(db, racePath), { snapshotVersion: (current.data().snapshotVersion ?? 0) + 1 });
      batch.set(doc(db, `${racePath}/checkpoints/cp2`), { code: "2", group: 2, description: "КП", coordinates: "59.95, 30.33" });
      await assertSucceeds(batch.commit());
      current = await getDoc(doc(db, racePath));
      batch = writeBatch(db);
      batch.update(doc(db, racePath), { snapshotVersion: (current.data().snapshotVersion ?? 0) + 1 });
      batch.delete(doc(db, `${racePath}/checkpoints/cp2`));
      await assertSucceeds(batch.commit());
      await assertFails(setDoc(doc(db, `${racePath}/publicParticipants/p2`), { raceNumber: 8 }));
      current = await getDoc(doc(db, racePath));
      batch = writeBatch(db);
      batch.update(doc(db, racePath), {
        snapshotVersion: current.data().snapshotVersion + 1,
        participantsPublishOwner: uid,
        participantsPublishLeaseUntil: Timestamp.fromMillis(Date.now() + 110_000),
      });
      batch.set(doc(db, `${racePath}/publicParticipants/p2`), { raceNumber: 8 });
      await assertSucceeds(batch.commit());
      await assertSucceeds(updateRaceWithFence(db, {
        participantsPublishOwner: null,
        participantsPublishLeaseUntil: null,
      }));
    }
    for (const uid of [MEMBER, ORG2, STRANGER]) {
      const db = as(uid);
      await assertFails(setDoc(doc(db, `${racePath}/checkpoints/cp2`), { code: "2" }));
      await assertFails(setDoc(doc(db, `${racePath}/publicParticipants/p2`), { raceNumber: 8 }));
    }
  });

  test("published-list writes are limited to the unexpired lease owner", async () => {
    await updateRaceWithFence(as(ORG), {
      participantsPublishOwner: ORG,
      participantsPublishLeaseUntil: Timestamp.fromMillis(Date.now() + 110_000),
    });
    await assertFails(setDoc(doc(as(ARB), `${racePath}/publicParticipants/p2`), { raceNumber: 8 }));
    await updateRaceWithFence(as(ORG), {
      participantsPublishLeaseUntil: Timestamp.fromMillis(Date.now() - 1_000),
    });
    await assertFails(setDoc(doc(as(ORG), `${racePath}/publicParticipants/p2`), { raceNumber: 8 }));
  });

  test("participants: managers create and edit; accounts are linked by invite code only", async () => {
    const db = as(ARB);
    await assertSucceeds(setDoc(doc(db, `${racePath}/participants/p2`), participantData([], { id: "p2" })));
    const p3 = participantData([STRANGER], { id: "p3" });
    const createP3 = (extra = {}) => (batch) => {
      batch.set(doc(db, `${racePath}/participants/p3`), { ...p3, ...extra });
      batch.set(doc(db, memberPath(STRANGER)), membershipData(STRANGER, "p3"));
    };
    await assertFails(setDoc(doc(db, `${racePath}/participants/p3`), p3));
    await assertFails(linkBatch(db, { uid: STRANGER, code: CODES[MEMBER] }, createP3()));
    // the proof is not stored in the participant document (crew members read it)
    await assertFails(linkBatch(db, proof(STRANGER), createP3({ linkProof: proof(STRANGER) })));
    await assertSucceeds(linkBatch(db, proof(STRANGER), createP3()));
    // second member of an existing crew
    const addPartner = (uid) => (batch) => {
      batch.update(doc(db, participantPath), {
        memberUids: [MEMBER, uid],
        members: participantData([MEMBER, uid]).members,
      });
      batch.set(doc(db, memberPath(uid)), membershipData(uid));
      return batch;
    };
    // the stale proof (STRANGER) does not prove PARTNER
    await assertFails(addPartner(PARTNER)(writeBatch(db)).commit());
    await assertFails(linkBatch(db, { uid: PARTNER, code: CODES[STRANGER] }, addPartner(PARTNER)));
    await assertFails(linkBatch(db, { uid: ANON, code: "ANON2345" }, addPartner(ANON)));
    await assertSucceeds(linkBatch(db, proof(PARTNER), addPartner(PARTNER)));
    // unlink without proof
    const unlink = writeBatch(db);
    unlink.update(doc(db, participantPath), participantData([MEMBER]));
    unlink.delete(doc(db, memberPath(PARTNER)));
    await assertSucceeds(unlink.commit());
    await assertSucceeds(deleteDoc(doc(db, `${racePath}/participants/p2`)));
    // members and others cannot edit
    await assertFails(updateDoc(doc(as(MEMBER), participantPath), { raceNumber: 1 }));
    await assertFails(updateDoc(doc(as(ORG2), participantPath), { raceNumber: 1 }));
  });

  test("linked account names stay private to race managers, including after phone changes", async () => {
    const names = { [MEMBER]: "Account Name" };
    for (const uid of [ORG, ARB]) {
      const ref = doc(as(uid), contactPath);
      await assertSucceeds(setDoc(ref, { phone: "+123456789", accountNames: names }));
      await assertSucceeds(updateDoc(ref, { phone: null }));
      expect((await assertSucceeds(getDoc(ref))).data()).toEqual({ phone: null, accountNames: names });
    }
    for (const uid of [MEMBER, PARTNER, ORG2, STRANGER, ANON]) {
      const ref = doc(as(uid), contactPath);
      await assertFails(getDoc(ref));
      await assertFails(updateDoc(ref, { accountNames: {} }));
    }
  });

  test("contact phone: only the race's managers read and write", async () => {
    for (const uid of [ORG, ARB]) {
      const db = as(uid);
      await assertSucceeds(getDoc(doc(db, contactPath)));
      await assertSucceeds(setDoc(doc(db, contactPath), { phone: null }));
    }
    for (const uid of [MEMBER, ORG2, STRANGER]) {
      const db = as(uid);
      await assertFails(getDoc(doc(db, contactPath)));
      await assertFails(setDoc(doc(db, contactPath), { phone: "1" }));
    }
  });
});

describe("race chronicles (logs)", () => {
  test("a linked member creates the crew's chronicle; others cannot", async () => {
    await seedBase();
    const member = as(MEMBER);
    const create = writeBatch(member);
    create.set(doc(member, `races/${RACE}/participants/${PID}/raceChronicle/reservation`), { logId: LOG, participantId: PID });
    create.set(doc(member, logPath), raceLogData(MEMBER, [MEMBER], { chronicleReservationId: PID }));
    await assertSucceeds(create.commit());
    const duplicate = writeBatch(member);
    duplicate.set(doc(member, "races/race-1/participants/p1/raceChronicle/reservation"), { logId: "l2", participantId: PID });
    duplicate.set(doc(member, "logs/l2"), raceLogData(MEMBER, [MEMBER], { id: "l2", chronicleReservationId: PID }));
    await assertFails(duplicate.commit());
    const release = writeBatch(member);
    release.delete(doc(member, logPath));
    release.delete(doc(member, `races/${RACE}/participants/${PID}/raceChronicle/reservation`));
    await assertSucceeds(release.commit());
    const recreate = writeBatch(member);
    recreate.set(doc(member, `races/${RACE}/participants/${PID}/raceChronicle/reservation`), { logId: LOG, participantId: PID });
    recreate.set(doc(member, logPath), raceLogData(MEMBER, [MEMBER], { chronicleReservationId: PID }));
    await assertSucceeds(recreate.commit());
    // stranger claiming the crew
    await assertFails(
      setDoc(doc(as(STRANGER), "logs/l2"), raceLogData(STRANGER, [MEMBER], { id: "l2" })),
    );
    await assertFails(
      setDoc(doc(as(STRANGER), "logs/l2"), raceLogData(STRANGER, [STRANGER], { id: "l2" })),
    );
    // member with wrong memberUids
    await assertFails(
      setDoc(doc(as(MEMBER), "logs/l2"), raceLogData(MEMBER, [MEMBER, STRANGER], { id: "l2" })),
    );
    // missing participant
    await assertFails(
      setDoc(doc(as(MEMBER), "logs/l2"), raceLogData(MEMBER, [MEMBER], { id: "l2", participantId: "nope" })),
    );
  });

  test("a personal chronicle cannot carry memberUids", async () => {
    const db = as(MEMBER);
    const personal = { id: "p", userId: MEMBER, raceId: "", name: "x", creationTime: Timestamp.now() };
    await assertSucceeds(setDoc(doc(db, "logs/p"), { ...personal, memberUids: [] }));
    await assertFails(setDoc(doc(db, "logs/p2"), { ...personal, id: "p2", memberUids: [STRANGER] }));
    await assertFails(updateDoc(doc(db, "logs/p"), { memberUids: [MEMBER, STRANGER] }));
    await assertFails(getDoc(doc(as(STRANGER), "logs/p")));
  });

  test("members read and write records and history; arbiters only read", async () => {
    await seedBase({ withLog: true });
    const member = as(MEMBER);
    await assertSucceeds(getDoc(doc(member, logPath)));
    await assertSucceeds(setDoc(doc(member, `${logPath}/records/r2`), recordData()));
    await assertSucceeds(updateDoc(doc(member, `${logPath}/records/r1`), { deleted: true }));
    await assertSucceeds(setDoc(doc(member, `${logPath}/records/r1/history/h1`), { text: "" }));
    await assertFails(deleteDoc(doc(member, `${logPath}/records/r1`)));
    await assertFails(updateDoc(doc(member, `${logPath}/records/r1/history/h1`), { text: "подделка" }));
    await assertSucceeds(updateDoc(doc(member, logPath), { name: "Новое имя" }));

    const arbiter = as(ARB);
    await assertSucceeds(getDoc(doc(arbiter, logPath)));
    await assertSucceeds(getDocs(collection(arbiter, `${logPath}/records`)));
    await assertSucceeds(getDocs(collection(arbiter, `${logPath}/records/r1/history`)));
    const raceLogs = await assertSucceeds(
      getDocs(query(collection(arbiter, "logs"), where("raceId", "==", RACE))),
    );
    expect(raceLogs.size).toBe(1);
    await assertFails(setDoc(doc(arbiter, `${logPath}/records/r3`), recordData()));
    await assertFails(updateDoc(doc(arbiter, logPath), { name: "арбитр" }));

    // The organizer sees the log document to manage the crew but cannot read its content.
    const organizer = as(ORG);
    await assertSucceeds(getDoc(doc(organizer, logPath)));
    await assertSucceeds(getDocs(query(collection(organizer, "logs"), where("raceId", "==", RACE))));
    await assertFails(getDocs(collection(organizer, `${logPath}/records`)));
    for (const uid of [ORG2, STRANGER]) {
      const db = as(uid);
      await assertFails(getDoc(doc(db, logPath)));
      await assertFails(getDocs(collection(db, `${logPath}/records`)));
      await assertFails(getDocs(query(collection(db, "logs"), where("raceId", "==", RACE))));
      await assertFails(setDoc(doc(db, `${logPath}/records/r3`), recordData()));
    }
  });

  test("raceId, participantId and memberUids are not changed by members (except sync)", async () => {
    await seedBase({ withLog: true });
    const db = as(MEMBER);
    await assertFails(updateDoc(doc(db, logPath), { raceId: "race-2" }));
    await assertFails(updateDoc(doc(db, logPath), { raceId: "" }));
    await assertFails(updateDoc(doc(db, logPath), { participantId: "p2" }));
    await assertFails(updateDoc(doc(db, logPath), { memberUids: [MEMBER, STRANGER] }));
    await assertFails(updateDoc(doc(db, logPath), { userId: STRANGER }));
    // old app versions overwrite the document without the race fields — rejected
    const { raceId, participantId, memberUids, ...oldAppLog } = raceLogData(MEMBER, [MEMBER]);
    await assertFails(setDoc(doc(db, logPath), { ...oldAppLog, raceId: "" }));
  });

  test("after the partner is linked, memberUids are synced and the partner gets access", async () => {
    await seedBase({ withLog: true, participantUids: [MEMBER, PARTNER] });
    // log still has [MEMBER]; participant now has [MEMBER, PARTNER]
    await env.withSecurityRulesDisabled(async (ctx) => {
      await updateDoc(doc(ctx.firestore(), logPath), { memberUids: [MEMBER] });
    });
    await assertFails(getDoc(doc(as(PARTNER), logPath)));
    await assertSucceeds(updateDoc(doc(as(MEMBER), logPath), { memberUids: [MEMBER, PARTNER] }));
    const partner = as(PARTNER);
    await assertSucceeds(getDoc(doc(partner, logPath)));
    await assertSucceeds(setDoc(doc(partner, `${logPath}/records/r2`), recordData()));
    // the partner's chronicle list
    const mine = await assertSucceeds(
      getDocs(query(collection(partner, "logs"), where("memberUids", "array-contains", PARTNER))),
    );
    expect(mine.size).toBe(1);
  });

  test("an arbiter may sync memberUids only", async () => {
    await seedBase({ withLog: true, participantUids: [MEMBER, PARTNER] });
    await env.withSecurityRulesDisabled(async (ctx) => {
      await updateDoc(doc(ctx.firestore(), logPath), { memberUids: [MEMBER] });
    });
    const db = as(ARB);
    await assertFails(updateDoc(doc(db, logPath), { memberUids: [MEMBER, PARTNER], name: "x" }));
    await assertFails(updateDoc(doc(db, logPath), { memberUids: [ARB] }));
    await assertSucceeds(updateDoc(doc(db, logPath), { memberUids: [MEMBER, PARTNER] }));
  });

  test("an unlinked member loses write access (the creator still reads via userId)", async () => {
    await seedBase({ withLog: true, participantUids: [PARTNER] });
    // participant now has only PARTNER; arbiter syncs the log
    await assertSucceeds(updateDoc(doc(as(ARB), logPath), { memberUids: [PARTNER] }));
    const db = as(MEMBER);
    await assertSucceeds(getDoc(doc(db, logPath)));
    await assertFails(setDoc(doc(db, `${logPath}/records/r2`), recordData()));
    await assertFails(updateDoc(doc(db, logPath), { name: "x" }));
  });

  test.each(["FINISH", "RETIRE", "LIFT"])("publication freezes %s and its history for both partners", async (type) => {
    const recordPath = `${logPath}/records/r1`;
    const historyPath = `${recordPath}/history/h1`;
    await seedBase({
      participantUids: [MEMBER, STRANGER], withLog: true,
      race: {
        status: "PUBLISHED", publicPage: false, startAt: hoursFromNow(-2), controlEndsAt: hoursFromNow(-1),
        chroniclesEffectiveAt: hoursFromNow(1),
      },
    });
    await seed({
      [recordPath]: { ...recordData(), type },
      "logs/personal": { userId: MEMBER, raceId: "", memberUids: [] },
    });

    const member = as(MEMBER);
    await assertSucceeds(updateDoc(doc(member, recordPath), { text: "до срока публикации" }));
    await assertSucceeds(setDoc(doc(member, historyPath), { text: "ранняя версия" }));

    await env.withSecurityRulesDisabled((ctx) => {
      const db = ctx.firestore();
      return updateDoc(doc(db, racePath), { chroniclesEffectiveAt: hoursFromNow(-1) });
    });
    await assertFails(updateDoc(doc(member, recordPath), { text: "публикация ещё не завершена" }));
    await assertFails(setDoc(doc(member, `${recordPath}/history/late`), { text: "поздняя версия" }));
    await env.withSecurityRulesDisabled((ctx) => {
      return updateDoc(doc(ctx.firestore(), racePath), { chroniclesPublishedAt: serverTimestamp() });
    });

    for (const uid of [MEMBER, STRANGER]) {
      const partner = as(uid);
      await assertSucceeds(getDoc(doc(partner, recordPath)));
      await assertSucceeds(getDoc(doc(partner, historyPath)));
      await assertFails(updateDoc(doc(partner, recordPath), { text: "после публикации" }));
      await assertFails(updateDoc(doc(partner, recordPath), { deleted: true }));
      await assertFails(updateDoc(doc(partner, logPath), { timeZone: "UTC" }));
      await assertFails(setDoc(doc(partner, `${logPath}/records/new`), recordData()));
      await assertFails(setDoc(doc(partner, `${recordPath}/history/h2`), { text: "закрытая история" }));
    }
    await assertSucceeds(setDoc(doc(member, "logs/personal/records/new"), recordData()));
  });

  test("a published crew cannot attach a new original", async () => {
    await seedBase({ race: { status: "PUBLISHED", chroniclesPublishedAt: hoursFromNow(-1) } });
    await seed({ "logs/p": { id: "p", userId: MEMBER, raceId: "", memberUids: [] } });
    const member = as(MEMBER);
    const attach = writeBatch(member);
    attach.set(doc(member, `races/${RACE}/participants/${PID}/raceChronicle/reservation`), { logId: "p", participantId: PID });
    attach.update(doc(member, "logs/p"), {
      raceId: RACE, participantId: PID, memberUids: [MEMBER], chronicleReservationId: PID,
    });
    await assertFails(attach.commit());
  });

  test("an unlinked member loses records and edits at once, before memberUids are synced", async () => {
    // PARTNER was unlinked: the participant has only MEMBER, the log still lists both.
    await seedBase({ withLog: true, participantUids: [MEMBER] });
    await env.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await updateDoc(doc(db, logPath), { memberUids: [MEMBER, PARTNER] });
      await setDoc(doc(db, `${logPath}/records/r1/history/h1`), { text: "" });
    });
    const partner = as(PARTNER);
    // the log document itself stays visible until the sync (the list query relies on the copy)
    await assertSucceeds(getDoc(doc(partner, logPath)));
    await assertFails(getDocs(collection(partner, `${logPath}/records`)));
    await assertFails(getDoc(doc(partner, `${logPath}/records/r1`)));
    await assertFails(getDocs(collection(partner, `${logPath}/records/r1/history`)));
    await assertFails(setDoc(doc(partner, `${logPath}/records/r2`), recordData()));
    await assertFails(setDoc(doc(partner, `${logPath}/records/r1/history/h2`), { text: "" }));
    await assertFails(updateDoc(doc(partner, logPath), { name: "x" }));
    await assertFails(deleteDoc(doc(partner, logPath)));
    // the remaining member keeps working and syncs the copy
    const member = as(MEMBER);
    await assertSucceeds(getDocs(collection(member, `${logPath}/records`)));
    await assertSucceeds(setDoc(doc(member, `${logPath}/records/r2`), recordData()));
    await assertSucceeds(updateDoc(doc(member, logPath), { memberUids: [MEMBER] }));
    await assertFails(getDoc(doc(partner, logPath)));
  });

  test("a personal chronicle is attached to the race by a linked member only", async () => {
    await seedBase();
    const personal = { id: "p", userId: MEMBER, raceId: "", teamId: "", name: "x", creationTime: Timestamp.now() };
    await seed({ "logs/p": personal, "logs/s": { ...personal, id: "s", userId: STRANGER } });
    await assertFails(
      updateDoc(doc(as(STRANGER), "logs/s"), { raceId: RACE, participantId: PID, memberUids: [MEMBER] }),
    );
    await assertFails(
      updateDoc(doc(as(MEMBER), "logs/p"), { raceId: RACE, participantId: PID, memberUids: [MEMBER, STRANGER] }),
    );
    const member = as(MEMBER);
    const attach = writeBatch(member);
    attach.set(doc(member, `races/${RACE}/participants/${PID}/raceChronicle/reservation`), { logId: "p", participantId: PID });
    attach.update(doc(member, "logs/p"), {
      raceId: RACE, participantId: PID, memberUids: [MEMBER], chronicleReservationId: PID,
    });
    await assertSucceeds(attach.commit());
    await assertSucceeds(getDoc(doc(as(ARB), "logs/p")));
  });

  for (const race of [{ deleting: true }, { cancellation: "IN_PROGRESS" }, { cancellation: "COMPLETED" }]) {
    test(`blocks race attachments when the lifecycle is fenced: ${JSON.stringify(race)}`, async () => {
      await seedBase({ race });
      await seed({ "logs/p": {
        id: "p", userId: MEMBER, raceId: "", teamId: "", name: "x", creationTime: Timestamp.now(),
      } });
      const member = as(MEMBER);
      const attach = writeBatch(member);
      attach.set(doc(member, `races/${RACE}/participants/${PID}/raceChronicle/reservation`), {
        logId: "p", participantId: PID,
      });
      attach.update(doc(member, "logs/p"), {
        raceId: RACE, participantId: PID, memberUids: [MEMBER], chronicleReservationId: PID,
      });
      await assertFails(attach.commit());
      await assertFails(updateRaceWithFence(as(ORG), { status: "PUBLISHED" }));
      await assertSucceeds(setDoc(doc(member, "logs/p/records/r1"), recordData()));
    });
  }

  test("a race chronicle is deleted by a member only before the start", async () => {
    await seedBase({ withLog: true, race: { startAt: hoursFromNow(1) } });
    await assertFails(deleteDoc(doc(as(ARB), logPath)));
    await assertSucceeds(deleteDoc(doc(as(MEMBER), logPath)));

    await seedBase({ withLog: true, race: { startAt: hoursFromNow(-1) } });
    await assertFails(deleteDoc(doc(as(MEMBER), logPath)));
  });
});

describe("atomic crew and chronicle ownership", () => {
  const reservationPath = `${participantPath}/raceChronicle/reservation`;
  const historyPath = `${logPath}/records/r1/history/h1`;

  async function seedReserved(race = {}, participantUids = [MEMBER, PARTNER]) {
    await seedBase({ race, participantUids, withLog: true });
    await seed({
      [logPath]: raceLogData(MEMBER, participantUids, { chronicleReservationId: PID, customField: "retained" }),
      [reservationPath]: { logId: LOG, participantId: PID },
      [historyPath]: { text: "before edit" },
    });
  }

  function unlink(manager, uid, remaining) {
    const batch = writeBatch(manager);
    batch.update(doc(manager, participantPath), participantData(remaining));
    batch.delete(doc(manager, memberPath(uid)));
    return batch;
  }

  function returnOriginal(batch, manager, reset = { sharingResetAt: serverTimestamp() }) {
    batch.update(doc(manager, logPath), {
      raceId: "",
      participantId: deleteField(),
      chronicleReservationId: deleteField(),
      memberUids: deleteField(),
      ...reset,
    });
    batch.delete(doc(manager, reservationPath));
    return batch;
  }

  test("a partner's account and access to the original are removed in one commit", async () => {
    await seedReserved();
    const manager = as(ARB);
    await assertFails(unlink(manager, PARTNER, [MEMBER]).commit());
    const batch = unlink(manager, PARTNER, [MEMBER]);
    batch.update(doc(manager, logPath), { memberUids: [MEMBER] });
    await assertSucceeds(batch.commit());
    const partner = as(PARTNER);
    const logs = await assertSucceeds(getDocs(query(collection(partner, "logs"), where("memberUids", "array-contains", PARTNER))));
    expect(logs.empty).toBe(true);
    await assertFails(getDoc(doc(partner, historyPath)));
    await assertSucceeds(getDoc(doc(as(MEMBER), historyPath)));
  });

  test("unlinking the owner returns the same ID and preserves unrelated fields, records and history", async () => {
    await seedReserved();
    const manager = as(ORG);
    const owner = as(MEMBER);
    const before = (await getDoc(doc(owner, logPath))).data();
    await assertFails(updateDoc(doc(owner, logPath), { raceId: "" }));
    await assertFails(returnOriginal(unlink(manager, MEMBER, [PARTNER]), manager, {}).commit());
    await assertFails(returnOriginal(unlink(manager, MEMBER, [PARTNER]), manager, {
      sharingResetAt: Timestamp.fromMillis(1000),
    }).commit());
    await assertSucceeds(returnOriginal(unlink(manager, MEMBER, [PARTNER]), manager).commit());
    const { participantId, chronicleReservationId, memberUids, ...rest } = before;
    expect(participantId).toBe(PID);
    expect(chronicleReservationId).toBe(PID);
    expect(memberUids).toEqual([MEMBER, PARTNER]);
    const returned = (await getDoc(doc(owner, logPath))).data();
    expect(returned).toEqual({ ...rest, raceId: "", sharingResetAt: expect.any(Timestamp) });
    await assertFails(updateDoc(doc(owner, logPath), { sharingResetAt: deleteField() }));
    await assertFails(updateDoc(doc(owner, logPath), { sharingResetAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(doc(owner, logPath), { name: "Личная" }));
    expect((await getDoc(doc(owner, logPath))).data().sharingResetAt).toEqual(returned.sharingResetAt);
    expect((await getDoc(doc(manager, reservationPath))).exists()).toBe(false);
    await assertSucceeds(getDoc(doc(owner, historyPath)));
    await assertSucceeds(updateDoc(doc(owner, `${logPath}/records/r1`), { text: "edited personally" }));
    await assertFails(getDoc(doc(as(PARTNER), logPath)));
    await assertFails(getDoc(doc(as(PARTNER), historyPath)));
  });

  test("after start a reserved crew can fill an empty slot but cannot lose an account", async () => {
    await seedReserved({ startAt: Timestamp.now() }, [MEMBER]);
    const manager = as(ARB);
    await assertFails(returnOriginal(unlink(manager, MEMBER, []), manager).commit());
    await assertFails(deleteDoc(doc(manager, memberPath(MEMBER))));
    await assertFails(deleteDoc(doc(manager, participantPath)));
    await assertSucceeds(linkBatch(manager, proof(PARTNER), (batch) => {
      batch.update(doc(manager, participantPath), participantData([MEMBER, PARTNER]));
      batch.set(doc(manager, memberPath(PARTNER)), membershipData(PARTNER));
      batch.update(doc(manager, logPath), { memberUids: [MEMBER, PARTNER] });
    }));
    const unlinkPartner = unlink(manager, PARTNER, [MEMBER]);
    unlinkPartner.update(doc(manager, logPath), { memberUids: [MEMBER] });
    await assertFails(unlinkPartner.commit());
    await assertSucceeds(getDoc(doc(as(PARTNER), historyPath)));
  });

  test("concurrent creation and unlink after start cannot both commit", async () => {
    await seedBase({ race: { startAt: hoursFromNow(-1) } });
    const owner = as(MEMBER);
    const manager = as(ORG);
    function createChronicle() {
      const create = writeBatch(owner);
      create.set(doc(owner, reservationPath), { logId: LOG, participantId: PID });
      create.set(doc(owner, logPath), raceLogData(MEMBER, [MEMBER], { chronicleReservationId: PID }));
      return create.commit();
    }
    const removeMember = () => unlink(manager, MEMBER, []).commit();
    const [creation, removal] = await Promise.allSettled([createChronicle(), removeMember()]);
    const created = creation.status === "fulfilled";
    const removed = removal.status === "fulfilled";
    expect(created && removed).toBe(false);

    // Read the committed state independently of the winner's access rights.
    // The emulator can reject both batches when their rule lookups contend.
    await env.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      const [log, crew, reservation, membership] = await Promise.all(
        [logPath, participantPath, reservationPath, memberPath(MEMBER)].map((path) => getDoc(doc(db, path))),
      );
      expect(log.exists()).toBe(created);
      expect(reservation.exists()).toBe(created);
      expect(membership.exists()).toBe(!removed);
      expect(crew.data().memberUids).toEqual(removed ? [] : [MEMBER]);
    });
    if (removed) {
      await assertFails(createChronicle());
    } else {
      if (!created) await assertSucceeds(createChronicle());
      await assertFails(removeMember());
    }
  });

  test("without a chronicle unlink works after start, while an unmigrated crew is protected", async () => {
    await seedBase({ race: { startAt: hoursFromNow(-1) } });
    const manager = as(ORG);
    await assertSucceeds(unlink(manager, MEMBER, []).commit());
    await seedBase({ race: { startAt: hoursFromNow(-1) }, withLog: true });
    await seed({ [participantPath]: participantData([MEMBER], { chronicleReservationsReady: false }) });
    await assertFails(unlink(manager, MEMBER, []).commit());
    await assertFails(updateDoc(doc(manager, participantPath), { chronicleReservationsReady: true }));
  });

  test("a legacy crew without a readiness field needs a reservation backfill before return", async () => {
    await seedBase({ withLog: true });
    const manager = as(ORG);
    await env.withSecurityRulesDisabled(ctx =>
      updateDoc(doc(ctx.firestore(), participantPath), { chronicleReservationsReady: deleteField() }));
    const remove = writeBatch(manager)
      .update(doc(manager, participantPath), { memberUids: [], members: participantData([]).members })
      .delete(doc(manager, memberPath(MEMBER)));
    await assertFails(remove.commit());
    await assertFails(updateDoc(doc(manager, participantPath), { chronicleReservationsReady: true }));

    // The migration updates the existing log in place and does not touch its sharing scope.
    await env.withSecurityRulesDisabled(ctx => {
      const db = ctx.firestore();
      return writeBatch(db)
        .set(doc(db, reservationPath), { logId: LOG, participantId: PID })
        .update(doc(db, logPath), { chronicleReservationId: PID, memberUids: [MEMBER] })
        .update(doc(db, participantPath), { chronicleReservationsReady: true })
        .commit();
    });
    await assertSucceeds(returnOriginal(unlink(manager, MEMBER, []), manager).commit());
    const original = (await getDoc(doc(as(MEMBER), logPath))).data();
    expect(original).toMatchObject({ raceId: "", userId: MEMBER, sharingResetAt: expect.any(Timestamp) });
  });
});

describe("publicRaces (public page snapshot)", () => {
  const publicPath = `publicRaces/${RACE}`;
  const snapshot = (overrides = {}) => ({
    raceId: RACE,
    race: {
      number: 186,
      name: "186 соревнования Гильдии",
      kind: "PAIR",
      status: "PUBLISHED",
      timeZone: "Europe/Moscow",
      startAt: hoursFromNow(24),
      controlEndsAt: hoursFromNow(74),
      participantsPublishedAt: null,
      legend: { freeText: "Легенда", restMinutes: 540, restParts: 9, controlTimeMinutes: 2400 },
      arbiters: [{ name: "Арбитр", contact: "@arbiter в Telegram" }],
    },
    checkpoints: [{ id: "cp1", code: "1", group: 1, description: "Тосно", coordinates: "59.95, 30.33" }],
    participants: [{ id: PID, raceNumber: 7, leaderName: "Иван", followerNames: [], category: "MIXED" }],
    updatedAt: Timestamp.now(),
    ...overrides,
  });

  test("everyone reads the snapshot, including without sign-in", async () => {
    await seedBase({ race: { publicPage: true } });
    await seed({ [publicPath]: snapshot() });
    for (const db of [unauth(), asAnon(), as(STRANGER)]) {
      const snap = await assertSucceeds(getDoc(doc(db, publicPath)));
      expect(snap.data().race.name).toBe("186 соревнования Гильдии");
      await assertFails(getDocs(collection(db, "publicRaces")));
    }
  });

  test("managers write it only while the race is public", async () => {
    await seedBase();
    await assertFails(setDoc(doc(as(ARB), publicPath), snapshot()));
    // publicPage switched on in the same batch
    const db = as(ORG);
    const batch = writeBatch(db);
    batch.update(doc(db, racePath), { publicPage: true, snapshotVersion: 1 });
    batch.set(doc(db, publicPath), snapshot());
    await assertSucceeds(batch.commit());
    await assertFails(setDoc(doc(as(ARB), publicPath), snapshot({ checkpoints: [] })));
    let current = await getDoc(doc(db, racePath));
    const snapshotUpdate = writeBatch(db);
    snapshotUpdate.update(doc(db, racePath), { snapshotVersion: current.data().snapshotVersion + 1 });
    snapshotUpdate.set(doc(db, publicPath), snapshot({ checkpoints: [] }));
    await assertSucceeds(snapshotUpdate.commit());
    for (const uid of [MEMBER, ORG2, STRANGER]) {
      await assertFails(setDoc(doc(as(uid), publicPath), snapshot()));
      await assertFails(deleteDoc(doc(as(uid), publicPath)));
    }
    await assertFails(setDoc(doc(unauth(), publicPath), snapshot()));
    // publicPage off: no writes, but managers can delete the snapshot
    await assertSucceeds(updateRaceWithFence(as(ORG), { publicPage: false }));
    await assertFails(setDoc(doc(as(ARB), publicPath), snapshot()));
    await assertSucceeds(deleteDoc(doc(as(ARB), publicPath)));
  });

  test("organizer and arbiter save canonical checkpoint coordinates with the public snapshot", async () => {
    await seedBase({ race: { publicPage: true } });
    await seed({ [publicPath]: snapshot() });
    for (const uid of [ORG, ARB]) {
      const db = as(uid);
      const batch = writeBatch(db);
      const currentRace = await getDoc(doc(db, racePath));
      batch.update(doc(db, racePath), { snapshotVersion: currentRace.data().snapshotVersion + 1 });
      const checkpoint = { id: "cp1", code: "1", group: 1, description: "Тосно", coordinates: "31.00000, 31.00000" };
      batch.set(doc(db, `${racePath}/checkpoints/cp1`), checkpoint);
      const baseRace = snapshot().race;
      batch.set(doc(db, publicPath), snapshot({
        race: { ...baseRace, legend: { ...baseRace.legend, startType: "Беговой", startCoords: "59.95000, 30.33000", closuresNote: "", arbiterText: "Контакты" } },
        checkpoints: [{ id: "cp1", code: "1", group: 1, description: "Тосно", coordinates: "31.00000, 31.00000" }],
      }));
      await assertSucceeds(batch.commit());
      expect((await getDoc(doc(db, `${racePath}/checkpoints/cp1`))).data().coordinates).toBe("31.00000, 31.00000");
      expect((await getDoc(doc(unauth(), publicPath))).data().checkpoints[0].coordinates).toBe("31.00000, 31.00000");
    }
  });

  test("a change and the snapshot are written in one batch (arbiter removes themselves, page off)", async () => {
    await seedBase({ race: { publicPage: true } });
    await seed({ [publicPath]: snapshot() });
    // the arbiter removes themselves: the snapshot without their card goes in the same batch
    const arb = as(ARB);
    let batch = writeBatch(arb);
    batch.update(doc(arb, racePath), { arbiters: [], arbiterInfo: {}, snapshotVersion: 1 });
    batch.set(doc(arb, publicPath), snapshot({ race: { ...snapshot().race, arbiters: [] } }));
    await assertSucceeds(batch.commit());
    // no longer a manager: cannot write it alone
    await assertFails(setDoc(doc(arb, publicPath), snapshot()));
    // publicPage off and the snapshot deleted together
    const org = as(ORG);
    batch = writeBatch(org);
    batch.update(doc(org, racePath), { publicPage: false, snapshotVersion: 2 });
    batch.delete(doc(org, publicPath));
    await assertSucceeds(batch.commit());
    expect((await getDoc(doc(unauth(), publicPath))).exists()).toBe(false);
  });

  test("a snapshot for a race that does not exist cannot be written", async () => {
    await seedBase({ race: { publicPage: true } });
    await assertFails(setDoc(doc(as(ORG), "publicRaces/missing"), snapshot({ raceId: "missing" })));
  });

  test("only public fields: no uids, phones, codes; size is limited", async () => {
    await seedBase({ race: { publicPage: true } });
    const db = as(ARB);
    for (const extra of [
      { uid: MEMBER },
      { phone: "+7 900" },
      { code: CODES[MEMBER] },
      { linkProof: proof(MEMBER) },
      { memberUids: [MEMBER] },
      { arbiters: [ARB] },
    ]) {
      await assertFails(setDoc(doc(db, publicPath), snapshot(extra)));
    }
    const race = snapshot().race;
    let current = await getDoc(doc(db, racePath));
    let batch = writeBatch(db);
    batch.update(doc(db, racePath), { snapshotVersion: current.data().snapshotVersion + 1 });
    batch.set(doc(db, publicPath), snapshot({ race: {
      ...race,
      legend: {
        ...race.legend,
        startType: "Беговой",
        startCoords: "59.95, 30.33",
        closuresNote: "Пеший проход разрешён",
        arbiterText: "Связь: example",
      },
    } }));
    await assertSucceeds(batch.commit());
    for (const extra of [{ memberUids: [MEMBER] }, { arbiterUids: [ARB] }, { createdBy: ORG }, { linkProof: proof(MEMBER) }]) {
      await assertFails(setDoc(doc(db, publicPath), snapshot({ race: { ...race, ...extra } })));
    }
    for (const extra of [{ memberUids: [MEMBER] }, { phone: "+7 900" }, { code: CODES[MEMBER] }]) {
      await assertFails(
        setDoc(doc(db, publicPath), snapshot({ race: { ...race, legend: { ...race.legend, ...extra } } })),
      );
    }
    await assertFails(setDoc(doc(db, publicPath), snapshot({ race: { ...race, legend: "text" } })));
    await assertFails(setDoc(doc(db, publicPath), snapshot({ raceId: "race-2" })));
    const many = (n) => Array.from({ length: n }, (_, i) => ({ id: `x${i}`, code: `${i}` }));
    await assertFails(setDoc(doc(db, publicPath), snapshot({ checkpoints: many(101) })));
    await assertFails(setDoc(doc(db, publicPath), snapshot({ participants: many(301) })));
    current = await getDoc(doc(db, racePath));
    batch = writeBatch(db);
    batch.update(doc(db, racePath), { snapshotVersion: current.data().snapshotVersion + 1 });
    batch.set(doc(db, publicPath), snapshot({ checkpoints: many(100) }));
    await assertSucceeds(batch.commit());
  });
});
