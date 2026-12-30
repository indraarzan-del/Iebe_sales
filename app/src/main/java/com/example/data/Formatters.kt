package com.example.data

import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val indonesiaLocale = Locale.forLanguageTag("id-ID")

fun formatRupiah(amount: Long): String {
    val formatter = NumberFormat.getNumberInstance(indonesiaLocale)
    val prefix = if (amount < 0) "-Rp " else "Rp "
    return "$prefix${formatter.format(kotlin.math.abs(amount))}"
}

fun formatNumber(value: Long): String {
    return NumberFormat.getNumberInstance(indonesiaLocale).format(value)
}

fun formatCompactRupiah(amount: Long): String {
    val absAmount = kotlin.math.abs(amount)
    val sign = if (amount < 0) "-" else ""
    return when {
        absAmount >= 1_000_000_000L -> "${sign}${String.format(indonesiaLocale, "%.2f", absAmount / 1_000_000_000.0)} M"
        absAmount >= 1_000_000L -> "${sign}${String.format(indonesiaLocale, "%.1f", absAmount / 1_000_000.0)} jt"
        absAmount >= 1_000L -> "${sign}${String.format(indonesiaLocale, "%.0f", absAmount / 1_000.0)} rb"
        else -> "${sign}$absAmount"
    }
}

fun formatPercent(value: Double?): String {
    if (value == null) return "-"
    val sign = if (value > 0) "+" else ""
    return "$sign${String.format(indonesiaLocale, "%.2f", value)}%"
}

fun monthShortName(monthIndex: Long): String = when (monthIndex.toInt()) {
    1 -> "Jan"
    2 -> "Feb"
    3 -> "Mar"
    4 -> "Apr"
    5 -> "Mei"
    6 -> "Jun"
    7 -> "Jul"
    8 -> "Agu"
    9 -> "Sep"
    10 -> "Okt"
    11 -> "Nov"
    12 -> "Des"
    else -> "-"
}

val CALENDAR_MONTHS = listOf(
    1L to "JANUARI",
    2L to "FEBRUARI",
    3L to "MARET",
    4L to "APRIL",
    5L to "MEI",
    6L to "JUNI",
    7L to "JULI",
    8L to "AGUSTUS",
    9L to "SEPTEMBER",
    10L to "OKTOBER",
    11L to "NOVEMBER",
    12L to "DESEMBER"
)

fun monthFullName(monthIndex: Int): String =
    CALENDAR_MONTHS.firstOrNull { it.first.toInt() == monthIndex }?.second ?: "JANUARI"

fun buildDisplayMonthlyRows(
    channel: SalesChannel,
    storedRows: List<MonthlySheetRow>
): List<MonthlySheetRow> {
    val byMonth = storedRows
        .filter { it.resolvedChannel == channel }
        .associateBy { it.monthIndex }
    return CALENDAR_MONTHS.map { (idx, name) ->
        byMonth[idx] ?: MonthlySheetRow(
            id = "${channel.name.lowercase(Locale.US)}_${idx.toString().padStart(2, '0')}",
            channel = channel.name,
            monthIndex = idx,
            monthName = name
        )
    }
}

fun buildMonthlyRowsFromDailyEntries(
    entries: List<DailySaleEntry>
): List<MonthlySheetRow> {
    if (entries.isEmpty()) return emptyList()
    val grouped = entries.groupBy { it.resolvedChannel to it.monthIndex }
    return SalesChannel.entries.flatMap { channel ->
        CALENDAR_MONTHS.map { (monthIdx, monthName) ->
            val monthEntries = grouped[channel to monthIdx].orEmpty()
            val e24 = monthEntries.filter { it.year == 2024L }
            val e25 = monthEntries.filter { it.year == 2025L }
            val e26 = monthEntries.filter { it.year == 2026L }
            val e27 = monthEntries.filter { it.year == 2027L }
            MonthlySheetRow(
                id = "${channel.name.lowercase(Locale.US)}_${monthIdx.toString().padStart(2, '0')}",
                channel = channel.name,
                monthIndex = monthIdx,
                monthName = monthName,
                qty2024 = e24.sumOf { it.qty },
                rev2024 = e24.sumOf { it.revenue },
                qty2025 = e25.sumOf { it.qty },
                rev2025 = e25.sumOf { it.revenue },
                qty2026 = e26.sumOf { it.qty },
                rev2026 = e26.sumOf { it.revenue },
                qty2027 = e27.sumOf { it.qty },
                rev2027 = e27.sumOf { it.revenue },
                tag2025 = if (e25.isNotEmpty() && e25.all { it.resolvedStatus == EntryStatus.PRJ }) "PRJ" else "",
                tag2026 = if (e26.isNotEmpty() && e26.all { it.resolvedStatus == EntryStatus.PRJ }) "PRJ" else ""
            )
        }
    }
}

