package com.example.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.DailySaleEntry
import com.example.data.FirestoreSyncState
import com.example.data.MovementType
import com.example.data.ProductCategory
import com.example.data.SPG_LOCKED_YEAR
import com.example.data.SalesChannel
import com.example.data.StockBucket
import com.example.data.StockMovement
import com.example.data.StockMovementItemDraft
import com.example.data.StoreOutlet
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.buildDisplayMonthlyRows
import com.example.data.buildMonthlyRowsFromDailyEntries
import com.example.data.buildSheetCsvText
import com.example.data.buildStockRecapCsvText
import com.example.data.computeChannelTotals
import com.example.data.computeMoMPercent
import com.example.data.computeMonthlyAverage
import com.example.data.computeMonthlyStockRollups
import com.example.data.computeMonthlyStockTotals
import com.example.data.computeStoreCategoryStockRow
import com.example.data.filterEntriesForStockPeriod
import com.example.data.filterMovementsForStockPeriod
import com.example.data.formatNumber
import com.example.data.formatPercent
import com.example.data.formatTurnoverPercent
import com.example.data.resolveCurrentStockMonth
import com.example.ui.components.EmptyIllustrationCard
import com.example.ui.components.FirestoreErrorBanner
import com.example.ui.components.FirestoreSyncStatusBadge
import com.example.ui.components.StockRecapContent
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale

private val COL_MONTH = 96.dp
private val COL_QTY = 72.dp
private val COL_REV = 128.dp
private val COL_PCT = 84.dp
private val COL_STOCK = 88.dp

private enum class SheetSubTab(val label: String) {
    MONTHLY_SHEET("Rekap Bulanan"),
    STOCK_RECAP("Rekap Stok")
}

