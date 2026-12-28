package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DailySaleEntry
import com.example.data.ProductCategory
import com.example.data.SalesChannel
import com.example.data.StockMovement
import com.example.data.StoreOutlet
import com.example.data.computeStoreStockSnapshot
import com.example.data.formatCompactRupiah
import com.example.data.formatDateDisplay
import com.example.data.formatNumber
import com.example.data.formatRupiah
import com.example.data.monthFullName
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun CategoryBadge(category: ProductCategory) {
    val bgColor = when (category) {
        ProductCategory.SP -> MaterialTheme.colorScheme.secondaryContainer
        ProductCategory.H1 -> MaterialTheme.colorScheme.tertiaryContainer
        ProductCategory.COUNTER -> MaterialTheme.colorScheme.surfaceContainerHigh
        ProductCategory.NEW_PRODUCT -> MaterialTheme.colorScheme.primaryContainer
    }
    val fgColor = when (category) {
        ProductCategory.SP -> MaterialTheme.colorScheme.onSecondaryContainer
        ProductCategory.H1 -> MaterialTheme.colorScheme.onTertiaryContainer
        ProductCategory.COUNTER -> MaterialTheme.colorScheme.onSurface
        ProductCategory.NEW_PRODUCT -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(shape = RoundedCornerShape(6.dp), color = bgColor) {
        Text(
            text = category.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fgColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun StockAndSalesSummaryCard(
    stores: List<StoreOutlet>,
    entries: List<DailySaleEntry>,
    movements: List<StockMovement>,
    onManageStock: () -> Unit,
    onOpenStockMovements: () -> Unit,
    isOwner: Boolean = true
) {
    val rows = stores.map { store -> computeStoreStockSnapshot(store, entries, movements) }

    val sumInitReg = rows.sumOf { it.initReg }
    val sumInitNew = rows.sumOf { it.initNew }
    val sumInNew = rows.sumOf { it.inNew }
    val sumInReg = rows.sumOf { it.inReg }
    val sumTrIn = rows.sumOf { it.trInTotal }
    val sumTrOut = rows.sumOf { it.trOutTotal }
    val sumRetNew = rows.sumOf { it.retNew }
    val sumRetOld = rows.sumOf { it.retOld }
    val sumSoldReg = rows.sumOf { it.soldReg }
    val sumSoldNew = rows.sumOf { it.soldNew }
    val sumRemReg = rows.sumOf { it.remainingReg }
    val sumRemNew = rows.sumOf { it.remainingNew }
    val sumFinalStock = rows.sumOf { it.remainingTotal }
    val sumTargetRev = rows.sumOf { it.store.targetRevenue }
    val sumSoldRev = rows.sumOf { it.soldRev }
    val sumAchPct = if (sumTargetRev > 0L) (sumSoldRev.toDouble() / sumTargetRev.toDouble()) * 100.0 else null

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Sum Stok, Mutasi & Target", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Geser tabel ke samping untuk semua kolom",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isOwner) {
                    TextButton(
                        onClick = onManageStock,
                        modifier = Modifier.testTag("edit_stock_summary_button")
                    ) {
                        Text("Atur")
                    }
                }
            }

            // Horizontal Scrollable Full Ledger Table
            Column(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                // Header Row
                Row(modifier = Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    LedgerCell("Cabang", 132.dp, bold = true, align = TextAlign.Start, muted = true)
                    LedgerCell("Awl Reg", 60.dp, bold = true, muted = true)
                    LedgerCell("Awl Br", 56.dp, bold = true, muted = true)
                    LedgerCell("+Baru", 54.dp, bold = true, muted = true)
                    LedgerCell("+Reg", 54.dp, bold = true, muted = true)
                    LedgerCell("+Mut", 54.dp, bold = true, muted = true)
                    LedgerCell("-Mut", 54.dp, bold = true, muted = true)
                    LedgerCell("-RetBr", 56.dp, bold = true, muted = true)
                    LedgerCell("-RetLm", 56.dp, bold = true, muted = true)
                    LedgerCell("Jl Reg", 56.dp, bold = true, muted = true)
                    LedgerCell("Jl Br", 54.dp, bold = true, muted = true)
                    LedgerCell("SisaReg", 62.dp, bold = true, muted = true)
                    LedgerCell("SisaBr", 58.dp, bold = true, muted = true)
                    LedgerCell("Akhir", 62.dp, bold = true, muted = true)
                    LedgerCell("Target Rp", 88.dp, bold = true, muted = true)
                    LedgerCell("Aktual Rp", 92.dp, bold = true, muted = true)
                    LedgerCell("%", 54.dp, bold = true, muted = true)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                rows.forEach { r ->
                    Row(modifier = Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        LedgerCell(r.store.name, 132.dp, bold = true, align = TextAlign.Start)
                        LedgerCell(formatNumber(r.initReg), 60.dp, mono = true)
                        LedgerCell(formatNumber(r.initNew), 56.dp, mono = true, accentPrimary = r.initNew > 0L)
                        LedgerCell(formatNumber(r.inNew), 54.dp, mono = true, accentPrimary = r.inNew > 0L)
                        LedgerCell(formatNumber(r.inReg), 54.dp, mono = true, accentPrimary = r.inReg > 0L)
                        LedgerCell(formatNumber(r.trInTotal), 54.dp, mono = true, accentPrimary = r.trInTotal > 0L)
                        LedgerCell(formatNumber(r.trOutTotal), 54.dp, mono = true, accentError = r.trOutTotal > 0L)
                        LedgerCell(formatNumber(r.retNew), 56.dp, mono = true, accentError = r.retNew > 0L)
                        LedgerCell(formatNumber(r.retOld), 56.dp, mono = true, accentError = r.retOld > 0L)
                        LedgerCell(formatNumber(r.soldReg), 56.dp, mono = true, accentError = r.soldReg > 0L)
                        LedgerCell(formatNumber(r.soldNew), 54.dp, mono = true, accentError = r.soldNew > 0L)
                        LedgerCell(formatNumber(r.remainingReg), 62.dp, mono = true, bold = true, accentError = r.remainingReg < 0L)
                        LedgerCell(formatNumber(r.remainingNew), 58.dp, mono = true, bold = true, accentPrimary = r.remainingNew > 0L, accentError = r.remainingNew < 0L)
                        LedgerCell(formatNumber(r.remainingTotal), 62.dp, mono = true, bold = true, accentError = r.remainingTotal < 0L)
                        LedgerCell(if (r.store.targetRevenue > 0L) formatCompactRupiah(r.store.targetRevenue) else "-", 88.dp, mono = true)
                        LedgerCell(formatCompactRupiah(r.soldRev), 92.dp, mono = true, bold = true, accentPrimary = r.soldRev > 0L)
                        LedgerCell(r.targetPct?.let { "${String.format("%.0f", it)}%" } ?: "-", 54.dp, mono = true, bold = true)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }

                // Grand Total SUM Row
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Row(modifier = Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        LedgerCell("SUM TOTAL", 132.dp, bold = true, align = TextAlign.Start, onPrimaryContainer = true)
                        LedgerCell(formatNumber(sumInitReg), 60.dp, mono = true, bold = true, onPrimaryContainer = true)
                        LedgerCell(formatNumber(sumInitNew), 56.dp, mono = true, bold = true, onPrimaryContainer = true)
                        LedgerCell(formatNumber(sumInNew), 54.dp, mono = true, bold = true, onPrimaryContainer = true)
                        LedgerCell(formatNumber(sumInReg), 54.dp, mono = true, bold = true, onPrimaryContainer = true)
                        LedgerCell(formatNumber(sumTrIn), 54.dp, mono = true, bold = true, onPrimaryContainer = true)
                        LedgerCell(formatNumber(sumTrOut), 54.dp, mono = true, bold = true, onPrimaryContainer = true)
                        LedgerCell(formatNumber(sumRetNew), 56.dp, mono = true, bold = true, onPrimaryContainer = true)
                        LedgerCell(formatNumber(sumRetOld), 56.dp, mono = true, bold = true, onPrimaryContainer = true)
                        LedgerCell(formatNumber(sumSoldReg), 56.dp, mono = true, bold = true, onPrimaryContainer = true)
                        LedgerCell(formatNumber(sumSoldNew), 54.dp, mono = true, bold = true, onPrimaryContainer = true)
                        LedgerCell(formatNumber(sumRemReg), 62.dp, mono = true, bold = true, accentError = sumRemReg < 0L, onPrimaryContainer = sumRemReg >= 0L)
                        LedgerCell(formatNumber(sumRemNew), 58.dp, mono = true, bold = true, accentError = sumRemNew < 0L, onPrimaryContainer = sumRemNew >= 0L)
                        LedgerCell(formatNumber(sumFinalStock), 62.dp, mono = true, bold = true, accentError = sumFinalStock < 0L, onPrimaryContainer = sumFinalStock >= 0L)
                        LedgerCell(if (sumTargetRev > 0L) formatCompactRupiah(sumTargetRev) else "-", 88.dp, mono = true, bold = true, onPrimaryContainer = true)
                        LedgerCell(formatCompactRupiah(sumSoldRev), 92.dp, mono = true, bold = true, onPrimaryContainer = true)
                        LedgerCell(sumAchPct?.let { "${String.format("%.0f", it)}%" } ?: "-", 54.dp, mono = true, bold = true, onPrimaryContainer = true)
                    }
                }
            }

            if (sumTargetRev > 0L) {
                val frac = (sumSoldRev.toFloat() / sumTargetRev.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "Pencapaian Target Total",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${formatRupiah(sumSoldRev)} / ${formatRupiah(sumTargetRev)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        strokeCap = StrokeCap.Round
                    )
                }
            }

            OutlinedButton(
                onClick = onOpenStockMovements,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_stock_movements_button")
            ) {
                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isOwner) "Catat Penerimaan Gudang / Mutasi / Retur HO" else "Catat Terima Gudang / Mutasi Barang")
            }
        }
    }
}

