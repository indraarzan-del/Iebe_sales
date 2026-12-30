import {
  AlertTriangle,
  Check,
  Edit3,
  Eye,
  PackageCheck,
  RotateCcw,
  SlidersHorizontal,
  Store,
  Warehouse,
  X,
} from "lucide-react";
import { useMemo, useState } from "react";
import { DecadeCategoryRecapCard } from "../components/DecadeCategoryRecapCard";
import { IndukSection } from "../components/IndukSection";
import type {
  ArticleMaster,
  ChannelFilter,
  DailySaleEntry,
  MonthlySheetRow,
  SalesChannel,
  StockMovement,
  StoreOutlet,
  UserProfile,
  WorkspaceRole,
} from "../types/models";
import {
  channelDisplayName,
  movementLabel,
  parseMovementStatus,
} from "../types/models";
import {
  computeChannelTotals,
  computeStoreCategoryStockRow,
  filterEntriesForStockPeriod,
  filterMovementsForStockPeriod,
  growthPct,
  isPendingReceipt,
  isPendingReturnApproval,
  resolveCurrentStockMonth,
} from "../utils/analytics";
import {
  formatCompactRupiah,
  formatDateDisplay,
  formatNumber,
  formatPercent,
  formatRupiah,
  monthFullName,
  resolveReferenceNo,
  resolveSizeLabel,
  stripManualRefPrefix,
} from "../utils/formatters";

interface DashboardPageProps {
  role: WorkspaceRole;
  stores: StoreOutlet[];
  dailySales: DailySaleEntry[];
  stockMovements: StockMovement[];
  articles?: ArticleMaster[];
  monthlyRows: MonthlySheetRow[];
  profile: UserProfile | null;
  selectedYear: number;
  onSelectYear: (y: number) => void;
  channelFilter: ChannelFilter;
  onSelectChannelFilter: (cf: ChannelFilter) => void;
  onQuickSale: (store: StoreOutlet) => void;
  onQuickMovement: (store: StoreOutlet) => void;
  onOpenStoreManager: (channel: SalesChannel) => void;
  onOpenDiscountConfig: () => void;
  onOpenPendingReceipt: (mov: StockMovement) => void;
  onApproveReturn: (mov: StockMovement, approve: boolean, note: string) => Promise<void>;
  onEditReturn: (mov: StockMovement) => void;
  onSwitchPreview?: (target: "OWNER" | "SPG" | "GUDANG") => void;
  previewMode?: "OWNER" | "SPG" | "GUDANG";
  onNotify?: (msg: string, kind?: "success" | "error") => void;
}