fun todayDateKey(): String = dateKeyFromDate(Date())

fun dateKeyFromDate(date: Date): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)

fun parseDateKeyParts(dateKey: String): Pair<Int, Int> {
    val parts = dateKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(2024, 2030) ?: 2026
    val month = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: 12
    return year to month
}

fun formatDateDisplay(dateKey: String): String {
    return try {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey) ?: return dateKey
        SimpleDateFormat("d MMM yyyy", indonesiaLocale).format(date)
    } catch (_: Exception) {
        dateKey
    }
}

fun formatDateTime(timestamp: Timestamp?): String {
    if (timestamp == null) return "-"
    return SimpleDateFormat("d MMM yyyy, HH:mm", indonesiaLocale).format(timestamp.toDate())
}

fun parseLongInput(raw: String, max: Long = 1_000_000_000_000L): Long {
    val digits = raw.filter { it.isDigit() }
    return digits.toLongOrNull()?.coerceIn(0L, max) ?: 0L
}

fun computeChannelTotals(rows: List<MonthlySheetRow>): ChannelTotals {
    return ChannelTotals(
        qty2024 = rows.sumOf { it.qty2024 },
        rev2024 = rows.sumOf { it.rev2024 },
        qty2025 = rows.sumOf { it.qty2025 },
        rev2025 = rows.sumOf { it.rev2025 },
        qty2026 = rows.sumOf { it.qty2026 },
        rev2026 = rows.sumOf { it.rev2026 },
        qty2027 = rows.sumOf { it.qty2027 },
        rev2027 = rows.sumOf { it.rev2027 }
    )
}

fun computeMoMPercent(
    rows: List<MonthlySheetRow>,
    monthIndex: Long,
    year: Int = 2026,
    minMonthIndex: Long = 1L
): Double? {
    if (monthIndex < minMonthIndex) return null
    val current = rows.firstOrNull { it.monthIndex == monthIndex } ?: return null
    val prev = rows.firstOrNull { it.monthIndex == monthIndex - 1 } ?: return null
    val curRev = current.revForYear(year)
    val prevRev = prev.revForYear(year)
    return if (prevRev > 0L && curRev > 0L) {
        ((curRev - prevRev).toDouble() / prevRev.toDouble()) * 100.0
    } else null
}

fun formatTurnoverPercent(value: Double?): String {
    if (value == null) return "-"
    return "${String.format(indonesiaLocale, "%.1f", value)}%"
}

data class MonthlyAverageStats(
    val activeMonths2024: Int = 0,
    val avgQty2024: Long = 0L,
    val avgRev2024: Long = 0L,
    val activeMonths2025: Int = 0,
    val avgQty2025: Long = 0L,
    val avgRev2025: Long = 0L,
    val activeMonths2026: Int = 0,
    val avgQty2026: Long = 0L,
    val avgRev2026: Long = 0L,
    val activeMonths2027: Int = 0,
    val avgQty2027: Long = 0L,
    val avgRev2027: Long = 0L
) {
    fun avgRevForYear(year: Int): Long = when (year) {
        2024 -> avgRev2024
        2025 -> avgRev2025
        2026 -> avgRev2026
        2027 -> avgRev2027
        else -> 0L
    }

    fun avgQtyForYear(year: Int): Long = when (year) {
        2024 -> avgQty2024
        2025 -> avgQty2025
        2026 -> avgQty2026
        2027 -> avgQty2027
        else -> 0L
    }

    fun activeMonthsForYear(year: Int): Int = when (year) {
        2024 -> activeMonths2024
        2025 -> activeMonths2025
        2026 -> activeMonths2026
        2027 -> activeMonths2027
        else -> 0
    }
}