@Composable
fun SheetScreen(
    profileState: UiState<UserProfile?>,
    storesState: UiState<List<StoreOutlet>> = UiState.Success(emptyList()),
    stockMovementsState: UiState<List<StockMovement>> = UiState.Success(emptyList()),
    dailyState: UiState<List<DailySaleEntry>> = UiState.Success(emptyList()),
    syncState: FirestoreSyncState = FirestoreSyncState(),
    sheetChannel: SalesChannel,
    isSaving: Boolean,
    onSelectChannel: (SalesChannel) -> Unit,
    onRefreshData: () -> Unit = {},
    onOpenDailyForStore: (StoreOutlet) -> Unit = {},
    onSaveStore: (
        existingId: String?,
        channel: SalesChannel,
        name: String,
        spgName: String,
        city: String,
        initialStockRegular: Long,
        initialStockNew: Long,
        targetRevenue: Long,
        targetQty: Long,
        active: Boolean,
        customStoreId: String,
        onComplete: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onSaveStockMovement: (
        store: StoreOutlet,
        type: MovementType,
        stockBucket: StockBucket,
        dateKey: String,
        qty: Long,
        counterpartStore: StoreOutlet?,
        autoPairTransfer: Boolean,
        note: String,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onSaveStockMovementsBatch: (
        store: StoreOutlet,
        type: MovementType,
        dateKey: String,
        items: List<StockMovementItemDraft>,
        counterpartStore: StoreOutlet?,
        autoPairTransfer: Boolean,
        note: String,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onDeleteStockMovement: (String) -> Unit = {},
    onEditStockMovement: ((movementId: String, dateKey: String, qty: Long, unitPrice: Long, note: String, stockBucket: StockBucket?, productCategory: ProductCategory?, onDone: () -> Unit) -> Unit)? = null,
    isOwner: Boolean = true,
    isReadOnly: Boolean = false
) {
    val context = LocalContext.current
    val profile = (profileState as? UiState.Success)?.data
    val note = if (sheetChannel == SalesChannel.RAMAYANA) {
        profile?.ramayanaNote.orEmpty()
    } else {
        profile?.matahariNote.orEmpty()
    }
    val canEdit = isOwner && !isReadOnly

    var activeSubTab by remember { mutableStateOf(SheetSubTab.MONTHLY_SHEET) }

    // Rekap Stok state (default RAMAYANA dkk)
    var rekapChannel by remember { mutableStateOf(SalesChannel.RAMAYANA) }
    var rekapSearchQuery by remember { mutableStateOf("") }
    var rekapCategoryFilter by remember { mutableStateOf<ProductCategory?>(null) }

    val allStores = (storesState as? UiState.Success)?.data.orEmpty()
    val allEntries = (dailyState as? UiState.Success)?.data.orEmpty()
    val allMovements = (stockMovementsState as? UiState.Success)?.data.orEmpty()
    val computedMonthlyRows = remember(allEntries) { buildMonthlyRowsFromDailyEntries(allEntries) }
    val sheetDisplayRows = remember(sheetChannel, computedMonthlyRows) {
        buildDisplayMonthlyRows(sheetChannel, computedMonthlyRows)
    }
    val sheetStockRollups = remember(sheetChannel, allStores, allEntries, allMovements) {
        computeMonthlyStockRollups(
            channel = sheetChannel,
            year = 2026,
            stores = allStores,
            entries = allEntries,
            movements = allMovements
        )
    }
    val sheetStockTotals = remember(sheetChannel, allStores, sheetStockRollups) {
        computeMonthlyStockTotals(sheetChannel, allStores, sheetStockRollups)
    }
    val visibleCategories = remember(rekapCategoryFilter) {
        rekapCategoryFilter?.let { listOf(it) } ?: ProductCategory.entries
    }
    val activeStockMonth = remember(allEntries, allMovements) {
        resolveCurrentStockMonth(allEntries, allMovements, SPG_LOCKED_YEAR)
    }
    val stockEntries = remember(allEntries, activeStockMonth) {
        filterEntriesForStockPeriod(allEntries, SPG_LOCKED_YEAR, activeStockMonth)
    }
    val stockMovements = remember(allMovements, activeStockMonth) {
        filterMovementsForStockPeriod(allMovements, SPG_LOCKED_YEAR, activeStockMonth)
    }
    val recapRows = remember(allStores, stockEntries, stockMovements, rekapChannel, rekapSearchQuery) {
        val cleanQuery = rekapSearchQuery.trim()
        allStores
            .asSequence()
            .filter { it.active && it.resolvedChannel == rekapChannel }
            .filter {
                cleanQuery.isEmpty() ||
                    it.name.contains(cleanQuery, ignoreCase = true) ||
                    it.id.contains(cleanQuery, ignoreCase = true)
            }
            .sortedBy { it.name.lowercase(Locale.US) }
            .map { store -> computeStoreCategoryStockRow(store, stockEntries, stockMovements) }
            .toList()
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Share CSV
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (activeSubTab == SheetSubTab.STOCK_RECAP) {
                                "Rekap Stok ${rekapChannel.displayName}"
                            } else {
                                "Rekap Penjualan Des 26"
                            },
                            style = MaterialTheme.typography.headlineSmall
                        )
                        FirestoreSyncStatusBadge(syncState = syncState)
                    }
                    Text(
                        text = when {
                            activeSubTab == SheetSubTab.STOCK_RECAP && canEdit ->
                                "Geser tabel ke samping · Ketuk toko untuk edit stok atau mutasi"
                            activeSubTab == SheetSubTab.STOCK_RECAP ->
                                "Geser tabel ke samping · Ketuk toko untuk lihat detail mutasi"
                            else -> "Geser tabel ke samping · Agregasi real-time dari Firestore"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val activeRows = sheetDisplayRows
                val canExportCsv = if (activeSubTab == SheetSubTab.STOCK_RECAP) {
                    recapRows.isNotEmpty()
                } else {
                    allEntries.isNotEmpty() || sheetStockRollups.any { it.hasActivity }
                }
                OutlinedButton(
                    onClick = {
                        val (subject, csv) = if (activeSubTab == SheetSubTab.STOCK_RECAP) {
                            "Rekap Stok ${rekapChannel.displayName}" to buildStockRecapCsvText(
                                channel = rekapChannel,
                                rows = recapRows,
                                categories = visibleCategories
                            )
                        } else {
                            "Rekap Penjualan ${sheetChannel.displayName}" to buildSheetCsvText(
                                channel = sheetChannel,
                                rows = activeRows,
                                note = note,
                                stockRollups = sheetStockRollups,
                                stockTotals = sheetStockTotals
                            )
                        }
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, subject)
                            putExtra(Intent.EXTRA_TEXT, csv)
                        }
                        context.startActivity(Intent.createChooser(share, "Bagikan CSV"))
                    },
                    enabled = canExportCsv,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("export_csv_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("CSV")
                }
            }

            // Sub-tab Switcher: Sheet Bulanan | Rekap Stok
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                SheetSubTab.entries.forEachIndexed { idx, subTab ->
                    SegmentedButton(
                        selected = activeSubTab == subTab,
                        onClick = { activeSubTab = subTab },
                        shape = SegmentedButtonDefaults.itemShape(idx, SheetSubTab.entries.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier.testTag("sheet_subtab_${subTab.name}")
                    ) {
                        Text(subTab.label)
                    }
                }
            }

            if (activeSubTab == SheetSubTab.STOCK_RECAP) {
                StockRecapContent(
                    storesState = storesState,
                    entriesState = dailyState,
                    movementsState = stockMovementsState,
                    rekapChannel = rekapChannel,
                    searchQuery = rekapSearchQuery,
                    selectedCategory = rekapCategoryFilter,
                    rows = recapRows,
                    visibleCategories = visibleCategories,
                    isSaving = isSaving,
                    isOwner = isOwner,
                    readOnly = isReadOnly,
                    onSelectChannel = { rekapChannel = it },
                    onSearchQueryChange = { rekapSearchQuery = it },
                    onSelectCategory = { rekapCategoryFilter = it },
                    onOpenDailyForStore = onOpenDailyForStore,
                    onSaveStore = onSaveStore,
                    onSaveStockMovement = onSaveStockMovement,
                    onSaveStockMovementsBatch = onSaveStockMovementsBatch,
                    onDeleteStockMovement = onDeleteStockMovement,
                    onEditStockMovement = onEditStockMovement,
                    canEditSavedReturns = isOwner
                )
            } else {
                // Channel Switcher
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    SalesChannel.entries.forEachIndexed { idx, chan ->
                        SegmentedButton(
                            selected = sheetChannel == chan,
                            onClick = { onSelectChannel(chan) },
                            shape = SegmentedButtonDefaults.itemShape(idx, SalesChannel.entries.size),
                            modifier = Modifier.testTag("sheet_channel_${chan.name}")
                        ) {
                            Text(chan.displayName)
                        }
                    }
                }

                val sheetLoading = dailyState is UiState.Loading || storesState is UiState.Loading
                val sheetError = (dailyState as? UiState.Error)?.message
                    ?: (storesState as? UiState.Error)?.message
                    ?: (stockMovementsState as? UiState.Error)?.message

                when {
                sheetLoading -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(260.dp),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator() }
                }
                sheetError != null -> {
                    FirestoreErrorBanner(
                        title = "Gagal memuat rekap Firestore",
                        message = sheetError,
                        onRetry = onRefreshData,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
                allEntries.isEmpty() && sheetStockRollups.none { it.hasActivity } -> {
                    EmptyIllustrationCard(
                        title = "Belum ada data rekap bulanan",
                        description = "Rekap bulanan & perputaran stok akan terhitung otomatis dari penjualan harian SPG/SPV di Firebase Firestore.",
                        actionLabel = "Segarkan Koneksi",
                        onAction = onRefreshData,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .testTag("sheet_empty_card")
                    )
                }
                else -> {
                    val rows = sheetDisplayRows
                    val totals = computeChannelTotals(rows)
                    val monthlyAvg = computeMonthlyAverage(rows)
                    val isMatahari = sheetChannel == SalesChannel.MATAHARI

                    // Sticky-Left Firestore Rollup Table
                    val hScroll = rememberScrollState()
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            // Sticky Left Column (MONTH)
                            Column(modifier = Modifier.width(COL_MONTH)) {
                                TableHeaderCell("BULAN", COL_MONTH, TextAlign.Start, isSticky = true)
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                rows.forEachIndexed { idx, row ->
                                    val rowBg = when {
                                        row.monthIndex == 12L -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                                        idx % 2 == 1 -> MaterialTheme.colorScheme.surfaceContainerLow
                                        else -> MaterialTheme.colorScheme.surfaceContainerLowest
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(COL_MONTH)
                                            .height(42.dp)
                                            .background(rowBg)
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = row.monthName,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                                // GT Label
                                Box(
                                    modifier = Modifier
                                        .width(COL_MONTH)
                                        .height(46.dp)
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = "GT",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                // Rata-rata per bulan (per tahun)
                                Box(
                                    modifier = Modifier
                                        .width(COL_MONTH)
                                        .height(44.dp)
                                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f))
                                        .padding(horizontal = 10.dp)
                                        .testTag("sheet_monthly_average_label"),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = "RATA² / BLN",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1
                                    )
                                }
                            }

                            // Scrollable Numeric Columns
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(hScroll)
                            ) {
                                // Header Row
                                Row {
                                    TableHeaderCell("QTY 24", COL_QTY)
                                    TableHeaderCell("REV 24", COL_REV)
                                    TableHeaderCell("QTY 25", COL_QTY)
                                    TableHeaderCell("REV 25", COL_REV)
                                    TableHeaderCell("QTY 26", COL_QTY)
                                    TableHeaderCell("REV 26", COL_REV)
                                    TableHeaderCell("QTY 27", COL_QTY)
                                    TableHeaderCell("REV 27", COL_REV)
                                    TableHeaderCell("24/25", COL_PCT)
                                    TableHeaderCell(if (isMatahari) "MoM" else "25/26", COL_PCT)
                                    TableHeaderCell("26/27", COL_PCT)
                                    TableHeaderCell("STOK AWAL", COL_STOCK)
                                    TableHeaderCell("MASUK", COL_QTY)
                                    TableHeaderCell("RETUR", COL_QTY)
                                    TableHeaderCell("STOK AKHIR", COL_STOCK)
                                    TableHeaderCell("TURNOVER", COL_PCT)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                rows.forEachIndexed { idx, row ->
                                    val rowBg = when {
                                        row.monthIndex == 12L -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                                        idx % 2 == 1 -> MaterialTheme.colorScheme.surfaceContainerLow
                                        else -> MaterialTheme.colorScheme.surfaceContainerLowest
                                    }
                                    val g2425 = row.growth24To25
                                    val g2 = if (isMatahari) computeMoMPercent(rows, row.monthIndex, 2026, minMonthIndex = 6L) else row.growth25To26
                                    val g2627 = row.growth26To27
                                    val stockRow = sheetStockRollups.firstOrNull { it.monthIndex == row.monthIndex }

                                    Row(
                                        modifier = Modifier.background(rowBg),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        NumCell(if (row.qty2024 > 0) formatNumber(row.qty2024) else "-", COL_QTY)
                                        NumCell(if (row.rev2024 > 0) formatNumber(row.rev2024) else "-", COL_REV)
                                        NumCell(if (row.qty2025 > 0) formatNumber(row.qty2025) else "-", COL_QTY)
                                        if (row.tag2025.isNotBlank() && row.rev2025 == 0L) {
                                            TagCell(row.tag2025, COL_REV)
                                        } else {
                                            NumCell(if (row.rev2025 > 0) formatNumber(row.rev2025) else "-", COL_REV)
                                        }
                                        NumCell(if (row.qty2026 > 0) formatNumber(row.qty2026) else "-", COL_QTY, highlight = row.qty2026 > 0)
                                        if (row.tag2026.isNotBlank() && row.rev2026 == 0L) {
                                            TagCell(row.tag2026, COL_REV)
                                        } else {
                                            NumCell(if (row.rev2026 > 0) formatNumber(row.rev2026) else "-", COL_REV, highlight = row.rev2026 > 0)
                                        }
                                        NumCell(if (row.qty2027 > 0) formatNumber(row.qty2027) else "-", COL_QTY)
                                        NumCell(if (row.rev2027 > 0) formatNumber(row.rev2027) else "-", COL_REV)
                                        PctCell(g2425, COL_PCT)
                                        PctCell(g2, COL_PCT)
                                        PctCell(g2627, COL_PCT)
                                        if (stockRow != null && stockRow.hasActivity) {
                                            NumCell(formatNumber(stockRow.stokAwal), COL_STOCK)
                                            NumCell(if (stockRow.barangMasuk > 0) formatNumber(stockRow.barangMasuk) else "-", COL_QTY, highlight = stockRow.barangMasuk > 0)
                                            NumCell(if (stockRow.retur > 0) formatNumber(stockRow.retur) else "-", COL_QTY, textColor = if (stockRow.retur > 0) MaterialTheme.colorScheme.secondary else Color.Unspecified)
                                            NumCell(
                                                formatNumber(stockRow.stokAkhir),
                                                COL_STOCK,
                                                highlight = true,
                                                textColor = if (stockRow.stokAkhir < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                            )
                                            NumCell(
                                                formatTurnoverPercent(stockRow.turnoverPct),
                                                COL_PCT,
                                                bold = stockRow.turnoverPct != null,
                                                textColor = if (stockRow.turnoverPct != null) MaterialTheme.colorScheme.primary else Color.Unspecified
                                            )
                                        } else {
                                            NumCell("-", COL_STOCK)
                                            NumCell("-", COL_QTY)
                                            NumCell("-", COL_QTY)
                                            NumCell("-", COL_STOCK)
                                            NumCell("-", COL_PCT)
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }

                                // Grand Total Row (GT)
                                Row(
                                    modifier = Modifier
                                        .height(46.dp)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NumCell(formatNumber(totals.qty2024), COL_QTY, bold = true, textColor = MaterialTheme.colorScheme.onPrimaryContainer)
                                    NumCell(formatNumber(totals.rev2024), COL_REV, bold = true, textColor = MaterialTheme.colorScheme.onPrimaryContainer)
                                    NumCell(formatNumber(totals.qty2025), COL_QTY, bold = true, textColor = MaterialTheme.colorScheme.onPrimaryContainer)
                                    NumCell(formatNumber(totals.rev2025), COL_REV, bold = true, textColor = MaterialTheme.colorScheme.onPrimaryContainer)
                                    NumCell(formatNumber(totals.qty2026), COL_QTY, bold = true, textColor = MaterialTheme.colorScheme.onPrimaryContainer)
                                    NumCell(formatNumber(totals.rev2026), COL_REV, bold = true, textColor = MaterialTheme.colorScheme.onPrimaryContainer)
                                    NumCell(formatNumber(totals.qty2027), COL_QTY, bold = true, textColor = MaterialTheme.colorScheme.onPrimaryContainer)
                                    NumCell(formatNumber(totals.rev2027), COL_REV, bold = true, textColor = MaterialTheme.colorScheme.onPrimaryContainer)
                                    PctCell(totals.growth24To25, COL_PCT, bold = true)
                                    PctCell(if (isMatahari) null else totals.growth25To26, COL_PCT, bold = true)
                                    PctCell(totals.growth26To27, COL_PCT, bold = true)
                                    NumCell(formatNumber(sheetStockTotals.stokAwal), COL_STOCK, bold = true, textColor = MaterialTheme.colorScheme.onPrimaryContainer)
                                    NumCell(formatNumber(sheetStockTotals.barangMasuk), COL_QTY, bold = true, textColor = MaterialTheme.colorScheme.onPrimaryContainer)
                                    NumCell(formatNumber(sheetStockTotals.retur), COL_QTY, bold = true, textColor = MaterialTheme.colorScheme.onPrimaryContainer)
                                    NumCell(
                                        formatNumber(sheetStockTotals.stokAkhir),
                                        COL_STOCK,
                                        bold = true,
                                        textColor = if (sheetStockTotals.stokAkhir < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    NumCell(
                                        formatTurnoverPercent(sheetStockTotals.turnoverPct),
                                        COL_PCT,
                                        bold = true,
                                        textColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                // Annual Monthly Average Row (RATA² / BLN)
                                Row(
                                    modifier = Modifier
                                        .height(44.dp)
                                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f))
                                        .testTag("sheet_monthly_average_row"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val avgFg = MaterialTheme.colorScheme.onSecondaryContainer
                                    NumCell(if (monthlyAvg.activeMonths2024 > 0) formatNumber(monthlyAvg.avgQty2024) else "-", COL_QTY, bold = true, textColor = avgFg)
                                    NumCell(if (monthlyAvg.activeMonths2024 > 0) formatNumber(monthlyAvg.avgRev2024) else "-", COL_REV, bold = true, textColor = avgFg)
                                    NumCell(if (monthlyAvg.activeMonths2025 > 0) formatNumber(monthlyAvg.avgQty2025) else "-", COL_QTY, bold = true, textColor = avgFg)
                                    NumCell(if (monthlyAvg.activeMonths2025 > 0) formatNumber(monthlyAvg.avgRev2025) else "-", COL_REV, bold = true, textColor = avgFg)
                                    NumCell(if (monthlyAvg.activeMonths2026 > 0) formatNumber(monthlyAvg.avgQty2026) else "-", COL_QTY, bold = true, textColor = avgFg)
                                    NumCell(if (monthlyAvg.activeMonths2026 > 0) formatNumber(monthlyAvg.avgRev2026) else "-", COL_REV, bold = true, textColor = avgFg)
                                    NumCell(if (monthlyAvg.activeMonths2027 > 0) formatNumber(monthlyAvg.avgQty2027) else "-", COL_QTY, bold = true, textColor = avgFg)
                                    NumCell(if (monthlyAvg.activeMonths2027 > 0) formatNumber(monthlyAvg.avgRev2027) else "-", COL_REV, bold = true, textColor = avgFg)
                                    NumCell("-", COL_PCT, textColor = avgFg)
                                    NumCell("-", COL_PCT, textColor = avgFg)
                                    NumCell("-", COL_PCT, textColor = avgFg)
                                    NumCell("-", COL_STOCK, textColor = avgFg)
                                    NumCell("-", COL_QTY, textColor = avgFg)
                                    NumCell("-", COL_QTY, textColor = avgFg)
                                    NumCell("-", COL_STOCK, textColor = avgFg)
                                    NumCell("-", COL_PCT, textColor = avgFg)
                                }
                            }
                        }
                    }

                    // Channel Note Card
                    if (note.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Catatan ${sheetChannel.displayName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun TableHeaderCell(
    text: String,
    width: Dp,
    align: TextAlign = TextAlign.End,
    isSticky: Boolean = false
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(42.dp)
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = if (isSticky) 10.dp else 8.dp),
        contentAlignment = if (align == TextAlign.Start) Alignment.CenterStart else if (align == TextAlign.Center) Alignment.Center else Alignment.CenterEnd
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun NumCell(
    text: String,
    width: Dp,
    highlight: Boolean = false,
    bold: Boolean = false,
    textColor: Color = Color.Unspecified
) {
    val resolvedColor = when {
        textColor != Color.Unspecified -> textColor
        highlight -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .width(width)
            .height(42.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp
            ),
            color = resolvedColor,
            fontWeight = if (bold || highlight) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun TagCell(tag: String, width: Dp) {
    Box(
        modifier = Modifier
            .width(width)
            .height(42.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Text(
                text = tag,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun PctCell(value: Double?, width: Dp, bold: Boolean = false) {
    val color = when {
        value == null -> MaterialTheme.colorScheme.onSurfaceVariant
        value >= 0 -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
    Box(
        modifier = Modifier
            .width(width)
            .height(42.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(
            text = formatPercent(value),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp
            ),
            color = color,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
