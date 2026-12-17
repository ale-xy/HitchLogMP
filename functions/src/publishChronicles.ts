import { randomUUID } from "node:crypto";
import * as logger from "firebase-functions/logger";
import {
  FieldValue,
  Timestamp,
  type DocumentReference,
  type DocumentSnapshot,
  type Firestore,
  type QueryDocumentSnapshot,
  type Transaction,
} from "firebase-admin/firestore";
import { calculatePublicationDeadline, resolvePublicationDeadline } from "./chroniclePublicationDeadline";
import {
  buildPublishedChronicle,
  checkChronicleSize,
  compareSourceLogs,
} from "./publishedChronicleSnapshot";

const LEASE_MILLIS = 5 * 60 * 1000;
const COLLECTION = "publishedChronicles";
const RACE_PAGE_SIZE = 50;
const SOURCE_CHECK_BATCH_SIZE = 10;

function publicChronicleDirectory(race: DocumentReference) {
  return race.collection("publicChronicleDirectory").doc("current");
}

export function canPublishRace(race: DocumentSnapshot): boolean {
  const status: unknown = race.get("status");
  return race.exists && !race.get("cancellation") && race.get("deleting") !== true && (status === "PUBLISHED" || status === "CLOSED");
}

export function raceDeadline(race: DocumentSnapshot, crews: QueryDocumentSnapshot[]): Timestamp | null {
  return resolvePublicationDeadline(
    calculatePublicationDeadline(
      race.get("startAt"), race.get("kind"), race.get("legend"), crews.map((crew) => crew.data()),
    ),
    race.get("chroniclesPublicAt"),
  );
}

function deadlineHasPassed(deadline: Timestamp | null, now: Timestamp): deadline is Timestamp {
  return deadline !== null && deadline.toMillis() <= now.toMillis();
}

function requireLease(race: DocumentSnapshot, runId: string): void {
  const now = Timestamp.now();
  const expiresAt: unknown = race.get("chroniclesPublicationExpiresAt");
  if (!canPublishRace(race) || race.get("chroniclesPublishedAt") ||
      race.get("chroniclesPublicationOwner") !== runId ||
      !(expiresAt instanceof Timestamp) || expiresAt.toMillis() <= now.toMillis()) {
    throw new Error(`Publication lease lost for race ${race.id}`);
  }
}

async function chooseLogs(race: DocumentReference, participantId?: string, tx?: Transaction) {
  const allLogs = race.firestore.collection("logs").where("raceId", "==", race.id);
  const query = participantId === undefined ? allLogs : allLogs.where("participantId", "==", participantId);
  const candidates = await (tx ? tx.get(query) : query.get());
  const logs = new Map<string, { id: string; creationTime: Timestamp; doc: QueryDocumentSnapshot }>();
  for (const log of candidates.docs) {
    const crew: unknown = log.get("participantId");
    const creationTime: unknown = log.get("creationTime");
    if (typeof crew !== "string" || !(creationTime instanceof Timestamp)) continue;
    const candidate = { id: log.id, creationTime, doc: log };
    const current = logs.get(crew);
    if (!current || compareSourceLogs(candidate, current) < 0) logs.set(crew, candidate);
  }
  return logs;
}

async function readChronicleSource(
  race: DocumentReference,
  participantId: string,
  log: QueryDocumentSnapshot,
  tx?: Transaction,
) {
  const publicParticipantRef = race.collection("publicParticipants").doc(participantId);
  const recordsQuery = log.ref.collection("records").orderBy("timestamp");
  const [publicParticipant, records] = await Promise.all(tx
    ? [tx.get(publicParticipantRef), tx.get(recordsQuery)]
    : [publicParticipantRef.get(), recordsQuery.get()]);
  return { log, publicParticipant, records: records.docs };
}

type DocumentVersion = Pick<DocumentSnapshot, "id" | "updateTime">;

function versionOf({ id, updateTime }: DocumentSnapshot): DocumentVersion {
  return { id, updateTime };
}

function sameVersion(before: DocumentVersion, after: DocumentVersion): boolean {
  return before.id === after.id &&
    (before.updateTime ? after.updateTime !== undefined && before.updateTime.isEqual(after.updateTime)
      : after.updateTime === undefined);
}

function sameDocuments(before: DocumentVersion[], after: DocumentVersion[]): boolean {
  return before.length === after.length && before.every((doc, index) => sameVersion(doc, after[index]));
}

function buildSnapshot(
  participant: DocumentSnapshot,
  source: Awaited<ReturnType<typeof readChronicleSource>>,
  raceTimeZone: unknown,
) {
  const snapshot = buildPublishedChronicle(
    participant.id,
    participant.get("raceNumber"),
    source.publicParticipant.data(),
    source.log.get("timeZone") ?? raceTimeZone,
    source.records.map((record) => record.data()),
  );
  checkChronicleSize(snapshot);
  return snapshot;
}