@Composable
private fun LedgerCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    bold: Boolean = false,
    mono: Boolean = false,
    muted: Boolean = false,
    accentPrimary: Boolean = false,
    accentError: Boolean = false,
    onPrimaryContainer: Boolean = false,
    align: TextAlign = TextAlign.End
) {
    val color = when {
        accentError -> MaterialTheme.colorScheme.error
        onPrimaryContainer -> MaterialTheme.colorScheme.onPrimaryContainer
        accentPrimary -> MaterialTheme.colorScheme.primary
        muted -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    Text(
        text = text,
        style = if (mono) MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily)
        else MaterialTheme.typography.labelSmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = color,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.width(width).padding(horizontal = 4.dp)
    )
}

@Composable
fun ProductCategoryBreakdownCard(
    entries: List<DailySaleEntry>,
    title: String = "Rekap Kategori Produk Terjual",
    subtitle: String? = null,
    showTotalFooter: Boolean = false,
    modifier: Modifier = Modifier
) {
    val totalRevRaw = entries.sumOf { it.revenue }
    val totalQtyRaw = entries.sumOf { it.qty }
    val totalRevDenominator = totalRevRaw.coerceAtLeast(1L)
    val grouped = ProductCategory.entries.map { cat ->
        val list = entries.filter { it.resolvedCategory == cat }
        Triple(cat, list.sumOf { it.qty }, list.sumOf { it.revenue })
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Category,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            grouped.forEach { (cat, qty, rev) ->
                val share = (rev.toFloat() / totalRevDenominator.toFloat()).coerceIn(0f, 1f)
                val sharePct = if (totalRevRaw > 0L) (share * 100f).toInt() else 0
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CategoryBadge(cat)
                            Text(
                                text = "${formatNumber(qty)} pcs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (totalRevRaw > 0L) {
                                Text(
                                    text = "$sharePct%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = formatRupiah(rev),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { share },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = when (cat) {
                            ProductCategory.SP -> MaterialTheme.colorScheme.secondary
                            ProductCategory.H1 -> MaterialTheme.colorScheme.tertiary
                            ProductCategory.COUNTER -> MaterialTheme.colorScheme.outline
                            ProductCategory.NEW_PRODUCT -> MaterialTheme.colorScheme.primary
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        strokeCap = StrokeCap.Round
                    )
                }
            }

            if (showTotalFooter) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Total Semua Kategori",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${formatNumber(totalQtyRaw)} pcs",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = formatRupiah(totalRevRaw),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun DailyStoreProgressCard(
    dateKey: String,
    activeStores: List<StoreOutlet>,
    dayEntries: List<DailySaleEntry>,
    onSelectPendingStore: (StoreOutlet) -> Unit,
    onEditReportedEntry: (DailySaleEntry) -> Unit,
    isOwner: Boolean = true
) {
    val entriesByStoreId = dayEntries
        .filter { it.storeId.isNotBlank() }
        .associateBy { it.storeId }

    val reportedCount = activeStores.count { entriesByStoreId.containsKey(it.id) }
    val totalCount = activeStores.size.coerceAtLeast(1)
    val progress = (reportedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Status Pengisian Toko",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = formatDateDisplay(dateKey),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (reportedCount == activeStores.size) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = "$reportedCount/${activeStores.size} sudah isi",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                        fontWeight = FontWeight.Bold,
                        color = if (reportedCount == activeStores.size) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                strokeCap = StrokeCap.Round
            )

            Text(
                text = "Ketuk toko \"Belum Isi\" untuk langsung mengisi laporan SPG.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                activeStores.forEach { store ->
                    val entry = entriesByStoreId[store.id]
                    val isDone = entry != null
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isDone) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isDone) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (entry != null) {
                                    if (isOwner) onEditReportedEntry(entry)
                                } else {
                                    onSelectPendingStore(store)
                                }
                            }
                            .testTag("store_status_row_${store.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isDone) Icons.Rounded.CheckCircle else Icons.Rounded.HourglassEmpty,
                                contentDescription = if (isDone) "Sudah isi" else "Belum isi",
                                tint = if (isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = store.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    ChannelBadge(store.resolvedChannel)
                                }
                                if (store.spgName.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.PersonOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = store.spgName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            if (entry != null) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatRupiah(entry.revenue),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = if (isOwner) "${formatNumber(entry.qty)} pcs · Edit" else "${formatNumber(entry.qty)} pcs · Tercatat",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "Belum Isi",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

data class StoreMonthRecap(
    val key: String,
    val channel: SalesChannel,
    val storeLabel: String,
    val entryCount: Int,
    val totalQty: Long,
    val totalDiscount: Long,
    val totalRevenue: Long
) {
    val asp: Long
        get() = if (totalQty > 0L) totalRevenue / totalQty else 0L
}

@Composable
fun MonthlyStoreBreakdownCard(
    year: Int,
    monthIndex: Int,
    entries: List<DailySaleEntry>,
    onShareWhatsApp: () -> Unit
) {
    val monthEntries = entries.filter { it.year.toInt() == year && it.monthIndex.toInt() == monthIndex }
    val recaps = monthEntries
        .groupBy { "${it.channel}|${it.storeName.ifBlank { it.resolvedChannel.displayName }}" }
        .map { (groupKey, groupList) ->
            val first = groupList.first()
            StoreMonthRecap(
                key = groupKey,
                channel = first.resolvedChannel,
                storeLabel = first.storeName.ifBlank { first.resolvedChannel.displayName },
                entryCount = groupList.size,
                totalQty = groupList.sumOf { it.qty },
                totalDiscount = groupList.sumOf { it.discountAmount },
                totalRevenue = groupList.sumOf { it.revenue }
            )
        }
        .sortedWith(compareBy({ it.channel.name }, { -it.totalRevenue }))

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storefront,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Rekap per Toko · ${monthFullName(monthIndex)} $year",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (recaps.isEmpty()) {
                Text(
                    text = "Belum ada penjualan tercatat pada bulan ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                recaps.forEachIndexed { idx, recap ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = recap.storeLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                ChannelBadge(recap.channel)
                            }
                            Text(
                                text = "${recap.entryCount} laporan · ${formatNumber(recap.totalQty)} pcs · ASP ${formatRupiah(recap.asp)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (recap.totalDiscount > 0L) {
                                Text(
                                    text = "Total diskon: -${formatRupiah(recap.totalDiscount)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatRupiah(recap.totalRevenue),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onShareWhatsApp,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("share_daily_recap_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Bagikan Rekap Harian (WA)")
            }
        }
    }
}
