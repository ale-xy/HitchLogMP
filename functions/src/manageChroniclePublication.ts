import { Timestamp, type DocumentSnapshot, type Firestore } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { calculatePublicationDeadline, resolvePublicationDeadline } from "./chroniclePublicationDeadline";
import { republishChronicle } from "./publishChronicles";

function documentId(data: unknown, name: string): string {
  if (typeof data !== "string" || !/^[A-Za-z0-9_-]{1,128}$/u.test(data)) {
    throw new HttpsError("invalid-argument", `Invalid ${name}`);
  }
  return data;
}

function requireArbiter(race: DocumentSnapshot, uid: string) {
  if (!race.exists || race.get("deleting") === true) {
    throw new HttpsError("not-found", "Race not found");
  }
  if (race.get("cancellation")) {
    throw new HttpsError("failed-precondition", "Race cancellation has started");
  }
  const arbiters: unknown = race.get("arbiters");
  if (!Array.isArray(arbiters) || !arbiters.includes(uid)) {
    throw new HttpsError("permission-denied", "Race arbiter access required");
  }
}

function milliseconds(value: unknown): number | null {
  return value instanceof Timestamp ? value.toMillis() : null;
}

export async function manageChroniclePublication(db: Firestore, uid: string | undefined, input: unknown) {
  if (!uid) throw new HttpsError("unauthenticated", "Sign in as a race arbiter");
  if (input == null || typeof input !== "object") {
    throw new HttpsError("invalid-argument", "Expected publication request");
  }
  const data = input as Record<string, unknown>;
  const race = db.collection("races").doc(documentId(data.raceId, "raceId"));

  if (data.action === "republish") {
    const participantId = documentId(data.participantId, "participantId");
    const outcome = await republishChronicle(race, participantId, (snapshot) => requireArbiter(snapshot, uid));
    if (outcome !== "published") {
      throw new HttpsError("failed-precondition", outcome === "not-published"
        ? "Race chronicles have not been published" : "No chronicle to publish");
    }
    return { published: true };
  }

  if (data.action !== "get" && data.action !== "schedule") {
    throw new HttpsError("invalid-argument", "Unknown publication action");
  }
  let scheduled: Timestamp | null = null;
  if (data.action === "schedule") {
    if (typeof data.publishAt !== "number" || !Number.isSafeInteger(data.publishAt) ||
        data.publishAt < 0 || data.publishAt > 253_402_300_799_999) {
      throw new HttpsError("invalid-argument", "Invalid publication time");
    }
    scheduled = Timestamp.fromMillis(data.publishAt);
  }

  return db.runTransaction(async (tx) => {
    const current = await tx.get(race);
    requireArbiter(current, uid);
    const publishedAt = milliseconds(current.get("chroniclesPublishedAt"));
    const explicit = current.get("chroniclesPublicAt");
    if (publishedAt !== null) {
      if (scheduled) throw new HttpsError("failed-precondition", "Race chronicles have already been published");
      return { calculatedAt: null, scheduledAt: milliseconds(explicit), publishedAt };
    }

    const participants = await tx.get(race.collection("participants"));
    const calculated = calculatePublicationDeadline(
      current.get("startAt"), current.get("kind"), current.get("legend"),
      participants.docs.map((participant) => participant.data()),
    );
    if (scheduled) {
      if (calculated !== null && scheduled.toMillis() < calculated.toMillis()) {
        throw new HttpsError("invalid-argument", "Publication time must be at or after the calculated deadline");
      }
      tx.update(race, { chroniclesPublicAt: scheduled, chroniclesEffectiveAt: scheduled });
    }
    return {
      calculatedAt: milliseconds(calculated),
      scheduledAt: milliseconds(resolvePublicationDeadline(calculated, scheduled ?? explicit)),
      publishedAt: null,
    };
  });
}
