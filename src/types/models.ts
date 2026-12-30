export const APP_OWNER_EMAIL = "indraarzan@gmail.com";
export const SPG_LOCKED_YEAR = 2026;
export const MAX_ASSIGNED_STORES = 30;
export const DEFAULT_STORE_NAME = "IE-BE Sales";

export type WorkspaceRole = "OWNER" | "SPV" | "SPG" | "GUDANG" | "UNAUTHORIZED";
export type AccessRole = "SPG" | "SPV" | "GUDANG";
export type SalesChannel = "RAMAYANA" | "MATAHARI";
export type ChannelFilter = "ALL" | "RAMAYANA" | "MATAHARI";
export type EntryStatus = "ACTUAL" | "PRJ";
export type StockBucket = "REGULAR" | "NEW";
export type ProductCategory = "SP" | "H1" | "COUNTER" | "NEW_PRODUCT";

export const GARMENT_SIZES = ["S", "M", "L", "XL", "2XL", "3XL", "4XL", "5XL"] as const;
export type GarmentSize = (typeof GARMENT_SIZES)[number];

export type MovementType =
  | "STOK_AWAL"
  | "IN_NEW"
  | "IN_REGULAR"
  | "TRANSFER_IN"
  | "TRANSFER_OUT"
  | "RETURN_NEW"
  | "RETURN_OLD"
  | "OUT_RETURN";

export type MovementStatus = "PENDING" | "CONFIRMED" | "DISPUTED" | "REJECTED";
export type GudangBucketFilter = "ALL" | "REGULAR" | "NEW";
export type SyncStatus = "LOADING" | "LIVE" | "SYNCING" | "OFFLINE_CACHE" | "ERROR";
export type ThemeMode = "dark" | "light";

export type KasirTab =
  | "DASHBOARD"
  | "SHEET"
  | "ANALYTICS"
  | "SPG_HOME"
  | "DAILY"
  | "GUDANG_HOME"
  | "INVENTORY"
  | "ARTICLES";

export interface SyncState {
  status: SyncStatus;
  detail: string;
}

export interface WorkspaceSession {
  role: WorkspaceRole;
  workspaceOwnerUid: string;
  ownerEmail: string;
  userEmail: string;
  assignedStoreIds: string[];
  reason?: string;
}

export interface UserProfile {
  id: string;
  userId: string;
  storeName: string;
  displayName: string;
  dailyTarget: number;
  ramayanaNote: string;
  matahariNote: string;
  ownerEmail: string;
  spgEmails: string[];
  spgStoreIdsMap: Record<string, string[]>;
  spgRoleIdsMap: Record<string, AccessRole>;
  gudangInitialStock: number;
}

export interface StoreOutlet {
  id: string;
  userId: string;
  channel: SalesChannel;
  name: string;
  storeCode?: string;
  address?: string;
  expeditionDefault?: string;
  spgName: string;
  city: string;
  contactEmail: string;
  contactPhone: string;
  initialStock: number;
  initialStockRegular: number;
  initialStockNew: number;
  targetRevenue: number;
  targetQty: number;
  active: boolean;
  updatedAtMs?: number;
}

export interface StoreAddressMeta {
  storeId: string;
  storeCode: string;
  storeName: string;
  group: SalesChannel;
  address: string;
  city: string;
  expeditionDefault: string;
  updatedAtMs: number;
}

export type InventoryLocationType = "HO" | "STORE";

