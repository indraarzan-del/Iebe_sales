import type { ArticleMaster } from "../types/models";
import type { ArticleDraftInput } from "../services/articleRepository";
import { downloadTextFile, sanitizeCsvCell } from "./exports";
import { mapSkuCategoryCode, mapSkuColorCode, normalizeSizeList, parseSkuCode } from "./skuParser";

const CSV_BOM = "\uFEFF";

export const ARTICLE_CSV_HEADERS = [
  "articleCode",
  "namaBarang",
  "categoryCode",
  "categoryName",
  "colorCode",
  "colorName",
  "hargaDefault",
  "hargaModal",
  "sizes",
  "archived",
  "source",
  "photoUrl",
] as const;

export function buildArticlesCsv(articles: ArticleMaster[], includeHargaModal: boolean): string {
  const headers = includeHargaModal
    ? [...ARTICLE_CSV_HEADERS]
    : ARTICLE_CSV_HEADERS.filter((h) => h !== "hargaModal");

  const lines: string[] = [headers.join(",")];
  for (const a of articles) {
    const row = headers.map((h) => {
      switch (h) {
        case "articleCode":
          return sanitizeCsvCell(a.articleCode);
        case "namaBarang":
          return sanitizeCsvCell(a.namaBarang);
        case "categoryCode":
          return sanitizeCsvCell(a.categoryCode);
        case "categoryName":
          return sanitizeCsvCell(a.categoryName);
        case "colorCode":
          return sanitizeCsvCell(a.colorCode);
        case "colorName":
          return sanitizeCsvCell(a.colorName);
        case "hargaDefault":
          return String(Math.round(a.hargaDefault || 0));
        case "hargaModal":
          return a.hargaModal !== undefined ? String(Math.round(a.hargaModal)) : "";
        case "sizes":
          return sanitizeCsvCell(a.sizes.join("|"));
        case "archived":
          return a.archived ? "true" : "false";
        case "source":
          return sanitizeCsvCell(a.source);
        case "photoUrl":
          return sanitizeCsvCell(a.photoUrl || "");
      }
    });
    lines.push(row.join(","));
  }
  return CSV_BOM + lines.join("\n");
}

export function downloadArticlesCsv(articles: ArticleMaster[], includeHargaModal: boolean) {
  const csv = buildArticlesCsv(articles, includeHargaModal);
  const stamp = new Date().toISOString().slice(0, 10);
  downloadTextFile(`master_artikel_iebe_${stamp}.csv`, csv, "text/csv;charset=utf-8");
}

export function downloadArticlesJson(articles: ArticleMaster[], includeHargaModal: boolean) {
  const cleaned = articles.map((a) => ({
    articleCode: a.articleCode,
    namaBarang: a.namaBarang,
    categoryCode: a.categoryCode,
    categoryName: a.categoryName,
    colorCode: a.colorCode,
    colorName: a.colorName,
    hargaDefault: a.hargaDefault,
    ...(includeHargaModal && a.hargaModal !== undefined ? { hargaModal: a.hargaModal } : {}),
    sizes: a.sizes,
    archived: a.archived,
    source: a.source,
    ...(a.photoUrl ? { photoUrl: a.photoUrl } : {}),
    ...(a.photoData ? { photoData: a.photoData } : {}),
    updatedAtMs: a.updatedAtMs,
  }));
  const stamp = new Date().toISOString().slice(0, 10);
  downloadTextFile(
    `backup_master_artikel_${stamp}.json`,
    JSON.stringify(cleaned, null, 2),
    "application/json;charset=utf-8"
  );
}

export async function downloadArticlesExcel(articles: ArticleMaster[], includeHargaModal: boolean) {
  const XLSX = await import("xlsx");
  const rows = articles.map((a) => {
    const base: Record<string, string | number | boolean> = {
      articleCode: a.articleCode,
      namaBarang: a.namaBarang,
      categoryCode: a.categoryCode,
      categoryName: a.categoryName,
      colorCode: a.colorCode,
      colorName: a.colorName,
      hargaDefault: Math.round(a.hargaDefault || 0),
      sizes: a.sizes.join("|"),
      archived: a.archived,
      source: a.source,
      photoUrl: a.photoUrl || "",
    };
    if (includeHargaModal) {
      base.hargaModal = a.hargaModal !== undefined ? Math.round(a.hargaModal) : "";
    }
    return base;
  });

  const ws = XLSX.utils.json_to_sheet(rows);
  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, ws, "Master Artikel");
  const stamp = new Date().toISOString().slice(0, 10);
  XLSX.writeFile(wb, `master_artikel_iebe_${stamp}.xlsx`);
}

function normalizeHeaderKey(raw: string): string {
  return raw.toLowerCase().replace(/[^a-z0-9]/g, "");
}

