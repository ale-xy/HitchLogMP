import type { Firestore } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";

export async function grantOrganizer(
  db: Firestore, uid: string | undefined, provider: string | undefined,
  data: { code?: unknown; targetUid?: unknown } | null,
) {
  if (!uid) throw new HttpsError("unauthenticated", "Sign in required");
  if (!provider || provider === "anonymous") {
    throw new HttpsError("permission-denied", "Permanent account required");
  }
  const code = typeof data?.code === "string" ? data.code.replace(/[\s-]/g, "").toUpperCase() : "";
  const target = data?.targetUid;
  if (!/^[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{8}$/.test(code) ||
      typeof target !== "string" || !target || target.length > 128 ||
      target.includes("/") || target === "." || target === "..") {
    throw new HttpsError("invalid-argument", "Invalid account or code");
  }
  return db.runTransaction(async (tx) => {
    const caller = await tx.get(db.collection("roles").doc(uid));
    if (caller.get("organizer") !== true) {
      throw new HttpsError("permission-denied", "Organizer required");
    }
    const mapping = await tx.get(db.collection("userCodes").doc(code));
    if (mapping.get("uid") !== target ||
        (await tx.get(db.collection("users").doc(target))).get("inviteCode") !== code) {
      throw new HttpsError("failed-precondition", "Repeat account lookup");
    }
    tx.set(db.collection("roles").doc(target), { organizer: true }, { merge: true });
    return { organizer: true };
  });
}
