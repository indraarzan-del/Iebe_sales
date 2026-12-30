import {
  ClipboardCheck,
  Download,
  Edit3,
  FileSpreadsheet,
  Package,
  RotateCcw,
  Search,
  Sparkles,
  Trash2,
  Warehouse,
  X,
} from "lucide-react";
import { useEffect, useMemo, useState } from "react";
import type {
  ArticleMaster,
  GarmentSize,
  InventoryLocationType,
  InventoryOpnameRecord,
  StockMovement,
  StoreOutlet,
  WarehouseStockStatus,
  WorkspaceRole,
} from "../types/models";
import { GARMENT_SIZES, channelDisplayName } from "../types/models";
import {
  deleteOpnameRecord,
  saveOpnameAdjustment,
  type InventorySyncMode,
} from "../services/inventoryRepository";
import {
  deleteArticle,
  loadCachedArticles,
  saveArticle,
} from "../services/articleRepository";
import {
  enqueuePendingSpgArticle,
  removePendingSpgArticleByCode,
} from "../services/spgArticleQueue";
import { BarcodeScannerBar } from "../components/BarcodeScannerBar";
import { ArticlePhotoThumb } from "../components/ArticlePhotoThumb";
import { resolveArticlePhoto } from "../utils/articlePhoto";
import {
  computeInventorySizeMatrix,
  downloadInventoryCsv,
  downloadInventoryExcel,
  downloadOpnameTemplateCsv,
  getSizeQtyFromRow,
  type InventorySizeMatrixRow,
} from "../utils/inventory";
import { formatDateDisplay, formatNumber, todayDateKey } from "../utils/formatters";
import { mapSkuCategoryCode, mapSkuColorCode, resolveSkuScan, type SkuMatchSource } from "../utils/skuParser";

interface InventoryPageProps {
  ownerUid: string;
  role: WorkspaceRole;
  isSpgMode?: boolean;
  stores: StoreOutlet[];
  stockMovements: StockMovement[];
  articles: ArticleMaster[];
  opnames: InventoryOpnameRecord[];
  opnameSyncMode: InventorySyncMode;
  opnameSyncDetail: string;
  onArticleChanged?: (article: ArticleMaster, removed?: boolean) => void;
  onNotify: (msg: string, kind?: "success" | "error") => void;
}

