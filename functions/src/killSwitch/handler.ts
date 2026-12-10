import type { BillingClient } from "./billingClient";
import { mask } from "./billingClient";
import { type ConfigResult, decide } from "./decision";
import { parseBudgetNotification } from "./notification";

export interface KillSwitchLogger {
  info(message: string, data?: object): void;
  warn(message: string, data?: object): void;
  error(message: string, data?: object): void;
}

export interface BudgetMessage {
  /** Decoded payload (`message.json`) or the raw string. */
  payload: unknown;
  attributes?: Record<string, string>;
  /** Publish time (CloudEvent `time`). */
  eventTime?: string;
  messageId?: string;
}

export type Outcome =
  | "config-error"
  | "invalid-message"
  | "ignored-other-budget"
  | "ignored-stale"
  | "ignored-bad-amount"
  | "below-threshold"
  | "already-disabled"
  | "dry-run"
  | "disabled";

export interface KillSwitchDeps {
  config: ConfigResult;
  billing: BillingClient;
  logger: KillSwitchLogger;
  now: () => Date;
}

/**
 * Handles one budget notification. Returns what was done (for tests and logs).
 * Throws only when the Billing API call that disables billing fails: the error is then logged by
 * Cloud Functions; the budget sends the next notification within hours and the switch tries again.
 */
export async function handleBudgetMessage(msg: BudgetMessage, deps: KillSwitchDeps): Promise<Outcome> {
  const { logger } = deps;
  const ctx = { messageId: msg.messageId, eventTime: msg.eventTime };

  if (!deps.config.ok) {
    logger.error("billingKillSwitch: invalid configuration, doing nothing", { ...ctx, errors: deps.config.errors });
    return "config-error";
  }
  const config = deps.config.config;

  const parsed = parseBudgetNotification(msg.payload, msg.attributes);
  if (!parsed.ok) {
    logger.warn(`billingKillSwitch: not a budget notification (${parsed.error}), ignored`, ctx);
    return "invalid-message";
  }
  const n = parsed.notification;
  const info = {
    ...ctx,
    budget: n.budgetDisplayName,
    budgetId: n.budgetId,
    billingAccount: mask(n.billingAccountId),
    costAmount: n.costAmount,
    budgetAmount: n.budgetAmount,
    currency: n.currencyCode,
    alertThresholdExceeded: n.alertThresholdExceeded,
    forecastThresholdExceeded: n.forecastThresholdExceeded,
    costIntervalStart: n.costIntervalStart,
  };

  const decision = decide(n, config, msg.eventTime, deps.now());
  switch (decision.action) {
    case "ignore":
      logger.info(`billingKillSwitch: ignored (${decision.reason}): ${decision.details}`, info);
      return decision.reason === "other-budget"
        ? "ignored-other-budget"
        : decision.reason === "stale"
          ? "ignored-stale"
          : "ignored-bad-amount";
    case "none":
      logger.info(`billingKillSwitch: below threshold, nothing to do: ${decision.details}`, info);
      return "below-threshold";
    case "disable":
      break;
  }

  // Over the threshold. Idempotent: if billing is already off, do nothing.
  let billingEnabled = true;
  try {
    const current = await deps.billing.getBillingInfo(config.projectId);
    billingEnabled = current.billingEnabled;
  } catch (e) {
    logger.warn("billingKillSwitch: could not read billing info, assuming billing is enabled", {
      ...info,
      error: String(e),
    });
  }
  if (!billingEnabled) {
    logger.info(`billingKillSwitch: over budget, billing of ${config.projectId} is already disabled: ${decision.details}`, info);
    return "already-disabled";
  }
  if (config.dryRun) {
    logger.warn(`billingKillSwitch: DRY RUN — would disable billing of ${config.projectId}: ${decision.details}`, info);
    return "dry-run";
  }

  logger.warn(`billingKillSwitch: over budget, DISABLING billing of ${config.projectId}: ${decision.details}`, info);
  try {
    await deps.billing.disableBilling(config.projectId);
  } catch (e) {
    logger.error(`billingKillSwitch: failed to disable billing of ${config.projectId}`, { ...info, error: String(e) });
    throw e;
  }
  logger.warn(
    `billingKillSwitch: billing of ${config.projectId} disabled. The project is back to Spark limits; ` +
      "re-link the billing account by hand (see functions/README.md)",
    info,
  );
  return "disabled";
}
