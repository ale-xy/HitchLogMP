import type { BudgetNotification } from "./notification";

/** Settings of the kill switch. Pure data: built from params / env by `loadKillSwitchConfig`. */
export interface KillSwitchConfig {
  /** Project whose billing is disabled: the project the function runs in. */
  projectId: string;
  /** Only messages of this budget (display name) are acted upon. Empty — do not filter by name. */
  budgetDisplayName: string;
  /** Only messages of this budget ID (message attribute `budgetId`). Empty — do not filter by ID. */
  budgetId: string;
  /** Fraction of the budget at which billing is disabled: 1.0 = 100% (docs §5.0). */
  threshold: number;
  /** Messages older than this are ignored (Pub/Sub redelivery, a backlog after a long outage). */
  maxEventAgeMs: number;
  /** Decide and log, but never call the Billing API. */
  dryRun: boolean;
}

export type ConfigResult = { ok: true; config: KillSwitchConfig } | { ok: false; errors: string[] };

export const DEFAULT_THRESHOLD = 1.0;
export const DEFAULT_MAX_EVENT_AGE_HOURS = 24;

/**
 * Builds the config from string values (params / env). Invalid config is an error, never a
 * silent default: the function then does nothing and logs the error on every message.
 */
export function loadKillSwitchConfig(
  projectId: string | undefined,
  values: {
    budgetDisplayName?: string;
    budgetId?: string;
    threshold?: string;
    maxEventAgeHours?: string;
    dryRun?: string;
  },
): ConfigResult {
  const errors: string[] = [];
  const budgetDisplayName = (values.budgetDisplayName ?? "").trim();
  const budgetId = (values.budgetId ?? "").trim();
  if (!projectId) errors.push("project ID is unknown (GCLOUD_PROJECT is not set)");
  if (!budgetDisplayName && !budgetId) {
    errors.push("set KILL_SWITCH_BUDGET_NAME or KILL_SWITCH_BUDGET_ID: without them messages of any budget would be acted upon");
  }

  const threshold = parseNumber(values.threshold, DEFAULT_THRESHOLD);
  if (threshold === undefined || threshold <= 0 || threshold > 10) {
    errors.push(`KILL_SWITCH_THRESHOLD must be a number in (0, 10], got "${values.threshold}"`);
  }
  const maxAgeHours = parseNumber(values.maxEventAgeHours, DEFAULT_MAX_EVENT_AGE_HOURS);
  if (maxAgeHours === undefined || maxAgeHours <= 0) {
    errors.push(`KILL_SWITCH_MAX_EVENT_AGE_HOURS must be a positive number, got "${values.maxEventAgeHours}"`);
  }
  const dryRunRaw = (values.dryRun ?? "").trim().toLowerCase();
  if (!["", "true", "false"].includes(dryRunRaw)) {
    errors.push(`KILL_SWITCH_DRY_RUN must be true or false, got "${values.dryRun}"`);
  }

  if (errors.length > 0) return { ok: false, errors };
  return {
    ok: true,
    config: {
      projectId: projectId!,
      budgetDisplayName,
      budgetId,
      threshold: threshold!,
      maxEventAgeMs: maxAgeHours! * 3600_000,
      dryRun: dryRunRaw === "true",
    },
  };
}

function parseNumber(raw: string | undefined, fallback: number): number | undefined {
  if (raw === undefined || raw.trim() === "") return fallback;
  const n = Number(raw);
  return Number.isFinite(n) ? n : undefined;
}

export type Decision =
  | { action: "ignore"; reason: "other-budget" | "stale" | "bad-amount"; details: string }
  | { action: "none"; reason: "below-threshold"; details: string; ratio: number }
  | { action: "disable"; details: string; ratio: number };

/**
 * Pure decision: should billing be disabled for this notification?
 * Only actual spend counts (`costAmount`), forecasts never trigger the switch.
 * `eventTime` is the Pub/Sub publish time (CloudEvent `time`).
 */
export function decide(
  n: BudgetNotification,
  config: KillSwitchConfig,
  eventTime: string | undefined,
  now: Date,
): Decision {
  if (config.budgetId && n.budgetId !== config.budgetId) {
    return { action: "ignore", reason: "other-budget", details: `budgetId "${n.budgetId ?? "none"}" is not the configured one` };
  }
  if (config.budgetDisplayName && n.budgetDisplayName !== config.budgetDisplayName) {
    return {
      action: "ignore",
      reason: "other-budget",
      details: `budget "${n.budgetDisplayName}" is not "${config.budgetDisplayName}"`,
    };
  }
  if (eventTime) {
    const t = Date.parse(eventTime);
    if (!Number.isNaN(t) && now.getTime() - t > config.maxEventAgeMs) {
      return { action: "ignore", reason: "stale", details: `message published at ${eventTime} is too old` };
    }
  }
  if (!(n.budgetAmount > 0) || n.costAmount < 0) {
    return {
      action: "ignore",
      reason: "bad-amount",
      details: `budgetAmount ${n.budgetAmount}, costAmount ${n.costAmount}`,
    };
  }

  const ratio = n.costAmount / n.budgetAmount;
  const spent = `${n.costAmount} of ${n.budgetAmount} ${n.currencyCode} (${(ratio * 100).toFixed(1)}%, limit ${(config.threshold * 100).toFixed(0)}%)`;
  if (ratio >= config.threshold) {
    return { action: "disable", details: spent, ratio };
  }
  return { action: "none", reason: "below-threshold", details: spent, ratio };
}
