import { Copy, Database, Plus, Receipt, Sparkles, Trash2 } from "lucide-react";
import { useEffect, useMemo, useState } from "react";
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
import { findArticleForSku, parseSkuCode } from "../utils/skuParser";

interface DailySalesPageProps {
  ownerUid: string;
  role: WorkspaceRole;
  stores: StoreOutlet[];
  dailySales: DailySaleEntry[];
  discountSchemes: DiscountScheme[];
  articles?: ArticleMaster[];
  preselectedStoreId?: string | null;
  onNotify: (msg: string, kind?: "success" | "error") => void;
}

function makeSaleDraft(defaultScheme: DiscountScheme): DailySaleItemDraft {
  return {
    id: `${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
    category: "COUNTER",
    bucket: "REGULAR",
    scheme: defaultScheme,
    qtyText: "1",
    priceText: "",
    sku: "",
    articleCode: "",
    colorName: "",
    size: "",
  };
}

export function DailySalesPage({
  ownerUid,
  role,
  stores,
  dailySales,
  discountSchemes,
  articles = [],
  preselectedStoreId,
  onNotify,
}: DailySalesPageProps) {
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

  const [selectedStoreId, setSelectedStoreId] = useState(
    preselectedStoreId || activeStores[0]?.id || ""
  );
  useEffect(() => {
    if (preselectedStoreId && activeStores.some((s) => s.id === preselectedStoreId)) {
      setSelectedStoreId(preselectedStoreId);
    } else if (!activeStores.some((s) => s.id === selectedStoreId) && activeStores[0]) {
      setSelectedStoreId(activeStores[0].id);
    }
  }, [preselectedStoreId, activeStores, selectedStoreId]);

  const selectedStore = useMemo(
    () => activeStores.find((s) => s.id === selectedStoreId) ?? null,
    [activeStores, selectedStoreId]
  );

  const [dateKey, setDateKey] = useState(todayDateKey());
  const [spgName, setSpgName] = useState(selectedStore?.spgName || "");
  useEffect(() => {
    if (selectedStore) setSpgName(selectedStore.spgName || "");
  }, [selectedStore]);

  const [status, setStatus] = useState<EntryStatus>("ACTUAL");
  const [note, setNote] = useState("");
  const [items, setItems] = useState<DailySaleItemDraft[]>(() => [
    makeSaleDraft(availableSchemes[0]),
  ]);
  const [saving, setSaving] = useState(false);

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

  const todaysEntries = useMemo(
    () =>
      dailySales
        .filter((e) => e.dateKey === dateKey && (!selectedStoreId || e.storeId === selectedStoreId))
        .slice(0, 60),
    [dailySales, dateKey, selectedStoreId]
  );

  const updateRow = (id: string, patch: Partial<DailySaleItemDraft>) => {
    setItems((prev) => prev.map((r) => (r.id === id ? { ...r, ...patch } : r)));
  };

  const handleSaleSkuChange = (id: string, rawSku: string) => {
    const parsed = parseSkuCode(rawSku);
    const matched = findArticleForSku(rawSku, articles);
    setItems((prev) =>
      prev.map((row) => {
        if (row.id !== id) return row;
        const nextPrice =
          matched && matched.hargaDefault > 0 && !row.priceText.trim()
            ? String(matched.hargaDefault)
            : row.priceText;
        return {
          ...row,
          sku: rawSku,
          articleCode: matched?.articleCode || parsed.articleCode || "",
          colorName: matched?.colorName || parsed.colorName || row.colorName || "",
          size: parsed.size || row.size || "",
          priceText: nextPrice,
        };
      })
    );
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
    const valid = items.filter((i) => parseLongInput(i.qtyText, 10_000_000) > 0);
    if (valid.length === 0) {
      onNotify("Isi minimal 1 item penjualan dengan Qty >= 1.", "error");
      return;
    }
    setSaving(true);
    try {
      await saveDailySalesBatch(ownerUid, {
        channel: selectedStore.channel,
        storeId: selectedStore.id,
        storeName: selectedStore.name,
        spgName: spgName.trim(),
        dateKey,
        items: valid,
        status,
        note,
      });

      let queued = 0;
      let registered = 0;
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

      setItems([makeSaleDraft(availableSchemes[0])]);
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
        <div className="row-between">
          <div className="row-gap">
            <Receipt size={19} color="var(--emerald)" />
            <h2 style={{ margin: 0, fontSize: 18 }}>Input Penjualan Harian</h2>
          </div>
          <span className="badge badge-emerald">
            {availableSchemes.length} Skema Diskon Aktif
          </span>
        </div>

        {pendingQueueCount > 0 && (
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

        <div className="grid-3">
          <div className="field-group">
            <label className="field-label">Toko / Cabang</label>
            <select
              className="select"
              value={selectedStoreId}
              onChange={(e) => setSelectedStoreId(e.target.value)}
            >
              {activeStores.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name} ({s.channel})
                </option>
              ))}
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
              placeholder="Nama SPG bertugas"
            />
          </div>
        </div>

        {/* Item rows */}
        <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
          <div className="row-between">
            <strong style={{ fontSize: 13.5 }}>Item Terjual ({items.length} baris)</strong>
            <button
              type="button"
              className="btn btn-sm btn-soft-emerald"
              onClick={() => setItems((prev) => [...prev, makeSaleDraft(availableSchemes[0])])}
            >
              <Plus size={14} />
              Tambah Baris
            </button>
          </div>

          {items.map((item, idx) => {
            const q = parseLongInput(item.qtyText, 10_000_000);
            const p = parseLongInput(item.priceText, 100_000_000_000);
            const sub = q * p;
            const net = computeSchemeNetAmount(sub, item.scheme.firstPct, item.scheme.secondPct);
            const disc = computeSchemeDiscountAmount(sub, item.scheme.firstPct, item.scheme.secondPct);
            const eff = computeSchemeEffectivePercent(item.scheme.firstPct, item.scheme.secondPct);

            return (
              <div key={item.id} className="sku-item-card">
                <div className="row-between">
                  <span className="badge badge-neutral">Item #{idx + 1}</span>
                  <div className="row-gap">
                    <span className="tabular" style={{ fontWeight: 700, color: "var(--emerald)" }}>
                      Netto: {formatRupiah(net)}
                      {disc > 0 ? ` (Hemat ${eff.toFixed(0)}%)` : ""}
                    </span>
                    {items.length > 1 && (
                      <button
                        type="button"
                        className="btn btn-sm btn-soft-danger"
                        onClick={() => setItems((prev) => prev.filter((x) => x.id !== item.id))}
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
                    <label className="field-label">Qty (pcs)</label>
                    <input
                      type="number"
                      min={1}
                      className="input tabular"
                      value={item.qtyText}
                      onChange={(e) => updateRow(item.id, { qtyText: e.target.value })}
                    />
                  </div>

                  <div className="field-group">
                    <label className="field-label">Harga Bandrol Satuan (Rp)</label>
                    <input
                      type="number"
                      min={0}
                      className="input tabular"
                      value={item.priceText}
                      onChange={(e) => updateRow(item.id, { priceText: e.target.value })}
                      placeholder="Misal: 199000"
                    />
                  </div>
                </div>

                {/* Optional SKU / Artikel, Warna, Size with Auto-Lookup */}
                <div className="grid-3">
                  <div className="field-group">
                    <label className="field-label">SKU / Artikel (Opsional)</label>
                    <input
                      type="text"
                      className="input"
                      value={item.sku ?? ""}
                      onChange={(e) => handleSaleSkuChange(item.id, e.target.value)}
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
                  const p = parseSkuCode(item.sku);
                  const m = findArticleForSku(item.sku, articles);
                  return (
                    <div className="row-gap" style={{ fontSize: 11.5, gap: 6, flexWrap: "wrap" }}>
                      <span className={`badge ${m ? "badge-emerald" : "badge-indigo"}`}>
                        <Sparkles size={11} />
                        {m ? "Ditemukan di Master SKU" : "Auto-Parse (Daftar Otomatis)"}
                      </span>
                      {(m?.categoryName || p.categoryName) && (
                        <span className="badge badge-emerald">
                          {m?.categoryName || p.categoryName}
                        </span>
                      )}
                      <span className="muted">
                        {m?.articleCode || p.articleCode}
                        {m?.colorName || p.colorName ? ` · ${m?.colorName || p.colorName}` : ""}
                        {p.size ? ` · ${p.size}` : ""}
                      </span>
                    </div>
                  );
                })()}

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
          })}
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
          <div className="table-wrap">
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
                    <td>{entry.productCategory}</td>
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
        )}
      </section>
    </div>
  );
}
