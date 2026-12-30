import {
  Database,
  Edit3,
  PackageMinus,
  PackagePlus,
  Plus,
  Printer,
  RotateCcw,
  Search,
  Trash2,
  Warehouse,
  X,
} from "lucide-react";
import { useMemo, useState } from "react";
import { WarehouseRecapCard } from "../components/WarehouseRecapCard";
import type {
  ArticleMaster,
  StockMovement,
  StockMovementItemDraft,
  StoreOutlet,
  UserProfile,
  WorkspaceRole,
} from "../types/models";
import {
  GARMENT_SIZES,
  isReturnMovementType,
  movementLabel,
  normalizeGarmentSize,
  parseMovementStatus,
} from "../types/models";
import {
  computeWarehouseDailyActivitySummary,
  computeWarehouseRunningBalances,
  computeWarehouseSkuStatusRows,
  computeWarehouseStockSnapshot,
  filterWarehouseMovements,
  isWarehouseMovement,
  warehouseStockDelta,
} from "../utils/analytics";
import {
  buildSuratJalanPrintHtml,
  printHtmlDocument,
} from "../utils/exports";
import {
  formatDateDisplay,
  formatNumber,
  formatRupiah,
  resolveReferenceNo,
  resolveSizeLabel,
  stripManualRefPrefix,
  todayDateKey,
} from "../utils/formatters";
import { deleteStockMovement, saveGudangStokAwal } from "../services/kasirRepository";
import { resolveStoreAddressDisplay } from "../services/storeAddressService";
import { findArticleForSku, parseSkuCode } from "../utils/skuParser";
import type { StockModalConfig } from "../components/StockMovementModal";

interface GudangHomePageProps {
  ownerUid: string;
  role: WorkspaceRole;
  stores: StoreOutlet[];
  stockMovements: StockMovement[];
  articles?: ArticleMaster[];
  profile: UserProfile | null;
  onOpenStockModal: (cfg: StockModalConfig) => void;
  onOpenArticles?: () => void;
  onNotify: (msg: string, kind?: "success" | "error") => void;
}

