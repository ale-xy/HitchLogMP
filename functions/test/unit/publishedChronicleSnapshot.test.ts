import { Timestamp } from "firebase-admin/firestore";
import { describe, expect, test } from "vitest";
import {
  buildPublishedChronicle,
  checkChronicleSize,
  compareSourceLogs,
  MAX_CHRONICLE_JSON_BYTES,
} from "../../src/publishedChronicleSnapshot";

const timestamp = Timestamp.fromMillis(1_000);

describe("published chronicle projection", () => {
  test("copies only public crew and active record fields, including structured marks", () => {
    const projected = buildPublishedChronicle("crew", 8, {
      leaderName: "Алексей", followerNames: ["Анна"], phone: "private", uid: "private",
    }, "Europe/Moscow", [
      {
        timestamp, type: "CHECKPOINT", text: "КП", checkpointId: "cp", authorUid: "private",
        history: [{ text: "private" }], serverCreatedAt: timestamp,
        checkpointCode: "2А", checkpointDescription: "Мост",
        marks: [{
          participantId: "other", rawNumber: "12А", date: "2026-12-15",
          time: "12:00", restUsed: 75, restParts: 2, crewNumber: "12", authorUid: "private",
        }],
      },
      { timestamp, deleted: true, text: "private" },
      { timestamp, type: "MEET", meetParticipantId: "other", meetRawNumber: "12А", meetNumber: "12", meetNames: "Анна" },
    ]);
    expect(projected).toEqual({
      participantId: "crew", raceNumber: 8, timeZone: "Europe/Moscow",
      leaderName: "Алексей", followerNames: ["Анна"],
      records: [
        {
          timestamp, type: "CHECKPOINT", text: "КП", checkpointId: "cp",
          meetParticipantId: null, meetRawNumber: null, checkpointCode: "2А", checkpointDescription: "Мост",
          marks: [{
            participantId: "other", rawNumber: "12А", date: "2026-12-15",
            time: "12:00", restUsed: 75, restParts: 2, crewNumber: "12",
          }],
        },
        {
          timestamp, type: "MEET", text: "", checkpointId: null,
          meetParticipantId: "other", meetRawNumber: "12А", meetNumber: "12", meetNames: "Анна", marks: [],
        },
      ],
    });
  });

  test("enforces the size budget and tolerates legacy records and unpublished names", () => {
    const legacy = buildPublishedChronicle("crew", 1, undefined, null, [{ timestamp, text: "до гонки" }]);
    expect(legacy.leaderName).toBeNull();
    expect(legacy.records[0]).toMatchObject({ type: "FREE_TEXT", text: "до гонки", marks: [] });
    expect(() => checkChronicleSize(legacy)).not.toThrow();
    const oversized = buildPublishedChronicle("crew", 1, undefined, null, [
      { timestamp, text: "ф".repeat(MAX_CHRONICLE_JSON_BYTES / 2) },
    ]);
    expect(() => checkChronicleSize(oversized)).toThrow("too large");
  });

  test("chooses earliest creation seconds and applies the console's ID tie breaker", () => {
    const source = [
      { id: "A", creationTime: Timestamp.fromMillis(2_000) },
      { id: "C", creationTime: Timestamp.fromMillis(1_000) },
      { id: "B", creationTime: Timestamp.fromMillis(1_999) },
    ];
    expect(source.sort(compareSourceLogs).map(({ id }) => id)).toEqual(["B", "C", "A"]);
  });
});
