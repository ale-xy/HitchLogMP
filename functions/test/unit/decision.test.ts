import { describe, expect, it } from "vitest";
import { decide, type KillSwitchConfig, loadKillSwitchConfig } from "../../src/killSwitch/decision";
import { parseBudgetNotification, type BudgetNotification } from "../../src/killSwitch/notification";

const NOW = new Date("2026-12-10T12:00:00Z");
const config: KillSwitchConfig = {
  projectId: "hitchlogmp-dev",
  budgetDisplayName: "hitchlogmp-dev monthly",
  budgetId: "",
  threshold: 1.0,
  maxEventAgeMs: 24 * 3600_000,
  dryRun: false,
};

function notification(over: Partial<BudgetNotification> = {}): BudgetNotification {
  return {
    budgetDisplayName: "hitchlogmp-dev monthly",
    costAmount: 1,
    budgetAmount: 5,
    currencyCode: "ILS",
    budgetId: "budget-1",
    ...over,
  };
}

describe("parseBudgetNotification", () => {
  const sample = {
    budgetDisplayName: "hitchlog",
    alertThresholdExceeded: 1.0,
    costAmount: 20.5,
    costIntervalStart: "2026-12-01T08:00:00Z",
    budgetAmount: 20.0,
    budgetAmountType: "SPECIFIED_AMOUNT",
    currencyCode: "ILS",
  };
  const attributes = { billingAccountId: "0X0000-TEST00-FAKE99", budgetId: "b-1", schemaVersion: "1.0" };

  it("parses the documented format with attributes", () => {
    const r = parseBudgetNotification(sample, attributes);
    expect(r).toEqual({
      ok: true,
      notification: {
        budgetDisplayName: "hitchlog",
        costAmount: 20.5,
        budgetAmount: 20,
        currencyCode: "ILS",
        costIntervalStart: "2026-12-01T08:00:00Z",
        budgetAmountType: "SPECIFIED_AMOUNT",
        alertThresholdExceeded: 1,
        forecastThresholdExceeded: undefined,
        budgetId: "b-1",
        billingAccountId: "0X0000-TEST00-FAKE99",
        schemaVersion: "1.0",
      },
    });
  });

  it("parses a raw JSON string and numeric strings", () => {
    const r = parseBudgetNotification(JSON.stringify({ ...sample, costAmount: "3.5" }), undefined);
    expect(r.ok && r.notification.costAmount).toBe(3.5);
  });

  it("rejects non-JSON, non-objects and missing amounts", () => {
    expect(parseBudgetNotification("not json", undefined).ok).toBe(false);
    expect(parseBudgetNotification([1, 2], undefined).ok).toBe(false);
    expect(parseBudgetNotification(null, undefined).ok).toBe(false);
    expect(parseBudgetNotification({ ...sample, costAmount: undefined }, undefined).ok).toBe(false);
    expect(parseBudgetNotification({ ...sample, budgetAmount: "abc" }, undefined).ok).toBe(false);
    expect(parseBudgetNotification({ ...sample, budgetDisplayName: 5 }, undefined).ok).toBe(false);
  });
});