export function GudangHomePage({
  ownerUid,
  role,
  stores,
  stockMovements,
  articles = [],
  profile,
  onOpenStockModal,
  onOpenArticles,
  onNotify,
}: GudangHomePageProps) {
  const [monthFilter, setMonthFilter] = useState("");
  const [skuSearch, setSkuSearch] = useState("");
  const [stokAwalOpen, setStokAwalOpen] = useState(false);
  const [editingStokAwal, setEditingStokAwal] = useState<StockMovement | null>(null);
  const [saDateKey, setSaDateKey] = useState(todayDateKey());
  const [saSku, setSaSku] = useState("");
  const [saSize, setSaSize] = useState<string>("L");
  const [saQty, setSaQty] = useState("");
  const [saNote, setSaNote] = useState("");
  const [savingSa, setSavingSa] = useState(false);

  const originWarehouseStore: StoreOutlet = useMemo(
    () => ({
      id: "HO",
      userId: ownerUid,
      channel: "RAMAYANA",
      name: "Gudang HO (Pusat Distribusi)",
      spgName: "",
      city: "HO",
      contactEmail: "",
      contactPhone: "",
      initialStock: profile?.gudangInitialStock ?? 0,
      initialStockRegular: profile?.gudangInitialStock ?? 0,
      initialStockNew: 0,
      targetRevenue: 0,
      targetQty: 0,
      active: true,
    }),
    [ownerUid, profile?.gudangInitialStock]
  );

  const allWarehouseMovements = useMemo(
    () => stockMovements.filter(isWarehouseMovement),
    [stockMovements]
  );

  const snapshot = useMemo(
    () => computeWarehouseStockSnapshot(profile?.gudangInitialStock ?? 0, allWarehouseMovements),
    [profile?.gudangInitialStock, allWarehouseMovements]
  );

  const todaySummary = useMemo(
    () => computeWarehouseDailyActivitySummary(allWarehouseMovements, todayDateKey()),
    [allWarehouseMovements]
  );

  const availableMonths = useMemo(
    () =>
      Array.from(
        new Set(allWarehouseMovements.map((m) => m.dateKey.slice(0, 7)).filter((x) => x.length === 7))
      ).sort((a, b) => b.localeCompare(a)),
    [allWarehouseMovements]
  );

  const filteredMovements = useMemo(
    () => filterWarehouseMovements(allWarehouseMovements, monthFilter, "ALL", null, skuSearch),
    [allWarehouseMovements, monthFilter, skuSearch]
  );

  const skuStatusRows = useMemo(() => {
    const rows = computeWarehouseSkuStatusRows(allWarehouseMovements, profile?.gudangInitialStock ?? 0);
    const q = skuSearch.trim().toLowerCase();
    if (!q) return rows;
    return rows.filter(
      (r) =>
        r.displaySku.toLowerCase().includes(q) ||
        r.sizeLabel.toLowerCase().includes(q)
    );
  }, [allWarehouseMovements, profile?.gudangInitialStock, skuSearch]);

  const runningBalances = useMemo(
    () => computeWarehouseRunningBalances(profile?.gudangInitialStock ?? 0, allWarehouseMovements),
    [profile?.gudangInitialStock, allWarehouseMovements]
  );

  const canEditMovement = (mov: StockMovement) => {
    if (role === "OWNER") return true;
    if (role === "SPV" || role === "GUDANG") {
      return isReturnMovementType(mov.type) || mov.type === "STOK_AWAL" || isWarehouseMovement(mov);
    }
    return false;
  };

  const openNewStokAwal = () => {
    setEditingStokAwal(null);
    setSaDateKey(todayDateKey());
    setSaSku("");
    setSaSize("L");
    setSaQty("");
    setSaNote("");
    setStokAwalOpen(true);
  };

  const openEditStokAwal = (mov: StockMovement) => {
    setEditingStokAwal(mov);
    setSaDateKey(mov.dateKey);
    setSaSku(mov.sku);
    setSaSize(normalizeGarmentSize(mov.size) || "L");
    setSaQty(String(mov.qty));
    setSaNote(stripManualRefPrefix(mov.note));
    setStokAwalOpen(true);
  };

  const handleSaveStokAwal = async (e: React.FormEvent) => {
    e.preventDefault();
    const qtyNum = Math.max(0, Math.round(Number(saQty) || 0));
    if (!saSku.trim()) {
      onNotify("Kode SKU / Artikel wajib diisi untuk Stok Awal SKU.", "error");
      return;
    }
    setSavingSa(true);
    try {
      await saveGudangStokAwal(ownerUid, {
        existingId: editingStokAwal?.id ?? null,
        dateKey: saDateKey,
        sku: saSku.trim(),
        size: saSize,
        productCategory: "COUNTER",
        stockBucket: "REGULAR",
        qty: qtyNum,
        note: saNote.trim(),
      });
      setStokAwalOpen(false);
      onNotify("Stok Awal Gudang berhasil disimpan.", "success");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menyimpan Stok Awal.", "error");
    } finally {
      setSavingSa(false);
    }
  };

  const handleDeleteMovement = async (mov: StockMovement) => {
    if (!window.confirm(`Hapus mutasi ${movementLabel(mov.type)} (${mov.qty} pcs)?`)) return;
    try {
      await deleteStockMovement(ownerUid, mov.id);
      onNotify("Mutasi berhasil dihapus.", "success");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Gagal menghapus mutasi.", "error");
    }
  };

  const handlePrintSavedDoc = (mov: StockMovement) => {
    const sj = resolveReferenceNo(mov);
    const siblings = sj
      ? allWarehouseMovements.filter((m) => resolveReferenceNo(m) === sj)
      : [mov];
    const draftItems: StockMovementItemDraft[] = siblings.map((m) => ({
      id: m.id,
      category: "COUNTER",
      bucket: "REGULAR",
      sku: m.sku,
      size: resolveSizeLabel(m),
      includeCategoryMetadata: false,
      qtyText: String(m.qty),
      priceText: String(m.unitPrice || 0),
    }));
    const destStoreObj = stores.find(
      (s) => s.id === mov.counterpartStoreId || s.name === mov.counterpartStoreName
    );
    const resolvedDest = resolveStoreAddressDisplay(
      mov.counterpartStoreName || mov.storeName || "-",
      destStoreObj
    );
    const html = buildSuratJalanPrintHtml({
      title: movementLabel(mov.type),
      sjNumber: sj || mov.id.slice(0, 8),
      dateKey: mov.dateKey,
      sourceLabel: mov.storeName || "Gudang HO",
      destLabel: resolvedDest.storeName,
      destAddress: resolvedDest.addressLine,
      extraHeaderLine: resolvedDest.expedition ? `Expedisi: ${resolvedDest.expedition}` : "",
      city: "Bekasi",
      makerName: "SYAEFUL",
      approverName: "JAJAT",
      spgName: destStoreObj?.spgName || "",
      items: draftItems,
      articles,
      note: stripManualRefPrefix(mov.note),
      hideCategory: true,
    });
    printHtmlDocument(html);
  };

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      {/* Header & Quick Actions */}
      <div className="card">
        <div className="row-between">
          <div>
            <div className="row-gap">
              <Warehouse size={20} color="var(--emerald)" />
              <h2 style={{ margin: 0, fontSize: 18 }}>Operasional Gudang HO</h2>
              <span className="badge badge-emerald">Multi-SKU · Size S–5XL</span>
            </div>
            <div className="muted" style={{ fontSize: 12.5, marginTop: 3 }}>
              Pengiriman multi-cabang, penerimaan supplier, retur toko, rekap Desember, dan cetak Surat Jalan.
            </div>
          </div>

          <div className="row-gap">
            <button
              type="button"
              className="btn btn-primary"
              onClick={() =>
                onOpenStockModal({ kind: "GUDANG_KIRIM", originStore: originWarehouseStore })
              }
            >
              <PackageMinus size={16} />
              Kirim ke Toko
            </button>
            <button
              type="button"
              className="btn btn-indigo"
              onClick={() =>
                onOpenStockModal({ kind: "GUDANG_SUPPLIER", originStore: originWarehouseStore })
              }
            >
              <PackagePlus size={16} />
              Terima Supplier
            </button>
            <button
              type="button"
              className="btn btn-amber"
              onClick={() =>
                onOpenStockModal({ kind: "GUDANG_TERIMA_RETUR", originStore: originWarehouseStore })
              }
            >
              <RotateCcw size={16} />
              Terima Retur
            </button>
            <button type="button" className="btn" onClick={openNewStokAwal}>
              <Plus size={16} />
              Stok Awal SKU
            </button>
            {onOpenArticles && (
              <button type="button" className="btn" onClick={onOpenArticles}>
                <Database size={16} />
                Database Artikel ({articles.length})
              </button>
            )}
          </div>
        </div>
      </div>

      {/* Gudang Stock KPIs */}
      <div className="grid-kpi">
        <div className="card">
          <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
            SISA STOK GUDANG HO
          </div>
          <div
            className="tabular"
            style={{
              fontSize: 24,
              fontWeight: 800,
              color: snapshot.currentStock < 0 ? "var(--red)" : "var(--emerald)",
              marginTop: 4,
            }}
          >
            {formatNumber(snapshot.currentStock)} pcs
          </div>
          <div className="faint" style={{ fontSize: 11.5 }}>
            Saldo Awal: {formatNumber(snapshot.initialStock)} pcs
          </div>
        </div>

        <div className="card">
          <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
            MASUK DARI SUPPLIER
          </div>
          <div className="tabular" style={{ fontSize: 22, fontWeight: 800, color: "var(--indigo)", marginTop: 4 }}>
            +{formatNumber(snapshot.supplierIn)} pcs
          </div>
        </div>

        <div className="card">
          <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
            KIRIM KE TOKO
          </div>
          <div className="tabular" style={{ fontSize: 22, fontWeight: 800, marginTop: 4 }}>
            -{formatNumber(snapshot.transferOutToStores)} pcs
          </div>
        </div>

        <div className="card">
          <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
            AKTIVITAS HARI INI ({formatDateDisplay(todaySummary.dateKey)})
          </div>
          <div className="row-gap" style={{ marginTop: 6 }}>
            <span className="badge badge-emerald">Masuk: +{formatNumber(todaySummary.totalInQty)}</span>
            <span className="badge badge-amber">Keluar: -{formatNumber(todaySummary.totalOutQty)}</span>
            <span className="badge badge-neutral">{todaySummary.sjNumbers.length} SJ</span>
          </div>
        </div>
      </div>

      {/* Filters */}
      <div className="card">
        <div className="grid-2">
          <div className="field-group">
            <label className="field-label">Cari SKU / Artikel / Size / No. SJ</label>
            <div style={{ position: "relative" }}>
              <Search
                size={15}
                style={{ position: "absolute", left: 11, top: 12, color: "var(--text-faint)" }}
              />
              <input
                type="search"
                className="input"
                style={{ paddingLeft: 34 }}
                value={skuSearch}
                onChange={(e) => setSkuSearch(e.target.value)}
                placeholder="Misal: KOKO-01, 2XL, SJ-PB..."
              />
            </div>
          </div>

          <div className="field-group">
            <label className="field-label">Filter Bulan Transaksi</label>
            <select
              className="select"
              value={monthFilter}
              onChange={(e) => setMonthFilter(e.target.value)}
            >
              <option value="">Semua Bulan</option>
              {availableMonths.map((mk) => (
                <option key={mk} value={mk}>
                  {mk}
                </option>
              ))}
            </select>
          </div>
        </div>
      </div>

      {/* SKU + Size Status Table */}
      <section className="card" style={{ display: "flex", flexDirection: "column", gap: 10 }}>
        <div className="row-between">
          <h3 style={{ margin: 0, fontSize: 15.5 }}>
            Status Stok per SKU & Size ({skuStatusRows.length} varian)
          </h3>
        </div>
        {skuStatusRows.length === 0 ? (
          <div className="empty-state">Belum ada data SKU gudang untuk filter ini.</div>
        ) : (
          <div className="table-wrap" style={{ maxHeight: 360, overflowY: "auto" }}>
            <table className="data-table">
              <thead>
                <tr>
                  <th>SKU / Artikel</th>
                  <th className="c">Size</th>
                  <th className="r">Awal</th>
                  <th className="r">Supplier</th>
                  <th className="r">Kirim Toko</th>
                  <th className="r">Retur</th>
                  <th className="r">Stok Akhir</th>
                  <th className="c">Status</th>
                </tr>
              </thead>
              <tbody>
                {skuStatusRows.map((row) => {
                  const parsedSku = parseSkuCode(row.displaySku);
                  const matchedArt = findArticleForSku(row.displaySku, articles);
                  const catBadge = matchedArt?.categoryName || parsedSku.categoryName || "";
                  return (
                  <tr key={row.skuKey}>
                    <td>
                      <strong>{row.displaySku}</strong>
                      {catBadge && (
                        <div style={{ marginTop: 2 }}>
                          <span className="badge badge-emerald" style={{ fontSize: 10 }}>
                            {catBadge}
                          </span>
                        </div>
                      )}
                    </td>
                    <td className="c">
                      {row.sizeLabel ? (
                        <span className="badge badge-indigo">{row.sizeLabel}</span>
                      ) : (
                        "-"
                      )}
                    </td>
                    <td className="r tabular">{formatNumber(row.stokAwal)}</td>
                    <td className="r tabular">{formatNumber(row.supplierIn)}</td>
                    <td className="r tabular">{formatNumber(row.kirimToko)}</td>
                    <td className="r tabular">{formatNumber(row.returHo)}</td>
                    <td className="r tabular">
                      <strong>{formatNumber(row.stokAkhir)}</strong>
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
                  </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {/* Monthly Shipping Recap Card */}
      <WarehouseRecapCard movements={stockMovements} stores={stores} onNotify={onNotify} />

      {/* Warehouse Movement History */}
      <section className="card" style={{ display: "flex", flexDirection: "column", gap: 10 }}>
        <div className="row-between">
          <h3 style={{ margin: 0, fontSize: 15.5 }}>
            Riwayat Pergerakan Gudang ({filteredMovements.length})
          </h3>
        </div>
        {filteredMovements.length === 0 ? (
          <div className="empty-state">Belum ada riwayat mutasi gudang.</div>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Tanggal / SJ</th>
                  <th>Jenis</th>
                  <th>SKU / Artikel</th>
                  <th className="c">Size</th>
                  <th>Tujuan / Asal</th>
                  <th className="r">Qty</th>
                  <th className="r">Saldo HO</th>
                  <th className="r">Subtotal</th>
                  <th className="r">Aksi</th>
                </tr>
              </thead>
              <tbody>
                {filteredMovements.slice(0, 120).map((mov) => {
                  const delta = warehouseStockDelta(mov);
                  const st = parseMovementStatus(mov.status);
                  const sj = resolveReferenceNo(mov);
                  return (
                    <tr key={mov.id}>
                      <td>
                        <div>{formatDateDisplay(mov.dateKey)}</div>
                        <div className="faint" style={{ fontSize: 11 }}>
                          {sj || "-"}
                        </div>
                      </td>
                      <td>
                        <div style={{ fontWeight: 600, fontSize: 12 }}>{movementLabel(mov.type)}</div>
                        <span
                          className={`badge ${
                            st === "CONFIRMED"
                              ? "badge-emerald"
                              : st === "PENDING"
                              ? "badge-amber"
                              : "badge-red"
                          }`}
                        >
                          {st}
                        </span>
                      </td>
                      <td>
                        <strong>{mov.sku || "-"}</strong>
                        {mov.sku && (() => {
                          const p = parseSkuCode(mov.sku);
                          const m = findArticleForSku(mov.sku, articles);
                          const badge = m?.categoryName || p.categoryName || "";
                          return badge ? (
                            <div style={{ marginTop: 2 }}>
                              <span className="badge badge-emerald" style={{ fontSize: 10 }}>
                                {badge}
                              </span>
                            </div>
                          ) : null;
                        })()}
                      </td>
                      <td className="c">
                        {resolveSizeLabel(mov) ? (
                          <span className="badge badge-indigo">{resolveSizeLabel(mov)}</span>
                        ) : (
                          "-"
                        )}
                      </td>
                      <td>{mov.counterpartStoreName || mov.storeName || "-"}</td>
                      <td
                        className="r tabular"
                        style={{
                          fontWeight: 700,
                          color: delta >= 0 ? "var(--emerald)" : "var(--amber)",
                        }}
                      >
                        {delta >= 0 ? `+${formatNumber(mov.qty)}` : `-${formatNumber(mov.qty)}`}
                      </td>
                      <td className="r tabular">
                        {runningBalances[mov.id] !== undefined
                          ? formatNumber(runningBalances[mov.id])
                          : "-"}
                      </td>
                      <td className="r tabular">
                        {mov.subtotal > 0 ? formatRupiah(mov.subtotal) : "-"}
                      </td>
                      <td className="r">
                        <div className="row-gap" style={{ justifyContent: "flex-end" }}>
                          <button
                            type="button"
                            className="btn btn-sm"
                            title="Cetak Surat Jalan"
                            onClick={() => handlePrintSavedDoc(mov)}
                          >
                            <Printer size={13} />
                          </button>
                          {canEditMovement(mov) && (
                            <button
                              type="button"
                              className="btn btn-sm"
                              title="Edit Mutasi / Retur"
                              onClick={() =>
                                mov.type === "STOK_AWAL"
                                  ? openEditStokAwal(mov)
                                  : onOpenStockModal({ kind: "EDIT_MOVEMENT", movement: mov })
                              }
                            >
                              <Edit3 size={13} />
                            </button>
                          )}
                          {role === "OWNER" && (
                            <button
                              type="button"
                              className="btn btn-sm btn-soft-danger"
                              title="Hapus"
                              onClick={() => handleDeleteMovement(mov)}
                            >
                              <Trash2 size={13} />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {/* Stok Awal Modal */}
      {stokAwalOpen && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 480 }}>
            <div className="modal-header">
              <strong>{editingStokAwal ? "Edit Stok Awal SKU" : "Tambah Stok Awal SKU Gudang"}</strong>
              <button
                type="button"
                className="btn-icon"
                onClick={() => setStokAwalOpen(false)}
                aria-label="Tutup"
              >
                <X size={16} />
              </button>
            </div>
            <form onSubmit={handleSaveStokAwal}>
              <div className="modal-body">
                <div className="field-group">
                  <label className="field-label">Tanggal Saldo Awal</label>
                  <input
                    type="date"
                    className="input"
                    value={saDateKey}
                    onChange={(e) => setSaDateKey(e.target.value)}
                  />
                </div>
                <div className="sku-size-row">
                  <div className="field-group">
                    <label className="field-label">SKU / Artikel</label>
                    <input
                      type="text"
                      className="input"
                      value={saSku}
                      onChange={(e) => setSaSku(e.target.value)}
                      placeholder="Kode SKU / Artikel"
                    />
                  </div>
                  <div className="field-group">
                    <label className="field-label">Size / Ukuran</label>
                    <select
                      className="select"
                      value={saSize}
                      onChange={(e) => setSaSize(e.target.value)}
                    >
                      {GARMENT_SIZES.map((sz) => (
                        <option key={sz} value={sz}>
                          {sz}
                        </option>
                      ))}
                    </select>
                  </div>
                </div>
                <div className="field-group">
                  <label className="field-label">Qty Saldo Awal (pcs)</label>
                  <input
                    type="number"
                    min={0}
                    className="input tabular"
                    value={saQty}
                    onChange={(e) => setSaQty(e.target.value)}
                    placeholder="0"
                  />
                </div>
                <div className="field-group">
                  <label className="field-label">Catatan (Opsional)</label>
                  <input
                    type="text"
                    className="input"
                    value={saNote}
                    onChange={(e) => setSaNote(e.target.value)}
                  />
                </div>
              </div>
              <div className="modal-footer">
                <button type="button" className="btn" onClick={() => setStokAwalOpen(false)}>
                  Batal
                </button>
                <button type="submit" className="btn btn-primary" disabled={savingSa}>
                  {savingSa ? "Menyimpan..." : "Simpan Stok Awal"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
