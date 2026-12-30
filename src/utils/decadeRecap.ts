import type { ArticleMaster, ChannelFilter, DailySaleEntry } from "../types/models";
import { parseProductCategory, productCategoryLabel } from "../types/models";
import { downloadTextFile, sanitizeCsvCell } from "./exports";
import { monthFullName } from "./formatters";
import { SKU_CATEGORY_MAP, findArticleForSku, parseSkuCode } from "./skuParser";

const CSV_BOM = "\uFEFF";

export const OFFICIAL_CATEGORY_CODES = ["1B", "1J", "2A", "2B", "1M", "7A", "1H", "1D"] as const;

export type DecadeBucketKey = "D1" | "D2" | "D3";

export interface DecadeSummary {
  key: DecadeBucketKey;
  label: string;
  rangeLabel: string;
  qty: number;
  revenue: number;
  sharePct: number;
  prevRevenue: number | null;
  deltaAmount: number | null;
  deltaPct: number | null;
}

export interface CategoryDecadeRow {
  code: string;
  label: string;
  isOfficial: boolean;
  qtyD1: number;
  revD1: number;
  qtyD2: number;
  revD2: number;
  qtyD3: number;
  revD3: number;
  totalQty: number;
  totalRevenue: number;
  sharePct: number;
}

export interface DecadeRecapResult {
  year: number;
  monthIndex: number;
  monthLabel: string;
  lastDay: number;
  decades: [DecadeSummary, DecadeSummary, DecadeSummary];
  categoryRows: CategoryDecadeRow[];
  totalQty: number;
  totalRevenue: number;
}

export function getDaysInMonth(year: number, monthIndex: number): number {
  return new Date(year, monthIndex, 0).getDate();
}

function getDayFromDateKey(dateKey: string): number {
  const m = /^\d{4}-\d{2}-(\d{2})$/.exec(dateKey);
  return m ? parseInt(m[1], 10) : 0;
}

function resolveDecade(day: number): DecadeBucketKey {
  if (day <= 10) return "D1";
  if (day <= 20) return "D2";
  return "D3";
}

function resolveEntryCategory(
  entry: DailySaleEntry,
  articles: ArticleMaster[]
): { code: string; label: string; isOfficial: boolean } {
  // 1) Try detecting official 2-digit SKU code inside note (e.g. A1BP8006WHTM or [1B])
  const noteUp = (entry.note || "").toUpperCase();
  const skuTokenMatch = noteUp.match(/\b([A-Z]\d[A-Z0-9]{4,})\b/);
  if (skuTokenMatch) {
    const token = skuTokenMatch[1];
    const parsed = parseSkuCode(token);
    const matchedArt = findArticleForSku(token, articles);
    const code = (matchedArt?.categoryCode || parsed.categoryCode || "").toUpperCase();
    if (code && SKU_CATEGORY_MAP[code]) {
      return { code, label: SKU_CATEGORY_MAP[code], isOfficial: true };
    }
    if (code) {
      return { code, label: matchedArt?.categoryName || code, isOfficial: false };
    }
  }

  // 2) Check explicit categoryCode inside productCategory (if already 2-digit like 1B, 1J, etc.)
  const rawCat = (entry.productCategory || "").trim().toUpperCase();
  if (SKU_CATEGORY_MAP[rawCat]) {
    return { code: rawCat, label: SKU_CATEGORY_MAP[rawCat], isOfficial: true };
  }

  // 3) Check official fallback mapping (e.g. H1 -> 1H)
  if (rawCat === "H1") {
    return { code: "1H", label: SKU_CATEGORY_MAP["1H"], isOfficial: true };
  }

  // 4) Fallback to legacy productCategory label
  const legacy = parseProductCategory(rawCat);
  return {
    code: legacy,
    label: productCategoryLabel(legacy),
    isOfficial: false,
  };
}