export function DashboardPage({
  role,
  stores,
  dailySales,
  stockMovements,
  articles = [],
  monthlyRows,
  profile,
  selectedYear,
  onSelectYear,
  channelFilter,
  onSelectChannelFilter,
  onQuickSale,
  onQuickMovement,
  onOpenStoreManager,
  onOpenDiscountConfig,
  onOpenPendingReceipt,
  onApproveReturn,
  onEditReturn,
  onSwitchPreview,
  previewMode = "OWNER",
  onNotify,
}: DashboardPageProps) {
  const [returnQueueOpen, setReturnQueueOpen] = useState(false);
  const [rejectTarget, setRejectTarget] = useState<StockMovement | null>(null);
  const [rejectReason, setRejectReason] = useState("");
  const [busyReturnId, setBusyReturnId] = useState<string | null>(null);

  const canApproveReturns = role === "OWNER" || role === "SPV";
  const canEditSavedReturn = role === "OWNER" || role === "SPV" || role === "GUDANG";
  const canConfigDiscount = role === "OWNER" || role === "SPV";

  const activeStores = useMemo(() => stores.filter((s) => s.active), [stores]);
  const stockMonth = useMemo(
    () => resolveCurrentStockMonth(dailySales, stockMovements, selectedYear),
    [dailySales, stockMovements, selectedYear]
  );

  const periodSales = useMemo(
    () => filterEntriesForStockPeriod(dailySales, selectedYear, stockMonth),
    [dailySales, selectedYear, stockMonth]
  );
  const periodMovements = useMemo(
    () => filterMovementsForStockPeriod(stockMovements, selectedYear, stockMonth),
    [stockMovements, selectedYear, stockMonth]
  );

  const filteredMonthlyRows = useMemo(() => {
    if (channelFilter === "ALL") return monthlyRows;
    return monthlyRows.filter((r) => r.channel === channelFilter);
  }, [monthlyRows, channelFilter]);

  const totals = useMemo(() => computeChannelTotals(filteredMonthlyRows), [filteredMonthlyRows]);

  const selectedRev =
    selectedYear === 2024
      ? totals.rev2024
      : selectedYear === 2025
      ? totals.rev2025
      : selectedYear === 2027
      ? totals.rev2027
      : totals.rev2026;
  const selectedQty =
    selectedYear === 2024
      ? totals.qty2024
      : selectedYear === 2025
      ? totals.qty2025
      : selectedYear === 2027
      ? totals.qty2027
      : totals.qty2026;
  const prevRev =
    selectedYear === 2025
      ? totals.rev2024
      : selectedYear === 2026
      ? totals.rev2025
      : selectedYear === 2027
      ? totals.rev2026
      : 0;
  const yoyPct = growthPct(prevRev, selectedRev);

  const categoryRows = useMemo(
    () =>
      activeStores.map((s) => computeStoreCategoryStockRow(s, periodSales, periodMovements)),
    [activeStores, periodSales, periodMovements]
  );

  const catTotals = useMemo(() => {
    return categoryRows.reduce(
      (acc, r) => ({
        SP: acc.SP + r.remainingByCategory.SP,
        H1: acc.H1 + r.remainingByCategory.H1,
        COUNTER: acc.COUNTER + r.remainingByCategory.COUNTER,
        NEW_PRODUCT: acc.NEW_PRODUCT + r.remainingByCategory.NEW_PRODUCT,
      }),
      { SP: 0, H1: 0, COUNTER: 0, NEW_PRODUCT: 0 }
    );
  }, [categoryRows]);

  const ramayanaSnaps = useMemo(
    () =>
      categoryRows
        .filter((r) => r.store.channel === "RAMAYANA")
        .map((r) => r.stockSnapshot),
    [categoryRows]
  );
  const matahariSnaps = useMemo(
    () =>
      categoryRows
        .filter((r) => r.store.channel === "MATAHARI")
        .map((r) => r.stockSnapshot),
    [categoryRows]
  );

  const pendingReceipts = useMemo(
    () => stockMovements.filter(isPendingReceipt),
    [stockMovements]
  );
  const pendingReturns = useMemo(
    () => stockMovements.filter(isPendingReturnApproval),
    [stockMovements]
  );
  const disputedMovements = useMemo(
    () =>
      stockMovements.filter((m) => {
        const st = parseMovementStatus(m.status);
        return st === "DISPUTED" || st === "REJECTED";
      }),
    [stockMovements]
  );

  const handleQuickApprove = async (mov: StockMovement) => {
    setBusyReturnId(mov.id);
    try {
      await onApproveReturn(mov, true, "Disetujui dari Dashboard");
    } finally {
      setBusyReturnId(null);
    }
  };

  const handleConfirmReject = async () => {
    if (!rejectTarget) return;
    setBusyReturnId(rejectTarget.id);
    try {
      await onApproveReturn(rejectTarget, false, rejectReason.trim());
      setRejectTarget(null);
      setRejectReason("");
    } finally {
      setBusyReturnId(null);
    }
  };

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      {/* Top Toolbar */}
      <div className="card">
        <div className="row-between">
          <div>
            <h2 style={{ margin: 0, fontSize: 18 }}>
              {profile?.storeName || "IE-BE Sales"} · Ringkasan Eksekutif
            </h2>
            <div className="muted" style={{ fontSize: 12.5 }}>
              Periode Stok Aktif: <strong>{monthFullName(stockMonth)} {selectedYear}</strong> ·{" "}
              {activeStores.length} Toko Aktif
            </div>
          </div>

          <div className="chip-row">
            {canConfigDiscount && (
              <button type="button" className="btn btn-sm btn-soft-emerald" onClick={onOpenDiscountConfig}>
                <SlidersHorizontal size={14} />
                Skema Diskon
              </button>
            )}
            {role === "OWNER" && (
              <button type="button" className="btn btn-sm" onClick={() => onOpenStoreManager("RAMAYANA")}>
                <Store size={14} />
                Kelola Toko
              </button>
            )}
            {role === "OWNER" && onSwitchPreview && (
              <div className="chip-row">
                <button
                  type="button"
                  className={`chip-btn ${previewMode === "SPG" ? "active" : ""}`}
                  onClick={() => onSwitchPreview("SPG")}
                >
                  <Eye size={13} />
                  Preview SPG
                </button>
                <button
                  type="button"
                  className={`chip-btn ${previewMode === "GUDANG" ? "active-indigo" : ""}`}
                  onClick={() => onSwitchPreview("GUDANG")}
                >
                  <Warehouse size={13} />
                  Preview Gudang
                </button>
              </div>
            )}
          </div>
        </div>

        <div className="row-between" style={{ marginTop: 12 }}>
          <div className="chip-row">
            {(["ALL", "RAMAYANA", "MATAHARI"] as const).map((cf) => (
              <button
                key={cf}
                type="button"
                className={`chip-btn ${channelFilter === cf ? "active" : ""}`}
                onClick={() => onSelectChannelFilter(cf)}
              >
                {cf === "ALL" ? "Semua Grup" : channelDisplayName(cf)}
              </button>
            ))}
          </div>

          <div className="chip-row">
            {[2024, 2025, 2026, 2027].map((yr) => (
              <button
                key={yr}
                type="button"
                className={`chip-btn ${selectedYear === yr ? "active-indigo" : ""}`}
                onClick={() => onSelectYear(yr)}
              >
                {yr}
              </button>
            ))}
          </div>
        </div>
      </div>

      {/* Hero KPIs */}
      <div className="grid-kpi">
        <div className="card">
          <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
            TOTAL OMZET ({selectedYear})
          </div>
          <div className="tabular" style={{ fontSize: 22, fontWeight: 800, color: "var(--emerald)", marginTop: 4 }}>
            {formatRupiah(selectedRev)}
          </div>
          <div className="muted" style={{ fontSize: 12, marginTop: 4 }}>
            YoY vs {selectedYear - 1}:{" "}
            <strong style={{ color: (yoyPct ?? 0) >= 0 ? "var(--emerald)" : "var(--red)" }}>
              {formatPercent(yoyPct)}
            </strong>
          </div>
        </div>

        <div className="card">
          <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
            VOLUME TERJUAL ({selectedYear})
          </div>
          <div className="tabular" style={{ fontSize: 22, fontWeight: 800, marginTop: 4 }}>
            {formatNumber(selectedQty)} pcs
          </div>
          <div className="muted" style={{ fontSize: 12, marginTop: 4 }}>
            Target Harian: {formatCompactRupiah(profile?.dailyTarget ?? 0)}
          </div>
        </div>

        <div className="card">
          <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
            STOK TOKO PER KATEGORI ({monthFullName(stockMonth)})
          </div>
          <div className="row-gap" style={{ marginTop: 8 }}>
            <span className="badge badge-neutral">SP: {formatNumber(catTotals.SP)}</span>
            <span className="badge badge-neutral">1H: {formatNumber(catTotals.H1)}</span>
            <span className="badge badge-emerald">Counter: {formatNumber(catTotals.COUNTER)}</span>
            <span className="badge badge-indigo">New: {formatNumber(catTotals.NEW_PRODUCT)}</span>
          </div>
        </div>
      </div>

      {/* Actionable Banners */}
      {pendingReceipts.length > 0 && (
        <div className="banner banner-indigo">
          <div className="row-gap">
            <PackageCheck size={18} />
            <div>
              <strong>{pendingReceipts.length} Kiriman Menunggu Konfirmasi Toko</strong>
              <div className="muted" style={{ fontSize: 12 }}>
                Klik item untuk memverifikasi jumlah diterima / selisih / tolak.
              </div>
            </div>
          </div>
          <div className="chip-row">
            {pendingReceipts.slice(0, 4).map((m) => (
              <button
                key={m.id}
                type="button"
                className="btn btn-sm btn-indigo"
                onClick={() => onOpenPendingReceipt(m)}
              >
                {m.storeName} · {formatNumber(m.qty)} pcs
              </button>
            ))}
          </div>
        </div>
      )}

      {pendingReturns.length > 0 && (
        <div className="banner banner-amber">
          <div className="row-gap">
            <RotateCcw size={18} />
            <div>
              <strong>{pendingReturns.length} Pengajuan Retur ke Gudang (HO)</strong>
              <div className="muted" style={{ fontSize: 12 }}>
                {canApproveReturns
                  ? "Perlu persetujuan Owner / SPV atau penyesuaian data retur."
                  : "Menunggu persetujuan Owner / SPV."}
              </div>
            </div>
          </div>
          <button
            type="button"
            className="btn btn-sm btn-amber"
            onClick={() => setReturnQueueOpen((v) => !v)}
          >
            {returnQueueOpen ? "Tutup Antrean" : `Tinjau (${pendingReturns.length})`}
          </button>
        </div>
      )}

      {returnQueueOpen && pendingReturns.length > 0 && (
        <div className="card">
          <div className="row-between" style={{ marginBottom: 10 }}>
            <strong>Antrean Retur Menunggu Approval</strong>
            <button type="button" className="btn btn-sm" onClick={() => setReturnQueueOpen(false)}>
              Tutup
            </button>
          </div>
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Tanggal / SJ</th>
                  <th>Toko</th>
                  <th>SKU / Size</th>
                  <th className="r">Qty</th>
                  <th>Catatan</th>
                  <th className="r">Aksi</th>
                </tr>
              </thead>
              <tbody>
                {pendingReturns.map((mov) => (
                  <tr key={mov.id}>
                    <td>
                      <div>{formatDateDisplay(mov.dateKey)}</div>
                      <div className="faint" style={{ fontSize: 11 }}>
                        {resolveReferenceNo(mov) || "-"}
                      </div>
                    </td>
                    <td>
                      <strong>{mov.storeName}</strong>
                      <div className="faint" style={{ fontSize: 11 }}>
                        {movementLabel(mov.type)}
                      </div>
                    </td>
                    <td>
                      {mov.sku || "-"} {resolveSizeLabel(mov) ? `(${resolveSizeLabel(mov)})` : ""}
                    </td>
                    <td className="r tabular">
                      <strong>{formatNumber(mov.qty)}</strong>
                    </td>
                    <td>{stripManualRefPrefix(mov.note) || "-"}</td>
                    <td className="r">
                      <div className="row-gap" style={{ justifyContent: "flex-end" }}>
                        {canEditSavedReturn && (
                          <button
                            type="button"
                            className="btn btn-sm"
                            onClick={() => onEditReturn(mov)}
                          >
                            <Edit3 size={13} />
                            Edit
                          </button>
                        )}
                        {canApproveReturns && (
                          <>
                            <button
                              type="button"
                              className="btn btn-sm btn-primary"
                              disabled={busyReturnId === mov.id}
                              onClick={() => handleQuickApprove(mov)}
                            >
                              <Check size={13} />
                              Setujui
                            </button>
                            <button
                              type="button"
                              className="btn btn-sm btn-soft-danger"
                              disabled={busyReturnId === mov.id}
                              onClick={() => {
                                setRejectTarget(mov);
                                setRejectReason("");
                              }}
                            >
                              <X size={13} />
                              Tolak
                            </button>
                          </>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {disputedMovements.length > 0 && (
        <div className="banner banner-red">
          <div className="row-gap">
            <AlertTriangle size={17} />
            <span style={{ fontSize: 12.5 }}>
              Terdapat <strong>{disputedMovements.length}</strong> mutasi berstatus Selisih / Ditolak.
              Periksa riwayat pergerakan stok atau menu Gudang.
            </span>
          </div>
        </div>
      )}

      {/* Decade & Category Recap */}
      <DecadeCategoryRecapCard
        entries={dailySales}
        stores={stores}
        articles={articles}
        selectedYear={selectedYear}
        initialMonth={stockMonth}
        channelFilter={channelFilter}
        onNotify={onNotify}
      />

      {/* Induk Branch Sections with Sticky Headers */}
      {(channelFilter === "ALL" || channelFilter === "RAMAYANA") && (
        <IndukSection
          channel="RAMAYANA"
          branchSnapshots={ramayanaSnaps}
          canManageStores={role === "OWNER"}
          onQuickSale={onQuickSale}
          onQuickMovement={onQuickMovement}
          onOpenStoreManager={onOpenStoreManager}
        />
      )}

      {(channelFilter === "ALL" || channelFilter === "MATAHARI") && (
        <IndukSection
          channel="MATAHARI"
          branchSnapshots={matahariSnaps}
          canManageStores={role === "OWNER"}
          onQuickSale={onQuickSale}
          onQuickMovement={onQuickMovement}
          onOpenStoreManager={onOpenStoreManager}
        />
      )}

      {rejectTarget && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 460 }}>
            <div className="modal-header">
              <strong>Tolak Pengajuan Retur</strong>
              <button type="button" className="btn-icon" onClick={() => setRejectTarget(null)} aria-label="Tutup">
                <X size={16} />
              </button>
            </div>
            <div className="modal-body">
              <div style={{ fontSize: 13 }}>
                Toko: <strong>{rejectTarget.storeName}</strong> · {formatNumber(rejectTarget.qty)} pcs
              </div>
              <div className="field-group">
                <label className="field-label">Alasan Penolakan (wajib min. 3 karakter)</label>
                <textarea
                  className="textarea"
                  value={rejectReason}
                  onChange={(e) => setRejectReason(e.target.value)}
                  placeholder="Misal: Barang tidak sesuai surat jalan"
                />
              </div>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn" onClick={() => setRejectTarget(null)}>
                Batal
              </button>
              <button
                type="button"
                className="btn btn-danger"
                disabled={rejectReason.trim().length < 3 || busyReturnId !== null}
                onClick={handleConfirmReject}
              >
                Tolak Retur
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