fun computeMonthlyAverage(rows: List<MonthlySheetRow>): MonthlyAverageStats {
    val byMonth = rows.groupBy { it.monthIndex }
    fun avgFor(selectorQty: (List<MonthlySheetRow>) -> Long, selectorRev: (List<MonthlySheetRow>) -> Long): Triple<Int, Long, Long> {
        val monthTotals = byMonth.values.map { list -> selectorQty(list) to selectorRev(list) }
            .filter { (q, r) -> q > 0L || r > 0L }
        val count = monthTotals.size
        if (count == 0) return Triple(0, 0L, 0L)
        val totalQ = monthTotals.sumOf { it.first }
        val totalR = monthTotals.sumOf { it.second }
        return Triple(count, totalQ / count, totalR / count)
    }
    val (c24, q24, r24) = avgFor({ it.sumOf { r -> r.qty2024 } }, { it.sumOf { r -> r.rev2024 } })
    val (c25, q25, r25) = avgFor({ it.sumOf { r -> r.qty2025 } }, { it.sumOf { r -> r.rev2025 } })
    val (c26, q26, r26) = avgFor({ it.sumOf { r -> r.qty2026 } }, { it.sumOf { r -> r.rev2026 } })
    val (c27, q27, r27) = avgFor({ it.sumOf { r -> r.qty2027 } }, { it.sumOf { r -> r.rev2027 } })
    return MonthlyAverageStats(
        activeMonths2024 = c24, avgQty2024 = q24, avgRev2024 = r24,
        activeMonths2025 = c25, avgQty2025 = q25, avgRev2025 = r25,
        activeMonths2026 = c26, avgQty2026 = q26, avgRev2026 = r26,
        activeMonths2027 = c27, avgQty2027 = q27, avgRev2027 = r27
    )
}

fun buildSheetCsvText(
    channel: SalesChannel,
    rows: List<MonthlySheetRow>,
    note: String,
    stockRollups: List<MonthlyStockRollup> = emptyList(),
    stockTotals: MonthlyStockTotals? = null
): String {
    val sb = StringBuilder()
    val isMatahari = channel == SalesChannel.MATAHARI
    val growthHeader = if (isMatahari) "MoM" else "25/26"
    val stockByMonth = stockRollups.associateBy { it.monthIndex }
    val includeStockCols = stockRollups.isNotEmpty()
    val stockHeader = if (includeStockCols) ",STOK AWAL,BARANG MASUK,RETUR,STOK AKHIR,TURNOVER" else ""
    sb.appendLine("${channel.displayName},MONTH,QTY 2024,REVENUE 2024,QTY 2025,REVENUE 2025,QTY 2026,REVENUE 2026,QTY 2027,REVENUE 2027,24/25,$growthHeader,26/27$stockHeader")
    val sorted = rows.sortedBy { it.monthIndex }
    sorted.forEach { row ->
        val g2 = if (isMatahari) formatPercent(computeMoMPercent(sorted, row.monthIndex, 2026, minMonthIndex = 6L)) else formatPercent(row.growth25To26)
        val rev25Cell = if (row.tag2025.isNotBlank() && row.rev2025 == 0L) row.tag2025 else row.rev2025.toString()
        val stockSuffix = if (includeStockCols) {
            val sr = stockByMonth[row.monthIndex]
            if (sr != null && sr.hasActivity) {
                ",${sr.stokAwal},${sr.barangMasuk},${sr.retur},${sr.stokAkhir},${formatTurnoverPercent(sr.turnoverPct)}"
            } else {
                ",-,-,-,-,-"
            }
        } else ""
        sb.appendLine(",${row.monthName},${row.qty2024},${row.rev2024},${row.qty2025},$rev25Cell,${row.qty2026},${row.rev2026},${row.qty2027},${row.rev2027},${formatPercent(row.growth24To25)},$g2,${formatPercent(row.growth26To27)}$stockSuffix")
    }
    val gt = computeChannelTotals(sorted)
    val avg = computeMonthlyAverage(sorted)
    val gtStockSuffix = if (includeStockCols && stockTotals != null) {
        ",${stockTotals.stokAwal},${stockTotals.barangMasuk},${stockTotals.retur},${stockTotals.stokAkhir},${formatTurnoverPercent(stockTotals.turnoverPct)}"
    } else if (includeStockCols) {
        ",-,-,-,-,-"
    } else ""
    val emptyStockSuffix = if (includeStockCols) ",-,-,-,-,-" else ""
    sb.appendLine(",GT,${gt.qty2024},${gt.rev2024},${gt.qty2025},${gt.rev2025},${gt.qty2026},${gt.rev2026},${gt.qty2027},${gt.rev2027},${formatPercent(gt.growth24To25)},${formatPercent(gt.growth25To26)},${formatPercent(gt.growth26To27)}$gtStockSuffix")
    sb.appendLine(",RATA2/BLN,${avg.avgQty2024},${avg.avgRev2024},${avg.avgQty2025},${avg.avgRev2025},${avg.avgQty2026},${avg.avgRev2026},${avg.avgQty2027},${avg.avgRev2027},-,-,-$emptyStockSuffix")
    if (note.isNotBlank()) {
        sb.appendLine()
        sb.appendLine("Catatan: $note")
    }
    return sb.toString()
}

