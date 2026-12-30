import { Download, FileSpreadsheet } from "lucide-react";
import { useMemo, useState } from "react";
import type {
  DailySaleEntry,
  MonthlySheetRow,
  ProductCategory,
  SalesChannel,
  StockMovement,
  StoreOutlet,
  UserProfile,
} from "../types/models";
import { channelDisplayName, productCategoryLabel } from "../types/models";
import {
  computeChannelTotals,
  computeMoMPercent,
  computeMonthlyStockRollups,
  computeMonthlyStockTotals,
  computeStoreCategoryStockRow,
  filterEntriesForStockPeriod,
  filterMovementsForStockPeriod,
  growthPct,
  resolveCurrentStockMonth,
} from "../utils/analytics";
import {
  buildSheetCsvText,
  buildStockRecapCsvText,
  downloadTextFile,
} from "../utils/exports";
import {
  formatCompactRupiah,
  formatNumber,
  formatPercent,
  formatTurnoverPercent,
  monthFullName,
} from "../utils/formatters";

interface SheetPageProps {
  stores: StoreOutlet[];
  dailySales: DailySaleEntry[];
  stockMovements: StockMovement[];
  monthlyRows: MonthlySheetRow[];
  profile: UserProfile | null;
  selectedYear: number;
  onNotify: (msg: string, kind?: "success" | "error") => void;
}

