import type { ArticleMaster, GarmentSize } from "../types/models";
import { GARMENT_SIZES } from "../types/models";

/**
 * Pemetaan resmi kategori IE-BE khusus antarmuka Mobile SPG.
 * Tidak memuat kategori lama (SP, 1H duplikat, CONTER/COUNTER, BARU).
 */
export const SPG_IEBE_CATEGORY_MAP: Record<string, string> = {
  "1B": "TEE CASUAL PENDEK",
  "2A": "POLO BASIC",
  "2B": "POLO CASUAL",
  "1H": "TEE PANJANG CASUAL",
  "1D": "TEE BASIC PANJANG",
  "7A": "JAKET",
  "1M": "TEE BASIC MAN",
};

export const SPG_IEBE_COLOR_MAP: Record<string, string> = {
  WHT: "WHITE",
  WBK: "WHITE BLACK",
  CKK: "COKELAT KHAKI",
  BGD: "BURGUNDY",
  BLK: "BLACK",
  BLN: "BLUE NAVY",
  HJT: "HIJAU TUA",
  GMS: "GREY MIST",
};

export const SPG_SIZES: readonly GarmentSize[] = GARMENT_SIZES;

const SIZE_SUFFIX_MAP: ReadonlyArray<[string, GarmentSize]> = [
  ["XXXXXL", "5XL"],
  ["5XL", "5XL"],
  ["XXXXL", "4XL"],
  ["4XL", "4XL"],
  ["XXXL", "3XL"],
  ["3XL", "3XL"],
  ["XXL", "2XL"],
  ["2XL", "2XL"],
  ["XL", "XL"],
  ["L", "L"],
  ["M", "M"],
  ["S", "S"],
];

const LEGACY_CATEGORY_NAMES = new Set([
  "SP",
  "CONTER",
  "COUNTER",
  "BARU",
  "NEW_PRODUCT",
  "NEW PRODUK",
  "REGULER",
]);

export interface SpgParsedSku {
  rawInput: string;
  sku: string;
  articleCode: string;
  baseWithoutSize: string;
  categoryCode: string;
  categoryName: string;
  isKnownCategory: boolean;
  colorCode: string;
  colorName: string;
  size: GarmentSize;
  hasExplicitSize: boolean;
  isNumericOnly: boolean;
}

export interface SpgResolvedSku {
  parsed: SpgParsedSku;
  matchedArticle: ArticleMaster | null;
  existsInDatabase: boolean;
  articleCode: string;
  namaBarang: string;
  categoryCode: string;
  categoryName: string;
  colorCode: string;
  colorName: string;
  size: GarmentSize;
  unitPrice: number;
}

export function cleanSpgBarcode(raw: string): string {
  return String(raw || "")
    .replace(/[\u0000-\u001F\u007F\r\n\t]+/g, "")
    .trim()
    .toUpperCase()
    .replace(/\s+/g, "");
}

export function mapSpgCategoryName(categoryCode: string, fallbackName = ""): string {
  const code = categoryCode.trim().toUpperCase();
  if (code && SPG_IEBE_CATEGORY_MAP[code]) {
    return SPG_IEBE_CATEGORY_MAP[code];
  }
  const cleanFallback = fallbackName.trim();
  if (cleanFallback && !LEGACY_CATEGORY_NAMES.has(cleanFallback.toUpperCase())) {
    return cleanFallback;
  }
  return code || "KATEGORI IE-BE";
}

export function mapSpgColorName(colorCode: string, fallbackName = ""): string {
  const code = colorCode.trim().toUpperCase();
  if (code && SPG_IEBE_COLOR_MAP[code]) {
    return SPG_IEBE_COLOR_MAP[code];
  }
  return fallbackName.trim() || code || "-";
}

export function parseSpgSku(rawInput: string): SpgParsedSku {
  const sku = cleanSpgBarcode(rawInput);
  if (!sku) {
    return {
      rawInput: "",
      sku: "",
      articleCode: "",
      baseWithoutSize: "",
      categoryCode: "",
      categoryName: "",
      isKnownCategory: false,
      colorCode: "",
      colorName: "",
      size: "L",
      hasExplicitSize: false,
      isNumericOnly: false,
    };
  }

  if (/^\d+$/.test(sku)) {
    return {
      rawInput: sku,
      sku,
      articleCode: "",
      baseWithoutSize: sku,
      categoryCode: "",
      categoryName: "",
      isKnownCategory: false,
      colorCode: "",
      colorName: "",
      size: "L",
      hasExplicitSize: false,
      isNumericOnly: true,
    };
  }

  let size: GarmentSize = "L";
  let hasExplicitSize = false;
  let baseWithoutSize = sku;

  for (const [suffix, normalized] of SIZE_SUFFIX_MAP) {
    if (sku.endsWith(suffix) && sku.length - suffix.length >= 3) {
      size = normalized;
      hasExplicitSize = true;
      baseWithoutSize = sku.slice(0, sku.length - suffix.length);
      break;
    }
  }

  const categoryCode = sku.length >= 3 && /[A-Z]/.test(sku) ? sku.slice(1, 3) : "";
  const isKnownCategory = Boolean(categoryCode && SPG_IEBE_CATEGORY_MAP[categoryCode]);
  const categoryName = isKnownCategory ? SPG_IEBE_CATEGORY_MAP[categoryCode] : categoryCode;

  let colorCode = "";
  let colorName = "";
  let articleCode = baseWithoutSize;

  if (baseWithoutSize.length >= 6) {
    const tail3 = baseWithoutSize.slice(-3);
    const beforeTail = baseWithoutSize.slice(0, -3);
    if (SPG_IEBE_COLOR_MAP[tail3]) {
      colorCode = tail3;
      colorName = SPG_IEBE_COLOR_MAP[tail3];
      articleCode = beforeTail;
    } else if (/^[A-Z]{3}$/.test(tail3) && (/\d$/.test(beforeTail) || beforeTail.length >= 7)) {
      colorCode = tail3;
      colorName = tail3;
      articleCode = beforeTail;
    }
  }

  return {
    rawInput: sku,
    sku,
    articleCode: articleCode || sku,
    baseWithoutSize,
    categoryCode,
    categoryName,
    isKnownCategory,
    colorCode,
    colorName,
    size,
    hasExplicitSize,
    isNumericOnly: false,
  };
}

