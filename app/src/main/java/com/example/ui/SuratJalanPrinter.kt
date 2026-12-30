package com.example.ui

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.StockMovementItemDraft
import com.example.data.formatDateDisplay
import com.example.data.formatNumber
import com.example.data.formatRupiah

fun escapeHtmlText(raw: String): String {
    val sb = StringBuilder(raw.length)
    for (ch in raw) {
        when (ch) {
            '&' -> sb.append("&amp;")
            '<' -> sb.append("&lt;")
            '>' -> sb.append("&gt;")
            '"' -> sb.append("&quot;")
            '\'' -> sb.append("&#39;")
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

fun buildSuratJalanPrintHtml(
    title: String,
    sjNumber: String,
    dateKey: String,
    sourceLabel: String,
    destLabel: String,
    items: List<StockMovementItemDraft>,
    note: String = "",
    extraHeaderLine: String = "",
    leftSignatureLabel: String = "Pengirim / Gudang",
    rightSignatureLabel: String = "Penerima / Toko",
    hideCategory: Boolean = false
): String {
    val safeTitle = escapeHtmlText(title)
    val safeSj = escapeHtmlText(sjNumber.ifBlank { "-" })
    val safeDate = escapeHtmlText(formatDateDisplay(dateKey))
    val safeSource = escapeHtmlText(sourceLabel.ifBlank { "-" })
    val safeDest = escapeHtmlText(destLabel.ifBlank { "-" })
    val safeNote = escapeHtmlText(note.trim())
    val safeExtra = escapeHtmlText(extraHeaderLine.trim())
    val safeLeftSig = escapeHtmlText(leftSignatureLabel)
    val safeRightSig = escapeHtmlText(rightSignatureLabel)
    val skuMode = hideCategory || items.any {
        it.cleanSku.isNotBlank() || it.cleanSize.isNotBlank() || !it.includeCategoryMetadata
    }

    val rowsHtml = items.mapIndexed { idx, item ->
        val priceText = if (item.unitPrice > 0L) formatRupiah(item.unitPrice) else "-"
        val subText = if (item.subtotal > 0L) formatRupiah(item.subtotal) else "-"
        if (skuMode) {
            val skuLabel = item.cleanSku.ifBlank { "Item #${idx + 1}" }
            val sizeLabel = item.cleanSize.ifBlank { "-" }
            """
            <tr>
              <td class="c">${idx + 1}</td>
              <td>${escapeHtmlText(skuLabel)}</td>
              <td class="c"><strong>${escapeHtmlText(sizeLabel)}</strong></td>
              <td class="r"><strong>${escapeHtmlText(formatNumber(item.qty))}</strong></td>
              <td class="r">${escapeHtmlText(priceText)}</td>
              <td class="r">${escapeHtmlText(subText)}</td>
            </tr>
            """.trimIndent()
        } else {
            """
            <tr>
              <td class="c">${idx + 1}</td>
              <td>${escapeHtmlText(item.category.label)}</td>
              <td class="c">${escapeHtmlText(item.bucket.shortLabel)}</td>
              <td class="r"><strong>${escapeHtmlText(formatNumber(item.qty))}</strong></td>
              <td class="r">${escapeHtmlText(priceText)}</td>
              <td class="r">${escapeHtmlText(subText)}</td>
            </tr>
            """.trimIndent()
        }
    }.joinToString("\n")

    val totalQty = items.sumOf { it.qty }
    val totalVal = items.sumOf { it.subtotal }
    val totalValText = if (totalVal > 0L) formatRupiah(totalVal) else "-"

    return """
    <!DOCTYPE html>
    <html lang="id">
    <head>
      <meta charset="UTF-8" />
      <title>$safeTitle - $safeSj</title>
      <style>
        body { font-family: sans-serif; color: #1a1f1c; padding: 20px; font-size: 12px; }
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
          <div class="doc-title">$safeTitle</div>
        </div>
        <div style="text-align:right;">
          <div><strong>No. SJ:</strong> $safeSj</div>
          <div>Tanggal: $safeDate</div>
        </div>
      </div>
      <div class="sj-box">
        <div class="meta-row"><strong>Dari:</strong> $safeSource</div>
        <div class="meta-row"><strong>Tujuan:</strong> $safeDest</div>
        ${if (safeExtra.isNotBlank()) "<div class=\"meta-row\">$safeExtra</div>" else ""}
      </div>
      <table>
        <thead>
          <tr>
            <th class="c" style="width:32px;">No</th>
            ${if (skuMode) "<th>SKU / Artikel</th><th class=\"c\" style=\"width:52px;\">Size</th>" else "<th>Kategori / Barang</th><th class=\"c\" style=\"width:64px;\">Jenis</th>"}
            <th class="r" style="width:68px;">Qty (pcs)</th>
            <th class="r" style="width:100px;">Harga Satuan</th>
            <th class="r" style="width:110px;">Subtotal</th>
          </tr>
        </thead>
        <tbody>
          $rowsHtml
          <tr class="gt">
            <td colspan="3">TOTAL (${items.size} item)</td>
            <td class="r">${escapeHtmlText(formatNumber(totalQty))}</td>
            <td class="r">-</td>
            <td class="r">${escapeHtmlText(totalValText)}</td>
          </tr>
        </tbody>
      </table>
      ${if (safeNote.isNotBlank()) "<div class=\"note\"><strong>Catatan:</strong> $safeNote</div>" else ""}
      <div class="sigs">
        <div class="sig-col">
          <div>Hormat kami,</div>
          <div class="sig-line">$safeLeftSig</div>
        </div>
        <div class="sig-col">
          <div>Diterima oleh,</div>
          <div class="sig-line">$safeRightSig</div>
        </div>
      </div>
    </body>
    </html>
    """.trimIndent()
}

// Keep a strong reference until the print job is created so WebView isn't GC'd prematurely.
private var activePrintWebView: WebView? = null

fun printSuratJalan(
    context: Context,
    title: String,
    sjNumber: String,
    dateKey: String,
    sourceLabel: String,
    destLabel: String,
    items: List<StockMovementItemDraft>,
    note: String = "",
    extraHeaderLine: String = "",
    leftSignatureLabel: String = "Pengirim / Gudang",
    rightSignatureLabel: String = "Penerima / Toko",
    hideCategory: Boolean = false
) {
    val html = buildSuratJalanPrintHtml(
        title = title,
        sjNumber = sjNumber,
        dateKey = dateKey,
        sourceLabel = sourceLabel,
        destLabel = destLabel,
        items = items,
        note = note,
        extraHeaderLine = extraHeaderLine,
        leftSignatureLabel = leftSignatureLabel,
        rightSignatureLabel = rightSignatureLabel,
        hideCategory = hideCategory
    )
    val webView = WebView(context).apply {
        settings.javaScriptEnabled = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
    }
    webView.webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

        override fun onPageFinished(view: WebView, url: String?) {
            val printManager = context.getSystemService(PrintManager::class.java)
            if (printManager != null) {
                val jobName = "IE-BE_${sjNumber.ifBlank { dateKey }}".replace(Regex("[^A-Za-z0-9_-]"), "_")
                val adapter = view.createPrintDocumentAdapter(jobName)
                printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            }
            activePrintWebView = null
        }
    }
    activePrintWebView = webView
    webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
}