export interface InventoryOpnameRecord {
  id: string;
  userId: string;
  locationType: InventoryLocationType;
  storeId: string;
  storeName: string;
  dateKey: string;
  sku: string;
  articleCode: string;
  categoryCode: string;
  colorCode: string;
  size: GarmentSize | "";
  systemQty: number;
  actualQty: number;
  variance: number;
  reason: string;
  actorEmail: string;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface MonthlySheetRow {
  id: string;
  channel: SalesChannel;
  monthIndex: number;
  monthName: string;
  qty2024: number;
  rev2024: number;
  qty2025: number;
  rev2025: number;
  qty2026: number;
  rev2026: number;
  qty2027: number;
  rev2027: number;
  tag2025: string;
  tag2026: string;
}

export interface StockMovement {
  id: string;
  userId: string;
  storeId: string;
  storeName: string;
  channel: SalesChannel;
  dateKey: string;
  year: number;
  monthIndex: number;
  type: MovementType;
  sku: string;
  size: string;
  stockBucket: string;
  qty: number;
  counterpartStoreId: string;
  counterpartStoreName: string;
  productCategory: string;
  unitPrice: number;
  subtotal: number;
  note: string;
  status: string;
  quantitySent: number;
  quantityReceived: number;
  previousStock: number;
  finalStock: number;
  referenceNo: string;
  sentBy: string;
  confirmedBy: string;
  confirmationNote: string;
  pairedTransferOutId: string;
  submittedByEmail: string;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface DailySaleEntry {
  id: string;
  userId: string;
  channel: SalesChannel;
  storeId: string;
  storeName: string;
  spgName: string;
  dateKey: string;
  year: number;
  monthIndex: number;
  qty: number;
  unitPrice: number;
  discountLabel: string;
  discountAmount: number;
  productCategory: string;
  stockBucket: string;
  revenue: number;
  status: EntryStatus;
  note: string;
  submittedByEmail: string;
  createdAtMs: number;
}

export interface DiscountScheme {
  id: string;
  userId: string;
  label: string;
  firstPct: number;
  secondPct: number;
  description: string;
  active: boolean;
  sortOrder: number;
  isDefault: boolean;
  updatedByEmail: string;
}

export type ArticleSource = "MANUAL" | "IMPORT" | "AUTO_SKU" | "inventory_scan_auto";

export interface ArticleMaster {
  id: string;
  userId: string;
  articleCode: string;
  namaBarang: string;
  categoryCode: string;
  categoryName: string;
  colorCode: string;
  colorName: string;
  hargaDefault: number;
  hargaModal?: number;
  sizes: string[];
  archived: boolean;
  needsReview?: boolean;
  source: ArticleSource;
  photoUrl?: string;
  photoData?: string;
  /** Optional local/imported barcode or EAN mapping (not required in Firestore rules). */
  barcode?: string;
  ean?: string;
  barcodes?: string[];
  updatedByEmail?: string;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface StockMovementItemDraft {
  id: string;
  category: ProductCategory;
  bucket: StockBucket;
  sku: string;
  size: string;
  includeCategoryMetadata: boolean;
  qtyText: string;
  priceText: string;
  articleCode?: string;
  namaBarang?: string;
  categoryCode?: string;
  categoryName?: string;
  colorCode?: string;
  colorName?: string;
  itemNote?: string;
}

export interface DailySaleItemDraft {
  id: string;
  category: ProductCategory;
  bucket: StockBucket;
  scheme: DiscountScheme;
  qtyText: string;
  priceText: string;
  sku?: string;
  rawBarcode?: string;
  articleCode?: string;
  colorName?: string;
  size?: string;
}

export interface BulkStoreDraft {
  name: string;
  targetRevenue: number;
  initialStockRegular: number;
  initialStockNew: number;
  contactEmail: string;
  contactPhone: string;
  channel?: SalesChannel;
}

export interface StoreStockSnapshot {
  store: StoreOutlet;
  initReg: number;
  initNew: number;
  inReg: number;
  inNew: number;
  trInReg: number;
  trInNew: number;
  trOutReg: number;
  trOutNew: number;
  retOld: number;
  retNew: number;
  soldReg: number;
  soldNew: number;
  soldRev: number;
  pendingIncomingCount: number;
  pendingIncomingQty: number;
  initTotal: number;
  trInTotal: number;
  trOutTotal: number;
  soldTotal: number;
  remainingReg: number;
  remainingNew: number;
  remainingTotal: number;
  targetPct: number | null;
  goodsInTotal: number;
  goodsOutTotal: number;
  turnoverPct: number;
}

export interface WarehouseStockSnapshot {
  baseProfileInitialStock: number;
  stokAwalEntriesTotal: number;
  supplierIn: number;
  returnFromStores: number;
  transferOutToStores: number;
  initialStock: number;
  currentStock: number;
}

export interface WarehouseDailyActivitySummary {
  dateKey: string;
  docCount: number;
  stokAwalQty: number;
  supplierInQty: number;
  kirimTokoQty: number;
  returHoQty: number;
  sjNumbers: string[];
  totalInQty: number;
  totalOutQty: number;
  netChangeQty: number;
}

export type WarehouseStockStatus = "Aman" | "Menipis" | "Habis" | "Minus";

export interface WarehouseSkuStatusRow {
  skuKey: string;
  displaySku: string;
  sizeLabel: string;
  categoryLabel: string;
  bucketLabel: string;
  stokAwal: number;
  supplierIn: number;
  kirimToko: number;
  returHo: number;
  lastDateKey: string;
  stokAkhir: number;
  status: WarehouseStockStatus;
}

export interface WarehouseMonthlyStoreShippingRow {
  storeId: string;
  storeName: string;
  channelLabel: string;
  totalQty: number;
  totalValue: number;
  shipmentCount: number;
  sjNumbers: string[];
  lastDateKey: string;
}

export interface WarehouseMonthlyShippingRecap {
  monthKey: string;
  year: number;
  monthIndex: number;
  monthLabel: string;
  isDecember: boolean;
  totalShippedQty: number;
  totalShippedValue: number;
  uniqueStoreCount: number;
  shipmentDocCount: number;
  storeBreakdown: WarehouseMonthlyStoreShippingRow[];
  movements: StockMovement[];
}

export interface StoreCategoryStockRow {
  store: StoreOutlet;
  stockSnapshot: StoreStockSnapshot;
  remainingByCategory: Record<ProductCategory, number>;
}

export type StorePerformanceIndicator = "NORMAL" | "YELLOW" | "ORANGE" | "RED";

export interface StorePerformanceRow {
  store: StoreOutlet;
  stokSp: number;
  stok1H: number;
  stokCounter: number;
  barangBaru: number;
  stokReguler: number;
  totalQuantity: number;
  octRevenue: number;
  novRevenue: number;
  decRevenue: number;
  sameMonthLastYearRevenue: number;
  annualTotalRevenue: number;
  monthlyAverageRevenue: number;
  indicator: StorePerformanceIndicator;
}

export interface MonthlyStockRollup {
  monthIndex: number;
  hasActivity: boolean;
  stokAwal: number;
  barangMasuk: number;
  retur: number;
  terjual: number;
  stokAkhir: number;
  turnoverPct: number | null;
}

export interface MonthlyStockTotals {
  stokAwal: number;
  barangMasuk: number;
  retur: number;
  terjual: number;
  stokAkhir: number;
  turnoverPct: number | null;
}

export function normalizeGarmentSize(raw?: string | null): GarmentSize | "" {
  const clean = (raw ?? "").trim().toUpperCase();
  const alias: Record<string, GarmentSize> = {
    S: "S",
    M: "M",
    L: "L",
    XL: "XL",
    "2XL": "2XL",
    XXL: "2XL",
    "3XL": "3XL",
    XXXL: "3XL",
    "4XL": "4XL",
    XXXXL: "4XL",
    "5XL": "5XL",
    XXXXXL: "5XL",
  };
  return alias[clean] ?? "";
}

export function parseSalesChannel(raw?: string | null): SalesChannel {
  return raw === "MATAHARI" ? "MATAHARI" : "RAMAYANA";
}

export function channelDisplayName(ch: SalesChannel): string {
  return ch === "MATAHARI" ? "MATAHARI" : "RAMAYANA dkk";
}

export function channelShortName(ch: SalesChannel): string {
  return ch === "MATAHARI" ? "Matahari" : "Ramayana";
}

export function parseMovementType(raw?: string | null): MovementType {
  const valid: MovementType[] = [
    "STOK_AWAL",
    "IN_NEW",
    "IN_REGULAR",
    "TRANSFER_IN",
    "TRANSFER_OUT",
    "RETURN_NEW",
    "RETURN_OLD",
    "OUT_RETURN",
  ];
  return valid.includes(raw as MovementType) ? (raw as MovementType) : "IN_NEW";
}

export function isReturnMovementType(type: MovementType): boolean {
  return type === "RETURN_NEW" || type === "RETURN_OLD" || type === "OUT_RETURN";
}

export function movementSign(type: MovementType): number {
  switch (type) {
    case "STOK_AWAL":
    case "IN_NEW":
    case "IN_REGULAR":
    case "TRANSFER_IN":
      return 1;
    default:
      return -1;
  }
}

export function movementLabel(type: MovementType): string {
  switch (type) {
    case "STOK_AWAL":
      return "Stok Awal Gudang";
    case "IN_NEW":
      return "Terima Gudang · Barang Baru";
    case "IN_REGULAR":
      return "Terima Gudang · Reguler";
    case "TRANSFER_IN":
      return "Mutasi Masuk (dari Toko)";
    case "TRANSFER_OUT":
      return "Mutasi Keluar (ke Toko)";
    case "RETURN_NEW":
      return "Retur ke HO · Barang Baru";
    case "RETURN_OLD":
      return "Retur ke HO · Barang Lama";
    case "OUT_RETURN":
      return "Retur ke Gudang (HO)";
  }
}

export function movementShortLabel(type: MovementType): string {
  switch (type) {
    case "STOK_AWAL":
      return "+Saldo Awal";
    case "IN_NEW":
      return "+Baru";
    case "IN_REGULAR":
      return "+Reg";
    case "TRANSFER_IN":
      return "+Mutasi";
    case "TRANSFER_OUT":
      return "-Mutasi";
    case "RETURN_NEW":
      return "-RetBaru";
    case "RETURN_OLD":
      return "-RetLama";
    case "OUT_RETURN":
      return "-Retur";
  }
}

export function parseMovementStatus(raw?: string | null): MovementStatus {
  const up = (raw ?? "").trim().toUpperCase();
  if (up === "PENDING" || up === "CONFIRMED" || up === "DISPUTED" || up === "REJECTED") {
    return up;
  }
  return "CONFIRMED";
}

export function movementStatusLabel(status: MovementStatus): string {
  switch (status) {
    case "PENDING":
      return "Menunggu Konfirmasi";
    case "CONFIRMED":
      return "Diterima";
    case "DISPUTED":
      return "Selisih";
    case "REJECTED":
      return "Ditolak";
  }
}

export function parseProductCategory(raw?: string | null): ProductCategory {
  const up = (raw ?? "").trim().toUpperCase();
  if (up === "SP" || up === "H1" || up === "COUNTER" || up === "NEW_PRODUCT") return up;
  return "COUNTER";
}

export function productCategoryLabel(cat: ProductCategory): string {
  switch (cat) {
    case "SP":
      return "SP";
    case "H1":
      return "1H";
    case "COUNTER":
      return "Counter";
    case "NEW_PRODUCT":
      return "New Produk";
  }
}

export function productCategoryDefaultBucket(cat: ProductCategory): StockBucket {
  return cat === "NEW_PRODUCT" ? "NEW" : "REGULAR";
}

export function resolveMovementBucket(mov: StockMovement): StockBucket {
  if (mov.type === "IN_NEW" || mov.type === "RETURN_NEW") return "NEW";
  if (mov.type === "IN_REGULAR" || mov.type === "RETURN_OLD") return "REGULAR";
  return mov.stockBucket === "NEW" ? "NEW" : "REGULAR";
}

export function formatDiscountLabel(firstPct: number, secondPct = 0): string {
  const p1 = Math.max(0, Math.min(100, Math.round(firstPct)));
  const p2 = Math.max(0, Math.min(100, Math.round(secondPct)));
  if (p1 === 0 && p2 === 0) return "Normal";
  if (p2 > 0) return `${p1}+${p2}%`;
  return `${p1}%`;
}

export function defaultDiscountSchemes(userId = ""): DiscountScheme[] {
  return [
    { id: "default_normal", userId, label: "Normal", firstPct: 0, secondPct: 0, description: "Harga normal tanpa potongan", active: true, sortOrder: 0, isDefault: true, updatedByEmail: "" },
    { id: "default_20", userId, label: "20%", firstPct: 20, secondPct: 0, description: "Diskon reguler 20%", active: true, sortOrder: 1, isDefault: true, updatedByEmail: "" },
    { id: "default_30", userId, label: "30%", firstPct: 30, secondPct: 0, description: "Diskon reguler 30%", active: true, sortOrder: 2, isDefault: true, updatedByEmail: "" },
    { id: "default_50", userId, label: "50%", firstPct: 50, secondPct: 0, description: "Diskon promo 50%", active: true, sortOrder: 3, isDefault: true, updatedByEmail: "" },
    { id: "default_60", userId, label: "60%", firstPct: 60, secondPct: 0, description: "Diskon promo besar 60%", active: true, sortOrder: 4, isDefault: true, updatedByEmail: "" },
    { id: "default_10_20", userId, label: "10+20%", firstPct: 10, secondPct: 20, description: "Diskon bertingkat 10% + 20%", active: true, sortOrder: 5, isDefault: true, updatedByEmail: "" },
    { id: "default_50_20", userId, label: "50+20%", firstPct: 50, secondPct: 20, description: "Diskon bertingkat 50% + 20%", active: true, sortOrder: 6, isDefault: true, updatedByEmail: "" },
  ];
}

export function resolveDiscountSchemes(remote: DiscountScheme[], userId = ""): DiscountScheme[] {
  const source = remote.length === 0 ? defaultDiscountSchemes(userId) : remote;
  return [...source].sort(
    (a, b) => a.sortOrder - b.sortOrder || a.firstPct - b.firstPct || a.secondPct - b.secondPct || a.label.localeCompare(b.label)
  );
}

export function activeDiscountSchemes(all: DiscountScheme[], userId = ""): DiscountScheme[] {
  const active = resolveDiscountSchemes(all, userId).filter((s) => s.active);
  return active.length > 0 ? active : [defaultDiscountSchemes(userId)[0]];
}

export function computeSchemeEffectivePercent(firstPct: number, secondPct: number): number {
  const p1 = Math.max(0, Math.min(100, firstPct));
  const p2 = Math.max(0, Math.min(100, secondPct));
  const remain = ((100 - p1) / 100) * ((100 - p2) / 100);
  return (1 - remain) * 100;
}

export function computeSchemeNetAmount(subtotal: number, firstPct: number, secondPct: number): number {
  if (subtotal <= 0) return 0;
  const p1 = Math.max(0, Math.min(100, firstPct));
  const p2 = Math.max(0, Math.min(100, secondPct));
  const afterFirst = (subtotal * (100 - p1)) / 100;
  const afterSecond = (afterFirst * (100 - p2)) / 100;
  return Math.max(0, Math.min(subtotal, Math.round(afterSecond)));
}

export function computeSchemeDiscountAmount(subtotal: number, firstPct: number, secondPct: number): number {
  return Math.max(0, subtotal - computeSchemeNetAmount(subtotal, firstPct, secondPct));
}

export function getStoreInitialRegular(store: StoreOutlet): number {
  if (store.initialStockRegular > 0) return store.initialStockRegular;
  if (store.initialStockRegular === 0 && store.initialStockNew === 0 && store.initialStock > 0) {
    return store.initialStock;
  }
  if (store.initialStockRegular === 0 && store.initialStock > store.initialStockNew) {
    return Math.max(0, store.initialStock - store.initialStockNew);
  }
  return Math.max(0, store.initialStockRegular);
}

export function getStoreInitialNew(store: StoreOutlet): number {
  return Math.max(0, store.initialStockNew);
}

export function canAccessStore(session: WorkspaceSession, storeId: string): boolean {
  if (session.role === "OWNER") return true;
  if (session.role === "UNAUTHORIZED") return false;
  if (session.assignedStoreIds.length === 0) return true;
  if (session.role === "GUDANG" && (storeId === "HO" || storeId === "GUDANG_HO")) return true;
  return session.assignedStoreIds.includes(storeId.trim());
}
