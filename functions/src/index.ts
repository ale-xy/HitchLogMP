/**
 * HitchlogMP Cloud Functions (docs/RACE_SERVICE_ARCHITECTURE.md §5.0).
 *
 * Configuration — params, values in functions/.env.<projectId> (no secrets there):
 *   FUNCTIONS_REGION          region of all functions
 *   BILLING_TOPIC             Pub/Sub topic of the budget (setup.sh BILLING_TOPIC)
 *   KILL_SWITCH_BUDGET_NAME   budget display name the kill switch reacts to (setup.sh BUDGET_DISPLAY_NAME)
 *   KILL_SWITCH_BUDGET_ID     optional: budget ID (attribute budgetId), stricter than the name
 *   KILL_SWITCH_THRESHOLD     fraction of the budget that disables billing, default 1.0 (100%)
 *   KILL_SWITCH_MAX_EVENT_AGE_HOURS  older messages are ignored, default 24
 *   KILL_SWITCH_DRY_RUN       true — only log the decision
 */
import { isDeepStrictEqual } from "node:util";
import { getFunctions } from "firebase-admin/functions";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { onTaskDispatched } from "firebase-functions/v2/tasks";
import { discardTask, reconcilePublication, type PublicationTask } from "./scheduleChronicles";
import { defaultAdminApp } from "./adminApp";
import { getFirestore } from "firebase-admin/firestore";
import { setGlobalOptions } from "firebase-functions/v2";
import * as logger from "firebase-functions/logger";
import { defineString } from "firebase-functions/params";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { onMessagePublished } from "firebase-functions/v2/pubsub";
import { manageRace } from "./raceLifecycle";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { type BillingClient, CloudBillingRestClient } from "./killSwitch/billingClient";
import { DEFAULT_MAX_EVENT_AGE_HOURS, DEFAULT_THRESHOLD, loadKillSwitchConfig } from "./killSwitch/decision";
import { EmulatorBillingClient } from "./killSwitch/emulatorBillingClient";
import { handleBudgetMessage } from "./killSwitch/handler";
import { manageChroniclePublication } from "./manageChroniclePublication";
import { grantOrganizer } from "./grantOrganizer";
import { publishDueRaceChronicles, publishRaceChronicles } from "./publishChronicles";
import { manageChronicleSharing } from "./manageChronicleSharing";

const functionsRegion = defineString("FUNCTIONS_REGION", {
  default: "europe-west1",
  description: "Region of all functions (close to Firestore eur3)",
});
const billingTopic = defineString("BILLING_TOPIC", {
  default: "billing-alerts",
  description: "Pub/Sub topic the Cloud Billing budget publishes to",
});
const budgetName = defineString("KILL_SWITCH_BUDGET_NAME", {
  description: "Display name of the budget that triggers the kill switch",
});
const budgetId = defineString("KILL_SWITCH_BUDGET_ID", { default: "" });
const threshold = defineString("KILL_SWITCH_THRESHOLD", { default: String(DEFAULT_THRESHOLD) });
const maxEventAgeHours = defineString("KILL_SWITCH_MAX_EVENT_AGE_HOURS", {
  default: String(DEFAULT_MAX_EVENT_AGE_HOURS),
});
const dryRun = defineString("KILL_SWITCH_DRY_RUN", { default: "false" });

setGlobalOptions({ region: functionsRegion, maxInstances: 1 });

// In the emulator the Billing API is never called: a fake keeps the state in the Firestore emulator.
const isEmulator = process.env.FUNCTIONS_EMULATOR === "true";
let billingClient: BillingClient | undefined;
function billing(): BillingClient {
  billingClient ??= isEmulator ? new EmulatorBillingClient() : new CloudBillingRestClient();
  return billingClient;
}

/**
 * Kill switch: disables billing of this project when the budget's actual spend reaches the
 * threshold (100% by default). Runs as its own service account `billing-kill-switch@<project>`
 * (created by setup.sh, role Project Billing Manager on the project).
 */
export const billingKillSwitch = onMessagePublished(
  {
    topic: billingTopic,
    serviceAccount: "billing-kill-switch@",
    retry: false,
    memory: "256MiB",
    timeoutSeconds: 60,
  },
  async (event) => {
    let payload: unknown;
    try {
      payload = event.data.message.json;
    } catch {
      payload = Buffer.from(event.data.message.data ?? "", "base64").toString("utf8");
    }
    const outcome = await handleBudgetMessage(
      {
        payload,
        attributes: event.data.message.attributes,
        eventTime: event.time,
        messageId: event.data.message.messageId,
      },
      {
        config: loadKillSwitchConfig(process.env.GCLOUD_PROJECT, {
          budgetDisplayName: budgetName.value(),
          budgetId: budgetId.value(),
          threshold: threshold.value(),
          maxEventAgeHours: maxEventAgeHours.value(),
          dryRun: dryRun.value(),
        }),
        billing: billing(),
        logger,
        now: () => new Date(),
      },
    );
    const client = billing();
    if (client instanceof EmulatorBillingClient && process.env.GCLOUD_PROJECT) {
      await client.recordOutcome(process.env.GCLOUD_PROJECT, event.data.message.messageId, outcome);
    }
  },
);

