import {
  collection,
  deleteDoc,
  doc,
  onSnapshot,
  serverTimestamp,
  setDoc,
  updateDoc,
  writeBatch,
  type DocumentData,
  type Timestamp,
} from "firebase/firestore";
import { firebaseAuth, firestoreDb } from "../firebase/config";
import type { ArticleMaster, ArticleSource } from "../types/models";
import {
  mapSkuCategoryCode,
  mapSkuColorCode,
  normalizeSizeList,
  parseSkuCode,
} from "../utils/skuParser";

export type ArticleSyncMode = "FIRESTORE" | "CACHE" | "LOCAL_FALLBACK";

export interface ArticleDraftInput {
  existingId?: string | null;
  articleCode: string;
  namaBarang: string;
  categoryCode: string;
  categoryName: string;
  colorCode: string;
  colorName: string;
  hargaDefault: number;
  hargaModal?: number;
  sizes: string[];
  archived?: boolean;
  needsReview?: boolean;
  source?: ArticleSource;
  barcode?: string;
  ean?: string;
  barcodes?: string[];
}

const VALID_ID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;

function cacheKey(ownerUid: string): string {
  return `iebe_articles_cache_${ownerUid || "default"}`;
}

function barcodeMapKey(ownerUid: string): string {
  return `iebe_article_barcodes_${ownerUid || "default"}`;
}

function loadLocalBarcodeMap(ownerUid: string): Record<string, string> {
  try {
    const raw = localStorage.getItem(barcodeMapKey(ownerUid));
    if (!raw) return {};
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === "object" ? (parsed as Record<string, string>) : {};
  } catch {
    return {};
  }
}

function saveLocalBarcodeEntry(ownerUid: string, articleId: string, rawBarcode?: string): void {
  if (rawBarcode === undefined) return;
  const clean = rawBarcode.trim().toUpperCase().replace(/\s+/g, "");
  const map = loadLocalBarcodeMap(ownerUid);
  if (clean) {
    map[articleId] = clean;
  } else {
    delete map[articleId];
  }
  try {
    localStorage.setItem(barcodeMapKey(ownerUid), JSON.stringify(map));
  } catch {
    // Ignore storage quota errors
  }
}

function tsToMs(raw: unknown): number {
  if (!raw) return 0;
  if (typeof (raw as Timestamp).toMillis === "function") {
    return (raw as Timestamp).toMillis();
  }
  return typeof raw === "number" ? raw : 0;
}

export function articleLookupKey(articleCode: string, colorCode = ""): string {
  return `${articleCode.trim().toUpperCase().replace(/\s+/g, "")}|${colorCode
    .trim()
    .toUpperCase()
    .replace(/\s+/g, "")}`;
}

export function makeSafeArticleDocId(articleCode: string, colorCode = ""): string {
  const cleanArt = articleCode
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9_-]/g, "_");
  const cleanCol = colorCode
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9_-]/g, "_");
  const raw = cleanCol ? `art_${cleanArt}_${cleanCol}` : `art_${cleanArt}`;
  return raw.slice(0, 120);
}

export function loadCachedArticles(ownerUid: string): ArticleMaster[] {
  try {
    const raw = localStorage.getItem(cacheKey(ownerUid));
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed
      .filter((x) => x && typeof x === "object" && typeof x.articleCode === "string")
      .sort((a, b) => a.articleCode.localeCompare(b.articleCode));
  } catch {
    return [];
  }
}

export function saveCachedArticles(ownerUid: string, list: ArticleMaster[]): void {
  try {
    localStorage.setItem(cacheKey(ownerUid), JSON.stringify(list));
  } catch {
    // Ignore storage quota errors
  }
}

