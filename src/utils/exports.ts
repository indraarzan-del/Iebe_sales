import type {
  MonthlySheetRow,
  MonthlyStockRollup,
  MonthlyStockTotals,
  ProductCategory,
  SalesChannel,
  StockMovementItemDraft,
  StoreCategoryStockRow,
  StorePerformanceRow,
  WarehouseMonthlyShippingRecap,
} from "../types/models";
import {
  channelDisplayName,
  normalizeGarmentSize,
  productCategoryLabel,
} from "../types/models";
import { computeChannelTotals, computeMoMPercent, growthPct } from "./analytics";
import {
  formatDateDisplay,
  formatNumber,
  formatPercent,
  formatRupiah,
  formatTurnoverPercent,
  monthFullName,
  parseDateKeyParts,
  parseLongInput,
  resolveReferenceNo,
  resolveSizeLabel,
  stripManualRefPrefix,
} from "./formatters";

const CSV_BOM = "\uFEFF";

export function sanitizeCsvCell(raw: string): string {
  const clean = raw.replace(/\r/g, " ").replace(/\n/g, " ");
  const neutralized = /^[=+\-@\t]/.test(clean) ? `'${clean}` : clean;
  if (neutralized.includes(",") || neutralized.includes('"')) {
    return `"${neutralized.replace(/"/g, '""')}"`;
  }
  return neutralized;
}

