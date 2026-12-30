import type {
  DailySaleEntry,
  GudangBucketFilter,
  MonthlySheetRow,
  MonthlyStockRollup,
  MonthlyStockTotals,
  ProductCategory,
  SalesChannel,
  StockMovement,
  StoreCategoryStockRow,
  StoreOutlet,
  StorePerformanceRow,
  StoreStockSnapshot,
  WarehouseDailyActivitySummary,
  WarehouseMonthlyShippingRecap,
  WarehouseSkuStatusRow,
  WarehouseStockSnapshot,
} from "../types/models";
import {
  GARMENT_SIZES,
  SPG_LOCKED_YEAR,
  channelDisplayName,
  getStoreInitialNew,
  getStoreInitialRegular,
  isReturnMovementType,
  movementSign,
  parseMovementStatus,
  parseProductCategory,
  productCategoryLabel,
  resolveMovementBucket,
} from "../types/models";
import {
  CALENDAR_MONTHS,
  monthFullName,
  parseDateKeyParts,
  resolveReferenceNo,
  resolveSizeLabel,
  todayDateKey,
} from "./formatters";

export function isWarehouseEntityId(storeId: string, storeName = ""): boolean {
  const cleanId = storeId.trim();
  return cleanId === "HO" || cleanId === "GUDANG_HO" || /gudang/i.test(storeName);
}

export function isWarehouseMovement(mov: StockMovement): boolean {
  switch (mov.type) {
    case "STOK_AWAL":
      return true;
    case "TRANSFER_OUT":
      return isWarehouseEntityId(mov.storeId, mov.storeName);
    case "IN_NEW":
    case "IN_REGULAR":
      return mov.counterpartStoreId.trim() === "SUPPLIER" || isWarehouseEntityId(mov.storeId, mov.storeName);
    case "RETURN_OLD":
    case "RETURN_NEW":
    case "OUT_RETURN":
      return true;
    case "TRANSFER_IN":
      return false;
  }
}

export function warehouseStockDelta(mov: StockMovement): number {
  if (!isWarehouseMovement(mov)) return 0;
  if (parseMovementStatus(mov.status) === "REJECTED") return 0;
  return mov.qty * movementSign(mov.type);
}

export function effectiveConfirmedQty(mov: StockMovement): number {
  const st = parseMovementStatus(mov.status);
  if (st === "PENDING" || st === "REJECTED") return 0;
  if (st === "DISPUTED") return Math.max(0, mov.quantityReceived);
  return mov.quantityReceived > 0 ? mov.quantityReceived : mov.qty;
}

export function isPendingReceipt(mov: StockMovement): boolean {
  return (
    parseMovementStatus(mov.status) === "PENDING" &&
    (mov.type === "IN_NEW" || mov.type === "IN_REGULAR" || mov.type === "TRANSFER_IN")
  );
}

export function isPendingReturnApproval(mov: StockMovement): boolean {
  return parseMovementStatus(mov.status) === "PENDING" && isReturnMovementType(mov.type);
}

export function resolveCurrentStockMonth(
  entries: DailySaleEntry[],
  movements: StockMovement[],
  year = SPG_LOCKED_YEAR
): number {
  const [todayYear, todayMonth] = parseDateKeyParts(todayDateKey());
  const months = [
    ...entries.filter((e) => e.year === year).map((e) => e.monthIndex),
    ...movements.filter((m) => m.year === year).map((m) => m.monthIndex),
  ];
  const maxData = months.length ? Math.max(...months) : null;
  const raw = todayYear === year ? Math.max(todayMonth, maxData ?? todayMonth) : maxData ?? 12;
  return Math.min(12, Math.max(1, raw));
}

export function filterEntriesForStockPeriod(
  entries: DailySaleEntry[],
  year = SPG_LOCKED_YEAR,
  monthIndex: number
): DailySaleEntry[] {
  return entries.filter((e) => e.year === year && e.monthIndex === monthIndex);
}

export function filterMovementsForStockPeriod(
  movements: StockMovement[],
  year = SPG_LOCKED_YEAR,
  monthIndex: number
): StockMovement[] {
  return movements.filter(
    (m) => (m.year === year && m.monthIndex === monthIndex) || isPendingReceipt(m) || isPendingReturnApproval(m)
  );
}

