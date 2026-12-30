package com.example.data

import java.util.Locale

private const val CSV_UTF8_BOM = "\uFEFF"

data class WarehouseMonthlyStoreShippingRow(
    val storeId: String,
    val storeName: String,
    val channelLabel: String,
    val totalQty: Long,
    val totalValue: Long,
    val shipmentCount: Int,
    val sjNumbers: List<String>,
    val lastDateKey: String
)

data class WarehouseMonthlyShippingRecap(
    val monthKey: String,
    val year: Int,
    val monthIndex: Int,
    val totalShippedQty: Long,
    val totalShippedValue: Long,
    val uniqueStoreCount: Int,
    val shipmentDocCount: Int,
    val storeBreakdown: List<WarehouseMonthlyStoreShippingRow>,
    val movements: List<StockMovement>
) {
    val monthLabel: String
        get() = "${monthFullName(monthIndex)} $year"

    val isDecember: Boolean
        get() = monthIndex == 12
}

fun computeWarehouseMonthlyShippingRecaps(
    movements: List<StockMovement>,
    stores: List<StoreOutlet> = emptyList(),
    yearFilter: Int? = null
): List<WarehouseMonthlyShippingRecap> {
    val storeById = stores.associateBy { it.id.trim() }
    val storeByName = stores.associateBy { it.name.trim().lowercase(Locale.US) }

    val outboundShipments = movements.filter { mov ->
        isWarehouseMovement(mov) &&
            mov.resolvedType == MovementType.TRANSFER_OUT &&
            mov.resolvedStatus != MovementStatus.REJECTED &&
            mov.dateKey.length >= 7 &&
            (yearFilter == null || mov.dateKey.take(4).toIntOrNull() == yearFilter)
    }
    if (outboundShipments.isEmpty()) return emptyList()

    return outboundShipments
        .groupBy { it.dateKey.take(7) }
        .entries
        .sortedByDescending { it.key }
        .map { (monthKey, monthMovs) ->
            val (year, month) = parseDateKeyParts("$monthKey-01")
            val byStore = monthMovs
                .groupBy { mov ->
                    val cid = mov.counterpartStoreId.trim()
                    val cname = mov.counterpartStoreName.trim()
                    when {
                        cid.isNotEmpty() -> "ID:$cid"
                        cname.isNotEmpty() -> "NAME:${cname.lowercase(Locale.US)}"
                        else -> "UNKNOWN"
                    }
                }
                .values
                .map { storeMovs ->
                    val sample = storeMovs.first()
                    val destId = sample.counterpartStoreId.trim()
                    val destName = sample.counterpartStoreName.trim()
                        .ifBlank { storeById[destId]?.name.orEmpty() }
                        .ifBlank { destId.ifBlank { "Toko Tanpa Nama" } }
                    val matchedStore = storeById[destId]
                        ?: storeByName[destName.lowercase(Locale.US)]
                    val channelLabel = matchedStore?.resolvedChannel?.displayName
                        ?: sample.channel.takeIf { it.isNotBlank() }?.let { raw ->
                            SalesChannel.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }?.displayName ?: raw
                        }
                        ?: "Toko"
                    val sjList = storeMovs
                        .mapNotNull { it.resolvedReferenceNo.trim().takeIf { ref -> ref.isNotEmpty() } }
                        .distinct()
                        .sorted()
                    val docKeys = storeMovs
                        .map { mov -> mov.resolvedReferenceNo.trim().ifBlank { mov.id } }
                        .distinct()
                    WarehouseMonthlyStoreShippingRow(
                        storeId = destId.ifBlank { matchedStore?.id.orEmpty() },
                        storeName = destName,
                        channelLabel = channelLabel,
                        totalQty = storeMovs.sumOf { it.qty },
                        totalValue = storeMovs.sumOf { it.subtotal },
                        shipmentCount = docKeys.size,
                        sjNumbers = sjList,
                        lastDateKey = storeMovs.maxOfOrNull { it.dateKey }.orEmpty()
                    )
                }
                .sortedWith(
                    compareByDescending<WarehouseMonthlyStoreShippingRow> { it.totalQty }
                        .thenBy { it.storeName.lowercase(Locale.US) }
                )

            val allDocKeys = monthMovs
                .map { mov -> mov.resolvedReferenceNo.trim().ifBlank { mov.id } }
                .distinct()

            WarehouseMonthlyShippingRecap(
                monthKey = monthKey,
                year = year,
                monthIndex = month,
                totalShippedQty = monthMovs.sumOf { it.qty },
                totalShippedValue = monthMovs.sumOf { it.subtotal },
                uniqueStoreCount = byStore.size,
                shipmentDocCount = allDocKeys.size,
                storeBreakdown = byStore,
                movements = monthMovs.sortedWith(
                    compareByDescending<StockMovement> { it.dateKey }
                        .thenBy { it.counterpartStoreName.lowercase(Locale.US) }
                )
            )
        }
}

