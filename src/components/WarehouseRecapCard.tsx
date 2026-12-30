import { Calendar, Download, FileSpreadsheet, PackageCheck } from "lucide-react";
import { useEffect, useMemo, useState } from "react";
import type { StockMovement, StoreOutlet } from "../types/models";
import {
  computeWarehouseMonthlyShippingRecaps,
  resolveDefaultRecapMonth,
} from "../utils/analytics";
import {
  buildMonthlyShippingCsv,
  buildMonthlyShippingExcelXml,
  buildMonthlyShippingFileName,
  downloadTextFile,
} from "../utils/exports";
import {
  formatDateDisplay,
  formatNumber,
  formatRupiah,
  resolveReferenceNo,
  resolveSizeLabel,
} from "../utils/formatters";

interface WarehouseRecapCardProps {
  movements: StockMovement[];
  stores: StoreOutlet[];
  onNotify: (msg: string, kind?: "success" | "error") => void;
}

export function WarehouseRecapCard({ movements, stores, onNotify }: WarehouseRecapCardProps) {
  const recaps = useMemo(
    () => computeWarehouseMonthlyShippingRecaps(movements, stores, null),
    [movements, stores]
  );

  const defaultMonth = useMemo(() => resolveDefaultRecapMonth(recaps), [recaps]);
  const [selectedMonth, setSelectedMonth] = useState<string>(defaultMonth);
  const [showAllMonths, setShowAllMonths] = useState(false);

  useEffect(() => {
    if (recaps.length > 0 && !showAllMonths && !recaps.some((r) => r.monthKey === selectedMonth)) {
      setSelectedMonth(defaultMonth);
    }
  }, [recaps, defaultMonth, selectedMonth, showAllMonths]);

  const activeRecap = useMemo(
    () => recaps.find((r) => r.monthKey === selectedMonth) ?? recaps[0] ?? null,
    [recaps, selectedMonth]
  );

  const displayedTotalQty = showAllMonths
    ? recaps.reduce((a, r) => a + r.totalShippedQty, 0)
    : activeRecap?.totalShippedQty ?? 0;

  const displayedStoresCount = showAllMonths
    ? new Set(recaps.flatMap((r) => r.storeBreakdown.map((s) => s.storeId || s.storeName))).size
    : activeRecap?.uniqueStoreCount ?? 0;

  const displayedDocsCount = showAllMonths
    ? recaps.reduce((a, r) => a + r.shipmentDocCount, 0)
    : activeRecap?.shipmentDocCount ?? 0;

  const displayedTotalValue = showAllMonths
    ? recaps.reduce((a, r) => a + r.totalShippedValue, 0)
    : activeRecap?.totalShippedValue ?? 0;

  const exportCsv = () => {
    const key = showAllMonths ? "" : activeRecap?.monthKey ?? selectedMonth;
    const csv = buildMonthlyShippingCsv(recaps, key);
    downloadTextFile(buildMonthlyShippingFileName(key, false), csv, "text/csv;charset=utf-8");
    onNotify("Rekap pengiriman CSV berhasil diunduh.", "success");
  };

  const exportExcel = () => {
    const key = showAllMonths ? "" : activeRecap?.monthKey ?? selectedMonth;
    const xml = buildMonthlyShippingExcelXml(recaps, key);
    downloadTextFile(
      buildMonthlyShippingFileName(key, true),
      xml,
      "application/vnd.ms-excel;charset=utf-8"
    );
    onNotify("Rekap pengiriman Excel (.xls) berhasil diunduh.", "success");
  };

  return (
    <section className="card" style={{ display: "flex", flexDirection: "column", gap: 14 }}>
      <div className="row-between">
        <div>
          <div className="row-gap">
            <Calendar size={18} color="var(--emerald)" />
            <h3 style={{ margin: 0, fontSize: 16 }}>Rekapitulasi Pengiriman Bulanan Gudang</h3>
            {activeRecap?.isDecember && !showAllMonths && (
              <span className="badge badge-indigo">Desember</span>
            )}
          </div>
          <div className="muted" style={{ fontSize: 12.5 }}>
            Total kirim barang (pcs), jumlah toko tujuan per bulan, serta ekspor CSV / Excel.
          </div>
        </div>

        <div className="row-gap">
          <button
            type="button"
            className="btn btn-sm"
            disabled={recaps.length === 0}
            onClick={exportCsv}
          >
            <Download size={14} />
            Ekspor CSV
          </button>
          <button
            type="button"
            className="btn btn-sm btn-primary"
            disabled={recaps.length === 0}
            onClick={exportExcel}
          >
            <FileSpreadsheet size={14} />
            Ekspor Excel
          </button>
        </div>
      </div>

      {recaps.length === 0 ? (
        <div className="empty-state">
          Belum ada data pengiriman barang dari Gudang ke toko.
        </div>
      ) : (
        <>
          <div className="chip-row">
            <button
              type="button"
              className={`chip-btn ${showAllMonths ? "active-indigo" : ""}`}
              onClick={() => setShowAllMonths(true)}
            >
              Semua Bulan ({recaps.length})
            </button>
            {recaps.map((r) => (
              <button
                key={r.monthKey}
                type="button"
                className={`chip-btn ${!showAllMonths && activeRecap?.monthKey === r.monthKey ? "active" : ""}`}
                onClick={() => {
                  setShowAllMonths(false);
                  setSelectedMonth(r.monthKey);
                }}
              >
                {r.monthLabel}
                {r.isDecember ? " ★" : ""}
              </button>
            ))}
          </div>

          <div className="grid-kpi">
            <div className="card-tint">
              <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
                TOTAL KIRIM BARANG
              </div>
              <div className="tabular" style={{ fontSize: 20, fontWeight: 800, color: "var(--emerald)" }}>
                {formatNumber(displayedTotalQty)} pcs
              </div>
            </div>
            <div className="card-tint">
              <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
                JUMLAH TOKO TUJUAN
              </div>
              <div className="tabular" style={{ fontSize: 20, fontWeight: 800 }}>
                {formatNumber(displayedStoresCount)} toko
              </div>
            </div>
            <div className="card-tint">
              <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
                JUMLAH SURAT JALAN
              </div>
              <div className="tabular" style={{ fontSize: 20, fontWeight: 800 }}>
                {formatNumber(displayedDocsCount)} dok
              </div>
            </div>
            <div className="card-tint">
              <div className="faint" style={{ fontSize: 11, fontWeight: 700 }}>
                TOTAL NILAI PENGIRIMAN
              </div>
              <div className="tabular" style={{ fontSize: 18, fontWeight: 800 }}>
                {formatRupiah(displayedTotalValue)}
              </div>
            </div>
          </div>

          {/* Store Breakdown */}
          {!showAllMonths && activeRecap && (
            <>
              <div>
                <div className="row-gap" style={{ marginBottom: 8, fontWeight: 700, fontSize: 13 }}>
                  <PackageCheck size={15} color="var(--emerald)" />
                  Ringkasan per Toko Tujuan — {activeRecap.monthLabel}
                </div>
                <div className="table-wrap">
                  <table className="data-table">
                    <thead>
                      <tr>
                        <th>Toko Tujuan</th>
                        <th>Grup</th>
                        <th className="r">Total Kirim</th>
                        <th className="c">Jml SJ</th>
                        <th className="r">Total Nilai</th>
                        <th>No. Surat Jalan</th>
                      </tr>
                    </thead>
                    <tbody>
                      {activeRecap.storeBreakdown.map((sb) => (
                        <tr key={`${sb.storeId}_${sb.storeName}`}>
                          <td>
                            <strong>{sb.storeName}</strong>
                            <div className="faint" style={{ fontSize: 11 }}>
                              Tgl terakhir: {formatDateDisplay(sb.lastDateKey)}
                            </div>
                          </td>
                          <td>{sb.channelLabel}</td>
                          <td className="r tabular">
                            <strong>{formatNumber(sb.totalQty)} pcs</strong>
                          </td>
                          <td className="c tabular">{sb.shipmentCount}</td>
                          <td className="r tabular">
                            {sb.totalValue > 0 ? formatRupiah(sb.totalValue) : "-"}
                          </td>
                          <td style={{ fontSize: 11.5 }}>{sb.sjNumbers.join(", ") || "-"}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>

              <div>
                <div style={{ marginBottom: 8, fontWeight: 700, fontSize: 13 }}>
                  Detail Pengiriman SKU & Size — {activeRecap.monthLabel} ({activeRecap.movements.length} baris)
                </div>
                <div className="table-wrap" style={{ maxHeight: 340, overflowY: "auto" }}>
                  <table className="data-table">
                    <thead>
                      <tr>
                        <th>Tanggal</th>
                        <th>No. SJ</th>
                        <th>Toko Tujuan</th>
                        <th>SKU / Artikel</th>
                        <th className="c">Size</th>
                        <th className="r">Qty</th>
                        <th className="r">Subtotal</th>
                      </tr>
                    </thead>
                    <tbody>
                      {activeRecap.movements.map((mov) => (
                        <tr key={mov.id}>
                          <td>{formatDateDisplay(mov.dateKey)}</td>
                          <td style={{ fontWeight: 600 }}>{resolveReferenceNo(mov) || "-"}</td>
                          <td>{mov.counterpartStoreName || mov.counterpartStoreId}</td>
                          <td>{mov.sku || "-"}</td>
                          <td className="c">
                            {resolveSizeLabel(mov) ? (
                              <span className="badge badge-indigo">{resolveSizeLabel(mov)}</span>
                            ) : (
                              "-"
                            )}
                          </td>
                          <td className="r tabular">{formatNumber(mov.qty)}</td>
                          <td className="r tabular">
                            {mov.subtotal > 0 ? formatRupiah(mov.subtotal) : "-"}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </>
          )}

          {showAllMonths && (
            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Bulan</th>
                    <th className="r">Total Kirim (pcs)</th>
                    <th className="c">Toko Tujuan</th>
                    <th className="c">Jml SJ</th>
                    <th className="r">Total Nilai</th>
                  </tr>
                </thead>
                <tbody>
                  {recaps.map((r) => (
                    <tr key={r.monthKey}>
                      <td>
                        <strong>{r.monthLabel}</strong>
                      </td>
                      <td className="r tabular">{formatNumber(r.totalShippedQty)}</td>
                      <td className="c tabular">{r.uniqueStoreCount}</td>
                      <td className="c tabular">{r.shipmentDocCount}</td>
                      <td className="r tabular">
                        {r.totalShippedValue > 0 ? formatRupiah(r.totalShippedValue) : "-"}
                      </td>
                    </tr>
                  ))}
                  <tr className="total-row">
                    <td>TOTAL</td>
                    <td className="r tabular">{formatNumber(displayedTotalQty)}</td>
                    <td className="c tabular">{displayedStoresCount}</td>
                    <td className="c tabular">{displayedDocsCount}</td>
                    <td className="r tabular">{formatRupiah(displayedTotalValue)}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          )}
        </>
      )}
    </section>
  );
}