function mapArticle(id: string, d: DocumentData, localBarcodes: Record<string, string> = {}): ArticleMaster {
  const artCode = String(d.articleCode || "").trim().toUpperCase();
  const parsed = parseSkuCode(artCode);
  const catCode = String(d.categoryCode || parsed.categoryCode || "").trim().toUpperCase();
  const catInfo = mapSkuCategoryCode(catCode);
  const colCode = String(d.colorCode || "").trim().toUpperCase();
  const colInfo = mapSkuColorCode(colCode);

  const rawSource = String(d.source || "MANUAL");
  const rawSourceUpper = rawSource.toUpperCase();
  const source: ArticleSource =
    rawSourceUpper === "IMPORT" || rawSourceUpper === "AUTO_SKU"
      ? (rawSourceUpper as ArticleSource)
      : rawSourceUpper === "INVENTORY_SCAN_AUTO"
      ? "inventory_scan_auto"
      : "MANUAL";

  const cloudBarcode = String(d.barcode || "").trim().toUpperCase();
  const cloudEan = String(d.ean || "").trim().toUpperCase();
  const localBarcode = String(localBarcodes[id] || "").trim().toUpperCase();
  const barcodes = Array.isArray(d.barcodes)
    ? d.barcodes.map((b: unknown) => String(b || "").trim().toUpperCase()).filter(Boolean)
    : undefined;

  return {
    id,
    userId: String(d.userId || ""),
    articleCode: artCode,
    namaBarang: String(d.namaBarang || catInfo.name || artCode).trim(),
    categoryCode: catCode,
    categoryName: String(d.categoryName || catInfo.name || "").trim(),
    colorCode: colCode,
    colorName: String(d.colorName || (colCode ? colInfo.name : "")).trim(),
    hargaDefault: Math.max(0, Math.round(Number(d.hargaDefault || 0))),
    hargaModal:
      d.hargaModal !== undefined && d.hargaModal !== null && d.hargaModal !== ""
        ? Math.max(0, Math.round(Number(d.hargaModal || 0)))
        : undefined,
    sizes: normalizeSizeList(d.sizes),
    archived: Boolean(d.archived),
    needsReview: Boolean(d.needsReview),
    source,
    barcode: cloudBarcode || localBarcode || undefined,
    ean: cloudEan || undefined,
    barcodes,
    updatedByEmail: d.updatedByEmail ? String(d.updatedByEmail) : undefined,
    createdAtMs: tsToMs(d.createdAt),
    updatedAtMs: tsToMs(d.updatedAt),
  };
}

export function subscribeArticles(
  ownerUid: string,
  onData: (articles: ArticleMaster[], mode: ArticleSyncMode, detail: string) => void
) {
  const cached = loadCachedArticles(ownerUid);
  if (cached.length > 0) {
    onData(cached, "CACHE", `Cache lokal dimuat (${cached.length} artikel)`);
  }

  return onSnapshot(
    collection(firestoreDb, "users", ownerUid, "articles"),
    { includeMetadataChanges: true },
    (snap) => {
      const localBarcodes = loadLocalBarcodeMap(ownerUid);
      const list = snap.docs
        .map((d) => mapArticle(d.id, d.data(), localBarcodes))
        .sort(
          (a, b) =>
            Number(a.archived) - Number(b.archived) ||
            a.articleCode.localeCompare(b.articleCode) ||
            a.colorCode.localeCompare(b.colorCode)
        );
      saveCachedArticles(ownerUid, list);
      onData(
        list,
        snap.metadata.fromCache ? "CACHE" : "FIRESTORE",
        snap.metadata.fromCache
          ? `Mode Cache Offline (${list.length} artikel)`
          : `Firestore Live (${list.length} artikel)`
      );
    },
    (err) => {
      const fallback = loadCachedArticles(ownerUid);
      onData(
        fallback,
        "LOCAL_FALLBACK",
        `Fallback lokal aktif (${err.message || "Rules / koneksi belum aktif"})`
      );
    }
  );
}

function buildArticleFields(
  ownerUid: string,
  isOwner: boolean,
  draft: ArticleDraftInput,
  actorEmail: string
) {
  const articleCode = draft.articleCode.trim().toUpperCase().replace(/\s+/g, "").slice(0, 80);
  if (!articleCode) throw new Error("Kode artikel wajib diisi.");
  const parsed = parseSkuCode(articleCode);
  const categoryCode = (draft.categoryCode.trim() || parsed.categoryCode || "").toUpperCase().slice(0, 16);
  const catInfo = mapSkuCategoryCode(categoryCode);
  const categoryName = (draft.categoryName.trim() || catInfo.name || categoryCode).slice(0, 80);
  const colorCode = (draft.colorCode.trim() || "").toUpperCase().slice(0, 16);
  const colInfo = mapSkuColorCode(colorCode);
  const colorName = (draft.colorName.trim() || (colorCode ? colInfo.name : "")).slice(0, 60);
  const namaBarang = (draft.namaBarang.trim() || categoryName || articleCode).slice(0, 120);
  const hargaDefault = Math.max(0, Math.min(100_000_000_000, Math.round(draft.hargaDefault || 0)));
  const sizes = normalizeSizeList(draft.sizes).slice(0, 16);
  const source: ArticleSource = draft.source ?? "MANUAL";

  const payload: Record<string, unknown> = {
    userId: ownerUid,
    articleCode,
    namaBarang,
    categoryCode,
    categoryName,
    colorCode,
    colorName,
    hargaDefault,
    sizes,
    archived: Boolean(draft.archived),
    source,
    updatedAt: serverTimestamp(),
  };

  if (draft.needsReview !== undefined) {
    payload.needsReview = Boolean(draft.needsReview);
  }

  if (actorEmail) payload.updatedByEmail = actorEmail;
  if (isOwner && draft.hargaModal !== undefined && Number.isFinite(draft.hargaModal)) {
    payload.hargaModal = Math.max(0, Math.min(100_000_000_000, Math.round(draft.hargaModal)));
  }

  return {
    articleCode,
    namaBarang,
    categoryCode,
    categoryName,
    colorCode,
    colorName,
    hargaDefault,
    hargaModal:
      isOwner && draft.hargaModal !== undefined && Number.isFinite(draft.hargaModal)
        ? Math.max(0, Math.min(100_000_000_000, Math.round(draft.hargaModal)))
        : undefined,
    sizes,
    archived: Boolean(draft.archived),
    needsReview: Boolean(draft.needsReview),
    source,
    payload,
  };
}

