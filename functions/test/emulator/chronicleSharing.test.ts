import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, Timestamp, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, expect, test } from "vitest";
import { manageChronicleSharing } from "../../src/manageChronicleSharing";

let app: App;
let db: Firestore;

beforeAll(() => {
  if (!process.env.FIRESTORE_EMULATOR_HOST) throw new Error("Firestore emulator required");
  app = initializeApp({ projectId: "demo-hitchlogmp" }, "chronicle-sharing-test");
  db = getFirestore(app);
});

afterAll(async () => {
  if (app) await deleteApp(app);
});

test("anonymous links expose only active records, rotate on mode change and stop after attachment", async () => {
  const log = db.collection("logs").doc();
  const creationTime = Timestamp.fromMillis(1_000);
  await log.set({ userId: "link-owner", name: "Chronicle", creationTime, timeZone: "Europe/Moscow" });
  await log.collection("records").doc("active").set({
    timestamp: creationTime, type: "LIFT", text: "visible", authorUid: "private",
  });
  await log.collection("records").doc("deleted").set({
    timestamp: creationTime, type: "LIFT", text: "deleted", deleted: true,
  });
  await log.collection("records").doc("active").collection("history").doc("edit").set({ text: "history" });
  const update = (mode: string) =>
    manageChronicleSharing(db, "link-owner", { action: "setMode", logId: log.id, mode });
  const first = await update("LINK");
  if (!("linkToken" in first) || !first.linkToken) throw new Error("Missing link token");
  const read = (token: string) => manageChronicleSharing(db, undefined, { action: "read", token });
  expect(await read(first.linkToken)).toEqual({
    name: "Chronicle", creationTime: 1_000, ownerName: "", isRace: false, timeZone: "Europe/Moscow",
    records: [{ timestamp: 1_000, type: "LIFT", text: "visible" }],
  });

  await update("PRIVATE");
  await expect(read(first.linkToken)).rejects.toMatchObject({ code: "not-found" });
  const second = await update("LINK");
  if (!("linkToken" in second) || !second.linkToken) throw new Error("Missing replacement token");
  expect(second.linkToken).not.toBe(first.linkToken);
  const race = db.collection("races").doc();
  await race.set({ status: "CLOSED", startAt: creationTime, controlEndsAt: creationTime });
  await log.update({ raceId: race.id, participantId: "crew", memberUids: ["link-owner"] });
  await expect(read(second.linkToken)).rejects.toMatchObject({ code: "not-found" });
});

test("named viewers can list and read a grant, and lose access after it is removed", async () => {
  const log = db.collection("logs").doc();
  await log.set({ userId: "named-owner", name: "Named chronicle", creationTime: Timestamp.fromMillis(1_000) });
  await db.doc("users/named-owner").set({ displayName: "Chronicle author" });
  await db.doc("userCodes/QWER2345").set({ uid: "named-viewer", displayName: "Viewer" });
  const update = (options: object) =>
    manageChronicleSharing(db, "named-owner", { logId: log.id, ...options });

  await expect(manageChronicleSharing(db, "stranger", { action: "settings", logId: log.id }))
    .rejects.toMatchObject({ code: "permission-denied" });
  await update({ action: "setMode", mode: "USERS" });
  await update({ action: "addViewer", code: "qwer-2345" });
  const list = () => manageChronicleSharing(db, "named-viewer", { action: "list" });
  const read = (uid: string) => manageChronicleSharing(db, uid, { action: "read", logId: log.id });
  expect(await list()).toMatchObject({ items: [{ logId: log.id, ownerName: "Chronicle author" }] });
  expect(await read("named-viewer")).toMatchObject({ name: "Named chronicle", records: [] });
  await expect(read("stranger")).rejects.toMatchObject({ code: "not-found" });
  await expect(manageChronicleSharing(db, "named-viewer", { action: "setMode", logId: log.id, mode: "LINK" }))
    .rejects.toMatchObject({ code: "permission-denied" });
  await update({ action: "removeViewer", viewerUid: "named-viewer" });
  expect(await list()).toEqual({ items: [], nextCursor: null });
  await expect(read("named-viewer")).rejects.toMatchObject({ code: "not-found" });
});

test("only the current race owner can open sharing after the deadline", async () => {
  const race = db.collection("races").doc();
  const now = Date.now();
  await race.set({
    name: "187 соревнования Гильдии", status: "PUBLISHED", startAt: Timestamp.fromMillis(now - 60_000),
    controlEndsAt: Timestamp.fromMillis(now + 60_000), arbiters: ["arbiter"],
  });
  const crew = race.collection("participants").doc("crew");
  await crew.set({ memberUids: ["crew-owner", "partner"] });
  const log = db.collection("logs").doc();
  await log.set({
    name: "Race", userId: "crew-owner", raceId: race.id, participantId: crew.id,
    memberUids: ["crew-owner", "partner"], creationTime: Timestamp.fromMillis(now),
  });
  const request = { action: "setMode", logId: log.id, mode: "LINK" };
  await expect(manageChronicleSharing(db, "arbiter", request)).rejects.toMatchObject({ code: "permission-denied" });
  await expect(manageChronicleSharing(db, "crew-owner", request))
    .rejects.toMatchObject({ code: "failed-precondition" });
  await race.update({ controlEndsAt: Timestamp.fromMillis(now - 1) });
  await expect(manageChronicleSharing(db, "partner", request)).rejects.toMatchObject({ code: "permission-denied" });
  const settings = await manageChronicleSharing(db, "crew-owner", request);
  expect(settings).toMatchObject({ mode: "LINK", canShare: true });
  if (!("linkToken" in settings) || !settings.linkToken) throw new Error("Expected a sharing link");
  await expect(manageChronicleSharing(db, undefined, { action: "summary", token: settings.linkToken }))
    .resolves.toMatchObject({ isRace: true, raceName: "187 соревнования Гильдии" });
  await crew.update({ memberUids: [] });
  await expect(manageChronicleSharing(db, "crew-owner", request))
    .rejects.toMatchObject({ code: "permission-denied" });
});
