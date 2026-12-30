import type {
  ArticleMaster,
  GarmentSize,
  InventoryLocationType,
  InventoryOpnameRecord,
  StockMovement,
  StoreOutlet,
  WarehouseStockStatus,
} from "../types/models";
import {
  normalizeGarmentSize,
  parseMovementStatus,
} from "../types/models";
import { isWarehouseEntityId, warehouseStockDelta } from "./analytics";
import { downloadTextFile, sanitizeCsvCell } from "./exports";
import { findArticleForSku, parseSkuCode } from "./skuParser";

const CSV_BOM = "\uFEFF";

export interface InventorySizeMatrixRow {
  rowKey: string;
  locationType: InventoryLocationType;
  storeId: string;
  storeName: string;
  groupLabel: string;
  articleCode: string;
  namaBarang: string;
  categoryCode: string;
  categoryName: string;
  colorCode: string;
  colorName: string;
  qtyS: number;
  qtyM: number;
  qtyL: number;
  qtyXL: number;
  qty2XL: number;
  qty3XL: number;
  qty4XL: number;
  qty5XL: number;
  qtyUnassignedSize: number;
  inTransitQty: number;
  opnameDelta: number;
  totalQty: number;
  status: WarehouseStockStatus;
}

function resolveStatus(qty: number): WarehouseStockStatus {
  if (qty < 0) return "Minus";
  if (qty === 0) return "Habis";
  if (qty <= 5) return "Menipis";
  return "Aman";
}

function addQtyToSize(row: InventorySizeMatrixRow, size: GarmentSize | "", delta: number) {
  switch (size) {
    case "S":
      row.qtyS += delta;
      break;
    case "M":
      row.qtyM += delta;
      break;
    case "L":
      row.qtyL += delta;
      break;
    case "XL":
      row.qtyXL += delta;
      break;
    case "2XL":
      row.qty2XL += delta;
      break;
    case "3XL":
      row.qty3XL += delta;
      break;
    case "4XL":
      row.qty4XL += delta;
      break;
    case "5XL":
      row.qty5XL += delta;
      break;
    default:
      row.qtyUnassignedSize += delta;
      break;
  }
}

export function getSizeQtyFromRow(row: InventorySizeMatrixRow, size: GarmentSize | ""): number {
  switch (size) {
    case "S":
      return row.qtyS;
    case "M":
      return row.qtyM;
    case "L":
      return row.qtyL;
    case "XL":
      return row.qtyXL;
    case "2XL":
      return row.qty2XL;
    case "3XL":
      return row.qty3XL;
    case "4XL":
      return row.qty4XL;
    case "5XL":
      return row.qty5XL;
    default:
      return row.qtyUnassignedSize;
  }
}

function buildMetaFromSku(sku: string, articles: ArticleMaster[]) {
  const parsed = parseSkuCode(sku);
  const matched = findArticleForSku(sku, articles);
  const articleCode = (matched?.articleCode || parsed.articleCode || sku.trim() || "TANPA-SKU").toUpperCase();
  const categoryCode = (matched?.categoryCode || parsed.categoryCode || "").toUpperCase();
  const categoryName = matched?.categoryName || parsed.categoryName || categoryCode || "Lainnya";
  const colorCode = (matched?.colorCode || parsed.colorCode || "").toUpperCase();
  const colorName = matched?.colorName || parsed.colorName || colorCode || "-";
  const namaBarang = matched?.namaBarang || parsed.categoryName || articleCode;
  return { articleCode, categoryCode, categoryName, colorCode, colorName, namaBarang, parsedSize: parsed.size };
}

