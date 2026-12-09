/**
 * End-to-end check of billingKillSwitch on the Firebase emulator (demo project, nothing reaches
 * Google): publish fake budget notifications to the Pub/Sub emulator and read the decision that
 * the function's emulator billing client stores in the Firestore emulator
 * (`_emulatorBilling/{project}` and `.../outcomes/{messageId}`).
 *
 * Run: npm run test:emulator
 */
import { PubSub } from "@google-cloud/pubsub";
import { deleteApp, initializeApp, type App } from "firebase-admin/app";
import { type Firestore, getFirestore } from "firebase-admin/firestore";
import { afterAll, beforeAll, describe, expect, it } from "vitest";

const PROJECT = "demo-hitchlogmp";
const TOPIC = "billing-alerts";
const BUDGET = "emulator budget"; // functions/.env.demo-hitchlogmp

let app: App;
let db: Firestore;
let pubsub: PubSub;

beforeAll(async () => {
  if (!process.env.PUBSUB_EMULATOR_HOST || !process.env.FIRESTORE_EMULATOR_HOST) {
    throw new Error("Run through `npm run test:emulator` (emulators are not running)");
  }
  app = initializeApp({ projectId: PROJECT }, "emulator-test");
  db = getFirestore(app);
  pubsub = new PubSub({ projectId: PROJECT });
  const [exists] = await pubsub.topic(TOPIC).exists();
  if (!exists) await pubsub.createTopic(TOPIC);
  await db.doc(`_emulatorBilling/${PROJECT}`).set({ billingEnabled: true, disableCalls: 0 });
});

afterAll(async () => {
  await pubsub?.close();
  if (app) await deleteApp(app);
});

async function publish(data: object | string, attributes: Record<string, string> = {}): Promise<string> {
  const buffer = Buffer.from(typeof data === "string" ? data : JSON.stringify(data));
  return pubsub.topic(TOPIC).publishMessage({
    data: buffer,
    attributes: { billingAccountId: "00AAAA-BBBBBB-CCCCCC", budgetId: "emulator-budget-id", schemaVersion: "1.0", ...attributes },
  });
}

async function outcomeOf(messageId: string): Promise<string> {
  const ref = db.doc(`_emulatorBilling/${PROJECT}/outcomes/${messageId}`);
  for (let i = 0; i < 100; i++) {
    const snap = await ref.get();
    if (snap.exists) return snap.get("outcome");
    await new Promise((r) => setTimeout(r, 300));
  }
  throw new Error(`no outcome recorded for message ${messageId}`);
}

async function billingState() {
  const snap = await db.doc(`_emulatorBilling/${PROJECT}`).get();
  return { enabled: snap.get("billingEnabled"), disableCalls: snap.get("disableCalls") };
}

function notification(costAmount: number, over: object = {}) {
  return {
    budgetDisplayName: BUDGET,
    costAmount,
    budgetAmount: 5,
    currencyCode: "ILS",
    costIntervalStart: "2026-12-01T08:00:00Z",
    budgetAmountType: "SPECIFIED_AMOUNT",
    ...over,
  };
}

describe("billingKillSwitch on the emulator", () => {
  it("below the budget: nothing happens", async () => {
    expect(await outcomeOf(await publish(notification(2, { alertThresholdExceeded: 0.2 })))).toBe("below-threshold");
    expect(await billingState()).toEqual({ enabled: true, disableCalls: 0 });
  });

  it("forecast over the budget: nothing happens", async () => {
    expect(await outcomeOf(await publish(notification(1, { forecastThresholdExceeded: 1.0 })))).toBe("below-threshold");
  });

  it("another budget far over its amount: ignored", async () => {
    expect(await outcomeOf(await publish(notification(500, { budgetDisplayName: "some other budget" })))).toBe(
      "ignored-other-budget",
    );
    expect(await billingState()).toEqual({ enabled: true, disableCalls: 0 });
  });

  it("not a budget message: ignored", async () => {
    expect(await outcomeOf(await publish("hello"))).toBe("invalid-message");
  });

  it("100% of the budget: billing is disabled once, repeats do nothing", async () => {
    expect(await outcomeOf(await publish(notification(5, { alertThresholdExceeded: 1.0 })))).toBe("disabled");
    expect(await billingState()).toEqual({ enabled: false, disableCalls: 1 });

    expect(await outcomeOf(await publish(notification(5.4, { alertThresholdExceeded: 1.0 })))).toBe("already-disabled");
    expect(await billingState()).toEqual({ enabled: false, disableCalls: 1 });
  });
});