fun buildStockRecapCsvText(
    channel: SalesChannel,
    rows: List<StoreCategoryStockRow>,
    categories: List<ProductCategory>
): String {
    val sb = StringBuilder()
    val headerCols = buildList {
        add("TOKO / CABANG")
        add("ID")
        categories.forEach { add(it.label) }
        add("TOTAL STOK")
    }
    sb.appendLine(headerCols.joinToString(","))
    rows.forEach { row ->
        val safeName = "\"${row.store.name.replace("\"", "\"\"")}\""
        val lineCols = buildList {
            add(safeName)
            add(row.store.id)
            categories.forEach { cat -> add(row.remainingFor(cat).toString()) }
            add(row.totalFor(categories).toString())
        }
        sb.appendLine(lineCols.joinToString(","))
    }
    val gtCols = buildList {
        add("GT (GRAND TOTAL)")
        add("")
        categories.forEach { cat -> add(rows.sumOf { it.remainingFor(cat) }.toString()) }
        add(rows.sumOf { it.totalFor(categories) }.toString())
    }
    sb.appendLine(gtCols.joinToString(","))
    sb.appendLine()
    sb.appendLine("Grup,${channel.displayName}")
    sb.appendLine("Jumlah Cabang,${rows.size}")
    return sb.toString()
}

fun buildStorePerformanceCsvText(
    rows: List<StorePerformanceRow>,
    groupFilter: ChannelFilter,
    indicatorFilter: StorePerformanceIndicator?,
    year: Int = 2026
): String {
    val sb = StringBuilder()
    sb.appendLine("TOKO / CABANG,GRUP,INDIKATOR,STOK SP,STOK 1H,STOK COUNTER,BARANG BARU,TOTAL QUANTITY,STOK REGULER,OMZET DES $year,BULAN SAMA THN LALU*,RATA-RATA OMSET/BLN ($year),OKT $year,NOV $year,DES $year")
    rows.forEach { row ->
        val safeName = "\"${row.store.name.replace("\"", "\"\"")}\""
        sb.appendLine(
            "$safeName,${row.store.resolvedChannel.displayName},${row.indicator.shortLabel}," +
                "${row.stokSp},${row.stok1H},${row.stokCounter},${row.barangBaru},${row.totalQuantity}," +
                "${row.stokReguler},${row.decRevenue},${row.sameMonthLastYearRevenue},${row.monthlyAverageRevenue}," +
                "${row.octRevenue},${row.novRevenue},${row.decRevenue}"
        )
    }
    sb.appendLine(
        "GT (${rows.size} Toko),${groupFilter.label},${indicatorFilter?.shortLabel ?: "Semua"}," +
            "${rows.sumOf { it.stokSp }},${rows.sumOf { it.stok1H }},${rows.sumOf { it.stokCounter }}," +
            "${rows.sumOf { it.barangBaru }},${rows.sumOf { it.totalQuantity }},${rows.sumOf { it.stokReguler }}," +
            "${rows.sumOf { it.decRevenue }},${rows.sumOf { it.sameMonthLastYearRevenue }}," +
            "${rows.sumOf { it.monthlyAverageRevenue }},${rows.sumOf { it.octRevenue }}," +
            "${rows.sumOf { it.novRevenue }},${rows.sumOf { it.decRevenue }}"
    )
    sb.appendLine()
    sb.appendLine("Catatan: *Bulan Sama Thn Lalu diambil dari penjualan Desember ${year - 1}.")
    sb.appendLine("Perbandingan: RAMAYANA dkk = YoY · MATAHARI = MoM (mulai Juni $year).")
    return sb.toString()
}