type ChronicleVersion = {
  log: DocumentVersion;
  publicParticipant: DocumentVersion;
  records: DocumentVersion[];
};

async function checkChronicleVersion(
  race: DocumentReference,
  participantId: string,
  before: ChronicleVersion | undefined,
  log: QueryDocumentSnapshot | undefined,
  tx: Transaction,
): Promise<void> {
  if (!before && !log) return;
  if (before && log && sameVersion(before.log, log)) {
    const after = await readChronicleSource(race, participantId, log, tx);
    if (sameVersion(before.publicParticipant, after.publicParticipant) &&
        sameDocuments(before.records, after.records)) return;
  }
  throw new Error(`Chronicle ${participantId} changed during publication of race ${race.id}`);
}

function leaseExpiresAt() {
  return Timestamp.fromMillis(Date.now() + LEASE_MILLIS);
}

function clearLease() {
  return {
    chroniclesPublicationOwner: FieldValue.delete(),
    chroniclesPublicationExpiresAt: FieldValue.delete(),
  };
}

/** Trusted server operation. Publication and a competing call are coordinated by a race lease. */
export async function publishRaceChronicles(race: DocumentReference, taskId?: string) {
  const runId = randomUUID();
  const participants = race.collection("participants");
  const claim = await race.firestore.runTransaction(async (tx) => {
    const current = await tx.get(race);
    if (!canPublishRace(current)) return "not-due";
    if (current.get("chroniclesPublishedAt")) return "already-published";
    if (taskId && current.get("chroniclesTaskId") !== taskId) return "stale";
    const expires: unknown = current.get("chroniclesPublicationExpiresAt");
    if (expires instanceof Timestamp && expires.toMillis() > Date.now()) return "busy";
    const roster = await tx.get(participants);
    const deadline = raceDeadline(current, roster.docs);
    if (!deadlineHasPassed(deadline, Timestamp.now())) return "not-due";
    if (taskId && !deadline.isEqual(current.get("chroniclesTaskAt"))) return "stale";
    tx.update(race, {
      chroniclesEffectiveAt: deadline,
      chroniclesPublicationOwner: runId,
      chroniclesPublicationExpiresAt: leaseExpiresAt(),
    });
    return { raceTimeZone: current.get("timeZone"), roster: roster.docs };
  });
  if (typeof claim === "string") return claim;

  try {
    const logs = await chooseLogs(race);
    const participantIds: string[] = [];
    const staged = new Map<string, ChronicleVersion>();
    for (const participant of claim.roster) {
      const log = logs.get(participant.id);
      if (!log) continue;
      const source = await readChronicleSource(race, participant.id, log.doc);
      const snapshot = buildSnapshot(participant, source, claim.raceTimeZone);
      await race.firestore.runTransaction(async (tx) => {
        requireLease(await tx.get(race), runId);
        tx.set(race.collection(COLLECTION).doc(participant.id), { ...snapshot, runId });
        tx.update(race, { chroniclesPublicationExpiresAt: leaseExpiresAt() });
      });
      participantIds.push(participant.id);
      staged.set(participant.id, {
        log: versionOf(log.doc),
        publicParticipant: versionOf(source.publicParticipant),
        records: source.records.map(versionOf),
      });
    }
    await race.firestore.runTransaction(async (tx) => {
      const current = await tx.get(race);
      requireLease(current, runId);
      const latest = await tx.get(participants);
      const deadline = raceDeadline(current, latest.docs);
      if (!deadlineHasPassed(deadline, Timestamp.now()) ||
          (taskId && (current.get("chroniclesTaskId") !== taskId || !deadline.isEqual(current.get("chroniclesTaskAt")))) ||
          !sameDocuments(claim.roster, latest.docs) ||
          current.get("timeZone") !== claim.raceTimeZone) {
        throw new Error(`Race ${race.id} changed during chronicle publication`);
      }
      // Privileged writes can still change staged inputs. Re-read the staged inputs
      // in the transaction so the marker cannot expose an older generation of the records.
      const latestLogs = await chooseLogs(race, undefined, tx);
      for (let offset = 0; offset < latest.docs.length; offset += SOURCE_CHECK_BATCH_SIZE) {
        const batch = latest.docs.slice(offset, offset + SOURCE_CHECK_BATCH_SIZE);
        await Promise.all(batch.map(({ id }) =>
          checkChronicleVersion(race, id, staged.get(id), latestLogs.get(id)?.doc, tx)));
      }
      tx.set(publicChronicleDirectory(race), { runId, participantIds });
      tx.update(race, {
        ...clearLease(),
        chroniclesEffectiveAt: deadline,
        chroniclesPublicAt: deadline,
        chroniclesPublishedAt: FieldValue.serverTimestamp(),
        chroniclesPublishedRunId: runId,
        chroniclesDirectoryRunId: runId,
      });
    });
    return "published";
  } catch (publicationError) {
    try {
      await race.firestore.runTransaction(async (tx) => {
        const current = await tx.get(race);
        if (current.exists && current.get("chroniclesPublicationOwner") === runId) {
          tx.update(race, clearLease());
        }
      });
    } catch (cleanupError) {
      throw new AggregateError([publicationError, cleanupError], "Publication and lease cleanup failed", {
        cause: cleanupError,
      });
    }
    throw publicationError;
  }
}

