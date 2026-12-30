import type { ArticleMaster, GarmentSize, StockMovementItemDraft } from "../types/models";
import { GARMENT_SIZES, normalizeGarmentSize } from "../types/models";
import { resolveArticlePhoto } from "./articlePhoto";
import { parseLongInput } from "./formatters";

export const SKU_CATEGORY_MAP: Record<string, string> = {
  "1B": "TEE CASUAL PENDEK",
  "1J": "Tee grafis man",
  "2A": "POLO BASIC",
  "2B": "POLO CASUAL",
  "1M": "TEE BASIC",
  "7A": "JAKET",
  "1H": "TEE PANJANG CASUAL",
  "1D": "TEE PANJANG BASIC",
};

export const SKU_COLOR_MAP: Record<string, string> = {
  WHT: "WHITE",
  WBK: "WHITE BLACK",
  CKK: "COKELAT KHAKI",
  BGD: "BURGUNDY",
  BLK: "BLACK",
  BLN: "BLUE NAVY",
  HJT: "HIJAU TUA",
  GMS: "GREY MIST",
};

export const SURAT_JALAN_COMPANY = {
  name: "PT. IWAK BANDENG (IE-BE)",
  addressLine1: "RUKO EMERALD BOULEVARD EB1 NO.9-11",
  addressLine2: "HARAPAN INDAH BEKASI",
  phone: "TELP. (021) 29475980",
  stampTitle: "PT. IWAK BANDENG BEKASI",
  defaultCity: "Bekasi",
  defaultMaker: "SYAEFUL",
  defaultApprover: "JAJAT",
  defaultFooterNote: "Harap dicantumkan Alamat pengiriman / Expedisi",
};

export interface ParsedSku {
  rawSku: string;
  rawBarcode: string;
  articleCode: string;
  baseWithoutSize: string;
  categoryCode: string;
  categoryName: string;
  isKnownCategory: boolean;
  colorCode: string;
  colorName: string;
  isKnownColor: boolean;
  size: GarmentSize | "";
  isNumericOnly: boolean;
  hasSkuPattern: boolean;
}

export type SkuMatchSource =
  | "EXACT_BARCODE"
  | "EXACT_ARTICLE"
  | "EXACT_BASE"
  | "ARTICLE_COLOR"
  | "ARTICLE_PREFIX"
  | "PARSED"
  | "UNMAPPED_NUMERIC"
  | "NONE";

export interface ResolvedSkuScan {
  rawBarcode: string;
  parsed: ParsedSku;
  matchedArticle: ArticleMaster | null;
  matchSource: SkuMatchSource;
  resolvedArticleCode: string;
  resolvedCategoryCode: string;
  resolvedCategoryName: string;
  resolvedColorCode: string;
  resolvedColorName: string;
  resolvedSize: GarmentSize | "";
  isUnmappedNumeric: boolean;
}