export function SheetPage({
  stores,
  dailySales,
  stockMovements,
  monthlyRows,
  profile,
  selectedYear,
  onNotify,
}: SheetPageProps) {
  const [subTab, setSubTab] = useState<"MONTHLY" | "STOCK">("MONTHLY");
  const [channel, setChannel] = useState<SalesChannel>("RAMAYANA");

  const channelRows = useMemo(
    () =>
      monthlyRows
        .filter((r) => r.channel === channel)
        .sort((a, b) => a.monthIndex - b.monthIndex),
    [monthlyRows, channel]
  );

  const channelTotals = useMemo(() => computeChannelTotals(channelRows), [channelRows]);

  const stockRollups = useMemo(
    () => computeMonthlyStockRollups(channel, selectedYear, stores, dailySales, stockMovements),
    [channel, selectedYear, stores, dailySales, stockMovements]
  );
  const stockTotals = useMemo(
    () => computeMonthlyStockTotals(channel, stores, stockRollups),
    [channel, stores, stockRollups]
  );
  const stockByMonth = useMemo(
    () => new Map(stockRollups.map((r) => [r.monthIndex, r])),
    [stockRollups]
  );

  const stockMonth = useMemo(
    () => resolveCurrentStockMonth(dailySales, stockMovements, selectedYear),
    [dailySales, stockMovements, selectedYear]
  );

  const periodSales = useMemo(
    () => filterEntriesForStockPeriod(dailySales, selectedYear, stockMonth),
    [dailySales, selectedYear, stockMonth]
  );
  const periodMovs = useMemo(
    () => filterMovementsForStockPeriod(stockMovements, selectedYear, stockMonth),
    [stockMovements, selectedYear, stockMonth]
  );

  const categoryRows = useMemo(
    () =>
      stores
        .filter((s) => s.active && s.channel === channel)
        .sort((a, b) => a.name.toLowerCase().localeCompare(b.name.toLowerCase()))
        .map((s) => computeStoreCategoryStockRow(s, periodSales, periodMovs)),
    [stores, channel, periodSales, periodMovs]
  );

  const categories: ProductCategory[] = ["SP", "H1", "COUNTER", "NEW_PRODUCT"];

  const note =
    channel === "RAMAYANA" ? profile?.ramayanaNote ?? "" : profile?.matahariNote ?? "";

  const handleExportMonthly = () => {
    const csv = buildSheetCsvText(channel, channelRows, note, stockRollups, stockTotals);
    downloadTextFile(
      `sheet_${channel.toLowerCase()}_${selectedYear}.csv`,
      csv,
      "text/csv;charset=utf-8"
    );
    onNotify("Sheet bulanan CSV berhasil diunduh.", "success");
  };

  const handleExportStock = () => {
    const csv = buildStockRecapCsvText(channel, categoryRows, categories);
    downloadTextFile(
      `rekap_stok_${channel.toLowerCase()}_${selectedYear}.csv`,
      csv,
      "text/csv;charset=utf-8"
    );
    onNotify("Rekap stok cabang CSV berhasil diunduh.", "success");
  };

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      <div className="card">
        <div className="row-between">
          <div>
            <div className="row-gap">
              <FileSpreadsheet size={19} color="var(--emerald)" />
              <h2 style={{ margin: 0, fontSize: 18 }}>Laporan Sheet & Rekap Stok</h2>
            </div>
            <div className="muted" style={{ fontSize: 12.5 }}>
              Multi-tahun (2024–2027), YoY / MoM pertumbuhan, serta stok akhir cabang.
            </div>
          </div>
          <button
            type="button"
            className="btn btn-sm btn-primary"
            onClick={subTab === "MONTHLY" ? handleExportMonthly : handleExportStock}
          >
            <Download size={14} />
            Ekspor CSV
          </button>
        </div>

        <div className="row-between" style={{ marginTop: 12 }}>
          <div className="chip-row">
            <button
              type="button"
              className={`chip-btn ${subTab === "MONTHLY" ? "active" : ""}`}
              onClick={() => setSubTab("MONTHLY")}
            >
              Rekap Bulanan
            </button>
            <button
              type="button"
              className={`chip-btn ${subTab === "STOCK" ? "active" : ""}`}
              onClick={() => setSubTab("STOCK")}
            >
              Rekap Stok ({monthFullName(stockMonth)})
            </button>
          </div>

          <div className="chip-row">
            {(["RAMAYANA", "MATAHARI"] as SalesChannel[]).map((ch) => (
              <button
                key={ch}
                type="button"
                className={`chip-btn ${channel === ch ? "active-indigo" : ""}`}
                onClick={() => setChannel(ch)}
              >
                {channelDisplayName(ch)}
              </button>
            ))}
          </div>
        </div>
      </div>

      {subTab === "MONTHLY" ? (
        <div className="card" style={{ padding: 12 }}>
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Bulan</th>
                  <th className="r">2024</th>
                  <th className="r">2025</th>
                  <th className="r">2026</th>
                  <th className="r">2027</th>
                  <th className="r">24/25</th>
                  <th className="r">{channel === "MATAHARI" ? "MoM 26" : "25/26"}</th>
                  <th className="r">Stok Awal</th>
                  <th className="r">Masuk</th>
                  <th className="r">Retur</th>
                  <th className="r">Stok Akhir</th>
                  <th className="r">TO%</th>
                </tr>
              </thead>
              <tbody>
                {channelRows.map((row) => {
                  const g2425 = growthPct(row.rev2024, row.rev2025);
                  const gMid =
                    channel === "MATAHARI"
                      ? computeMoMPercent(channelRows, row.monthIndex, 2026, 6)
                      : growthPct(row.rev2025, row.rev2026);
                  const sr = stockByMonth.get(row.monthIndex);
                  return (
                    <tr key={row.id}>
                      <td>
                        <strong>{row.monthName}</strong>
                      </td>
                      <td className="r tabular">{formatCompactRupiah(row.rev2024)}</td>
                      <td className="r tabular">
                        {row.tag2025 && row.rev2025 === 0
                          ? row.tag2025
                          : formatCompactRupiah(row.rev2025)}
                      </td>
                      <td className="r tabular" style={{ fontWeight: 700, color: "var(--emerald)" }}>
                        {formatCompactRupiah(row.rev2026)}
                      </td>
                      <td className="r tabular">{formatCompactRupiah(row.rev2027)}</td>
                      <td className="r tabular">{formatPercent(g2425)}</td>
                      <td className="r tabular">{formatPercent(gMid)}</td>
                      <td className="r tabular">
                        {sr?.hasActivity ? formatNumber(sr.stokAwal) : "-"}
                      </td>
                      <td className="r tabular">
                        {sr?.hasActivity ? formatNumber(sr.barangMasuk) : "-"}
                      </td>
                      <td className="r tabular">{sr?.hasActivity ? formatNumber(sr.retur) : "-"}</td>
                      <td className="r tabular">
                        {sr?.hasActivity ? formatNumber(sr.stokAkhir) : "-"}
                      </td>
                      <td className="r tabular">
                        {sr?.hasActivity ? formatTurnoverPercent(sr.turnoverPct) : "-"}
                      </td>
                    </tr>
                  );
                })}
                <tr className="total-row">
                  <td>GT</td>
                  <td className="r tabular">{formatCompactRupiah(channelTotals.rev2024)}</td>
                  <td className="r tabular">{formatCompactRupiah(channelTotals.rev2025)}</td>
                  <td className="r tabular">{formatCompactRupiah(channelTotals.rev2026)}</td>
                  <td className="r tabular">{formatCompactRupiah(channelTotals.rev2027)}</td>
                  <td className="r tabular">
                    {formatPercent(growthPct(channelTotals.rev2024, channelTotals.rev2025))}
                  </td>
                  <td className="r tabular">
                    {formatPercent(growthPct(channelTotals.rev2025, channelTotals.rev2026))}
                  </td>
                  <td className="r tabular">{formatNumber(stockTotals.stokAwal)}</td>
                  <td className="r tabular">{formatNumber(stockTotals.barangMasuk)}</td>
                  <td className="r tabular">{formatNumber(stockTotals.retur)}</td>
                  <td className="r tabular">{formatNumber(stockTotals.stokAkhir)}</td>
                  <td className="r tabular">{formatTurnoverPercent(stockTotals.turnoverPct)}</td>
                </tr>
              </tbody>
            </table>
          </div>
          {note && (
            <div className="muted" style={{ fontSize: 12, marginTop: 10 }}>
              <strong>Catatan {channelDisplayName(channel)}:</strong> {note}
            </div>
          )}
        </div>
      ) : (
        <div className="card" style={{ padding: 12 }}>
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Toko / Cabang</th>
                  {categories.map((c) => (
                    <th key={c} className="r">
                      {productCategoryLabel(c)}
                    </th>
                  ))}
                  <th className="r">Total Stok</th>
                </tr>
              </thead>
              <tbody>
                {categoryRows.map((r) => {
                  const rowTotal = categories.reduce(
                    (a, c) => a + (r.remainingByCategory[c] ?? 0),
                    0
                  );
                  return (
                    <tr key={r.store.id}>
                      <td>
                        <strong>{r.store.name}</strong>
                        <div className="faint" style={{ fontSize: 11 }}>
                          {r.store.id}
                        </div>
                      </td>
                      {categories.map((c) => (
                        <td key={c} className="r tabular">
                          {formatNumber(r.remainingByCategory[c] ?? 0)}
                        </td>
                      ))}
                      <td className="r tabular" style={{ fontWeight: 800 }}>
                        {formatNumber(rowTotal)}
                      </td>
                    </tr>
                  );
                })}
                <tr className="total-row">
                  <td>GT ({categoryRows.length} cabang)</td>
                  {categories.map((c) => (
                    <td key={c} className="r tabular">
                      {formatNumber(
                        categoryRows.reduce((a, r) => a + (r.remainingByCategory[c] ?? 0), 0)
                      )}
                    </td>
                  ))}
                  <td className="r tabular">
                    {formatNumber(
                      categoryRows.reduce(
                        (a, r) =>
                          a +
                          categories.reduce((s, c) => s + (r.remainingByCategory[c] ?? 0), 0),
                        0
                      )
                    )}
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
