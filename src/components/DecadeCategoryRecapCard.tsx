import { CalendarRange, Download, FileSpreadsheet } from "lucide-react";
import { useMemo, useState } from "react";
import type { ArticleMaster, ChannelFilter, DailySaleEntry, StoreOutlet } from "../types/models";
import {
  computeDecadeCategoryRecap,
  downloadDecadeRecapCsv,
  downloadDecadeRecapExcel,
} from "../utils/decadeRecap";
import {
  formatCompactRupiah,
  formatNumber,
  formatRupiah,
  monthFullName,
} from "../utils/formatters";

interface DecadeCategoryRecapCardProps {
  entries: DailySaleEntry[];
  stores: StoreOutlet[];
  articles: ArticleMaster[];
  selectedYear: number;
  initialMonth: number;
  channelFilter: ChannelFilter;
  onNotify?: (msg: string, kind?: "success" | "error") => void;
}

export function DecadeCategoryRecapCard({
  entries,
  stores,
  articles,
  selectedYear,
  initialMonth,
  channelFilter,
  onNotify,
}: DecadeCategoryRecapCardProps) {
  const [selectedMonth, setSelectedMonth] = useState(initialMonth);
  const [storeFilterId, setStoreFilterId] = useState("ALL");

  const filteredStores = useMemo(
    () =>
      stores
        .filter((s) => s.active && (channelFilter === "ALL" || s.channel === channelFilter))
        .sort((a, b) => a.name.localeCompare(b.name)),
    [stores, channelFilter]
  );

  const recap = useMemo(
    () =>
      computeDecadeCategoryRecap({
        entries,
        articles,
        year: selectedYear,
        monthIndex: selectedMonth,
        channelFilter,
        storeFilterId,
      }),
    [entries, articles, selectedYear, selectedMonth, channelFilter, storeFilterId]
  );

  const maxDecadeRev = Math.max(1, ...recap.decades.map((d) => d.revenue));
  const maxCatRev = Math.max(1, ...recap.categoryRows.map((c) => c.totalRevenue));

  return (
    <section className="card" style={{ display: "flex", flexDirection: "column", gap: 14 }}>
      <div className="row-between">
        <div>
          <div className="row-gap">
            <CalendarRange size={19} color="var(--emerald)" />
            <h3 style={{ margin: 0, fontSize: 16 }}>
              Rekap Dekade & Kategori · {recap.monthLabel} {recap.year}
            </h3>
          </div>
          <div className="muted" style={{ fontSize: 12 }}>
            Periode otomatis: 1–10, 11–20, dan 21–{recap.lastDay} (akhir bulan dinamis) · Sinkron filter grup/toko & role.
          </div>
        </div>

        <div className="row-gap">
          <button
            type="button"
            className="btn btn-sm"
            onClick={() => {
              downloadDecadeRecapCsv(recap);
              if (onNotify) onNotify("Rekap dekade & kategori CSV (UTF-8 BOM) diunduh.", "success");
            }}
          >
            <Download size={14} />
            CSV
          </button>
          <button
            type="button"
            className="btn btn-sm btn-primary"
            onClick={async () => {
              await downloadDecadeRecapExcel(recap);
              if (onNotify) onNotify("Rekap dekade & kategori Excel (.xlsx) diunduh.", "success");
            }}
          >
            <FileSpreadsheet size={14} />
            Excel
          </button>
        </div>
      </div>

      {/* Filters */}
      <div className="grid-2">
        <div className="field-group">
          <label className="field-label">Pilih Bulan ({selectedYear})</label>
          <select
            className="select"
            value={selectedMonth}
            onChange={(e) => setSelectedMonth(Number(e.target.value))}
          >
            {Array.from({ length: 12 }, (_, idx) => idx + 1).map((m) => (
              <option key={m} value={m}>
                {monthFullName(m)} {selectedYear}
              </option>
            ))}
          </select>
        </div>
        <div className="field-group">
          <label className="field-label">Filter Toko / Cabang</label>
          <select
            className="select"
            value={storeFilterId}
            onChange={(e) => setStoreFilterId(e.target.value)}
          >
            <option value="ALL">Semua Toko ({filteredStores.length})</option>
            {filteredStores.map((s) => (
              <option key={s.id} value={s.id}>
                {s.name}
              </option>
            ))}
          </select>
        </div>
      </div>

      {/* 3 Decade KPI Cards */}
      <div className="grid-3">
        {recap.decades.map((d) => {
          const isUp = (d.deltaAmount ?? 0) >= 0;
          return (
            <div key={d.key} className="card-tint" style={{ display: "flex", flexDirection: "column", gap: 4 }}>
              <div className="row-between">
                <span className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
                  {d.label.toUpperCase()} ({d.rangeLabel})
                </span>
                <span className="badge badge-emerald">{d.sharePct.toFixed(1)}%</span>
              </div>
              <div className="tabular" style={{ fontSize: 19, fontWeight: 800, color: "var(--emerald)" }}>
                {formatRupiah(d.revenue)}
              </div>
              <div className="row-between" style={{ fontSize: 12 }}>
                <span className="muted">{formatNumber(d.qty)} pcs</span>
                {d.deltaAmount !== null ? (
                  <strong style={{ color: isUp ? "var(--emerald)" : "var(--red)" }}>
                    {isUp ? "+" : ""}
                    {formatCompactRupiah(d.deltaAmount)}
                    {d.deltaPct !== null ? ` (${isUp ? "+" : ""}${d.deltaPct.toFixed(1)}%)` : ""}
                  </strong>
                ) : (
                  <span className="faint">vs sblm: -</span>
                )}
              </div>
              <div style={{ height: 6, borderRadius: 99, background: "var(--border)", overflow: "hidden", marginTop: 4 }}>
                <div
                  style={{
                    height: "100%",
                    width: `${Math.max(d.revenue > 0 ? 4 : 0, Math.round((d.revenue / maxDecadeRev) * 100))}%`,
                    background: "linear-gradient(90deg, var(--emerald), #25b38a)",
                  }}
                />
              </div>
            </div>
          );
        })}
      </div>

      {/* Category Matrix Table + Visual Share Chart */}
      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th>Kategori (Kode)</th>
              <th className="r">1–10 (Qty / Nilai)</th>
              <th className="r">11–20 (Qty / Nilai)</th>
              <th className="r">21–{recap.lastDay} (Qty / Nilai)</th>
              <th className="r">Total Qty</th>
              <th className="r">Total Nilai</th>
              <th style={{ width: 110 }}>Chart</th>
            </tr>
          </thead>
          <tbody>
            {recap.categoryRows.map((row) => (
              <tr key={row.code}>
                <td>
                  <strong>{row.code}</strong>
                  <div className="faint" style={{ fontSize: 11 }}>{row.label}</div>
                </td>
                <td className="r tabular">
                  <div>{formatNumber(row.qtyD1)} pcs</div>
                  <div className="faint" style={{ fontSize: 11 }}>{formatCompactRupiah(row.revD1)}</div>
                </td>
                <td className="r tabular">
                  <div>{formatNumber(row.qtyD2)} pcs</div>
                  <div className="faint" style={{ fontSize: 11 }}>{formatCompactRupiah(row.revD2)}</div>
                </td>
                <td className="r tabular">
                  <div>{formatNumber(row.qtyD3)} pcs</div>
                  <div className="faint" style={{ fontSize: 11 }}>{formatCompactRupiah(row.revD3)}</div>
                </td>
                <td className="r tabular">
                  <strong>{formatNumber(row.totalQty)}</strong>
                </td>
                <td className="r tabular">
                  <strong style={{ color: "var(--emerald)" }}>{formatRupiah(row.totalRevenue)}</strong>
                  <div className="faint" style={{ fontSize: 10.5 }}>{row.sharePct.toFixed(1)}%</div>
                </td>
                <td>
                  <div style={{ height: 10, borderRadius: 6, background: "var(--border)", overflow: "hidden" }}>
                    <div
                      style={{
                        height: "100%",
                        width: `${Math.max(row.totalRevenue > 0 ? 5 : 0, Math.round((row.totalRevenue / maxCatRev) * 100))}%`,
                        background: row.isOfficial ? "var(--indigo)" : "var(--emerald)",
                      }}
                    />
                  </div>
                </td>
              </tr>
            ))}
            <tr style={{ background: "var(--bg-subtle)", fontWeight: 800 }}>
              <td>TOTAL</td>
              <td className="r tabular">
                {formatNumber(recap.decades[0].qty)} / {formatCompactRupiah(recap.decades[0].revenue)}
              </td>
              <td className="r tabular">
                {formatNumber(recap.decades[1].qty)} / {formatCompactRupiah(recap.decades[1].revenue)}
              </td>
              <td className="r tabular">
                {formatNumber(recap.decades[2].qty)} / {formatCompactRupiah(recap.decades[2].revenue)}
              </td>
              <td className="r tabular">{formatNumber(recap.totalQty)}</td>
              <td className="r tabular" style={{ color: "var(--emerald)" }}>
                {formatRupiah(recap.totalRevenue)}
              </td>
              <td className="faint" style={{ fontSize: 11 }}>100%</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  );
}
