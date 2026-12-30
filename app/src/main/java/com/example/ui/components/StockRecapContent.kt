package com.example.ui.components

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DailySaleEntry
import com.example.data.MovementStatus
import com.example.data.MovementType
import com.example.data.ProductCategory
import com.example.data.SalesChannel
import com.example.data.StockBucket
import com.example.data.StockMovement
import com.example.data.StockMovementItemDraft
import com.example.data.StoreCategoryStockRow
import com.example.data.StoreOutlet
import com.example.data.UiState
import com.example.data.formatDateDisplay
import com.example.data.formatNumber
import com.example.data.parseLongInput
import com.example.data.splitSjAndNote
import com.example.ui.theme.JetBrainsMonoFamily

private val COL_RECAP_STORE = 152.dp
private val COL_RECAP_CAT = 88.dp
private val COL_RECAP_TOTAL = 104.dp
private const val LOW_STOCK_THRESHOLD = 5L

@Composable
fun StockRecapContent(
    storesState: UiState<List<StoreOutlet>>,
    entriesState: UiState<List<DailySaleEntry>>,
    movementsState: UiState<List<StockMovement>>,
    rekapChannel: SalesChannel,
    searchQuery: String,
    selectedCategory: ProductCategory?,
    rows: List<StoreCategoryStockRow>,
    visibleCategories: List<ProductCategory>,
    isSaving: Boolean,
    isOwner: Boolean,
    readOnly: Boolean = false,
    onSelectChannel: (SalesChannel) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (ProductCategory?) -> Unit,
    onOpenDailyForStore: (StoreOutlet) -> Unit,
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
    ) -> Unit,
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
    ) -> Unit,
    onSaveStockMovementsBatch: (
        store: StoreOutlet,
        type: MovementType,
        dateKey: String,
        items: List<StockMovementItemDraft>,
        counterpartStore: StoreOutlet?,
        autoPairTransfer: Boolean,
        note: String,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteStockMovement: (String) -> Unit,
    onEditStockMovement: ((movementId: String, dateKey: String, qty: Long, unitPrice: Long, note: String, stockBucket: StockBucket?, productCategory: ProductCategory?, onDone: () -> Unit) -> Unit)? = null,
    canEditSavedReturns: Boolean = isOwner
) {
    val allStores = (storesState as? UiState.Success)?.data.orEmpty()
    val allEntries = (entriesState as? UiState.Success)?.data.orEmpty()
    val allMovements = (movementsState as? UiState.Success)?.data.orEmpty()

    var selectedRowStoreId by remember { mutableStateOf<String?>(null) }
    var showMovementSheetForStoreId by remember { mutableStateOf<String?>(null) }
    var editStockStoreTarget by remember { mutableStateOf<StoreOutlet?>(null) }

    val selectedRow = rows.firstOrNull { it.store.id == selectedRowStoreId }

    // 1. Partner / Channel Selector (default RAMAYANA dkk)
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        SalesChannel.entries.forEachIndexed { idx, chan ->
            SegmentedButton(
                selected = rekapChannel == chan,
                onClick = { onSelectChannel(chan) },
                shape = SegmentedButtonDefaults.itemShape(idx, SalesChannel.entries.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier.testTag("rekap_channel_${chan.name}")
            ) {
                Text(chan.displayName)
            }
        }
    }

    // 2. Search Bar + Category Filter
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { onSearchQueryChange(it.take(60)) },
            label = { Text("Cari toko cabang") },
            placeholder = { Text("Ketik nama atau ID toko (mis. R21 / Bekasi)") },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian")
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rekap_stok_search_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { onSelectCategory(null) },
                label = { Text("Semua Kategori") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier.testTag("rekap_stok_cat_all")
            )
            ProductCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { onSelectCategory(if (selectedCategory == cat) null else cat) },
                    label = { Text(cat.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier.testTag("rekap_stok_cat_${cat.name}")
                )
            }
        }
    }

    // 3. Matrix Table
    when {
        storesState is UiState.Loading || entriesState is UiState.Loading || movementsState is UiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxWidth().height(240.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        storesState is UiState.Error -> {
            Text(
                text = storesState.message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        rows.isEmpty() -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                Text(
                    text = if (searchQuery.isNotBlank()) {
                        "Tidak ada cabang ${rekapChannel.displayName} yang cocok dengan \"$searchQuery\"."
                    } else {
                        "Belum ada cabang toko aktif di grup ${rekapChannel.displayName}."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
        else -> {
            val negCount = rows.count { row ->
                row.stockSnapshot.remainingReg < 0L ||
                    row.stockSnapshot.remainingNew < 0L ||
                    visibleCategories.any { cat -> row.remainingFor(cat) < 0L }
            }
            if (negCount > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .testTag("rekap_negative_stock_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "$negCount toko memiliki stok minus. Ketuk baris toko untuk cek rincian mutasi atau ubah Stok Awal.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            val hScroll = rememberScrollState()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .testTag("rekap_stok_table")
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    // Sticky Left Column: TOKO / CABANG
                    Column(modifier = Modifier.width(COL_RECAP_STORE)) {
                        RecapHeaderCell("TOKO / CABANG", COL_RECAP_STORE, TextAlign.Start, isSticky = true)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        rows.forEachIndexed { idx, row ->
                            val rowBg = if (idx % 2 == 1) {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            }
                            Box(
                                modifier = Modifier
                                    .width(COL_RECAP_STORE)
                                    .height(48.dp)
                                    .background(rowBg)
                                    .clickable { selectedRowStoreId = row.store.id }
                                    .padding(horizontal = 10.dp)
                                    .testTag("rekap_row_${row.store.id}"),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Column {
                                    Text(
                                        text = row.store.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "ID: ${row.store.id}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }

                        // Sticky GT Label
                        Box(
                            modifier = Modifier
                                .width(COL_RECAP_STORE)
                                .height(48.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "GT (${rows.size} Toko)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Scrollable Right Columns: Category columns + TOTAL STOK
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(hScroll)
                    ) {
                        Row {
                            visibleCategories.forEach { cat ->
                                RecapHeaderCell(cat.label.uppercase(), COL_RECAP_CAT)
                            }
                            RecapHeaderCell("TOTAL STOK", COL_RECAP_TOTAL)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        rows.forEachIndexed { idx, row ->
                            val rowBg = if (idx % 2 == 1) {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            }
                            val rowTotal = row.totalFor(visibleCategories)
                            Row(
                                modifier = Modifier
                                    .background(rowBg)
                                    .clickable { selectedRowStoreId = row.store.id },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                visibleCategories.forEach { cat ->
                                    RecapQtyCell(
                                        qty = row.remainingFor(cat),
                                        width = COL_RECAP_CAT
                                    )
                                }
                                RecapQtyCell(
                                    qty = rowTotal,
                                    width = COL_RECAP_TOTAL,
                                    isTotalColumn = true
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }

                        // Grand Total (GT) Row
                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            visibleCategories.forEach { cat ->
                                val catGrandTotal = rows.sumOf { it.remainingFor(cat) }
                                RecapTotalCell(
                                    qty = catGrandTotal,
                                    width = COL_RECAP_CAT
                                )
                            }
                            val overallGrandTotal = rows.sumOf { it.totalFor(visibleCategories) }
                            RecapTotalCell(
                                qty = overallGrandTotal,
                                width = COL_RECAP_TOTAL
                            )
                        }
                    }
                }
            }

            // Visual indicator legend
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                Text(
                    text = if (readOnly) {
                        "Penanda: Merah (≤ 0 pcs) = Kosong · Cokelat/Oranye (1–$LOW_STOCK_THRESHOLD pcs) = Menipis · Ketuk baris toko untuk rincian & riwayat mutasi."
                    } else {
                        "Penanda: Merah (≤ 0 pcs) = Kosong · Cokelat/Oranye (1–$LOW_STOCK_THRESHOLD pcs) = Menipis · Ketuk baris toko untuk detail mutasi atau edit stok."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }

    // Store Stock Detail Modal Bottom Sheet on Row Tap
    selectedRow?.let { row ->
        StoreStockRecapDetailSheet(
            row = row,
            movements = allMovements.filter { it.storeId == row.store.id },
            isOwner = isOwner,
            readOnly = readOnly,
            onDismiss = { selectedRowStoreId = null },
            onEditInitialStock = {
                selectedRowStoreId = null
                if (!readOnly) editStockStoreTarget = row.store
            },
            onOpenMovementSheet = {
                selectedRowStoreId = null
                if (!readOnly) showMovementSheetForStoreId = row.store.id
            },
            onOpenDailyInput = {
                selectedRowStoreId = null
                if (!readOnly) onOpenDailyForStore(row.store)
            }
        )
    }

    if (!readOnly) {

    // Quick Edit Initial Stock Dialog for Selected Store
    editStockStoreTarget?.let { store ->
        var regText by remember(store.id) { mutableStateOf(store.resolvedInitialRegular.toString()) }
        var newText by remember(store.id) { mutableStateOf(store.resolvedInitialNew.toString()) }
        val parsedReg = parseLongInput(regText, 100_000_000L)
        val parsedNew = parseLongInput(newText, 100_000_000L)

        AlertDialog(
            onDismissRequest = { editStockStoreTarget = null },
            title = { Text("Edit Stok Awal · ${store.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Sesuaikan stok awal toko (ID: ${store.id}). Sisa stok pada Rekap Stok & Dashboard langsung diperbarui.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = regText,
                        onValueChange = { regText = it.filter { c -> c.isDigit() }.take(8) },
                        label = { Text("Stok Awal Reguler / Counter (pcs)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("rekap_edit_stock_reg_input")
                    )
                    OutlinedTextField(
                        value = newText,
                        onValueChange = { newText = it.filter { c -> c.isDigit() }.take(8) },
                        label = { Text("Stok Awal New Produk (pcs)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("rekap_edit_stock_new_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveStore(
                            store.id,
                            store.resolvedChannel,
                            store.name,
                            store.spgName,
                            store.city,
                            parsedReg,
                            parsedNew,
                            store.targetRevenue,
                            store.targetQty,
                            store.active,
                            ""
                        ) {
                            editStockStoreTarget = null
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("rekap_save_edit_stock_button")
                ) {
                    Text(if (isSaving) "Menyimpan..." else "Simpan Stok")
                }
            },
            dismissButton = {
                TextButton(onClick = { editStockStoreTarget = null }) { Text("Batal") }
            }
        )
    }

    // Stock Movement Sheet from Store Detail
    showMovementSheetForStoreId?.let { targetStoreId ->
        StockMovementSheet(
            stores = allStores,
            movements = allMovements,
            entries = allEntries,
            initialStoreId = targetStoreId,
            initialType = MovementType.IN_REGULAR,
            isSaving = isSaving,
            onDismiss = { showMovementSheetForStoreId = null },
            onSaveMovement = { st, type, bucket, dateKey, qty, counterpart, autoPair, note, onDone ->
                onSaveStockMovement(st, type, bucket, dateKey, qty, counterpart, autoPair, note) {
                    onDone()
                    showMovementSheetForStoreId = null
                }
            },
            onSaveStockMovementsBatch = { st, type, dateKey, items, counterpart, autoPair, note, onDone ->
                onSaveStockMovementsBatch(st, type, dateKey, items, counterpart, autoPair, note) {
                    onDone()
                    showMovementSheetForStoreId = null
                }
            },
            onSaveStore = onSaveStore,
            onDeleteMovement = onDeleteStockMovement,
            onEditMovement = if (isOwner || canEditSavedReturns) onEditStockMovement else null,
            isOwner = isOwner,
            canEditSavedReturns = isOwner || canEditSavedReturns
        )
    }
    }
}

@Composable
private fun RecapHeaderCell(
    text: String,
    width: Dp,
    align: TextAlign = TextAlign.End,
    isSticky: Boolean = false
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(44.dp)
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = if (isSticky) 10.dp else 8.dp),
        contentAlignment = when (align) {
            TextAlign.Start -> Alignment.CenterStart
            TextAlign.Center -> Alignment.Center
            else -> Alignment.CenterEnd
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RecapQtyCell(
    qty: Long,
    width: Dp,
    isTotalColumn: Boolean = false
) {
    val isZeroOrLess = qty <= 0L
    val isLow = qty in 1L..LOW_STOCK_THRESHOLD
    val textColor = when {
        isZeroOrLess -> MaterialTheme.colorScheme.error
        isLow -> MaterialTheme.colorScheme.secondary
        isTotalColumn -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val pillBg = when {
        isZeroOrLess -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        isLow -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        else -> Color.Transparent
    }
    Box(
        modifier = Modifier
            .width(width)
            .height(48.dp)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        if (pillBg != Color.Transparent) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = pillBg
            ) {
                Text(
                    text = formatNumber(qty),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp
                    ),
                    color = textColor,
                    fontWeight = if (isTotalColumn || isZeroOrLess) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        } else {
            Text(
                text = formatNumber(qty),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp
                ),
                color = textColor,
                fontWeight = if (isTotalColumn) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RecapTotalCell(
    qty: Long,
    width: Dp
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(48.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(
            text = formatNumber(qty),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp
            ),
            color = if (qty < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoreStockRecapDetailSheet(
    row: StoreCategoryStockRow,
    movements: List<StockMovement>,
    isOwner: Boolean,
    readOnly: Boolean = false,
    onDismiss: () -> Unit,
    onEditInitialStock: () -> Unit,
    onOpenMovementSheet: () -> Unit,
    onOpenDailyInput: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val store = row.store
    val snap = row.stockSnapshot

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(store.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${store.resolvedChannel.displayName} · ID: ${store.id}" +
                                (if (store.spgName.isNotBlank()) " · SPG: ${store.spgName}" else ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                }
            }

            // Summary Stock Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailMetricCard("Sisa Reguler", "${formatNumber(snap.remainingReg)} pcs", snap.remainingReg <= 0L, Modifier.weight(1f))
                DetailMetricCard("Sisa Baru", "${formatNumber(snap.remainingNew)} pcs", snap.remainingNew <= 0L, Modifier.weight(1f))
                DetailMetricCard("Total Stok", "${formatNumber(snap.remainingTotal)} pcs", snap.remainingTotal <= 0L, Modifier.weight(1f))
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Catatan Stok Awal",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Reg ${formatNumber(snap.initReg)} · Baru ${formatNumber(snap.initNew)} (Total ${formatNumber(snap.initTotal)} pcs)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Per-Category Breakdown
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Rincian Sisa Stok per Kategori", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    ProductCategory.entries.forEach { cat ->
                        val catQty = row.remainingFor(cat)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(cat.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${formatNumber(catQty)} pcs",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    catQty <= 0L -> MaterialTheme.colorScheme.error
                                    catQty <= LOW_STOCK_THRESHOLD -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }
            }

            // Quick Action Buttons (hidden in Owner Read-Only monitoring mode)
            if (!readOnly) {
                if (isOwner) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onEditInitialStock,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("rekap_detail_edit_stock_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Edit Stok Awal", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = onOpenMovementSheet,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("rekap_detail_movement_button")
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mutasi / Terima", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (!isOwner) {
                    OutlinedButton(
                        onClick = onOpenDailyInput,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("rekap_detail_daily_button")
                    ) {
                        Icon(Icons.Rounded.EditCalendar, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Buka Input Penjualan Harian Toko Ini")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Recent Movements for this store
            Text(
                text = "Riwayat Mutasi Toko (${movements.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            if (movements.isEmpty()) {
                Text(
                    text = "Belum ada mutasi stok tercatat untuk toko ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                movements.take(15).forEach { mov ->
                    val (sj, extra) = splitSjAndNote(mov.note)
                    val isAdd = mov.resolvedType.sign > 0
                    val statusTag = if (mov.status.isNotBlank() && mov.resolvedStatus != MovementStatus.CONFIRMED) {
                        " [${mov.resolvedStatus.label}]"
                    } else ""
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${mov.resolvedType.label}$statusTag",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildList {
                                        add(formatDateDisplay(mov.dateKey))
                                        if (mov.productCategory.isNotBlank()) add(mov.resolvedCategory.label)
                                        if (sj.isNotBlank()) add(sj)
                                        if (extra.isNotBlank()) add(extra)
                                    }.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${if (isAdd) "+" else "-"}${formatNumber(mov.qty)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                fontWeight = FontWeight.Bold,
                                color = if (isAdd) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailMetricCard(
    label: String,
    value: String,
    isWarning: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                fontWeight = FontWeight.Bold,
                color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
