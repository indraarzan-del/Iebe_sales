import {
  AlertCircle,
  ArrowLeftRight,
  Check,
  Clock,
  Edit3,
  PackageCheck,
  Plus,
  RotateCcw,
  X,
} from "lucide-react";
import { useMemo, useState } from "react";
import type {
  DailySaleEntry,
  MovementStatus,
  StockMovement,
  StoreOutlet,
  UserProfile,
  WorkspaceRole,
} from "../types/models";
import {
  SPG_LOCKED_YEAR,
  channelDisplayName,
  movementLabel,
} from "../types/models";
import {
  computeStoreStockSnapshot,
  filterEntriesForStockPeriod,
  filterMovementsForStockPeriod,
  isPendingReceipt,
  isPendingReturnApproval,
  isWarehouseEntityId,
  resolveCurrentStockMonth,
} from "../utils/analytics";
import {
  computeSpgCutoffNoticeWib,
  formatCompactRupiah,
  formatDateDisplay,
  formatNumber,
  formatRupiah,
  monthFullName,
  resolveReferenceNo,
  resolveSizeLabel,
  stripManualRefPrefix,
} from "../utils/formatters";
import { listConfiguredSpgEmails } from "../utils/spgScope";

interface SpgHomePageProps {
  role: WorkspaceRole;
  isSpgMode?: boolean;
  userEmail?: string;
  profile?: UserProfile | null;
  previewSpgEmail?: string;
  onSelectPreviewSpgEmail?: (email: string) => void;
  stores: StoreOutlet[];
  dailySales: DailySaleEntry[];
  stockMovements: StockMovement[];
  onQuickSale: (store: StoreOutlet) => void;
  onQuickMovement: (store: StoreOutlet, tab?: "TERIMA" | "MUTASI" | "RETUR") => void;
  onConfirmReceipt: (
    mov: StockMovement,
    status: MovementStatus,
    receivedQty: number,
    prevStock: number,
    note: string
  ) => Promise<void>;
  onApproveReturn: (mov: StockMovement, approve: boolean, note: string) => Promise<void>;
  onEditReturn: (mov: StockMovement) => void;
}

