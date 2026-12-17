import { Timestamp, type DocumentData } from "firebase-admin/firestore";
import { buildPublishedChronicle, type PublishedChronicle } from "./publishedChronicleSnapshot";

export const LINK_TOKEN_FORMAT = /^[A-Za-z0-9_-]{43}$/;
export const MAX_CHRONICLE_VIEWERS = 50;
export const CHRONICLE_SHARE_MODES = ["PRIVATE", "USERS", "LINK"] as const;
export type ChronicleShareMode = typeof CHRONICLE_SHARE_MODES[number];

export function isShareMode(value: unknown): value is ChronicleShareMode {
  return CHRONICLE_SHARE_MODES.some((mode) => mode === value);
}

export function chronicleCanBeShared(log: DocumentData, race: DocumentData | undefined, now: Timestamp): boolean {
  if (!log.raceId) return true;
  if (!race || race.deleting === true || race.cancellation != null ||
      (race.status !== "PUBLISHED" && race.status !== "CLOSED")) return false;
  const start: unknown = race.startAt;
  const end: unknown = race.controlEndsAt;
  return start instanceof Timestamp && end instanceof Timestamp &&
    start.toMillis() <= end.toMillis() && end.toMillis() <= now.toMillis();
}

export function canManageChronicleSharing(log: DocumentData, crew: DocumentData | undefined, uid: string): boolean {
  if (log.userId !== uid) return false;
  if (!log.raceId) return true;
  const currentMembers: unknown = crew?.memberUids;
  const logMembers: unknown = log.memberUids;
  return Array.isArray(currentMembers) && currentMembers.includes(uid) &&
    Array.isArray(logMembers) && logMembers.includes(uid);
}

export function chronicleShareScope(log: DocumentData) {
  return {
    ownerUid: log.userId,
    raceId: log.raceId || "",
    participantId: log.participantId || "",
    sharingResetAt: log.sharingResetAt instanceof Timestamp ? log.sharingResetAt : null,
    createdAt: log.creationTime instanceof Timestamp ? log.creationTime : null,
  };
}

export function isSameChronicleShareScope(stored: unknown, log: DocumentData): boolean {
  if (stored === null || typeof stored !== "object") return false;
  const scope = stored as Record<string, unknown>;
  const current = chronicleShareScope(log);
  return scope.ownerUid === current.ownerUid && scope.raceId === current.raceId &&
    scope.participantId === current.participantId &&
    (current.sharingResetAt === null ? scope.sharingResetAt == null
      : scope.sharingResetAt instanceof Timestamp && scope.sharingResetAt.isEqual(current.sharingResetAt)) &&
    (current.createdAt === null ? scope.createdAt === null
      : scope.createdAt instanceof Timestamp && scope.createdAt.isEqual(current.createdAt));
}

export function publicLabel(value: unknown): string {
  return typeof value === "string" ? value.slice(0, 250) : "";
}

function sharedMarks(source: PublishedChronicle["records"][number]["marks"]) {
  const marks = source.map(({ crewNumber, rawNumber }) => ({
    ...(crewNumber && { crewNumber }),
    ...(rawNumber && { rawNumber }),
  })).filter((mark) => mark.crewNumber || mark.rawNumber);
  return marks.length ? { marks } : {};
}

export function sharedChronicleProjection(log: DocumentData, records: readonly DocumentData[]) {
  const snapshot = buildPublishedChronicle("", null, undefined, log.timeZone, records);
  return {
    timeZone: typeof log.timeZone === "string" ? log.timeZone : null,
    records: snapshot.records.map((record) => ({
      timestamp: record.timestamp.toMillis(),
      type: record.type,
      text: record.text,
      ...(record.type === "MEET" && {
        ...(record.meetNumber && { meetNumber: record.meetNumber }),
        ...(record.meetRawNumber && { meetRawNumber: record.meetRawNumber }),
        ...(record.meetNames && { meetNames: record.meetNames }),
      }),
      ...(record.type === "FINISH" && record.finishCondition && { finishCondition: record.finishCondition }),
      ...((record.type === "CHECKPOINT" || record.type === "FINISH") && {
        ...(record.checkpointCode && { checkpointCode: record.checkpointCode }),
        ...(record.checkpointDescription && { checkpointDescription: record.checkpointDescription }),
        ...sharedMarks(record.marks),
      }),
    })),
  };
}