describe("decide", () => {
  it("does nothing below the threshold", () => {
    const d = decide(notification({ costAmount: 4.99 }), config, NOW.toISOString(), NOW);
    expect(d.action).toBe("none");
  });

  it("disables at exactly 100%", () => {
    expect(decide(notification({ costAmount: 5 }), config, NOW.toISOString(), NOW).action).toBe("disable");
  });

  it("disables above 100%", () => {
    const d = decide(notification({ costAmount: 7.5 }), config, undefined, NOW);
    expect(d).toMatchObject({ action: "disable", ratio: 1.5 });
  });

  it("uses actual spend only: a forecast over budget does not trigger", () => {
    const d = decide(notification({ costAmount: 1, forecastThresholdExceeded: 1.0 }), config, undefined, NOW);
    expect(d.action).toBe("none");
  });

  it("does not trust alertThresholdExceeded alone: 50% alert is below 100%", () => {
    const d = decide(notification({ costAmount: 2.5, alertThresholdExceeded: 0.5 }), config, undefined, NOW);
    expect(d.action).toBe("none");
  });

  it("respects a custom threshold", () => {
    const d = decide(notification({ costAmount: 2.5 }), { ...config, threshold: 0.5 }, undefined, NOW);
    expect(d.action).toBe("disable");
  });

  it("ignores messages of another budget (by name)", () => {
    const d = decide(notification({ budgetDisplayName: "hitchlog", costAmount: 100 }), config, undefined, NOW);
    expect(d).toMatchObject({ action: "ignore", reason: "other-budget" });
  });

  it("ignores messages of another budget (by ID, when configured)", () => {
    const c = { ...config, budgetId: "budget-1" };
    expect(decide(notification({ budgetId: "budget-2", costAmount: 100 }), c, undefined, NOW)).toMatchObject({
      action: "ignore",
      reason: "other-budget",
    });
    expect(decide(notification({ budgetId: undefined, costAmount: 100 }), c, undefined, NOW).action).toBe("ignore");
    expect(decide(notification({ budgetId: "budget-1", costAmount: 100 }), c, undefined, NOW).action).toBe("disable");
  });

  it("filters by ID only when the name filter is empty", () => {
    const c = { ...config, budgetDisplayName: "", budgetId: "budget-1" };
    expect(decide(notification({ budgetDisplayName: "renamed", costAmount: 100 }), c, undefined, NOW).action).toBe("disable");
  });

  it("ignores stale messages", () => {
    const old = new Date(NOW.getTime() - 25 * 3600_000).toISOString();
    expect(decide(notification({ costAmount: 100 }), config, old, NOW)).toMatchObject({ action: "ignore", reason: "stale" });
    const fresh = new Date(NOW.getTime() - 23 * 3600_000).toISOString();
    expect(decide(notification({ costAmount: 100 }), config, fresh, NOW).action).toBe("disable");
  });

  it("does not treat an unparsable event time as stale", () => {
    expect(decide(notification({ costAmount: 100 }), config, "garbage", NOW).action).toBe("disable");
  });

  it("ignores zero or negative budgets and negative costs", () => {
    expect(decide(notification({ budgetAmount: 0, costAmount: 1 }), config, undefined, NOW)).toMatchObject({
      action: "ignore",
      reason: "bad-amount",
    });
    expect(decide(notification({ budgetAmount: -5, costAmount: 1 }), config, undefined, NOW).action).toBe("ignore");
    expect(decide(notification({ costAmount: -1 }), config, undefined, NOW).action).toBe("ignore");
  });
});

describe("loadKillSwitchConfig", () => {
  it("applies defaults", () => {
    const r = loadKillSwitchConfig("p", { budgetDisplayName: " hitchlog " });
    expect(r).toEqual({
      ok: true,
      config: {
        projectId: "p",
        budgetDisplayName: "hitchlog",
        budgetId: "",
        threshold: 1,
        maxEventAgeMs: 24 * 3600_000,
        dryRun: false,
      },
    });
  });

  it("parses all values", () => {
    const r = loadKillSwitchConfig("p", {
      budgetId: "b",
      threshold: "0.8",
      maxEventAgeHours: "2",
      dryRun: "TRUE",
    });
    expect(r).toMatchObject({ ok: true, config: { budgetId: "b", threshold: 0.8, maxEventAgeMs: 7200_000, dryRun: true } });
  });

  it("requires a budget filter and a project", () => {
    const r = loadKillSwitchConfig(undefined, {});
    expect(r.ok).toBe(false);
    expect(!r.ok && r.errors.length).toBe(2);
  });

  it("rejects bad numbers and flags", () => {
    for (const bad of [
      { threshold: "abc" },
      { threshold: "0" },
      { threshold: "11" },
      { maxEventAgeHours: "-1" },
      { dryRun: "yes" },
    ]) {
      expect(loadKillSwitchConfig("p", { budgetDisplayName: "b", ...bad }).ok).toBe(false);
    }
  });
});
