import type {
  DailySaleEntry,
  MonthlySheetRow,
  MovementType,
  SalesChannel,
  StockMovement,
} from "../types/models";
import { isReturnMovementType, normalizeGarmentSize } from "../types/models";

const idNumberFmt = new Intl.NumberFormat("id-ID");

export function formatRupiah(amount: number): string {
  const prefix = amount < 0 ? "-Rp " : "Rp ";
  return `${prefix}${idNumberFmt.format(Math.round(Math.abs(amount)))}`;
}

export function formatNumber(value: number): string {
  return idNumberFmt.format(Math.round(value));
}

export function formatCompactRupiah(amount: number): string {
  const abs = Math.abs(amount);
  const sign = amount < 0 ? "-" : "";
  if (abs >= 1_000_000_000) return `${sign}${(abs / 1_000_000_000).toFixed(2).replace(".", ",")} M`;
  if (abs >= 1_000_000) return `${sign}${(abs / 1_000_000).toFixed(1).replace(".", ",")} jt`;
  if (abs >= 1_000) return `${sign}${Math.round(abs / 1_000)} rb`;
  return `${sign}${Math.round(abs)}`;
}

export function formatPercent(value: number | null): string {
  if (value === null || Number.isNaN(value)) return "-";
  const sign = value > 0 ? "+" : "";
  return `${sign}${value.toFixed(2).replace(".", ",")}%`;
}

export function formatTurnoverPercent(value: number | null): string {
  if (value === null || Number.isNaN(value)) return "-";
  return `${value.toFixed(1).replace(".", ",")}%`;
}

export const CALENDAR_MONTHS: ReadonlyArray<[number, string]> = [
  [1, "JANUARI"],
  [2, "FEBRUARI"],
  [3, "MARET"],
  [4, "APRIL"],
  [5, "MEI"],
  [6, "JUNI"],
  [7, "JULI"],
  [8, "AGUSTUS"],
  [9, "SEPTEMBER"],
  [10, "OKTOBER"],
  [11, "NOVEMBER"],
  [12, "DESEMBER"],
];

export function monthFullName(monthIndex: number): string {
  return CALENDAR_MONTHS.find(([idx]) => idx === monthIndex)?.[1] ?? "JANUARI";
}

export function monthShortName(monthIndex: number): string {
  const names = ["-", "Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des"];
  return names[monthIndex] ?? "-";
}

export function todayDateKey(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function parseDateKeyParts(dateKey: string): [number, number] {
  const parts = dateKey.split("-");
  const yRaw = parseInt(parts[0] || "2026", 10);
  const mRaw = parseInt(parts[1] || "12", 10);
  const year = Number.isFinite(yRaw) ? Math.min(2030, Math.max(2024, yRaw)) : 2026;
  const month = Number.isFinite(mRaw) ? Math.min(12, Math.max(1, mRaw)) : 12;
  return [year, month];
}

export function formatDateDisplay(dateKey: string): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(dateKey);
  if (!match) return dateKey;
  const year = parseInt(match[1], 10);
  const month = parseInt(match[2], 10);
  const day = parseInt(match[3], 10);
  return `${day} ${monthShortName(month)} ${year}`;
}

export function formatDateTimeMs(ms: number): string {
  if (!ms) return "-";
  const d = new Date(ms);
  return new Intl.DateTimeFormat("id-ID", {
    day: "numeric",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  }).format(d);
}

export function parseLongInput(raw: string, max = 1_000_000_000_000): number {
  const digits = raw.replace(/\D+/g, "");
  if (!digits) return 0;
  const num = Number(digits);
  if (!Number.isFinite(num)) return 0;
  return Math.min(max, Math.max(0, Math.floor(num)));
}

export function extractManualSjReference(rawNote: string): string {
  const trimmed = rawNote.trim();
  const refMatch = /(?:^|·\s*)Ref:\s*([^·]+)/i.exec(trimmed);
  if (refMatch?.[1]?.trim()) return refMatch[1].trim().slice(0, 60);
  const leadingToken = (trimmed.split("·")[0] ?? "").trim();
  if (/^(SJ-|DO-)/i.test(leadingToken)) return leadingToken.slice(0, 60);
  return "";
}

export function splitSjAndNote(rawNote: string): [string, string] {
  const trimmed = rawNote.trim();
  const match = /^(SJ-(?:GD|MT|RT|PB|SP)-\d{4}-\d{3,})(?:\s*·\s*(.*))?$/.exec(trimmed);
  if (match) {
    return [match[1], (match[2] ?? "").trim()];
  }
  return ["", trimmed];
}

export function stripManualRefPrefix(rawNote: string): string {
  const [sj, afterSj] = splitSjAndNote(rawNote);
  const base = sj ? afterSj : rawNote.trim();
  return base.replace(/^(?:Ref:\s*[^·]+(?:\s*·\s*)?)/i, "").trim();
}

export function formatSjWithNote(sjNumber: string, extraNote: string): string {
  const cleanSj = sjNumber.trim();
  const cleanNote = extraNote.trim();
  if (!cleanSj) return cleanNote.slice(0, 200);
  if (!cleanNote) return cleanSj.slice(0, 200);
  return `${cleanSj} · ${cleanNote}`.slice(0, 200);
}

