import { initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";

const [flag, projectId, ...extra] = process.argv.slice(2);
if (flag !== "--project" || !projectId || extra.length) {
  throw new Error("Укажите явный ID проекта через --project.");
}
const db = getFirestore(initializeApp({ projectId }));
const crews = await db.collectionGroup("participants").get();
let prepared = 0;
let conflicts = 0;

for (const crew of crews.docs) {
  const race = crew.ref.parent.parent;
  if (race?.parent.path !== "races" || crew.get("chronicleReservationsReady") === true) continue;
  const reservation = crew.ref.collection("raceChronicle").doc("reservation");
  const chronicles = db.collection("logs").where("raceId", "==", race.id)
    .where("participantId", "==", crew.id).limit(2);
  const result = await db.runTransaction(async (transaction) => {
    const current = await transaction.get(crew.ref);
    if (!current.exists || current.get("chronicleReservationsReady") === true) return "skipped";
    const reserved = await transaction.get(reservation);
    const matches = await transaction.get(chronicles);
    const original = matches.docs[0];
    const memberUids = current.get("memberUids") ?? [];
    if (matches.size > 1 || (reserved.exists && reserved.get("logId") !== original?.id)
      || (original && !memberUids.includes(original.get("userId")))) {
      return "conflict";
    }
    if (original) {
      transaction.set(reservation, { logId: original.id, participantId: crew.id });
      transaction.update(original.ref, { chronicleReservationId: crew.id, memberUids });
    }
    transaction.update(crew.ref, { chronicleReservationsReady: true });
    return "prepared";
  });
  if (result === "conflict") {
    console.error(`Нужно согласовать оригинал хроники: ${crew.ref.path}`);
    conflicts++;
  }
  if (result === "prepared") prepared++;
}

console.log(`Подготовлено экипажей: ${prepared}. Конфликтов: ${conflicts}.`);
if (conflicts) process.exitCode = 1;
