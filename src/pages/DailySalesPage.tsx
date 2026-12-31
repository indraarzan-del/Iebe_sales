import { ArrowLeft, Copy, Database, ListPlus, Plus, Receipt, ScanBarcode, Sparkles, Trash2 } from "lucide-react";
import { useEffect, useMemo, useRef, useState } from "react";
import { QuickScanSalesPanel } from "../components/QuickScanSalesPanel";
import type {
  ArticleMaster,
  DailySaleEntry,
  DailySaleItemDraft,
  DiscountScheme,
  EntryStatus,
  ProductCategory,
  StoreOutlet,
  WorkspaceRole,
} from "../types/models";
import {
  GARMENT_SIZES,
  activeDiscountSchemes,
  computeSchemeDiscountAmount,
  computeSchemeEffectivePercent,
  computeSchemeNetAmount,
  productCategoryDefaultBucket,
  productCategoryLabel,
} from "../types/models";
import { deleteDailyEntry, saveDailySalesBatch } from "../services/kasirRepository";
import {
  autoRegisterSkuOrQueue,
  flushPendingSpgQueue,
  loadPendingSpgArticles,
} from "../services/spgArticleQueue";
import {
  formatDateDisplay,
  formatNumber,
  formatRupiah,
  parseLongInput,
  todayDateKey,
} from "../utils/formatters";
import { parseSkuCode, resolveSkuScan } from "../utils/skuParser";

interface DailySalesPageProps {
  ownerUid: string;
  role: WorkspaceRole;
  isSpgMode?: boolean;
  hideSpgQuickInput?: boolean;
  defaultSpgName?: string;
  stores: StoreOutlet[];
  dailySales: DailySaleEntry[];
  discountSchemes: DiscountScheme[];
  articles?: ArticleMaster[];
  preselectedStoreId?: string | null;
  onBackToHome?: () => void;
  onNotify: (msg: string, kind?: "success" | "error") => void;
}

