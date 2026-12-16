import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, Timestamp, type DocumentReference, type Firestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, expect, test, vi } from "vitest";
import { publishDueRaceChronicles, publishRaceChronicles, republishChronicle } from "../../src/publishChronicles";

let app: App;
let db: Firestore;

beforeAll(() => {
  if (!process.env.FIRESTORE_EMULATOR_HOST) throw new Error("Firestore emulator required");
  app = initializeApp({ projectId: "demo-hitchlogmp" }, "chronicle-publication-test");
  db = getFirestore(app);
});

afterAll(async () => {
  if (app) await deleteApp(app);
});

async function addCrew(race: DocumentReference, participantId: string, raceNumber: number) {
  await race.collection("participants").doc(participantId).set({
    raceNumber, members: [{ name: "private", uid: "private" }],
  });
}

async function addLog(race: DocumentReference, participantId: string, suffix: string, seconds: number) {
  const log = db.collection("logs").doc(`${race.id}-${suffix}`);
  await log.set({ raceId: race.id, participantId, creationTime: new Timestamp(seconds, 0) });
  await log.collection("records").doc("record").set({
    timestamp: new Timestamp(1, 0), type: "FREE_TEXT", text: suffix,
  });
  return log;
}

test("retries a failed generation, publishes once and can refresh just one crew", async () => {
  const race = db.collection("races").doc();
  await race.set({ status: "PUBLISHED", publicPage: true, chroniclesPublicAt: new Timestamp(1, 0) });
  await addCrew(race, "a", 1);
  await addCrew(race, "b", 2);
  await addCrew(race, "c", 3);
  await addLog(race, "a", "too-late", 2);
  const earliest = await addLog(race, "a", "earliest", 1);
  await addLog(race, "a", "tie", 1);
  const oversized = (await addLog(race, "b", "b-log", 1)).collection("records").doc("record");
  await oversized.update({ text: "x".repeat(930_000) });

  await expect(publishRaceChronicles(race)).rejects.toThrow("too large");
  const published = race.collection("publishedChronicles");
  const stagedCrew = await published.doc("a").get();
  expect(stagedCrew.exists).toBe(true);
  expect((await race.get()).get("chroniclesPublishedAt")).toBeUndefined();

  await oversized.update({ text: "b" });
  const concurrentResults = await Promise.all([publishRaceChronicles(race), publishRaceChronicles(race)]);
  expect(concurrentResults.filter((result) => result === "published")).toHaveLength(1);
  const publishedRace = await race.get();
  expect(publishedRace.get("chroniclesPublishedAt")).toBeInstanceOf(Timestamp);
  expect((await published.doc("a").get()).get("runId")).toBe(publishedRace.get("chroniclesPublishedRunId"));
  expect((await published.doc("a").get()).get("runId")).not.toBe(stagedCrew.get("runId"));
  expect((await published.doc("a").get()).get("records")).toMatchObject([{ text: "earliest" }]);
  expect((await published.doc("a").get()).get("leaderName")).toBeNull();
  expect((await published.doc("c").get()).exists).toBe(false);

  await earliest.collection("records").doc("record").update({ text: "late sync" });
  expect(await republishChronicle(race, "a")).toBe("published");
  expect((await published.doc("a").get()).get("records")).toMatchObject([{ text: "late sync" }]);
  expect((await published.doc("b").get()).get("records")).toMatchObject([{ text: "b" }]);
});

test("keeps publication pending when a staged record changed, then locks even with the public page off", async () => {
  const race = db.collection("races").doc();
  await race.set({ status: "PUBLISHED", publicPage: false, chroniclesPublicAt: new Timestamp(1, 0) });
  await addCrew(race, "a", 1);
  const log = await addLog(race, "a", "first", 1);
  const record = log.collection("records").doc("record");

  // The first transaction claims the lease, the second stages this crew's snapshot.
  const original = db.runTransaction.bind(db);
  let transactions = 0;
  const spy = vi.spyOn(db, "runTransaction").mockImplementation(async (updateFunction, options) => {
    const result = await original(updateFunction, options);
    if (++transactions === 2) await record.update({ type: "FINISH", text: "final comment" });
    return result;
  });
  try {
    await expect(publishRaceChronicles(race)).rejects.toThrow("changed during publication");
  } finally {
    spy.mockRestore();
  }
  expect((await race.get()).get("chroniclesPublishedAt")).toBeUndefined();

  expect(await publishRaceChronicles(race)).toBe("published");
  const published = await race.get();
  expect(published.get("publicPage")).toBe(false);
  expect(published.get("chroniclesPublishedAt")).toBeInstanceOf(Timestamp);
  expect((await race.collection("publishedChronicles").doc("a").get()).get("records"))
    .toMatchObject([{ type: "FINISH", text: "final comment" }]);
  expect(await publishRaceChronicles(race)).toBe("already-published");
});

test("leaves a race unpublished when it has no due date or its deadline is ahead", async () => {
  const race = db.collection("races").doc();
  await race.set({ status: "PUBLISHED", publicPage: true });
  expect(await publishRaceChronicles(race)).toBe("not-due");
  await race.update({ chroniclesPublicAt: Timestamp.fromMillis(Date.now() + 600_000) });
  expect(await publishRaceChronicles(race)).toBe("not-due");
  expect(await republishChronicle(race, "not-found")).toBe("not-published");
  expect((await race.collection("publishedChronicles").get()).empty).toBe(true);
});

test("sweeps started races and uses the current roster to decide which deadlines passed", async () => {
  const start = Timestamp.fromMillis(Date.now() - 200 * 60_000);
  const raceData = {
    status: "PUBLISHED",
    publicPage: true,
    startAt: start,
    kind: "PAIR",
    legend: { controlTimeMinutes: 200, restMinutes: 2 },
  };
  const female = db.collection("races").doc();
  const male = db.collection("races").doc();
  const delayed = db.collection("races").doc();
  const draft = db.collection("races").doc();
  const empty = db.collection("races").doc();
  await Promise.all([
    female.set(raceData),
    male.set(raceData),
    delayed.set({ ...raceData, chroniclesPublicAt: Timestamp.fromMillis(Date.now() + 60_000) }),
    draft.set({ ...raceData, status: "DRAFT" }),
    empty.set(raceData),
  ]);
  await Promise.all([female, male, delayed, draft].map((race) => {
    const sex = race === male ? "M" : "F";
    return race.collection("participants").doc("crew").set({ members: [{ sex }, { sex }] });
  }));
  await addLog(female, "crew", "finished", 1);
  // A shorter explicit date must wait for the men's adjusted КВП.
  await male.update({ chroniclesPublicAt: start });

  await publishDueRaceChronicles(db);

  const published = await female.get();
  expect(published.get("chroniclesPublicAt")).toEqual(
    new Timestamp(start.seconds + 193 * 60, start.nanoseconds),
  );
  expect(published.get("chroniclesPublishedAt")).toBeInstanceOf(Timestamp);
  expect((await female.collection("publishedChronicles").doc("crew").get()).exists).toBe(true);
  for (const race of [male, delayed, draft, empty]) {
    expect((await race.get()).get("chroniclesPublishedAt")).toBeUndefined();
  }

  await publishDueRaceChronicles(db);
  expect((await female.get()).get("chroniclesPublishedRunId")).toBe(published.get("chroniclesPublishedRunId"));
});