export function InventoryPage({
  ownerUid,
  role,
  isSpgMode,
  stores,
  stockMovements,
  articles,
  opnames,
  opnameSyncMode,
  opnameSyncDetail,
  onArticleChanged,
  onNotify,
}: InventoryPageProps) {
  const spgMode = Boolean(isSpgMode ?? role === "SPG");
  const canOpname = !spgMode && (role === "OWNER" || role === "SPV" || role === "GUDANG");
  const [tab, setTab] = useState<InventoryLocationType>(spgMode ? "STORE" : "HO");
  useEffect(() => {
    if (spgMode && tab === "HO") {
      setTab("STORE");
    }
  }, [spgMode, tab]);
  const [groupFilter, setGroupFilter] = useState<"ALL" | "RAMAYANA" | "MATAHARI">("ALL");
  const [storeFilter, setStoreFilter] = useState("ALL");
  const [catFilter, setCatFilter] = useState("ALL");
  const [colorFilter, setColorFilter] = useState("ALL");
  const [statusFilter, setStatusFilter] = useState<"ALL" | WarehouseStockStatus>("ALL");
  const [searchText, setSearchText] = useState("");

  // Stock Opname Modal
  const [opnameOpen, setOpnameOpen] = useState(false);
  const [opLoc, setOpLoc] = useState<InventoryLocationType>("HO");
  const [opStoreId, setOpStoreId] = useState("HO");
  const [opDate, setOpDate] = useState(todayDateKey());
  const [opSku, setOpSku] = useState("");
  const [opSize, setOpSize] = useState<GarmentSize>("L");
  const [opSysQty, setOpSysQty] = useState(0);
  const [opActualQty, setOpActualQty] = useState("0");
  const [opReason, setOpReason] = useState("");
  const [opBusy, setOpBusy] = useState(false);
  const [scanHistory, setScanHistory] = useState<Array<{ prevSearch: string; sku: string; createdArticle?: ArticleMaster }>>([]);
  const [lastScanLabel, setLastScanLabel] = useState("");
  const [scanMappingDebug, setScanMappingDebug] = useState<{
    rawBarcode: string;
    resolvedSku: string;
    matchSource: SkuMatchSource;
  } | null>(null);
  const [autoAddedNotice, setAutoAddedNotice] = useState<{
    article: ArticleMaster;
    queuedLocally: boolean;
    prevSearch: string;
  } | null>(null);
  const [quickEditOpen, setQuickEditOpen] = useState(false);
  const [qeName, setQeName] = useState("");
  const [qeCatCode, setQeCatCode] = useState("");
  const [qeCatName, setQeCatName] = useState("");
  const [qeColorName, setQeColorName] = useState("");
  const [qePrice, setQePrice] = useState("0");
  const [qeSaving, setQeSaving] = useState(false);
  const [autoOpenOpname, setAutoOpenOpname] = useState(true);
  const [photoPreview, setPhotoPreview] = useState<{ src: string; title: string; subtitle: string } | null>(null);

  const findPhotoForRow = useMemo(() => {
    const byArtColor = new Map<string, string>();
    const byArt = new Map<string, string>();
    for (const a of articles) {
      const src = resolveArticlePhoto(a);
      if (!src) continue;
      const artKey = a.articleCode.trim().toUpperCase();
      const colKey = a.colorCode.trim().toUpperCase();
      if (colKey) byArtColor.set(`${artKey}|${colKey}`, src);
      if (!byArt.has(artKey)) byArt.set(artKey, src);
    }
    return (articleCode: string, colorCode = "") => {
      const artKey = articleCode.trim().toUpperCase();
      const colKey = colorCode.trim().toUpperCase();
      return (colKey ? byArtColor.get(`${artKey}|${colKey}`) : undefined) || byArt.get(artKey) || "";
    };
  }, [articles]);

  const opMatchedPhotoSrc = useMemo(() => {
    if (!opSku.trim()) return "";
    const resolved = resolveSkuScan(opSku, articles);
    return resolveArticlePhoto(resolved.matchedArticle) || findPhotoForRow(resolved.resolvedArticleCode, resolved.resolvedColorCode);
  }, [opSku, articles, findPhotoForRow]);

  const matrix = useMemo(
    () =>
      computeInventorySizeMatrix({
        movements: stockMovements,
        opnames,
        stores,
        articles,
      }),
    [stockMovements, opnames, stores, articles]
  );

  const assignedStoreIdsSet = useMemo(
    () => new Set(stores.filter((s) => s.active).map((s) => s.id)),
    [stores]
  );

  const visibleStoreRows = useMemo(
    () =>
      spgMode
        ? matrix.storeRows.filter((r) => assignedStoreIdsSet.has(r.storeId))
        : matrix.storeRows,
    [matrix.storeRows, spgMode, assignedStoreIdsSet]
  );

  const activeRowsSource = tab === "HO" ? matrix.warehouseRows : visibleStoreRows;

  const uniqueCategories = useMemo(
    () => Array.from(new Set(activeRowsSource.map((r) => r.categoryName).filter(Boolean))).sort(),
    [activeRowsSource]
  );
  const uniqueColors = useMemo(
    () => Array.from(new Set(activeRowsSource.map((r) => r.colorName).filter((c) => c && c !== "-"))).sort(),
    [activeRowsSource]
  );

  const filteredRows = useMemo(() => {
    const q = searchText.trim().toLowerCase();
    return activeRowsSource.filter((r) => {
      if (tab === "STORE" && groupFilter !== "ALL" && r.groupLabel !== groupFilter) return false;
      if (tab === "STORE" && storeFilter !== "ALL" && r.storeId !== storeFilter) return false;
      if (catFilter !== "ALL" && r.categoryName !== catFilter) return false;
      if (colorFilter !== "ALL" && r.colorName !== colorFilter) return false;
      if (statusFilter !== "ALL" && r.status !== statusFilter) return false;
      if (q) {
        const hay = `${r.articleCode} ${r.namaBarang} ${r.colorName} ${r.categoryName} ${r.storeName}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }, [activeRowsSource, tab, groupFilter, storeFilter, catFilter, colorFilter, statusFilter, searchText]);

  const totals = useMemo(() => {
    return filteredRows.reduce(
      (acc, r) => ({
        totalQty: acc.totalQty + r.totalQty,
        lowOrMinus: acc.lowOrMinus + (r.status === "Menipis" || r.status === "Minus" || r.status === "Habis" ? 1 : 0),
        minusCount: acc.minusCount + (r.status === "Minus" ? 1 : 0),
        inTransit: acc.inTransit + r.inTransitQty,
        qtyS: acc.qtyS + r.qtyS,
        qtyM: acc.qtyM + r.qtyM,
        qtyL: acc.qtyL + r.qtyL,
        qtyXL: acc.qtyXL + r.qtyXL,
        qty2XL: acc.qty2XL + r.qty2XL,
        extra: acc.extra + r.qty3XL + r.qty4XL + r.qty5XL,
      }),
      { totalQty: 0, lowOrMinus: 0, minusCount: 0, inTransit: 0, qtyS: 0, qtyM: 0, qtyL: 0, qtyXL: 0, qty2XL: 0, extra: 0 }
    );
  }, [filteredRows]);

  const openOpnameForRow = (row?: InventorySizeMatrixRow) => {
    if (row) {
      setOpLoc(row.locationType);
      setOpStoreId(row.locationType === "HO" ? "HO" : row.storeId);
      setOpSku(`${row.articleCode}${row.colorCode}`);
      const defaultSize: GarmentSize = "L";
      setOpSize(defaultSize);
      const sq = getSizeQtyFromRow(row, defaultSize);
      setOpSysQty(sq);
      setOpActualQty(String(Math.max(0, sq)));
    } else {
      setOpLoc(tab);
      setOpStoreId(tab === "HO" ? "HO" : stores.find((s) => s.active)?.id || "");
      setOpSku("");
      setOpSize("L");
      setOpSysQty(0);
      setOpActualQty("0");
    }
    setOpDate(todayDateKey());
    setOpReason("");
    setOpnameOpen(true);
  };

  const handleSaveOpname = async (e: React.FormEvent) => {
    e.preventDefault();
    const stObj = stores.find((s) => s.id === opStoreId);
    setOpBusy(true);
    try {
      const res = await saveOpnameAdjustment(ownerUid, {
        locationType: opLoc,
        storeId: opLoc === "HO" ? "HO" : opStoreId,
        storeName: opLoc === "HO" ? "Gudang HO (Pusat)" : stObj?.name || opStoreId,
        dateKey: opDate,
        sku: opSku,
        size: opSize,
        systemQty: opSysQty,
        actualQty: Number(opActualQty) || 0,
        reason: opReason,
      });
      setOpnameOpen(false);
      onNotify(
        res.mode === "LOCAL_FALLBACK"
          ? `Stock Opname tersimpan lokal (selisih ${res.record.variance >= 0 ? "+" : ""}${res.record.variance} pcs).`
          : `Stock Opname tersimpan ke Firestore (selisih ${res.record.variance >= 0 ? "+" : ""}${res.record.variance} pcs).`,
        "success"
      );
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menyimpan Stock Opname.", "error");
    } finally {
      setOpBusy(false);
    }
  };

  const handleDeleteOpname = async (rec: InventoryOpnameRecord) => {
    if (!window.confirm(`Hapus catatan Stock Opname ${rec.sku} (${rec.size || "-"})?`)) return;
    await deleteOpnameRecord(ownerUid, rec.id);
    onNotify("Catatan Stock Opname dihapus.", "success");
  };

  const handleInventoryScan = async (rawCode: string) => {
    const cleanRaw = rawCode
      .replace(/[\u0000-\u001F\u007F\r\n\t]+/g, "")
      .trim()
      .toUpperCase()
      .replace(/\s+/g, "");
    if (!cleanRaw) return;

    // Check both live state and local cache to avoid duplicate auto-create on rapid scans
    const existingPool = [...articles, ...loadCachedArticles(ownerUid)];
    const resolved = resolveSkuScan(cleanRaw, existingPool);
    const parsed = resolved.parsed;
    const knownArticle = resolved.matchedArticle;

    const prevSearch = searchText;
    // Clear stale filters (e.g. previous article/category/color/status) so scan never gets stuck at 0 rows
    setCatFilter("ALL");
    setColorFilter("ALL");
    setStatusFilter("ALL");

    setScanMappingDebug({
      rawBarcode: cleanRaw,
      resolvedSku: resolved.resolvedArticleCode || (resolved.isUnmappedNumeric ? "" : cleanRaw),
      matchSource: resolved.matchSource,
    });

    // Pure numeric barcode (EAN/UPC/ID) with no Master SKU match:
    // NEVER overwrite articleCode with raw digits or auto-register as a broken article!
    if (resolved.isUnmappedNumeric) {
      setSearchText(cleanRaw);
      setLastScanLabel(`Raw: ${cleanRaw} → SKU: Belum terpetakan (barcode angka)`);
      setScanHistory((prev) => [{ prevSearch, sku: cleanRaw }, ...prev.slice(0, 19)]);
      onNotify(
        `Barcode angka ${cleanRaw} belum terpetakan di Master SKU. Tidak di-auto-register agar artikel tidak rusak.`,
        "error"
      );
      return;
    }

    const searchToken = resolved.resolvedArticleCode || parsed.articleCode || cleanRaw;
    setSearchText(searchToken);
    const catTxt = resolved.resolvedCategoryName ? ` · ${resolved.resolvedCategoryName}` : "";
    const colTxt = resolved.resolvedColorName ? ` · ${resolved.resolvedColorName}` : "";
    const szTxt = resolved.resolvedSize ? ` · ${resolved.resolvedSize}` : "";
    setLastScanLabel(`Raw: ${cleanRaw} → SKU: ${searchToken}${catTxt}${colTxt}${szTxt}`);

    let createdArticle: ArticleMaster | undefined;

    if (!knownArticle && parsed.hasSkuPattern && parsed.articleCode && cleanRaw.length >= 4) {
      const catCode = parsed.categoryCode || "";
      const catInfo = mapSkuCategoryCode(catCode);
      const colInfo = mapSkuColorCode(parsed.colorCode);
      const resolvedCatName = parsed.categoryName || catInfo.name || catCode;
      const resolvedColorName = parsed.colorName || colInfo.name || parsed.colorCode;
      const resolvedSize = parsed.size || "L";
      const namaBarang = resolvedCatName || parsed.articleCode;

      try {
        const res = await saveArticle(ownerUid, role === "OWNER", {
          articleCode: parsed.articleCode,
          namaBarang,
          categoryCode: catCode,
          categoryName: resolvedCatName,
          colorCode: parsed.colorCode,
          colorName: resolvedColorName,
          hargaDefault: 0,
          sizes: [resolvedSize],
          archived: false,
          needsReview: true,
          source: "inventory_scan_auto",
        });
        createdArticle = res.article;
        const queuedLocally = res.mode !== "FIRESTORE";
        if (queuedLocally) {
          enqueuePendingSpgArticle(ownerUid, {
            rawSku: cleanRaw,
            articleCode: parsed.articleCode,
            categoryCode: catCode,
            categoryName: resolvedCatName,
            colorCode: parsed.colorCode,
            colorName: resolvedColorName,
            namaBarang,
            hargaDefault: 0,
            size: resolvedSize,
            source: "inventory_scan_auto",
            needsReview: true,
          });
        }
        onArticleChanged?.(res.article, false);
        setAutoAddedNotice({ article: res.article, queuedLocally, prevSearch });
        onNotify(
          queuedLocally
            ? "Artikel baru ditambahkan ke antrean lokal (menunggu sinkronisasi)."
            : "Artikel baru ditambahkan ke database",
          "success"
        );
      } catch {
        // Fallback: never fail inventory scan / opname if rules reject write
        enqueuePendingSpgArticle(ownerUid, {
          rawSku: cleanRaw,
          articleCode: parsed.articleCode,
          categoryCode: catCode,
          categoryName: resolvedCatName,
          colorCode: parsed.colorCode,
          colorName: resolvedColorName,
          namaBarang,
          hargaDefault: 0,
          size: resolvedSize,
          source: "inventory_scan_auto",
          needsReview: true,
        });
        const localOnlyArticle: ArticleMaster = {
          id: `art_${parsed.articleCode}${parsed.colorCode ? `_${parsed.colorCode}` : ""}`,
          userId: ownerUid,
          articleCode: parsed.articleCode,
          namaBarang,
          categoryCode: catCode,
          categoryName: resolvedCatName,
          colorCode: parsed.colorCode,
          colorName: resolvedColorName,
          hargaDefault: 0,
          sizes: [resolvedSize],
          archived: false,
          needsReview: true,
          source: "inventory_scan_auto",
          createdAtMs: Date.now(),
          updatedAtMs: Date.now(),
        };
        createdArticle = localOnlyArticle;
        setAutoAddedNotice({ article: localOnlyArticle, queuedLocally: true, prevSearch });
        onNotify("Artikel baru disimpan ke antrean lokal (izin Firestore terbatas).", "success");
      }
    }

    setScanHistory((prev) => [{ prevSearch, sku: cleanRaw, createdArticle }, ...prev.slice(0, 19)]);

    // If user enables auto-open and can opname, open Opname modal only when row matches current location
    const targetArticle = resolved.resolvedArticleCode;
    const targetColor = resolved.resolvedColorCode;
    const matchedRow = activeRowsSource.find(
      (r) =>
        r.articleCode === targetArticle &&
        (!targetColor || r.colorCode === targetColor)
    );
    const activeLocLabel = tab === "HO" ? "Gudang Pusat (HO)" : "Stok Toko / Cabang";
    if (autoOpenOpname && canOpname) {
      if (matchedRow) {
        const targetSz: GarmentSize = resolved.resolvedSize || "L";
        const sysQty = getSizeQtyFromRow(matchedRow, targetSz);
        setOpLoc(matchedRow.locationType);
        setOpStoreId(matchedRow.locationType === "HO" ? "HO" : matchedRow.storeId);
        // Preserve real articleCode+colorCode (never store raw numeric barcode as opSku)
        setOpSku(`${matchedRow.articleCode}${matchedRow.colorCode}${targetSz}`);
        setOpSize(targetSz);
        setOpSysQty(sysQty);
        setOpActualQty(String(Math.max(0, sysQty)));
        setOpDate(todayDateKey());
        setOpReason(
          resolved.matchSource === "EXACT_BARCODE"
            ? `Scan barcode ${cleanRaw}`
            : "Scan barcode inventori"
        );
        setOpnameOpen(true);
        onNotify(`Ditemukan ${matchedRow.articleCode} (${targetSz}) · Sistem: ${sysQty} pcs`, "success");
      } else if (!createdArticle) {
        onNotify(
          `SKU ${searchToken} tidak ditemukan di ${activeLocLabel}. Filter diperbarui ke ${searchToken}.`,
          "error"
        );
      }
    } else if (!createdArticle) {
      onNotify(
        matchedRow
          ? `Filter otomatis ke ${searchToken}${catTxt}`
          : `Filter disetel ke ${searchToken} (belum ada stok di ${activeLocLabel}).`,
        "success"
      );
    }
  };

  const undoCreatedArticle = async (art: ArticleMaster) => {
    removePendingSpgArticleByCode(ownerUid, art.articleCode, art.colorCode);
    await deleteArticle(ownerUid, art.id);
    onArticleChanged?.(art, true);
  };

  const handleUndoInventoryScan = async () => {
    if (scanHistory.length === 0) return;
    const [latest, ...rest] = scanHistory;
    setScanHistory(rest);
    setSearchText(latest.prevSearch);
    setLastScanLabel("");
    setScanMappingDebug(null);
    if (latest.createdArticle) {
      await undoCreatedArticle(latest.createdArticle);
      setAutoAddedNotice(null);
      onNotify(`Undo scan & hapus artikel baru ${latest.createdArticle.articleCode}`, "success");
    } else {
      onNotify(`Undo scan ${latest.sku}`, "success");
    }
  };

  const openQuickEditAutoArticle = (art: ArticleMaster) => {
    setQeName(art.namaBarang);
    setQeCatCode(art.categoryCode);
    setQeCatName(art.categoryName);
    setQeColorName(art.colorName);
    setQePrice(String(art.hargaDefault || 0));
    setQuickEditOpen(true);
  };

  const handleSaveQuickEdit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!autoAddedNotice) return;
    const art = autoAddedNotice.article;
    setQeSaving(true);
    try {
      const cleanCatCode = qeCatCode.trim().toUpperCase();
      const catInfo = mapSkuCategoryCode(cleanCatCode);
      const res = await saveArticle(ownerUid, role === "OWNER", {
        existingId: art.id,
        articleCode: art.articleCode,
        namaBarang: qeName.trim() || qeCatName.trim() || art.articleCode,
        categoryCode: cleanCatCode,
        categoryName: qeCatName.trim() || catInfo.name || cleanCatCode,
        colorCode: art.colorCode,
        colorName: qeColorName.trim() || art.colorName,
        hargaDefault: Math.max(0, Math.round(Number(qePrice) || 0)),
        sizes: art.sizes.length > 0 ? art.sizes : ["L"],
        archived: false,
        needsReview: false,
        source: art.source,
      });
      if (res.mode === "FIRESTORE") {
        removePendingSpgArticleByCode(ownerUid, art.articleCode, art.colorCode);
      }
      onArticleChanged?.(res.article, false);
      setQuickEditOpen(false);
      setAutoAddedNotice(null);
      onNotify(
        res.mode === "FIRESTORE"
          ? `Artikel ${res.article.articleCode} dilengkapi & disimpan.`
          : `Artikel ${res.article.articleCode} diperbarui di cache lokal.`,
        "success"
      );
    } finally {
      setQeSaving(false);
    }
  };

  const scopeLabel = tab === "HO" ? "gudang_ho" : "stok_toko";

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      {/* Header */}
      <div className="card">
        <div className="row-between">
          <div>
            <div className="row-gap">
              <Package size={20} color="var(--emerald)" />
              <h2 style={{ margin: 0, fontSize: 18 }}>Inventori per Ukuran & Stock Opname</h2>
              <span
                className={`badge ${
                  opnameSyncMode === "FIRESTORE"
                    ? "badge-emerald"
                    : opnameSyncMode === "CACHE"
                    ? "badge-indigo"
                    : "badge-amber"
                }`}
                title={opnameSyncDetail}
              >
                {opnameSyncMode === "FIRESTORE"
                  ? "Firestore Live"
                  : opnameSyncMode === "CACHE"
                  ? "Cache Offline"
                  : "Fallback Lokal"}
              </span>
            </div>
            <div className="muted" style={{ fontSize: 12.5, marginTop: 3 }}>
              Pemisahan saldo Gudang Pusat & Cabang per ukuran (S, M, L, XL, 2XL, 3XL–5XL), pantau in-transit & selisih opname.
            </div>
          </div>

          <div className="row-gap">
            <button
              type="button"
              className="btn btn-sm"
              onClick={() => {
                downloadOpnameTemplateCsv(filteredRows, scopeLabel);
                onNotify("Template Stock Opname CSV (UTF-8 BOM) diunduh.", "success");
              }}
            >
              <Download size={14} />
              Template Opname
            </button>
            <button
              type="button"
              className="btn btn-sm"
              onClick={() => {
                downloadInventoryCsv(filteredRows, scopeLabel);
                onNotify("Data inventori CSV (UTF-8 BOM) diunduh.", "success");
              }}
            >
              <Download size={14} />
              Export CSV
            </button>
            <button
              type="button"
              className="btn btn-sm"
              onClick={async () => {
                await downloadInventoryExcel(filteredRows, scopeLabel);
                onNotify("Data inventori Excel (.xlsx) diunduh.", "success");
              }}
            >
              <FileSpreadsheet size={14} />
              Export Excel
            </button>
            {canOpname && (
              <button type="button" className="btn btn-sm btn-primary" onClick={() => openOpnameForRow()}>
                <ClipboardCheck size={14} />
                Input Stock Opname
              </button>
            )}
          </div>
        </div>

        <div className="chip-row" style={{ marginTop: 12 }}>
          {!spgMode && (
            <button
              type="button"
              className={`chip-btn ${tab === "HO" ? "active" : ""}`}
              onClick={() => setTab("HO")}
            >
              <Warehouse size={14} />
              Gudang Pusat (HO) ({matrix.warehouseRows.length})
            </button>
          )}
          <button
            type="button"
            className={`chip-btn ${tab === "STORE" ? "active-indigo" : ""}`}
            onClick={() => setTab("STORE")}
          >
            <Package size={14} />
            Stok Toko / Cabang ({visibleStoreRows.length})
          </button>
        </div>
      </div>

      {/* Scanner Bar (hidden in SPG mode) */}
      {!spgMode && (
        <BarcodeScannerBar
          useCentralModal
          onScan={(code) => {
            void handleInventoryScan(code);
          }}
          onUndo={() => {
            void handleUndoInventoryScan();
          }}
          onError={(msg) => onNotify(msg, "error")}
          canUndo={scanHistory.length > 0}
          lastScanLabel={lastScanLabel}
          placeholder="Scan barcode SKU untuk filter / buka Stock Opname..."
        />
      )}

      {!spgMode && scanMappingDebug && (
        <div
          className={`card-tint row-between`}
          style={{
            padding: "7px 12px",
            fontSize: 12,
            gap: 8,
            flexWrap: "wrap",
            borderColor:
              scanMappingDebug.matchSource === "UNMAPPED_NUMERIC"
                ? "var(--amber)"
                : undefined,
          }}
        >
          <div className="row-gap" style={{ gap: 8, flexWrap: "wrap", minWidth: 0, alignItems: "center" }}>
            {(() => {
              const resolvedDbg = resolveSkuScan(scanMappingDebug.rawBarcode, articles);
              const dbgPhoto =
                resolveArticlePhoto(resolvedDbg.matchedArticle) ||
                findPhotoForRow(scanMappingDebug.resolvedSku, resolvedDbg.resolvedColorCode);
              if (!dbgPhoto) return null;
              return (
                <ArticlePhotoThumb
                  src={dbgPhoto}
                  alt={scanMappingDebug.resolvedSku || scanMappingDebug.rawBarcode}
                  size={34}
                  onClick={() =>
                    setPhotoPreview({
                      src: dbgPhoto,
                      title: scanMappingDebug.resolvedSku || scanMappingDebug.rawBarcode,
                      subtitle: resolvedDbg.resolvedCategoryName || "Foto dari Master SKU",
                    })
                  }
                />
              );
            })()}
            <span
              className={`badge ${
                scanMappingDebug.matchSource === "UNMAPPED_NUMERIC"
                  ? "badge-amber"
                  : scanMappingDebug.matchSource === "EXACT_BARCODE"
                  ? "badge-emerald"
                  : "badge-indigo"
              }`}
            >
              {scanMappingDebug.matchSource === "EXACT_BARCODE"
                ? "Exact Barcode"
                : scanMappingDebug.matchSource === "EXACT_ARTICLE"
                ? "Exact SKU"
                : scanMappingDebug.matchSource === "UNMAPPED_NUMERIC"
                ? "Barcode Angka"
                : "Parser SKU"}
            </span>
            <span style={{ fontFamily: "monospace", fontWeight: 700, wordBreak: "break-all" }}>
              Raw: {scanMappingDebug.rawBarcode} {"->"} SKU:{" "}
              {scanMappingDebug.resolvedSku || "Belum terpetakan"}
            </span>
          </div>
          {scanMappingDebug.matchSource === "UNMAPPED_NUMERIC" && (
            <span className="muted" style={{ fontSize: 11.5 }}>
              Tidak di-auto-register sebagai artikel rusak.
            </span>
          )}
        </div>
      )}

      {canOpname && (
        <div
          className="card-tint row-between"
          style={{ padding: "8px 12px", fontSize: 12.5, gap: 8, flexWrap: "wrap" }}
        >
          <label
            style={{
              display: "inline-flex",
              alignItems: "center",
              gap: 8,
              cursor: "pointer",
              fontWeight: 600,
              userSelect: "none",
            }}
          >
            <input
              type="checkbox"
              checked={autoOpenOpname}
              onChange={(e) => setAutoOpenOpname(e.target.checked)}
              style={{ width: 16, height: 16, accentColor: "var(--emerald)" }}
            />
            Auto-buka Input Stock Opname saat SKU cocok di lokasi aktif
          </label>
          <span className="faint" style={{ fontSize: 11.5 }}>
            Lokasi aktif: <strong>{tab === "HO" ? "Gudang Pusat (HO)" : "Stok Toko / Cabang"}</strong>
          </span>
        </div>
      )}

      {!spgMode && autoAddedNotice && (
        <div className="banner banner-amber" style={{ fontSize: 12.5, gap: 10, flexWrap: "wrap" }}>
          <div style={{ flex: 1, minWidth: 0 }}>
            <div className="row-gap" style={{ gap: 6, flexWrap: "wrap" }}>
              <Sparkles size={14} />
              <strong>Artikel baru ditambahkan ke database</strong>
              <span className="badge badge-amber">Perlu Review</span>
              {autoAddedNotice.queuedLocally && (
                <span className="badge badge-neutral">Antrean Lokal</span>
              )}
            </div>
            <div className="muted" style={{ fontSize: 11.5, marginTop: 2 }}>
              <strong>{autoAddedNotice.article.articleCode}</strong>
              {autoAddedNotice.article.categoryName ? ` · ${autoAddedNotice.article.categoryName}` : ""}
              {autoAddedNotice.article.colorName ? ` · ${autoAddedNotice.article.colorName}` : ""}
              {autoAddedNotice.article.sizes[0] ? ` · ${autoAddedNotice.article.sizes[0]}` : ""}
              {" · Harga: Rp 0"}
            </div>
          </div>
          <div className="row-gap" style={{ gap: 6 }}>
            <button
              type="button"
              className="btn btn-sm btn-primary"
              onClick={() => openQuickEditAutoArticle(autoAddedNotice.article)}
            >
              <Edit3 size={13} />
              Edit Cepat
            </button>
            <button
              type="button"
              className="btn btn-sm btn-soft-danger"
              onClick={async () => {
                await undoCreatedArticle(autoAddedNotice.article);
                setSearchText(autoAddedNotice.prevSearch);
                setAutoAddedNotice(null);
                onNotify("Penambahan artikel baru dibatalkan.", "success");
              }}
            >
              <RotateCcw size={13} />
              Undo
            </button>
            <button
              type="button"
              className="btn-icon"
              aria-label="Tutup notifikasi"
              onClick={() => setAutoAddedNotice(null)}
            >
              <X size={14} />
            </button>
          </div>
        </div>
      )}

      {/* KPI Cards */}
      <div className="grid-kpi">
        <div className="card">
          <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>TOTAL SALDO ({tab === "HO" ? "HO" : "TOKO"})</div>
          <div className="tabular" style={{ fontSize: 22, fontWeight: 800, color: "var(--emerald)", marginTop: 4 }}>
            {formatNumber(totals.totalQty)} pcs
          </div>
          <div className="faint" style={{ fontSize: 11 }}>
            S:{totals.qtyS} · M:{totals.qtyM} · L:{totals.qtyL} · XL:{totals.qtyXL} · 2XL:{totals.qty2XL}
            {totals.extra > 0 ? ` · 3–5XL:${totals.extra}` : ""}
          </div>
        </div>
        <div className="card">
          <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>IN-TRANSIT (PENDING SJ)</div>
          <div className="tabular" style={{ fontSize: 22, fontWeight: 800, color: "var(--indigo)", marginTop: 4 }}>
            {formatNumber(totals.inTransit)} pcs
          </div>
          <div className="faint" style={{ fontSize: 11 }}>
            HO: {formatNumber(matrix.hoInTransitTotal)} · Toko: {formatNumber(matrix.storeInTransitTotal)}
          </div>
        </div>
        <div className="card">
          <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>VARIAN MENIPIS / MINUS</div>
          <div className="tabular" style={{ fontSize: 22, fontWeight: 800, color: totals.minusCount > 0 ? "var(--red)" : "var(--amber)", marginTop: 4 }}>
            {formatNumber(totals.lowOrMinus)}
          </div>
          <div className="faint" style={{ fontSize: 11 }}>
            Minus: {totals.minusCount} varian
          </div>
        </div>
      </div>

      {/* Filters */}
      <div className="card">
        <div className="grid-3">
          <div className="field-group">
            <label className="field-label">Cari Artikel / Warna / Toko</label>
            <div style={{ position: "relative" }}>
              <Search size={14} style={{ position: "absolute", left: 10, top: 12, color: "var(--text-faint)" }} />
              <input
                type="search"
                className="input"
                style={{ paddingLeft: 32 }}
                value={searchText}
                onChange={(e) => setSearchText(e.target.value)}
                placeholder="A1BP8006, WHITE..."
              />
            </div>
          </div>

          <div className="field-group">
            <label className="field-label">Kategori</label>
            <select className="select" value={catFilter} onChange={(e) => setCatFilter(e.target.value)}>
              <option value="ALL">Semua Kategori</option>
              {uniqueCategories.map((c) => (
                <option key={c} value={c}>{c}</option>
              ))}
            </select>
          </div>

          <div className="field-group">
            <label className="field-label">Warna</label>
            <select className="select" value={colorFilter} onChange={(e) => setColorFilter(e.target.value)}>
              <option value="ALL">Semua Warna</option>
              {uniqueColors.map((c) => (
                <option key={c} value={c}>{c}</option>
              ))}
            </select>
          </div>
        </div>

        <div className="grid-3" style={{ marginTop: 10 }}>
          {tab === "STORE" && (
            <>
              <div className="field-group">
                <label className="field-label">Grup</label>
                <select
                  className="select"
                  value={groupFilter}
                  onChange={(e) => setGroupFilter(e.target.value as "ALL" | "RAMAYANA" | "MATAHARI")}
                >
                  <option value="ALL">Semua Grup</option>
                  <option value="RAMAYANA">{channelDisplayName("RAMAYANA")}</option>
                  <option value="MATAHARI">{channelDisplayName("MATAHARI")}</option>
                </select>
              </div>
              <div className="field-group">
                <label className="field-label">Toko / Cabang</label>
                <select className="select" value={storeFilter} onChange={(e) => setStoreFilter(e.target.value)}>
                  <option value="ALL">Semua Toko</option>
                  {stores.filter((s) => s.active).map((s) => (
                    <option key={s.id} value={s.id}>{s.name}</option>
                  ))}
                </select>
              </div>
            </>
          )}
          <div className="field-group">
            <label className="field-label">Filter Status Stok</label>
            <select
              className="select"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value as "ALL" | WarehouseStockStatus)}
            >
              <option value="ALL">Semua Status</option>
              <option value="Aman">Aman (&gt;5)</option>
              <option value="Menipis">Menipis (1–5)</option>
              <option value="Habis">Habis (0)</option>
              <option value="Minus">Minus (&lt;0)</option>
            </select>
          </div>
        </div>
      </div>

      {/* Size Matrix Table */}
      <div className="card">
        <h3 style={{ margin: "0 0 10px", fontSize: 15 }}>
          Rincian Stok per Ukuran ({filteredRows.length} baris)
        </h3>
        {filteredRows.length === 0 ? (
          <div className="empty-state">Belum ada data inventori untuk filter ini.</div>
        ) : (
          <div className="table-wrap" style={{ maxHeight: 460, overflowY: "auto" }}>
            <table className="data-table">
              <thead>
                <tr>
                  {tab === "STORE" && <th>Toko / Grup</th>}
                  <th>Artikel & Nama Barang</th>
                  <th className="c">Warna</th>
                  <th className="c">S</th>
                  <th className="c">M</th>
                  <th className="c">L</th>
                  <th className="c">XL</th>
                  <th className="c">2XL</th>
                  <th className="c">3–5XL</th>
                  <th className="r">In-Tr</th>
                  <th className="r">Total</th>
                  <th className="c">Status</th>
                  {canOpname && <th className="r">Opname</th>}
                </tr>
              </thead>
              <tbody>
                {filteredRows.map((row) => {
                  const extraQty = row.qty3XL + row.qty4XL + row.qty5XL;
                  const rowPhoto = findPhotoForRow(row.articleCode, row.colorCode);
                  return (
                    <tr key={row.rowKey}>
                      {tab === "STORE" && (
                        <td>
                          <strong>{row.storeName}</strong>
                          <div className="faint" style={{ fontSize: 10.5 }}>{row.groupLabel}</div>
                        </td>
                      )}
                      <td>
                        <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
                          <ArticlePhotoThumb
                            src={rowPhoto}
                            alt={row.articleCode}
                            size={34}
                            onClick={
                              rowPhoto
                                ? () =>
                                    setPhotoPreview({
                                      src: rowPhoto,
                                      title: `${row.articleCode} · ${row.colorName}`,
                                      subtitle: `${row.namaBarang} · ${row.categoryName}`,
                                    })
                                : undefined
                            }
                          />
                          <div style={{ minWidth: 0 }}>
                            <strong>{row.articleCode}</strong>
                            <div className="faint" style={{ fontSize: 11 }}>
                              {row.namaBarang} · {row.categoryName}
                            </div>
                          </div>
                        </div>
                      </td>
                      <td className="c">{row.colorName}</td>
                      <td className="c tabular">{row.qtyS || "-"}</td>
                      <td className="c tabular">{row.qtyM || "-"}</td>
                      <td className="c tabular">{row.qtyL || "-"}</td>
                      <td className="c tabular">{row.qtyXL || "-"}</td>
                      <td className="c tabular">{row.qty2XL || "-"}</td>
                      <td className="c tabular" title={`3XL:${row.qty3XL} 4XL:${row.qty4XL} 5XL:${row.qty5XL}`}>
                        {extraQty || "-"}
                      </td>
                      <td className="r tabular" style={{ color: row.inTransitQty > 0 ? "var(--indigo)" : undefined }}>
                        {row.inTransitQty > 0 ? row.inTransitQty : "-"}
                      </td>
                      <td className="r tabular">
                        <strong>{formatNumber(row.totalQty)}</strong>
                      </td>
                      <td className="c">
                        <span
                          className={`badge ${
                            row.status === "Aman"
                              ? "badge-emerald"
                              : row.status === "Menipis"
                              ? "badge-amber"
                              : "badge-red"
                          }`}
                        >
                          {row.status}
                        </span>
                      </td>
                      {canOpname && (
                        <td className="r">
                          <button
                            type="button"
                            className="btn btn-sm"
                            onClick={() => openOpnameForRow(row)}
                          >
                            <ClipboardCheck size={13} />
                          </button>
                        </td>
                      )}
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Opname History */}
      {opnames.length > 0 && (
        <div className="card">
          <h3 style={{ margin: "0 0 10px", fontSize: 15 }}>
            Riwayat Stock Opname & Penyesuaian ({opnames.length})
          </h3>
          <div className="table-wrap" style={{ maxHeight: 280, overflowY: "auto" }}>
            <table className="data-table">
              <thead>
                <tr>
                  <th>Tanggal</th>
                  <th>Lokasi</th>
                  <th>SKU / Size</th>
                  <th className="r">Sistem</th>
                  <th className="r">Fisik</th>
                  <th className="r">Selisih</th>
                  <th>Alasan</th>
                  {role === "OWNER" && <th className="r">Hapus</th>}
                </tr>
              </thead>
              <tbody>
                {opnames.slice(0, 60).map((rec) => (
                  <tr key={rec.id}>
                    <td>{formatDateDisplay(rec.dateKey)}</td>
                    <td>{rec.storeName}</td>
                    <td>
                      <strong>{rec.sku}</strong> {rec.size ? `(${rec.size})` : ""}
                    </td>
                    <td className="r tabular">{rec.systemQty}</td>
                    <td className="r tabular">{rec.actualQty}</td>
                    <td
                      className="r tabular"
                      style={{
                        fontWeight: 700,
                        color: rec.variance === 0 ? undefined : rec.variance > 0 ? "var(--emerald)" : "var(--red)",
                      }}
                    >
                      {rec.variance >= 0 ? `+${rec.variance}` : rec.variance}
                    </td>
                    <td>{rec.reason || "-"}</td>
                    {role === "OWNER" && (
                      <td className="r">
                        <button
                          type="button"
                          className="btn btn-sm btn-soft-danger"
                          onClick={() => handleDeleteOpname(rec)}
                        >
                          <Trash2 size={13} />
                        </button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Opname Modal */}
      {opnameOpen && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 500 }}>
            <div className="modal-header">
              <strong>Input Stock Opname (Selisih Otomatis)</strong>
              <button type="button" className="btn-icon" onClick={() => setOpnameOpen(false)} aria-label="Tutup">
                <X size={16} />
              </button>
            </div>
            <form onSubmit={handleSaveOpname}>
              <div className="modal-body">
                {opMatchedPhotoSrc && (
                  <div className="card-tint" style={{ display: "flex", alignItems: "center", gap: 10, padding: "8px 10px" }}>
                    <ArticlePhotoThumb
                      src={opMatchedPhotoSrc}
                      alt={opSku || "Foto artikel"}
                      size={44}
                      onClick={() =>
                        setPhotoPreview({
                          src: opMatchedPhotoSrc,
                          title: opSku,
                          subtitle: "Foto produk dari Master SKU",
                        })
                      }
                    />
                    <div style={{ minWidth: 0 }}>
                      <strong style={{ fontSize: 12.5 }}>{opSku}</strong>
                      <div className="faint" style={{ fontSize: 11 }}>Klik thumbnail untuk memperbesar foto.</div>
                    </div>
                  </div>
                )}
                <div className="grid-2">
                  <div className="field-group">
                    <label className="field-label">Lokasi</label>
                    <select
                      className="select"
                      value={opLoc}
                      onChange={(e) => setOpLoc(e.target.value as InventoryLocationType)}
                    >
                      <option value="HO">Gudang Pusat (HO)</option>
                      <option value="STORE">Toko / Cabang</option>
                    </select>
                  </div>
                  <div className="field-group">
                    <label className="field-label">Tanggal Opname</label>
                    <input
                      type="date"
                      className="input"
                      value={opDate}
                      onChange={(e) => setOpDate(e.target.value)}
                    />
                  </div>
                </div>
                {opLoc === "STORE" && (
                  <div className="field-group">
                    <label className="field-label">Pilih Toko</label>
                    <select
                      className="select"
                      value={opStoreId}
                      onChange={(e) => setOpStoreId(e.target.value)}
                    >
                      {stores.filter((s) => s.active).map((s) => (
                        <option key={s.id} value={s.id}>{s.name}</option>
                      ))}
                    </select>
                  </div>
                )}
                <div className="sku-size-row">
                  <div className="field-group">
                    <label className="field-label">SKU / Artikel</label>
                    <input
                      type="text"
                      className="input"
                      value={opSku}
                      onChange={(e) => setOpSku(e.target.value.toUpperCase())}
                      placeholder="Contoh: A1BP8006WHT"
                      required
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">Size</label>
                    <select
                      className="select"
                      value={opSize}
                      onChange={(e) => setOpSize(e.target.value as GarmentSize)}
                    >
                      {GARMENT_SIZES.map((sz) => (
                        <option key={sz} value={sz}>{sz}</option>
                      ))}
                    </select>
                  </div>
                </div>
                <div className="grid-3">
                  <div className="field-group">
                    <label className="field-label">Qty Sistem</label>
                    <input
                      type="number"
                      className="input tabular"
                      value={opSysQty}
                      onChange={(e) => setOpSysQty(Number(e.target.value) || 0)}
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">Qty Fisik</label>
                    <input
                      type="number"
                      min={0}
                      className="input tabular"
                      value={opActualQty}
                      onChange={(e) => setOpActualQty(e.target.value)}
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">Selisih</label>
                    <div
                      className="input tabular"
                      style={{
                        display: "flex",
                        alignItems: "center",
                        fontWeight: 800,
                        color:
                          (Number(opActualQty) || 0) - opSysQty === 0
                            ? undefined
                            : (Number(opActualQty) || 0) - opSysQty > 0
                            ? "var(--emerald)"
                            : "var(--red)",
                      }}
                    >
                      {((Number(opActualQty) || 0) - opSysQty) >= 0 ? "+" : ""}
                      {(Number(opActualQty) || 0) - opSysQty}
                    </div>
                  </div>
                </div>
                <div className="field-group">
                  <label className="field-label">Alasan / Catatan Selisih</label>
                  <input
                    type="text"
                    className="input"
                    value={opReason}
                    onChange={(e) => setOpReason(e.target.value)}
                    placeholder="Contoh: Hitung ulang rak / barang cacat / koreksi input"
                  />
                </div>
              </div>
              <div className="modal-footer">
                <button type="button" className="btn" onClick={() => setOpnameOpen(false)}>Batal</button>
                <button type="submit" className="btn btn-primary" disabled={opBusy}>
                  {opBusy ? "Menyimpan..." : "Simpan Opname"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Quick Edit Modal for Auto-Added Article */}
      {quickEditOpen && autoAddedNotice && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 460 }}>
            <div className="modal-header">
              <strong>Edit Cepat · {autoAddedNotice.article.articleCode}</strong>
              <button
                type="button"
                className="btn-icon"
                onClick={() => setQuickEditOpen(false)}
                aria-label="Tutup"
              >
                <X size={16} />
              </button>
            </div>
            <form onSubmit={handleSaveQuickEdit}>
              <div className="modal-body">
                {resolveArticlePhoto(autoAddedNotice.article) && (
                  <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
                    <ArticlePhotoThumb
                      src={resolveArticlePhoto(autoAddedNotice.article)}
                      alt={autoAddedNotice.article.articleCode}
                      size={48}
                    />
                    <span className="muted" style={{ fontSize: 12 }}>Foto produk tersedia di Master SKU.</span>
                  </div>
                )}
                <div className="field-group">
                  <label className="field-label">Nama Barang</label>
                  <input
                    type="text"
                    className="input"
                    value={qeName}
                    onChange={(e) => setQeName(e.target.value)}
                    required
                  />
                </div>
                <div className="grid-2">
                  <div className="field-group">
                    <label className="field-label">Kode Kategori</label>
                    <input
                      type="text"
                      className="input"
                      value={qeCatCode}
                      onChange={(e) => {
                        const up = e.target.value.toUpperCase();
                        setQeCatCode(up);
                        const info = mapSkuCategoryCode(up);
                        if (info.known) setQeCatName(info.name);
                      }}
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">Nama Kategori</label>
                    <input
                      type="text"
                      className="input"
                      value={qeCatName}
                      onChange={(e) => setQeCatName(e.target.value)}
                    />
                  </div>
                </div>
                <div className="grid-2">
                  <div className="field-group">
                    <label className="field-label">Warna</label>
                    <input
                      type="text"
                      className="input"
                      value={qeColorName}
                      onChange={(e) => setQeColorName(e.target.value)}
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">Harga Default (Rp)</label>
                    <input
                      type="number"
                      min={0}
                      className="input tabular"
                      value={qePrice}
                      onChange={(e) => setQePrice(e.target.value)}
                    />
                  </div>
                </div>
              </div>
              <div className="modal-footer">
                <button type="button" className="btn" onClick={() => setQuickEditOpen(false)}>
                  Batal
                </button>
                <button type="submit" className="btn btn-primary" disabled={qeSaving}>
                  {qeSaving ? "Menyimpan..." : "Simpan & Tandai Selesai"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {photoPreview && (
        <div
          className="modal-backdrop"
          onClick={() => setPhotoPreview(null)}
          role="dialog"
          aria-modal="true"
          aria-label={photoPreview.title}
        >
          <div className="modal-card" style={{ maxWidth: 420 }} onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <strong style={{ fontFamily: "monospace" }}>{photoPreview.title}</strong>
              <button
                type="button"
                className="btn-icon"
                onClick={() => setPhotoPreview(null)}
                aria-label="Tutup preview foto"
              >
                <X size={18} />
              </button>
            </div>
            <div className="modal-body" style={{ alignItems: "center", textAlign: "center" }}>
              <div className="article-photo-preview-frame">
                <img src={photoPreview.src} alt={photoPreview.title} />
              </div>
              <div className="muted" style={{ fontSize: 12.5 }}>{photoPreview.subtitle}</div>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn btn-primary" onClick={() => setPhotoPreview(null)}>
                Tutup
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