/** The hourly sweep checks eligible races in bounded pages. One bad race does not block others. */
export async function publishDueRaceChronicles(
  db: Firestore,
  now = Timestamp.now(),
  reconcile?: (race: DocumentReference) => Promise<Timestamp | null>,
): Promise<void> {
  const races = db.collection("races")
    .where("status", "in", ["PUBLISHED", "CLOSED"])
    .limit(RACE_PAGE_SIZE);
  let page = await races.get();
  while (!page.empty) {
    for (const race of page.docs) {
      if (!canPublishRace(race)) continue;
      try {
        if (race.get("chroniclesPublishedAt")) {
          if (race.get("chroniclesDirectoryRunId") !== race.get("chroniclesPublishedRunId")) {
            await backfillChronicleDirectory(race.ref);
          }
        } else {
          if (reconcile) {
            try {
              if (!deadlineHasPassed(await reconcile(race.ref), now)) continue;
            } catch (error) {
              // Cloud Tasks may be unavailable. Still try the independent publication path.
              logger.error("Could not schedule race publication", { raceId: race.id, error });
            }
          }
          await publishRaceChronicles(race.ref);
        }
      } catch (error) {
        logger.error("publishChronicles: failed to publish race", { raceId: race.id, error });
      }
    }
    if (page.size < RACE_PAGE_SIZE) return;
    page = await races.startAfter(page.docs[page.size - 1]).get();
  }
}

/** Races published by an earlier scheduler can already have public snapshots. */
async function backfillChronicleDirectory(race: DocumentReference) {
  await race.firestore.runTransaction(async (tx) => {
    const current = await tx.get(race);
    const runId: unknown = current.get("chroniclesPublishedRunId");
    if (typeof runId !== "string" || current.get("chroniclesDirectoryRunId") === runId) return;
    const published = await tx.get(race.collection(COLLECTION).where("runId", "==", runId));
    tx.set(publicChronicleDirectory(race), { runId, participantIds: published.docs.map((doc) => doc.id) });
    tx.update(race, { chroniclesDirectoryRunId: runId });
  });
}

/** Trusted server operation for task 3.7, after the caller's arbiter access is checked. */
export async function republishChronicle(
  race: DocumentReference,
  participantId: string,
  requireAccess: (race: DocumentSnapshot) => void = () => {},
) {
  const current = await race.get();
  requireAccess(current);
  const [participant, logs] = await Promise.all([
    race.collection("participants").doc(participantId).get(),
    chooseLogs(race, participantId),
  ]);
  const runId: unknown = current.get("chroniclesPublishedRunId");
  if (typeof runId !== "string") return "not-published";
  const log = logs.get(participantId);
  const snapshot = participant.exists && log
    ? buildSnapshot(
      participant, await readChronicleSource(race, participantId, log.doc), current.get("timeZone"),
    ) : null;

  return race.firestore.runTransaction(async (tx) => {
    const latest = await tx.get(race);
    requireAccess(latest);
    if (!canPublishRace(latest) || latest.get("chroniclesPublishedRunId") !== runId) return "not-published";
    const published = race.collection(COLLECTION).doc(participantId);
    const directory = publicChronicleDirectory(race);
    const existingDirectory = await tx.get(directory);
    if (existingDirectory.get("runId") === runId) {
      tx.update(directory, {
        participantIds: snapshot ? FieldValue.arrayUnion(participantId) : FieldValue.arrayRemove(participantId),
      });
    } else {
      // A race can already have snapshots from the scheduler preceding the directory.
      const publishedInRun = await tx.get(race.collection(COLLECTION).where("runId", "==", runId));
      const participantIds = publishedInRun.docs.map((doc) => doc.id).filter((id) => id !== participantId);
      if (snapshot) participantIds.push(participantId);
      tx.set(directory, { runId, participantIds });
      tx.update(race, { chroniclesDirectoryRunId: runId });
    }
    if (!snapshot) {
      tx.delete(published);
      return "no-chronicle";
    }
    tx.set(published, { ...snapshot, runId });
    return "published";
  });
}