fun buildDailyRecapShareText(
    storeReportTitle: String,
    dateKey: String,
    entries: List<DailySaleEntry>,
    stores: List<StoreOutlet>,
    stockMovements: List<StockMovement> = emptyList()
): String {
    val sb = StringBuilder()
    val dayEntries = entries.filter { it.dateKey == dateKey }
    val activeStores = stores.filter { it.active }

    sb.appendLine("*REKAP PENJUALAN HARIAN*")
    sb.appendLine(storeReportTitle)
    sb.appendLine("Tanggal: ${formatDateDisplay(dateKey)}")
    sb.appendLine("------------------------")

    if (dayEntries.isEmpty()) {
        sb.appendLine("Belum ada laporan penjualan masuk pada tanggal ini.")
    } else {
        SalesChannel.entries.forEach { channel ->
            val chanEntries = dayEntries.filter { it.resolvedChannel == channel }
            if (chanEntries.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("*${channel.displayName}*")
                chanEntries.sortedBy { it.storeName.ifBlank { "zzz" }.lowercase(indonesiaLocale) }.forEach { e ->
                    val label = e.storeName.ifBlank { e.resolvedChannel.displayName }
                    val spgPart = if (e.spgName.isNotBlank()) " (SPG: ${e.spgName})" else ""
                    val prjPart = if (e.resolvedStatus == EntryStatus.PRJ) " [PRJ]" else ""
                    val catPart = " [${e.resolvedCategory.label}]"
                    sb.appendLine("• $label$catPart$spgPart$prjPart")
                    if (e.unitPrice > 0L || e.discountAmount > 0L) {
                        val subtotal = if (e.unitPrice > 0L && e.qty > 0L) e.unitPrice * e.qty else e.revenue + e.discountAmount
                        sb.appendLine("  Qty: ${formatNumber(e.qty)} pcs × ${formatRupiah(if (e.unitPrice > 0L) e.unitPrice else subtotal)} = ${formatRupiah(subtotal)}")
                        if (e.discountAmount > 0L) {
                            val discTag = if (e.discountLabel.isNotBlank()) " (${e.discountLabel})" else ""
                            sb.appendLine("  Diskon$discTag: -${formatRupiah(e.discountAmount)}")
                        }
                        sb.appendLine("  Setelah Diskon: ${formatRupiah(e.revenue)}")
                    } else {
                        sb.appendLine("  Qty: ${formatNumber(e.qty)} pcs | Omzet: ${formatRupiah(e.revenue)} | ASP: ${formatRupiah(e.asp)}")
                    }
                    if (e.note.isNotBlank()) {
                        sb.appendLine("  Catatan: ${e.note}")
                    }
                }
                val subQty = chanEntries.sumOf { it.qty }
                val subDisc = chanEntries.sumOf { it.discountAmount }
                val subRev = chanEntries.sumOf { it.revenue }
                val discNote = if (subDisc > 0L) " · Diskon -${formatRupiah(subDisc)}" else ""
                sb.appendLine("  Subtotal ${channel.shortName}: ${formatNumber(subQty)} pcs$discNote · Bersih ${formatRupiah(subRev)}")
            }
        }

        val totalQty = dayEntries.sumOf { it.qty }
        val totalDisc = dayEntries.sumOf { it.discountAmount }
        val totalRev = dayEntries.sumOf { it.revenue }
        val totalAsp = if (totalQty > 0L) totalRev / totalQty else 0L
        sb.appendLine()
        sb.appendLine("------------------------")
        sb.appendLine("*TOTAL KESELURUHAN*")
        sb.appendLine("Qty: ${formatNumber(totalQty)} pcs")
        if (totalDisc > 0L) {
            sb.appendLine("Total Diskon: -${formatRupiah(totalDisc)}")
        }
        sb.appendLine("Total Setelah Diskon: ${formatRupiah(totalRev)}")
        sb.appendLine("ASP: ${formatRupiah(totalAsp)}")
        sb.appendLine()
        sb.appendLine("*RINGKASAN KATEGORI HARI INI*")
        ProductCategory.entries.forEach { cat ->
            val catEntries = dayEntries.filter { it.resolvedCategory == cat }
            if (catEntries.isNotEmpty()) {
                sb.appendLine("- ${cat.label}: ${formatNumber(catEntries.sumOf { it.qty })} pcs · ${formatRupiah(catEntries.sumOf { it.revenue })}")
            }
        }
    }

    val snapshots = activeStores.map { computeStoreStockSnapshot(it, entries, stockMovements) }
    val totalInitReg = snapshots.sumOf { it.initReg }
    val totalInitNew = snapshots.sumOf { it.initNew }
    val totalInit = totalInitReg + totalInitNew
    val totalInNew = snapshots.sumOf { it.inNew }
    val totalInReg = snapshots.sumOf { it.inReg }
    val totalTrIn = snapshots.sumOf { it.trInTotal }
    val totalTrOut = snapshots.sumOf { it.trOutTotal }
    val totalRetNew = snapshots.sumOf { it.retNew }
    val totalRetOld = snapshots.sumOf { it.retOld }
    val totalSoldReg = snapshots.sumOf { it.soldReg }
    val totalSoldNew = snapshots.sumOf { it.soldNew }
    val totalRemReg = snapshots.sumOf { it.remainingReg }
    val totalRemNew = snapshots.sumOf { it.remainingNew }
    val totalEnd = snapshots.sumOf { it.remainingTotal }
    val totalTarget = activeStores.sumOf { it.targetRevenue }
    val totalActual = snapshots.sumOf { it.soldRev }

    if (totalInit > 0L || stockMovements.isNotEmpty() || totalSoldReg > 0L || totalSoldNew > 0L || totalTarget > 0L) {
        sb.appendLine()
        sb.appendLine("*RINGKASAN STOK & TARGET*")
        sb.appendLine("Reguler (Lama): Awal ${formatNumber(totalInitReg)} · Jual ${formatNumber(totalSoldReg)} · *Sisa ${formatNumber(totalRemReg)}*")
        sb.appendLine("Barang Baru: Awal ${formatNumber(totalInitNew)} · Jual ${formatNumber(totalSoldNew)} · *Sisa ${formatNumber(totalRemNew)}*")
        sb.appendLine("+Baru: ${formatNumber(totalInNew)} | +Reg: ${formatNumber(totalInReg)} | +Mutasi: ${formatNumber(totalTrIn)} | -Mutasi: ${formatNumber(totalTrOut)}")
        sb.appendLine("-RetBaru: ${formatNumber(totalRetNew)} | -RetLama: ${formatNumber(totalRetOld)} | *Stok Akhir: ${formatNumber(totalEnd)}*")
        if (totalTarget > 0L) {
            val ach = (totalActual.toDouble() / totalTarget.toDouble()) * 100.0
            sb.appendLine("Target: ${formatRupiah(totalTarget)} | Aktual: ${formatRupiah(totalActual)} (${String.format(indonesiaLocale, "%.1f", ach)}%)")
        }
    }

    val dayMovements = stockMovements.filter { it.dateKey == dateKey }
    if (dayMovements.isNotEmpty()) {
        sb.appendLine()
        sb.appendLine("*TERIMA GUDANG / MUTASI / RETUR (NO. SJ)*")
        dayMovements.forEach { mov ->
            val (sj, extra) = splitSjAndNote(mov.note)
            val sjPart = if (sj.isNotBlank()) "[$sj] " else ""
            val pairPart = if (mov.counterpartStoreName.isNotBlank()) {
                val dir = if (mov.resolvedType == MovementType.TRANSFER_OUT || mov.resolvedType.isReturnType) "ke" else "dari"
                " $dir ${mov.counterpartStoreName}"
            } else ""
            val signStr = if (mov.resolvedType.sign > 0) "+" else "-"
            val extraPart = if (extra.isNotBlank()) " ($extra)" else ""
            sb.appendLine("• $sjPart${mov.resolvedType.shortLabel} ${mov.storeName}$pairPart: ${signStr}${formatNumber(mov.qty)} pcs [${mov.resolvedBucket.shortLabel}]$extraPart")
        }
    }

    if (activeStores.isNotEmpty()) {
        val reportedIds = dayEntries.map { it.storeId }.filter { it.isNotBlank() }.toSet()
        val missing = activeStores.filter { it.id !in reportedIds }
        sb.appendLine()
        sb.appendLine("Progres SPG: ${activeStores.size - missing.size}/${activeStores.size} toko sudah lapor")
        if (missing.isNotEmpty()) {
            sb.appendLine("Belum lapor:")
            missing.forEach { st ->
                val spg = if (st.spgName.isNotBlank()) " (${st.spgName})" else ""
                sb.appendLine("- ${st.resolvedChannel.shortName}: ${st.name}$spg")
            }
        }
    }

    return sb.toString().trimEnd()
}