export function computeDecadeCategoryRecap(params: {
  entries: DailySaleEntry[];
  articles: ArticleMaster[];
  year: number;
  monthIndex: number;
  channelFilter: ChannelFilter;
  storeFilterId: string;
}): DecadeRecapResult {
  const { entries, articles, year, monthIndex, channelFilter, storeFilterId } = params;
  const lastDay = getDaysInMonth(year, monthIndex);
  const monthLabel = monthFullName(monthIndex);

  const prevMonthIndex = monthIndex === 1 ? 12 : monthIndex - 1;
  const prevYear = monthIndex === 1 ? year - 1 : year;
  const prevLastDay = getDaysInMonth(prevYear, prevMonthIndex);

  const filteredAll = entries.filter((e) => {
    if (channelFilter !== "ALL" && e.channel !== channelFilter) return false;
    if (storeFilterId !== "ALL" && e.storeId !== storeFilterId) return false;
    return true;
  });

  const currentMonthEntries = filteredAll.filter(
    (e) => e.year === year && e.monthIndex === monthIndex
  );
  const prevD3Entries = filteredAll.filter((e) => {
    if (e.year !== prevYear || e.monthIndex !== prevMonthIndex) return false;
    const d = getDayFromDateKey(e.dateKey);
    return d >= 21 && d <= prevLastDay;
  });

  const prevD3Revenue = prevD3Entries.reduce((s, e) => s + e.revenue, 0);
  const hasPrevD3Data = prevD3Entries.length > 0;

  let qtyD1 = 0, revD1 = 0;
  let qtyD2 = 0, revD2 = 0;
  let qtyD3 = 0, revD3 = 0;

  const catMap = new Map<string, CategoryDecadeRow>();
  for (const code of OFFICIAL_CATEGORY_CODES) {
    catMap.set(code, {
      code,
      label: SKU_CATEGORY_MAP[code],
      isOfficial: true,
      qtyD1: 0,
      revD1: 0,
      qtyD2: 0,
      revD2: 0,
      qtyD3: 0,
      revD3: 0,
      totalQty: 0,
      totalRevenue: 0,
      sharePct: 0,
    });
  }

  for (const entry of currentMonthEntries) {
    const day = getDayFromDateKey(entry.dateKey);
    const decade = resolveDecade(day || 1);
    const qty = entry.qty || 0;
    const rev = entry.revenue || 0;

    if (decade === "D1") {
      qtyD1 += qty;
      revD1 += rev;
    } else if (decade === "D2") {
      qtyD2 += qty;
      revD2 += rev;
    } else {
      qtyD3 += qty;
      revD3 += rev;
    }

    const cat = resolveEntryCategory(entry, articles);
    let row = catMap.get(cat.code);
    if (!row) {
      row = {
        code: cat.code,
        label: cat.label,
        isOfficial: cat.isOfficial,
        qtyD1: 0,
        revD1: 0,
        qtyD2: 0,
        revD2: 0,
        qtyD3: 0,
        revD3: 0,
        totalQty: 0,
        totalRevenue: 0,
        sharePct: 0,
      };
      catMap.set(cat.code, row);
    }

    if (decade === "D1") {
      row.qtyD1 += qty;
      row.revD1 += rev;
    } else if (decade === "D2") {
      row.qtyD2 += qty;
      row.revD2 += rev;
    } else {
      row.qtyD3 += qty;
      row.revD3 += rev;
    }
    row.totalQty += qty;
    row.totalRevenue += rev;
  }

  const totalQty = qtyD1 + qtyD2 + qtyD3;
  const totalRevenue = revD1 + revD2 + revD3;

  const pct = (part: number, total: number) => (total > 0 ? (part / total) * 100 : 0);
  const deltaInfo = (curr: number, prev: number | null) => {
    if (prev === null) return { deltaAmount: null, deltaPct: null };
    const deltaAmount = curr - prev;
    const deltaPct = prev > 0 ? ((curr - prev) / prev) * 100 : null;
    return { deltaAmount, deltaPct };
  };

  const d1Prev = hasPrevD3Data ? prevD3Revenue : null;
  const d1Delta = deltaInfo(revD1, d1Prev);
  const d2Delta = deltaInfo(revD2, revD1 > 0 || qtyD1 > 0 ? revD1 : null);
  const d3Delta = deltaInfo(revD3, revD2 > 0 || qtyD2 > 0 ? revD2 : null);

  const decades: [DecadeSummary, DecadeSummary, DecadeSummary] = [
    {
      key: "D1",
      label: "Dekade 1",
      rangeLabel: `1–10 ${monthLabel.slice(0, 3)}`,
      qty: qtyD1,
      revenue: revD1,
      sharePct: pct(revD1, totalRevenue),
      prevRevenue: d1Prev,
      deltaAmount: d1Delta.deltaAmount,
      deltaPct: d1Delta.deltaPct,
    },
    {
      key: "D2",
      label: "Dekade 2",
      rangeLabel: `11–20 ${monthLabel.slice(0, 3)}`,
      qty: qtyD2,
      revenue: revD2,
      sharePct: pct(revD2, totalRevenue),
      prevRevenue: revD1 > 0 || qtyD1 > 0 ? revD1 : null,
      deltaAmount: d2Delta.deltaAmount,
      deltaPct: d2Delta.deltaPct,
    },
    {
      key: "D3",
      label: "Dekade 3",
      rangeLabel: `21–${lastDay} ${monthLabel.slice(0, 3)}`,
      qty: qtyD3,
      revenue: revD3,
      sharePct: pct(revD3, totalRevenue),
      prevRevenue: revD2 > 0 || qtyD2 > 0 ? revD2 : null,
      deltaAmount: d3Delta.deltaAmount,
      deltaPct: d3Delta.deltaPct,
    },
  ];

  const categoryRows = Array.from(catMap.values())
    .map((r) => ({ ...r, sharePct: pct(r.totalRevenue, totalRevenue) }))
    .filter((r) => r.isOfficial || r.totalQty > 0 || r.totalRevenue > 0);

  return {
    year,
    monthIndex,
    monthLabel,
    lastDay,
    decades,
    categoryRows,
    totalQty,
    totalRevenue,
  };
}

