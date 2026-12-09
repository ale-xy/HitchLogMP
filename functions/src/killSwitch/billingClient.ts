import { GoogleAuth } from "google-auth-library";

export interface ProjectBillingInfo {
  billingEnabled: boolean;
  /** `billingAccounts/XXXXXX-XXXXXX-XXXXXX` or empty. Never log it unmasked. */
  billingAccountName: string;
}

/** The part of the Cloud Billing API the kill switch needs. Faked in tests and in the emulator. */
export interface BillingClient {
  getBillingInfo(projectId: string): Promise<ProjectBillingInfo>;
  /** Unlinks the billing account from the project (the project falls back to Spark limits). */
  disableBilling(projectId: string): Promise<void>;
}

const BILLING_API = "https://cloudbilling.googleapis.com/v1";

/**
 * Real client: Cloud Billing REST API with the function's service account (ADC).
 * Disabling needs `resourcemanager.projects.deleteBillingAssignment` on the project
 * (role Project Billing Manager, `roles/billing.projectManager`).
 */
export class CloudBillingRestClient implements BillingClient {
  private readonly auth = new GoogleAuth({ scopes: ["https://www.googleapis.com/auth/cloud-billing"] });

  async getBillingInfo(projectId: string): Promise<ProjectBillingInfo> {
    const client = await this.auth.getClient();
    const res = await client.request<{ billingEnabled?: boolean; billingAccountName?: string }>({
      url: `${BILLING_API}/projects/${encodeURIComponent(projectId)}/billingInfo`,
      method: "GET",
    });
    return {
      billingEnabled: res.data.billingEnabled === true,
      billingAccountName: res.data.billingAccountName ?? "",
    };
  }

  async disableBilling(projectId: string): Promise<void> {
    const client = await this.auth.getClient();
    // projects.updateBillingInfo with an empty billingAccountName unlinks the billing account.
    await client.request({
      url: `${BILLING_API}/projects/${encodeURIComponent(projectId)}/billingInfo`,
      method: "PUT",
      data: { billingAccountName: "" },
    });
  }
}

/** Keeps the first 2 and last 4 characters, like `mask()` in scripts/firebase-setup/setup.sh. */
export function mask(value: string | undefined): string {
  if (!value) return "";
  const s = value.replace(/^billingAccounts\//, "");
  return s.length <= 8 ? "****" : `${s.slice(0, 2)}…${s.slice(-4)}`;
}
