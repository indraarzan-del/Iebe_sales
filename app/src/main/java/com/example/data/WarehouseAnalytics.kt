package com.example.data

import java.util.Locale

enum class WarehouseStockStatus(val label: String) {
    AMAN("Aman"),
    MENIPIS("Menipis"),
    HABIS("Habis"),
    MINUS("Minus")
}

data class WarehouseDailyActivitySummary(
    val dateKey: String,
    val docCount: Int = 0,
    val stokAwalQty: Long = 0L,
    val supplierInQty: Long = 0L,
    val kirimTokoQty: Long = 0L,
    val returHoQty: Long = 0L,
    val sjNumbers: List<String> = emptyList()
) {
    val totalInQty: Long get() = stokAwalQty + supplierInQty
    val totalOutQty: Long get() = kirimTokoQty + returHoQty
    val netChangeQty: Long get() = totalInQty - totalOutQty
}

data class WarehouseSkuStatusRow(
    val skuKey: String,
    val displaySku: String,
    val sizeLabel: String = "",
    val categoryLabel: String,
    val bucketLabel: String,
    val stokAwal: Long = 0L,
    val supplierIn: Long = 0L,
    val kirimToko: Long = 0L,
    val returHo: Long = 0L,
    val lastDateKey: String = ""
) {
    val stokAkhir: Long
        get() = stokAwal + supplierIn - kirimToko - returHo

    val status: WarehouseStockStatus
        get() = when {
            stokAkhir < 0L -> WarehouseStockStatus.MINUS
            stokAkhir == 0L -> WarehouseStockStatus.HABIS
            stokAkhir <= 10L -> WarehouseStockStatus.MENIPIS
            else -> WarehouseStockStatus.AMAN
        }
}

fun computeWarehouseDailyActivitySummary(
    movements: List<StockMovement>,
    dateKey: String = todayDateKey()
): WarehouseDailyActivitySummary {
    val dayMovs = movements.filter {
        isWarehouseMovement(it) &&
            it.resolvedStatus != MovementStatus.REJECTED &&
            it.dateKey == dateKey
    }
    val sjList = dayMovs
        .mapNotNull { it.resolvedReferenceNo.trim().takeIf { ref -> ref.isNotEmpty() } }
        .distinct()
    return WarehouseDailyActivitySummary(
        dateKey = dateKey,
        docCount = dayMovs.size,
        stokAwalQty = dayMovs.filter { it.resolvedType == MovementType.STOK_AWAL }.sumOf { it.qty },
        supplierInQty = dayMovs.filter {
            it.resolvedType == MovementType.IN_NEW || it.resolvedType == MovementType.IN_REGULAR
        }.sumOf { it.qty },
        kirimTokoQty = dayMovs.filter { it.resolvedType == MovementType.TRANSFER_OUT }.sumOf { it.qty },
        returHoQty = dayMovs.filter { it.resolvedType.isReturnType }.sumOf { it.qty },
        sjNumbers = sjList
    )
}

fun computeWarehouseSkuStatusRows(
    movements: List<StockMovement>,
    baseProfileInitialStock: Long = 0L
): List<WarehouseSkuStatusRow> {
    val safeBaseInitial = baseProfileInitialStock.coerceAtLeast(0L)
    val warehouseMovs = movements.filter {
        isWarehouseMovement(it) && it.resolvedStatus != MovementStatus.REJECTED
    }
    if (warehouseMovs.isEmpty() && safeBaseInitial <= 0L) return emptyList()

    val rowsMap = warehouseMovs
        .groupBy { mov ->
            val rawSku = mov.sku.trim()
            val cleanSize = mov.resolvedSizeLabel
            if (rawSku.isNotEmpty()) {
                "SKU:${rawSku.uppercase(Locale.US)}|${cleanSize.uppercase(Locale.US)}"
            } else if (cleanSize.isNotEmpty()) {
                "SIZE:${cleanSize.uppercase(Locale.US)}:${mov.resolvedCategory.name}:${mov.resolvedBucket.name}"
            } else {
                "CAT:${mov.resolvedCategory.name}:${mov.resolvedBucket.name}"
            }
        }
        .mapValues { (key, list) ->
            val sample = list.first()
            val cleanSku = sample.sku.trim()
            val cleanSize = list.firstNotNullOfOrNull { it.resolvedSizeLabel.takeIf { s -> s.isNotEmpty() } }.orEmpty()
            val displaySku = if (cleanSku.isNotEmpty()) {
                cleanSku
            } else {
                "Stok Umum Gudang"
            }
            val latestDate = list.maxOfOrNull { it.dateKey }.orEmpty()
            WarehouseSkuStatusRow(
                skuKey = key,
                displaySku = displaySku,
                sizeLabel = cleanSize,
                categoryLabel = sample.resolvedCategory.label,
                bucketLabel = sample.resolvedBucket.shortLabel,
                stokAwal = list.filter { it.resolvedType == MovementType.STOK_AWAL }.sumOf { it.qty },
                supplierIn = list.filter {
                    it.resolvedType == MovementType.IN_NEW || it.resolvedType == MovementType.IN_REGULAR
                }.sumOf { it.qty },
                kirimToko = list.filter { it.resolvedType == MovementType.TRANSFER_OUT }.sumOf { it.qty },
                returHo = list.filter { it.resolvedType.isReturnType }.sumOf { it.qty },
                lastDateKey = latestDate
            )
        }
        .toMutableMap()

    // Inject base profile initial warehouse stock into the generic Regular Counter pool
    // when provided, so Grand Total matches WarehouseStockSnapshot.currentStock.
    if (safeBaseInitial > 0L) {
        val counterKey = "CAT:${ProductCategory.COUNTER.name}:${StockBucket.REGULAR.name}"
        val existingCounter = rowsMap[counterKey]
        rowsMap[counterKey] = if (existingCounter != null) {
            existingCounter.copy(stokAwal = existingCounter.stokAwal + safeBaseInitial)
        } else {
            WarehouseSkuStatusRow(
                skuKey = counterKey,
                displaySku = "Saldo Awal Profil Gudang",
                categoryLabel = "",
                bucketLabel = "",
                stokAwal = safeBaseInitial
            )
        }
    }

    // Pool generic (un-SKU'd) regular stokAwal across generic regular category rows
    // so e.g. STOK_AWAL saved under Counter covers TRANSFER_OUT under SP/1H without false MINUS.
    val genericRegularKeys = rowsMap.keys.filter {
        it.startsWith("CAT:") && it.endsWith(":${StockBucket.REGULAR.name}")
    }
    if (genericRegularKeys.size > 1) {
        val donorKey = genericRegularKeys
            .maxByOrNull { rowsMap[it]?.stokAkhir ?: 0L }
        if (donorKey != null) {
            var donorRow = rowsMap[donorKey]!!
            var donorSurplus = minOf(donorRow.stokAwal, donorRow.stokAkhir).coerceAtLeast(0L)
            genericRegularKeys.filter { it != donorKey }.forEach { targetKey ->
                val targetRow = rowsMap[targetKey] ?: return@forEach
                if (targetRow.stokAkhir < 0L && donorSurplus > 0L) {
                    val shift = minOf(-targetRow.stokAkhir, donorSurplus)
                    donorRow = donorRow.copy(stokAwal = donorRow.stokAwal - shift)
                    rowsMap[targetKey] = targetRow.copy(stokAwal = targetRow.stokAwal + shift)
                    donorSurplus -= shift
                }
            }
            rowsMap[donorKey] = donorRow
        }
    }

    return rowsMap.values
        .sortedWith(
            compareBy<WarehouseSkuStatusRow> { it.stokAkhir }
                .thenBy { it.displaySku.lowercase(Locale.US) }
                .thenBy { row -> GarmentSize.fromRaw(row.sizeLabel)?.ordinal ?: Int.MAX_VALUE }
        )
}