export function computeInventorySizeMatrix(params: {
  movements: StockMovement[];
  opnames: InventoryOpnameRecord[];
  stores: StoreOutlet[];
  articles: ArticleMaster[];
}): {
  warehouseRows: InventorySizeMatrixRow[];
  storeRows: InventorySizeMatrixRow[];
  hoInTransitTotal: number;
  storeInTransitTotal: number;
} {
  const { movements, opnames, stores, articles } = params;
  const storeMap = new Map(stores.map((s) => [s.id, s]));
  const hoMap = new Map<string, InventorySizeMatrixRow>();
  const stMap = new Map<string, InventorySizeMatrixRow>();

  let hoInTransitTotal = 0;
  let storeInTransitTotal = 0;

  const ensureRow = (
    targetMap: Map<string, InventorySizeMatrixRow>,
    locationType: InventoryLocationType,
    storeId: string,
    storeName: string,
    groupLabel: string,
    sku: string
  ) => {
    const meta = buildMetaFromSku(sku, articles);
    const rowKey = `${locationType}|${storeId}|${meta.articleCode}|${meta.colorCode}`;
    let row = targetMap.get(rowKey);
    if (!row) {
      row = {
        rowKey,
        locationType,
        storeId,
        storeName,
        groupLabel,
        articleCode: meta.articleCode,
        namaBarang: meta.namaBarang,
        categoryCode: meta.categoryCode,
        categoryName: meta.categoryName,
        colorCode: meta.colorCode,
        colorName: meta.colorName,
        qtyS: 0,
        qtyM: 0,
        qtyL: 0,
        qtyXL: 0,
        qty2XL: 0,
        qty3XL: 0,
        qty4XL: 0,
        qty5XL: 0,
        qtyUnassignedSize: 0,
        inTransitQty: 0,
        opnameDelta: 0,
        totalQty: 0,
        status: "Habis",
      };
      targetMap.set(rowKey, row);
    }
    return { row, meta };
  };

  for (const mov of movements) {
    const status = parseMovementStatus(mov.status);
    if (status === "REJECTED") continue;

    const isHoOrigin = isWarehouseEntityId(mov.storeId);
    const isHoCounterpart = isWarehouseEntityId(mov.counterpartStoreId);
    const rawSize = normalizeGarmentSize(mov.size) || parseSkuCode(mov.sku).size;

    // 1) Warehouse HO balance impact
    if (isHoOrigin || isHoCounterpart) {
      const hoDelta = warehouseStockDelta(mov);
      if (hoDelta !== 0 || status === "PENDING") {
        const { row } = ensureRow(hoMap, "HO", "HO", "Gudang HO (Pusat)", "PUSAT", mov.sku);
        if (hoDelta !== 0) {
          addQtyToSize(row, rawSize, hoDelta);
        }
        if (status === "PENDING" && mov.type === "TRANSFER_OUT") {
          row.inTransitQty += mov.qty;
          hoInTransitTotal += mov.qty;
        }
      }
    }

    // 2) Store / Cabang balance impact
    if (!isHoOrigin) {
      const st = storeMap.get(mov.storeId);
      const stName = st?.name || mov.storeName || mov.storeId;
      const groupLabel = st?.channel || mov.channel || "RAMAYANA";
      const { row } = ensureRow(stMap, "STORE", mov.storeId, stName, groupLabel, mov.sku);

      if (status === "PENDING" && (mov.type === "TRANSFER_IN" || mov.type === "IN_REGULAR" || mov.type === "IN_NEW")) {
        row.inTransitQty += mov.qty;
        storeInTransitTotal += mov.qty;
      } else if (status === "CONFIRMED" || status === "DISPUTED") {
        const effectiveQty =
          status === "DISPUTED" && mov.quantityReceived > 0 ? mov.quantityReceived : mov.qty;
        if (
          mov.type === "STOK_AWAL" ||
          mov.type === "IN_REGULAR" ||
          mov.type === "IN_NEW" ||
          mov.type === "TRANSFER_IN"
        ) {
          addQtyToSize(row, rawSize, effectiveQty);
        } else {
          addQtyToSize(row, rawSize, -effectiveQty);
        }
      }
    }
  }

  // Apply Stock Opname adjustments
  for (const op of opnames) {
    const isHo = op.locationType === "HO";
    const targetMap = isHo ? hoMap : stMap;
    const st = storeMap.get(op.storeId);
    const { row } = ensureRow(
      targetMap,
      op.locationType,
      isHo ? "HO" : op.storeId,
      isHo ? "Gudang HO (Pusat)" : st?.name || op.storeName || op.storeId,
      isHo ? "PUSAT" : st?.channel || "RAMAYANA",
      op.sku
    );
    addQtyToSize(row, op.size, op.variance);
    row.opnameDelta += op.variance;
  }

  const finalize = (map: Map<string, InventorySizeMatrixRow>) =>
    Array.from(map.values())
      .map((r) => {
        const totalQty =
          r.qtyS +
          r.qtyM +
          r.qtyL +
          r.qtyXL +
          r.qty2XL +
          r.qty3XL +
          r.qty4XL +
          r.qty5XL +
          r.qtyUnassignedSize;
        return { ...r, totalQty, status: resolveStatus(totalQty) };
      })
      .sort(
        (a, b) =>
          a.storeName.localeCompare(b.storeName) ||
          a.articleCode.localeCompare(b.articleCode) ||
          a.colorCode.localeCompare(b.colorCode)
      );

  return {
    warehouseRows: finalize(hoMap),
    storeRows: finalize(stMap),
    hoInTransitTotal,
    storeInTransitTotal,
  };
}

