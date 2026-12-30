import type { ArticleMaster, GarmentSize, StockMovementItemDraft } from "../types/models";
import { GARMENT_SIZES, normalizeGarmentSize } from "../types/models";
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
  articleCode: string;
  baseWithoutSize: string;
  categoryCode: string;
  categoryName: string;
  isKnownCategory: boolean;
  colorCode: string;
  colorName: string;
  isKnownColor: boolean;
  size: GarmentSize | "";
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
 * - sku.slice(1, 3) -> categoryCode (1B = TEE CASUAL PENDEK)
 * - trailing size (S, M, L, XL, 2XL, 3XL, 4XL, 5XL; XXL normalized -> 2XL)
 * - 3-letter color code right before size (WHT -> WHITE, WBK, CKK, BGD, BLK, BLN, HJT, GMS)
 * - remaining prefix -> articleCode (e.g. A1BP8006)
 */
export function parseSkuCode(rawInput: string): ParsedSku {
  const rawSku = rawInput.trim().toUpperCase().replace(/\s+/g, "");
  if (!rawSku) {
    return {
      rawSku: "",
      articleCode: "",
      baseWithoutSize: "",
      categoryCode: "",
      categoryName: "",
      isKnownCategory: false,
      colorCode: "",
      colorName: "",
      isKnownColor: false,
      size: "",
    };
  }

  const categoryCode = rawSku.length >= 3 ? rawSku.slice(1, 3) : "";
  const cat = mapSkuCategoryCode(categoryCode);

  let size: GarmentSize | "" = "";
  let baseWithoutSize = rawSku;

  for (const [suffix, normalized] of SIZE_SUFFIX_CANDIDATES) {
    if (rawSku.endsWith(suffix) && rawSku.length - suffix.length >= 3) {
      size = normalized;
      baseWithoutSize = rawSku.slice(0, rawSku.length - suffix.length);
      break;
    }
  }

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

  return {
    rawSku,
    articleCode: articleCode || rawSku,
    baseWithoutSize,
    categoryCode,
    categoryName: cat.name,
    isKnownCategory: cat.known,
    colorCode,
    colorName,
    isKnownColor,
    size,
  };
}

export function findArticleForSku(
  rawSku: string,
  articles: ArticleMaster[]
): ArticleMaster | null {
  const parsed = parseSkuCode(rawSku);
  if (!parsed.rawSku) return null;

  const activeFirst = [...articles].sort((a, b) => Number(a.archived) - Number(b.archived));
  const norm = (s: string) => s.trim().toUpperCase().replace(/\s+/g, "");

  // 1) Exact match on full raw SKU
  const exactRaw = activeFirst.find((a) => norm(a.articleCode) === parsed.rawSku);
  if (exactRaw) return exactRaw;

  // 2) Exact match on base without size (e.g. A1BP8006WHT)
  const exactBase = activeFirst.find((a) => norm(a.articleCode) === parsed.baseWithoutSize);
  if (exactBase) return exactBase;

  // 3) Match articleCode + colorCode
  if (parsed.colorCode) {
    const byArtColor = activeFirst.find(
      (a) =>
        norm(a.articleCode) === parsed.articleCode &&
        norm(a.colorCode) === parsed.colorCode
    );
    if (byArtColor) return byArtColor;
  }

  // 4) Match articleCode only
  const byArtOnly = activeFirst.find((a) => norm(a.articleCode) === parsed.articleCode);
  return byArtOnly ?? null;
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
      parsed.articleCode ||
      matched?.articleCode ||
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
      };
      rowMap.set(key, row);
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
