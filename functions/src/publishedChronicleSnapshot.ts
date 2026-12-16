import { Timestamp, type DocumentData } from "firebase-admin/firestore";

const recordTypes = new Set([
  "START", "LIFT", "GET_OFF", "WALK", "WALK_END", "CHECKPOINT", "MEET",
  "REST_ON", "REST_OFF", "OFFSIDE_ON", "OFFSIDE_OFF", "FINISH", "RETIRE", "FREE_TEXT",
]);

type StoredObject = Record<string, unknown>;

function object(value: unknown): StoredObject {
  if (value === null || typeof value !== "object" || Array.isArray(value)) return {};
  return value as StoredObject;
}

function string(value: unknown): string | null {
  return typeof value === "string" ? value : null;
}

function optionalText<Key extends string>(data: StoredObject, key: Key): Partial<Record<Key, string>> {
  const value = string(data[key]);
  const result: Partial<Record<Key, string>> = {};
  if (value !== null) result[key] = value;
  return result;
}

function integer(value: unknown): number | null {
  return typeof value === "number" && Number.isSafeInteger(value) ? value : null;
}

export interface SourceLog {
  id: string;
  creationTime: Timestamp;
}

/** Use the same seconds-then-ID ordering as ChronicleStore and ChronicleListStore. */
export function compareSourceLogs(left: SourceLog, right: SourceLog): number {
  return left.creationTime.seconds - right.creationTime.seconds ||
    (left.id < right.id ? -1 : Number(left.id > right.id));
}

export function buildPublishedChronicle(
  participantId: string,
  raceNumber: unknown,
  publicParticipant: DocumentData | undefined,
  timeZone: unknown,
  records: readonly DocumentData[],
) {
  const crew = object(publicParticipant);
  const followerNames: unknown[] = Array.isArray(crew.followerNames) ? crew.followerNames : [];
  return {
    participantId,
    raceNumber: integer(crew.raceNumber) ?? integer(raceNumber),
    leaderName: string(crew.leaderName),
    followerNames: followerNames.filter((name): name is string => typeof name === "string"),
    timeZone: string(timeZone) ?? "Europe/Moscow",
    records: records.flatMap((data) => {
      const record = object(data);
      if (record.deleted === true || !(record.timestamp instanceof Timestamp)) return [];
      const type = string(record.type);
      const marks: unknown[] = Array.isArray(record.marks) ? record.marks : [];
      return [{
        timestamp: record.timestamp,
        type: type !== null && recordTypes.has(type) ? type : "FREE_TEXT",
        text: string(record.text) ?? "",
        checkpointId: string(record.checkpointId),
        meetParticipantId: string(record.meetParticipantId),
        meetRawNumber: string(record.meetRawNumber),
        ...optionalText(record, "checkpointCode"),
        ...optionalText(record, "checkpointDescription"),
        ...optionalText(record, "finishCondition"),
        ...optionalText(record, "meetNumber"),
        ...optionalText(record, "meetNames"),
        marks: marks.map((value) => {
          const mark = object(value);
          return {
            participantId: string(mark.participantId),
            rawNumber: string(mark.rawNumber),
            date: string(mark.date),
            time: string(mark.time),
            restUsed: integer(mark.restUsed),
            restParts: integer(mark.restParts),
            ...optionalText(mark, "crewNumber"),
          };
        }),
      }];
    }),
  };
}

export type PublishedChronicle = ReturnType<typeof buildPublishedChronicle>;

// Leave margin for document path, Firestore types and encoding overhead. Firestore still
// enforces its own document limit on writes.
export const MAX_CHRONICLE_JSON_BYTES = 900 * 1024;

export function checkChronicleSize(snapshot: PublishedChronicle): void {
  if (Buffer.byteLength(JSON.stringify(snapshot)) > MAX_CHRONICLE_JSON_BYTES) {
    throw new Error(`Published chronicle is too large for participant ${snapshot.participantId}`);
  }
}