fun extractManualSjReference(rawNote: String): String {
    val trimmed = rawNote.trim()
    val refMatch = Regex("""(?:^|·\s*)Ref:\s*([^·]+)""", RegexOption.IGNORE_CASE).find(trimmed)
    val fromRef = refMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
    if (fromRef.isNotEmpty()) return fromRef.take(60)
    val leadingToken = trimmed.split("·").firstOrNull()?.trim().orEmpty()
    return if (leadingToken.startsWith("SJ-", ignoreCase = true) ||
        leadingToken.startsWith("DO-", ignoreCase = true)
    ) {
        leadingToken.take(60)
    } else {
        ""
    }
}

fun stripManualRefPrefix(rawNote: String): String {
    val (sj, afterSj) = splitSjAndNote(rawNote)
    val base = if (sj.isNotBlank()) afterSj else rawNote.trim()
    val stripped = base.replace(Regex("""^(?:Ref:\s*[^·]+(?:\s*·\s*)?)""", RegexOption.IGNORE_CASE), "").trim()
    return stripped
}

fun buildSuratJalanShareText(
    title: String,
    sjNumber: String,
    dateKey: String,
    sourceLabel: String,
    destLabel: String,
    items: List<StockMovementItemDraft>,
    note: String = "",
    extraHeaderLine: String = "",
    hideCategory: Boolean = false
): String {
    val sb = StringBuilder()
    sb.appendLine("*$title*")
    sb.appendLine("No. SJ: ${sjNumber.ifBlank { "-" }}")
    sb.appendLine("Tanggal: ${formatDateDisplay(dateKey)}")
    if (extraHeaderLine.isNotBlank()) sb.appendLine(extraHeaderLine)
    sb.appendLine("Dari: $sourceLabel")
    sb.appendLine("Tujuan: $destLabel")
    sb.appendLine("------------------------")
    items.forEachIndexed { idx, item ->
        val pricePart = if (item.unitPrice > 0L) {
            " @ ${formatRupiah(item.unitPrice)} = ${formatRupiah(item.subtotal)}"
        } else ""
        val sizePart = item.cleanSize.takeIf { it.isNotBlank() }?.let { " [Size $it]" }.orEmpty()
        val itemLabel = when {
            item.cleanSku.isNotBlank() -> "${item.cleanSku}$sizePart"
            hideCategory || !item.includeCategoryMetadata -> "Item #${idx + 1}$sizePart"
            else -> "${item.category.label} (${item.bucket.shortLabel})$sizePart"
        }
        sb.appendLine("${idx + 1}. $itemLabel: ${formatNumber(item.qty)} pcs$pricePart")
    }
    sb.appendLine("------------------------")
    val totalQty = items.sumOf { it.qty }
    val totalVal = items.sumOf { it.subtotal }
    sb.appendLine("Total Qty: ${formatNumber(totalQty)} pcs")
    if (totalVal > 0L) {
        sb.appendLine("Total Nilai: ${formatRupiah(totalVal)}")
    }
    if (note.isNotBlank()) {
        sb.appendLine("Catatan: $note")
    }
    return sb.toString().trimEnd()
}