export function computeStoreStockSnapshot(
  store: StoreOutlet,
  entries: DailySaleEntry[],
  movements: StockMovement[]
): StoreStockSnapshot {
  const storeMovs = movements.filter((m) => m.storeId === store.id);
  const storeSales = entries.filter((e) => e.storeId === store.id);
  const pendingIncoming = storeMovs.filter(isPendingReceipt);

  const extraInitReg = storeMovs
    .filter((m) => m.type === "STOK_AWAL" && resolveMovementBucket(m) === "REGULAR")
    .reduce((a, b) => a + effectiveConfirmedQty(b), 0);
  const extraInitNew = storeMovs
    .filter((m) => m.type === "STOK_AWAL" && resolveMovementBucket(m) === "NEW")
    .reduce((a, b) => a + effectiveConfirmedQty(b), 0);

  const initReg = getStoreInitialRegular(store) + extraInitReg;
  const initNew = getStoreInitialNew(store) + extraInitNew;
  const inReg = storeMovs.filter((m) => m.type === "IN_REGULAR").reduce((a, b) => a + effectiveConfirmedQty(b), 0);
  const inNew = storeMovs.filter((m) => m.type === "IN_NEW").reduce((a, b) => a + effectiveConfirmedQty(b), 0);
  const trInReg = storeMovs
    .filter((m) => m.type === "TRANSFER_IN" && resolveMovementBucket(m) === "REGULAR")
    .reduce((a, b) => a + effectiveConfirmedQty(b), 0);
  const trInNew = storeMovs
    .filter((m) => m.type === "TRANSFER_IN" && resolveMovementBucket(m) === "NEW")
    .reduce((a, b) => a + effectiveConfirmedQty(b), 0);
  const trOutReg = storeMovs
    .filter((m) => m.type === "TRANSFER_OUT" && resolveMovementBucket(m) === "REGULAR" && parseMovementStatus(m.status) !== "REJECTED")
    .reduce((a, b) => a + b.qty, 0);
  const trOutNew = storeMovs
    .filter((m) => m.type === "TRANSFER_OUT" && resolveMovementBucket(m) === "NEW" && parseMovementStatus(m.status) !== "REJECTED")
    .reduce((a, b) => a + b.qty, 0);
  const retOld = storeMovs
    .filter(
      (m) =>
        (m.type === "RETURN_OLD" || (m.type === "OUT_RETURN" && resolveMovementBucket(m) === "REGULAR")) &&
        parseMovementStatus(m.status) !== "REJECTED"
    )
    .reduce((a, b) => a + b.qty, 0);
  const retNew = storeMovs
    .filter(
      (m) =>
        (m.type === "RETURN_NEW" || (m.type === "OUT_RETURN" && resolveMovementBucket(m) === "NEW")) &&
        parseMovementStatus(m.status) !== "REJECTED"
    )
    .reduce((a, b) => a + b.qty, 0);

  const saleBucket = (e: DailySaleEntry) => {
    if (e.stockBucket === "NEW" || e.stockBucket === "REGULAR") return e.stockBucket;
    return parseProductCategory(e.productCategory) === "NEW_PRODUCT" ? "NEW" : "REGULAR";
  };
  const soldReg = storeSales.filter((e) => saleBucket(e) === "REGULAR").reduce((a, b) => a + b.qty, 0);
  const soldNew = storeSales.filter((e) => saleBucket(e) === "NEW").reduce((a, b) => a + b.qty, 0);
  const soldRev = storeSales.reduce((a, b) => a + b.revenue, 0);

  const initTotal = initReg + initNew;
  const trInTotal = trInReg + trInNew;
  const trOutTotal = trOutReg + trOutNew;
  const soldTotal = soldReg + soldNew;
  const remainingReg = initReg + inReg + trInReg - trOutReg - retOld - soldReg;
  const remainingNew = initNew + inNew + trInNew - trOutNew - retNew - soldNew;
  const remainingTotal = remainingReg + remainingNew;

  return {
    store,
    initReg,
    initNew,
    inReg,
    inNew,
    trInReg,
    trInNew,
    trOutReg,
    trOutNew,
    retOld,
    retNew,
    soldReg,
    soldNew,
    soldRev,
    pendingIncomingCount: pendingIncoming.length,
    pendingIncomingQty: pendingIncoming.reduce((a, b) => a + (b.quantitySent > 0 ? b.quantitySent : b.qty), 0),
    initTotal,
    trInTotal,
    trOutTotal,
    soldTotal,
    remainingReg,
    remainingNew,
    remainingTotal,
    targetPct: store.targetRevenue > 0 ? (soldRev / store.targetRevenue) * 100 : null,
    goodsInTotal: inReg + inNew + trInTotal,
    goodsOutTotal: trOutTotal + retOld + retNew,
    turnoverPct: initTotal > 0 ? (soldTotal / initTotal) * 100 : 0,
  };
}