export function resolveReferenceNo(mov: StockMovement): string {
  if (mov.referenceNo.trim()) return mov.referenceNo.trim();
  const [sj] = splitSjAndNote(mov.note);
  if (sj) return sj;
  return extractManualSjReference(mov.note);
}

export function resolveSizeLabel(mov: StockMovement): string {
  return normalizeGarmentSize(mov.size);
}

export function movementSjPrefix(
  type: MovementType,
  isGudangPengiriman = false,
  isSupplierReceipt = false
): string {
  if (isSupplierReceipt) return "SJ-SP";
  if (isGudangPengiriman) return "SJ-PB";
  if (type === "STOK_AWAL") return "SJ-SA";
  if (type === "IN_NEW" || type === "IN_REGULAR") return "SJ-GD";
  if (type === "TRANSFER_OUT" || type === "TRANSFER_IN") return "SJ-MT";
  if (isReturnMovementType(type)) return "SJ-RT";
  return "SJ-RT";
}

export function generateNextSjNumber(
  type: MovementType,
  dateKey: string,
  existingMovements: StockMovement[],
  isGudangPengiriman = false,
  isSupplierReceipt = false
): string {
  return generateSequentialSjNumbers(
    type,
    dateKey,
    existingMovements,
    1,
    isGudangPengiriman,
    isSupplierReceipt
  )[0];
}

export function generateSequentialSjNumbers(
  type: MovementType,
  dateKey: string,
  existingMovements: StockMovement[],
  count: number,
  isGudangPengiriman = false,
  isSupplierReceipt = false
): string[] {
  if (count <= 0) return [];
  const prefix = movementSjPrefix(type, isGudangPengiriman, isSupplierReceipt);
  const [year, month] = parseDateKeyParts(dateKey);
  const yyMM = `${String(year % 100).padStart(2, "0")}${String(month).padStart(2, "0")}`;
  const regex = new RegExp(`\\b${prefix}-${yyMM}-(\\d+)\\b`);
  let maxSeq = 0;
  for (const mov of existingMovements) {
    const combined = `${mov.referenceNo} ${mov.note}`;
    const m = regex.exec(combined);
    if (m?.[1]) {
      const n = parseInt(m[1], 10);
      if (Number.isFinite(n) && n > maxSeq) maxSeq = n;
    }
  }
  return Array.from({ length: count }, (_, idx) => {
    const seq = Math.max(1, maxSeq + idx + 1);
    return `${prefix}-${yyMM}-${String(seq).padStart(3, "0")}`;
  });
}

export function computeSpgCutoffNoticeWib(): string {
  const now = new Date();
  const wibStr = new Intl.DateTimeFormat("en-GB", {
    timeZone: "Asia/Jakarta",
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
  }).format(now);
  const [hh, mm] = wibStr.split(":").map((x) => parseInt(x, 10) || 0);
  const curMinutes = hh * 60 + mm;
  const remaining = Math.min(24 * 60, Math.max(1, 24 * 60 - curMinutes));
  const hours = Math.floor(remaining / 60);
  const minutes = remaining % 60;
  const remainText =
    hours > 0 && minutes > 0
      ? `${hours} jam ${minutes} menit`
      : hours > 0
      ? `${hours} jam`
      : `${minutes} menit`;
  return `Batas input SPG pukul 00:00 WIB · Sisa ${remainText} hari ini`;
}

export function buildMonthlyRowsFromDailyEntries(entries: DailySaleEntry[]): MonthlySheetRow[] {
  if (entries.length === 0) return [];
  const channels: SalesChannel[] = ["RAMAYANA", "MATAHARI"];
  const rows: MonthlySheetRow[] = [];
  for (const ch of channels) {
    for (const [monthIdx, monthName] of CALENDAR_MONTHS) {
      const mEntries = entries.filter((e) => e.channel === ch && e.monthIndex === monthIdx);
      const sum = (yr: number) => {
        const list = mEntries.filter((e) => e.year === yr);
        return {
          qty: list.reduce((a, b) => a + b.qty, 0),
          rev: list.reduce((a, b) => a + b.revenue, 0),
          prj: list.length > 0 && list.every((e) => e.status === "PRJ") ? "PRJ" : "",
        };
      };
      const y24 = sum(2024);
      const y25 = sum(2025);
      const y26 = sum(2026);
      const y27 = sum(2027);
      rows.push({
        id: `${ch.toLowerCase()}_${String(monthIdx).padStart(2, "0")}`,
        channel: ch,
        monthIndex: monthIdx,
        monthName,
        qty2024: y24.qty,
        rev2024: y24.rev,
        qty2025: y25.qty,
        rev2025: y25.rev,
        qty2026: y26.qty,
        rev2026: y26.rev,
        qty2027: y27.qty,
        rev2027: y27.rev,
        tag2025: y25.prj,
        tag2026: y26.prj,
      });
    }
  }
  return rows;
}
