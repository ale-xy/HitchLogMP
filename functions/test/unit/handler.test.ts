import { beforeEach, describe, expect, it } from "vitest";
import { type BillingClient, mask, type ProjectBillingInfo } from "../../src/killSwitch/billingClient";
import { type ConfigResult, loadKillSwitchConfig } from "../../src/killSwitch/decision";
import { type BudgetMessage, handleBudgetMessage, type KillSwitchLogger } from "../../src/killSwitch/handler";

const PROJECT = "hitchlogmp-dev";
const ACCOUNT = "billingAccounts/0X0000-TEST00-FAKE99";
const NOW = new Date("2026-12-10T12:00:00Z");

class FakeBilling implements BillingClient {
  enabled = true;
  getCalls = 0;
  disableCalls = 0;
  failGet = false;
  failDisable = false;

  async getBillingInfo(projectId: string): Promise<ProjectBillingInfo> {
    expect(projectId).toBe(PROJECT);
    this.getCalls++;
    if (this.failGet) throw new Error("403 PERMISSION_DENIED");
    return { billingEnabled: this.enabled, billingAccountName: this.enabled ? ACCOUNT : "" };
  }

  async disableBilling(projectId: string): Promise<void> {
    expect(projectId).toBe(PROJECT);
    this.disableCalls++;
    if (this.failDisable) throw new Error("500 INTERNAL");
    this.enabled = false;
  }
}

class MemoryLogger implements KillSwitchLogger {
  lines: { level: string; message: string; data?: object }[] = [];
  info(message: string, data?: object) {
    this.lines.push({ level: "info", message, data });
  }
  warn(message: string, data?: object) {
    this.lines.push({ level: "warn", message, data });
  }
  error(message: string, data?: object) {
    this.lines.push({ level: "error", message, data });
  }
  get text() {
    return JSON.stringify(this.lines);
  }
}

function message(cost: number, over: Partial<BudgetMessage> = {}, data: object = {}): BudgetMessage {
  return {
    payload: {
      budgetDisplayName: "hitchlogmp-dev monthly",
      costAmount: cost,
      budgetAmount: 5,
      currencyCode: "ILS",
      costIntervalStart: "2026-12-01T08:00:00Z",
      ...data,
    },
    attributes: { billingAccountId: "0X0000-TEST00-FAKE99", budgetId: "b-1", schemaVersion: "1.0" },
    eventTime: NOW.toISOString(),
    messageId: "m-1",
    ...over,
  };
}

let billing: FakeBilling;
let logger: MemoryLogger;
let config: ConfigResult;

function run(msg: BudgetMessage) {
  return handleBudgetMessage(msg, { config, billing, logger, now: () => NOW });
}

beforeEach(() => {
  billing = new FakeBilling();
  logger = new MemoryLogger();
  config = loadKillSwitchConfig(PROJECT, { budgetDisplayName: "hitchlogmp-dev monthly" });
});

describe("handleBudgetMessage", () => {
  it("below threshold: does not touch the Billing API", async () => {
    expect(await run(message(4))).toBe("below-threshold");
    expect(billing.getCalls).toBe(0);
    expect(billing.disableCalls).toBe(0);
  });

  it("over budget: disables billing once, then is idempotent", async () => {
    expect(await run(message(5.01))).toBe("disabled");
    expect(billing.disableCalls).toBe(1);
    expect(billing.enabled).toBe(false);

    // Repeated notifications (the budget sends several a day) and Pub/Sub redelivery.
    expect(await run(message(5.5))).toBe("already-disabled");
    expect(await run(message(6))).toBe("already-disabled");
    expect(billing.disableCalls).toBe(1);
  });

  it("dry run: decides and logs, never disables", async () => {
    config = loadKillSwitchConfig(PROJECT, { budgetDisplayName: "hitchlogmp-dev monthly", dryRun: "true" });
    expect(await run(message(10))).toBe("dry-run");
    expect(billing.disableCalls).toBe(0);
    expect(logger.text).toContain("DRY RUN");
  });

  it("ignores another budget's message even far over its amount", async () => {
    expect(await run(message(1000, {}, { budgetDisplayName: "hitchlog" }))).toBe("ignored-other-budget");
    expect(billing.getCalls + billing.disableCalls).toBe(0);
  });

  it("ignores stale messages", async () => {
    expect(await run(message(1000, { eventTime: "2026-11-01T00:00:00Z" }))).toBe("ignored-stale");
    expect(billing.disableCalls).toBe(0);
  });

  it("ignores malformed messages", async () => {
    expect(await run(message(0, { payload: "hello" }))).toBe("invalid-message");
    expect(await run(message(0, { payload: { foo: 1 } }))).toBe("invalid-message");
    expect(billing.getCalls + billing.disableCalls).toBe(0);
  });

  it("invalid config: does nothing and logs an error", async () => {
    config = loadKillSwitchConfig(PROJECT, {});
    expect(await run(message(1000))).toBe("config-error");
    expect(billing.getCalls + billing.disableCalls).toBe(0);
    expect(logger.lines.some((l) => l.level === "error")).toBe(true);
  });

  it("if billing info cannot be read, still disables (fail towards stopping spend)", async () => {
    billing.failGet = true;
    expect(await run(message(6))).toBe("disabled");
    expect(billing.disableCalls).toBe(1);
  });

  it("rethrows when disabling fails, after logging an error", async () => {
    billing.failDisable = true;
    await expect(run(message(6))).rejects.toThrow("500");
    expect(logger.lines.at(-1)?.level).toBe("error");
  });

  it("never logs the billing account ID unmasked", async () => {
    await run(message(4));
    await run(message(6));
    await run(message(7));
    expect(logger.text).not.toContain("0X0000-TEST00-FAKE99");
    expect(logger.text).toContain(mask("0X0000-TEST00-FAKE99"));
  });
});

describe("mask", () => {
  it("keeps 2 + 4 characters like setup.sh", () => {
    expect(mask("0X0000-TEST00-FAKE99")).toBe("0X…KE99");
    expect(mask(ACCOUNT)).toBe("0X…KE99");
    expect(mask("short")).toBe("****");
    expect(mask(undefined)).toBe("");
  });
});
