import { randomUUID } from "node:crypto";
import { Timestamp, type DocumentReference } from "firebase-admin/firestore";
import * as logger from "firebase-functions/logger";
import { canPublishRace, raceDeadline } from "./publishChronicles";

export type PublicationTask = { raceId: string; taskId: string };
export interface PublicationQueue {
  enqueue(data: PublicationTask, options: { id: string; scheduleTime: Date; dispatchDeadlineSeconds: number }): Promise<void>;
  delete(id: string): Promise<void>;
}

const HORIZON = 30 * 86400_000;

// Removing obsolete tasks is best effort. The publication transaction rejects their IDs.
export async function discardTask(queue: PublicationQueue, id: unknown) {
  if (typeof id !== "string") return;
  try {
    await queue.delete(id);
  } catch (error) {
    logger.warn("Could not remove obsolete publication task", { id, error });
  }
}

export async function reconcilePublication(race: DocumentReference, queue: PublicationQueue, now = Date.now()) {
  const plan = await race.firestore.runTransaction(async (tx) => {
    const current = await tx.get(race);
    if (!current.exists) return null;
    const published = current.get("chroniclesPublishedAt");
    const deadline = !published && canPublishRace(current)
      ? raceDeadline(current, (await tx.get(race.collection("participants"))).docs) : null;
    const previous: string | null = current.get("chroniclesTaskId") ?? null;
    const at = deadline && deadline.toMillis() <= now + HORIZON ? deadline : null;
    const reuse = previous && at && at.isEqual(current.get("chroniclesTaskAt"));
    const id = at ? (reuse ? previous : randomUUID()) : null;
    const pending = !!id && (!reuse || current.get("chroniclesTaskPending") === true);
    const effective = published ? current.get("chroniclesPublicAt") ?? null : deadline;
    const stored = current.get("chroniclesEffectiveAt") ?? null;
    if (id !== previous || (effective ? !effective.isEqual(stored) : stored !== null)) {
      tx.update(race, {
        chroniclesEffectiveAt: effective, chroniclesTaskId: id,
        chroniclesTaskAt: at, chroniclesTaskPending: pending,
      });
    }
    return { deadline, previous, id, pending };
  });
  if (!plan) return null;
  const { deadline, previous, id, pending } = plan;
  if (previous !== id) await discardTask(queue, previous);
  if (id && pending && deadline) {
    // Persist the ID before enqueue. A retry after a crash can safely submit the same ID.
    try {
      await queue.enqueue({ raceId: race.id, taskId: id }, {
        id, scheduleTime: new Date(Math.max(now, Math.ceil(deadline.toMillis()))), dispatchDeadlineSeconds: 540,
      });
    } catch (error) {
      if ((error as { code?: string }).code !== "functions/task-already-exists") throw error;
    }
    const obsolete = await race.firestore.runTransaction(async (tx) => {
      const latest = await tx.get(race);
      if (latest.get("chroniclesTaskId") !== id) return true;
      if (latest.get("chroniclesTaskPending")) tx.update(race, { chroniclesTaskPending: false });
      return false;
    });
    if (obsolete) await discardTask(queue, id);
  }
  return deadline;
}