function makeSaleDraft(defaultScheme: DiscountScheme): DailySaleItemDraft {
  return {
    id: `${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
    category: "COUNTER",
    bucket: "REGULAR",
    scheme: defaultScheme,
    qtyText: "",
    priceText: "",
    sku: "",
    articleCode: "",
    colorName: "",
    size: "",
  };
}

function isSaleDraftFilled(item: DailySaleItemDraft): boolean {
  const q = parseLongInput(item.qtyText, 10_000_000);
  const p = parseLongInput(item.priceText, 100_000_000_000);
  const hasSku = Boolean((item.sku || "").trim() || (item.articleCode || "").trim());
  const hasAttrs = Boolean((item.colorName || "").trim() || (item.size || "").trim());
  return q > 0 || p > 0 || hasSku || hasAttrs;
}

export function DailySalesPage({
  ownerUid,
  role,
  isSpgMode,
  hideSpgQuickInput,
  defaultSpgName = "",
  stores,
  dailySales,
  discountSchemes,
  articles = [],
  preselectedStoreId,
  onBackToHome,
  onNotify,
}: DailySalesPageProps) {
  const spgMode = Boolean(isSpgMode ?? role === "SPG");
  const hideQuickScan = Boolean(hideSpgQuickInput || spgMode);
  const canWriteMaster = role === "OWNER" || role === "SPV" || role === "GUDANG";
  const [pendingQueueCount, setPendingQueueCount] = useState(
    () => loadPendingSpgArticles(ownerUid).length
  );
  const [syncingQueue, setSyncingQueue] = useState(false);
  const activeStores = useMemo(
    () =>
      stores
        .filter((s) => s.active && s.id !== "HO" && s.id !== "GUDANG_HO")
        .sort((a, b) => a.name.toLowerCase().localeCompare(b.name.toLowerCase())),
    [stores]
  );

  const availableSchemes = useMemo(
    () => activeDiscountSchemes(discountSchemes, ownerUid),
    [discountSchemes, ownerUid]
  );

  const defaultZeroScheme = useMemo(
    () =>
      availableSchemes.find((s) => s.firstPct === 0 && s.secondPct === 0) ??
      availableSchemes[0],
    [availableSchemes]
  );

  const [entryMode, setEntryMode] = useState<"QUICK_SCAN" | "MANUAL">(
    hideQuickScan ? "MANUAL" : "QUICK_SCAN"
  );
  useEffect(() => {
    if (hideQuickScan && entryMode !== "MANUAL") {
      setEntryMode("MANUAL");
    }
  }, [hideQuickScan, entryMode]);

  const [selectedStoreId, setSelectedStoreId] = useState(
    preselectedStoreId || activeStores[0]?.id || ""
  );
  useEffect(() => {
    if (preselectedStoreId && activeStores.some((s) => s.id === preselectedStoreId)) {
      setSelectedStoreId(preselectedStoreId);
    } else if (!activeStores.some((s) => s.id === selectedStoreId)) {
      setSelectedStoreId(activeStores[0]?.id || "");
    }
  }, [preselectedStoreId, activeStores, selectedStoreId]);

  const selectedStore = useMemo(
    () => activeStores.find((s) => s.id === selectedStoreId) ?? null,
    [activeStores, selectedStoreId]
  );

  const [dateKey, setDateKey] = useState(todayDateKey());
  const [spgName, setSpgName] = useState(
    selectedStore?.spgName || (spgMode ? defaultSpgName : "")
  );
  useEffect(() => {
    if (selectedStore) {
      setSpgName(selectedStore.spgName || (spgMode ? defaultSpgName : ""));
    } else if (spgMode && defaultSpgName) {
      setSpgName((prev) => prev || defaultSpgName);
    }
  }, [selectedStore, spgMode, defaultSpgName]);

  const [status, setStatus] = useState<EntryStatus>("ACTUAL");
  const [note, setNote] = useState("");
  const [items, setItems] = useState<DailySaleItemDraft[]>(() => [
    makeSaleDraft(defaultZeroScheme),
  ]);
  const [saving, setSaving] = useState(false);

  const seqCounterRef = useRef(0);
  const filledOrderRef = useRef<Record<string, number>>({});
  const skuInputRefs = useRef<Record<string, HTMLInputElement | null>>({});
  const qtyInputRefs = useRef<Record<string, HTMLInputElement | null>>({});
  const lastPointerDownRowIdRef = useRef<string | null>(null);
  const pendingFocusRef = useRef<{ rowId: string; field: "sku" | "qty" } | null>(null);

  const reorderSaleRows = (
    rows: DailySaleItemDraft[],
    ensureEmptyTop: boolean
  ): DailySaleItemDraft[] => {
    for (const r of rows) {
      if (isSaleDraftFilled(r)) {
        if (!filledOrderRef.current[r.id]) {
          seqCounterRef.current += 1;
          filledOrderRef.current[r.id] = seqCounterRef.current;
        }
      } else {
        delete filledOrderRef.current[r.id];
      }
    }
    const emptyRows = rows.filter((r) => !isSaleDraftFilled(r));
    const filledRows = rows
      .filter((r) => isSaleDraftFilled(r))
      .sort(
        (a, b) =>
          (filledOrderRef.current[a.id] ?? 0) - (filledOrderRef.current[b.id] ?? 0)
      );
    const activeEmpty =
      emptyRows[0] ?? (ensureEmptyTop ? makeSaleDraft(defaultZeroScheme) : null);
    return activeEmpty ? [activeEmpty, ...filledRows] : filledRows;
  };

  useEffect(() => {
    if (!spgMode && entryMode === "MANUAL" && items[0] && !isSaleDraftFilled(items[0])) {
      pendingFocusRef.current = { rowId: items[0].id, field: "sku" };
    }
    // Only run on mode entry / mount so we don't steal focus while editing
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [spgMode, entryMode]);

  useEffect(() => {
    const req = pendingFocusRef.current;
    if (!req) return;
    pendingFocusRef.current = null;
    const target =
      req.field === "sku" && !spgMode
        ? skuInputRefs.current[req.rowId]
        : qtyInputRefs.current[req.rowId] ?? skuInputRefs.current[req.rowId];
    if (target) {
      requestAnimationFrame(() => {
        target.focus();
      });
    }
  }, [items, spgMode]);

  const totals = useMemo(() => {
    let qty = 0;
    let gross = 0;
    let net = 0;
    for (const it of items) {
      const q = parseLongInput(it.qtyText, 10_000_000);
      const p = parseLongInput(it.priceText, 100_000_000_000);
      const sub = q * p;
      qty += q;
      gross += sub;
      net += computeSchemeNetAmount(sub, it.scheme.firstPct, it.scheme.secondPct);
    }
    return { qty, gross, discount: Math.max(0, gross - net), net };
  }, [items]);

  const allowedStoreIds = useMemo(
    () => new Set(activeStores.map((s) => s.id)),
    [activeStores]
  );

  const todaysEntries = useMemo(
    () =>
      dailySales
        .filter((e) => {
          if (e.dateKey !== dateKey) return false;
          if (spgMode && !allowedStoreIds.has(e.storeId)) return false;
          if (selectedStoreId && e.storeId !== selectedStoreId) return false;
          return true;
        })
        .slice(0, 60),
    [dailySales, dateKey, selectedStoreId, spgMode, allowedStoreIds]
  );

  const updateRow = (id: string, patch: Partial<DailySaleItemDraft>) => {
    setItems((prev) => prev.map((r) => (r.id === id ? { ...r, ...patch } : r)));
  };

  const handleAddEmptyRow = () => {
    setItems((prev) => {
      const next = reorderSaleRows(prev, true);
      if (next[0]) {
        pendingFocusRef.current = {
          rowId: next[0].id,
          field: spgMode ? "qty" : "sku",
        };
      }
      return next;
    });
  };

  const handleCommitRow = (rowId: string, spawnNextEmpty = false) => {
    setItems((prev) => {
      const next = reorderSaleRows(prev, spawnNextEmpty);
      if (spawnNextEmpty && next[0] && next[0].id !== rowId) {
        pendingFocusRef.current = {
          rowId: next[0].id,
          field: spgMode ? "qty" : "sku",
        };
      }
      return next;
    });
  };

  const handleQuickSave = async (
    draft: DailySaleItemDraft,
    itemNote?: string
  ): Promise<boolean> => {
    if (!selectedStore) {
      onNotify("Pilih toko terlebih dahulu.", "error");
      return false;
    }
    setSaving(true);
    try {
      await saveDailySalesBatch(ownerUid, {
        channel: selectedStore.channel,
        storeId: selectedStore.id,
        storeName: selectedStore.name,
        spgName: spgName.trim(),
        dateKey,
        items: [draft],
        status,
        note: [itemNote, note].filter((x) => Boolean(x && x.trim())).join(" · "),
      });

      let extraNote = "";
      const registerCandidate = (draft.articleCode || "").trim();
      if (registerCandidate) {
        const res = await autoRegisterSkuOrQueue({
          ownerUid,
          isOwner: role === "OWNER",
          canWriteMaster,
          rawSku: draft.sku?.trim() || registerCandidate,
          fallbackColorName: draft.colorName,
          fallbackSize: draft.size,
          price: parseLongInput(draft.priceText, 100_000_000_000),
          existingArticles: articles,
        });
        setPendingQueueCount(loadPendingSpgArticles(ownerUid).length);
        if (res === "SAVED_CLOUD" || res === "SAVED_LOCAL") {
          extraNote = " · SKU baru didaftarkan";
        } else if (res === "QUEUED_FOR_ADMIN") {
          extraNote = " · SKU masuk antrean verifikasi";
        }
      }

      const qtyVal = parseLongInput(draft.qtyText, 10_000_000);
      const subVal = qtyVal * parseLongInput(draft.priceText, 100_000_000_000);
      const netVal = computeSchemeNetAmount(
        subVal,
        draft.scheme.firstPct,
        draft.scheme.secondPct
      );
      onNotify(
        `Tersimpan: ${draft.articleCode || draft.sku} (${formatNumber(qtyVal)} pcs · ${formatRupiah(netVal)})${extraNote}.`,
        "success"
      );
      return true;
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menyimpan penjualan.", "error");
      return false;
    } finally {
      setSaving(false);
    }
  };

  const handleSaleSkuChange = (id: string, rawInput: string) => {
    const resolved = resolveSkuScan(rawInput, articles);
    const matched = resolved.matchedArticle;
    setItems((prev) =>
      prev.map((row) => {
        if (row.id !== id) return row;
        const nextPrice =
          matched && matched.hargaDefault > 0 && (role === "SPG" || !row.priceText.trim())
            ? String(matched.hargaDefault)
            : row.priceText;
        const resolvedStrongSku = Boolean(
          matched ||
            (resolved.resolvedArticleCode &&
              rawInput.trim().length >= 5 &&
              !resolved.isUnmappedNumeric)
        );
        const nextQty =
          resolvedStrongSku && !row.qtyText.trim() ? "1" : row.qtyText;
        return {
          ...row,
          sku: rawInput,
          rawBarcode: resolved.rawBarcode,
          articleCode: resolved.resolvedArticleCode,
          colorName: resolved.resolvedColorName || row.colorName || "",
          size: resolved.resolvedSize || row.size || "",
          priceText: nextPrice,
          qtyText: nextQty,
        };
      })
    );
  };

  const handleSkuEnter = (id: string) => {
    setItems((prev) => {
      const updated = prev.map((row) => {
        if (row.id !== id) return row;
        const hasSku = Boolean((row.sku || "").trim() || (row.articleCode || "").trim());
        if (!hasSku) return row;
        return {
          ...row,
          qtyText: row.qtyText.trim() ? row.qtyText : "1",
        };
      });
      const target = updated.find((r) => r.id === id);
      if (!target || !isSaleDraftFilled(target)) return updated;
      const next = reorderSaleRows(updated, true);
      if (next[0] && next[0].id !== id) {
        pendingFocusRef.current = { rowId: next[0].id, field: "sku" };
      }
      return next;
    });
  };

  const handleSyncPendingQueue = async () => {
    setSyncingQueue(true);
    try {
      const res = await flushPendingSpgQueue(ownerUid, role === "OWNER");
      setPendingQueueCount(res.remaining);
      onNotify(
        res.synced > 0
          ? `${res.synced} SKU antrean SPG disinkronkan ke Master SKU.`
          : "Tidak ada SKU yang berhasil disinkronkan (cek rules / koneksi).",
        res.synced > 0 ? "success" : "error"
      );
    } finally {
      setSyncingQueue(false);
    }
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedStore) {
      onNotify("Pilih toko terlebih dahulu.", "error");
      return;
    }
    const filledRows = items.filter(isSaleDraftFilled);
    const valid = filledRows.filter((i) => parseLongInput(i.qtyText, 10_000_000) > 0);
    if (filledRows.length === 0 || valid.length === 0) {
      onNotify("Isi minimal 1 item penjualan dengan Qty >= 1.", "error");
      return;
    }
    if (valid.length < filledRows.length) {
      onNotify("Lengkapi Qty (>= 1) pada setiap baris yang terisi.", "error");
      return;
    }
    if (spgMode) {
      const missingPrice = valid.some(
        (i) => parseLongInput(i.priceText, 100_000_000_000) <= 0
      );
      if (missingPrice) {
        onNotify("Isi Kategori, Qty (>= 1), dan Harga (> 0) pada setiap baris item.", "error");
        return;
      }
    }
    const resolvedSpgName = (
      spgName.trim() ||
      (spgMode ? defaultSpgName || selectedStore.spgName || "" : "")
    ).trim();
    const sanitizedItems = spgMode
      ? valid.map((it) => ({
          ...it,
          sku: "",
          rawBarcode: "",
          articleCode: "",
          colorName: "",
          size: "",
        }))
      : valid;

    setSaving(true);
    try {
      await saveDailySalesBatch(ownerUid, {
        channel: selectedStore.channel,
        storeId: selectedStore.id,
        storeName: selectedStore.name,
        spgName: resolvedSpgName,
        dateKey,
        items: sanitizedItems,
        status,
        note,
      });

      let queued = 0;
      let registered = 0;
      if (!spgMode) {
        for (const it of valid) {
          if (!it.sku?.trim()) continue;
          const res = await autoRegisterSkuOrQueue({
            ownerUid,
            isOwner: role === "OWNER",
            canWriteMaster,
            rawSku: it.sku,
            fallbackColorName: it.colorName,
            fallbackSize: it.size,
            price: parseLongInput(it.priceText, 100_000_000_000),
            existingArticles: articles,
          });
          if (res === "QUEUED_FOR_ADMIN") queued += 1;
          else if (res === "SAVED_CLOUD" || res === "SAVED_LOCAL") registered += 1;
        }
        setPendingQueueCount(loadPendingSpgArticles(ownerUid).length);
      }

      const fresh = makeSaleDraft(defaultZeroScheme);
      filledOrderRef.current = {};
      setItems([fresh]);
      if (!spgMode) {
        pendingFocusRef.current = { rowId: fresh.id, field: "sku" };
      }
      setNote("");
      const extraNote =
        registered > 0
          ? ` · ${registered} SKU baru didaftarkan`
          : queued > 0
          ? ` · ${queued} SKU masuk antrean verifikasi`
          : "";
      onNotify(
        `Penjualan ${selectedStore.name} (${formatNumber(totals.qty)} pcs) tersimpan${extraNote}.`,
        "success"
      );
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menyimpan penjualan.", "error");
    } finally {
      setSaving(false);
    }
  };

  const handleCopyWaRecap = async () => {
    if (!selectedStore) return;
    const sumQty = todaysEntries.reduce((a, b) => a + b.qty, 0);
    const sumRev = todaysEntries.reduce((a, b) => a + b.revenue, 0);
    const lines = [
      `*Laporan Penjualan Harian · ${selectedStore.name}*`,
      `Tanggal: ${formatDateDisplay(dateKey)}`,
      `SPG: ${spgName || selectedStore.spgName || "-"}`,
      `------------------------`,
      ...todaysEntries.map(
        (e, i) =>
          `${i + 1}. ${e.productCategory} (${e.discountLabel || "Normal"}): ${e.qty} pcs = ${formatRupiah(
            e.revenue
          )}`
      ),
      `------------------------`,
      `Total Qty: ${formatNumber(sumQty)} pcs`,
      `Total Omzet: ${formatRupiah(sumRev)}`,
    ];
    try {
      await navigator.clipboard.writeText(lines.join("\n"));
      onNotify("Rekap WhatsApp disalin ke clipboard.", "success");
    } catch {
      onNotify("Tidak dapat menyalin clipboard di browser ini.", "error");
    }
  };

  const handleDeleteEntry = async (entry: DailySaleEntry) => {
    if (!window.confirm(`Hapus catatan ${entry.qty} pcs (${formatRupiah(entry.revenue)})?`)) return;
    try {
      await deleteDailyEntry(ownerUid, entry.id);
      onNotify("Catatan penjualan dihapus.", "success");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menghapus catatan.", "error");
    }
  };

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      <form className="card" onSubmit={handleSave} style={{ display: "flex", flexDirection: "column", gap: 14 }}>
        <div className="row-between" style={{ gap: 8, flexWrap: "wrap" }}>
          <div className="row-gap">
            <Receipt size={19} color="var(--emerald)" />
            <h2 style={{ margin: 0, fontSize: 18 }}>
              {spgMode ? "Input Manual Penjualan" : "Input Penjualan Harian"}
            </h2>
          </div>
          {hideQuickScan ? (
            onBackToHome && (
              <button
                type="button"
                className="btn btn-sm"
                onClick={onBackToHome}
              >
                <ArrowLeft size={14} />
                Kembali ke Beranda
              </button>
            )
          ) : (
            <div className="chip-row" style={{ gap: 6 }}>
              <button
                type="button"
                className={`chip-btn ${entryMode === "QUICK_SCAN" ? "active" : ""}`}
                style={{ minHeight: 34, padding: "5px 11px" }}
                onClick={() => setEntryMode("QUICK_SCAN")}
              >
                <ScanBarcode size={13} />
                Scan Cepat
              </button>
              <button
                type="button"
                className={`chip-btn ${entryMode === "MANUAL" ? "active" : ""}`}
                style={{ minHeight: 34, padding: "5px 11px" }}
                onClick={() => setEntryMode("MANUAL")}
              >
                <ListPlus size={13} />
                Manual / Multi
              </button>
            </div>
          )}
        </div>

        {!spgMode && pendingQueueCount > 0 && (
          <div className="banner banner-amber" style={{ fontSize: 12 }}>
            <div>
              <strong>{pendingQueueCount} SKU baru dari SPG menunggu sinkronisasi ke Master SKU.</strong>
              <div className="muted">
                {canWriteMaster
                  ? "Klik tombol di samping untuk menyimpan ke Database Artikel."
                  : "Tersimpan aman di antrean lokal hingga Owner/SPV/Gudang menyinkronkan."}
              </div>
            </div>
            {canWriteMaster && (
              <button
                type="button"
                className="btn btn-sm btn-primary"
                disabled={syncingQueue}
                onClick={handleSyncPendingQueue}
              >
                <Database size={13} />
                {syncingQueue ? "Menyinkronkan..." : "Sinkronkan Antrean"}
              </button>
            )}
          </div>
        )}

        {spgMode && activeStores.length === 0 && (
          <div className="banner banner-amber" style={{ fontSize: 12.5 }}>
            Belum ada toko yang ditugaskan untuk akun SPG ini. Hubungi Owner/Admin untuk penugasan toko.
          </div>
        )}

        {/* Header Transaksi (diisi sekali untuk seluruh baris item) */}
        <div className="grid-3">
          <div className="field-group">
            <label className="field-label">Toko / Cabang</label>
            <select
              className="select"
              value={selectedStoreId}
              onChange={(e) => setSelectedStoreId(e.target.value)}
            >
              {activeStores.length === 0 ? (
                <option value="">Belum ada toko ditugaskan</option>
              ) : (
                activeStores.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name} ({s.channel})
                  </option>
                ))
              )}
            </select>
          </div>
          <div className="field-group">
            <label className="field-label">Tanggal Penjualan</label>
            <input
              type="date"
              className="input"
              value={dateKey}
              onChange={(e) => setDateKey(e.target.value)}
            />
          </div>
          <div className="field-group">
            <label className="field-label">Nama SPG</label>
            <input
              type="text"
              className="input"
              value={spgName}
              onChange={(e) => setSpgName(e.target.value)}
              placeholder={defaultSpgName || "Nama SPG bertugas"}
            />
          </div>
        </div>

        {!hideQuickScan && entryMode === "QUICK_SCAN" ? (
          <QuickScanSalesPanel
            role={role}
            articles={articles}
            availableSchemes={availableSchemes}
            defaultScheme={defaultZeroScheme}
            saving={saving}
            onQuickSave={handleQuickSave}
            onNotify={onNotify}
          />
        ) : (
        <>
        {/* Item rows */}
        <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
          <div className="row-between">
            <strong style={{ fontSize: 13.5 }}>
              Item Terjual ({items.filter(isSaleDraftFilled).length} terisi)
            </strong>
            <button
              type="button"
              className="btn btn-sm btn-soft-emerald"
              onClick={handleAddEmptyRow}
            >
              <Plus size={14} />
              Tambah Baris
            </button>
          </div>

          {(() => {
            const filledCount = items.filter(isSaleDraftFilled).length;
            let filledSeqIdx = 0;
            return items.map((item) => {
              const rowIsFilled = isSaleDraftFilled(item);
              const requireRowFields = spgMode && (rowIsFilled || filledCount === 0);
              const currentFilledNumber = rowIsFilled ? ++filledSeqIdx : 0;
              const q = parseLongInput(item.qtyText, 10_000_000);
              const p = parseLongInput(item.priceText, 100_000_000_000);
              const sub = q * p;
              const net = computeSchemeNetAmount(sub, item.scheme.firstPct, item.scheme.secondPct);
              const disc = computeSchemeDiscountAmount(sub, item.scheme.firstPct, item.scheme.secondPct);
              const eff = computeSchemeEffectivePercent(item.scheme.firstPct, item.scheme.secondPct);

              return (
                <div
                  key={item.id}
                  className="sku-item-card"
                  onPointerDownCapture={() => {
                    const rowId = item.id;
                    lastPointerDownRowIdRef.current = rowId;
                    window.setTimeout(() => {
                      if (lastPointerDownRowIdRef.current === rowId) {
                        lastPointerDownRowIdRef.current = null;
                      }
                    }, 150);
                  }}
                  onBlurCapture={(e) => {
                    const related = e.relatedTarget as Node | null;
                    if (related && e.currentTarget.contains(related)) return;
                    const cardEl = e.currentTarget;
                    const rowId = item.id;
                    requestAnimationFrame(() => {
                      const active = document.activeElement;
                      if (active && cardEl.contains(active)) return;
                      if (lastPointerDownRowIdRef.current === rowId) {
                        lastPointerDownRowIdRef.current = null;
                        return;
                      }
                      lastPointerDownRowIdRef.current = null;
                      handleCommitRow(rowId, false);
                    });
                  }}
                >
                  <div className="row-between">
                    <div className="row-gap" style={{ gap: 6 }}>
                      {rowIsFilled ? (
                        <span className="badge badge-neutral">Item #{currentFilledNumber}</span>
                      ) : (
                        <span className="badge badge-indigo">Baris Baru (Kosong)</span>
                      )}
                    </div>
                    <div className="row-gap">
                      <span className="tabular" style={{ fontWeight: 700, color: "var(--emerald)" }}>
                        Netto: {formatRupiah(net)}
                        {disc > 0 ? ` (Hemat ${eff.toFixed(0)}%)` : ""}
                      </span>
                      {items.length > 1 && (
                        <button
                          type="button"
                          className="btn btn-sm btn-soft-danger"
                          onClick={() =>
                            setItems((prev) => {
                              delete filledOrderRef.current[item.id];
                              const remaining = prev.filter((x) => x.id !== item.id);
                              return remaining.length > 0
                                ? remaining
                                : [makeSaleDraft(defaultZeroScheme)];
                            })
                          }
                        >
                          <Trash2 size={13} />
                        </button>
                      )}
                    </div>
                  </div>

                  <div className="grid-3">
                    <div className="field-group">
                      <label className="field-label">Kategori</label>
                      <select
                        className="select"
                        value={item.category}
                        required={requireRowFields}
                        onChange={(e) => {
                          const cat = e.target.value as ProductCategory;
                          updateRow(item.id, {
                            category: cat,
                            bucket: productCategoryDefaultBucket(cat),
                          });
                        }}
                      >
                        {(["SP", "H1", "COUNTER", "NEW_PRODUCT"] as ProductCategory[]).map((c) => (
                          <option key={c} value={c}>
                            {productCategoryLabel(c)}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div className="field-group">
                      <label className="field-label">Quantity (Qty)</label>
                      <input
                        ref={(el) => {
                          if (el) qtyInputRefs.current[item.id] = el;
                          else delete qtyInputRefs.current[item.id];
                        }}
                        type="number"
                        min={1}
                        required={requireRowFields}
                        className="input tabular"
                        value={item.qtyText}
                        onChange={(e) => updateRow(item.id, { qtyText: e.target.value })}
                        placeholder="1"
                      />
                    </div>

                    <div className="field-group">
                      <label className="field-label">
                        {spgMode ? "Harga (Rp)" : "Harga Bandrol Satuan (Rp)"}
                      </label>
                      {(() => {
                        const rowResolved =
                          !spgMode && item.sku?.trim()
                            ? resolveSkuScan(item.sku, articles)
                            : null;
                        const rowMatch = rowResolved?.matchedArticle ?? null;
                        const lockedRowPrice = Boolean(
                          !spgMode && role === "SPG" && rowMatch && rowMatch.hargaDefault > 0
                        );
                        return (
                          <input
                            type="number"
                            min={spgMode ? 1 : 0}
                            required={requireRowFields}
                            readOnly={lockedRowPrice}
                            className="input tabular"
                            style={
                              lockedRowPrice
                                ? { background: "var(--bg-subtle)", cursor: "not-allowed" }
                                : undefined
                            }
                            value={item.priceText}
                            onChange={(e) => {
                              if (!lockedRowPrice) updateRow(item.id, { priceText: e.target.value });
                            }}
                            placeholder="Misal: 199000"
                          />
                        );
                      })()}
                    </div>
                  </div>

                  {/* Optional SKU / Artikel, Warna, Size (hidden in SPG mode) */}
                  {!spgMode && (
                    <>
                      <div className="grid-3">
                        <div className="field-group">
                          <label className="field-label">SKU / Artikel (Opsional)</label>
                          <input
                            ref={(el) => {
                              if (el) skuInputRefs.current[item.id] = el;
                              else delete skuInputRefs.current[item.id];
                            }}
                            type="text"
                            className="input"
                            value={item.sku ?? ""}
                            onChange={(e) => handleSaleSkuChange(item.id, e.target.value)}
                            onKeyDown={(e) => {
                              if (e.key === "Enter") {
                                e.preventDefault();
                                handleSkuEnter(item.id);
                              }
                            }}
                            placeholder="Misal: A1BP8006WHTM"
                          />
                        </div>
                      <div className="field-group">
                        <label className="field-label">Warna (Opsional)</label>
                        <input
                          type="text"
                          className="input"
                          value={item.colorName ?? ""}
                          onChange={(e) => updateRow(item.id, { colorName: e.target.value })}
                          placeholder="Otomatis dari SKU"
                        />
                      </div>
                      <div className="field-group">
                        <label className="field-label">Size (Opsional)</label>
                        <select
                          className="select"
                          value={item.size ?? ""}
                          onChange={(e) => updateRow(item.id, { size: e.target.value })}
                        >
                          <option value="">- Kosong -</option>
                          {GARMENT_SIZES.map((sz) => (
                            <option key={sz} value={sz}>
                              {sz}
                            </option>
                          ))}
                        </select>
                      </div>
                    </div>
                    {item.sku && item.sku.trim().length >= 3 && (() => {
                      const res = resolveSkuScan(item.sku, articles);
                      const m = res.matchedArticle;
                      return (
                        <div className="row-gap" style={{ fontSize: 11.5, gap: 6, flexWrap: "wrap" }}>
                          <span
                            className={`badge ${
                              res.isUnmappedNumeric
                                ? "badge-amber"
                                : m
                                ? "badge-emerald"
                                : "badge-indigo"
                            }`}
                          >
                            <Sparkles size={11} />
                            {res.matchSource === "EXACT_BARCODE"
                              ? "Exact Barcode"
                              : m
                              ? "Ditemukan di Master SKU"
                              : res.isUnmappedNumeric
                              ? "Barcode Angka (Belum Terpetakan)"
                              : "Auto-Parse"}
                          </span>
                          {res.resolvedCategoryName && (
                            <span className="badge badge-emerald">
                              {res.resolvedCategoryName}
                            </span>
                          )}
                          <span className="muted" style={{ fontFamily: "monospace" }}>
                            Raw: {res.rawBarcode} {"->"} SKU: {res.resolvedArticleCode || "Belum terpetakan"}
                            {res.resolvedColorName ? ` · ${res.resolvedColorName}` : ""}
                            {res.resolvedSize ? ` · ${res.resolvedSize}` : ""}
                          </span>
                        </div>
                      );
                    })()}
                  </>
                )}

                <div className="field-group">
                  <label className="field-label">Skema Diskon</label>
                  <div className="chip-row">
                    {availableSchemes.map((sch) => (
                      <button
                        key={sch.id}
                        type="button"
                        className={`chip-btn ${item.scheme.id === sch.id ? "active" : ""}`}
                        onClick={() => updateRow(item.id, { scheme: sch })}
                      >
                        {sch.label}
                      </button>
                    ))}
                  </div>
                </div>
              </div>
              );
            });
          })()}
        </div>

        <div className="grid-2">
          <div className="field-group">
            <label className="field-label">Status Data</label>
            <div className="chip-row">
              {(["ACTUAL", "PRJ"] as EntryStatus[]).map((st) => (
                <button
                  key={st}
                  type="button"
                  className={`chip-btn ${status === st ? "active-indigo" : ""}`}
                  onClick={() => setStatus(st)}
                >
                  {st === "ACTUAL" ? "ACTUAL (Realisasi)" : "PRJ (Proyeksi)"}
                </button>
              ))}
            </div>
          </div>
          <div className="field-group">
            <label className="field-label">Catatan (Opsional)</label>
            <input
              type="text"
              className="input"
              value={note}
              onChange={(e) => setNote(e.target.value)}
              placeholder="Event promo / keterangan..."
            />
          </div>
        </div>

        <div className="card-tint row-between">
          <div>
            <div className="muted" style={{ fontSize: 12 }}>
              Total Qty: <strong>{formatNumber(totals.qty)} pcs</strong> · Potongan:{" "}
              {formatRupiah(totals.discount)}
            </div>
            <div className="tabular" style={{ fontSize: 20, fontWeight: 800, color: "var(--emerald)" }}>
              Omzet Netto: {formatRupiah(totals.net)}
            </div>
          </div>
          <button type="submit" className="btn btn-primary" disabled={saving}>
            {saving ? "Menyimpan..." : "Simpan Penjualan"}
          </button>
        </div>
        </>
        )}
      </form>

      {/* Daily log for selected date */}
      <section className="card" style={{ display: "flex", flexDirection: "column", gap: 10 }}>
        <div className="row-between">
          <strong>
            Riwayat Penjualan {formatDateDisplay(dateKey)} ({todaysEntries.length} catatan)
          </strong>
          {todaysEntries.length > 0 && (
            <button type="button" className="btn btn-sm" onClick={handleCopyWaRecap}>
              <Copy size={14} />
              Salin Rekap WA
            </button>
          )}
        </div>
        {todaysEntries.length === 0 ? (
          <div className="empty-state">Belum ada transaksi tercatat pada tanggal ini.</div>
        ) : (
          <>
            {/* Mobile compact history list (<= 768px) */}
            <div className="spg-mobile-list" aria-label="Ringkasan riwayat penjualan">
              {todaysEntries.map((entry) => {
                const noteText = entry.note
                  ? (() => {
                      const firstToken = entry.note.split(/[\s·]+/)[0] || "";
                      const parsed = firstToken.length >= 5 ? parseSkuCode(firstToken) : null;
                      return parsed && parsed.isKnownCategory
                        ? `${entry.note.slice(0, 32)} · ${parsed.categoryName}`
                        : entry.note.slice(0, 40);
                    })()
                  : "";
                return (
                  <div key={entry.id} className="spg-history-card">
                    <div className="spg-history-main">
                      <div className="spg-history-title">
                        <strong>{entry.storeName}</strong>
                        <span className="badge badge-neutral" style={{ fontSize: 9.5, padding: "1px 6px" }}>
                          {entry.status}
                        </span>
                      </div>
                      <div className="spg-history-sub">
                        {entry.productCategory}
                        {entry.discountLabel ? ` · ${entry.discountLabel}` : ""}
                        {entry.spgName ? ` · ${entry.spgName}` : ""}
                      </div>
                      {noteText && (
                        <div className="spg-history-note">{noteText}</div>
                      )}
                    </div>
                    <div className="spg-history-right">
                      <div className="tabular spg-history-net">
                        {formatRupiah(entry.revenue)}
                      </div>
                      <div className="spg-history-qty-row">
                        <span className="faint tabular">{formatNumber(entry.qty)} pcs</span>
                        {(role === "OWNER" || role === "SPV" || role === "SPG") && (
                          <button
                            type="button"
                            className="btn btn-sm btn-soft-danger spg-history-del"
                            onClick={() => handleDeleteEntry(entry)}
                            aria-label="Hapus Catatan"
                            title="Hapus Catatan"
                          >
                            <Trash2 size={12} />
                          </button>
                        )}
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>

            {/* Desktop / wider controlled-scroll table with sticky headers */}
            <div className="table-wrap spg-desktop-table" style={{ maxHeight: 460, overflowY: "auto" }}>
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Toko / SPG</th>
                    <th>Kategori</th>
                    <th>Diskon</th>
                    <th className="r">Qty</th>
                    <th className="r">Omzet</th>
                    <th className="r">Aksi</th>
                  </tr>
                </thead>
                <tbody>
                  {todaysEntries.map((entry) => (
                    <tr key={entry.id}>
                      <td>
                        <strong>{entry.storeName}</strong>
                        <div className="faint" style={{ fontSize: 11 }}>
                          {entry.spgName || "-"} · {entry.status}
                        </div>
                      </td>
                      <td>
                        <div>{entry.productCategory}</div>
                        {entry.note && (() => {
                          const firstToken = entry.note.split(/[\s·]+/)[0] || "";
                          const parsed = firstToken.length >= 5 ? parseSkuCode(firstToken) : null;
                          const label =
                            parsed && parsed.isKnownCategory
                              ? `${entry.note.slice(0, 32)} · ${parsed.categoryName}`
                              : entry.note.slice(0, 40);
                          return (
                            <div className="faint" style={{ fontSize: 11 }}>
                              {label}
                            </div>
                          );
                        })()}
                      </td>
                      <td>{entry.discountLabel || "Normal"}</td>
                      <td className="r tabular">{formatNumber(entry.qty)}</td>
                      <td className="r tabular" style={{ fontWeight: 700, color: "var(--emerald)" }}>
                        {formatRupiah(entry.revenue)}
                      </td>
                      <td className="r">
                        {(role === "OWNER" || role === "SPV" || role === "SPG") && (
                          <button
                            type="button"
                            className="btn btn-sm btn-soft-danger"
                            onClick={() => handleDeleteEntry(entry)}
                            title="Hapus Catatan"
                          >
                            <Trash2 size={13} />
                          </button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}
      </section>
    </div>
  );
}