const SIZE_SUFFIX_CANDIDATES: ReadonlyArray<[string, GarmentSize]> = [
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

function cleanScanToken(raw: string): string {
  return String(raw || "")
    .replace(/[\u0000-\u001F\u007F\r\n\t]+/g, "")
    .trim()
    .toUpperCase()
    .replace(/\s+/g, "");
}

export function isDigitsOnlyCode(raw: string): boolean {
  const clean = cleanScanToken(raw);
  return clean.length > 0 && /^\d+$/.test(clean);
}

function collectArticleBarcodes(article: ArticleMaster): string[] {
  const out: string[] = [];
  if (article.barcode) out.push(cleanScanToken(article.barcode));
  if (article.ean) out.push(cleanScanToken(article.ean));
  if (Array.isArray(article.barcodes)) {
    for (const b of article.barcodes) {
      if (b) out.push(cleanScanToken(String(b)));
    }
  }
  return out.filter(Boolean);
}

export function mapSkuCategoryCode(code: string): { name: string; known: boolean } {
  const clean = code.trim().toUpperCase();
  if (!clean) return { name: "", known: false };
  const mapped = SKU_CATEGORY_MAP[clean];
  return mapped ? { name: mapped, known: true } : { name: clean, known: false };
}

export function mapSkuColorCode(code: string): { name: string; known: boolean } {
  const clean = code.trim().toUpperCase();
  if (!clean) return { name: "", known: false };
  const mapped = SKU_COLOR_MAP[clean];
  return mapped ? { name: mapped, known: true } : { name: clean, known: false };
}

/**
 * Parses garment SKU codes such as A1BP8006WHTM:
 * - Preserves rawBarcode separately from parsed articleCode
 * - Never turns digits-only EAN/numeric barcodes into fake articleCode or categoryCode
 * - trailing size (S, M, L, XL, 2XL, 3XL, 4XL, 5XL; XXL normalized -> 2XL)
 * - 3-letter color code right before size (WHT -> WHITE, WBK, CKK, BGD, BLK, BLN, HJT, GMS)
 * - categoryCode: sku.slice(1, 3) (1B = TEE CASUAL PENDEK, etc.)
 */
export function parseSkuCode(rawInput: string): ParsedSku {
  const rawBarcode = cleanScanToken(rawInput);
  if (!rawBarcode) {
    return {
      rawSku: "",
      rawBarcode: "",
      articleCode: "",
      baseWithoutSize: "",
      categoryCode: "",
      categoryName: "",
      isKnownCategory: false,
      colorCode: "",
      colorName: "",
      isKnownColor: false,
      size: "",
      isNumericOnly: false,
      hasSkuPattern: false,
    };
  }

  // Digits-only barcodes (EAN-8, EAN-13, UPC, numeric IDs) have no garment SKU structure.
  // Keep articleCode empty so callers never overwrite articleCode with raw barcode digits.
  if (/^\d+$/.test(rawBarcode)) {
    return {
      rawSku: rawBarcode,
      rawBarcode,
      articleCode: "",
      baseWithoutSize: rawBarcode,
      categoryCode: "",
      categoryName: "",
      isKnownCategory: false,
      colorCode: "",
      colorName: "",
      isKnownColor: false,
      size: "",
      isNumericOnly: true,
      hasSkuPattern: false,
    };
  }

  let size: GarmentSize | "" = "";
  let baseWithoutSize = rawBarcode;

  for (const [suffix, normalized] of SIZE_SUFFIX_CANDIDATES) {
    if (rawBarcode.endsWith(suffix) && rawBarcode.length - suffix.length >= 3) {
      size = normalized;
      baseWithoutSize = rawBarcode.slice(0, rawBarcode.length - suffix.length);
      break;
    }
  }

  const categoryCode =
    rawBarcode.length >= 3 && /[A-Z]/.test(rawBarcode) ? rawBarcode.slice(1, 3) : "";
  const cat = mapSkuCategoryCode(categoryCode);

  let colorCode = "";
  let colorName = "";
  let isKnownColor = false;
  let articleCode = baseWithoutSize;

  if (baseWithoutSize.length >= 6) {
    const tail3 = baseWithoutSize.slice(-3);
    const beforeTail = baseWithoutSize.slice(0, -3);
    const knownColor = SKU_COLOR_MAP[tail3];
    if (knownColor) {
      colorCode = tail3;
      colorName = knownColor;
      isKnownColor = true;
      articleCode = beforeTail;
    } else if (/^[A-Z]{3}$/.test(tail3) && (/\d$/.test(beforeTail) || beforeTail.length >= 7)) {
      // Unlisted 3-letter color suffix right before size (e.g., A1BP8006NVY)
      colorCode = tail3;
      colorName = tail3;
      isKnownColor = false;
      articleCode = beforeTail;
    }
  }

  const hasSkuPattern =
    /[A-Z]/.test(rawBarcode) &&
    (cat.known ||
      isKnownColor ||
      Boolean(size) ||
      (/[A-Z]/.test(rawBarcode) && /\d/.test(rawBarcode)));

  return {
    rawSku: rawBarcode,
    rawBarcode,
    articleCode: articleCode || rawBarcode,
    baseWithoutSize,
    categoryCode,
    categoryName: cat.name,
    isKnownCategory: cat.known,
    colorCode,
    colorName,
    isKnownColor,
    size,
    isNumericOnly: false,
    hasSkuPattern,
  };
}

/**
 * Resolves a scanned barcode/SKU against Master SKU with strict matching order:
 * 1) Exact barcode / EAN match
 * 2) Exact articleCode match
 * 3) Exact baseWithoutSize match (non-numeric SKU)
 * 4) Parsed articleCode + colorCode match (non-numeric SKU)
 * 5) Parsed articleCode match (non-numeric SKU)
 * 6) Fallback: parser result (or UNMAPPED_NUMERIC if digits-only)
 */
export function resolveSkuScan(
  rawInput: string,
  articles: ArticleMaster[]
): ResolvedSkuScan {
  const parsed = parseSkuCode(rawInput);
  const rawBarcode = parsed.rawBarcode;

  if (!rawBarcode) {
    return {
      rawBarcode: "",
      parsed,
      matchedArticle: null,
      matchSource: "NONE",
      resolvedArticleCode: "",
      resolvedCategoryCode: "",
      resolvedCategoryName: "",
      resolvedColorCode: "",
      resolvedColorName: "",
      resolvedSize: "",
      isUnmappedNumeric: false,
    };
  }

  const activeFirst = [...articles].sort((a, b) => Number(a.archived) - Number(b.archived));

  const buildFromMatch = (
    matched: ArticleMaster,
    matchSource: SkuMatchSource
  ): ResolvedSkuScan => ({
    rawBarcode,
    parsed,
    matchedArticle: matched,
    matchSource,
    resolvedArticleCode: matched.articleCode || parsed.articleCode,
    resolvedCategoryCode: matched.categoryCode || parsed.categoryCode,
    resolvedCategoryName: matched.categoryName || parsed.categoryName || parsed.categoryCode,
    resolvedColorCode: matched.colorCode || parsed.colorCode,
    resolvedColorName: matched.colorName || parsed.colorName || parsed.colorCode,
    resolvedSize: parsed.size || "",
    isUnmappedNumeric: false,
  });

  // 1) Exact barcode / EAN match
  const exactBarcode = activeFirst.find((a) =>
    collectArticleBarcodes(a).includes(rawBarcode)
  );
  if (exactBarcode) return buildFromMatch(exactBarcode, "EXACT_BARCODE");

  // 2) Exact articleCode match
  const exactArticle = activeFirst.find(
    (a) => cleanScanToken(a.articleCode) === rawBarcode
  );
  if (exactArticle) return buildFromMatch(exactArticle, "EXACT_ARTICLE");

  // Digits-only string that didn't match any barcode/EAN or exact articleCode:
  // never force it into articleCode or trigger garment SKU pattern guessing.
  if (parsed.isNumericOnly) {
    return {
      rawBarcode,
      parsed,
      matchedArticle: null,
      matchSource: "UNMAPPED_NUMERIC",
      resolvedArticleCode: "",
      resolvedCategoryCode: "",
      resolvedCategoryName: "",
      resolvedColorCode: "",
      resolvedColorName: "",
      resolvedSize: "",
      isUnmappedNumeric: true,
    };
  }

  // 3) Exact base without size (e.g. A1BP8006WHT)
  const exactBase = activeFirst.find(
    (a) => cleanScanToken(a.articleCode) === parsed.baseWithoutSize
  );
  if (exactBase) return buildFromMatch(exactBase, "EXACT_BASE");

  // 4) Match articleCode + colorCode
  if (parsed.articleCode && parsed.colorCode) {
    const byArtColor = activeFirst.find(
      (a) =>
        cleanScanToken(a.articleCode) === parsed.articleCode &&
        cleanScanToken(a.colorCode) === parsed.colorCode
    );
    if (byArtColor) return buildFromMatch(byArtColor, "ARTICLE_COLOR");
  }

  // 5) Match articleCode only
  if (parsed.articleCode) {
    const byArtOnly = activeFirst.find(
      (a) => cleanScanToken(a.articleCode) === parsed.articleCode
    );
    if (byArtOnly) return buildFromMatch(byArtOnly, "ARTICLE_PREFIX");
  }

  // 6) Fallback to parser result
  return {
    rawBarcode,
    parsed,
    matchedArticle: null,
    matchSource: "PARSED",
    resolvedArticleCode: parsed.articleCode,
    resolvedCategoryCode: parsed.categoryCode,
    resolvedCategoryName: parsed.categoryName || parsed.categoryCode,
    resolvedColorCode: parsed.colorCode,
    resolvedColorName: parsed.colorName || parsed.colorCode,
    resolvedSize: parsed.size || "",
    isUnmappedNumeric: false,
  };
}

export function findArticleForSku(
  rawSku: string,
  articles: ArticleMaster[]
): ArticleMaster | null {
  return resolveSkuScan(rawSku, articles).matchedArticle;
}

export function formatIndonesianFullDate(dateKey: string): string {
  const months = [
    "Januari",
    "Februari",
    "Maret",
    "April",
    "Mei",
    "Juni",
    "Juli",
    "Agustus",
    "September",
    "Oktober",
    "November",
    "Desember",
  ];
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(dateKey);
  if (!m) return dateKey;
  const year = m[1];
  const monthIdx = Math.max(0, Math.min(11, parseInt(m[2], 10) - 1));
  const day = m[3];
  return `${day} ${months[monthIdx]} ${year}`;
}

function terbilangCore(n: number): string {
  const words = [
    "",
    "Satu",
    "Dua",
    "Tiga",
    "Empat",
    "Lima",
    "Enam",
    "Tujuh",
    "Delapan",
    "Sembilan",
    "Sepuluh",
    "Sebelas",
  ];
  const num = Math.floor(Math.abs(n));
  if (num < 12) return words[num];
  if (num < 20) return `${terbilangCore(num - 10)} Belas`;
  if (num < 100) {
    const rem = num % 10;
    return `${terbilangCore(Math.floor(num / 10))} Puluh${rem ? ` ${terbilangCore(rem)}` : ""}`;
  }
  if (num < 200) {
    const rem = num - 100;
    return `Seratus${rem ? ` ${terbilangCore(rem)}` : ""}`;
  }
  if (num < 1000) {
    const rem = num % 100;
    return `${terbilangCore(Math.floor(num / 100))} Ratus${rem ? ` ${terbilangCore(rem)}` : ""}`;
  }
  if (num < 2000) {
    const rem = num - 1000;
    return `Seribu${rem ? ` ${terbilangCore(rem)}` : ""}`;
  }
  if (num < 1_000_000) {
    const rem = num % 1000;
    return `${terbilangCore(Math.floor(num / 1000))} Ribu${rem ? ` ${terbilangCore(rem)}` : ""}`;
  }
  if (num < 1_000_000_000) {
    const rem = num % 1_000_000;
    return `${terbilangCore(Math.floor(num / 1_000_000))} Juta${rem ? ` ${terbilangCore(rem)}` : ""}`;
  }
  if (num < 1_000_000_000_000) {
    const rem = num % 1_000_000_000;
    return `${terbilangCore(Math.floor(num / 1_000_000_000))} Miliar${rem ? ` ${terbilangCore(rem)}` : ""}`;
  }
  const rem = num % 1_000_000_000_000;
  return `${terbilangCore(Math.floor(num / 1_000_000_000_000))} Triliun${rem ? ` ${terbilangCore(rem)}` : ""}`;
}

export function terbilangRupiah(amount: number): string {
  const rounded = Math.round(amount);
  if (!Number.isFinite(rounded) || rounded === 0) return "Nol Rupiah";
  const prefix = rounded < 0 ? "Minus " : "";
  return `${prefix}${terbilangCore(Math.abs(rounded)).replace(/\s+/g, " ").trim()} Rupiah`;
}

export function computeSuratJalanDiscount(
  rawDiscount: string,
  grossAmount: number
): { label: string; discountAmount: number; nettoAmount: number } {
  const clean = rawDiscount.trim();
  const safeGross = Math.max(0, Math.round(grossAmount));
  if (!clean || safeGross === 0) {
    return { label: clean || "-", discountAmount: 0, nettoAmount: safeGross };
  }

  // Tiered / percentage pattern e.g. "20%", "50+20%", "10 + 20"
  if (clean.includes("%") || /^\d+(?:\.\d+)?(?:\s*\+\s*\d+(?:\.\d+)?)+$/.test(clean)) {
    const pctParts = clean
      .replace(/%/g, "")
      .split("+")
      .map((s) => Number(s.trim().replace(",", ".")))
      .filter((n) => Number.isFinite(n) && n >= 0 && n <= 100);
    if (pctParts.length > 0) {
      let running = safeGross;
      for (const pct of pctParts) {
        running = (running * (100 - pct)) / 100;
      }
      const netto = Math.max(0, Math.min(safeGross, Math.round(running)));
      return {
        label: clean.includes("%") ? clean : `${pctParts.join("+")}%`,
        discountAmount: Math.max(0, safeGross - netto),
        nettoAmount: netto,
      };
    }
  }

  // Plain currency amount fallback
  const nominal = parseLongInput(clean, safeGross);
  if (nominal > 0) {
    return {
      label: clean,
      discountAmount: nominal,
      nettoAmount: Math.max(0, safeGross - nominal),
    };
  }

  return { label: clean, discountAmount: 0, nettoAmount: safeGross };
}

export interface SuratJalanMatrixRow {
  key: string;
  namaBarang: string;
  artikel: string;
  warna: string;
  qtyS: number;
  qtyM: number;
  qtyL: number;
  qtyXL: number;
  qty2XL: number;
  extraSizes: Record<string, number>;
  jml: number;
  harga: number;
  subtotal: number;
  keteranganNote: string;
  photoSrc?: string;
}

export function aggregateSuratJalanRows(
  items: StockMovementItemDraft[],
  articles: ArticleMaster[] = []
): SuratJalanMatrixRow[] {
  const rowMap = new Map<string, SuratJalanMatrixRow>();

  for (const item of items) {
    const qty = parseLongInput(item.qtyText, 10_000_000);
    if (qty <= 0) continue;
    const parsed = parseSkuCode(item.sku);
    const matched = findArticleForSku(item.sku, articles);

    const artikel = (
      item.articleCode?.trim() ||
      matched?.articleCode ||
      parsed.articleCode ||
      item.sku.trim() ||
      "-"
    ).toUpperCase();
    const warna = (
      item.colorName?.trim() ||
      matched?.colorName ||
      parsed.colorName ||
      parsed.colorCode ||
      "-"
    ).toUpperCase();
    const namaBarang =
      item.namaBarang?.trim() ||
      matched?.namaBarang ||
      item.categoryName?.trim() ||
      parsed.categoryName ||
      (item.sku.trim() ? item.sku.trim() : "Barang");
    const size = normalizeGarmentSize(item.size) || parsed.size || "L";
    const harga =
      parseLongInput(item.priceText, 100_000_000_000) ||
      (matched?.hargaDefault ?? 0);

    const key = `${artikel}|${warna}|${harga}`;
    let row = rowMap.get(key);
    if (!row) {
      row = {
        key,
        namaBarang,
        artikel,
        warna,
        qtyS: 0,
        qtyM: 0,
        qtyL: 0,
        qtyXL: 0,
        qty2XL: 0,
        extraSizes: {},
        jml: 0,
        harga,
        subtotal: 0,
        keteranganNote: item.itemNote?.trim() || "",
        photoSrc: resolveArticlePhoto(matched) || undefined,
      };
      rowMap.set(key, row);
    } else if (!row.photoSrc && matched) {
      const candidate = resolveArticlePhoto(matched);
      if (candidate) row.photoSrc = candidate;
    }

    if (size === "S") row.qtyS += qty;
    else if (size === "M") row.qtyM += qty;
    else if (size === "L") row.qtyL += qty;
    else if (size === "XL") row.qtyXL += qty;
    else if (size === "2XL") row.qty2XL += qty;
    else row.extraSizes[size] = (row.extraSizes[size] ?? 0) + qty;

    row.jml += qty;
    row.subtotal = row.jml * row.harga;
    if (item.itemNote?.trim() && !row.keteranganNote.includes(item.itemNote.trim())) {
      row.keteranganNote = row.keteranganNote
        ? `${row.keteranganNote}, ${item.itemNote.trim()}`
        : item.itemNote.trim();
    }
  }

  return Array.from(rowMap.values());
}

export function normalizeSizeList(raw: unknown): string[] {
  if (Array.isArray(raw)) {
    const out = raw
      .map((x) => normalizeGarmentSize(String(x || "")))
      .filter((x): x is GarmentSize => Boolean(x));
    return Array.from(new Set(out));
  }
  if (typeof raw === "string" && raw.trim()) {
    const out = raw
      .split(/[,;/|\s]+/)
      .map((x) => normalizeGarmentSize(x))
      .filter((x): x is GarmentSize => Boolean(x));
    return Array.from(new Set(out));
  }
  return [...GARMENT_SIZES];
}