fun movementSjPrefix(
    type: MovementType,
    isGudangPengiriman: Boolean = false,
    isSupplierReceipt: Boolean = false
): String = when {
    isSupplierReceipt -> "SJ-SP"
    isGudangPengiriman -> "SJ-PB"
    type == MovementType.STOK_AWAL -> "SJ-SA"
    type == MovementType.IN_NEW || type == MovementType.IN_REGULAR -> "SJ-GD"
    type == MovementType.TRANSFER_OUT || type == MovementType.TRANSFER_IN -> "SJ-MT"
    type.isReturnType -> "SJ-RT"
    else -> "SJ-RT"
}

fun generateNextSjNumber(
    type: MovementType,
    dateKey: String,
    existingMovements: List<StockMovement>,
    isGudangPengiriman: Boolean = false,
    isSupplierReceipt: Boolean = false
): String {
    val prefix = movementSjPrefix(type, isGudangPengiriman, isSupplierReceipt)
    val (year, month) = parseDateKeyParts(dateKey)
    val yyMM = "${(year % 100).toString().padStart(2, '0')}${month.toString().padStart(2, '0')}"
    val regex = Regex("""\b$prefix-$yyMM-(\d+)\b""")
    val maxSeq = existingMovements
        .mapNotNull { mov ->
            val combined = "${mov.referenceNo} ${mov.note}"
            regex.find(combined)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }
        .maxOrNull() ?: 0
    val nextSeq = (maxSeq + 1).coerceAtLeast(1)
    return "$prefix-$yyMM-${nextSeq.toString().padStart(3, '0')}"
}