export function filterWarehouseMovements(
  movements: StockMovement[],
  monthPrefixFilter = "",
  bucketFilter: GudangBucketFilter = "ALL",
  categoryFilter: ProductCategory | null = null,
  skuFilter = ""
): StockMovement[] {
  const cleanMonth = monthPrefixFilter.trim();
  const cleanSku = skuFilter.trim().toLowerCase();
  return movements.filter((mov) => {
    const matchesMonth = !cleanMonth || mov.dateKey.startsWith(cleanMonth);
    const bucket = resolveMovementBucket(mov);
    const matchesBucket =
      bucketFilter === "ALL" ||
      (bucketFilter === "REGULAR" && bucket === "REGULAR") ||
      (bucketFilter === "NEW" && bucket === "NEW");
    const matchesCat = categoryFilter === null || mov.productCategory === categoryFilter;
    const size = resolveSizeLabel(mov).toLowerCase();
    const matchesSku =
      !cleanSku ||
      mov.sku.toLowerCase().includes(cleanSku) ||
      size.includes(cleanSku) ||
      mov.note.toLowerCase().includes(cleanSku) ||
      mov.referenceNo.toLowerCase().includes(cleanSku);
    return matchesMonth && matchesBucket && matchesCat && matchesSku;
  });
}

export function computeWarehouseStockSnapshot(
  initialStock: number,
  movements: StockMovement[]
): WarehouseStockSnapshot {
  const wMovs = movements.filter((m) => isWarehouseMovement(m) && parseMovementStatus(m.status) !== "REJECTED");
  const baseProfileInitialStock = Math.max(0, initialStock);
  const stokAwalEntriesTotal = wMovs.filter((m) => m.type === "STOK_AWAL").reduce((a, b) => a + b.qty, 0);
  const supplierIn = wMovs
    .filter((m) => m.type === "IN_NEW" || m.type === "IN_REGULAR")
    .reduce((a, b) => a + b.qty, 0);
  const returnFromStores = wMovs.filter((m) => isReturnMovementType(m.type)).reduce((a, b) => a + b.qty, 0);
  const transferOutToStores = wMovs.filter((m) => m.type === "TRANSFER_OUT").reduce((a, b) => a + b.qty, 0);
  const initTotal = baseProfileInitialStock + stokAwalEntriesTotal;
  return {
    baseProfileInitialStock,
    stokAwalEntriesTotal,
    supplierIn,
    returnFromStores,
    transferOutToStores,
    initialStock: initTotal,
    currentStock: initTotal + supplierIn - transferOutToStores - returnFromStores,
  };
}

export function computeFilteredWarehouseSnapshot(
  legacyInitialStock: number,
  allWarehouseMovements: StockMovement[],
  monthPrefixFilter: string,
  bucketFilter: GudangBucketFilter,
  categoryFilter: ProductCategory | null,
  skuFilter: string
): WarehouseStockSnapshot {
  const cleanMonth = monthPrefixFilter.trim();
  const cleanSku = skuFilter.trim();
  const hasDimension = bucketFilter !== "ALL" || categoryFilter !== null || cleanSku !== "";
  const priorDelta =
    cleanMonth && !hasDimension
      ? allWarehouseMovements
          .filter((m) => m.dateKey && m.dateKey < `${cleanMonth}-01`)
          .reduce((a, b) => a + warehouseStockDelta(b), 0)
      : 0;
  let effectiveBase = 0;
  if (!hasDimension) {
    effectiveBase = Math.max(0, Math.max(0, legacyInitialStock) + priorDelta);
  } else if (!cleanMonth && !cleanSku && categoryFilter === null && bucketFilter === "REGULAR") {
    effectiveBase = Math.max(0, legacyInitialStock);
  }
  const filtered = filterWarehouseMovements(
    allWarehouseMovements,
    cleanMonth,
    bucketFilter,
    categoryFilter,
    cleanSku
  );
  return computeWarehouseStockSnapshot(effectiveBase, filtered);
}