function parsePriceCell(val: unknown): number {
  if (typeof val === "number" && Number.isFinite(val)) return Math.max(0, Math.round(val));
  const digits = String(val ?? "").replace(/[^\d]/g, "");
  return digits ? Math.max(0, parseInt(digits, 10) || 0) : 0;
}

export interface ParsedImportRow {
  rowNumber: number;
  draft: ArticleDraftInput;
  errors: string[];
  isDuplicate: boolean;
}

function mapRawObjectToDraft(raw: Record<string, unknown>, isOwner: boolean): {
  draft: ArticleDraftInput;
  errors: string[];
} {
  const norm = new Map<string, unknown>();
  for (const [k, v] of Object.entries(raw)) {
    norm.set(normalizeHeaderKey(k), v);
  }
  const pick = (...keys: string[]) => {
    for (const k of keys) {
      const val = norm.get(normalizeHeaderKey(k));
      if (val !== undefined && val !== null && String(val).trim() !== "") return String(val).trim();
    }
    return "";
  };

  const rawCode = pick("articleCode", "kodeArtikel", "artikel", "sku", "code");
  const parsed = parseSkuCode(rawCode);
  const articleCode = rawCode.toUpperCase().replace(/\s+/g, "");

  const categoryCode = (pick("categoryCode", "kodeKategori", "catCode") || parsed.categoryCode).toUpperCase();
  const catInfo = mapSkuCategoryCode(categoryCode);
  const categoryName = pick("categoryName", "kategori", "namaKategori") || catInfo.name || categoryCode;

  const colorCode = (pick("colorCode", "kodeWarna") || parsed.colorCode).toUpperCase();
  const colInfo = mapSkuColorCode(colorCode);
  const colorName = pick("colorName", "warna", "namaWarna") || colInfo.name || colorCode;

  const namaBarang = pick("namaBarang", "nama", "description", "deskripsi", "artikelNama") || categoryName || articleCode;
  const hargaDefault = parsePriceCell(pick("hargaDefault", "harga", "hargaJual", "price"));
  const rawModal = pick("hargaModal", "modal", "hpp", "cost");
  const hargaModal = isOwner && rawModal ? parsePriceCell(rawModal) : undefined;
  const sizesRaw = pick("sizes", "size", "ukuran");
  const sizes = normalizeSizeList(sizesRaw);

  const rawPhotoUrl = pick("photoUrl", "fotoUrl", "foto", "imageUrl", "gambar");
  const rawPhotoData = pick("photoData", "imageData");

  const errors: string[] = [];
  if (!articleCode) errors.push("Kode artikel kosong");
  if (!namaBarang) errors.push("Nama barang kosong");

  return {
    draft: {
      articleCode,
      namaBarang,
      categoryCode,
      categoryName,
      colorCode,
      colorName,
      hargaDefault,
      ...(isOwner && hargaModal !== undefined ? { hargaModal } : {}),
      ...(rawPhotoUrl ? { photoUrl: rawPhotoUrl } : {}),
      ...(rawPhotoData ? { photoData: rawPhotoData } : {}),
      sizes,
      source: "IMPORT",
    },
    errors,
  };
}

export async function parseArticleImportFile(
  file: File,
  existingArticles: ArticleMaster[],
  isOwner: boolean
): Promise<ParsedImportRow[]> {
  const ext = file.name.split(".").pop()?.toLowerCase() ?? "";
  let objects: Array<Record<string, unknown>> = [];

  if (ext === "json") {
    const text = await file.text();
    const parsed = JSON.parse(text);
    objects = Array.isArray(parsed) ? parsed : [];
  } else {
    const XLSX = await import("xlsx");
    const buffer = await file.arrayBuffer();
    const wb = XLSX.read(buffer, { type: "array" });
    const firstSheet = wb.SheetNames[0];
    if (!firstSheet) return [];
    const ws = wb.Sheets[firstSheet];
    objects = XLSX.utils.sheet_to_json<Record<string, unknown>>(ws, { defval: "" });
  }

  const existingKeys = new Set(
    existingArticles.map(
      (a) =>
        `${a.articleCode.trim().toUpperCase()}|${a.colorCode.trim().toUpperCase()}`
    )
  );
  const seenKeys = new Set<string>();

  return objects.map((obj, idx) => {
    const { draft, errors } = mapRawObjectToDraft(obj, isOwner);
    const key = `${draft.articleCode.trim().toUpperCase()}|${draft.colorCode.trim().toUpperCase()}`;
    const isDuplicate = Boolean(draft.articleCode && (existingKeys.has(key) || seenKeys.has(key)));
    if (draft.articleCode) seenKeys.add(key);
    return {
      rowNumber: idx + 2,
      draft,
      errors,
      isDuplicate,
    };
  });
}