function database() {
  return getFirestore(defaultAdminApp());
}

function publicationQueue() {
  return getFunctions(defaultAdminApp()).taskQueue<PublicationTask>(
    `locations/${functionsRegion.value()}/functions/publishRaceChroniclesTask`,
  );
}

export const publishChronicles = onSchedule(
  {
    schedule: "0 * * * *",
    timeZone: "UTC",
    serviceAccount: "publish-chronicles@",
    memory: "256MiB",
    timeoutSeconds: 540,
  },
  async () => {
    const db = database();
    const queue = publicationQueue();
    await publishDueRaceChronicles(db, undefined, (race) => reconcilePublication(race, queue));
  },
);

export const chroniclePublication = onCall(
  { serviceAccount: "publish-chronicles@", memory: "256MiB" },
  async (request) => {
    return manageChroniclePublication(database(), request.auth?.uid, request.data);
  },
);

export const publishRaceChroniclesTask = onTaskDispatched<PublicationTask>(
  {
    serviceAccount: "publish-chronicles@", invoker: ["publish-chronicles@"],
    timeoutSeconds: 540, retryConfig: { maxAttempts: 10, minBackoffSeconds: 10 },
  },
  async ({ data }) => {
    if (!data?.taskId || !data.raceId) return;
    const race = database().collection("races").doc(data.raceId);
    const result = await publishRaceChronicles(race, data.taskId);
    if (result === "busy") throw new Error("Publication lease busy");
    if (result === "not-due" || result === "stale") {
      await reconcilePublication(race, publicationQueue());
    }
  },
);

const triggerOptions = {
  serviceAccount: "publish-chronicles@", retry: true,
  omit: process.env.DISABLE_PUBLICATION_TRIGGERS === "true" && process.env.GCLOUD_PROJECT === "demo-hitchlogmp",
};

export const scheduleRaceChronicles = onDocumentWritten(
  { ...triggerOptions, document: "races/{raceId}" },
  async ({ data, params }) => {
    if (!data) return;
    const inputs = ["status", "deleting", "cancellation", "startAt", "kind", "legend",
      "chroniclesPublicAt", "chroniclesPublishedAt"];
    if (data.before.exists && data.after.exists &&
        inputs.every((key) => isDeepStrictEqual(data.before.get(key), data.after.get(key)))) return;
    const race = database().collection("races").doc(params.raceId);
    const queue = publicationQueue();
    if (!data.after.exists) await discardTask(queue, data.before.get("chroniclesTaskId"));
    else await reconcilePublication(race, queue);
  },
);

export const scheduleParticipantChronicles = onDocumentWritten(
  { ...triggerOptions, document: "races/{raceId}/participants/{participantId}" },
  async ({ params }) => {
    const race = database().collection("races").doc(params.raceId);
    await reconcilePublication(race, publicationQueue());
  },
);

export const manageRaceLifecycle = onCall({ serviceAccount: "publish-chronicles@", concurrency: 1, timeoutSeconds: 300 }, async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Sign-in required");
  if (request.auth.token.firebase?.sign_in_provider === "anonymous") {
    throw new HttpsError("permission-denied", "A registered account is required");
  }
  const { raceId, action } = request.data ?? {};
  if (typeof raceId !== "string" || !raceId || raceId.includes("/") ||
      (action !== "count" && action !== "cancel" && action !== "delete")) {
    throw new HttpsError("invalid-argument", "Expected a race ID and a lifecycle action");
  }
  return manageRace(database().collection("races").doc(raceId), request.auth.uid, action);
});

export const chronicleSharing = onCall(
  { serviceAccount: "publish-chronicles@", memory: "256MiB", timeoutSeconds: 30 },
  (request) => manageChronicleSharing(database(), request.auth?.uid, request.data),
);

export const assignOrganizer = onCall(
  { serviceAccount: "publish-chronicles@", memory: "256MiB", timeoutSeconds: 30 },
  (request) => grantOrganizer(
    database(), request.auth?.uid, request.auth?.token.firebase?.sign_in_provider, request.data,
  ),
);