export function computeWarehouseRunningBalances(
  initialStock: number,
  movements: StockMovement[]
): Record<string, number> {
  let running = Math.max(0, initialStock);
  const chronological = movements
    .filter((m) => isWarehouseMovement(m) && parseMovementStatus(m.status) !== "REJECTED")
    .sort((a, b) => {
      if (a.dateKey !== b.dateKey) return a.dateKey.localeCompare(b.dateKey);
      const aSa = a.type === "STOK_AWAL" ? 0 : 1;
      const bSa = b.type === "STOK_AWAL" ? 0 : 1;
      if (aSa !== bSa) return aSa - bSa;
      if (a.createdAtMs !== b.createdAtMs) return a.createdAtMs - b.createdAtMs;
      return a.id.localeCompare(b.id);
    });
  const balances: Record<string, number> = {};
  for (const mov of chronological) {
    running += warehouseStockDelta(mov);
    balances[mov.id] = running;
  }
  return balances;
}

export function computeWarehouseDailyActivitySummary(
  movements: StockMovement[],
  dateKey = todayDateKey()
): WarehouseDailyActivitySummary {
  const dayMovs = movements.filter(
    (m) => isWarehouseMovement(m) && parseMovementStatus(m.status) !== "REJECTED" && m.dateKey === dateKey
  );
  const sjNumbers = Array.from(new Set(dayMovs.map((m) => resolveReferenceNo(m)).filter(Boolean)));
  const stokAwalQty = dayMovs.filter((m) => m.type === "STOK_AWAL").reduce((a, b) => a + b.qty, 0);
  const supplierInQty = dayMovs
    .filter((m) => m.type === "IN_NEW" || m.type === "IN_REGULAR")
    .reduce((a, b) => a + b.qty, 0);
  const kirimTokoQty = dayMovs.filter((m) => m.type === "TRANSFER_OUT").reduce((a, b) => a + b.qty, 0);
  const returHoQty = dayMovs.filter((m) => isReturnMovementType(m.type)).reduce((a, b) => a + b.qty, 0);
  return {
    dateKey,
    docCount: dayMovs.length,
    stokAwalQty,
    supplierInQty,
    kirimTokoQty,
    returHoQty,
    sjNumbers,
    totalInQty: stokAwalQty + supplierInQty,
    totalOutQty: kirimTokoQty + returHoQty,
    netChangeQty: stokAwalQty + supplierInQty - (kirimTokoQty + returHoQty),
  };
}