export function SpgHomePage({
  role,
  isSpgMode,
  userEmail = "",
  profile = null,
  previewSpgEmail = "",
  onSelectPreviewSpgEmail,
  stores,
  dailySales,
  stockMovements,
  onQuickSale,
  onQuickMovement,
  onConfirmReceipt,
  onApproveReturn,
  onEditReturn,
}: SpgHomePageProps) {
  const [confirmTarget, setConfirmTarget] = useState<StockMovement | null>(null);
  const [confirmMode, setConfirmMode] = useState<MovementStatus>("CONFIRMED");
  const [receivedQtyText, setReceivedQtyText] = useState("");
  const [confirmNote, setConfirmNote] = useState("");
  const [busyId, setBusyId] = useState<string | null>(null);

  const spgMode = Boolean(isSpgMode ?? role === "SPG");
  const configuredSpgEmails = useMemo(
    () => listConfiguredSpgEmails(profile),
    [profile]
  );

  const activeStores = useMemo(
    () => stores.filter((s) => s.active && !isWarehouseEntityId(s.id, s.name)),
    [stores]
  );
  const activeStoreIdSet = useMemo(
    () => new Set(activeStores.map((s) => s.id)),
    [activeStores]
  );
  const stockMonth = useMemo(
    () => resolveCurrentStockMonth(dailySales, stockMovements, SPG_LOCKED_YEAR),
    [dailySales, stockMovements]
  );
  const periodSales = useMemo(
    () => filterEntriesForStockPeriod(dailySales, SPG_LOCKED_YEAR, stockMonth),
    [dailySales, stockMonth]
  );
  const periodMovs = useMemo(
    () => filterMovementsForStockPeriod(stockMovements, SPG_LOCKED_YEAR, stockMonth),
    [stockMovements, stockMonth]
  );

  const snapshots = useMemo(
    () => activeStores.map((s) => computeStoreStockSnapshot(s, periodSales, periodMovs)),
    [activeStores, periodSales, periodMovs]
  );

  const snapByStoreId = useMemo(
    () => new Map(snapshots.map((sn) => [sn.store.id, sn])),
    [snapshots]
  );

  const pendingReceipts = useMemo(
    () =>
      stockMovements.filter(
        (m) => isPendingReceipt(m) && (!spgMode || activeStoreIdSet.has(m.storeId))
      ),
    [stockMovements, spgMode, activeStoreIdSet]
  );
  const pendingReturns = useMemo(
    () =>
      stockMovements.filter(
        (m) => isPendingReturnApproval(m) && (!spgMode || activeStoreIdSet.has(m.storeId))
      ),
    [stockMovements, spgMode, activeStoreIdSet]
  );

  const cutoffNotice = useMemo(() => computeSpgCutoffNoticeWib(), []);
  const canApproveReturns = role === "OWNER" || role === "SPV";
  const canEditReturns = role === "OWNER" || role === "SPV" || role === "GUDANG";

  const openReceiptDialog = (mov: StockMovement, mode: MovementStatus) => {
    setConfirmTarget(mov);
    setConfirmMode(mode);
    setReceivedQtyText(String(mov.quantitySent > 0 ? mov.quantitySent : mov.qty));
    setConfirmNote("");
  };

  const handleSubmitReceipt = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!confirmTarget) return;
    const prevStock = snapByStoreId.get(confirmTarget.storeId)?.remainingTotal ?? 0;
    const recQty = Math.max(0, Math.round(Number(receivedQtyText) || 0));
    setBusyId(confirmTarget.id);
    try {
      await onConfirmReceipt(confirmTarget, confirmMode, recQty, prevStock, confirmNote);
      setConfirmTarget(null);
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      {/* Cutoff Banner */}
      <div className="banner banner-emerald">
        <div className="row-gap">
          <Clock size={18} color="var(--emerald)" />
          <div>
            <strong>{cutoffNotice}</strong>
            <div className="muted" style={{ fontSize: 12 }}>
              Periode aktif: <strong>{monthFullName(stockMonth)} {SPG_LOCKED_YEAR}</strong> ·{" "}
              {activeStores.length} toko ditugaskan
            </div>
          </div>
        </div>
        <span className="badge badge-emerald">
          {spgMode ? `Mode SPG${userEmail ? ` · ${userEmail}` : ""}` : `Role: ${role}`}
        </span>
      </div>

      {role === "OWNER" && spgMode && onSelectPreviewSpgEmail && (
        <div className="card-tint row-between" style={{ gap: 10, flexWrap: "wrap" }}>
          <div style={{ fontSize: 12.5 }}>
            <strong>Preview Daftar Toko Akun SPG</strong>
            <div className="muted" style={{ fontSize: 11.5 }}>
              Hanya menampilkan toko yang ditugaskan ke akun SPG terpilih (bukan seluruh 78 toko).
            </div>
          </div>
          {configuredSpgEmails.length > 0 ? (
            <select
              className="select"
              style={{ maxWidth: 280 }}
              value={previewSpgEmail}
              onChange={(e) => onSelectPreviewSpgEmail(e.target.value)}
              aria-label="Pilih akun SPG untuk preview"
            >
              {configuredSpgEmails.map((em) => (
                <option key={em} value={em}>
                  {em} ({(profile?.spgStoreIdsMap?.[em] ?? []).length} toko)
                </option>
              ))}
            </select>
          ) : (
            <span className="badge badge-amber">Belum ada akun SPG di Kelola Akses Tim</span>
          )}
        </div>
      )}

      {/* Pending Incoming Shipments */}
      {pendingReceipts.length > 0 && (
        <section className="card" style={{ borderColor: "var(--indigo)" }}>
          <div className="row-between" style={{ marginBottom: 10 }}>
            <div className="row-gap">
              <PackageCheck size={18} color="var(--indigo)" />
              <strong style={{ fontSize: 15 }}>
                Kiriman Masuk Menunggu Konfirmasi ({pendingReceipts.length})
              </strong>
            </div>
          </div>
          <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
            {pendingReceipts.map((mov) => (
              <div key={mov.id} className="card-tint row-between">
                <div>
                  <div className="row-gap">
                    <strong>{mov.storeName}</strong>
                    <span className="badge badge-indigo">
                      {formatNumber(mov.quantitySent || mov.qty)} pcs
                    </span>
                    {resolveSizeLabel(mov) && (
                      <span className="badge badge-neutral">Size {resolveSizeLabel(mov)}</span>
                    )}
                  </div>
                  <div className="muted" style={{ fontSize: 12 }}>
                    {formatDateDisplay(mov.dateKey)} · SJ: {resolveReferenceNo(mov) || "-"} · SKU:{" "}
                    {mov.sku || "-"} · Dari: {mov.counterpartStoreName || "Gudang HO"}
                  </div>
                </div>
                <div className="row-gap">
                  <button
                    type="button"
                    className="btn btn-sm btn-primary"
                    onClick={() => openReceiptDialog(mov, "CONFIRMED")}
                  >
                    <Check size={14} />
                    Terima Sesuai
                  </button>
                  <button
                    type="button"
                    className="btn btn-sm btn-amber"
                    onClick={() => openReceiptDialog(mov, "DISPUTED")}
                  >
                    <AlertCircle size={14} />
                    Selisih
                  </button>
                  <button
                    type="button"
                    className="btn btn-sm btn-soft-danger"
                    onClick={() => openReceiptDialog(mov, "REJECTED")}
                  >
                    <X size={14} />
                    Tolak
                  </button>
                </div>
              </div>
            ))}
          </div>
        </section>
      )}

      {/* Pending Return Approvals (visible to SPV / Owner / Gudang for monitoring or editing) */}
      {pendingReturns.length > 0 && (
        <section className="card" style={{ borderColor: "var(--amber)" }}>
          <div className="row-gap" style={{ marginBottom: 10 }}>
            <RotateCcw size={18} color="var(--amber)" />
            <strong style={{ fontSize: 15 }}>
              Retur ke Gudang HO Menunggu Approval ({pendingReturns.length})
            </strong>
          </div>
          <div style={{ display: "flex", flexDirection: "column", gap: 8 }}>
            {pendingReturns.map((mov) => (
              <div key={mov.id} className="card-tint row-between">
                <div>
                  <div className="row-gap">
                    <strong>{mov.storeName}</strong>
                    <span className="badge badge-amber">{formatNumber(mov.qty)} pcs</span>
                    <span className="badge badge-neutral">{movementLabel(mov.type)}</span>
                  </div>
                  <div className="muted" style={{ fontSize: 12 }}>
                    {formatDateDisplay(mov.dateKey)} · {resolveReferenceNo(mov) || "-"} ·{" "}
                    {mov.sku || "-"} {resolveSizeLabel(mov) ? `(${resolveSizeLabel(mov)})` : ""} ·{" "}
                    {stripManualRefPrefix(mov.note) || "-"}
                  </div>
                </div>
                <div className="row-gap">
                  {canEditReturns && (
                    <button
                      type="button"
                      className="btn btn-sm"
                      onClick={() => onEditReturn(mov)}
                    >
                      <Edit3 size={13} />
                      Edit Retur
                    </button>
                  )}
                  {canApproveReturns && (
                    <button
                      type="button"
                      className="btn btn-sm btn-primary"
                      disabled={busyId === mov.id}
                      onClick={async () => {
                        setBusyId(mov.id);
                        try {
                          await onApproveReturn(mov, true, "Disetujui SPV/Owner");
                        } finally {
                          setBusyId(null);
                        }
                      }}
                    >
                      <Check size={13} />
                      Setujui
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        </section>
      )}

      {/* Assigned Stores List */}
      {snapshots.length === 0 ? (
        <div className="empty-state">
          Belum ada toko yang ditugaskan ke akun SPG ini
          {spgMode && (previewSpgEmail || userEmail) ? ` (${previewSpgEmail || userEmail})` : ""}. Hubungi
          Owner/Admin untuk menetapkan penugasan toko di Setelan → Kelola Akses Tim.
        </div>
      ) : (
        <div className="branch-grid">
          {snapshots.map((sn) => (
            <article key={sn.store.id} className="branch-card">
              <div className="row-between">
                <div>
                  <strong style={{ fontSize: 15 }}>{sn.store.name}</strong>
                  <div className="faint" style={{ fontSize: 11.5 }}>
                    {channelDisplayName(sn.store.channel)} · ID: {sn.store.id}
                  </div>
                </div>
                <span className="badge badge-emerald">Sisa: {formatNumber(sn.remainingTotal)}</span>
              </div>

              <div className="branch-stat-row">
                <div>
                  <div className="faint" style={{ fontSize: 10 }}>
                    OMZET BLN INI
                  </div>
                  <div className="tabular" style={{ fontWeight: 700, fontSize: 12.5, color: "var(--emerald)" }}>
                    {formatCompactRupiah(sn.soldRev)}
                  </div>
                </div>
                <div>
                  <div className="faint" style={{ fontSize: 10 }}>
                    TERJUAL
                  </div>
                  <div className="tabular" style={{ fontWeight: 700, fontSize: 12.5 }}>
                    {formatNumber(sn.soldTotal)} pcs
                  </div>
                </div>
                <div>
                  <div className="faint" style={{ fontSize: 10 }}>
                    MASUK
                  </div>
                  <div className="tabular" style={{ fontWeight: 700, fontSize: 12.5 }}>
                    {formatNumber(sn.goodsInTotal)} pcs
                  </div>
                </div>
              </div>

              <div className="row-gap">
                <button
                  type="button"
                  className="btn btn-sm btn-primary"
                  style={{ flex: 1 }}
                  onClick={() => onQuickSale(sn.store)}
                >
                  <Plus size={14} />
                  Input Penjualan
                </button>
                <button
                  type="button"
                  className="btn btn-sm"
                  onClick={() => onQuickMovement(sn.store, "TERIMA")}
                >
                  <ArrowLeftRight size={14} />
                  Mutasi
                </button>
                <button
                  type="button"
                  className="btn btn-sm"
                  onClick={() => onQuickMovement(sn.store, "RETUR")}
                >
                  <RotateCcw size={14} />
                  Retur HO
                </button>
              </div>
            </article>
          ))}
        </div>
      )}

      {/* Confirmation Dialog */}
      {confirmTarget && (
        <div className="modal-backdrop">
          <div className="modal-card" style={{ maxWidth: 460 }}>
            <div className="modal-header">
              <strong>
                {confirmMode === "CONFIRMED"
                  ? "Konfirmasi Terima Barang"
                  : confirmMode === "DISPUTED"
                  ? "Laporkan Selisih Penerimaan"
                  : "Tolak Kiriman"}
              </strong>
              <button
                type="button"
                className="btn-icon"
                onClick={() => setConfirmTarget(null)}
                aria-label="Tutup"
              >
                <X size={16} />
              </button>
            </div>
            <form onSubmit={handleSubmitReceipt}>
              <div className="modal-body">
                <div style={{ fontSize: 13 }}>
                  Toko: <strong>{confirmTarget.storeName}</strong> · SJ:{" "}
                  <strong>{resolveReferenceNo(confirmTarget) || "-"}</strong>
                  <br />
                  Qty Dikirim: <strong>{formatNumber(confirmTarget.quantitySent || confirmTarget.qty)} pcs</strong>
                  {confirmTarget.subtotal > 0 ? ` (${formatRupiah(confirmTarget.subtotal)})` : ""}
                </div>
                {confirmMode === "DISPUTED" && (
                  <div className="field-group">
                    <label className="field-label">Qty Diterima Fisik (pcs)</label>
                    <input
                      type="number"
                      min={1}
                      className="input tabular"
                      value={receivedQtyText}
                      onChange={(e) => setReceivedQtyText(e.target.value)}
                    />
                  </div>
                )}
                <div className="field-group">
                  <label className="field-label">
                    {confirmMode === "CONFIRMED"
                      ? "Catatan Penerimaan (Opsional)"
                      : "Alasan / Catatan (Wajib min. 3 karakter)"}
                  </label>
                  <textarea
                    className="textarea"
                    value={confirmNote}
                    onChange={(e) => setConfirmNote(e.target.value)}
                    required={confirmMode !== "CONFIRMED"}
                  />
                </div>
              </div>
              <div className="modal-footer">
                <button type="button" className="btn" onClick={() => setConfirmTarget(null)}>
                  Batal
                </button>
                <button
                  type="submit"
                  className={`btn ${
                    confirmMode === "REJECTED"
                      ? "btn-danger"
                      : confirmMode === "DISPUTED"
                      ? "btn-amber"
                      : "btn-primary"
                  }`}
                  disabled={busyId !== null}
                >
                  {busyId ? "Memproses..." : "Simpan Konfirmasi"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