export async function saveArticle(
  ownerUid: string,
  isOwner: boolean,
  draft: ArticleDraftInput
): Promise<{ mode: ArticleSyncMode; article: ArticleMaster; errorMessage?: string }> {
  const actorEmail = (firebaseAuth.currentUser?.email ?? "").trim().toLowerCase().slice(0, 120);
  const built = buildArticleFields(ownerUid, isOwner, draft, actorEmail);
  const targetId =
    draft.existingId && VALID_ID_REGEX.test(draft.existingId)
      ? draft.existingId
      : makeSafeArticleDocId(built.articleCode, built.colorCode);
  const nowMs = Date.now();

  const localRecord: ArticleMaster = {
    id: targetId,
    userId: ownerUid,
    articleCode: built.articleCode,
    namaBarang: built.namaBarang,
    categoryCode: built.categoryCode,
    categoryName: built.categoryName,
    colorCode: built.colorCode,
    colorName: built.colorName,
    hargaDefault: built.hargaDefault,
    hargaModal: built.hargaModal,
    sizes: built.sizes,
    archived: built.archived,
    needsReview: built.needsReview,
    source: built.source,
    updatedByEmail: actorEmail || undefined,
    createdAtMs: nowMs,
    updatedAtMs: nowMs,
  };

  const writeToCloud = async (payload: Record<string, unknown>, tryUpdateFirst: boolean) => {
    const ref = doc(firestoreDb, "users", ownerUid, "articles", targetId);
    if (tryUpdateFirst) {
      const { userId: _u, ...updateFields } = payload;
      try {
        await updateDoc(ref, updateFields);
        return;
      } catch (updErr) {
        const code = String((updErr as { code?: string })?.code || "");
        if (code === "not-found") {
          await setDoc(ref, {
            ...payload,
            createdAt: serverTimestamp(),
          });
          return;
        }
        throw updErr;
      }
    }
    await setDoc(ref, {
      ...payload,
      createdAt: serverTimestamp(),
    });
  };

  const saveLocalCache = (mode: ArticleSyncMode, errMsg?: string) => {
    saveLocalBarcodeEntry(ownerUid, targetId, draft.barcode);
    const localBarcodes = loadLocalBarcodeMap(ownerUid);
    const cached = loadCachedArticles(ownerUid);
    const existing = cached.find((a) => a.id === targetId);
    const mergedBarcode =
      draft.barcode !== undefined
        ? draft.barcode.trim().toUpperCase() || undefined
        : localBarcodes[targetId] || existing?.barcode;
    const merged: ArticleMaster = {
      ...localRecord,
      barcode: mergedBarcode,
      ean: draft.ean?.trim().toUpperCase() || existing?.ean,
      barcodes: draft.barcodes ?? existing?.barcodes,
      createdAtMs: existing?.createdAtMs || nowMs,
      hargaModal: isOwner ? built.hargaModal : existing?.hargaModal,
    };
    const next = [merged, ...cached.filter((a) => a.id !== targetId)];
    saveCachedArticles(ownerUid, next);
    return { mode, article: merged, errorMessage: errMsg };
  };

  try {
    await writeToCloud(built.payload, Boolean(draft.existingId));
    return saveLocalCache("FIRESTORE");
  } catch (primaryErr) {
    // Compatibility fallback if live Firestore rules don't yet include needsReview or inventory_scan_auto
    const hasNewFields =
      "needsReview" in built.payload || built.payload.source === "inventory_scan_auto";
    if (hasNewFields) {
      try {
        const legacyPayload: Record<string, unknown> = { ...built.payload };
        delete legacyPayload.needsReview;
        if (legacyPayload.source === "inventory_scan_auto") {
          legacyPayload.source = "AUTO_SKU";
        }
        await writeToCloud(legacyPayload, Boolean(draft.existingId));
        return saveLocalCache("FIRESTORE");
      } catch (legacyErr) {
        const msg =
          legacyErr instanceof Error
            ? legacyErr.message
            : primaryErr instanceof Error
            ? primaryErr.message
            : "Gagal sinkron ke Firestore";
        return saveLocalCache("LOCAL_FALLBACK", msg);
      }
    }
    const msg =
      primaryErr instanceof Error ? primaryErr.message : "Gagal sinkron ke Firestore";
    return saveLocalCache("LOCAL_FALLBACK", msg);
  }
}