fun generateSequentialSjNumbers(
    type: MovementType,
    dateKey: String,
    existingMovements: List<StockMovement>,
    count: Int,
    isGudangPengiriman: Boolean = false,
    isSupplierReceipt: Boolean = false
): List<String> {
    if (count <= 0) return emptyList()
    val prefix = movementSjPrefix(type, isGudangPengiriman, isSupplierReceipt)
    val (year, month) = parseDateKeyParts(dateKey)
    val yyMM = "${(year % 100).toString().padStart(2, '0')}${month.toString().padStart(2, '0')}"
    val regex = Regex("""\b$prefix-$yyMM-(\d+)\b""")
    val maxSeq = existingMovements
        .mapNotNull { mov ->
            val combined = "${mov.referenceNo} ${mov.note}"
            regex.find(combined)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }
        .maxOrNull() ?: 0
    return (1..count).map { offset ->
        val seq = (maxSeq + offset).coerceAtLeast(1)
        "$prefix-$yyMM-${seq.toString().padStart(3, '0')}"
    }
}

fun <T> prependItemRow(existing: List<T>, newRow: T): List<T> =
    listOf(newRow) + existing

fun computeSpgCutoffNoticeWib(nowMillis: Long = System.currentTimeMillis()): String {
    val wib = TimeZone.getTimeZone("Asia/Jakarta")
    val cal = Calendar.getInstance(wib).apply { timeInMillis = nowMillis }
    val curMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val remaining = (24 * 60 - curMinutes).coerceIn(1, 24 * 60)
    val hours = remaining / 60
    val minutes = remaining % 60
    val remainText = when {
        hours > 0 && minutes > 0 -> "$hours jam $minutes menit"
        hours > 0 -> "$hours jam"
        else -> "$minutes menit"
    }
    return "Batas input SPG pukul 00:00 WIB · Sisa $remainText hari ini"
}

fun splitSjAndNote(rawNote: String): Pair<String, String> {
    val trimmed = rawNote.trim()
    val sjRegex = Regex("""^(SJ-(?:GD|MT|RT|PB|SP)-\d{4}-\d{3,})(?:\s*·\s*(.*))?$""")
    val match = sjRegex.matchEntire(trimmed)
    return if (match != null) {
        match.groupValues[1] to match.groupValues[2].trim()
    } else {
        "" to trimmed
    }
}

fun formatSjWithNote(sjNumber: String, extraNote: String): String {
    val cleanSj = sjNumber.trim()
    val cleanNote = extraNote.trim()
    return when {
        cleanSj.isEmpty() -> cleanNote.take(200)
        cleanNote.isEmpty() -> cleanSj.take(200)
        else -> "$cleanSj · $cleanNote".take(200)
    }
}
