/**
 * Cloud Billing budget notification, as published to the budget's Pub/Sub topic.
 * Format: https://cloud.google.com/billing/docs/how-to/budgets-programmatic-notifications#notification_format
 *
 * The budget sends a message several times a day, not only when a threshold is crossed.
 * `alertThresholdExceeded` is present only when an actual-spend threshold has been reached
 * (the highest one, e.g. 0.5), `forecastThresholdExceeded` — for forecast thresholds.
 */
export interface BudgetNotification {
  budgetDisplayName: string;
  costAmount: number;
  budgetAmount: number;
  currencyCode: string;
  costIntervalStart?: string;
  budgetAmountType?: string;
  alertThresholdExceeded?: number;
  forecastThresholdExceeded?: number;
  /** Message attributes. */
  budgetId?: string;
  billingAccountId?: string;
  schemaVersion?: string;
}

export type ParseResult =
  | { ok: true; notification: BudgetNotification }
  | { ok: false; error: string };

/**
 * Parses the message payload (already decoded JSON, as `message.json` gives it, or a raw string)
 * and its attributes. Never throws: a malformed message is reported as `{ ok: false }`.
 */
export function parseBudgetNotification(
  payload: unknown,
  attributes: Record<string, string> | undefined,
): ParseResult {
  let data: unknown = payload;
  if (typeof payload === "string") {
    try {
      data = JSON.parse(payload);
    } catch {
      return { ok: false, error: "payload is not JSON" };
    }
  }
  if (data === null || typeof data !== "object" || Array.isArray(data)) {
    return { ok: false, error: "payload is not a JSON object" };
  }
  const d = data as Record<string, unknown>;

  const costAmount = toNumber(d.costAmount);
  const budgetAmount = toNumber(d.budgetAmount);
  if (costAmount === undefined) return { ok: false, error: "costAmount is missing or not a number" };
  if (budgetAmount === undefined) return { ok: false, error: "budgetAmount is missing or not a number" };
  if (typeof d.budgetDisplayName !== "string") return { ok: false, error: "budgetDisplayName is missing" };

  return {
    ok: true,
    notification: {
      budgetDisplayName: d.budgetDisplayName,
      costAmount,
      budgetAmount,
      currencyCode: typeof d.currencyCode === "string" ? d.currencyCode : "",
      costIntervalStart: typeof d.costIntervalStart === "string" ? d.costIntervalStart : undefined,
      budgetAmountType: typeof d.budgetAmountType === "string" ? d.budgetAmountType : undefined,
      alertThresholdExceeded: toNumber(d.alertThresholdExceeded),
      forecastThresholdExceeded: toNumber(d.forecastThresholdExceeded),
      budgetId: attributes?.budgetId,
      billingAccountId: attributes?.billingAccountId,
      schemaVersion: attributes?.schemaVersion,
    },
  };
}

function toNumber(v: unknown): number | undefined {
  if (typeof v === "number") return Number.isFinite(v) ? v : undefined;
  if (typeof v === "string" && v.trim() !== "") {
    const n = Number(v);
    return Number.isFinite(n) ? n : undefined;
  }
  return undefined;
}
