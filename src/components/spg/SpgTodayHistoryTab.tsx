import { ClipboardCheck, Receipt, RefreshCw } from "lucide-react";
import { useMemo } from "react";
import type { DailySaleEntry, InventoryOpnameRecord } from "../../types/models";
import { formatNumber, formatRupiah, todayDateKey } from "../../utils/formatters";
import { formatTimeShort, mapSpgCategoryName } from "../../utils/spgSkuHelper";

interface SpgTodayHistoryTabProps {
  userEmail: string;
  activeStoreId: string;
  dailySales: DailySaleEntry[];
  opnames: InventoryOpnameRecord[];
  onRetrySync: () => void;
}

export function SpgTodayHistoryTab({
  userEmail,
  activeStoreId,
  dailySales,
  opnames,
  onRetrySync,
}: SpgTodayHistoryTabProps) {
  const today = todayDateKey();
  const normalizedEmail = userEmail.trim().toLowerCase();

  const todaySales = useMemo(() => {
    return dailySales
      .filter((s) => {
        if (s.dateKey !== today) return false;
        const entryEmail = (s.submittedByEmail || "").trim().toLowerCase();
        if (normalizedEmail && entryEmail) {
          return entryEmail === normalizedEmail;
        }
        return activeStoreId ? s.storeId === activeStoreId : true;
      })
      .sort((a, b) => (b.createdAtMs || 0) - (a.createdAtMs || 0));
  }, [dailySales, today, normalizedEmail, activeStoreId]);

  const todayOpnames = useMemo(() => {
    return opnames
      .filter((o) => {
        if (o.dateKey !== today) return false;
        const actorEmail = (o.actorEmail || "").trim().toLowerCase();
        if (normalizedEmail && actorEmail) {
          return actorEmail === normalizedEmail;
        }
        return activeStoreId ? o.storeId === activeStoreId : true;
      })
      .sort((a, b) => (b.createdAtMs || 0) - (a.createdAtMs || 0));
  }, [opnames, today, normalizedEmail, activeStoreId]);

  const totalQtySold = useMemo(
    () => todaySales.reduce((acc, s) => acc + Math.max(0, Number(s.qty || 0)), 0),
    [todaySales]
  );

  const totalOmzet = useMemo(
    () => todaySales.reduce((acc, s) => acc + Math.max(0, Number(s.revenue || 0)), 0),
    [todaySales]
  );

  const totalOpnameQty = useMemo(
    () => todayOpnames.reduce((acc, o) => acc + Math.max(0, Number(o.actualQty || 0)), 0),
    [todayOpnames]
  );

  return (
    <div className="spg-tab-stack">
      {/* Summary KPI */}
      <div className="spg-kpi-card">
        <div className="spg-kpi-top">
          <div>
            <div className="spg-kpi-label">TOTAL QTY TERJUAL HARI INI</div>
            <div className="spg-kpi-value tabular">{formatNumber(totalQtySold)} pcs</div>
          </div>
          <button
            type="button"
            className="btn btn-sm spg-noselect"
            onClick={onRetrySync}
            aria-label="Segarkan riwayat hari ini"
          >
            <RefreshCw size={14} />
            Segarkan
          </button>
        </div>
        <div className="spg-kpi-meta">
          <span>{todaySales.length} transaksi sales</span>
          <span>·</span>
          <span>{todayOpnames.length} opname ({formatNumber(totalOpnameQty)} pcs)</span>
          {totalOmzet > 0 && (
            <>
              <span>·</span>
              <span>{formatRupiah(totalOmzet)}</span>
            </>
          )}
        </div>
      </div>

      {/* Input Sales List */}
      <section className="spg-card">
        <div className="spg-section-head">
          <div className="row-gap" style={{ gap: 6 }}>
            <Receipt size={16} color="var(--emerald)" />
            <h2 className="spg-section-title">Input Sales Hari Ini ({todaySales.length})</h2>
          </div>
          <span className="badge badge-emerald tabular">{formatNumber(totalQtySold)} pcs</span>
        </div>

        {todaySales.length === 0 ? (
          <div className="spg-empty-box">
            Belum ada Input Sales yang dikirim hari ini ({today}).
          </div>
        ) : (
          <div className="spg-list-stack">
            {todaySales.map((item) => (
              <div key={item.id} className="spg-history-row">
                <div className="spg-history-row-main">
                  <div className="spg-history-row-title">
                    <span className="spg-mono">{item.note || "Transaksi Sales"}</span>
                  </div>
                  <div className="spg-history-row-sub">
                    {item.storeName || item.storeId} · {formatTimeShort(item.createdAtMs)}
                    {item.discountLabel ? ` · Diskon ${item.discountLabel}` : ""}
                  </div>
                </div>
                <div className="spg-history-row-right">
                  <span className="spg-qty-pill tabular">{formatNumber(item.qty)} pcs</span>
                  {item.revenue > 0 && (
                    <span className="faint tabular" style={{ fontSize: 11 }}>
                      {formatRupiah(item.revenue)}
                    </span>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </section>

      {/* Stok Opname List */}
      <section className="spg-card">
        <div className="spg-section-head">
          <div className="row-gap" style={{ gap: 6 }}>
            <ClipboardCheck size={16} color="var(--indigo)" />
            <h2 className="spg-section-title">Stok Opname Hari Ini ({todayOpnames.length})</h2>
          </div>
          <span className="badge badge-indigo tabular">{formatNumber(totalOpnameQty)} pcs</span>
        </div>

        {todayOpnames.length === 0 ? (
          <div className="spg-empty-box">
            Belum ada Stok Opname yang dikirim hari ini ({today}).
          </div>
        ) : (
          <div className="spg-list-stack">
            {todayOpnames.map((op) => {
              const catLabel = mapSpgCategoryName(op.categoryCode, "");
              return (
                <div key={op.id} className="spg-history-row">
                  <div className="spg-history-row-main">
                    <div className="spg-history-row-title">
                      <span className="spg-mono">{op.sku}</span>
                      {op.size && <span className="badge badge-neutral">{op.size}</span>}
                    </div>
                    <div className="spg-history-row-sub">
                      {catLabel} · {op.storeName || op.storeId} · {formatTimeShort(op.createdAtMs)}
                    </div>
                    {op.reason && (
                      <div className="spg-history-row-sub" style={{ opacity: 0.85 }}>
                        {op.reason}
                      </div>
                    )}
                  </div>
                  <div className="spg-history-row-right">
                    <span className="spg-qty-pill spg-qty-pill-indigo tabular">
                      {formatNumber(op.actualQty)} pcs
                    </span>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </section>
    </div>
  );
}
