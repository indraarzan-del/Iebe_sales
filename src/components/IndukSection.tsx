import { ArrowLeftRight, ChevronDown, ChevronRight, Package, Plus, Store } from "lucide-react";
import { useState } from "react";
import type { SalesChannel, StoreOutlet, StoreStockSnapshot } from "../types/models";
import { channelDisplayName } from "../types/models";
import { formatCompactRupiah, formatNumber, formatRupiah } from "../utils/formatters";

interface IndukSectionProps {
  channel: SalesChannel;
  branchSnapshots: StoreStockSnapshot[];
  canManageStores: boolean;
  onQuickSale: (store: StoreOutlet) => void;
  onQuickMovement: (store: StoreOutlet) => void;
  onOpenStoreManager: (channel: SalesChannel) => void;
}

export function IndukSection({
  channel,
  branchSnapshots,
  canManageStores,
  onQuickSale,
  onQuickMovement,
  onOpenStoreManager,
}: IndukSectionProps) {
  const [expanded, setExpanded] = useState(true);
  const isMatahari = channel === "MATAHARI";

  const totalStores = branchSnapshots.length;
  const totalSold = branchSnapshots.reduce((a, b) => a + b.soldTotal, 0);
  const totalRemaining = branchSnapshots.reduce((a, b) => a + b.remainingTotal, 0);
  const totalRevenue = branchSnapshots.reduce((a, b) => a + b.soldRev, 0);
  const totalPending = branchSnapshots.reduce((a, b) => a + b.pendingIncomingCount, 0);

  return (
    <section className="induk-section" aria-label={`Induk ${channelDisplayName(channel)}`}>
      {/* Sticky header so RAMAYANA dkk / MATAHARI stays visible while scrolling long branch list */}
      <div className={`induk-sticky-header ${isMatahari ? "matahari" : ""}`}>
        <button
          type="button"
          onClick={() => setExpanded((v) => !v)}
          style={{
            display: "flex",
            alignItems: "center",
            gap: 10,
            background: "transparent",
            border: "none",
            padding: 0,
            textAlign: "left",
          }}
        >
          {expanded ? <ChevronDown size={19} /> : <ChevronRight size={19} />}
          <div>
            <div className="row-gap">
              <span style={{ fontWeight: 800, fontSize: 15 }}>{channelDisplayName(channel)}</span>
              <span className={`badge ${isMatahari ? "badge-indigo" : "badge-emerald"}`}>
                {totalStores} Cabang
              </span>
              {totalPending > 0 && (
                <span className="badge badge-amber">{totalPending} Kiriman Pending</span>
              )}
            </div>
            <div className="faint" style={{ fontSize: 11.5 }}>
              Ringkasan stok & omzet grup · Tetap menempel saat scroll daftar toko
            </div>
          </div>
        </button>

        <div className="induk-metrics">
          <div className="induk-metric-pill">
            <span className="induk-metric-label">Omzet Bulan Ini</span>
            <span className="induk-metric-val tabular" style={{ color: "var(--emerald)" }}>
              {formatCompactRupiah(totalRevenue)}
            </span>
          </div>
          <div className="induk-metric-pill">
            <span className="induk-metric-label">Terjual</span>
            <span className="induk-metric-val tabular">{formatNumber(totalSold)} pcs</span>
          </div>
          <div className="induk-metric-pill">
            <span className="induk-metric-label">Sisa Stok</span>
            <span
              className="induk-metric-val tabular"
              style={{ color: totalRemaining < 0 ? "var(--red)" : "var(--text)" }}
            >
              {formatNumber(totalRemaining)} pcs
            </span>
          </div>
          {canManageStores && (
            <button
              type="button"
              className="btn btn-sm"
              onClick={() => onOpenStoreManager(channel)}
            >
              <Store size={14} />
              Kelola Toko
            </button>
          )}
        </div>
      </div>

      {expanded && (
        <>
          {branchSnapshots.length === 0 ? (
            <div className="empty-state">
              Belum ada cabang aktif pada grup {channelDisplayName(channel)}.
            </div>
          ) : (
            <div className="branch-grid">
              {branchSnapshots.map((snap) => {
                const { store } = snap;
                const pct = snap.targetPct !== null ? Math.min(100, Math.max(0, snap.targetPct)) : null;
                return (
                  <article key={store.id} className="branch-card">
                    <div className="row-between" style={{ alignItems: "flex-start" }}>
                      <div>
                        <div style={{ fontWeight: 700, fontSize: 14 }}>{store.name}</div>
                        <div className="faint" style={{ fontSize: 11.5 }}>
                          ID: {store.id}
                          {store.spgName ? ` · SPG: ${store.spgName}` : ""}
                        </div>
                      </div>
                      {snap.pendingIncomingCount > 0 ? (
                        <span className="badge badge-amber">
                          <Package size={11} />
                          {snap.pendingIncomingCount} ({formatNumber(snap.pendingIncomingQty)} pcs)
                        </span>
                      ) : (
                        <span className={`badge ${isMatahari ? "badge-indigo" : "badge-emerald"}`}>
                          {store.channel}
                        </span>
                      )}
                    </div>

                    <div>
                      <div className="row-between" style={{ fontSize: 12 }}>
                        <span className="muted">Omzet Periode</span>
                        <strong className="tabular" style={{ color: "var(--emerald)" }}>
                          {formatRupiah(snap.soldRev)}
                        </strong>
                      </div>
                      {pct !== null && (
                        <div style={{ marginTop: 6 }}>
                          <div className="progress-track">
                            <div className="progress-fill" style={{ width: `${pct}%` }} />
                          </div>
                          <div className="row-between faint" style={{ fontSize: 11, marginTop: 3 }}>
                            <span>Target {formatCompactRupiah(store.targetRevenue)}</span>
                            <span className="tabular">{snap.targetPct?.toFixed(1)}%</span>
                          </div>
                        </div>
                      )}
                    </div>

                    <div className="branch-stat-row">
                      <div>
                        <div className="faint" style={{ fontSize: 10 }}>
                          MASUK
                        </div>
                        <div className="tabular" style={{ fontWeight: 700, fontSize: 12.5 }}>
                          {formatNumber(snap.goodsInTotal)}
                        </div>
                      </div>
                      <div>
                        <div className="faint" style={{ fontSize: 10 }}>
                          TERJUAL
                        </div>
                        <div className="tabular" style={{ fontWeight: 700, fontSize: 12.5 }}>
                          {formatNumber(snap.soldTotal)}
                        </div>
                      </div>
                      <div>
                        <div className="faint" style={{ fontSize: 10 }}>
                          SISA STOK
                        </div>
                        <div
                          className="tabular"
                          style={{
                            fontWeight: 800,
                            fontSize: 12.5,
                            color: snap.remainingTotal < 0 ? "var(--red)" : "var(--emerald)",
                          }}
                        >
                          {formatNumber(snap.remainingTotal)}
                        </div>
                      </div>
                    </div>

                    <div className="row-gap" style={{ fontSize: 11.5 }}>
                      <span className="badge badge-neutral">Reg: {formatNumber(snap.remainingReg)}</span>
                      <span className="badge badge-neutral">Baru: {formatNumber(snap.remainingNew)}</span>
                      <span className="badge badge-neutral">
                        Retur/Keluar: {formatNumber(snap.goodsOutTotal)}
                      </span>
                    </div>

                    <div className="row-gap" style={{ marginTop: "auto", paddingTop: 4 }}>
                      <button
                        type="button"
                        className="btn btn-sm btn-soft-emerald"
                        style={{ flex: 1 }}
                        onClick={() => onQuickSale(store)}
                      >
                        <Plus size={14} />
                        Input Jual
                      </button>
                      <button
                        type="button"
                        className="btn btn-sm"
                        style={{ flex: 1 }}
                        onClick={() => onQuickMovement(store)}
                      >
                        <ArrowLeftRight size={14} />
                        Mutasi / Terima
                      </button>
                    </div>
                  </article>
                );
              })}
            </div>
          )}
        </>
      )}
    </section>
  );
}