export function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export function downloadTextFile(filename: string, content: string, mimeType: string) {
  const blob = new Blob([content], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export function buildMonthlyShippingFileName(selectedMonthKey: string, isExcel: boolean): string {
  const suffix = selectedMonthKey.trim() ? selectedMonthKey.replace("-", "_") : "semua_bulan";
  return `rekap_pengiriman_gudang_${suffix}.${isExcel ? "xls" : "csv"}`;
}

export function buildMonthlyShippingCsv(
  recaps: WarehouseMonthlyShippingRecap[],
  selectedMonthKey = ""
): string {
  const targetRecaps = selectedMonthKey.trim()
    ? recaps.filter((r) => r.monthKey === selectedMonthKey)
    : recaps;
  const lines: string[] = [];
  lines.push("REKAPITULASI PENGIRIMAN BULANAN GUDANG HO");
  let periodLabel = "Semua Periode";
  if (selectedMonthKey.trim()) {
    const [y, m] = parseDateKeyParts(`${selectedMonthKey}-01`);
    periodLabel = `${monthFullName(m)} ${y}`;
  }
  lines.push(`Periode,${sanitizeCsvCell(periodLabel)}`);
  lines.push("");
  lines.push("RINGKASAN PER BULAN");
  lines.push("BULAN,KODE BULAN,TOTAL KIRIM (PCS),JUMLAH TOKO TUJUAN,JUMLAH SURAT JALAN,TOTAL NILAI (RP)");
  for (const r of targetRecaps) {
    lines.push(
      [
        sanitizeCsvCell(r.monthLabel),
        sanitizeCsvCell(r.monthKey),
        r.totalShippedQty,
        r.uniqueStoreCount,
        r.shipmentDocCount,
        r.totalShippedValue,
      ].join(",")
    );
  }
  const distinctStores = new Set(
    targetRecaps.flatMap((r) => r.storeBreakdown.map((s) => s.storeId || s.storeName))
  ).size;
  lines.push(
    [
      "TOTAL",
      "",
      targetRecaps.reduce((a, r) => a + r.totalShippedQty, 0),
      distinctStores,
      targetRecaps.reduce((a, r) => a + r.shipmentDocCount, 0),
      targetRecaps.reduce((a, r) => a + r.totalShippedValue, 0),
    ].join(",")
  );
  lines.push("");
  lines.push("RINCIAN PER TOKO TUJUAN");
  lines.push("BULAN,ID TOKO,NAMA TOKO TUJUAN,GRUP,TOTAL KIRIM (PCS),JUMLAH SJ,TOTAL NILAI (RP),TANGGAL TERAKHIR,DAFTAR NO SJ");
  for (const r of targetRecaps) {
    for (const row of r.storeBreakdown) {
      lines.push(
        [
          sanitizeCsvCell(r.monthLabel),
          sanitizeCsvCell(row.storeId),
          sanitizeCsvCell(row.storeName),
          sanitizeCsvCell(row.channelLabel),
          row.totalQty,
          row.shipmentCount,
          row.totalValue,
          sanitizeCsvCell(row.lastDateKey),
          sanitizeCsvCell(row.sjNumbers.join(" | ")),
        ].join(",")
      );
    }
  }
  lines.push("");
  lines.push("DETAIL PENGIRIMAN BARANG");
  lines.push("TANGGAL,NO SJ,ID TOKO TUJUAN,NAMA TOKO TUJUAN,SKU / ARTIKEL,SIZE,QTY (PCS),HARGA SATUAN (RP),SUBTOTAL (RP),STATUS,CATATAN,OLEH");
  for (const r of targetRecaps) {
    for (const mov of r.movements) {
      lines.push(
        [
          sanitizeCsvCell(mov.dateKey),
          sanitizeCsvCell(resolveReferenceNo(mov)),
          sanitizeCsvCell(mov.counterpartStoreId),
          sanitizeCsvCell(mov.counterpartStoreName),
          sanitizeCsvCell(mov.sku.trim() || "-"),
          sanitizeCsvCell(resolveSizeLabel(mov) || "-"),
          mov.qty,
          mov.unitPrice,
          mov.subtotal,
          sanitizeCsvCell(mov.status || "CONFIRMED"),
          sanitizeCsvCell(stripManualRefPrefix(mov.note)),
          sanitizeCsvCell(mov.submittedByEmail),
        ].join(",")
      );
    }
  }
  return CSV_BOM + lines.join("\n");
}

function xmlStr(value: string, styleId = "Default"): string {
  return `<Cell ss:StyleID="${styleId}"><Data ss:Type="String">${escapeHtml(value)}</Data></Cell>`;
}

function xmlNum(value: number, styleId = "Number"): string {
  return `<Cell ss:StyleID="${styleId}"><Data ss:Type="Number">${Math.round(value)}</Data></Cell>`;
}

export function buildMonthlyShippingExcelXml(
  recaps: WarehouseMonthlyShippingRecap[],
  selectedMonthKey = ""
): string {
  const targetRecaps = selectedMonthKey.trim()
    ? recaps.filter((r) => r.monthKey === selectedMonthKey)
    : recaps;
  const distinctStores = new Set(
    targetRecaps.flatMap((r) => r.storeBreakdown.map((s) => s.storeId || s.storeName))
  ).size;

  const s1Rows = targetRecaps
    .map(
      (r) =>
        `<Row>${xmlStr(r.monthLabel)}${xmlStr(r.monthKey)}${xmlNum(r.totalShippedQty)}${xmlNum(
          r.uniqueStoreCount
        )}${xmlNum(r.shipmentDocCount)}${xmlNum(r.totalShippedValue)}</Row>`
    )
    .join("\n");

  const s2Rows = targetRecaps
    .flatMap((r) =>
      r.storeBreakdown.map(
        (row) =>
          `<Row>${xmlStr(r.monthLabel)}${xmlStr(row.storeId)}${xmlStr(row.storeName)}${xmlStr(
            row.channelLabel
          )}${xmlNum(row.totalQty)}${xmlNum(row.shipmentCount)}${xmlNum(row.totalValue)}${xmlStr(
            row.lastDateKey
          )}${xmlStr(row.sjNumbers.join(", "))}</Row>`
      )
    )
    .join("\n");

  const s3Rows = targetRecaps
    .flatMap((r) =>
      r.movements.map(
        (mov) =>
          `<Row>${xmlStr(mov.dateKey)}${xmlStr(resolveReferenceNo(mov))}${xmlStr(
            mov.counterpartStoreId
          )}${xmlStr(mov.counterpartStoreName)}${xmlStr(mov.sku.trim() || "-")}${xmlStr(
            resolveSizeLabel(mov) || "-"
          )}${xmlNum(mov.qty)}${xmlNum(mov.unitPrice)}${xmlNum(mov.subtotal)}${xmlStr(
            mov.status || "CONFIRMED"
          )}${xmlStr(stripManualRefPrefix(mov.note))}${xmlStr(mov.submittedByEmail)}</Row>`
      )
    )
    .join("\n");

  return `<?xml version="1.0" encoding="UTF-8"?>
<?mso-application progid="Excel.Sheet"?>
<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:o="urn:schemas-microsoft-com:office:office" xmlns:x="urn:schemas-microsoft-com:office:excel" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">
<Styles>
  <Style ss:ID="Default" ss:Name="Normal"><Alignment ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10"/></Style>
  <Style ss:ID="Header"><Alignment ss:Vertical="Center" ss:Horizontal="Center"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1" ss:Color="#FFFFFF"/><Interior ss:Color="#1E40AF" ss:Pattern="Solid"/></Style>
  <Style ss:ID="Total"><Alignment ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1"/><Interior ss:Color="#DBEAFE" ss:Pattern="Solid"/></Style>
  <Style ss:ID="TotalNum"><Alignment ss:Vertical="Center" ss:Horizontal="Right"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1"/><Interior ss:Color="#DBEAFE" ss:Pattern="Solid"/><NumberFormat ss:Format="#,##0"/></Style>
  <Style ss:ID="Number"><Alignment ss:Vertical="Center" ss:Horizontal="Right"/><Font ss:FontName="Calibri" ss:Size="10"/><NumberFormat ss:Format="#,##0"/></Style>
</Styles>
<Worksheet ss:Name="Rekap Bulanan"><Table>
<Row>${["Bulan", "Kode Bulan", "Total Kirim (pcs)", "Jumlah Toko Tujuan", "Jumlah Surat Jalan", "Total Nilai (Rp)"]
    .map((h) => xmlStr(h, "Header"))
    .join("")}</Row>
${s1Rows}
<Row>${xmlStr("TOTAL", "Total")}${xmlStr("", "Total")}${xmlNum(
    targetRecaps.reduce((a, r) => a + r.totalShippedQty, 0),
    "TotalNum"
  )}${xmlNum(distinctStores, "TotalNum")}${xmlNum(
    targetRecaps.reduce((a, r) => a + r.shipmentDocCount, 0),
    "TotalNum"
  )}${xmlNum(
    targetRecaps.reduce((a, r) => a + r.totalShippedValue, 0),
    "TotalNum"
  )}</Row>
</Table></Worksheet>
<Worksheet ss:Name="Rekap Per Toko"><Table>
<Row>${["Bulan", "ID Toko", "Nama Toko Tujuan", "Grup", "Total Kirim (pcs)", "Jumlah SJ", "Total Nilai (Rp)", "Tgl Terakhir", "Daftar No. SJ"]
    .map((h) => xmlStr(h, "Header"))
    .join("")}</Row>
${s2Rows}
</Table></Worksheet>
<Worksheet ss:Name="Detail Pengiriman"><Table>
<Row>${["Tanggal", "No. SJ", "ID Toko Tujuan", "Nama Toko Tujuan", "SKU / Artikel", "Size", "Qty (pcs)", "Harga Satuan", "Subtotal", "Status", "Catatan", "Oleh"]
    .map((h) => xmlStr(h, "Header"))
    .join("")}</Row>
${s3Rows}
</Table></Worksheet>
</Workbook>`;
}

export function buildSuratJalanShareText(params: {
  title: string;
  sjNumber: string;
  dateKey: string;
  sourceLabel: string;
  destLabel: string;
  items: StockMovementItemDraft[];
  note?: string;
  extraHeaderLine?: string;
  hideCategory?: boolean;
}): string {
  const { title, sjNumber, dateKey, sourceLabel, destLabel, items, note = "", extraHeaderLine = "", hideCategory = false } =
    params;
  const lines: string[] = [
    `*${title}*`,
    `No. SJ: ${sjNumber.trim() || "-"}`,
    `Tanggal: ${formatDateDisplay(dateKey)}`,
  ];
  if (extraHeaderLine.trim()) lines.push(extraHeaderLine.trim());
  lines.push(`Dari: ${sourceLabel}`, `Tujuan: ${destLabel}`, "------------------------");
  let totalQty = 0;
  let totalVal = 0;
  items.forEach((item, idx) => {
    const qty = parseLongInput(item.qtyText, 10_000_000);
    const price = parseLongInput(item.priceText, 100_000_000_000);
    const sub = qty * price;
    totalQty += qty;
    totalVal += sub;
    const size = normalizeGarmentSize(item.size);
    const sizePart = size ? ` [Size ${size}]` : "";
    const sku = item.sku.trim();
    const label = sku
      ? `${sku}${sizePart}`
      : hideCategory || !item.includeCategoryMetadata
      ? `Item #${idx + 1}${sizePart}`
      : `${productCategoryLabel(item.category)} (${item.bucket === "NEW" ? "Baru" : "Reguler"})${sizePart}`;
    const pricePart = price > 0 ? ` @ ${formatRupiah(price)} = ${formatRupiah(sub)}` : "";
    lines.push(`${idx + 1}. ${label}: ${formatNumber(qty)} pcs${pricePart}`);
  });
  lines.push("------------------------", `Total Qty: ${formatNumber(totalQty)} pcs`);
  if (totalVal > 0) lines.push(`Total Nilai: ${formatRupiah(totalVal)}`);
  if (note.trim()) lines.push(`Catatan: ${note.trim()}`);
  return lines.join("\n");
}

export function buildSuratJalanPrintHtml(params: {
  title: string;
  sjNumber: string;
  dateKey: string;
  sourceLabel: string;
  destLabel: string;
  items: StockMovementItemDraft[];
  note?: string;
  extraHeaderLine?: string;
  leftSignatureLabel?: string;
  rightSignatureLabel?: string;
  hideCategory?: boolean;
}): string {
  const {
    title,
    sjNumber,
    dateKey,
    sourceLabel,
    destLabel,
    items,
    note = "",
    extraHeaderLine = "",
    leftSignatureLabel = "Pengirim / Gudang",
    rightSignatureLabel = "Penerima / Toko",
    hideCategory = false,
  } = params;
  const skuMode =
    hideCategory || items.some((i) => i.sku.trim() !== "" || normalizeGarmentSize(i.size) !== "" || !i.includeCategoryMetadata);
  let totalQty = 0;
  let totalVal = 0;
  const rowsHtml = items
    .map((item, idx) => {
      const qty = parseLongInput(item.qtyText, 10_000_000);
      const price = parseLongInput(item.priceText, 100_000_000_000);
      const sub = qty * price;
      totalQty += qty;
      totalVal += sub;
      const priceText = price > 0 ? formatRupiah(price) : "-";
      const subText = sub > 0 ? formatRupiah(sub) : "-";
      const col2 = skuMode ? item.sku.trim() || `Item #${idx + 1}` : productCategoryLabel(item.category);
      const col3 = skuMode
        ? normalizeGarmentSize(item.size) || "-"
        : item.bucket === "NEW"
        ? "Baru"
        : "Reguler";
      return `<tr>
        <td class="c">${idx + 1}</td>
        <td>${escapeHtml(col2)}</td>
        <td class="c"><strong>${escapeHtml(col3)}</strong></td>
        <td class="r"><strong>${escapeHtml(formatNumber(qty))}</strong></td>
        <td class="r">${escapeHtml(priceText)}</td>
        <td class="r">${escapeHtml(subText)}</td>
      </tr>`;
    })
    .join("\n");

  return `<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8" />
<title>${escapeHtml(title)} - ${escapeHtml(sjNumber || "-")}</title>
<style>
  body { font-family: system-ui, -apple-system, sans-serif; color: #1a1f1c; padding: 24px; font-size: 12px; }
  .header { border-bottom: 2px solid #0d7a5f; padding-bottom: 10px; margin-bottom: 14px; display: flex; justify-content: space-between; align-items: flex-end; }
  .brand { font-size: 18px; font-weight: bold; color: #0d7a5f; }
  .doc-title { font-size: 15px; font-weight: bold; margin-top: 2px; }
  .sj-box { background: #f2f7f5; border: 1px solid #cde0d9; padding: 10px 12px; border-radius: 6px; margin-bottom: 14px; }
  .meta-row { margin: 3px 0; }
  table { width: 100%; border-collapse: collapse; margin-top: 8px; }
  th { background: #0d7a5f; color: #ffffff; padding: 7px 6px; font-size: 11px; text-align: left; }
  th.c, td.c { text-align: center; }
  th.r, td.r { text-align: right; }
  td { border-bottom: 1px solid #d9e2de; padding: 6px; }
  tr.gt td { background: #e6f2ee; font-weight: bold; border-top: 2px solid #0d7a5f; }
  .note { margin-top: 12px; padding: 8px 10px; background: #faf6f0; border-left: 3px solid #9c6b3b; }
  .sigs { margin-top: 42px; display: flex; justify-content: space-between; }
  .sig-col { width: 42%; text-align: center; }
  .sig-line { margin-top: 48px; border-top: 1px solid #444; padding-top: 4px; font-size: 11px; }
</style>
</head>
<body>
  <div class="header">
    <div>
      <div class="brand">IE-BE Sales</div>
      <div class="doc-title">${escapeHtml(title)}</div>
    </div>
    <div style="text-align:right;">
      <div><strong>No. SJ:</strong> ${escapeHtml(sjNumber.trim() || "-")}</div>
      <div>Tanggal: ${escapeHtml(formatDateDisplay(dateKey))}</div>
    </div>
  </div>
  <div class="sj-box">
    <div class="meta-row"><strong>Dari:</strong> ${escapeHtml(sourceLabel || "-")}</div>
    <div class="meta-row"><strong>Tujuan:</strong> ${escapeHtml(destLabel || "-")}</div>
    ${extraHeaderLine.trim() ? `<div class="meta-row">${escapeHtml(extraHeaderLine.trim())}</div>` : ""}
  </div>
  <table>
    <thead>
      <tr>
        <th class="c" style="width:32px;">No</th>
        ${
          skuMode
            ? `<th>SKU / Artikel</th><th class="c" style="width:52px;">Size</th>`
            : `<th>Kategori / Barang</th><th class="c" style="width:64px;">Jenis</th>`
        }
        <th class="r" style="width:68px;">Qty (pcs)</th>
        <th class="r" style="width:100px;">Harga Satuan</th>
        <th class="r" style="width:110px;">Subtotal</th>
      </tr>
    </thead>
    <tbody>
      ${rowsHtml}
      <tr class="gt">
        <td colspan="3">TOTAL (${items.length} item)</td>
        <td class="r">${escapeHtml(formatNumber(totalQty))}</td>
        <td class="r">-</td>
        <td class="r">${escapeHtml(totalVal > 0 ? formatRupiah(totalVal) : "-")}</td>
      </tr>
    </tbody>
  </table>
  ${note.trim() ? `<div class="note"><strong>Catatan:</strong> ${escapeHtml(note.trim())}</div>` : ""}
  <div class="sigs">
    <div class="sig-col"><div>Hormat kami,</div><div class="sig-line">${escapeHtml(leftSignatureLabel)}</div></div>
    <div class="sig-col"><div>Diterima oleh,</div><div class="sig-line">${escapeHtml(rightSignatureLabel)}</div></div>
  </div>
</body>
</html>`;
}

export function printHtmlDocument(html: string) {
  const iframe = document.createElement("iframe");
  iframe.style.position = "fixed";
  iframe.style.right = "0";
  iframe.style.bottom = "0";
  iframe.style.width = "0";
  iframe.style.height = "0";
  iframe.style.border = "0";
  document.body.appendChild(iframe);
  const doc = iframe.contentWindow?.document;
  if (!doc || !iframe.contentWindow) {
    document.body.removeChild(iframe);
    return;
  }
  doc.open();
  doc.write(html);
  doc.close();
  setTimeout(() => {
    try {
      iframe.contentWindow?.focus();
      iframe.contentWindow?.print();
    } finally {
      setTimeout(() => {
        if (iframe.parentNode) iframe.parentNode.removeChild(iframe);
      }, 1500);
    }
  }, 180);
}

export function buildSheetCsvText(
  channel: SalesChannel,
  rows: MonthlySheetRow[],
  note: string,
  stockRollups: MonthlyStockRollup[] = [],
  stockTotals: MonthlyStockTotals | null = null
): string {
  const isMatahari = channel === "MATAHARI";
  const growthHeader = isMatahari ? "MoM" : "25/26";
  const stockByMonth = new Map(stockRollups.map((r) => [r.monthIndex, r]));
  const includeStock = stockRollups.length > 0;
  const stockHeader = includeStock ? ",STOK AWAL,BARANG MASUK,RETUR,STOK AKHIR,TURNOVER" : "";
  const sorted = [...rows].sort((a, b) => a.monthIndex - b.monthIndex);
  const lines = [
    `${channelDisplayName(channel)},MONTH,QTY 2024,REVENUE 2024,QTY 2025,REVENUE 2025,QTY 2026,REVENUE 2026,QTY 2027,REVENUE 2027,24/25,${growthHeader},26/27${stockHeader}`,
  ];
  for (const row of sorted) {
    const g1 = formatPercent(growthPct(row.rev2024, row.rev2025));
    const g2 = isMatahari
      ? formatPercent(computeMoMPercent(sorted, row.monthIndex, 2026, 6))
      : formatPercent(growthPct(row.rev2025, row.rev2026));
    const g3 = formatPercent(growthPct(row.rev2026, row.rev2027));
    const rev25Cell = row.tag2025 && row.rev2025 === 0 ? row.tag2025 : String(row.rev2025);
    const sr = stockByMonth.get(row.monthIndex);
    const stockSuffix = includeStock
      ? sr && sr.hasActivity
        ? `,${sr.stokAwal},${sr.barangMasuk},${sr.retur},${sr.stokAkhir},${formatTurnoverPercent(sr.turnoverPct)}`
        : ",-,-,-,-,-"
      : "";
    lines.push(
      `,${row.monthName},${row.qty2024},${row.rev2024},${row.qty2025},${rev25Cell},${row.qty2026},${row.rev2026},${row.qty2027},${row.rev2027},${g1},${g2},${g3}${stockSuffix}`
    );
  }
  const gt = computeChannelTotals(sorted);
  const gtSuffix =
    includeStock && stockTotals
      ? `,${stockTotals.stokAwal},${stockTotals.barangMasuk},${stockTotals.retur},${stockTotals.stokAkhir},${formatTurnoverPercent(stockTotals.turnoverPct)}`
      : includeStock
      ? ",-,-,-,-,-"
      : "";
  lines.push(
    `,GT,${gt.qty2024},${gt.rev2024},${gt.qty2025},${gt.rev2025},${gt.qty2026},${gt.rev2026},${gt.qty2027},${gt.rev2027},${formatPercent(
      growthPct(gt.rev2024, gt.rev2025)
    )},${formatPercent(growthPct(gt.rev2025, gt.rev2026))},${formatPercent(
      growthPct(gt.rev2026, gt.rev2027)
    )}${gtSuffix}`
  );
  if (note.trim()) {
    lines.push("", `Catatan: ${note.trim()}`);
  }
  return CSV_BOM + lines.join("\n");
}

export function buildStockRecapCsvText(
  channel: SalesChannel,
  rows: StoreCategoryStockRow[],
  categories: ProductCategory[]
): string {
  const header = ["TOKO / CABANG", "ID", ...categories.map(productCategoryLabel), "TOTAL STOK"];
  const lines = [header.join(",")];
  for (const r of rows) {
    lines.push(
      [
        sanitizeCsvCell(r.store.name),
        sanitizeCsvCell(r.store.id),
        ...categories.map((c) => r.remainingByCategory[c] ?? 0),
        categories.reduce((a, c) => a + (r.remainingByCategory[c] ?? 0), 0),
      ].join(",")
    );
  }
  lines.push(
    [
      "GT (GRAND TOTAL)",
      "",
      ...categories.map((c) => rows.reduce((a, r) => a + (r.remainingByCategory[c] ?? 0), 0)),
      rows.reduce((a, r) => a + categories.reduce((s, c) => s + (r.remainingByCategory[c] ?? 0), 0), 0),
    ].join(",")
  );
  lines.push("", `Grup,${channelDisplayName(channel)}`, `Jumlah Cabang,${rows.length}`);
  return CSV_BOM + lines.join("\n");
}

export function buildStorePerformanceCsvText(rows: StorePerformanceRow[], year = 2026): string {
  const lines = [
    `TOKO / CABANG,GRUP,INDIKATOR,STOK SP,STOK 1H,STOK COUNTER,BARANG BARU,TOTAL QUANTITY,STOK REGULER,OMZET DES ${year},BULAN SAMA THN LALU,RATA-RATA OMSET/BLN (${year}),OKT ${year},NOV ${year},DES ${year}`,
  ];
  for (const r of rows) {
    lines.push(
      [
        sanitizeCsvCell(r.store.name),
        channelDisplayName(r.store.channel),
        r.indicator,
        r.stokSp,
        r.stok1H,
        r.stokCounter,
        r.barangBaru,
        r.totalQuantity,
        r.stokReguler,
        r.decRevenue,
        r.sameMonthLastYearRevenue,
        r.monthlyAverageRevenue,
        r.octRevenue,
        r.novRevenue,
        r.decRevenue,
      ].join(",")
    );
  }
  return CSV_BOM + lines.join("\n");
}
