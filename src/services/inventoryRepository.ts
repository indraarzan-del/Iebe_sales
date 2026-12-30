import {
  collection,
  deleteDoc,
  doc,
  onSnapshot,
  serverTimestamp,
  setDoc,
  type DocumentData,
  type Timestamp,
} from "firebase/firestore";
import { firebaseAuth, firestoreDb } from "../firebase/config";
import type { GarmentSize, InventoryLocationType, InventoryOpnameRecord } from "../types/models";
import { normalizeGarmentSize } from "../types/models";
import { parseSkuCode } from "../utils/skuParser";

export type InventorySyncMode = "FIRESTORE" | "CACHE" | "LOCAL_FALLBACK";

export interface OpnameDraftInput {
  locationType: InventoryLocationType;
  storeId: string;
  storeName: string;
  dateKey: string;
  sku: string;
  size: GarmentSize | "";
  systemQty: number;
  actualQty: number;
  reason: string;
}

function cacheKey(ownerUid: string): string {
  return `iebe_inventory_opnames_${ownerUid || "default"}`;
}

function tsToMs(raw: unknown): number {
  if (!raw) return 0;
  if (typeof (raw as Timestamp).toMillis === "function") return (raw as Timestamp).toMillis();
  return typeof raw === "number" ? raw : 0;
}

export function loadCachedOpnames(ownerUid: string): InventoryOpnameRecord[] {
  try {
    const raw = localStorage.getItem(cacheKey(ownerUid));
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? (parsed as InventoryOpnameRecord[]) : [];
  } catch {
    return [];
  }
}

export function saveCachedOpnames(ownerUid: string, list: InventoryOpnameRecord[]): void {
  try {
    localStorage.setItem(cacheKey(ownerUid), JSON.stringify(list));
  } catch {
    // Ignore storage quota errors
  }
}

function mapOpname(id: string, d: DocumentData): InventoryOpnameRecord {
  const sku = String(d.sku || "").trim().toUpperCase();
  const parsed = parseSkuCode(sku);
  return {
    id,
    userId: String(d.userId || ""),
    locationType: d.locationType === "STORE" ? "STORE" : "HO",
    storeId: String(d.storeId || "HO"),
    storeName: String(d.storeName || "Gudang HO"),
    dateKey: String(d.dateKey || ""),
    sku,
    articleCode: String(d.articleCode || parsed.articleCode || sku),
    categoryCode: String(d.categoryCode || parsed.categoryCode || ""),
    colorCode: String(d.colorCode || parsed.colorCode || ""),
    size: normalizeGarmentSize(String(d.size || "")),
    systemQty: Number(d.systemQty || 0),
    actualQty: Number(d.actualQty || 0),
    variance: Number(d.variance ?? Number(d.actualQty || 0) - Number(d.systemQty || 0)),
    reason: String(d.reason || ""),
    actorEmail: String(d.actorEmail || ""),
    createdAtMs: tsToMs(d.createdAt),
    updatedAtMs: tsToMs(d.updatedAt),
  };
}

export function subscribeInventoryOpnames(
  ownerUid: string,
  onData: (records: InventoryOpnameRecord[], mode: InventorySyncMode, detail: string) => void
) {
  const cached = loadCachedOpnames(ownerUid);
  if (cached.length > 0) {
    onData(cached, "CACHE", `Cache lokal dimuat (${cached.length} opname)`);
  }

  return onSnapshot(
    collection(firestoreDb, "users", ownerUid, "inventory_opnames"),
    { includeMetadataChanges: true },
    (snap) => {
      const list = snap.docs
        .map((d) => mapOpname(d.id, d.data()))
        .sort((a, b) => b.dateKey.localeCompare(a.dateKey) || b.createdAtMs - a.createdAtMs);
      saveCachedOpnames(ownerUid, list);
      onData(
        list,
        snap.metadata.fromCache ? "CACHE" : "FIRESTORE",
        snap.metadata.fromCache
          ? `Mode Cache Offline (${list.length} opname)`
          : `Firestore Live (${list.length} opname)`
      );
    },
    (err) => {
      const fallback = loadCachedOpnames(ownerUid);
      onData(
        fallback,
        "LOCAL_FALLBACK",
        `Fallback lokal aktif (${err.message || "Rules / koneksi belum aktif"})`
      );
    }
  );
}

export async function saveOpnameAdjustment(
  ownerUid: string,
  draft: OpnameDraftInput
): Promise<{ mode: InventorySyncMode; record: InventoryOpnameRecord }> {
  const actorEmail = (firebaseAuth.currentUser?.email ?? "").trim().toLowerCase().slice(0, 120);
  const sku = draft.sku.trim().toUpperCase().slice(0, 80);
  if (!sku) throw new Error("Kode SKU / Artikel wajib diisi.");
  const parsed = parseSkuCode(sku);
  const systemQty = Math.round(draft.systemQty || 0);
  const actualQty = Math.max(0, Math.round(draft.actualQty || 0));
  const variance = actualQty - systemQty;
  const nowMs = Date.now();
  const id = `opn_${nowMs}_${Math.random().toString(36).slice(2, 7)}`;

  const record: InventoryOpnameRecord = {
    id,
    userId: ownerUid,
    locationType: draft.locationType,
    storeId: draft.locationType === "HO" ? "HO" : draft.storeId.trim(),
    storeName: draft.storeName.trim().slice(0, 60) || (draft.locationType === "HO" ? "Gudang HO" : "-"),
    dateKey: draft.dateKey,
    sku,
    articleCode: parsed.articleCode || sku,
    categoryCode: parsed.categoryCode || "",
    colorCode: parsed.colorCode || "",
    size: normalizeGarmentSize(draft.size),
    systemQty,
    actualQty,
    variance,
    reason: draft.reason.trim().slice(0, 240),
    actorEmail,
    createdAtMs: nowMs,
    updatedAtMs: nowMs,
  };

  try {
    await setDoc(doc(firestoreDb, "users", ownerUid, "inventory_opnames", id), {
      userId: ownerUid,
      locationType: record.locationType,
      storeId: record.storeId,
      storeName: record.storeName,
      dateKey: record.dateKey,
      sku: record.sku,
      articleCode: record.articleCode,
      categoryCode: record.categoryCode,
      colorCode: record.colorCode,
      size: record.size,
      systemQty: record.systemQty,
      actualQty: record.actualQty,
      variance: record.variance,
      reason: record.reason,
      actorEmail: record.actorEmail,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    const nextCache = [record, ...loadCachedOpnames(ownerUid).filter((x) => x.id !== id)];
    saveCachedOpnames(ownerUid, nextCache);
    return { mode: "FIRESTORE", record };
  } catch {
    const nextCache = [record, ...loadCachedOpnames(ownerUid).filter((x) => x.id !== id)];
    saveCachedOpnames(ownerUid, nextCache);
    return { mode: "LOCAL_FALLBACK", record };
  }
}

export async function deleteOpnameRecord(ownerUid: string, id: string): Promise<InventorySyncMode> {
  const nextCache = loadCachedOpnames(ownerUid).filter((x) => x.id !== id);
  saveCachedOpnames(ownerUid, nextCache);
  try {
    await deleteDoc(doc(firestoreDb, "users", ownerUid, "inventory_opnames", id));
    return "FIRESTORE";
  } catch {
    return "LOCAL_FALLBACK";
  }
}