export function computeWarehouseSkuStatusRows(
  movements: StockMovement[],
  baseProfileInitialStock = 0
): WarehouseSkuStatusRow[] {
  const safeBaseInitial = Math.max(0, baseProfileInitialStock);
  const warehouseMovs = movements.filter(
    (m) => isWarehouseMovement(m) && parseMovementStatus(m.status) !== "REJECTED"
  );
  if (warehouseMovs.length === 0 && safeBaseInitial <= 0) return [];

  const groups = new Map<string, StockMovement[]>();
  for (const mov of warehouseMovs) {
    const rawSku = mov.sku.trim();
    const cleanSize = resolveSizeLabel(mov);
    const cat = parseProductCategory(mov.productCategory);
    const bucket = resolveMovementBucket(mov);
    const key = rawSku
      ? `SKU:${rawSku.toUpperCase()}|${cleanSize.toUpperCase()}`
      : cleanSize
      ? `SIZE:${cleanSize.toUpperCase()}:${cat}:${bucket}`
      : `CAT:${cat}:${bucket}`;
    const arr = groups.get(key) ?? [];
    arr.push(mov);
    groups.set(key, arr);
  }

  const rowsMap = new Map<string, WarehouseSkuStatusRow>();
  for (const [key, list] of groups.entries()) {
    const sample = list[0];
    const cleanSku = sample.sku.trim();
    const cleanSize = list.map((m) => resolveSizeLabel(m)).find(Boolean) ?? "";
    const stokAwal = list.filter((m) => m.type === "STOK_AWAL").reduce((a, b) => a + b.qty, 0);
    const supplierIn = list
      .filter((m) => m.type === "IN_NEW" || m.type === "IN_REGULAR")
      .reduce((a, b) => a + b.qty, 0);
    const kirimToko = list.filter((m) => m.type === "TRANSFER_OUT").reduce((a, b) => a + b.qty, 0);
    const returHo = list.filter((m) => isReturnMovementType(m.type)).reduce((a, b) => a + b.qty, 0);
    const stokAkhir = stokAwal + supplierIn - kirimToko - returHo;
    const status =
      stokAkhir < 0 ? "Minus" : stokAkhir === 0 ? "Habis" : stokAkhir <= 10 ? "Menipis" : "Aman";
    const lastDateKey = list.reduce((max, m) => (m.dateKey > max ? m.dateKey : max), "");
    rowsMap.set(key, {
      skuKey: key,
      displaySku: cleanSku || "Stok Umum Gudang",
      sizeLabel: cleanSize,
      categoryLabel: productCategoryLabel(parseProductCategory(sample.productCategory)),
      bucketLabel: resolveMovementBucket(sample) === "NEW" ? "Baru" : "Reguler",
      stokAwal,
      supplierIn,
      kirimToko,
      returHo,
      lastDateKey,
      stokAkhir,
      status,
    });
  }

  if (safeBaseInitial > 0) {
    const counterKey = "CAT:COUNTER:REGULAR";
    const existing = rowsMap.get(counterKey);
    if (existing) {
      const nextStokAwal = existing.stokAwal + safeBaseInitial;
      const nextStokAkhir = nextStokAwal + existing.supplierIn - existing.kirimToko - existing.returHo;
      rowsMap.set(counterKey, {
        ...existing,
        stokAwal: nextStokAwal,
        stokAkhir: nextStokAkhir,
        status: nextStokAkhir < 0 ? "Minus" : nextStokAkhir === 0 ? "Habis" : nextStokAkhir <= 10 ? "Menipis" : "Aman",
      });
    } else {
      rowsMap.set(counterKey, {
        skuKey: counterKey,
        displaySku: "Saldo Awal Profil Gudang",
        sizeLabel: "",
        categoryLabel: "",
        bucketLabel: "",
        stokAwal: safeBaseInitial,
        supplierIn: 0,
        kirimToko: 0,
        returHo: 0,
        lastDateKey: "",
        stokAkhir: safeBaseInitial,
        status: safeBaseInitial <= 10 ? "Menipis" : "Aman",
      });
    }
  }

  return Array.from(rowsMap.values()).sort((a, b) => {
    if (a.stokAkhir !== b.stokAkhir) return a.stokAkhir - b.stokAkhir;
    const skuCmp = a.displaySku.toLowerCase().localeCompare(b.displaySku.toLowerCase());
    if (skuCmp !== 0) return skuCmp;
    const idxA = GARMENT_SIZES.indexOf(a.sizeLabel as (typeof GARMENT_SIZES)[number]);
    const idxB = GARMENT_SIZES.indexOf(b.sizeLabel as (typeof GARMENT_SIZES)[number]);
    return (idxA === -1 ? 999 : idxA) - (idxB === -1 ? 999 : idxB);
  });
}