export function downloadInventoryCsv(rows: InventorySizeMatrixRow[], scopeLabel: string) {
  const header = [
    "LOKASI",
    "GRUP",
    "TOKO",
    "ARTIKEL",
    "NAMA_BARANG",
    "KATEGORI",
    "WARNA",
    "S",
    "M",
    "L",
    "XL",
    "2XL",
    "3XL",
    "4XL",
    "5XL",
    "TANPA_SIZE",
    "IN_TRANSIT",
    "OPNAME_SELISIH",
    "TOTAL_QTY",
    "STATUS",
  ].join(",");

  const lines = rows.map((r) =>
    [
      r.locationType,
      sanitizeCsvCell(r.groupLabel),
      sanitizeCsvCell(r.storeName),
      sanitizeCsvCell(r.articleCode),
      sanitizeCsvCell(r.namaBarang),
      sanitizeCsvCell(r.categoryName),
      sanitizeCsvCell(r.colorName),
      r.qtyS,
      r.qtyM,
      r.qtyL,
      r.qtyXL,
      r.qty2XL,
      r.qty3XL,
      r.qty4XL,
      r.qty5XL,
      r.qtyUnassignedSize,
      r.inTransitQty,
      r.opnameDelta,
      r.totalQty,
      r.status,
    ].join(",")
  );

  downloadTextFile(
    `inventori_${scopeLabel.toLowerCase().replace(/\s+/g, "_")}.csv`,
    CSV_BOM + [header, ...lines].join("\r\n"),
    "text/csv;charset=utf-8"
  );
}

export async function downloadInventoryExcel(rows: InventorySizeMatrixRow[], scopeLabel: string) {
  const XLSX = await import("xlsx");
  const data = rows.map((r) => ({
    Lokasi: r.locationType,
    Grup: r.groupLabel,
    Toko: r.storeName,
    Artikel: r.articleCode,
    "Nama Barang": r.namaBarang,
    Kategori: r.categoryName,
    Warna: r.colorName,
    S: r.qtyS,
    M: r.qtyM,
    L: r.qtyL,
    XL: r.qtyXL,
    "2XL": r.qty2XL,
    "3XL": r.qty3XL,
    "4XL": r.qty4XL,
    "5XL": r.qty5XL,
    "Tanpa Size": r.qtyUnassignedSize,
    "In-Transit": r.inTransitQty,
    "Selisih Opname": r.opnameDelta,
    "Total Qty": r.totalQty,
    Status: r.status,
  }));
  const ws = XLSX.utils.json_to_sheet(data);
  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, ws, "Inventori");
  XLSX.writeFile(wb, `inventori_${scopeLabel.toLowerCase().replace(/\s+/g, "_")}.xlsx`);
}

export function downloadOpnameTemplateCsv(rows: InventorySizeMatrixRow[], scopeLabel: string) {
  const header = [
    "locationType",
    "storeId",
    "storeName",
    "articleCode",
    "colorCode",
    "size",
    "systemQty",
    "actualQty",
    "reason",
  ].join(",");

  const sizes: GarmentSize[] = ["S", "M", "L", "XL", "2XL", "3XL", "4XL", "5XL"];
  const lines: string[] = [];

  for (const r of rows) {
    for (const sz of sizes) {
      const q = getSizeQtyFromRow(r, sz);
      if (q !== 0) {
        lines.push(
          [
            r.locationType,
            sanitizeCsvCell(r.storeId),
            sanitizeCsvCell(r.storeName),
            sanitizeCsvCell(r.articleCode),
            sanitizeCsvCell(r.colorCode),
            sz,
            q,
            "",
            "",
          ].join(",")
        );
      }
    }
  }

  downloadTextFile(
    `template_stock_opname_${scopeLabel.toLowerCase().replace(/\s+/g, "_")}.csv`,
    CSV_BOM + [header, ...lines].join("\r\n"),
    "text/csv;charset=utf-8"
  );
}