fun resolveDefaultRecapMonth(
    recaps: List<WarehouseMonthlyShippingRecap>,
    preferredYear: Int = SPG_LOCKED_YEAR
): String {
    val decPreferred = "$preferredYear-12"
    if (recaps.any { it.monthKey == decPreferred }) return decPreferred
    recaps.firstOrNull { it.isDecember }?.let { return it.monthKey }
    val currentMonth = todayDateKey().take(7)
    if (recaps.any { it.monthKey == currentMonth }) return currentMonth
    return recaps.firstOrNull()?.monthKey ?: decPreferred
}

fun buildMonthlyShippingFileName(selectedMonthKey: String, isExcel: Boolean): String {
    val suffix = if (selectedMonthKey.isBlank()) "semua_bulan" else selectedMonthKey.replace("-", "_")
    val ext = if (isExcel) "xls" else "csv"
    return "rekap_pengiriman_gudang_$suffix.$ext"
}

private fun sanitizeCsvCell(raw: String): String {
    val clean = raw.replace("\r", " ").replace("\n", " ")
    val neutralized = if (clean.isNotEmpty() && clean[0] in charArrayOf('=', '+', '-', '@', '\t')) {
        "'$clean"
    } else {
        clean
    }
    return if (neutralized.contains(',') || neutralized.contains('"')) {
        "\"${neutralized.replace("\"", "\"\"")}\""
    } else {
        neutralized
    }
}

fun buildMonthlyShippingCsv(
    recaps: List<WarehouseMonthlyShippingRecap>,
    selectedMonthKey: String = ""
): String {
    val targetRecaps = if (selectedMonthKey.isBlank()) {
        recaps
    } else {
        recaps.filter { it.monthKey == selectedMonthKey }
    }
    val sb = StringBuilder()
    sb.append(CSV_UTF8_BOM)
    sb.appendLine("REKAPITULASI PENGIRIMAN BULANAN GUDANG HO")
    val periodLabel = if (selectedMonthKey.isBlank()) {
        "Semua Periode"
    } else {
        val (y, m) = parseDateKeyParts("$selectedMonthKey-01")
        "${monthFullName(m)} $y"
    }
    sb.appendLine("Periode,${sanitizeCsvCell(periodLabel)}")
    sb.appendLine()

    // Section 1: Summary per month
    sb.appendLine("RINGKASAN PER BULAN")
    sb.appendLine("BULAN,KODE BULAN,TOTAL KIRIM (PCS),JUMLAH TOKO TUJUAN,JUMLAH SURAT JALAN,TOTAL NILAI (RP)")
    targetRecaps.forEach { recap ->
        sb.appendLine(
            listOf(
                sanitizeCsvCell(recap.monthLabel),
                sanitizeCsvCell(recap.monthKey),
                recap.totalShippedQty.toString(),
                recap.uniqueStoreCount.toString(),
                recap.shipmentDocCount.toString(),
                recap.totalShippedValue.toString()
            ).joinToString(",")
        )
    }
    sb.appendLine(
        listOf(
            "TOTAL",
            "",
            targetRecaps.sumOf { it.totalShippedQty }.toString(),
            targetRecaps.flatMap { r -> r.storeBreakdown.map { it.storeId.ifBlank { it.storeName } } }.distinct().size.toString(),
            targetRecaps.sumOf { it.shipmentDocCount }.toString(),
            targetRecaps.sumOf { it.totalShippedValue }.toString()
        ).joinToString(",")
    )
    sb.appendLine()

    // Section 2: Store breakdown
    sb.appendLine("RINCIAN PER TOKO TUJUAN")
    sb.appendLine("BULAN,ID TOKO,NAMA TOKO TUJUAN,GRUP,TOTAL KIRIM (PCS),JUMLAH SJ,TOTAL NILAI (RP),TANGGAL TERAKHIR,DAFTAR NO SJ")
    targetRecaps.forEach { recap ->
        recap.storeBreakdown.forEach { row ->
            sb.appendLine(
                listOf(
                    sanitizeCsvCell(recap.monthLabel),
                    sanitizeCsvCell(row.storeId),
                    sanitizeCsvCell(row.storeName),
                    sanitizeCsvCell(row.channelLabel),
                    row.totalQty.toString(),
                    row.shipmentCount.toString(),
                    row.totalValue.toString(),
                    sanitizeCsvCell(row.lastDateKey),
                    sanitizeCsvCell(row.sjNumbers.joinToString(" | "))
                ).joinToString(",")
            )
        }
    }
    sb.appendLine()

    // Section 3: Detailed shipment lines
    sb.appendLine("DETAIL PENGIRIMAN BARANG")
    sb.appendLine("TANGGAL,NO SJ,ID TOKO TUJUAN,NAMA TOKO TUJUAN,SKU / ARTIKEL,SIZE,QTY (PCS),HARGA SATUAN (RP),SUBTOTAL (RP),STATUS,CATATAN,OLEH")
    targetRecaps.forEach { recap ->
        recap.movements.forEach { mov ->
            sb.appendLine(
                listOf(
                    sanitizeCsvCell(mov.dateKey),
                    sanitizeCsvCell(mov.resolvedReferenceNo),
                    sanitizeCsvCell(mov.counterpartStoreId),
                    sanitizeCsvCell(mov.counterpartStoreName),
                    sanitizeCsvCell(mov.sku.trim().ifBlank { "-" }),
                    sanitizeCsvCell(mov.resolvedSizeLabel.ifBlank { "-" }),
                    mov.qty.toString(),
                    mov.unitPrice.toString(),
                    mov.subtotal.toString(),
                    sanitizeCsvCell(mov.resolvedStatus.label),
                    sanitizeCsvCell(stripManualRefPrefix(mov.note)),
                    sanitizeCsvCell(mov.submittedByEmail)
                ).joinToString(",")
            )
        }
    }
    return sb.toString()
}