export function computeWarehouseMonthlyShippingRecaps(
  movements: StockMovement[],
  stores: StoreOutlet[] = [],
  yearFilter: number | null = null
): WarehouseMonthlyShippingRecap[] {
  const storeById = new Map(stores.map((s) => [s.id.trim(), s]));
  const storeByName = new Map(stores.map((s) => [s.name.trim().toLowerCase(), s]));

  const outbound = movements.filter(
    (m) =>
      isWarehouseMovement(m) &&
      m.type === "TRANSFER_OUT" &&
      parseMovementStatus(m.status) !== "REJECTED" &&
      m.dateKey.length >= 7 &&
      (yearFilter === null || parseInt(m.dateKey.slice(0, 4), 10) === yearFilter)
  );
  if (outbound.length === 0) return [];

  const byMonth = new Map<string, StockMovement[]>();
  for (const m of outbound) {
    const mk = m.dateKey.slice(0, 7);
    const list = byMonth.get(mk) ?? [];
    list.push(m);
    byMonth.set(mk, list);
  }

  return Array.from(byMonth.entries())
    .sort((a, b) => b[0].localeCompare(a[0]))
    .map(([monthKey, monthMovs]) => {
      const [year, month] = parseDateKeyParts(`${monthKey}-01`);
      const byStore = new Map<string, StockMovement[]>();
      for (const m of monthMovs) {
        const cid = m.counterpartStoreId.trim();
        const cname = m.counterpartStoreName.trim();
        const key = cid ? `ID:${cid}` : cname ? `NAME:${cname.toLowerCase()}` : "UNKNOWN";
        const arr = byStore.get(key) ?? [];
        arr.push(m);
        byStore.set(key, arr);
      }

      const storeBreakdown = Array.from(byStore.values())
        .map((storeMovs) => {
          const sample = storeMovs[0];
          const destId = sample.counterpartStoreId.trim();
          const matchedStore =
            storeById.get(destId) ??
            storeByName.get(sample.counterpartStoreName.trim().toLowerCase());
          const destName =
            sample.counterpartStoreName.trim() || matchedStore?.name || destId || "Toko Tanpa Nama";
          const channelLabel = matchedStore
            ? channelDisplayName(matchedStore.channel)
            : channelDisplayName(sample.channel);
          const sjNumbers = Array.from(
            new Set(storeMovs.map((m) => resolveReferenceNo(m)).filter(Boolean))
          ).sort();
          const docKeys = new Set(storeMovs.map((m) => resolveReferenceNo(m) || m.id));
          return {
            storeId: destId || matchedStore?.id || "",
            storeName: destName,
            channelLabel,
            totalQty: storeMovs.reduce((a, b) => a + b.qty, 0),
            totalValue: storeMovs.reduce((a, b) => a + b.subtotal, 0),
            shipmentCount: docKeys.size,
            sjNumbers,
            lastDateKey: storeMovs.reduce((mx, m) => (m.dateKey > mx ? m.dateKey : mx), ""),
          };
        })
        .sort((a, b) => b.totalQty - a.totalQty || a.storeName.toLowerCase().localeCompare(b.storeName.toLowerCase()));

      const allDocKeys = new Set(monthMovs.map((m) => resolveReferenceNo(m) || m.id));
      return {
        monthKey,
        year,
        monthIndex: month,
        monthLabel: `${monthFullName(month)} ${year}`,
        isDecember: month === 12,
        totalShippedQty: monthMovs.reduce((a, b) => a + b.qty, 0),
        totalShippedValue: monthMovs.reduce((a, b) => a + b.subtotal, 0),
        uniqueStoreCount: storeBreakdown.length,
        shipmentDocCount: allDocKeys.size,
        storeBreakdown,
        movements: [...monthMovs].sort(
          (a, b) =>
            b.dateKey.localeCompare(a.dateKey) ||
            a.counterpartStoreName.toLowerCase().localeCompare(b.counterpartStoreName.toLowerCase())
        ),
      };
    });
}

export function resolveDefaultRecapMonth(
  recaps: WarehouseMonthlyShippingRecap[],
  preferredYear = SPG_LOCKED_YEAR
): string {
  const dec = `${preferredYear}-12`;
  if (recaps.some((r) => r.monthKey === dec)) return dec;
  const anyDec = recaps.find((r) => r.isDecember);
  if (anyDec) return anyDec.monthKey;
  const currentMonth = todayDateKey().slice(0, 7);
  if (recaps.some((r) => r.monthKey === currentMonth)) return currentMonth;
  return recaps[0]?.monthKey ?? dec;
}

export function computeStoreCategoryStockRow(
  store: StoreOutlet,
  entries: DailySaleEntry[],
  movements: StockMovement[]
): StoreCategoryStockRow {
  const snapshot = computeStoreStockSnapshot(store, entries, movements);
  const byCat: Record<ProductCategory, number> = {
    SP: 0,
    H1: 0,
    COUNTER: getStoreInitialRegular(store),
    NEW_PRODUCT: getStoreInitialNew(store),
  };

  for (const mov of movements) {
    if (mov.storeId !== store.id) continue;
    const cat: ProductCategory = mov.productCategory
      ? parseProductCategory(mov.productCategory)
      : resolveMovementBucket(mov) === "NEW"
      ? "NEW_PRODUCT"
      : "COUNTER";
    const delta =
      mov.type === "STOK_AWAL" ||
      mov.type === "IN_REGULAR" ||
      mov.type === "IN_NEW" ||
      mov.type === "TRANSFER_IN"
        ? effectiveConfirmedQty(mov)
        : parseMovementStatus(mov.status) === "REJECTED"
        ? 0
        : -mov.qty;
    byCat[cat] += delta;
  }

  for (const entry of entries) {
    if (entry.storeId !== store.id) continue;
    const cat: ProductCategory = entry.productCategory
      ? parseProductCategory(entry.productCategory)
      : entry.stockBucket === "NEW"
      ? "NEW_PRODUCT"
      : "COUNTER";
    byCat[cat] -= entry.qty;
  }

  let counterPool = Math.max(0, byCat.COUNTER);
  if (counterPool > 0) {
    for (const sub of ["SP", "H1"] as const) {
      if (byCat[sub] < 0 && counterPool > 0) {
        const shift = Math.min(-byCat[sub], counterPool);
        byCat[sub] += shift;
        byCat.COUNTER -= shift;
        counterPool -= shift;
      }
    }
  }

  return { store, stockSnapshot: snapshot, remainingByCategory: byCat };
}

