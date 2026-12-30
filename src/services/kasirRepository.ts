import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  onSnapshot,
  orderBy,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
  type DocumentData,
  type QueryConstraint,
  type Timestamp,
} from "firebase/firestore";
import { firebaseAuth, firestoreDb } from "../firebase/config";
import type {
  AccessRole,
  BulkStoreDraft,
  DailySaleEntry,
  DailySaleItemDraft,
  DiscountScheme,
  EntryStatus,
  MovementStatus,
  MovementType,
  ProductCategory,
  SalesChannel,
  StockBucket,
  StockMovement,
  StockMovementItemDraft,
  StoreOutlet,
  SyncState,
  UserProfile,
  WorkspaceRole,
  WorkspaceSession,
} from "../types/models";
import {
  APP_OWNER_EMAIL,
  DEFAULT_STORE_NAME,
  MAX_ASSIGNED_STORES,
  defaultDiscountSchemes,
  formatDiscountLabel,
  isReturnMovementType,
  normalizeGarmentSize,
  parseMovementStatus,
  parseMovementType,
  parseSalesChannel,
} from "../types/models";
import {
  extractManualSjReference,
  formatSjWithNote,
  parseDateKeyParts,
  parseLongInput,
  splitSjAndNote,
} from "../utils/formatters";
import { isWarehouseEntityId } from "../utils/analytics";
import {
  buildStoreAddressMeta,
  mergeStoresWithAddressCache,
  removeStoreAddressCacheEntry,
  saveStoreAddressCacheEntry,
} from "./storeAddressService";

const VALID_ID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;

function requireUser() {
  const user = firebaseAuth.currentUser;
  if (!user) throw new Error("Silakan masuk dengan akun Google terlebih dahulu.");
  return user;
}

function tsToMs(raw: unknown): number {
  if (!raw) return 0;
  if (typeof (raw as Timestamp).toMillis === "function") {
    return (raw as Timestamp).toMillis();
  }
  return 0;
}

function parseStoreIdList(raw: unknown): string[] {
  if (typeof raw === "string") {
    const clean = raw.trim();
    return clean ? [clean] : [];
  }
  if (Array.isArray(raw)) {
    return Array.from(
      new Set(
        raw
          .filter((x): x is string => typeof x === "string")
          .map((x) => x.trim())
          .filter(Boolean)
      )
    ).slice(0, MAX_ASSIGNED_STORES);
  }
  return [];
}

function parseSpgStoreMap(raw: unknown): Record<string, string[]> {
  if (!raw || typeof raw !== "object") return {};
  const res: Record<string, string[]> = {};
  for (const [k, v] of Object.entries(raw as Record<string, unknown>)) {
    const key = k.trim().toLowerCase();
    const list = parseStoreIdList(v);
    if (key && list.length > 0) res[key] = list;
  }
  return res;
}

function parseAccessRole(raw: unknown): AccessRole {
  const up = typeof raw === "string" ? raw.trim().toUpperCase() : "";
  if (up === "GUDANG") return "GUDANG";
  if (up === "SPV") return "SPV";
  return "SPG";
}

function parseSpgRoleMap(raw: unknown): Record<string, AccessRole> {
  if (!raw || typeof raw !== "object") return {};
  const res: Record<string, AccessRole> = {};
  for (const [k, v] of Object.entries(raw as Record<string, unknown>)) {
    const key = k.trim().toLowerCase();
    if (key && typeof v === "string") res[key] = parseAccessRole(v);
  }
  return res;
}

