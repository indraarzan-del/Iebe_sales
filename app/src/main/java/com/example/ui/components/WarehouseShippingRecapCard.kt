package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SPG_LOCKED_YEAR
import com.example.data.StockMovement
import com.example.data.StoreOutlet
import com.example.data.WarehouseMonthlyShippingRecap
import com.example.data.buildMonthlyShippingCsv
import com.example.data.buildMonthlyShippingExcelXml
import com.example.data.buildMonthlyShippingFileName
import com.example.data.computeWarehouseMonthlyShippingRecaps
import com.example.data.formatDateDisplay
import com.example.data.formatNumber
import com.example.data.formatRupiah
import com.example.data.resolveDefaultRecapMonth
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun WarehouseShippingRecapCard(
    movements: List<StockMovement>,
    stores: List<StoreOutlet>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val recaps = remember(movements, stores) {
        computeWarehouseMonthlyShippingRecaps(movements = movements, stores = stores)
    }
    var selectedMonthKey by remember(recaps) {
        mutableStateOf(
            if (recaps.isEmpty()) "$SPG_LOCKED_YEAR-12" else resolveDefaultRecapMonth(recaps, SPG_LOCKED_YEAR)
        )
    }
    // Keep selection valid if data changes
    val activeMonthKey = remember(selectedMonthKey, recaps) {
        when {
            selectedMonthKey.isEmpty() -> ""
            recaps.any { it.monthKey == selectedMonthKey } -> selectedMonthKey
            recaps.isEmpty() -> "$SPG_LOCKED_YEAR-12"
            else -> resolveDefaultRecapMonth(recaps, SPG_LOCKED_YEAR)
        }
    }
    val focusedRecap: WarehouseMonthlyShippingRecap? = remember(recaps, activeMonthKey) {
        if (activeMonthKey.isEmpty()) null else recaps.firstOrNull { it.monthKey == activeMonthKey }
    }

    val totalShippedQty = if (activeMonthKey.isEmpty()) {
        recaps.sumOf { it.totalShippedQty }
    } else {
        focusedRecap?.totalShippedQty ?: 0L
    }
    val totalUniqueStores = if (activeMonthKey.isEmpty()) {
        recaps.flatMap { r -> r.storeBreakdown.map { it.storeId.ifBlank { it.storeName } } }.distinct().size
    } else {
        focusedRecap?.uniqueStoreCount ?: 0
    }
    val totalDocs = if (activeMonthKey.isEmpty()) {
        recaps.sumOf { it.shipmentDocCount }
    } else {
        focusedRecap?.shipmentDocCount ?: 0
    }
    val totalValue = if (activeMonthKey.isEmpty()) {
        recaps.sumOf { it.totalShippedValue }
    } else {
        focusedRecap?.totalShippedValue ?: 0L
    }

    var pendingExportContent by remember { mutableStateOf<String?>(null) }
    var pendingExportLabel by remember { mutableStateOf("CSV") }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingExportContent
        pendingExportContent = null
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: error("Tidak dapat membuka lokasi penyimpanan.")
            }.onSuccess {
                Toast.makeText(
                    context,
                    "Rekap pengiriman bulanan ($pendingExportLabel) berhasil disimpan.",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Gagal ekspor $pendingExportLabel: ${err.localizedMessage ?: "terjadi kesalahan"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val exportExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.ms-excel")
    ) { uri ->
        val content = pendingExportContent
        pendingExportContent = null
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: error("Tidak dapat membuka lokasi penyimpanan.")
            }.onSuccess {
                Toast.makeText(
                    context,
                    "Rekap pengiriman bulanan (Excel .xls) berhasil disimpan.",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Gagal ekspor Excel: ${err.localizedMessage ?: "terjadi kesalahan"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val decMonthKey = "$SPG_LOCKED_YEAR-12"
    val monthChips = remember(recaps, decMonthKey) {
        (recaps.map { it.monthKey } + decMonthKey).distinct().sortedDescending()
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("gudang_monthly_shipping_recap_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Rekapitulasi Pengiriman Bulanan",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Total barang terkirim & jumlah toko tujuan per bulan",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (activeMonthKey.endsWith("-12")) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Desember",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Month Filter Chips (Desember prioritized/available)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = activeMonthKey.isEmpty(),
                    onClick = { selectedMonthKey = "" },
                    label = { Text("Semua Bulan") },
                    modifier = Modifier.testTag("recap_month_all")
                )
                monthChips.forEach { mk ->
                    val parts = mk.split("-")
                    val y = parts.getOrNull(0).orEmpty()
                    val m = parts.getOrNull(1)?.toIntOrNull() ?: 12
                    val isDec = m == 12
                    val labelText = "${com.example.data.monthFullName(m)} $y"
                    FilterChip(
                        selected = activeMonthKey == mk,
                        onClick = { selectedMonthKey = mk },
                        label = {
                            Text(
                                text = labelText,
                                fontWeight = if (isDec) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        modifier = Modifier.testTag("recap_month_$mk")
                    )
                }
            }

            // KPI Summary Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecapMetricTile(
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.LocalShipping,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = "Total Kirim",
                    value = "${formatNumber(totalShippedQty)} pcs",
                    sublabel = "$totalDocs surat jalan",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("recap_total_shipped_qty")
                )
                RecapMetricTile(
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Storefront,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = "Toko Tujuan",
                    value = "$totalUniqueStores Toko",
                    sublabel = if (totalValue > 0L) formatRupiah(totalValue) else "Cabang unik",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("recap_unique_store_count")
                )
            }

            // Export Actions: CSV & Excel
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val csv = buildMonthlyShippingCsv(recaps = recaps, selectedMonthKey = activeMonthKey)
                        pendingExportLabel = "CSV"
                        pendingExportContent = csv
                        exportCsvLauncher.launch(buildMonthlyShippingFileName(activeMonthKey, isExcel = false))
                    },
                    enabled = recaps.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_shipping_csv_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Ekspor rekap CSV",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ekspor CSV", maxLines = 1, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        val xml = buildMonthlyShippingExcelXml(recaps = recaps, selectedMonthKey = activeMonthKey)
                        pendingExportLabel = "Excel"
                        pendingExportContent = xml
                        exportExcelLauncher.launch(buildMonthlyShippingFileName(activeMonthKey, isExcel = true))
                    },
                    enabled = recaps.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.tertiary
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_shipping_excel_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TableChart,
                        contentDescription = "Ekspor rekap Excel",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ekspor Excel", maxLines = 1, fontWeight = FontWeight.Bold)
                }
            }

            // Monthly Breakdown Table (shown when viewing all months or multiple months exist)
            if (recaps.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Belum ada data pengiriman barang ke cabang yang tercatat untuk bulan ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                if (activeMonthKey.isEmpty() || recaps.size > 1) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.primary)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "BULAN",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.weight(1.4f)
                                )
                                Text(
                                    "KIRIM (PCS)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "TOKO",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.weight(0.6f)
                                )
                                Text(
                                    "SJ",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.weight(0.5f)
                                )
                            }
                            recaps.forEachIndexed { idx, recap ->
                                val isSelectedRow = activeMonthKey == recap.monthKey
                                val bg = when {
                                    isSelectedRow -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    recap.isDecember -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                                    idx % 2 == 1 -> MaterialTheme.colorScheme.surfaceContainerLowest
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(bg)
                                        .clickable { selectedMonthKey = recap.monthKey }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (recap.isDecember) "★ ${recap.monthLabel}" else recap.monthLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (recap.isDecember || isSelectedRow) FontWeight.Bold else FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.4f)
                                    )
                                    Text(
                                        text = formatNumber(recap.totalShippedQty),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${recap.uniqueStoreCount}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.weight(0.6f)
                                    )
                                    Text(
                                        text = "${recap.shipmentDocCount}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(0.5f)
                                    )
                                }
                                if (idx < recaps.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }

                // Store Breakdown for focused month (or empty notice if selected December has no shipments yet)
                if (activeMonthKey.isNotEmpty() && focusedRecap == null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val (y, m) = com.example.data.parseDateKeyParts("$activeMonthKey-01")
                        Text(
                            text = "Belum ada pengiriman barang pada ${com.example.data.monthFullName(m)} $y. Gunakan tombol \"Kirim Barang\" untuk mulai mengirim.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    val storeRows = focusedRecap?.storeBreakdown ?: recaps
                        .flatMap { it.storeBreakdown }
                        .groupBy { it.storeId.ifBlank { it.storeName } }
                        .values
                        .map { group ->
                            val first = group.first()
                            first.copy(
                                totalQty = group.sumOf { it.totalQty },
                                totalValue = group.sumOf { it.totalValue },
                                shipmentCount = group.sumOf { it.shipmentCount },
                                sjNumbers = group.flatMap { it.sjNumbers }.distinct().sorted(),
                                lastDateKey = group.maxOfOrNull { it.lastDateKey }.orEmpty()
                            )
                        }
                        .sortedByDescending { it.totalQty }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Rincian Toko Tujuan (${storeRows.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        storeRows.take(15).forEach { row ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = row.storeName,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = buildList {
                                            add(row.channelLabel)
                                            add("${row.shipmentCount} SJ")
                                            if (row.lastDateKey.isNotBlank()) add("Terakhir ${formatDateDisplay(row.lastDateKey)}")
                                        }.joinToString(" · ")
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "${formatNumber(row.totalQty)} pcs",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (row.totalValue > 0L) {
                                            Text(
                                                text = formatRupiah(row.totalValue),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (storeRows.size > 15) {
                            Text(
                                text = "… dan ${storeRows.size - 15} toko lainnya (lihat lengkap di file CSV/Excel).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecapMetricTile(
    icon: @Composable () -> Unit,
    label: String,
    value: String,
    sublabel: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                icon()
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
