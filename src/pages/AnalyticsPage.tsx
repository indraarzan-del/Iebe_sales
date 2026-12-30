import { BarChart3, Download } from "lucide-react";
import { useMemo, useState } from "react";
import type {
  DailySaleEntry,
  MonthlySheetRow,
  StockMovement,
  StoreOutlet,
  StorePerformanceIndicator,
} from "../types/models";
import { channelDisplayName } from "../types/models";
import {
  computeChannelTotals,
  computeStorePerformanceRows,
  PERFORMANCE_LOW_THRESHOLD,
} from "../utils/analytics";
import { buildStorePerformanceCsvText, downloadTextFile } from "../utils/exports";
import { formatCompactRupiah, formatNumber, formatRupiah } from "../utils/formatters";

interface AnalyticsPageProps {
  stores: StoreOutlet[];
  dailySales: DailySaleEntry[];
  stockMovements: StockMovement[];
  monthlyRows: MonthlySheetRow[];
  selectedYear: number;
  onNotify: (msg: string, kind?: "success" | "error") => void;
}

export function AnalyticsPage({
  stores,
  dailySales,
  stockMovements,
  monthlyRows,
  selectedYear,
  onNotify,
}: AnalyticsPageProps) {
  const [indicatorFilter, setIndicatorFilter] = useState<StorePerformanceIndicator | "ALL">("ALL");

  const perfRows = useMemo(
    () => computeStorePerformanceRows(stores, dailySales, stockMovements, selectedYear),
    [stores, dailySales, stockMovements, selectedYear]
  );

  const filteredPerf = useMemo(
    () =>
      indicatorFilter === "ALL"
        ? perfRows
        : perfRows.filter((r) => r.indicator === indicatorFilter),
    [perfRows, indicatorFilter]
  );

  const ramayanaTotals = useMemo(
    () => computeChannelTotals(monthlyRows.filter((r) => r.channel === "RAMAYANA")),
    [monthlyRows]
  );
  const matahariTotals = useMemo(
    () => computeChannelTotals(monthlyRows.filter((r) => r.channel === "MATAHARI")),
    [monthlyRows]
  );

  const monthlyPeak = useMemo(() => {
    const sums = Array.from({ length: 12 }, (_, idx) => {
      const m = idx + 1;
      const rev = monthlyRows
        .filter((r) => r.monthIndex === m)
        .reduce(
          (a, r) =>
            a +
            (selectedYear === 2024
              ? r.rev2024
              : selectedYear === 2025
              ? r.rev2025
              : selectedYear === 2027
              ? r.rev2027
              : r.rev2026),
          0
        );
      const label = monthlyRows.find((r) => r.monthIndex === m)?.monthName.slice(0, 3) ?? `B${m}`;
      return { m, label, rev };
    });
    const maxRev = Math.max(1, ...sums.map((s) => s.rev));
    return { sums, maxRev };
  }, [monthlyRows, selectedYear]);

  const counts = useMemo(
    () => ({
      NORMAL: perfRows.filter((r) => r.indicator === "NORMAL").length,
      YELLOW: perfRows.filter((r) => r.indicator === "YELLOW").length,
      ORANGE: perfRows.filter((r) => r.indicator === "ORANGE").length,
      RED: perfRows.filter((r) => r.indicator === "RED").length,
    }),
    [perfRows]
  );

  const handleExport = () => {
    const csv = buildStorePerformanceCsvText(filteredPerf, selectedYear);
    downloadTextFile(`analitik_toko_${selectedYear}.csv`, csv, "text/csv;charset=utf-8");
    onNotify("Tabel evaluasi performa toko berhasil diekspor ke CSV.", "success");
  };

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      <div className="card">
        <div className="row-between">
          <div>
            <div className="row-gap">
              <BarChart3 size={19} color="var(--emerald)" />
              <h2 style={{ margin: 0, fontSize: 18 }}>Analitik & Evaluasi Performa Toko</h2>
            </div>
            <div className="muted" style={{ fontSize: 12.5 }}>
              Deteksi dini cabang dengan omzet Okt–Des di bawah {formatCompactRupiah(PERFORMANCE_LOW_THRESHOLD)}.
            </div>
          </div>
          <button type="button" className="btn btn-sm btn-primary" onClick={handleExport}>
            <Download size={14} />
            Ekspor CSV Evaluasi
          </button>
        </div>
      </div>

      {/* Channel Split + Trend Chart */}
      <div className="grid-2">
        <div className="card">
          <div style={{ fontWeight: 700, fontSize: 14, marginBottom: 10 }}>
            Kontribusi Grup ({selectedYear})
          </div>
          <div className="grid-2">
            <div className="card-tint">
              <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
                RAMAYANA dkk
              </div>
              <div className="tabular" style={{ fontSize: 18, fontWeight: 800, color: "var(--emerald)" }}>
                {formatRupiah(
                  selectedYear === 2024
                    ? ramayanaTotals.rev2024
                    : selectedYear === 2025
                    ? ramayanaTotals.rev2025
                    : selectedYear === 2027
                    ? ramayanaTotals.rev2027
                    : ramayanaTotals.rev2026
                )}
              </div>
            </div>
            <div className="card-tint">
              <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
                MATAHARI
              </div>
              <div className="tabular" style={{ fontSize: 18, fontWeight: 800, color: "var(--indigo)" }}>
                {formatRupiah(
                  selectedYear === 2024
                    ? matahariTotals.rev2024
                    : selectedYear === 2025
                    ? matahariTotals.rev2025
                    : selectedYear === 2027
                    ? matahariTotals.rev2027
                    : matahariTotals.rev2026
                )}
              </div>
            </div>
          </div>
        </div>

        <div className="card">
          <div style={{ fontWeight: 700, fontSize: 14, marginBottom: 10 }}>
            Grafik Omzet Bulanan ({selectedYear})
          </div>
          <div
            style={{
              width: "100%",
              maxWidth: "100%",
              overflowX: "auto",
              WebkitOverflowScrolling: "touch",
            }}
          >
            <div
              style={{
                display: "grid",
                gridTemplateColumns: "repeat(12, minmax(0, 1fr))",
                gap: 6,
                alignItems: "end",
                height: 110,
                paddingTop: 10,
                minWidth: 420,
              }}
            >
            {monthlyPeak.sums.map((item) => {
              const hPct = Math.max(4, Math.round((item.rev / monthlyPeak.maxRev) * 100));
              return (
                <div
                  key={item.m}
                  title={`${item.label}: ${formatRupiah(item.rev)}`}
                  style={{
                    display: "flex",
                    flexDirection: "column",
                    alignItems: "center",
                    height: "100%",
                    justifyContent: "flex-end",
                    gap: 4,
                  }}
                >
                  <div
                    style={{
                      width: "100%",
                      height: `${hPct}%`,
                      borderRadius: "6px 6px 2px 2px",
                      background: "linear-gradient(180deg, var(--emerald), #18a57f)",
                    }}
                  />
                  <span className="faint" style={{ fontSize: 10, fontWeight: 600 }}>
                    {item.label}
                  </span>
                </div>
              );
            })}
            </div>
          </div>
        </div>
      </div>

      {/* Indicator Chips */}
      <div className="card" style={{ display: "flex", flexDirection: "column", gap: 12 }}>
        <div className="chip-row">
          <button
            type="button"
            className={`chip-btn ${indicatorFilter === "ALL" ? "active" : ""}`}
            onClick={() => setIndicatorFilter("ALL")}
          >
            Semua ({perfRows.length})
          </button>
          <button
            type="button"
            className={`chip-btn ${indicatorFilter === "NORMAL" ? "active" : ""}`}
            onClick={() => setIndicatorFilter("NORMAL")}
          >
            Normal ({counts.NORMAL})
          </button>
          <button
            type="button"
            className={`chip-btn ${indicatorFilter === "YELLOW" ? "active" : ""}`}
            onClick={() => setIndicatorFilter("YELLOW")}
          >
            1 Bln &lt;8Jt ({counts.YELLOW})
          </button>
          <button
            type="button"
            className={`chip-btn ${indicatorFilter === "ORANGE" ? "active" : ""}`}
            onClick={() => setIndicatorFilter("ORANGE")}
          >
            2 Bln &lt;8Jt ({counts.ORANGE})
          </button>
          <button
            type="button"
            className={`chip-btn ${indicatorFilter === "RED" ? "active" : ""}`}
            onClick={() => setIndicatorFilter("RED")}
          >
            3 Bln &lt;8Jt ({counts.RED})
          </button>
        </div>

        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Toko / Cabang</th>
                <th>Indikator</th>
                <th className="r">Stok Reg</th>
                <th className="r">Brg Baru</th>
                <th className="r">Total Stok</th>
                <th className="r">Okt {selectedYear}</th>
                <th className="r">Nov {selectedYear}</th>
                <th className="r">Des {selectedYear}</th>
                <th className="r">Total {selectedYear}</th>
              </tr>
            </thead>
            <tbody>
              {filteredPerf.map((r) => (
                <tr key={r.store.id}>
                  <td>
                    <strong>{r.store.name}</strong>
                    <div className="faint" style={{ fontSize: 11 }}>
                      {channelDisplayName(r.store.channel)}
                    </div>
                  </td>
                  <td>
                    <span
                      className={`badge ${
                        r.indicator === "NORMAL"
                          ? "badge-emerald"
                          : r.indicator === "YELLOW"
                          ? "badge-amber"
                          : "badge-red"
                      }`}
                    >
                      {r.indicator}
                    </span>
                  </td>
                  <td className="r tabular">{formatNumber(r.stokReguler)}</td>
                  <td className="r tabular">{formatNumber(r.barangBaru)}</td>
                  <td className="r tabular">
                    <strong>{formatNumber(r.totalQuantity)}</strong>
                  </td>
                  <td className="r tabular">{formatCompactRupiah(r.octRevenue)}</td>
                  <td className="r tabular">{formatCompactRupiah(r.novRevenue)}</td>
                  <td className="r tabular">{formatCompactRupiah(r.decRevenue)}</td>
                  <td className="r tabular" style={{ fontWeight: 700, color: "var(--emerald)" }}>
                    {formatRupiah(r.annualTotalRevenue)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
