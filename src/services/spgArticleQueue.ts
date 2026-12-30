import type { ArticleMaster, ArticleSource } from "../types/models";
import { normalizeSizeList, parseSkuCode } from "../utils/skuParser";
import { saveArticle } from "./articleRepository";

export interface PendingSpgArticle {
  id: string;
  rawSku: string;
  articleCode: string;
  categoryCode: string;
  categoryName: string;
  colorCode: string;
  colorName: string;
  namaBarang: string;
  hargaDefault: number;
  size: string;
  source?: ArticleSource;
  needsReview?: boolean;
  queuedAtMs: number;
}

function queueKey(ownerUid: string): string {
  return `iebe_pending_articles_${ownerUid || "default"}`;
}

export function loadPendingSpgArticles(ownerUid: string): PendingSpgArticle[] {
  try {
    const raw = localStorage.getItem(queueKey(ownerUid));
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? (parsed as PendingSpgArticle[]) : [];
  } catch {
    return [];
  }
}

function saveQueue(ownerUid: string, list: PendingSpgArticle[]): void {
  try {
    localStorage.setItem(queueKey(ownerUid), JSON.stringify(list));
  } catch {
    // Ignore quota errors
  }
}

export function enqueuePendingSpgArticle(
  ownerUid: string,
  item: Omit<PendingSpgArticle, "id" | "queuedAtMs">
): PendingSpgArticle[] {
  const current = loadPendingSpgArticles(ownerUid);
  const exists = current.some(
    (x) =>
      x.articleCode === item.articleCode &&
      x.colorCode === item.colorCode &&
      x.size === item.size
  );
  if (exists) return current;
  const next: PendingSpgArticle[] = [
    {
      ...item,
      id: `q_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
      queuedAtMs: Date.now(),
    },
    ...current,
  ].slice(0, 100);
  saveQueue(ownerUid, next);
  return next;
}

export function removePendingSpgArticle(ownerUid: string, id: string): PendingSpgArticle[] {
  const next = loadPendingSpgArticles(ownerUid).filter((x) => x.id !== id);
  saveQueue(ownerUid, next);
  return next;
}

export function removePendingSpgArticleByCode(
  ownerUid: string,
  articleCode: string,
  colorCode = ""
): PendingSpgArticle[] {
  const normArt = articleCode.trim().toUpperCase();
  const normCol = colorCode.trim().toUpperCase();
  const next = loadPendingSpgArticles(ownerUid).filter(
    (x) =>
      !(
        x.articleCode.toUpperCase() === normArt &&
        (!normCol || x.colorCode.toUpperCase() === normCol)
      )
  );
  saveQueue(ownerUid, next);
  return next;
}

export async function autoRegisterSkuOrQueue(params: {
  ownerUid: string;
  isOwner: boolean;
  canWriteMaster: boolean;
  rawSku: string;
  fallbackColorName?: string;
  fallbackSize?: string;
  price?: number;
  existingArticles: ArticleMaster[];
}): Promise<"EXISTS" | "SAVED_CLOUD" | "SAVED_LOCAL" | "QUEUED_FOR_ADMIN" | "SKIPPED"> {
  const clean = params.rawSku.trim().toUpperCase().replace(/\s+/g, "");
  if (clean.length < 4) return "SKIPPED";
  const parsed = parseSkuCode(clean);
  if (parsed.isNumericOnly || !parsed.hasSkuPattern || !parsed.articleCode) {
    return "SKIPPED";
  }

  const alreadyExists = params.existingArticles.some(
    (a) =>
      a.articleCode.toUpperCase() === parsed.articleCode &&
      (!parsed.colorCode || !a.colorCode || a.colorCode.toUpperCase() === parsed.colorCode)
  );
  if (alreadyExists) return "EXISTS";

  const namaBarang = parsed.categoryName || parsed.articleCode;
  const colorName = params.fallbackColorName?.trim() || parsed.colorName || parsed.colorCode;
  const size = params.fallbackSize?.trim() || parsed.size || "L";
  const hargaDefault = Math.max(0, Math.round(params.price || 0));

  if (!params.canWriteMaster) {
    enqueuePendingSpgArticle(params.ownerUid, {
      rawSku: clean,
      articleCode: parsed.articleCode,
      categoryCode: parsed.categoryCode,
      categoryName: parsed.categoryName,
      colorCode: parsed.colorCode,
      colorName,
      namaBarang,
      hargaDefault,
      size,
    });
    return "QUEUED_FOR_ADMIN";
  }

  try {
    const res = await saveArticle(params.ownerUid, params.isOwner, {
      articleCode: parsed.articleCode,
      namaBarang,
      categoryCode: parsed.categoryCode,
      categoryName: parsed.categoryName,
      colorCode: parsed.colorCode,
      colorName,
      hargaDefault,
      sizes: normalizeSizeList([size]),
      source: "AUTO_SKU",
    });
    return res.mode === "FIRESTORE" ? "SAVED_CLOUD" : "SAVED_LOCAL";
  } catch {
    enqueuePendingSpgArticle(params.ownerUid, {
      rawSku: clean,
      articleCode: parsed.articleCode,
      categoryCode: parsed.categoryCode,
      categoryName: parsed.categoryName,
      colorCode: parsed.colorCode,
      colorName,
      namaBarang,
      hargaDefault,
      size,
    });
    return "QUEUED_FOR_ADMIN";
  }
}

export async function flushPendingSpgQueue(
  ownerUid: string,
  isOwner: boolean
): Promise<{ synced: number; remaining: number }> {
  const queue = loadPendingSpgArticles(ownerUid);
  if (queue.length === 0) return { synced: 0, remaining: 0 };
  let synced = 0;
  const failed: PendingSpgArticle[] = [];
  for (const q of queue) {
    try {
      const res = await saveArticle(ownerUid, isOwner, {
        articleCode: q.articleCode,
        namaBarang: q.namaBarang,
        categoryCode: q.categoryCode,
        categoryName: q.categoryName,
        colorCode: q.colorCode,
        colorName: q.colorName,
        hargaDefault: q.hargaDefault,
        sizes: normalizeSizeList([q.size]),
        needsReview: q.needsReview ?? false,
        source: q.source ?? "AUTO_SKU",
      });
      if (res.mode === "FIRESTORE") {
        synced += 1;
      } else {
        failed.push(q);
      }
    } catch {
      failed.push(q);
    }
  }
  saveQueue(ownerUid, failed);
  return { synced, remaining: failed.length };
}
