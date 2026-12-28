package com.example.ui.components

import android.content.Intent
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Inventory
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MovementType
import com.example.data.StockMovement
import com.example.data.StockMovementItemDraft
import com.example.data.WarehouseDailyActivitySummary
import com.example.data.WarehouseSkuStatusRow
import com.example.data.WarehouseStockStatus
import com.example.data.buildSuratJalanShareText
import com.example.data.formatDateDisplay
import com.example.data.formatNumber
import com.example.data.formatRupiah
import com.example.data.isWarehouseMovement
import com.example.data.splitSjAndNote
import com.example.data.stripManualRefPrefix
import com.example.ui.printSuratJalan
import com.example.ui.theme.JetBrainsMonoFamily

private val COL_SKU_NAME = 136.dp
private val COL_SKU_CAT = 82.dp
private val COL_SKU_NUM = 68.dp
private val COL_SKU_STATUS = 84.dp

@Composable
fun WarehouseDailyActivityCard(
    summary: WarehouseDailyActivitySummary,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("gudang_daily_activity_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Assessment,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Ringkasan Aktivitas Harian",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Gudang HO · ${formatDateDisplay(summary.dateKey)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${summary.docCount} Dokumen",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DailyMiniTile(
                    label = "Stok Awal",
                    value = "+${formatNumber(summary.stokAwalQty)}",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                DailyMiniTile(
                    label = "Supplier",
                    value = "+${formatNumber(summary.supplierInQty)}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                DailyMiniTile(
                    label = "Kirim",
                    value = "-${formatNumber(summary.kirimTokoQty)}",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                DailyMiniTile(
                    label = "Retur HO",
                    value = "-${formatNumber(summary.returHoQty)}",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Masuk ${formatNumber(summary.totalInQty)} · Keluar ${formatNumber(summary.totalOutQty)} pcs",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val netSign = if (summary.netChangeQty >= 0L) "+" else ""
                Text(
                    text = "Net: $netSign${formatNumber(summary.netChangeQty)} pcs",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = if (summary.netChangeQty < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }

            if (summary.sjNumbers.isNotEmpty()) {
                Text(
                    text = "Ref SJ hari ini: ${summary.sjNumbers.take(5).joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DailyMiniTile(
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                fontWeight = FontWeight.Bold,
                color = tint,
                maxLines = 1
            )
        }
    }
}

@Composable
fun WarehouseSkuStatusTable(
    rows: List<WarehouseSkuStatusRow>,
    activeSkuFilter: String,
    onSelectSku: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("gudang_sku_status_table")
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Inventory,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Tabel Status SKU Real-Time",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Geser ke samping · Ketuk baris untuk filter SKU",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = "${rows.size} Item",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (rows.isEmpty()) {
                Text(
                    text = "Belum ada mutasi atau saldo SKU di Gudang HO.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            } else {
                val hScroll = rememberScrollState()
                Row(modifier = Modifier.fillMaxWidth()) {
                    // Sticky Left Column: SKU / Produk
                    Column(modifier = Modifier.width(COL_SKU_NAME)) {
                        SkuHeaderCell("SKU / PRODUK", COL_SKU_NAME, TextAlign.Start)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        rows.forEachIndexed { idx, row ->
                            val isSelected = activeSkuFilter.isNotBlank() &&
                                row.displaySku.equals(activeSkuFilter, ignoreCase = true)
                            val rowBg = when {
                                isSelected -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                                idx % 2 == 1 -> MaterialTheme.colorScheme.surfaceContainerLow
                                else -> MaterialTheme.colorScheme.surfaceContainerLowest
                            }
                            val clickableSku = if (row.skuKey.startsWith("SKU:")) row.displaySku else ""
                            Box(
                                modifier = Modifier
                                    .width(COL_SKU_NAME)
                                    .height(48.dp)
                                    .background(rowBg)
                                    .clickable(enabled = clickableSku.isNotEmpty()) {
                                        onSelectSku(if (isSelected) "" else clickableSku)
                                    }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Column {
                                    Text(
                                        text = row.displaySku,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = row.bucketLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                        Box(
                            modifier = Modifier
                                .width(COL_SKU_NAME)
                                .height(42.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "GT (${rows.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    // Scrollable Right Columns
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(hScroll)
                    ) {
                        Row {
                            SkuHeaderCell("KATEGORI", COL_SKU_CAT, TextAlign.Start)
                            SkuHeaderCell("AWAL", COL_SKU_NUM)
                            SkuHeaderCell("MASUK", COL_SKU_NUM)
                            SkuHeaderCell("KIRIM", COL_SKU_NUM)
                            SkuHeaderCell("RETUR", COL_SKU_NUM)
                            SkuHeaderCell("AKHIR", COL_SKU_NUM)
                            SkuHeaderCell("STATUS", COL_SKU_STATUS, TextAlign.Center)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        rows.forEachIndexed { idx, row ->
                            val isSelected = activeSkuFilter.isNotBlank() &&
                                row.displaySku.equals(activeSkuFilter, ignoreCase = true)
                            val rowBg = when {
                                isSelected -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                                idx % 2 == 1 -> MaterialTheme.colorScheme.surfaceContainerLow
                                else -> MaterialTheme.colorScheme.surfaceContainerLowest
                            }
                            val akhirColor = when (row.status) {
                                WarehouseStockStatus.MINUS, WarehouseStockStatus.HABIS -> MaterialTheme.colorScheme.error
                                WarehouseStockStatus.MENIPIS -> MaterialTheme.colorScheme.secondary
                                WarehouseStockStatus.AMAN -> MaterialTheme.colorScheme.primary
                            }
                            Row(
                                modifier = Modifier.background(rowBg),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SkuTextCell(row.categoryLabel, COL_SKU_CAT, TextAlign.Start)
                                SkuNumCell(formatNumber(row.stokAwal), COL_SKU_NUM)
                                SkuNumCell(formatNumber(row.supplierIn), COL_SKU_NUM)
                                SkuNumCell(formatNumber(row.kirimToko), COL_SKU_NUM)
                                SkuNumCell(formatNumber(row.returHo), COL_SKU_NUM)
                                SkuNumCell(formatNumber(row.stokAkhir), COL_SKU_NUM, bold = true, color = akhirColor)
                                Box(
                                    modifier = Modifier.width(COL_SKU_STATUS).height(48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SkuStatusBadge(row.status)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }

                        // Grand Total Row
                        Row(
                            modifier = Modifier
                                .height(42.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SkuTextCell("Semua", COL_SKU_CAT, TextAlign.Start, bold = true, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            SkuNumCell(formatNumber(rows.sumOf { it.stokAwal }), COL_SKU_NUM, bold = true, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            SkuNumCell(formatNumber(rows.sumOf { it.supplierIn }), COL_SKU_NUM, bold = true, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            SkuNumCell(formatNumber(rows.sumOf { it.kirimToko }), COL_SKU_NUM, bold = true, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            SkuNumCell(formatNumber(rows.sumOf { it.returHo }), COL_SKU_NUM, bold = true, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            SkuNumCell(formatNumber(rows.sumOf { it.stokAkhir }), COL_SKU_NUM, bold = true, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Spacer(modifier = Modifier.width(COL_SKU_STATUS))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SkuHeaderCell(text: String, width: Dp, align: TextAlign = TextAlign.End) {
    Box(
        modifier = Modifier
            .width(width)
            .height(38.dp)
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 8.dp),
        contentAlignment = when (align) {
            TextAlign.Start -> Alignment.CenterStart
            TextAlign.Center -> Alignment.Center
            else -> Alignment.CenterEnd
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun SkuTextCell(
    text: String,
    width: Dp,
    align: TextAlign = TextAlign.Start,
    bold: Boolean = false,
    color: Color = Color.Unspecified
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(48.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = when (align) {
            TextAlign.Center -> Alignment.Center
            TextAlign.End -> Alignment.CenterEnd
            else -> Alignment.CenterStart
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = if (color != Color.Unspecified) color else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SkuNumCell(
    text: String,
    width: Dp,
    bold: Boolean = false,
    color: Color = Color.Unspecified
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(48.dp)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = if (color != Color.Unspecified) color else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun SkuStatusBadge(status: WarehouseStockStatus) {
    val bg = when (status) {
        WarehouseStockStatus.AMAN -> MaterialTheme.colorScheme.primaryContainer
        WarehouseStockStatus.MENIPIS -> MaterialTheme.colorScheme.secondaryContainer
        WarehouseStockStatus.HABIS, WarehouseStockStatus.MINUS -> MaterialTheme.colorScheme.errorContainer
    }
    val fg = when (status) {
        WarehouseStockStatus.AMAN -> MaterialTheme.colorScheme.onPrimaryContainer
        WarehouseStockStatus.MENIPIS -> MaterialTheme.colorScheme.onSecondaryContainer
        WarehouseStockStatus.HABIS, WarehouseStockStatus.MINUS -> MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun SavedSuratJalanPreviewDialog(
    movement: StockMovement,
    allMovements: List<StockMovement>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val refNo = movement.resolvedReferenceNo
    val grouped = remember(movement, allMovements, refNo) {
        if (refNo.isNotBlank()) {
            allMovements.filter {
                isWarehouseMovement(it) &&
                    it.resolvedReferenceNo.equals(refNo, ignoreCase = true) &&
                    it.dateKey == movement.dateKey &&
                    it.resolvedType == movement.resolvedType
            }
        } else {
            listOf(movement)
        }
    }
    val draftItems = remember(grouped) {
        grouped.map { mov ->
            StockMovementItemDraft(
                id = mov.id,
                category = mov.resolvedCategory,
                bucket = mov.resolvedBucket,
                qtyText = mov.qty.toString(),
                priceText = if (mov.unitPrice > 0L) mov.unitPrice.toString() else ""
            )
        }
    }
    val isReturn = movement.resolvedType.isReturnType
    val isSupplier = movement.resolvedType == MovementType.IN_NEW || movement.resolvedType == MovementType.IN_REGULAR
    val isStokAwal = movement.resolvedType == MovementType.STOK_AWAL
    val title = when {
        isStokAwal -> "Bukti Stok Awal Gudang"
        isReturn -> "Surat Jalan Retur ke HO"
        isSupplier -> "Bukti Terima dari Supplier"
        else -> "Surat Jalan Pengiriman"
    }
    val sourceLabel = when {
        isSupplier -> movement.counterpartStoreName.ifBlank { "Supplier / Pabrik" }
        isReturn -> movement.storeName
        else -> movement.storeName.ifBlank { "Gudang HO (Pusat Distribusi)" }
    }
    val destLabel = when {
        isSupplier || isStokAwal -> "Gudang HO (Pusat Distribusi)"
        isReturn -> movement.counterpartStoreName.ifBlank { "Gudang HO (Pusat Distribusi)" }
        else -> movement.counterpartStoreName.ifBlank { movement.storeName }
    }
    val cleanNote = stripManualRefPrefix(movement.note)
    val totalQty = draftItems.sumOf { it.qty }
    val totalVal = draftItems.sumOf { it.subtotal }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "No. SJ: ${refNo.ifBlank { "-" }}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold
                        )
                        Text("Tanggal: ${formatDateDisplay(movement.dateKey)}", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text("Dari: $sourceLabel", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text("Tujuan: $destLabel", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        draftItems.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${idx + 1}. ${item.category.label} · ${item.bucket.shortLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${formatNumber(item.qty)} pcs",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (item.subtotal > 0L) {
                                Text(
                                    text = "@ ${formatRupiah(item.unitPrice)} · Subtotal ${formatRupiah(item.subtotal)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Total Qty:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (totalVal > 0L) "${formatNumber(totalQty)} pcs · ${formatRupiah(totalVal)}" else "${formatNumber(totalQty)} pcs",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (cleanNote.isNotBlank()) {
                    Text(
                        text = "Catatan: $cleanNote",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        printSuratJalan(
                            context = context,
                            title = title,
                            sjNumber = refNo,
                            dateKey = movement.dateKey,
                            sourceLabel = sourceLabel,
                            destLabel = destLabel,
                            items = draftItems,
                            note = cleanNote,
                            extraHeaderLine = if (isSupplier && refNo.isNotBlank()) "Ref. SJ Supplier: $refNo" else "",
                            leftSignatureLabel = if (isSupplier) "Supplier / Ekspedisi" else "Pengirim / Gudang HO",
                            rightSignatureLabel = if (isSupplier || isReturn) "Penerima / Gudang HO" else "Penerima / Toko"
                        )
                    },
                    modifier = Modifier.testTag("print_saved_sj_button")
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = "Cetak Surat Jalan", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cetak")
                }
                Button(
                    onClick = {
                        val shareText = buildSuratJalanShareText(
                            title = title,
                            sjNumber = refNo,
                            dateKey = movement.dateKey,
                            sourceLabel = sourceLabel,
                            destLabel = destLabel,
                            items = draftItems,
                            note = cleanNote
                        )
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "$title ${refNo.ifBlank { movement.dateKey }}")
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(intent, "Bagikan Surat Jalan"))
                    },
                    modifier = Modifier.testTag("share_saved_sj_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bagikan")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
