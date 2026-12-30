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
import {
  SURAT_JALAN_COMPANY,
  aggregateSuratJalanRows,
  computeSuratJalanDiscount,
  formatIndonesianFullDate,
  terbilangRupiah,
} from "./skuParser";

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

export interface SuratJalanPrintOptions {
  title?: string;
  sjNumber: string;
  dateKey: string;
  sourceLabel?: string;
  destLabel: string;
  destAddress?: string;
  city?: string;
  discountText?: string;
  makerName?: string;
  approverName?: string;
  spgName?: string;
  items: StockMovementItemDraft[];
  articles?: import("../types/models").ArticleMaster[];
  note?: string;
  extraHeaderLine?: string;
  leftSignatureLabel?: string;
  rightSignatureLabel?: string;
  hideCategory?: boolean;
  showPhotos?: boolean;
}

export function buildSuratJalanPrintHtml(params: SuratJalanPrintOptions): string {
  const {
    sjNumber,
    dateKey,
    destLabel,
    destAddress = "",
    city = "Bekasi",
    discountText = "",
    makerName = "SYAEFUL",
    approverName = "JAJAT",
    spgName = "",
    items,
    articles = [],
    note = "",
    extraHeaderLine = "",
    showPhotos = false,
  } = params;

  const matrixRows = aggregateSuratJalanRows(items, articles);
  const totalJml = matrixRows.reduce((a, r) => a + r.jml, 0);
  const totalGross = matrixRows.reduce((a, r) => a + r.subtotal, 0);
  const discInfo = computeSuratJalanDiscount(discountText, totalGross);
  const terbilangText = terbilangRupiah(discInfo.nettoAmount);
  const fullDate = formatIndonesianFullDate(dateKey);

  const fmtCellQty = (v: number) => (v > 0 ? formatNumber(v) : "");

  const rowsHtml = matrixRows
    .map((row, idx) => {
      const extras = Object.entries(row.extraSizes)
        .filter(([, q]) => q > 0)
        .map(([sz, q]) => `${sz}:${q}`)
        .join(" ");
      const ketParts = [
        extras ? `(${extras})` : "",
        row.subtotal > 0 ? formatRupiah(row.subtotal) : "",
        row.keteranganNote || "",
      ].filter(Boolean);
      const photoCell = showPhotos
        ? `<td class="c sj-photo-cell">${
            row.photoSrc
              ? `<img src="${escapeHtml(row.photoSrc)}" alt="${escapeHtml(row.artikel)}" class="sj-photo-img" />`
              : `<span class="sj-photo-empty">-</span>`
          }</td>`
        : "";
      return `<tr>
        <td class="c">${idx + 1}</td>
        ${photoCell}
        <td>${escapeHtml(row.namaBarang)}</td>
        <td class="mono">${escapeHtml(row.artikel)}</td>
        <td class="c">${escapeHtml(row.warna)}</td>
        <td class="c">${escapeHtml(fmtCellQty(row.qtyS))}</td>
        <td class="c">${escapeHtml(fmtCellQty(row.qtyM))}</td>
        <td class="c">${escapeHtml(fmtCellQty(row.qtyL))}</td>
        <td class="c">${escapeHtml(fmtCellQty(row.qtyXL))}</td>
        <td class="c">${escapeHtml(fmtCellQty(row.qty2XL))}</td>
        <td class="r"><strong>${escapeHtml(formatNumber(row.jml))}</strong></td>
        <td class="r">${escapeHtml(row.harga > 0 ? formatNumber(row.harga) : "-")}</td>
        <td class="r">${escapeHtml(ketParts.join(" · ") || "-")}</td>
      </tr>`;
    })
    .join("\n");

  const minRows = Math.max(0, 6 - matrixRows.length);
  const fillerRows = Array.from({ length: minRows })
    .map(
      () => `<tr class="filler">
        <td>&nbsp;</td>${showPhotos ? "<td></td>" : ""}<td></td><td></td><td></td><td></td><td></td><td></td><td></td><td></td><td></td><td></td><td></td>
      </tr>`
    )
    .join("\n");
  const totalColSpan = showPhotos ? 10 : 9;
  const fullSummarySpan = showPhotos ? 12 : 11;

  return `<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8" />
<title>SURAT JALAN - ${escapeHtml(sjNumber || "-")}</title>
<style>
  @page { size: A4 landscape; margin: 10mm; }
  * { box-sizing: border-box; }
  body {
    font-family: Arial, Helvetica, sans-serif;
    color: #111111;
    margin: 0;
    padding: 8px;
    font-size: 11px;
    background: #ffffff;
  }
  .sheet {
    width: 100%;
    max-width: 1100px;
    margin: 0 auto;
    border: 1.5px solid #111111;
    padding: 14px 16px 12px;
  }
  .top-grid {
    display: flex;
    justify-content: space-between;
    align-items: flex-start;
    gap: 18px;
    margin-bottom: 10px;
  }
  .company-block { width: 52%; line-height: 1.35; }
  .company-name { font-size: 15px; font-weight: 800; letter-spacing: 0.02em; }
  .dest-block { width: 44%; line-height: 1.38; border: 1px solid #222; padding: 7px 10px; }
  .dest-date { font-weight: 600; margin-bottom: 4px; }
  .title-band {
    display: flex;
    align-items: center;
    justify-content: space-between;
    border-top: 2px solid #111;
    border-bottom: 1.5px solid #111;
    padding: 6px 2px;
    margin-bottom: 8px;
  }
  .title-spacer { width: 22%; font-size: 10.5px; }
  .title-center { width: 56%; text-align: center; }
  .sj-title { font-size: 18px; font-weight: 800; letter-spacing: 0.14em; }
  .sj-no { font-size: 12.5px; font-weight: 700; margin-top: 2px; }
  .discount-box {
    width: 22%;
    text-align: right;
    font-size: 11px;
  }
  .discount-badge {
    display: inline-block;
    border: 1px solid #111;
    padding: 3px 8px;
    font-weight: 700;
    min-width: 96px;
    text-align: center;
  }
  table { width: 100%; border-collapse: collapse; table-layout: fixed; }
  th, td { border: 1px solid #222222; padding: 4px 5px; font-size: 10.2px; word-wrap: break-word; }
  th { background: #eef1f0; font-weight: 700; text-align: center; font-size: 9.8px; }
  td.c { text-align: center; }
  td.r { text-align: right; font-variant-numeric: tabular-nums; }
  td.mono { font-family: "Courier New", monospace; font-size: 9.8px; font-weight: 700; }
  td.sj-photo-cell { padding: 2px; vertical-align: middle; }
  .sj-photo-img { width: 32px; height: 32px; object-fit: cover; border-radius: 3px; border: 1px solid #999; display: block; margin: 0 auto; }
  .sj-photo-empty { color: #999; font-size: 9px; }
  tr.filler td { height: 22px; }
  tr.total-row td { font-weight: 800; background: #f4f6f5; }
  tr.netto-row td { font-weight: 800; font-size: 11px; background: #e8eeec; }
  .terbilang {
    margin-top: 6px;
    padding: 6px 10px;
    border: 1px solid #222;
    background: #fafafa;
    font-size: 10.8px;
  }
  .sig-grid {
    display: flex;
    justify-content: space-between;
    align-items: stretch;
    gap: 12px;
    margin-top: 14px;
  }
  .sig-col {
    width: 26%;
    text-align: center;
    display: flex;
    flex-direction: column;
    justify-content: space-between;
    min-height: 92px;
  }
  .sig-title { font-weight: 700; font-size: 10.5px; }
  .sig-name { border-top: 1px solid #111; padding-top: 4px; font-weight: 700; font-size: 10.5px; }
  .stamp-box {
    border: 1.5px dashed #333;
    border-radius: 6px;
    padding: 6px;
    margin: 4px auto 0;
    width: 170px;
    font-size: 9.2px;
    font-weight: 700;
    color: #333;
    letter-spacing: 0.04em;
  }
  .footer-note {
    margin-top: 10px;
    border-top: 1px solid #444;
    padding-top: 5px;
    font-size: 10px;
    font-style: italic;
  }
  @media print {
    body { padding: 0; }
    .sheet { border: 1.5px solid #000; padding: 10px 12px; }
  }
</style>
</head>
<body>
  <div class="sheet">
    <div class="top-grid">
      <div class="company-block">
        <div class="company-name">${escapeHtml(SURAT_JALAN_COMPANY.name)}</div>
        <div>${escapeHtml(SURAT_JALAN_COMPANY.addressLine1)}</div>
        <div>${escapeHtml(SURAT_JALAN_COMPANY.addressLine2)}</div>
        <div>${escapeHtml(SURAT_JALAN_COMPANY.phone)}</div>
      </div>
      <div class="dest-block">
        <div class="dest-date">${escapeHtml(city)}, ${escapeHtml(fullDate)}</div>
        <div><strong>Kepada Yth.</strong></div>
        <div style="font-weight:800;font-size:12px;">${escapeHtml(destLabel || "-")}</div>
        ${destAddress.trim() ? `<div>${escapeHtml(destAddress.trim())}</div>` : ""}
        ${extraHeaderLine.trim() ? `<div style="font-size:9.8px;">${escapeHtml(extraHeaderLine.trim())}</div>` : ""}
      </div>
    </div>

    <div class="title-band">
      <div class="title-spacer">Lembar Asli / Arsip Gudang</div>
      <div class="title-center">
        <div class="sj-title">SURAT JALAN</div>
        <div class="sj-no">No. SJ : ${escapeHtml(sjNumber.trim() || "-")}</div>
      </div>
      <div class="discount-box">
        <div style="font-weight:700;margin-bottom:2px;">Discount :</div>
        <div class="discount-badge">${escapeHtml(discInfo.label)}</div>
      </div>
    </div>

    <table>
      <colgroup>
        <col style="width:32px;" />
        ${showPhotos ? '<col style="width:42px;" />' : ""}
        <col style="width:${showPhotos ? "18%" : "20%"};" />
        <col style="width:${showPhotos ? "11%" : "12%"};" />
        <col style="width:10%;" />
        <col style="width:34px;" />
        <col style="width:34px;" />
        <col style="width:34px;" />
        <col style="width:34px;" />
        <col style="width:36px;" />
        <col style="width:46px;" />
        <col style="width:78px;" />
        <col style="width:${showPhotos ? "14%" : "15%"};" />
      </colgroup>
      <thead>
        <tr>
          <th rowspan="2">No</th>
          ${showPhotos ? '<th rowspan="2">Foto</th>' : ""}
          <th rowspan="2">Nama Barang</th>
          <th rowspan="2">Artikel</th>
          <th rowspan="2">WARNA</th>
          <th colspan="5">Ukuran</th>
          <th rowspan="2">JML</th>
          <th rowspan="2">Harga</th>
          <th rowspan="2">Keterangan</th>
        </tr>
        <tr>
          <th>S</th>
          <th>M</th>
          <th>L</th>
          <th>XL</th>
          <th>2XL</th>
        </tr>
      </thead>
      <tbody>
        ${rowsHtml}
        ${fillerRows}
        <tr class="total-row">
          <td colspan="${totalColSpan}" class="r">TOTAL</td>
          <td class="r">${escapeHtml(formatNumber(totalJml))}</td>
          <td class="r"></td>
          <td class="r">${escapeHtml(totalGross > 0 ? formatRupiah(totalGross) : "-")}</td>
        </tr>
        ${
          discInfo.discountAmount > 0
            ? `<tr class="total-row">
                <td colspan="${fullSummarySpan}" class="r">POTONGAN DISCOUNT (${escapeHtml(discInfo.label)})</td>
                <td class="r">-${escapeHtml(formatRupiah(discInfo.discountAmount))}</td>
              </tr>`
            : ""
        }
        <tr class="netto-row">
          <td colspan="${fullSummarySpan}" class="r">NETTO</td>
          <td class="r">${escapeHtml(discInfo.nettoAmount > 0 ? formatRupiah(discInfo.nettoAmount) : "Rp 0")}</td>
        </tr>
      </tbody>
    </table>

    <div class="terbilang">
      <strong>Terbilang :</strong> <em>${escapeHtml(terbilangText)}</em>
    </div>

    <div class="sig-grid">
      <div class="sig-col">
        <div class="sig-title">DIBUAT OLEH</div>
        <div class="sig-name">${escapeHtml(makerName || SURAT_JALAN_COMPANY.defaultMaker)}</div>
      </div>
      <div class="sig-col">
        <div class="sig-title">DISETUJUI</div>
        <div class="sig-name">${escapeHtml(approverName || SURAT_JALAN_COMPANY.defaultApprover)}</div>
      </div>
      <div class="sig-col" style="width:32%;">
        <div class="sig-title">SPG</div>
        <div class="stamp-box">${escapeHtml(SURAT_JALAN_COMPANY.stampTitle)}</div>
        <div class="sig-name">${escapeHtml(spgName || "( ___________________ )")}</div>
      </div>
    </div>

    <div class="footer-note">
      <strong>Catatan :</strong> ${escapeHtml(SURAT_JALAN_COMPANY.defaultFooterNote)}${
        note.trim() ? ` · ${escapeHtml(note.trim())}` : ""
      }
    </div>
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
