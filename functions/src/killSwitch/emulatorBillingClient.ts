import { getApps, initializeApp } from "firebase-admin/app";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import type { BillingClient, ProjectBillingInfo } from "./billingClient";

/** Firestore (emulator) document that plays the role of the project's billing info. */
export const EMULATOR_BILLING_COLLECTION = "_emulatorBilling";

/**
 * Billing client for the Firebase emulator: never calls Google. Billing state lives in the
 * Firestore emulator, document `_emulatorBilling/{projectId}` { billingEnabled, disableCalls },
 * so the emulator test can see what the function decided. Missing document = billing enabled.
 * Used only when FUNCTIONS_EMULATOR=true (see index.ts).
 */
export class EmulatorBillingClient implements BillingClient {
  private doc(projectId: string) {
    if (getApps().length === 0) initializeApp();
    return getFirestore().collection(EMULATOR_BILLING_COLLECTION).doc(projectId);
  }

  async getBillingInfo(projectId: string): Promise<ProjectBillingInfo> {
    const snap = await this.doc(projectId).get();
    const enabled = snap.exists ? snap.get("billingEnabled") !== false : true;
    return { billingEnabled: enabled, billingAccountName: enabled ? "billingAccounts/EMULATOR-000000-000000" : "" };
  }

  /** Lets the emulator test see the decision for each message, including "do nothing" ones. */
  async recordOutcome(projectId: string, messageId: string, outcome: string): Promise<void> {
    await this.doc(projectId)
      .collection("outcomes")
      .doc(messageId)
      .set({ outcome, at: FieldValue.serverTimestamp() });
  }

  async disableBilling(projectId: string): Promise<void> {
    await this.doc(projectId).set(
      { billingEnabled: false, disableCalls: FieldValue.increment(1), disabledAt: FieldValue.serverTimestamp() },
      { merge: true },
    );
  }
}