private fun escapeXml(raw: String): String = buildString(raw.length) {
    raw.forEach { ch ->
        when (ch) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> if (ch.code >= 0x20 || ch == '\n' || ch == '\r' || ch == '\t') append(ch)
        }
    }
}

private fun xmlStringCell(value: String, styleId: String = "Default"): String =
    "<Cell ss:StyleID=\"$styleId\"><Data ss:Type=\"String\">${escapeXml(value)}</Data></Cell>"

private fun xmlNumberCell(value: Long, styleId: String = "Number"): String =
    "<Cell ss:StyleID=\"$styleId\"><Data ss:Type=\"Number\">$value</Data></Cell>"

fun buildMonthlyShippingExcelXml(
    recaps: List<WarehouseMonthlyShippingRecap>,
    selectedMonthKey: String = ""
): String {
    val targetRecaps = if (selectedMonthKey.isBlank()) {
        recaps
    } else {
        recaps.filter { it.monthKey == selectedMonthKey }
    }
    val sb = StringBuilder()
    sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
    sb.appendLine("""<?mso-application progid="Excel.Sheet"?>""")
    sb.appendLine(
        """<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:o="urn:schemas-microsoft-com:office:office" xmlns:x="urn:schemas-microsoft-com:office:excel" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">"""
    )
    sb.appendLine(
        """
        <Styles>
          <Style ss:ID="Default" ss:Name="Normal"><Alignment ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10"/></Style>
          <Style ss:ID="Header"><Alignment ss:Vertical="Center" ss:Horizontal="Center"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1" ss:Color="#FFFFFF"/><Interior ss:Color="#1E40AF" ss:Pattern="Solid"/></Style>
          <Style ss:ID="Total"><Alignment ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1"/><Interior ss:Color="#DBEAFE" ss:Pattern="Solid"/></Style>
          <Style ss:ID="TotalNum"><Alignment ss:Vertical="Center" ss:Horizontal="Right"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1"/><Interior ss:Color="#DBEAFE" ss:Pattern="Solid"/><NumberFormat ss:Format="#,##0"/></Style>
          <Style ss:ID="Number"><Alignment ss:Vertical="Center" ss:Horizontal="Right"/><Font ss:FontName="Calibri" ss:Size="10"/><NumberFormat ss:Format="#,##0"/></Style>
        </Styles>
        """.trimIndent()
    )

    // Sheet 1: Rekap Bulanan
    sb.appendLine("""<Worksheet ss:Name="Rekap Bulanan"><Table>""")
    sb.append("<Row>")
    listOf("Bulan", "Kode Bulan", "Total Kirim (pcs)", "Jumlah Toko Tujuan", "Jumlah Surat Jalan", "Total Nilai (Rp)")
        .forEach { sb.append(xmlStringCell(it, "Header")) }
    sb.appendLine("</Row>")
    targetRecaps.forEach { recap ->
        sb.append("<Row>")
        sb.append(xmlStringCell(recap.monthLabel))
        sb.append(xmlStringCell(recap.monthKey))
        sb.append(xmlNumberCell(recap.totalShippedQty))
        sb.append(xmlNumberCell(recap.uniqueStoreCount.toLong()))
        sb.append(xmlNumberCell(recap.shipmentDocCount.toLong()))
        sb.append(xmlNumberCell(recap.totalShippedValue))
        sb.appendLine("</Row>")
    }
    val distinctTotalStores = targetRecaps
        .flatMap { r -> r.storeBreakdown.map { it.storeId.ifBlank { it.storeName } } }
        .distinct()
        .size
        .toLong()
    sb.append("<Row>")
    sb.append(xmlStringCell("TOTAL", "Total"))
    sb.append(xmlStringCell("", "Total"))
    sb.append(xmlNumberCell(targetRecaps.sumOf { it.totalShippedQty }, "TotalNum"))
    sb.append(xmlNumberCell(distinctTotalStores, "TotalNum"))
    sb.append(xmlNumberCell(targetRecaps.sumOf { it.shipmentDocCount.toLong() }, "TotalNum"))
    sb.append(xmlNumberCell(targetRecaps.sumOf { it.totalShippedValue }, "TotalNum"))
    sb.appendLine("</Row>")
    sb.appendLine("</Table></Worksheet>")

    // Sheet 2: Rekap Per Toko
    sb.appendLine("""<Worksheet ss:Name="Rekap Per Toko"><Table>""")
    sb.append("<Row>")
    listOf("Bulan", "ID Toko", "Nama Toko Tujuan", "Grup", "Total Kirim (pcs)", "Jumlah SJ", "Total Nilai (Rp)", "Tgl Terakhir", "Daftar No. SJ")
        .forEach { sb.append(xmlStringCell(it, "Header")) }
    sb.appendLine("</Row>")
    targetRecaps.forEach { recap ->
        recap.storeBreakdown.forEach { row ->
            sb.append("<Row>")
            sb.append(xmlStringCell(recap.monthLabel))
            sb.append(xmlStringCell(row.storeId))
            sb.append(xmlStringCell(row.storeName))
            sb.append(xmlStringCell(row.channelLabel))
            sb.append(xmlNumberCell(row.totalQty))
            sb.append(xmlNumberCell(row.shipmentCount.toLong()))
            sb.append(xmlNumberCell(row.totalValue))
            sb.append(xmlStringCell(row.lastDateKey))
            sb.append(xmlStringCell(row.sjNumbers.joinToString(", ")))
            sb.appendLine("</Row>")
        }
    }
    sb.appendLine("</Table></Worksheet>")

    // Sheet 3: Detail Pengiriman
    sb.appendLine("""<Worksheet ss:Name="Detail Pengiriman"><Table>""")
    sb.append("<Row>")
    listOf("Tanggal", "No. SJ", "ID Toko Tujuan", "Nama Toko Tujuan", "SKU / Artikel", "Size", "Qty (pcs)", "Harga Satuan", "Subtotal", "Status", "Catatan", "Oleh")
        .forEach { sb.append(xmlStringCell(it, "Header")) }
    sb.appendLine("</Row>")
    targetRecaps.forEach { recap ->
        recap.movements.forEach { mov ->
            sb.append("<Row>")
            sb.append(xmlStringCell(mov.dateKey))
            sb.append(xmlStringCell(mov.resolvedReferenceNo))
            sb.append(xmlStringCell(mov.counterpartStoreId))
            sb.append(xmlStringCell(mov.counterpartStoreName))
            sb.append(xmlStringCell(mov.sku.trim().ifBlank { "-" }))
            sb.append(xmlStringCell(mov.resolvedSizeLabel.ifBlank { "-" }))
            sb.append(xmlNumberCell(mov.qty))
            sb.append(xmlNumberCell(mov.unitPrice))
            sb.append(xmlNumberCell(mov.subtotal))
            sb.append(xmlStringCell(mov.resolvedStatus.label))
            sb.append(xmlStringCell(stripManualRefPrefix(mov.note)))
            sb.append(xmlStringCell(mov.submittedByEmail))
            sb.appendLine("</Row>")
        }
    }
    sb.appendLine("</Table></Worksheet>")
    sb.appendLine("</Workbook>")
    return sb.toString()
}
