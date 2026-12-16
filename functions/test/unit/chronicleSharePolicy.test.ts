import { Timestamp } from "firebase-admin/firestore";
import { describe, expect, it } from "vitest";
import {
  canManageChronicleSharing,
  chronicleCanBeShared,
  sharedChronicleProjection,
} from "../../src/chronicleSharePolicy";

describe("chronicle sharing policy", () => {
  it("opens a race chronicle only after a known race deadline", () => {
    const start = Timestamp.fromMillis(1_000);
    const end = Timestamp.fromMillis(2_000);
    const log = { raceId: "race" };
    const race = { status: "PUBLISHED", startAt: start, controlEndsAt: end };
    expect(chronicleCanBeShared({}, undefined, start)).toBe(true);
    expect(chronicleCanBeShared(log, race, start)).toBe(false);
    expect(chronicleCanBeShared(log, race, end)).toBe(true);
    expect(chronicleCanBeShared(log, { ...race, controlEndsAt: null }, end)).toBe(false);
    expect(chronicleCanBeShared(log, { ...race, status: "DRAFT" }, end)).toBe(false);
  });

  it("allows only the creator and requires active membership for race chronicles", () => {
    expect(canManageChronicleSharing({ userId: "owner" }, undefined, "owner")).toBe(true);
    const raceLog = { userId: "removed", raceId: "race", memberUids: ["removed", "current"] };
    const crew = { memberUids: ["current"] };
    expect(canManageChronicleSharing(raceLog, crew, "current")).toBe(false);
    expect(canManageChronicleSharing({ ...raceLog, userId: "current" }, crew, "current")).toBe(true);
    expect(canManageChronicleSharing(raceLog, crew, "removed")).toBe(false);
    expect(canManageChronicleSharing(raceLog, crew, "arbiter")).toBe(false);
  });

  it("keeps only explicit metadata and active timeline text", () => {
    const creationTime = Timestamp.fromMillis(1_000);
    const timestamp = Timestamp.fromMillis(2_000);
    expect(sharedChronicleProjection(
      { name: "Chronicle", creationTime, timeZone: "UTC", userId: "private" },
      [
        { timestamp, type: "LIFT", text: "visible", authorUid: "private", history: ["private"] },
        { timestamp, type: "LIFT", text: "removed", deleted: true },
      ],
    )).toEqual({
      timeZone: "UTC",
      records: [{ timestamp: 2_000, type: "LIFT", text: "visible" }],
    });
  });
});