export const PERFORMANCE_LOW_THRESHOLD = 8_000_000;

export function computeStorePerformanceRows(
  stores: StoreOutlet[],
  entries: DailySaleEntry[],
  movements: StockMovement[],
  year = SPG_LOCKED_YEAR
): StorePerformanceRow[] {
  const activeStores = stores.filter((s) => s.active);
  const stockMonth = resolveCurrentStockMonth(entries, movements, year);
  const stockEntries = filterEntriesForStockPeriod(entries, year, stockMonth);
  const stockMovs = filterMovementsForStockPeriod(movements, year, stockMonth);

  return activeStores
    .sort((a, b) => {
      const ca = a.channel === "RAMAYANA" ? 0 : 1;
      const cb = b.channel === "RAMAYANA" ? 0 : 1;
      if (ca !== cb) return ca - cb;
      return a.name.toLowerCase().localeCompare(b.name.toLowerCase());
    })
    .map((store) => {
      const catRow = computeStoreCategoryStockRow(store, stockEntries, stockMovs);
      const storeEntries = entries.filter((e) => e.storeId === store.id);
      const yearEntries = storeEntries.filter((e) => e.year === year);
      const octRevenue = yearEntries.filter((e) => e.monthIndex === 10).reduce((a, b) => a + b.revenue, 0);
      const novRevenue = yearEntries.filter((e) => e.monthIndex === 11).reduce((a, b) => a + b.revenue, 0);
      const decRevenue = yearEntries.filter((e) => e.monthIndex === 12).reduce((a, b) => a + b.revenue, 0);
      const prevDec = storeEntries
        .filter((e) => e.year === year - 1 && e.monthIndex === 12)
        .reduce((a, b) => a + b.revenue, 0);
      const annualTotal = yearEntries.reduce((a, b) => a + b.revenue, 0);
      const belowCount = [octRevenue, novRevenue, decRevenue].filter((v) => v < PERFORMANCE_LOW_THRESHOLD).length;
      const indicator =
        belowCount === 3 ? "RED" : belowCount === 2 ? "ORANGE" : belowCount === 1 ? "YELLOW" : "NORMAL";
      const stokReguler =
        catRow.remainingByCategory.SP + catRow.remainingByCategory.H1 + catRow.remainingByCategory.COUNTER;
      const barangBaru = catRow.remainingByCategory.NEW_PRODUCT;
      return {
        store,
        stokSp: catRow.remainingByCategory.SP,
        stok1H: catRow.remainingByCategory.H1,
        stokCounter: catRow.remainingByCategory.COUNTER,
        barangBaru,
        stokReguler,
        totalQuantity: stokReguler + barangBaru,
        octRevenue,
        novRevenue,
        decRevenue,
        sameMonthLastYearRevenue: prevDec,
        annualTotalRevenue: annualTotal,
        monthlyAverageRevenue: Math.floor(annualTotal / 12),
        indicator,
      };
    });
}

