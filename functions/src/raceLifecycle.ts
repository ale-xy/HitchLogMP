import { FieldValue, type DocumentReference, type DocumentSnapshot } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";

type Action = "count" | "cancel" | "delete";

function requireOwner(race: DocumentSnapshot, uid: string) {
  if (!race.exists) throw new HttpsError("not-found", "Race not found");
  if (race.get("createdBy") !== uid) throw new HttpsError("permission-denied", "Only the creator can manage the race lifecycle");
}

export async function manageRace(race: DocumentReference, uid: string, action: Action) {
  const db = race.firestore;
  const linked = db.collection("logs").where("raceId", "==", race.id);
  const publicRace = db.collection("publicRaces").doc(race.id);

  if (action === "count") {
    requireOwner(await race.get(), uid);
    return (await linked.count().get()).data().count;
  }

  const proceed = await db.runTransaction(async (tx) => {
    const current = await tx.get(race);
    if (!current.exists && action === "delete") return false;
    requireOwner(current, uid);
    const cancellation = current.get("cancellation");
    if (action === "delete") {
      if (cancellation === "IN_PROGRESS" || !(await tx.get(linked.limit(1))).empty) {
        throw new HttpsError("failed-precondition", "Race still has linked chronicles or cancellation is in progress");
      }
      tx.update(race, { deleting: true, publicPage: false });
    } else {
      if (current.get("deleting")) throw new HttpsError("failed-precondition", "Race deletion is in progress");
      if (cancellation === "COMPLETED") return false;
      tx.update(race, {
        cancellation: "IN_PROGRESS",
        publicPage: false,
        participantsPublishOwner: FieldValue.delete(),
        participantsPublishLeaseUntil: FieldValue.delete(),
        chroniclesPublicationOwner: FieldValue.delete(),
        chroniclesPublicationExpiresAt: FieldValue.delete(),
        chroniclesPublishedRunId: FieldValue.delete(),
      });
    }
    tx.delete(publicRace);
    return true;
  });
  if (!proceed) return 0;

  if (action === "delete") {
    // The race remains fenced during cleanup and stays available for retries.
    for (const collection of await race.listCollections()) await db.recursiveDelete(collection);
    await race.delete();
    return 0;
  }

  for (;;) {
    const page = await linked.limit(50).get();
    if (page.empty) break;
    for (const log of page.docs) {
      await db.runTransaction(async (tx) => {
        const currentRace = await tx.get(race);
        if (currentRace.get("cancellation") !== "IN_PROGRESS") return;
        const currentLog = await tx.get(log.ref);
        if (currentLog.get("raceId") !== race.id) return;
        const participantId: unknown = currentLog.get("participantId");
        const reservation = typeof participantId === "string" && participantId && !participantId.includes("/")
          ? race.collection("participants").doc(participantId).collection("raceChronicle").doc("reservation")
          : null;
        const reserved = reservation && await tx.get(reservation);
        // Same field-level transition as the crew ownership operation in 3.11.
        // A legacy log may lack a reservation, or another log may own the crew's slot.
        tx.update(log.ref, {
          raceId: "",
          // A legacy attachment can predate the reset marker. Never revive an old personal grant.
          sharingResetAt: FieldValue.serverTimestamp(),
          participantId: FieldValue.delete(),
          chronicleReservationId: FieldValue.delete(),
          memberUids: FieldValue.delete(),
        });
        if (reserved && reserved.get("logId") === log.id) tx.delete(reserved.ref);
      });
    }
  }

  await db.runTransaction(async (tx) => {
    const current = await tx.get(race);
    if (current.get("cancellation") === "IN_PROGRESS") tx.update(race, { cancellation: "COMPLETED" });
  });
  return 0;
}