export async function saveArticlesBulk(
  ownerUid: string,
  isOwner: boolean,
  existingArticles: ArticleMaster[],
  drafts: ArticleDraftInput[],
  conflictMode: "UPDATE" | "SKIP"
): Promise<{ inserted: number; updated: number; skipped: number; mode: ArticleSyncMode }> {
  const actorEmail = (firebaseAuth.currentUser?.email ?? "").trim().toLowerCase().slice(0, 120);
  const existingMap = new Map<string, ArticleMaster>();
  for (const a of existingArticles) {
    existingMap.set(articleLookupKey(a.articleCode, a.colorCode), a);
  }

  let inserted = 0;
  let updated = 0;
  let skipped = 0;
  const nowMs = Date.now();
  const nextCacheMap = new Map(existingArticles.map((a) => [a.id, a]));
  const ops: Array<{ id: string; isUpdate: boolean; payload: Record<string, unknown> }> = [];

  for (const draft of drafts) {
    if (!draft.articleCode.trim()) continue;
    const built = buildArticleFields(
      ownerUid,
      isOwner,
      { ...draft, source: draft.source ?? "IMPORT" },
      actorEmail
    );
    const key = articleLookupKey(built.articleCode, built.colorCode);
    const match = existingMap.get(key);

    if (match && conflictMode === "SKIP") {
      skipped += 1;
      continue;
    }

    const id = match ? match.id : makeSafeArticleDocId(built.articleCode, built.colorCode);
    const isUpdate = Boolean(match);
    if (isUpdate) updated += 1;
    else inserted += 1;

    const record: ArticleMaster = {
      id,
      userId: ownerUid,
      articleCode: built.articleCode,
      namaBarang: built.namaBarang,
      categoryCode: built.categoryCode,
      categoryName: built.categoryName,
      colorCode: built.colorCode,
      colorName: built.colorName,
      hargaDefault: built.hargaDefault,
      hargaModal: isOwner ? built.hargaModal ?? match?.hargaModal : match?.hargaModal,
      sizes: built.sizes,
      archived: match ? match.archived : false,
      source: "IMPORT",
      updatedByEmail: actorEmail || undefined,
      createdAtMs: match?.createdAtMs || nowMs,
      updatedAtMs: nowMs,
    };
    existingMap.set(key, record);
    nextCacheMap.set(id, record);
    ops.push({ id, isUpdate, payload: built.payload });
  }

  saveCachedArticles(ownerUid, Array.from(nextCacheMap.values()));

  if (ops.length === 0) {
    return { inserted: 0, updated: 0, skipped, mode: "FIRESTORE" };
  }

  try {
    for (let i = 0; i < ops.length; i += 350) {
      const batch = writeBatch(firestoreDb);
      for (const op of ops.slice(i, i + 350)) {
        const ref = doc(firestoreDb, "users", ownerUid, "articles", op.id);
        if (op.isUpdate) {
          const { userId: _u, ...updateFields } = op.payload;
          batch.update(ref, updateFields);
        } else {
          batch.set(ref, { ...op.payload, createdAt: serverTimestamp() });
        }
      }
      await batch.commit();
    }
    return { inserted, updated, skipped, mode: "FIRESTORE" };
  } catch {
    return { inserted, updated, skipped, mode: "LOCAL_FALLBACK" };
  }
}

export async function setArticleArchived(
  ownerUid: string,
  article: ArticleMaster,
  archived: boolean
): Promise<ArticleSyncMode> {
  const actorEmail = (firebaseAuth.currentUser?.email ?? "").trim().toLowerCase().slice(0, 120);
  const cached = loadCachedArticles(ownerUid).map((a) =>
    a.id === article.id ? { ...a, archived, updatedAtMs: Date.now() } : a
  );
  saveCachedArticles(ownerUid, cached);
  try {
    await updateDoc(doc(firestoreDb, "users", ownerUid, "articles", article.id), {
      archived,
      ...(actorEmail ? { updatedByEmail: actorEmail } : {}),
      updatedAt: serverTimestamp(),
    });
    return "FIRESTORE";
  } catch {
    return "LOCAL_FALLBACK";
  }
}

export async function deleteArticle(ownerUid: string, articleId: string): Promise<ArticleSyncMode> {
  const cached = loadCachedArticles(ownerUid).filter((a) => a.id !== articleId);
  saveCachedArticles(ownerUid, cached);
  try {
    await deleteDoc(doc(firestoreDb, "users", ownerUid, "articles", articleId));
    return "FIRESTORE";
  } catch {
    return "LOCAL_FALLBACK";
  }
}
