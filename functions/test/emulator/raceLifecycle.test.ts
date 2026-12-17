import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, Timestamp, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, expect, test } from "vitest";
import { manageChronicleSharing } from "../../src/manageChronicleSharing";
import { publishRaceChronicles } from "../../src/publishChronicles";
import { manageRace } from "../../src/raceLifecycle";

let app: App;
let db: Firestore;
const owner = "organizer";

beforeAll(() => {
  if (!process.env.FIRESTORE_EMULATOR_HOST) throw new Error("Firestore emulator required");
  app = initializeApp({ projectId: "demo-hitchlogmp" }, "race-lifecycle-test");
  db = getFirestore(app);
});

afterAll(async () => {
  if (app) await deleteApp(app);
});

test.each([1, -1])("deletes an empty race with start offset %d", async (offset) => {
  const race = db.collection("races").doc();
  const crew = race.collection("participants").doc("crew");
  await race.set({ createdBy: owner, status: "PUBLISHED", startAt: Timestamp.fromMillis(Date.now() + offset * 60_000) });
  const contact = crew.collection("private").doc("contact");
  await contact.set({ phone: "123" });
  await expect(manageRace(race, "arbiter", "delete")).rejects.toMatchObject({ code: "permission-denied" });
  await manageRace(race, owner, "delete");
  expect((await race.get()).exists).toBe(false);
  expect((await contact.get()).exists).toBe(false);
  await expect(manageRace(race, owner, "delete")).resolves.toBe(0);
});

test("resumes cancellation, returns reserved and legacy logs, and preserves all personal data", async () => {
  const race = db.collection("races").doc();
  const publicRace = db.collection("publicRaces").doc(race.id);
  const crew = race.collection("participants").doc("crew");
  const reservation = crew.collection("raceChronicle").doc("reservation");
  const original = db.collection("logs").doc();
  const legacy = db.collection("logs").doc();
  const record = original.collection("records").doc("entry");
  const history = record.collection("history").doc("revision");
  const metadata = { userId: "racer", name: "Оригинал", customField: "preserved" };
  const oldReset = Timestamp.fromMillis(1_000);
  const legacyMetadata = { userId: "legacy", creationTime: Timestamp.fromMillis(500) };
  const formerEditor = "lifecycle-former-editor";
  await race.set({
    createdBy: owner, status: "CLOSED", publicPage: true,
    chroniclesPublishedAt: Timestamp.now(), chroniclesPublishedRunId: "generation",
  });
  await Promise.all([
    publicRace.set({ raceId: race.id }),
    crew.set({ memberUids: ["racer", "partner"] }),
    reservation.set({ participantId: crew.id, logId: original.id }),
    original.set({
      ...metadata, raceId: race.id, participantId: crew.id, sharingResetAt: oldReset,
      memberUids: ["racer", "partner"], chronicleReservationId: crew.id,
    }),
    legacy.set({ ...legacyMetadata, raceId: race.id }),
    db.collection("chronicleShares").doc(legacy.id).set({
      mode: "USERS", viewerUids: [formerEditor], editorUids: [formerEditor],
      viewers: [{ uid: formerEditor, displayName: "" }],
      scope: { ownerUid: "legacy", createdAt: legacyMetadata.creationTime, raceId: "", participantId: "" },
    }),
    record.set({ text: "Текст КП", checkpointId: "cp", marks: ["а"], meetRawNumber: "18" }),
    history.set({ text: "Исходный текст" }),
  ]);
  await expect(manageRace(race, owner, "count")).resolves.toBe(2);
  await expect(manageRace(race, owner, "delete")).rejects.toMatchObject({ code: "failed-precondition" });
  await expect(manageRace(race, "partner", "cancel")).rejects.toMatchObject({ code: "permission-denied" });
  expect((await publicRace.get()).exists).toBe(true);

  await race.update({ cancellation: "IN_PROGRESS" });
  const results = await Promise.all([
    publishRaceChronicles(race),
    manageRace(race, owner, "cancel"),
    manageRace(race, owner, "cancel"),
  ]);
  expect(results[0]).toBe("not-due");
  expect((await race.get()).get("cancellation")).toBe("COMPLETED");
  expect((await reservation.get()).exists).toBe(false);
  expect((await publicRace.get()).exists).toBe(false);
  const returned = await original.get();
  expect(returned.data()).toEqual({ ...metadata, raceId: "", sharingResetAt: expect.any(Timestamp) });
  expect(returned.get("sharingResetAt").isEqual(oldReset)).toBe(false);
  expect((await legacy.get()).data()).toEqual({ ...legacyMetadata, raceId: "", sharingResetAt: expect.any(Timestamp) });
  await expect(manageChronicleSharing(db, formerEditor, { action: "summary", logId: legacy.id }))
    .rejects.toMatchObject({ code: "not-found" });

  await manageRace(race, owner, "delete");
  expect((await original.get()).exists).toBe(true);
  expect((await record.get()).data()).toEqual({
    text: "Текст КП", checkpointId: "cp", marks: ["а"], meetRawNumber: "18",
  });
  expect((await history.get()).get("text")).toBe("Исходный текст");
});
