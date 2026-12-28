package com.example.data

private const val UTF8_BOM = "\uFEFF"

const val STORE_IMPORT_TEMPLATE_HEADER =
    "GRUP,NAMA CABANG,TARGET OMZET (RP),STOK AWAL REGULER,STOK AWAL BARU,KONTAK EMAIL,NO HANDPHONE"

/**
 * Menghasilkan isi file CSV siap dibuka di Google Sheets / Excel (dengan UTF-8 BOM)
 * untuk templat impor cabang RAMAYANA dkk dan/atau MATAHARI di spreadsheet IE-BE Sales Data.
 */
fun buildStoreImportTemplateCsv(
    channel: SalesChannel? = null,
    existingStores: List<StoreOutlet> = emptyList()
): String {
    val sb = StringBuilder()
    sb.append(UTF8_BOM)
    sb.appendLine(STORE_IMPORT_TEMPLATE_HEADER)

    val channels = if (channel != null) listOf(channel) else listOf(SalesChannel.RAMAYANA, SalesChannel.MATAHARI)
    val relevantStores = existingStores.filter {
        it.id != "HO" && it.id != "GUDANG_HO" && (channel == null || it.resolvedChannel == channel)
    }

    if (relevantStores.isNotEmpty()) {
        relevantStores
            .sortedWith(compareBy<StoreOutlet> { it.resolvedChannel.ordinal }.thenBy { it.name.lowercase() })
            .forEach { store ->
                val groupCode = store.resolvedChannel.name
                sb.appendLine(
                    listOf(
                        groupCode,
                        escapeCsvField(store.name),
                        store.targetRevenue.toString(),
                        store.resolvedInitialRegular.toString(),
                        store.resolvedInitialNew.toString(),
                        escapeCsvField(store.contactEmail),
                        escapeCsvField(formatPhoneForCsv(store.contactPhone))
                    ).joinToString(",")
                )
            }
    } else {
        channels.forEach { ch ->
            sb.appendLine("${ch.name},,0,0,0,,")
        }
    }
    return sb.toString()
}

fun storeImportTemplateFileName(channel: SalesChannel? = null): String = when (channel) {
    SalesChannel.RAMAYANA -> "template_impor_ramayana_iebe.csv"
    SalesChannel.MATAHARI -> "template_impor_matahari_iebe.csv"
    null -> "template_impor_cabang_iebe.csv"
}

/**
 * Mem-parse baris copy-paste dari Google Sheets / Excel ke daftar [BulkStoreDraft].
 * Mendukung:
 * - Format 7 kolom (sesuai templat): GRUP, NAMA CABANG, TARGET RP, STOK AWAL REGULER, STOK AWAL BARU, KONTAK EMAIL, NO HANDPHONE
 * - Format 6 kolom (tanpa GRUP): NAMA CABANG, TARGET RP, STOK AWAL REGULER, STOK AWAL BARU, KONTAK EMAIL, NO HANDPHONE
 * - Format lama 1–4 kolom: NAMA CABANG, [TARGET RP], [STOK REGULER], [STOK BARU]
 */
fun parseBulkStoreImportLines(
    rawLines: String,
    defaultChannel: SalesChannel
): List<BulkStoreDraft> {
    val sanitized = rawLines.removePrefix(UTF8_BOM)
    return sanitized
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { line ->
            val parts = splitSpreadsheetLine(line).map { unquoteCsvField(it.trim()) }
            val firstCol = parts.getOrNull(0).orEmpty()
            val secondCol = parts.getOrNull(1).orEmpty()

            // Skip header rows copied straight from Google Sheets / Excel
            val normalizedFirst = firstCol.uppercase()
            val normalizedSecond = secondCol.uppercase()
            if (normalizedFirst == "GRUP" ||
                normalizedFirst == "GROUP" ||
                normalizedFirst == "CHANNEL" ||
                normalizedFirst == "NAMA CABANG" ||
                normalizedFirst == "NAMA TOKO" ||
                normalizedSecond == "NAMA CABANG" ||
                normalizedSecond == "NAMA TOKO"
            ) {
                return@mapNotNull null
            }

            val parsedChannel = parseChannelToken(firstCol)
            val hasGroupPrefix = parsedChannel != null && parts.size >= 2
            val offset = if (hasGroupPrefix) 1 else 0
            val name = parts.getOrNull(offset).orEmpty().take(60)
            if (name.isEmpty()) return@mapNotNull null

            val target = parts.getOrNull(offset + 1)?.let { parseLongInput(it, 1_000_000_000_000L) } ?: 0L
            val stockReg = parts.getOrNull(offset + 2)?.let { parseLongInput(it, 100_000_000L) } ?: 0L
            val stockNew = parts.getOrNull(offset + 3)?.let { parseLongInput(it, 100_000_000L) } ?: 0L
            val contactEmail = parts.getOrNull(offset + 4).orEmpty().trim().take(120)
            val contactPhone = parts.getOrNull(offset + 5).orEmpty().trim().removePrefix("'").take(30)

            BulkStoreDraft(
                name = name,
                targetRevenue = target,
                initialStockRegular = stockReg,
                initialStockNew = stockNew,
                contactEmail = contactEmail,
                contactPhone = contactPhone,
                channel = parsedChannel ?: defaultChannel
            )
        }
        .toList()
}

private fun parseChannelToken(raw: String): SalesChannel? {
    val upper = raw.trim().uppercase()
    return when {
        upper == "RAMAYANA" || upper == "RAMAYANA DKK" -> SalesChannel.RAMAYANA
        upper == "MATAHARI" || upper == "MDS" -> SalesChannel.MATAHARI
        else -> null
    }
}

private fun splitSpreadsheetLine(line: String): List<String> {
    val delimiter = when {
        '\t' in line -> '\t'
        ';' in line && ',' !in line -> ';'
        else -> ','
    }
    val out = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
        val ch = line[i]
        when {
            ch == '"' -> {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    current.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            }
            ch == delimiter && !inQuotes -> {
                out.add(current.toString())
                current.setLength(0)
            }
            else -> current.append(ch)
        }
        i++
    }
    out.add(current.toString())
    return out
}

private fun unquoteCsvField(value: String): String =
    if (value.length >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
        value.substring(1, value.length - 1).replace("\"\"", "\"")
    } else {
        value
    }

private fun escapeCsvField(value: String): String {
    val clean = value.trim()
    val neutralized = if (clean.startsWith("=") || clean.startsWith("+") || clean.startsWith("-") || clean.startsWith("@")) {
        "'$clean"
    } else {
        clean
    }
    return if (neutralized.contains(',') || neutralized.contains('"') || neutralized.contains('\n')) {
        "\"${neutralized.replace("\"", "\"\"")}\""
    } else {
        neutralized
    }
}

private fun formatPhoneForCsv(phone: String): String {
    val clean = phone.trim()
    // Keep leading zero intact in Excel / Google Sheets when opening CSV
    return if (clean.startsWith("0") && clean.all { it.isDigit() }) "'$clean" else clean
}