export function downloadDecadeRecapCsv(recap: DecadeRecapResult) {
  const lines: string[] = [];
  lines.push(`REKAP DEKADE & KATEGORI - ${recap.monthLabel.toUpperCase()} ${recap.year}`);
  lines.push("");
  lines.push("RINGKASAN DEKADE");
  lines.push("DEKADE,PERIODE,QTY,OMZET_NETTO,KONTRIBUSI_PCT,SELISIH_RP,SELISIH_PCT");
  for (const d of recap.decades) {
    lines.push(
      [
        sanitizeCsvCell(d.label),
        sanitizeCsvCell(d.rangeLabel),
        d.qty,
        d.revenue,
        d.sharePct.toFixed(1),
        d.deltaAmount ?? "",
        d.deltaPct !== null ? d.deltaPct.toFixed(1) : "",
      ].join(",")
    );
  }
  lines.push(["TOTAL", "", recap.totalQty, recap.totalRevenue, "100.0", "", ""].join(","));
  lines.push("");
  lines.push("MATRIKS KATEGORI x PERIODE");
  lines.push(
    `KODE,KATEGORI,QTY_1_10,NILAI_1_10,QTY_11_20,NILAI_11_20,QTY_21_${recap.lastDay},NILAI_21_${recap.lastDay},TOTAL_QTY,TOTAL_NILAI,KONTRIBUSI_PCT`
  );
  for (const r of recap.categoryRows) {
    lines.push(
      [
        sanitizeCsvCell(r.code),
        sanitizeCsvCell(r.label),
        r.qtyD1,
        r.revD1,
        r.qtyD2,
        r.revD2,
        r.qtyD3,
        r.revD3,
        r.totalQty,
        r.totalRevenue,
        r.sharePct.toFixed(1),
      ].join(",")
    );
  }
  lines.push(
    [
      "TOTAL",
      "",
      recap.decades[0].qty,
      recap.decades[0].revenue,
      recap.decades[1].qty,
      recap.decades[1].revenue,
      recap.decades[2].qty,
      recap.decades[2].revenue,
      recap.totalQty,
      recap.totalRevenue,
      "100.0",
    ].join(",")
  );

  downloadTextFile(
    `rekap_dekade_kategori_${recap.year}_${String(recap.monthIndex).padStart(2, "0")}.csv`,
    CSV_BOM + lines.join("\r\n"),
    "text/csv;charset=utf-8"
  );
}

export async function downloadDecadeRecapExcel(recap: DecadeRecapResult) {
  const XLSX = await import("xlsx");
  const wb = XLSX.utils.book_new();

  const decadeSheet = XLSX.utils.json_to_sheet([
    ...recap.decades.map((d) => ({
      Dekade: d.label,
      Periode: d.rangeLabel,
      Qty: d.qty,
      "Omzet / Netto": d.revenue,
      "Kontribusi (%)": Number(d.sharePct.toFixed(1)),
      "Selisih (Rp)": d.deltaAmount ?? "-",
      "Selisih (%)": d.deltaPct !== null ? Number(d.deltaPct.toFixed(1)) : "-",
    })),
    {
      Dekade: "TOTAL",
      Periode: `${recap.monthLabel} ${recap.year}`,
      Qty: recap.totalQty,
      "Omzet / Netto": recap.totalRevenue,
      "Kontribusi (%)": 100,
      "Selisih (Rp)": "-",
      "Selisih (%)": "-",
    },
  ]);
  XLSX.utils.book_append_sheet(wb, decadeSheet, "Rekap Dekade");

  const catSheet = XLSX.utils.json_to_sheet([
    ...recap.categoryRows.map((r) => ({
      Kode: r.code,
      Kategori: r.label,
      "Qty 1-10": r.qtyD1,
      "Nilai 1-10": r.revD1,
      "Qty 11-20": r.qtyD2,
      "Nilai 11-20": r.revD2,
      [`Qty 21-${recap.lastDay}`]: r.qtyD3,
      [`Nilai 21-${recap.lastDay}`]: r.revD3,
      "Total Qty": r.totalQty,
      "Total Nilai": r.totalRevenue,
      "Kontribusi (%)": Number(r.sharePct.toFixed(1)),
    })),
    {
      Kode: "TOTAL",
      Kategori: "",
      "Qty 1-10": recap.decades[0].qty,
      "Nilai 1-10": recap.decades[0].revenue,
      "Qty 11-20": recap.decades[1].qty,
      "Nilai 11-20": recap.decades[1].revenue,
      [`Qty 21-${recap.lastDay}`]: recap.decades[2].qty,
      [`Nilai 21-${recap.lastDay}`]: recap.decades[2].revenue,
      "Total Qty": recap.totalQty,
      "Total Nilai": recap.totalRevenue,
      "Kontribusi (%)": 100,
    },
  ]);
  XLSX.utils.book_append_sheet(wb, catSheet, "Matriks Kategori");

  XLSX.writeFile(
    wb,
    `rekap_dekade_kategori_${recap.year}_${String(recap.monthIndex).padStart(2, "0")}.xlsx`
  );
}