export function computeMonthlyStockRollups(
  channel: SalesChannel,
  year: number,
  stores: StoreOutlet[],
  entries: DailySaleEntry[],
  movements: StockMovement[]
): MonthlyStockRollup[] {
  const chStores = stores.filter((s) => s.active && s.channel === channel);
  const storeIds = new Set(chStores.map((s) => s.id));
  const baseInitial = chStores.reduce((a, s) => a + getStoreInitialRegular(s) + getStoreInitialNew(s), 0);
  const chMovs = movements.filter((m) => m.year === year && storeIds.has(m.storeId));
  const chEntries = entries.filter((e) => e.year === year && (storeIds.has(e.storeId) || e.channel === channel));

  return CALENDAR_MONTHS.map(([m]) => {
    const mMovs = chMovs.filter((mv) => mv.monthIndex === m);
    const extraStokAwal = mMovs.filter((mv) => mv.type === "STOK_AWAL").reduce((a, b) => a + effectiveConfirmedQty(b), 0);
    const barangMasuk = mMovs
      .filter((mv) => mv.type === "IN_REGULAR" || mv.type === "IN_NEW" || mv.type === "TRANSFER_IN")
      .reduce((a, b) => a + effectiveConfirmedQty(b), 0);
    const retur = mMovs
      .filter(
        (mv) =>
          (mv.type === "TRANSFER_OUT" || isReturnMovementType(mv.type)) &&
          parseMovementStatus(mv.status) !== "REJECTED"
      )
      .reduce((a, b) => a + b.qty, 0);
    const terjual = chEntries.filter((e) => e.monthIndex === m).reduce((a, b) => a + b.qty, 0);
    const effectiveStokAwal = baseInitial + extraStokAwal;
    const hasActivity = barangMasuk > 0 || retur > 0 || terjual > 0 || extraStokAwal > 0 || (m === 12 && baseInitial > 0);
    const stokAwal = hasActivity ? effectiveStokAwal : 0;
    const actualTerjual = hasActivity ? terjual : 0;
    const stokAkhir = hasActivity ? stokAwal + barangMasuk - retur - actualTerjual : 0;
    const turnoverPct = hasActivity && stokAwal > 0 ? (actualTerjual / stokAwal) * 100 : null;
    return { monthIndex: m, hasActivity, stokAwal, barangMasuk, retur, terjual: actualTerjual, stokAkhir, turnoverPct };
  });
}

export function computeMonthlyStockTotals(
  channel: SalesChannel,
  stores: StoreOutlet[],
  rollups: MonthlyStockRollup[]
): MonthlyStockTotals {
  const baseInitial = stores
    .filter((s) => s.active && s.channel === channel)
    .reduce((a, s) => a + getStoreInitialRegular(s) + getStoreInitialNew(s), 0);
  const barangMasuk = rollups.reduce((a, r) => a + r.barangMasuk, 0);
  const retur = rollups.reduce((a, r) => a + r.retur, 0);
  const terjual = rollups.filter((r) => r.hasActivity).reduce((a, r) => a + r.terjual, 0);
  return {
    stokAwal: baseInitial,
    barangMasuk,
    retur,
    terjual,
    stokAkhir: baseInitial + barangMasuk - retur - terjual,
    turnoverPct: baseInitial > 0 ? (terjual / baseInitial) * 100 : null,
  };
}

export function computeChannelTotals(rows: MonthlySheetRow[]) {
  return rows.reduce(
    (acc, r) => ({
      qty2024: acc.qty2024 + r.qty2024,
      rev2024: acc.rev2024 + r.rev2024,
      qty2025: acc.qty2025 + r.qty2025,
      rev2025: acc.rev2025 + r.rev2025,
      qty2026: acc.qty2026 + r.qty2026,
      rev2026: acc.rev2026 + r.rev2026,
      qty2027: acc.qty2027 + r.qty2027,
      rev2027: acc.rev2027 + r.rev2027,
    }),
    { qty2024: 0, rev2024: 0, qty2025: 0, rev2025: 0, qty2026: 0, rev2026: 0, qty2027: 0, rev2027: 0 }
  );
}

export function growthPct(prev: number, curr: number): number | null {
  return prev > 0 && curr > 0 ? ((curr - prev) / prev) * 100 : null;
}

export function computeMoMPercent(
  rows: MonthlySheetRow[],
  monthIndex: number,
  year = 2026,
  minMonthIndex = 6
): number | null {
  if (monthIndex < minMonthIndex) return null;
  const cur = rows.find((r) => r.monthIndex === monthIndex);
  const prev = rows.find((r) => r.monthIndex === monthIndex - 1);
  if (!cur || !prev) return null;
  const key = `rev${year}` as "rev2024" | "rev2025" | "rev2026" | "rev2027";
  return growthPct(prev[key], cur[key]);
}
