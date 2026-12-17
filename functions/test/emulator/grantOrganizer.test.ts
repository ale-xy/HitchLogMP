import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, expect, test } from "vitest";
import { grantOrganizer } from "../../src/grantOrganizer";

let app: App;
let db: Firestore;

beforeAll(() => {
  if (!process.env.FIRESTORE_EMULATOR_HOST) throw new Error("Firestore emulator required");
  app = initializeApp({ projectId: "demo-hitchlogmp" }, "organizer-test");
  db = getFirestore(app);
});

afterAll(async () => {
  if (app) await deleteApp(app);
});

test("only current permanent organizers can grant a role for the confirmed, current code", async () => {
  const caller = db.collection("roles").doc();
  const profile = db.collection("users").doc();
  const role = db.collection("roles").doc(profile.id);
  const mapping = db.doc("userCodes/K7QF2MXA");
  const data = { code: " k7qf-2mxa ", targetUid: profile.id };
  const grant = () => grantOrganizer(db, caller.id, "password", data);
  await profile.set({ inviteCode: mapping.id });
  await mapping.set({ uid: profile.id });
  await expect(grantOrganizer(db, undefined, undefined, data)).rejects.toMatchObject({ code: "unauthenticated" });
  await expect(grant()).rejects.toMatchObject({ code: "permission-denied" });
  await caller.set({ organizer: true });
  await expect(grantOrganizer(db, caller.id, "anonymous", data)).rejects.toMatchObject({ code: "permission-denied" });
  await expect(grantOrganizer(db, caller.id, "password", { ...data, code: "bad" }))
    .rejects.toMatchObject({ code: "invalid-argument" });
  await mapping.delete();
  await expect(grant()).rejects.toMatchObject({ code: "failed-precondition" });
  await mapping.set({ uid: caller.id });
  await expect(grant()).rejects.toMatchObject({ code: "failed-precondition" });
  await mapping.set({ uid: profile.id });
  await profile.update({ inviteCode: "ABCDEFGH" });
  await expect(grant()).rejects.toMatchObject({ code: "failed-precondition" });
  expect((await role.get()).exists).toBe(false);
  await profile.update({ inviteCode: mapping.id });
  await role.set({ other: true });
  await Promise.all([grant(), grant()]);
  expect((await role.get()).data()).toEqual({ other: true, organizer: true });
  await caller.update({ organizer: false });
  await expect(grant()).rejects.toMatchObject({ code: "permission-denied" });
});
