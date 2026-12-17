import { randomBytes } from "node:crypto";
import {
  FieldPath,
  Timestamp,
  type DocumentData,
  type DocumentReference,
  type Firestore,
  type Transaction,
} from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import {
  LINK_TOKEN_FORMAT,
  MAX_CHRONICLE_VIEWERS,
  canManageChronicleSharing,
  chronicleCanBeShared,
  chronicleShareScope,
  isSameChronicleShareScope,
  isShareMode,
  publicLabel,
  sharedChronicleProjection,
  type ChronicleShareMode,
} from "./chronicleSharePolicy";

const INVITE_CODE_FORMAT = /^[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{8}$/;
const MAX_SHARE_LIST_SIZE = 50;
const MAX_SHARE_RESPONSE_BYTES = 900 * 1024;
const MAX_SCANNED_RECORDS = 2_000;

interface Viewer {
  uid: string;
  displayName: string;
  canEdit: boolean;
}

function documentId(value: unknown): string {
  if (typeof value !== "string" || value.length === 0 || value.length > 128 ||
      value.includes("/") || value === "." || value === "..") {
    throw new HttpsError("invalid-argument", "Invalid document identifier");
  }
  return value;
}

function unavailable(): never {
  throw new HttpsError("not-found", "Shared chronicle is unavailable");
}

function viewerUid(uid: string | undefined): string {
  if (!uid) throw new HttpsError("unauthenticated", "Sign in to manage or view named shares");
  return uid;
}

function shareRef(db: Firestore, logId: string) {
  return db.collection("chronicleShares").doc(logId);
}

function linkRef(db: Firestore, token: string) {
  return db.collection("chronicleShareLinks").doc(token);
}

function storedToken(value: unknown): string | null {
  return typeof value === "string" && LINK_TOKEN_FORMAT.test(value) ? value : null;
}

function supportsEditors(log: DocumentData): boolean {
  return !log.raceId && !log.participantId && log.creationTime instanceof Timestamp;
}

function invitedViewers(share: DocumentData | undefined, log: DocumentData): Viewer[] {
  if (share?.mode !== "USERS" || !Array.isArray(share.viewers)) return [];
  const editors = supportsEditors(log) && Array.isArray(share.editorUids) ? share.editorUids : [];
  return share.viewers.map(({ uid, displayName }: Viewer) => ({
    uid, displayName, canEdit: editors.includes(uid),
  }));
}

async function loadChronicle(tx: Transaction, log: DocumentReference) {
  const data = (await tx.get(log)).data();
  if (!data) unavailable();
  const race = data.raceId ? log.firestore.collection("races").doc(documentId(data.raceId)) : null;
  const raceData = race ? (await tx.get(race)).data() : undefined;
  const canShare = chronicleCanBeShared(data, raceData, Timestamp.now());
  return { data, race, raceData, canShare };
}

async function manageShare(
  db: Firestore,
  caller: string,
  input: Record<string, unknown>,
  action: "settings" | "setMode" | "findViewer" | "addViewer" | "removeViewer",
) {
  const logId = documentId(input.logId);
  const log = db.collection("logs").doc(logId);
  const settings = shareRef(db, logId);
  const tokenCandidate = randomBytes(32).toString("base64url");
  return db.runTransaction(async (tx) => {
    const { data, race, canShare } = await loadChronicle(tx, log);
    const crew = race
      ? (await tx.get(race.collection("participants").doc(documentId(data.participantId)))).data()
      : undefined;
    if (!canManageChronicleSharing(data, crew, caller)) {
      throw new HttpsError("permission-denied", "Chronicle owner access required");
    }

    const logInfo = { name: publicLabel(data.name), isRace: race !== null };
    const stored = (await tx.get(settings)).data();
    const current = isSameChronicleShareScope(stored?.scope, data) ? stored : undefined;
    let mode: ChronicleShareMode = isShareMode(current?.mode) ? current.mode : "PRIVATE";
    let viewers = invitedViewers(current, data);
    const oldToken = storedToken(stored?.linkToken);
    const currentToken = storedToken(current?.linkToken);
    if (action === "settings") {
      if (stored && !current) {
        if (oldToken) tx.delete(linkRef(db, oldToken));
        tx.delete(settings);
      }
      return {
        ...logInfo, mode: canShare ? mode : "PRIVATE", canShare, viewers: canShare && mode === "USERS" ? viewers : [],
        linkToken: canShare && mode === "LINK" ? currentToken : null,
      };
    }

    if (action === "setMode") {
      if (!isShareMode(input.mode)) throw new HttpsError("invalid-argument", "Unknown sharing mode");
      mode = input.mode;
    }
    if (!canShare && mode !== "PRIVATE") {
      throw new HttpsError("failed-precondition", "Race chronicles can be shared after the race ends");
    }

    if (action === "findViewer" || action === "addViewer") {
      if (mode !== "USERS" || typeof input.code !== "string" || input.code.length > 64) {
        throw new HttpsError("invalid-argument", "Invalid invite code or share mode");
      }
      const code = input.code.replace(/[\s-]/gu, "").toUpperCase();
      if (!INVITE_CODE_FORMAT.test(code)) throw new HttpsError("invalid-argument", "Invalid invite code");
      const match = (await tx.get(db.collection("userCodes").doc(code))).data();
      const uid: unknown = match?.uid;
      if (typeof uid !== "string") throw new HttpsError("not-found", "Invite code not found");
      if (data.userId === uid || (Array.isArray(crew?.memberUids) && crew.memberUids.includes(uid))) {
        throw new HttpsError("invalid-argument", "Chronicle owner and crew already have access");
      }
      const existing = viewers.find((viewer) => viewer.uid === uid);
      const displayName = publicLabel(match?.displayName).trim();
      if (!displayName && (action === "findViewer" || input.viewerUid != null)) {
        throw new HttpsError("failed-precondition", "Invitee must have a display name");
      }
      if (action === "findViewer") return { uid, displayName, canEdit: existing?.canEdit ?? false };
      if (input.viewerUid != null && documentId(input.viewerUid) !== uid) {
        throw new HttpsError("failed-precondition", "Invite code has changed");
      }
      if (input.canEdit != null && typeof input.canEdit !== "boolean") {
        throw new HttpsError("invalid-argument", "Invalid editor permission");
      }
      const canEdit = input.canEdit === true;
      if (canEdit && (input.viewerUid !== uid || !supportsEditors(data))) {
        throw new HttpsError("failed-precondition", "Editing requires a confirmed viewer and a personal chronicle");
      }
      const viewer = { uid, displayName, canEdit };
      if (existing) {
        viewers = viewers.map((entry) => entry.uid === uid ? viewer : entry);
      } else {
        if (viewers.length >= MAX_CHRONICLE_VIEWERS) {
          throw new HttpsError("resource-exhausted", "Too many chronicle viewers");
        }
        viewers.push(viewer);
      }
    }
    if (action === "removeViewer") {
      const uid = documentId(input.viewerUid);
      viewers = viewers.filter((viewer) => viewer.uid !== uid);
    }

    const linkToken = mode === "LINK" ? currentToken ?? tokenCandidate : null;
    if (oldToken && oldToken !== linkToken) tx.delete(linkRef(db, oldToken));
    if (linkToken && oldToken !== linkToken) tx.create(linkRef(db, linkToken), { logId });
    const activeViewers = mode === "USERS" ? viewers : [];
    tx.set(settings, {
      scope: chronicleShareScope(data), mode, linkToken, viewers: activeViewers,
      editorUids: activeViewers.filter((viewer) => viewer.canEdit).map((viewer) => viewer.uid),
      viewerUids: activeViewers.map((viewer) => viewer.uid),
    });
    return { ...logInfo, mode, canShare, viewers: activeViewers, linkToken };
  });
}

async function sharedMetadata(tx: Transaction, data: DocumentData, db: Firestore) {
  const ownerProfile = typeof data.userId === "string" && data.userId
    ? (await tx.get(db.collection("users").doc(documentId(data.userId)))).data()
    : undefined;
  return {
    name: publicLabel(data.name),
    creationTime: data.creationTime instanceof Timestamp ? data.creationTime.toMillis() : null,
    ownerName: publicLabel(ownerProfile?.displayName),
    isRace: typeof data.raceId === "string" && data.raceId !== "",
  };
}

async function readShare(db: Firestore, uid: string | undefined, input: Record<string, unknown>, summary: boolean) {
  const token = storedToken(input.token);
  if (input.token != null && token === null) unavailable();
  const caller = token ? null : viewerUid(uid);
  return db.runTransaction(async (tx) => {
    const link = token ? (await tx.get(linkRef(db, token))).data() : undefined;
    if (token && !link) unavailable();
    const logId = documentId(token ? link?.logId : input.logId);
    const settings = (await tx.get(shareRef(db, logId))).data();
    if (token
      ? settings?.mode !== "LINK" || settings.linkToken !== token
      : settings?.mode !== "USERS" || !Array.isArray(settings.viewerUids) || !settings.viewerUids.includes(caller)) {
      unavailable();
    }
    const log = db.collection("logs").doc(logId);
    const { data, raceData, canShare } = await loadChronicle(tx, log);
    if (!canShare || !isSameChronicleShareScope(settings?.scope, data)) unavailable();
    const viewer = invitedViewers(settings, data).find((entry) => entry.uid === caller);
    if (!token && !viewer) unavailable();
    const metadata = await sharedMetadata(tx, data, db);
    if (summary) return { ...metadata, canEdit: viewer?.canEdit ?? false, raceName: publicLabel(raceData?.name) };
    const records = await tx.get(log.collection("records").orderBy("timestamp").limit(MAX_SCANNED_RECORDS + 1));
    if (records.size > MAX_SCANNED_RECORDS) {
      throw new HttpsError("resource-exhausted", "Shared chronicle is too large");
    }
    const response = {
      ...sharedChronicleProjection(data, records.docs.map((snapshot) => snapshot.data())),
      ...metadata,
    };
    if (Buffer.byteLength(JSON.stringify(response)) > MAX_SHARE_RESPONSE_BYTES) {
      throw new HttpsError("resource-exhausted", "Shared chronicle is too large");
    }
    return response;
  }, { readOnly: true });
}

async function listShares(db: Firestore, uid: string, after: unknown) {
  const startsAfter = after == null ? null : documentId(after);
  return db.runTransaction(async (tx) => {
    const shares = db.collection("chronicleShares").where("viewerUids", "array-contains", uid)
      .orderBy(FieldPath.documentId()).limit(MAX_SHARE_LIST_SIZE + 1);
    const page = await tx.get(startsAfter ? shares.startAfter(startsAfter) : shares);
    const visible = page.docs.slice(0, MAX_SHARE_LIST_SIZE);
    const items = await Promise.all(visible.map(async (share) => {
      const sharing = share.data();
      if (sharing.mode !== "USERS") return null;
      const log = db.collection("logs").doc(share.id);
      const logData = (await tx.get(log)).data();
      if (!logData || !isSameChronicleShareScope(sharing.scope, logData)) return null;
      const viewer = invitedViewers(sharing, logData).find((entry) => entry.uid === uid);
      if (!viewer) return null;
      const race = logData.raceId
        ? (await tx.get(db.collection("races").doc(documentId(logData.raceId)))).data() : undefined;
      if (!chronicleCanBeShared(logData, race, Timestamp.now())) return null;
      return {
        logId: share.id, canEdit: viewer.canEdit,
        ...(await sharedMetadata(tx, logData, db)), raceName: publicLabel(race?.name),
      };
    }));
    return {
      items: items.filter((item) => item !== null),
      nextCursor: page.size > MAX_SHARE_LIST_SIZE ? visible[visible.length - 1].id : null,
    };
  }, { readOnly: true });
}

export async function manageChronicleSharing(db: Firestore, uid: string | undefined, payload: unknown) {
  if (payload == null || typeof payload !== "object" || Array.isArray(payload)) {
    throw new HttpsError("invalid-argument", "Expected a chronicle sharing request");
  }
  const input = payload as Record<string, unknown>;
  const action = input.action;
  if (action === "read" || action === "summary") return readShare(db, uid, input, action === "summary");
  if (action === "list") return listShares(db, viewerUid(uid), input.after);
  if (action === "settings" || action === "setMode" ||
      action === "findViewer" || action === "addViewer" || action === "removeViewer") {
    return manageShare(db, viewerUid(uid), input, action);
  }
  throw new HttpsError("invalid-argument", "Unknown sharing action");
}