async function sha256Hex(input: string): Promise<string> {
  const buf = new TextEncoder().encode(input);
  const hash = await crypto.subtle.digest("SHA-256", buf);
  return Array.from(new Uint8Array(hash))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function mapProfile(id: string, d: DocumentData): UserProfile {
  return {
    id,
    userId: String(d.userId || id),
    storeName: String(d.storeName || DEFAULT_STORE_NAME),
    displayName: String(d.displayName || ""),
    dailyTarget: Number(d.dailyTarget || 0),
    ramayanaNote: String(d.ramayanaNote || ""),
    matahariNote: String(d.matahariNote || ""),
    ownerEmail: String(d.ownerEmail || APP_OWNER_EMAIL),
    spgEmails: Array.isArray(d.spgEmails)
      ? d.spgEmails.filter((x): x is string => typeof x === "string")
      : [],
    spgStoreIdsMap: parseSpgStoreMap(d.spgStoreMap),
    spgRoleIdsMap: parseSpgRoleMap(d.spgRoleMap),
    gudangInitialStock: Number(d.gudangInitialStock || 0),
  };
}

function mapStore(id: string, d: DocumentData): StoreOutlet {
  return {
    id,
    userId: String(d.userId || ""),
    channel: parseSalesChannel(d.channel),
    name: String(d.name || ""),
    storeCode: String(d.storeCode || ""),
    address: String(d.address || ""),
    expeditionDefault: String(d.expeditionDefault || ""),
    spgName: String(d.spgName || ""),
    city: String(d.city || ""),
    contactEmail: String(d.contactEmail || ""),
    contactPhone: String(d.contactPhone || ""),
    initialStock: Number(d.initialStock || 0),
    initialStockRegular: Number(d.initialStockRegular || 0),
    initialStockNew: Number(d.initialStockNew || 0),
    targetRevenue: Number(d.targetRevenue || 0),
    targetQty: Number(d.targetQty || 0),
    active: d.active !== false,
    updatedAtMs: tsToMs(d.updatedAt),
  };
}

function mapMovement(id: string, d: DocumentData): StockMovement {
  return {
    id,
    userId: String(d.userId || ""),
    storeId: String(d.storeId || ""),
    storeName: String(d.storeName || ""),
    channel: parseSalesChannel(d.channel),
    dateKey: String(d.dateKey || ""),
    year: Number(d.year || 2026),
    monthIndex: Number(d.monthIndex || 12),
    type: parseMovementType(d.type),
    sku: String(d.sku || ""),
    size: String(d.size || ""),
    stockBucket: String(d.stockBucket || ""),
    qty: Number(d.qty || 0),
    counterpartStoreId: String(d.counterpartStoreId || ""),
    counterpartStoreName: String(d.counterpartStoreName || ""),
    productCategory: String(d.productCategory || ""),
    unitPrice: Number(d.unitPrice || 0),
    subtotal: Number(d.subtotal || 0),
    note: String(d.note || ""),
    status: String(d.status || ""),
    quantitySent: Number(d.quantitySent || 0),
    quantityReceived: Number(d.quantityReceived || 0),
    previousStock: Number(d.previousStock || 0),
    finalStock: Number(d.finalStock || 0),
    referenceNo: String(d.referenceNo || ""),
    sentBy: String(d.sentBy || ""),
    confirmedBy: String(d.confirmedBy || ""),
    confirmationNote: String(d.confirmationNote || ""),
    pairedTransferOutId: String(d.pairedTransferOutId || ""),
    submittedByEmail: String(d.submittedByEmail || ""),
    createdAtMs: tsToMs(d.createdAt),
    updatedAtMs: tsToMs(d.updatedAt),
  };
}

function mapDailySale(id: string, d: DocumentData): DailySaleEntry {
  return {
    id,
    userId: String(d.userId || ""),
    channel: parseSalesChannel(d.channel),
    storeId: String(d.storeId || ""),
    storeName: String(d.storeName || ""),
    spgName: String(d.spgName || ""),
    dateKey: String(d.dateKey || ""),
    year: Number(d.year || 2026),
    monthIndex: Number(d.monthIndex || 12),
    qty: Number(d.qty || 0),
    unitPrice: Number(d.unitPrice || 0),
    discountLabel: String(d.discountLabel || ""),
    discountAmount: Number(d.discountAmount || 0),
    productCategory: String(d.productCategory || "COUNTER"),
    stockBucket: String(d.stockBucket || ""),
    revenue: Number(d.revenue || 0),
    status: d.status === "PRJ" ? "PRJ" : "ACTUAL",
    note: String(d.note || ""),
    submittedByEmail: String(d.submittedByEmail || ""),
    createdAtMs: tsToMs(d.createdAt),
  };
}

function mapDiscount(id: string, d: DocumentData): DiscountScheme {
  return {
    id,
    userId: String(d.userId || ""),
    label: String(d.label || ""),
    firstPct: Number(d.firstPct || 0),
    secondPct: Number(d.secondPct || 0),
    description: String(d.description || ""),
    active: d.active !== false,
    sortOrder: Number(d.sortOrder || 0),
    isDefault: Boolean(d.isDefault),
    updatedByEmail: String(d.updatedByEmail || ""),
  };
}

export async function resolveWorkspace(): Promise<WorkspaceSession> {
  const user = firebaseAuth.currentUser;
  if (!user) {
    return {
      role: "UNAUTHORIZED",
      workspaceOwnerUid: "",
      ownerEmail: APP_OWNER_EMAIL,
      userEmail: "",
      assignedStoreIds: [],
      reason: "Sesi Google belum aktif.",
    };
  }
  const emailLower = (user.email ?? "").trim().toLowerCase();
  if (!emailLower) {
    return {
      role: "UNAUTHORIZED",
      workspaceOwnerUid: "",
      ownerEmail: APP_OWNER_EMAIL,
      userEmail: "",
      assignedStoreIds: [],
      reason: "Akun Google tidak memiliki alamat email yang valid.",
    };
  }
  if (!user.emailVerified) {
    return {
      role: "UNAUTHORIZED",
      workspaceOwnerUid: "",
      ownerEmail: APP_OWNER_EMAIL,
      userEmail: emailLower,
      assignedStoreIds: [],
      reason: "Email Google Anda belum terverifikasi.",
    };
  }
  if (emailLower === APP_OWNER_EMAIL) {
    return {
      role: "OWNER",
      workspaceOwnerUid: user.uid,
      ownerEmail: APP_OWNER_EMAIL,
      userEmail: emailLower,
      assignedStoreIds: [],
    };
  }

  const snap = await getDocs(
    query(collection(firestoreDb, "spg_invites"), where("spgEmail", "==", emailLower))
  );
  const validInvite = snap.docs.find((docSnap) => {
    const d = docSnap.data();
    const ownerUid = String(d.ownerUid || "");
    const ownerEmail = String(d.ownerEmail || "").toLowerCase();
    return ownerUid !== "" && (ownerEmail === "" || ownerEmail === APP_OWNER_EMAIL);
  });
  if (!validInvite) {
    return {
      role: "UNAUTHORIZED",
      workspaceOwnerUid: "",
      ownerEmail: APP_OWNER_EMAIL,
      userEmail: emailLower,
      assignedStoreIds: [],
      reason: `Email ${emailLower} belum terdaftar sebagai SPG/SPV atau Gudang di IE-BE Sales.`,
    };
  }
  const invData = validInvite.data();
  const ownerUid = String(invData.ownerUid || "");
  const inviteStoreIds = parseStoreIdList(invData.assignedStoreIds);
  const fallbackStoreIds =
    inviteStoreIds.length > 0 ? inviteStoreIds : parseStoreIdList(invData.assignedStoreId);

  let profileData: DocumentData | null = null;
  try {
    const pSnap = await getDoc(doc(firestoreDb, "users", ownerUid));
    if (pSnap.exists()) profileData = pSnap.data();
  } catch {
    profileData = null;
  }

  const mapStoreIds = profileData ? parseSpgStoreMap(profileData.spgStoreMap)[emailLower] ?? [] : [];
  const resolvedStoreIds = mapStoreIds.length > 0 ? mapStoreIds : fallbackStoreIds;
  const mapRole = profileData ? parseSpgRoleMap(profileData.spgRoleMap)[emailLower] : undefined;
  const inviteRole = invData.role ? parseAccessRole(invData.role) : undefined;
  const resolvedAccessRole = mapRole ?? inviteRole ?? "SPG";
  const role: WorkspaceRole =
    resolvedAccessRole === "GUDANG" ? "GUDANG" : resolvedAccessRole === "SPV" ? "SPV" : "SPG";

  return {
    role,
    workspaceOwnerUid: ownerUid,
    ownerEmail: APP_OWNER_EMAIL,
    userEmail: emailLower,
    assignedStoreIds: resolvedStoreIds,
  };
}

export function subscribeProfile(
  ownerUid: string,
  onData: (profile: UserProfile | null) => void,
  onError: (err: Error) => void
) {
  return onSnapshot(
    doc(firestoreDb, "users", ownerUid),
    { includeMetadataChanges: true },
    (snap) => onData(snap.exists() ? mapProfile(snap.id, snap.data()) : null),
    (err) => onError(err)
  );
}

export function subscribeStores(
  ownerUid: string,
  assignedStoreIds: string[],
  onData: (stores: StoreOutlet[]) => void,
  onError: (err: Error) => void
) {
  const cleanIds = Array.from(new Set(assignedStoreIds.map((s) => s.trim()).filter(Boolean))).slice(
    0,
    MAX_ASSIGNED_STORES
  );
  if (cleanIds.length === 0) {
    return onSnapshot(
      collection(firestoreDb, "users", ownerUid, "stores"),
      { includeMetadataChanges: true },
      (snap) => {
        const list = snap.docs
          .map((d) => mapStore(d.id, d.data()))
          .sort((a, b) => a.channel.localeCompare(b.channel) || a.name.toLowerCase().localeCompare(b.name.toLowerCase()));
        onData(mergeStoresWithAddressCache(ownerUid, list));
      },
      (err) => onError(err)
    );
  }
  const mapById = new Map<string, StoreOutlet | null>();
  const unsubs = cleanIds.map((id) =>
    onSnapshot(
      doc(firestoreDb, "users", ownerUid, "stores", id),
      { includeMetadataChanges: true },
      (snap) => {
        mapById.set(id, snap.exists() ? mapStore(snap.id, snap.data()) : null);
        const merged = Array.from(mapById.values())
          .filter((x): x is StoreOutlet => x !== null)
          .sort((a, b) => a.channel.localeCompare(b.channel) || a.name.toLowerCase().localeCompare(b.name.toLowerCase()));
        onData(mergeStoresWithAddressCache(ownerUid, merged));
      },
      (err) => onError(err)
    )
  );
  return () => unsubs.forEach((u) => u());
}

export function subscribeStockMovements(
  ownerUid: string,
  assignedStoreIds: string[],
  includeAllForGudang: boolean,
  onData: (movs: StockMovement[]) => void,
  onSync: (sync: SyncState) => void,
  onError: (err: Error) => void
) {
  const cleanIds = Array.from(new Set(assignedStoreIds.map((s) => s.trim()).filter(Boolean))).slice(
    0,
    MAX_ASSIGNED_STORES
  );
  const colRef = collection(firestoreDb, "users", ownerUid, "stock_movements");
  const constraints: QueryConstraint[] = [];
  if (includeAllForGudang || cleanIds.length === 0) {
    constraints.push(orderBy("dateKey", "desc"));
  } else if (cleanIds.length === 1) {
    constraints.push(where("storeId", "==", cleanIds[0]));
  } else {
    constraints.push(where("storeId", "in", cleanIds));
  }
  return onSnapshot(
    query(colRef, ...constraints),
    { includeMetadataChanges: true },
    (snap) => {
      const list = snap.docs
        .map((d) => mapMovement(d.id, d.data()))
        .sort((a, b) => b.dateKey.localeCompare(a.dateKey) || b.createdAtMs - a.createdAtMs);
      onData(list);
      if (includeAllForGudang) {
        onSync({
          status: snap.metadata.hasPendingWrites
            ? "SYNCING"
            : snap.metadata.fromCache
            ? "OFFLINE_CACHE"
            : "LIVE",
          detail: snap.metadata.hasPendingWrites
            ? `Menyinkronkan perubahan ke Firestore (${snap.size} dok)...`
            : snap.metadata.fromCache
            ? "Mode Cache Offline · menunggu koneksi Firestore"
            : `Firestore Live · Real-time (${snap.size} dok)`,
        });
      }
    },
    (err) => {
      if (includeAllForGudang) {
        onSync({ status: "ERROR", detail: err.message || "Gagal terhubung ke Firestore." });
      }
      onError(err);
    }
  );
}

export function subscribeDailySales(
  ownerUid: string,
  assignedStoreIds: string[],
  trackSync: boolean,
  onData: (entries: DailySaleEntry[]) => void,
  onSync: (sync: SyncState) => void,
  onError: (err: Error) => void
) {
  const cleanIds = Array.from(new Set(assignedStoreIds.map((s) => s.trim()).filter(Boolean))).slice(
    0,
    MAX_ASSIGNED_STORES
  );
  const colRef = collection(firestoreDb, "users", ownerUid, "daily_sales");
  const constraints: QueryConstraint[] = [];
  if (cleanIds.length === 1) {
    constraints.push(where("storeId", "==", cleanIds[0]));
  } else if (cleanIds.length > 1) {
    constraints.push(where("storeId", "in", cleanIds));
  } else {
    constraints.push(orderBy("dateKey", "desc"));
  }
  return onSnapshot(
    query(colRef, ...constraints),
    { includeMetadataChanges: true },
    (snap) => {
      const list = snap.docs
        .map((d) => mapDailySale(d.id, d.data()))
        .sort((a, b) => b.dateKey.localeCompare(a.dateKey) || b.createdAtMs - a.createdAtMs);
      onData(list);
      if (trackSync) {
        onSync({
          status: snap.metadata.hasPendingWrites
            ? "SYNCING"
            : snap.metadata.fromCache
            ? "OFFLINE_CACHE"
            : "LIVE",
          detail: snap.metadata.hasPendingWrites
            ? `Menyinkronkan perubahan ke Firestore (${snap.size} dok)...`
            : snap.metadata.fromCache
            ? "Mode Cache Offline · menunggu koneksi Firestore"
            : `Firestore Live · Real-time (${snap.size} dok)`,
        });
      }
    },
    (err) => {
      if (trackSync) {
        onSync({ status: "ERROR", detail: err.message || "Gagal terhubung ke Firestore." });
      }
      onError(err);
    }
  );
}

export function subscribeDiscountSchemes(
  ownerUid: string,
  onData: (schemes: DiscountScheme[]) => void,
  onError: (err: Error) => void
) {
  return onSnapshot(
    collection(firestoreDb, "users", ownerUid, "discount_schemes"),
    { includeMetadataChanges: true },
    (snap) => {
      const list = snap.docs
        .map((d) => mapDiscount(d.id, d.data()))
        .sort(
          (a, b) =>
            a.sortOrder - b.sortOrder ||
            a.firstPct - b.firstPct ||
            a.secondPct - b.secondPct ||
            a.label.localeCompare(b.label)
        );
      onData(list);
    },
    (err) => onError(err)
  );
}

export async function updateStoreSettings(
  ownerUid: string,
  params: {
    storeName: string;
    dailyTarget: number;
    ramayanaNote: string;
    matahariNote: string;
    gudangInitialStock?: number;
    ownerDisplayName?: string;
  }
) {
  const user = requireUser();
  const emailLower = (user.email ?? "").trim().toLowerCase();
  if (user.uid !== ownerUid || emailLower !== APP_OWNER_EMAIL) {
    throw new Error("Hanya Owner yang dapat mengubah pengaturan.");
  }
  const ref = doc(firestoreDb, "users", ownerUid);
  const snap = await getDoc(ref);
  const payload = {
    storeName: (params.storeName.trim() || DEFAULT_STORE_NAME).slice(0, 60),
    dailyTarget: Math.max(0, Math.min(100_000_000_000, Math.round(params.dailyTarget))),
    ramayanaNote: params.ramayanaNote.trim().slice(0, 500),
    matahariNote: params.matahariNote.trim().slice(0, 500),
    ...(params.gudangInitialStock !== undefined
      ? { gudangInitialStock: Math.max(0, Math.min(100_000_000, Math.round(params.gudangInitialStock))) }
      : {}),
    updatedAt: serverTimestamp(),
  };
  if (snap.exists()) {
    await updateDoc(ref, payload);
  } else {
    await setDoc(ref, {
      userId: ownerUid,
      displayName: (params.ownerDisplayName ?? "").trim().slice(0, 80),
      ownerEmail: APP_OWNER_EMAIL,
      spgEmails: [],
      gudangInitialStock: payload.gudangInitialStock ?? 0,
      ...payload,
      createdAt: serverTimestamp(),
    });
  }
}

export async function addSpgEmail(
  ownerUid: string,
  rawEmail: string,
  assignedStoreIds: string[],
  accessRole: AccessRole,
  ownerDisplayName = ""
) {
  const user = requireUser();
  const emailLower = (user.email ?? "").trim().toLowerCase();
  if (user.uid !== ownerUid || emailLower !== APP_OWNER_EMAIL) {
    throw new Error("Hanya Owner yang dapat menambahkan email akses.");
  }
  const normalized = rawEmail.trim().toLowerCase();
  if (normalized.length < 3 || !normalized.includes("@") || !normalized.includes(".")) {
    throw new Error("Format email akses tidak valid.");
  }
  if (normalized === APP_OWNER_EMAIL) {
    throw new Error("Email Owner sudah memiliki akses penuh.");
  }
  const cleanStoreIds = Array.from(new Set(assignedStoreIds.map((s) => s.trim()).filter(Boolean)));
  if (cleanStoreIds.length > MAX_ASSIGNED_STORES) {
    throw new Error(`Maksimal ${MAX_ASSIGNED_STORES} ID toko per akun.`);
  }
  for (const id of cleanStoreIds) {
    if (!VALID_ID_REGEX.test(id)) {
      throw new Error(`ID toko "${id}" hanya boleh huruf, angka, _ atau -.`);
    }
  }
  const profileRef = doc(firestoreDb, "users", ownerUid);
  const profileSnap = await getDoc(profileRef);
  const pData = profileSnap.exists() ? profileSnap.data() : {};
  const currentList = Array.isArray(pData.spgEmails)
    ? pData.spgEmails.filter((x): x is string => typeof x === "string").map((x) => x.trim().toLowerCase())
    : [];
  const updatedList = Array.from(new Set([...currentList, normalized]));
  const storeMap = parseSpgStoreMap(pData.spgStoreMap);
  if (cleanStoreIds.length > 0) storeMap[normalized] = cleanStoreIds;
  else delete storeMap[normalized];
  const roleMap = parseSpgRoleMap(pData.spgRoleMap);
  roleMap[normalized] = accessRole;

  const inviteId = `spg_${(await sha256Hex(normalized)).slice(0, 28)}`;
  const inviteRef = doc(firestoreDb, "spg_invites", inviteId);
  const batch = writeBatch(firestoreDb);
  batch.set(inviteRef, {
    ownerUid,
    ownerEmail: APP_OWNER_EMAIL,
    spgEmail: normalized,
    assignedStoreId: cleanStoreIds[0] ?? "",
    assignedStoreIds: cleanStoreIds,
    role: accessRole,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  if (profileSnap.exists()) {
    batch.update(profileRef, {
      spgEmails: updatedList,
      spgStoreMap: storeMap,
      spgRoleMap: roleMap,
      updatedAt: serverTimestamp(),
    });
  } else {
    batch.set(profileRef, {
      userId: ownerUid,
      storeName: DEFAULT_STORE_NAME,
      displayName: ownerDisplayName.trim().slice(0, 80),
      dailyTarget: 0,
      ramayanaNote: "",
      matahariNote: "",
      ownerEmail: APP_OWNER_EMAIL,
      spgEmails: updatedList,
      spgStoreMap: storeMap,
      spgRoleMap: roleMap,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }
  await batch.commit();
}

export async function removeSpgEmail(ownerUid: string, rawEmail: string) {
  const user = requireUser();
  if (user.uid !== ownerUid || (user.email ?? "").trim().toLowerCase() !== APP_OWNER_EMAIL) {
    throw new Error("Hanya Owner yang dapat menghapus email akses.");
  }
  const normalized = rawEmail.trim().toLowerCase();
  const profileRef = doc(firestoreDb, "users", ownerUid);
  const profileSnap = await getDoc(profileRef);
  const pData = profileSnap.exists() ? profileSnap.data() : {};
  const updatedList = (Array.isArray(pData.spgEmails) ? pData.spgEmails : [])
    .filter((x): x is string => typeof x === "string")
    .map((x) => x.trim().toLowerCase())
    .filter((x) => x !== normalized);
  const storeMap = parseSpgStoreMap(pData.spgStoreMap);
  delete storeMap[normalized];
  const roleMap = parseSpgRoleMap(pData.spgRoleMap);
  delete roleMap[normalized];

  const invitesSnap = await getDocs(
    query(collection(firestoreDb, "spg_invites"), where("ownerUid", "==", ownerUid))
  );
  const batch = writeBatch(firestoreDb);
  const matchingInvites = invitesSnap.docs.filter(
    (d) => String(d.data().spgEmail || "").trim().toLowerCase() === normalized
  );
  if (matchingInvites.length > 0) {
    matchingInvites.forEach((d) => batch.delete(d.ref));
  } else {
    const inviteId = `spg_${(await sha256Hex(normalized)).slice(0, 28)}`;
    batch.delete(doc(firestoreDb, "spg_invites", inviteId));
  }
  if (profileSnap.exists()) {
    batch.update(profileRef, {
      spgEmails: updatedList,
      spgStoreMap: storeMap,
      spgRoleMap: roleMap,
      updatedAt: serverTimestamp(),
    });
  }
  await batch.commit();
}

export async function saveStore(
  ownerUid: string,
  params: {
    existingId?: string | null;
    channel: SalesChannel;
    name: string;
    storeCode?: string;
    address?: string;
    expeditionDefault?: string;
    spgName: string;
    city: string;
    initialStockRegular: number;
    initialStockNew: number;
    targetRevenue: number;
    targetQty: number;
    active: boolean;
    customStoreId?: string;
  }
): Promise<{ storeId: string; addressSyncedToCloud: boolean }> {
  requireUser();
  const cleanName = params.name.trim().slice(0, 60);
  if (!cleanName) throw new Error("Nama toko wajib diisi.");
  const safeReg = Math.max(0, Math.min(100_000_000, Math.round(params.initialStockRegular)));
  const safeNew = Math.max(0, Math.min(100_000_000, Math.round(params.initialStockNew)));
  const safeTotal = safeReg + safeNew;
  const cleanStoreCode = (params.storeCode ?? "").trim().toUpperCase().slice(0, 40);
  const cleanAddress = (params.address ?? "").trim().slice(0, 240);
  const cleanCity = params.city.trim().slice(0, 60);
  const cleanExpedition = (params.expeditionDefault ?? "").trim().slice(0, 120);

  const corePayload = {
    channel: params.channel,
    name: cleanName,
    spgName: params.spgName.trim().slice(0, 60),
    city: cleanCity.slice(0, 40),
    initialStock: safeTotal,
    initialStockRegular: safeReg,
    initialStockNew: safeNew,
    targetRevenue: Math.max(0, Math.min(1_000_000_000_000, Math.round(params.targetRevenue))),
    targetQty: Math.max(0, Math.min(100_000_000, Math.round(params.targetQty))),
    active: params.active,
    updatedAt: serverTimestamp(),
  };

  const extendedPayload = {
    ...corePayload,
    storeCode: cleanStoreCode,
    address: cleanAddress,
    city: cleanCity,
    expeditionDefault: cleanExpedition,
  };

  let targetId = params.existingId ?? "";
  let addressSyncedToCloud = true;

  if (!params.existingId) {
    const customId = (params.customStoreId ?? "").trim();
    let ref;
    if (customId) {
      if (!VALID_ID_REGEX.test(customId)) {
        throw new Error("ID toko hanya boleh berisi huruf, angka, _ atau -.");
      }
      ref = doc(firestoreDb, "users", ownerUid, "stores", customId);
      if ((await getDoc(ref)).exists()) {
        throw new Error(`ID toko "${customId}" sudah digunakan.`);
      }
    } else {
      ref = doc(collection(firestoreDb, "users", ownerUid, "stores"));
    }
    targetId = ref.id;
    try {
      await setDoc(ref, { userId: ownerUid, ...extendedPayload, createdAt: serverTimestamp() });
    } catch {
      addressSyncedToCloud = false;
      await setDoc(ref, { userId: ownerUid, ...corePayload, createdAt: serverTimestamp() });
    }
  } else {
    const ref = doc(firestoreDb, "users", ownerUid, "stores", params.existingId);
    try {
      await updateDoc(ref, extendedPayload);
    } catch {
      addressSyncedToCloud = false;
      await updateDoc(ref, corePayload);
    }
  }

  saveStoreAddressCacheEntry(
    ownerUid,
    buildStoreAddressMeta({
      storeId: targetId,
      storeCode: cleanStoreCode,
      storeName: cleanName,
      group: params.channel,
      address: cleanAddress,
      city: cleanCity,
      expeditionDefault: cleanExpedition,
    })
  );

  return { storeId: targetId, addressSyncedToCloud };
}

export async function saveStoreAddressOnly(
  ownerUid: string,
  params: {
    store: StoreOutlet;
    storeCode?: string;
    address: string;
    city: string;
    expeditionDefault?: string;
  }
): Promise<{ syncedToCloud: boolean }> {
  const cleanCode = (params.storeCode ?? params.store.storeCode ?? "").trim().toUpperCase().slice(0, 40);
  const cleanAddress = params.address.trim().slice(0, 240);
  const cleanCity = params.city.trim().slice(0, 60);
  const cleanExp = (params.expeditionDefault ?? params.store.expeditionDefault ?? "").trim().slice(0, 120);

  saveStoreAddressCacheEntry(
    ownerUid,
    buildStoreAddressMeta({
      storeId: params.store.id,
      storeCode: cleanCode,
      storeName: params.store.name,
      group: params.store.channel,
      address: cleanAddress,
      city: cleanCity,
      expeditionDefault: cleanExp,
    })
  );

  try {
    await updateDoc(doc(firestoreDb, "users", ownerUid, "stores", params.store.id), {
      storeCode: cleanCode,
      address: cleanAddress,
      city: cleanCity,
      expeditionDefault: cleanExp,
      updatedAt: serverTimestamp(),
    });
    return { syncedToCloud: true };
  } catch {
    return { syncedToCloud: false };
  }
}

export async function saveStoresBulk(
  ownerUid: string,
  channel: SalesChannel,
  drafts: BulkStoreDraft[],
  defaultReg: number,
  defaultNew: number,
  defaultTarget: number
): Promise<number> {
  requireUser();
  const valid = drafts.filter((d) => d.name.trim()).slice(0, 100);
  if (valid.length === 0) throw new Error("Tidak ada nama cabang valid untuk ditambahkan.");
  const batch = writeBatch(firestoreDb);
  for (const draft of valid) {
    const reg = Math.max(0, Math.round(draft.initialStockRegular || defaultReg));
    const nNew = Math.max(0, Math.round(draft.initialStockNew || defaultNew));
    const ref = doc(collection(firestoreDb, "users", ownerUid, "stores"));
    batch.set(ref, {
      userId: ownerUid,
      channel: draft.channel ?? channel,
      name: draft.name.trim().slice(0, 60),
      spgName: "",
      city: "",
      contactEmail: draft.contactEmail.trim().slice(0, 120),
      contactPhone: draft.contactPhone.trim().slice(0, 30),
      initialStock: reg + nNew,
      initialStockRegular: reg,
      initialStockNew: nNew,
      targetRevenue: Math.max(0, Math.round(draft.targetRevenue || defaultTarget)),
      targetQty: 0,
      active: true,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }
  await batch.commit();
  return valid.length;
}

export async function deleteStore(ownerUid: string, storeId: string) {
  requireUser();
  await deleteDoc(doc(firestoreDb, "users", ownerUid, "stores", storeId));
  removeStoreAddressCacheEntry(ownerUid, storeId);
}

export async function saveStockMovementsBatch(
  ownerUid: string,
  params: {
    store: StoreOutlet;
    type: MovementType;
    dateKey: string;
    items: StockMovementItemDraft[];
    counterpartStore?: StoreOutlet | null;
    autoPairTransfer: boolean;
    note: string;
    createPendingForDestination?: boolean;
    omitCategoryMetadata?: boolean;
  }
) {
  const user = requireUser();
  const emailLower = (user.email ?? "").trim().toLowerCase().slice(0, 120);
  if (params.items.length === 0) throw new Error("Minimal 1 baris barang harus ditambahkan.");
  const [year, month] = parseDateKeyParts(params.dateKey);
  const cleanNote = params.note.trim().slice(0, 200);
  const sjNo = (splitSjAndNote(cleanNote)[0] || extractManualSjReference(cleanNote)).slice(0, 60);
  const isPrimaryWh =
    isWarehouseEntityId(params.store.id, params.store.name) ||
    params.counterpartStore?.id === "SUPPLIER";

  const batch = writeBatch(firestoreDb);
  for (const item of params.items) {
    const qty = parseLongInput(item.qtyText, 10_000_000);
    if (qty < 1) continue;
    const price = parseLongInput(item.priceText, 100_000_000_000);
    const subtotal = qty * price;
    const omitCat = Boolean(params.omitCategoryMetadata) || !item.includeCategoryMetadata;
    const cleanSku = item.sku.trim().slice(0, 80);
    const cleanSize = normalizeGarmentSize(item.size);

    let itemType = params.type;
    if (!omitCat) {
      if (params.type === "IN_NEW" || params.type === "IN_REGULAR") {
        itemType =
          item.category === "NEW_PRODUCT" || item.bucket === "NEW" ? "IN_NEW" : "IN_REGULAR";
      } else if (params.type === "RETURN_NEW" || params.type === "RETURN_OLD") {
        itemType =
          item.category === "NEW_PRODUCT" || item.bucket === "NEW" ? "RETURN_NEW" : "RETURN_OLD";
      }
    }

    const isPrimaryPending =
      isReturnMovementType(itemType) ||
      (Boolean(params.createPendingForDestination) &&
        !isPrimaryWh &&
        (itemType === "IN_NEW" || itemType === "IN_REGULAR" || itemType === "TRANSFER_IN"));

    const primaryRef = doc(collection(firestoreDb, "users", ownerUid, "stock_movements"));
    const primaryPayload: Record<string, unknown> = {
      userId: ownerUid,
      storeId: params.store.id.slice(0, 128),
      storeName: params.store.name.trim().slice(0, 60),
      channel: params.store.channel,
      dateKey: params.dateKey,
      year,
      monthIndex: month,
      type: itemType,
      qty,
      counterpartStoreId: (params.counterpartStore?.id ?? "").slice(0, 128),
      counterpartStoreName: (params.counterpartStore?.name ?? "").trim().slice(0, 60),
      unitPrice: price,
      subtotal,
      note: cleanNote,
      status: isPrimaryPending ? "PENDING" : "CONFIRMED",
      quantitySent: qty,
      quantityReceived: isPrimaryPending ? 0 : qty,
      sentAt: serverTimestamp(),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (cleanSku) primaryPayload.sku = cleanSku;
    if (cleanSize) primaryPayload.size = cleanSize;
    if (!omitCat) {
      primaryPayload.stockBucket =
        itemType === "IN_NEW" || itemType === "RETURN_NEW"
          ? "NEW"
          : itemType === "IN_REGULAR" || itemType === "RETURN_OLD"
          ? "REGULAR"
          : item.bucket;
      primaryPayload.productCategory = item.category;
    }
    if (sjNo) primaryPayload.referenceNo = sjNo;
    if (emailLower) {
      primaryPayload.sentBy = emailLower;
      primaryPayload.submittedByEmail = emailLower;
    }
    batch.set(primaryRef, primaryPayload);

    if (
      params.autoPairTransfer &&
      params.counterpartStore &&
      params.counterpartStore.id !== params.store.id &&
      (itemType === "TRANSFER_OUT" || itemType === "TRANSFER_IN")
    ) {
      const mirrorType: MovementType = itemType === "TRANSFER_OUT" ? "TRANSFER_IN" : "TRANSFER_OUT";
      const isMirrorWh = isWarehouseEntityId(
        params.counterpartStore.id,
        params.counterpartStore.name
      );
      const isMirrorPending =
        Boolean(params.createPendingForDestination) && !isMirrorWh && mirrorType === "TRANSFER_IN";
      const mirrorRef = doc(collection(firestoreDb, "users", ownerUid, "stock_movements"));
      const mirrorPayload: Record<string, unknown> = {
        ...primaryPayload,
        storeId: params.counterpartStore.id.slice(0, 128),
        storeName: params.counterpartStore.name.trim().slice(0, 60),
        channel: params.counterpartStore.channel,
        type: mirrorType,
        counterpartStoreId: params.store.id.slice(0, 128),
        counterpartStoreName: params.store.name.trim().slice(0, 60),
        status: isMirrorPending ? "PENDING" : "CONFIRMED",
        quantityReceived: isMirrorPending ? 0 : qty,
        pairedTransferOutId: primaryRef.id,
      };
      batch.set(mirrorRef, mirrorPayload);
    }
  }
  await batch.commit();
}

export async function saveStockMovementsToMultipleStores(
  ownerUid: string,
  params: {
    originStore: StoreOutlet;
    destinationStores: StoreOutlet[];
    dateKey: string;
    items: StockMovementItemDraft[];
    sjNumbersPerStore: string[];
    autoPairTransfer: boolean;
    extraNote: string;
    createPendingForDestination?: boolean;
    omitCategoryMetadata?: boolean;
  }
): Promise<number> {
  const user = requireUser();
  const emailLower = (user.email ?? "").trim().toLowerCase().slice(0, 120);
  const destinations = params.destinationStores.filter(
    (s) => s.id && s.id !== params.originStore.id
  );
  if (destinations.length === 0) throw new Error("Pilih minimal 1 toko tujuan.");
  const validItems = params.items.filter((i) => parseLongInput(i.qtyText, 10_000_000) > 0);
  if (validItems.length === 0) throw new Error("Minimal 1 baris barang valid harus ditambahkan.");

  const [year, month] = parseDateKeyParts(params.dateKey);
  const ops: Array<{ ref: ReturnType<typeof doc>; payload: Record<string, unknown> }> = [];

  destinations.forEach((dest, idx) => {
    const sjNo = (params.sjNumbersPerStore[idx] ?? "").trim().slice(0, 60);
    const cleanNote = formatSjWithNote(sjNo, params.extraNote).slice(0, 200);
    const resolvedSj = (sjNo || splitSjAndNote(cleanNote)[0]).slice(0, 60);

    for (const item of validItems) {
      const qty = parseLongInput(item.qtyText, 10_000_000);
      const price = parseLongInput(item.priceText, 100_000_000_000);
      const subtotal = qty * price;
      const omitCat = Boolean(params.omitCategoryMetadata) || !item.includeCategoryMetadata;
      const cleanSku = item.sku.trim().slice(0, 80);
      const cleanSize = normalizeGarmentSize(item.size);

      const primaryRef = doc(collection(firestoreDb, "users", ownerUid, "stock_movements"));
      const primaryPayload: Record<string, unknown> = {
        userId: ownerUid,
        storeId: params.originStore.id.slice(0, 128),
        storeName: params.originStore.name.trim().slice(0, 60),
        channel: params.originStore.channel,
        dateKey: params.dateKey,
        year,
        monthIndex: month,
        type: "TRANSFER_OUT",
        qty,
        counterpartStoreId: dest.id.slice(0, 128),
        counterpartStoreName: dest.name.trim().slice(0, 60),
        unitPrice: price,
        subtotal,
        note: cleanNote,
        status: "CONFIRMED",
        quantitySent: qty,
        quantityReceived: qty,
        sentAt: serverTimestamp(),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      if (cleanSku) primaryPayload.sku = cleanSku;
      if (cleanSize) primaryPayload.size = cleanSize;
      if (!omitCat) {
        primaryPayload.stockBucket = item.bucket;
        primaryPayload.productCategory = item.category;
      }
      if (resolvedSj) primaryPayload.referenceNo = resolvedSj;
      if (emailLower) {
        primaryPayload.sentBy = emailLower;
        primaryPayload.submittedByEmail = emailLower;
      }
      ops.push({ ref: primaryRef, payload: primaryPayload });

      if (params.autoPairTransfer) {
        const isMirrorWh = isWarehouseEntityId(dest.id, dest.name);
        const isMirrorPending = Boolean(params.createPendingForDestination) && !isMirrorWh;
        const mirrorRef = doc(collection(firestoreDb, "users", ownerUid, "stock_movements"));
        ops.push({
          ref: mirrorRef,
          payload: {
            ...primaryPayload,
            storeId: dest.id.slice(0, 128),
            storeName: dest.name.trim().slice(0, 60),
            channel: dest.channel,
            type: "TRANSFER_IN",
            counterpartStoreId: params.originStore.id.slice(0, 128),
            counterpartStoreName: params.originStore.name.trim().slice(0, 60),
            status: isMirrorPending ? "PENDING" : "CONFIRMED",
            quantityReceived: isMirrorPending ? 0 : qty,
            pairedTransferOutId: primaryRef.id,
          },
        });
      }
    }
  });

  for (let i = 0; i < ops.length; i += 400) {
    const batch = writeBatch(firestoreDb);
    ops.slice(i, i + 400).forEach((op) => batch.set(op.ref, op.payload));
    await batch.commit();
  }
  return destinations.length;
}

export async function confirmOrRejectShipmentReceipt(
  ownerUid: string,
  movementId: string,
  targetStatus: MovementStatus,
  quantityReceived: number,
  previousBranchStock: number,
  confirmationNote: string
) {
  const user = requireUser();
  const emailLower = (user.email ?? "").trim().toLowerCase().slice(0, 120);
  const cleanNote = confirmationNote.trim().slice(0, 300);
  if ((targetStatus === "DISPUTED" || targetStatus === "REJECTED") && cleanNote.length < 3) {
    throw new Error("Catatan alasan selisih atau penolakan wajib diisi minimal 3 karakter.");
  }
  const ref = doc(firestoreDb, "users", ownerUid, "stock_movements", movementId);
  await runTransaction(firestoreDb, async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists()) throw new Error("Dokumen kiriman tidak ditemukan.");
    const d = snap.data();
    if (d.status !== "PENDING") throw new Error("Kiriman sudah diproses sebelumnya.");
    const existingSent = Number(d.quantitySent || 0) > 0 ? Number(d.quantitySent) : Number(d.qty || 0);
    let recQty = existingSent;
    let docQty = existingSent;
    if (targetStatus === "DISPUTED") {
      recQty = Math.max(1, Math.min(10_000_000, Math.round(quantityReceived)));
      docQty = recQty;
    } else if (targetStatus === "REJECTED") {
      recQty = 0;
      docQty = Math.max(1, Number(d.qty || 1));
    }
    const prevStock = Math.round(previousBranchStock);
    const finalStock = targetStatus === "REJECTED" ? prevStock : prevStock + recQty;
    tx.update(ref, {
      status: targetStatus,
      quantityReceived: recQty,
      qty: docQty,
      previousStock: prevStock,
      finalStock,
      confirmedBy: emailLower,
      confirmedAt: serverTimestamp(),
      confirmationNote: cleanNote,
      updatedAt: serverTimestamp(),
    });
  });
}

export async function approveOrRejectReturn(
  ownerUid: string,
  movementId: string,
  approve: boolean,
  approvalNote: string
) {
  const user = requireUser();
  const emailLower = (user.email ?? "").trim().toLowerCase().slice(0, 120);
  const cleanNote = approvalNote.trim().slice(0, 300);
  if (!approve && cleanNote.length < 3) {
    throw new Error("Alasan penolakan retur wajib diisi minimal 3 karakter.");
  }
  const ref = doc(firestoreDb, "users", ownerUid, "stock_movements", movementId);
  await runTransaction(firestoreDb, async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists()) throw new Error("Dokumen retur tidak ditemukan.");
    const d = snap.data();
    if (d.status !== "PENDING") throw new Error("Retur sudah diproses sebelumnya.");
    const existingSent = Number(d.quantitySent || 0) > 0 ? Number(d.quantitySent) : Number(d.qty || 0);
    tx.update(ref, {
      status: approve ? "CONFIRMED" : "REJECTED",
      quantityReceived: approve ? existingSent : 0,
      qty: existingSent,
      confirmedBy: emailLower,
      confirmedAt: serverTimestamp(),
      confirmationNote: cleanNote,
      updatedAt: serverTimestamp(),
    });
  });
}

export async function updateStockMovement(
  ownerUid: string,
  movementId: string,
  params: {
    dateKey: string;
    qty: number;
    unitPrice: number;
    note: string;
    sku?: string;
    size?: string;
    stockBucket?: StockBucket;
    productCategory?: ProductCategory;
  }
) {
  requireUser();
  const ref = doc(firestoreDb, "users", ownerUid, "stock_movements", movementId);
  const snap = await getDoc(ref);
  if (!snap.exists()) throw new Error("Dokumen pergerakan stok tidak ditemukan.");
  const d = snap.data();
  const existingType = parseMovementType(d.type);
  const existingStatus = parseMovementStatus(d.status);
  const [year, month] = parseDateKeyParts(params.dateKey);
  const safeQty = Math.max(1, Math.min(10_000_000, Math.round(params.qty)));
  const safePrice = Math.max(0, Math.round(params.unitPrice));
  const safeSub = safeQty * safePrice;
  const cleanNote = params.note.trim().slice(0, 200);
  const sjNo = (splitSjAndNote(cleanNote)[0] || extractManualSjReference(cleanNote)).slice(0, 60);

  const updates: Record<string, unknown> = {
    dateKey: params.dateKey,
    year,
    monthIndex: month,
    qty: safeQty,
    unitPrice: safePrice,
    subtotal: safeSub,
    note: cleanNote,
    updatedAt: serverTimestamp(),
  };
  if (params.sku !== undefined) updates.sku = params.sku.trim().slice(0, 80);
  if (params.size !== undefined) updates.size = normalizeGarmentSize(params.size);
  if (sjNo) updates.referenceNo = sjNo;
  if (isReturnMovementType(existingType)) {
    updates.quantitySent = safeQty;
    updates.quantityReceived =
      existingStatus === "PENDING" || existingStatus === "REJECTED" ? 0 : safeQty;
    if (params.stockBucket) updates.stockBucket = params.stockBucket;
    if (params.productCategory) updates.productCategory = params.productCategory;
  }
  await updateDoc(ref, updates);
}

export async function saveGudangStokAwal(
  ownerUid: string,
  params: {
    existingId?: string | null;
    dateKey: string;
    sku: string;
    size: string;
    productCategory: ProductCategory;
    stockBucket: StockBucket;
    qty: number;
    note: string;
  }
) {
  const user = requireUser();
  const emailLower = (user.email ?? "").trim().toLowerCase().slice(0, 120);
  const [year, month] = parseDateKeyParts(params.dateKey);
  const safeQty = Math.max(0, Math.min(10_000_000, Math.round(params.qty)));
  const cleanSku = params.sku.trim().slice(0, 80);
  const cleanSize = normalizeGarmentSize(params.size);
  const cleanNote = params.note.trim().slice(0, 200);

  if (!params.existingId) {
    const ref = doc(collection(firestoreDb, "users", ownerUid, "stock_movements"));
    const payload: Record<string, unknown> = {
      userId: ownerUid,
      storeId: "HO",
      storeName: "Gudang HO (Pusat Distribusi)",
      channel: "RAMAYANA",
      dateKey: params.dateKey,
      year,
      monthIndex: month,
      type: "STOK_AWAL",
      sku: cleanSku,
      stockBucket: params.stockBucket,
      productCategory: params.productCategory,
      qty: safeQty,
      note: cleanNote,
      status: "CONFIRMED",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (cleanSize) payload.size = cleanSize;
    if (emailLower) payload.submittedByEmail = emailLower;
    await setDoc(ref, payload);
  } else {
    const ref = doc(firestoreDb, "users", ownerUid, "stock_movements", params.existingId);
    const updates: Record<string, unknown> = {
      dateKey: params.dateKey,
      year,
      monthIndex: month,
      sku: cleanSku,
      size: cleanSize,
      productCategory: params.productCategory,
      stockBucket: params.stockBucket,
      qty: safeQty,
      note: cleanNote,
      updatedAt: serverTimestamp(),
    };
    if (emailLower) updates.submittedByEmail = emailLower;
    await updateDoc(ref, updates);
  }
}

export async function deleteStockMovement(ownerUid: string, movementId: string) {
  requireUser();
  await deleteDoc(doc(firestoreDb, "users", ownerUid, "stock_movements", movementId));
}

export async function saveDiscountScheme(
  ownerUid: string,
  params: {
    existingId?: string | null;
    label: string;
    firstPct: number;
    secondPct: number;
    description: string;
    active: boolean;
    sortOrder: number;
  }
) {
  const user = requireUser();
  const actorEmail = (user.email ?? "").trim().toLowerCase().slice(0, 120);
  const p1 = Math.max(0, Math.min(100, Math.round(params.firstPct)));
  const p2 = Math.max(0, Math.min(100, Math.round(params.secondPct)));
  const label = (params.label.trim() || formatDiscountLabel(p1, p2)).slice(0, 24);
  const colRef = collection(firestoreDb, "users", ownerUid, "discount_schemes");
  const existingDocs = (await getDocs(colRef)).docs;
  const batch = writeBatch(firestoreDb);

  if (existingDocs.length === 0) {
    for (const def of defaultDiscountSchemes(ownerUid)) {
      if (def.id === params.existingId) continue;
      batch.set(doc(colRef, def.id), {
        userId: ownerUid,
        label: def.label,
        firstPct: def.firstPct,
        secondPct: def.secondPct,
        description: def.description,
        active: def.active,
        sortOrder: def.sortOrder,
        isDefault: true,
        updatedByEmail: actorEmail,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }
  }

  if (!params.existingId) {
    batch.set(doc(colRef), {
      userId: ownerUid,
      label,
      firstPct: p1,
      secondPct: p2,
      description: params.description.trim().slice(0, 160),
      active: params.active,
      sortOrder: Math.max(0, Math.min(10_000, Math.round(params.sortOrder))),
      isDefault: false,
      updatedByEmail: actorEmail,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  } else {
    const targetRef = doc(colRef, params.existingId);
    const exists = existingDocs.some((d) => d.id === params.existingId);
    if (exists) {
      batch.update(targetRef, {
        label,
        firstPct: p1,
        secondPct: p2,
        description: params.description.trim().slice(0, 160),
        active: params.active,
        sortOrder: Math.max(0, Math.min(10_000, Math.round(params.sortOrder))),
        updatedByEmail: actorEmail,
        updatedAt: serverTimestamp(),
      });
    } else {
      batch.set(targetRef, {
        userId: ownerUid,
        label,
        firstPct: p1,
        secondPct: p2,
        description: params.description.trim().slice(0, 160),
        active: params.active,
        sortOrder: Math.max(0, Math.min(10_000, Math.round(params.sortOrder))),
        isDefault: params.existingId.startsWith("default_"),
        updatedByEmail: actorEmail,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }
  }
  await batch.commit();
}

export async function deleteDiscountScheme(ownerUid: string, schemeId: string) {
  requireUser();
  await deleteDoc(doc(firestoreDb, "users", ownerUid, "discount_schemes", schemeId));
}

export async function resetDiscountSchemesToDefaults(ownerUid: string) {
  const user = requireUser();
  const actorEmail = (user.email ?? "").trim().toLowerCase().slice(0, 120);
  const colRef = collection(firestoreDb, "users", ownerUid, "discount_schemes");
  const existingDocs = (await getDocs(colRef)).docs;
  const batch = writeBatch(firestoreDb);
  existingDocs.forEach((d) => batch.delete(d.ref));
  for (const def of defaultDiscountSchemes(ownerUid)) {
    batch.set(doc(colRef, def.id), {
      userId: ownerUid,
      label: def.label,
      firstPct: def.firstPct,
      secondPct: def.secondPct,
      description: def.description,
      active: def.active,
      sortOrder: def.sortOrder,
      isDefault: true,
      updatedByEmail: actorEmail,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }
  await batch.commit();
}

export async function saveDailySalesBatch(
  ownerUid: string,
  params: {
    channel: SalesChannel;
    storeId: string;
    storeName: string;
    spgName: string;
    dateKey: string;
    items: DailySaleItemDraft[];
    status: EntryStatus;
    note?: string;
  }
) {
  const user = requireUser();
  const emailLower = (user.email ?? "").trim().toLowerCase().slice(0, 120);
  const [year, month] = parseDateKeyParts(params.dateKey);
  const batch = writeBatch(firestoreDb);
  for (const item of params.items) {
    const qty = parseLongInput(item.qtyText, 10_000_000);
    if (qty <= 0) continue;
    const unitPrice = parseLongInput(item.priceText, 100_000_000_000);
    const subtotal = qty * unitPrice;
    const p1 = Math.max(0, Math.min(100, item.scheme.firstPct));
    const p2 = Math.max(0, Math.min(100, item.scheme.secondPct));
    const net = Math.max(0, Math.min(subtotal, Math.round(((subtotal * (100 - p1)) / 100) * ((100 - p2) / 100))));
    const discountAmount = Math.max(0, subtotal - net);
    const storedDiscountLabel =
      p1 === 0 && p2 === 0 ? "" : (item.scheme.label || formatDiscountLabel(p1, p2)).slice(0, 20);
    const displayCode = (
      item.articleCode?.trim() ||
      item.sku?.trim() ||
      item.rawBarcode?.trim() ||
      ""
    ).toUpperCase();
    const rawDiff =
      item.rawBarcode?.trim() &&
      item.rawBarcode.trim().toUpperCase() !== displayCode
        ? `[${item.rawBarcode.trim().toUpperCase()}]`
        : "";
    const skuParts = [
      displayCode,
      item.colorName?.trim() || "",
      item.size?.trim() || "",
      rawDiff,
    ].filter(Boolean);
    const combinedNote = [skuParts.join(" "), (params.note ?? "").trim()]
      .filter(Boolean)
      .join(" · ")
      .slice(0, 200);
    const ref = doc(collection(firestoreDb, "users", ownerUid, "daily_sales"));
    const payload: Record<string, unknown> = {
      userId: ownerUid,
      channel: params.channel,
      storeId: params.storeId.trim().slice(0, 128),
      storeName: params.storeName.trim().slice(0, 60),
      spgName: params.spgName.trim().slice(0, 60),
      dateKey: params.dateKey,
      year,
      monthIndex: month,
      qty,
      unitPrice,
      discountLabel: storedDiscountLabel,
      discountAmount,
      productCategory: item.category,
      stockBucket: item.bucket,
      revenue: net,
      status: params.status,
      note: combinedNote,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (emailLower) payload.submittedByEmail = emailLower;
    batch.set(ref, payload);
  }
  await batch.commit();
}

export async function deleteDailyEntry(ownerUid: string, entryId: string) {
  requireUser();
  await deleteDoc(doc(firestoreDb, "users", ownerUid, "daily_sales", entryId));
}