function articleMatchesBarcode(article: ArticleMaster, token: string): boolean {
  if (article.barcode && cleanSpgBarcode(article.barcode) === token) return true;
  if (article.ean && cleanSpgBarcode(article.ean) === token) return true;
  if (Array.isArray(article.barcodes)) {
    return article.barcodes.some((b) => cleanSpgBarcode(String(b || "")) === token);
  }
  return false;
}

export function resolveSpgSku(rawInput: string, articles: ArticleMaster[]): SpgResolvedSku {
  const parsed = parseSpgSku(rawInput);
  const activeFirst = [...articles].sort((a, b) => Number(a.archived) - Number(b.archived));

  const matched =
    activeFirst.find((a) => articleMatchesBarcode(a, parsed.sku)) ||
    activeFirst.find((a) => cleanSpgBarcode(a.articleCode) === parsed.sku) ||
    (!parsed.isNumericOnly
      ? activeFirst.find((a) => cleanSpgBarcode(a.articleCode) === parsed.baseWithoutSize) ||
        (parsed.articleCode && parsed.colorCode
          ? activeFirst.find(
              (a) =>
                cleanSpgBarcode(a.articleCode) === parsed.articleCode &&
                cleanSpgBarcode(a.colorCode) === parsed.colorCode
            )
          : undefined) ||
        (parsed.articleCode
          ? activeFirst.find((a) => cleanSpgBarcode(a.articleCode) === parsed.articleCode)
          : undefined)
      : undefined) ||
    null;

  if (matched) {
    const catCode = (matched.categoryCode || parsed.categoryCode || "").toUpperCase();
    const catName = mapSpgCategoryName(catCode, matched.categoryName || parsed.categoryName);
    const colCode = (matched.colorCode || parsed.colorCode || "").toUpperCase();
    const colName = mapSpgColorName(colCode, matched.colorName || parsed.colorName);
    return {
      parsed,
      matchedArticle: matched,
      existsInDatabase: true,
      articleCode: matched.articleCode || parsed.articleCode || parsed.sku,
      namaBarang:
        matched.namaBarang && !LEGACY_CATEGORY_NAMES.has(matched.namaBarang.trim().toUpperCase())
          ? matched.namaBarang
          : catName,
      categoryCode: catCode,
      categoryName: catName,
      colorCode: colCode,
      colorName: colName,
      size: parsed.size,
      unitPrice: Math.max(0, Math.round(matched.hargaDefault || 0)),
    };
  }

  const catCode = parsed.categoryCode.toUpperCase();
  const catName = mapSpgCategoryName(catCode, parsed.categoryName);
  const colCode = parsed.colorCode.toUpperCase();
  const colName = mapSpgColorName(colCode, parsed.colorName);

  return {
    parsed,
    matchedArticle: null,
    existsInDatabase: false,
    articleCode: parsed.articleCode || "",
    namaBarang: catName || parsed.articleCode || parsed.sku,
    categoryCode: catCode,
    categoryName: catName,
    colorCode: colCode,
    colorName: colName,
    size: parsed.size,
    unitPrice: 0,
  };
}

/**
 * Putar konfirmasi suara beep singkat dan getaran 100ms saat barcode terbaca.
 */
export function playScanFeedback(): void {
  try {
    if (typeof navigator !== "undefined" && typeof navigator.vibrate === "function") {
      navigator.vibrate(100);
    }
  } catch {
    // Abaikan jika perangkat tidak mendukung getaran
  }

  try {
    const AudioCtx =
      window.AudioContext ||
      (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = "sine";
    osc.frequency.setValueAtTime(1420, ctx.currentTime);
    gain.gain.setValueAtTime(0.12, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.12);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 0.13);
    osc.onended = () => {
      void ctx.close().catch(() => {});
    };
  } catch {
    // Abaikan jika browser memblokir AudioContext
  }
}

export function describeSpgFirestoreError(err: unknown): string {
  if (!err || typeof err !== "object") {
    return "Koneksi internet terputus atau gagal terhubung ke database.";
  }
  const code = String((err as { code?: string }).code || "");
  const message = String((err as { message?: string }).message || "");
  if (code === "permission-denied" || /permission/i.test(message)) {
    return "Izin simpan ke Firestore dibatasi oleh aturan keamanan untuk akun SPG ini. Data dicatat di penyimpanan lokal.";
  }
  if (code === "unavailable" || /offline|network|fetch/i.test(message) || !navigator.onLine) {
    return "Koneksi internet terputus. Periksa jaringan lalu coba lagi.";
  }
  return message || "Gagal menyimpan data ke Firestore.";
}

export function formatTimeShort(ms: number): string {
  if (!ms) return "--:--";
  try {
    return new Date(ms).toLocaleTimeString("id-ID", {
      hour: "2-digit",
      minute: "2-digit",
    });
  } catch {
    return "--:--";
  }
}
