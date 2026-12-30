package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.SelectableDates
import com.example.data.DailySaleEntry
import com.example.data.DailySaleItemDraft
import com.example.data.DiscountPreset
import com.example.data.DiscountScheme
import com.example.data.EntryStatus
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
import com.example.data.buildDailyRecapShareText
import com.example.data.computeStoreStockSnapshot
import com.example.data.dateKeyFromDate
import com.example.data.defaultDiscountSchemes
import com.example.data.filterEntriesForStockPeriod
import com.example.data.filterMovementsForStockPeriod
import com.example.data.formatDateDisplay
import com.example.data.formatDateTime
import com.example.data.formatDiscountLabel
import com.example.data.formatNumber
import com.example.data.formatRupiah
import com.example.data.monthFullName
import com.example.data.parseDateKeyParts
import com.example.data.parseLongInput
import com.example.data.todayDateKey
import com.example.ui.components.CategoryBadge
import com.example.ui.components.ChannelBadge
import com.example.ui.components.DailyStoreProgressCard
import com.example.ui.components.EmptyIllustrationCard
import com.example.ui.components.FirestoreErrorBanner
import com.example.ui.components.FirestoreSyncStatusBadge
import com.example.ui.components.MonthlyStoreBreakdownCard
import com.example.ui.components.ProductCategoryBreakdownCard
import com.example.ui.components.StockAndSalesSummaryCard
import com.example.ui.components.StockMovementSheet
import com.example.ui.components.StoreManagementSheet
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DailySalesScreen(
    storeReportTitle: String,
    storesState: UiState<List<StoreOutlet>>,
    stockMovementsState: UiState<List<StockMovement>>,
    dailyState: UiState<List<DailySaleEntry>>,
    initialChannel: SalesChannel,
    pendingStore: StoreOutlet?,
    onPendingStoreConsumed: () -> Unit,
    isSaving: Boolean,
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
        onDone: () -> Unit
    ) -> Unit,
    onSaveStoresBulk: (
        channel: SalesChannel,
        rawLines: String,
        defaultInitialRegular: Long,
        defaultInitialNew: Long,
        defaultTargetRevenue: Long,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteStore: (String) -> Unit,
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
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onDeleteStockMovement: (String) -> Unit,
    onEditStockMovement: ((movementId: String, dateKey: String, qty: Long, unitPrice: Long, note: String, stockBucket: StockBucket?, productCategory: ProductCategory?, onDone: () -> Unit) -> Unit)? = null,
    onSaveEntry: (
        existingId: String?,
        channel: SalesChannel,
        storeId: String,
        storeName: String,
        spgName: String,
        dateKey: String,
        qty: Long,
        unitPrice: Long,
        discountLabel: String,
        discountAmount: Long,
        productCategory: ProductCategory,
        stockBucket: StockBucket,
        revenue: Long,
        status: EntryStatus,
        note: String,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onSaveEntriesBatch: (
        channel: SalesChannel,
        storeId: String,
        storeName: String,
        spgName: String,
        dateKey: String,
        items: List<DailySaleItemDraft>,
        status: EntryStatus,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    discountSchemes: List<DiscountScheme> = defaultDiscountSchemes(),
    isOwner: Boolean = true,
    canEditSavedReturns: Boolean = isOwner,
    restrictToCurrentMonth2026: Boolean = false,
    assignedStoreIds: List<String> = emptyList(),
    syncState: FirestoreSyncState = FirestoreSyncState(),
    onRefreshData: () -> Unit = {}
) {
    val context = LocalContext.current
    val availableSchemes = remember(discountSchemes) {
        discountSchemes.ifEmpty { defaultDiscountSchemes() }
    }
    val lockedMonth = remember { parseDateKeyParts(todayDateKey()).second }
    val rawMovements = (stockMovementsState as? UiState.Success)?.data.orEmpty()
    val allMovements = remember(rawMovements, restrictToCurrentMonth2026, lockedMonth) {
        if (restrictToCurrentMonth2026) {
            rawMovements.filter { it.year.toInt() == SPG_LOCKED_YEAR && it.monthIndex.toInt() == lockedMonth }
        } else {
            rawMovements
        }
    }
    val rawStores = (storesState as? UiState.Success)?.data.orEmpty()
    val allStores = remember(rawStores, isOwner) {
        if (isOwner) rawStores else rawStores.filter { it.resolvedChannel == SalesChannel.RAMAYANA }
    }
    val activeStores = remember(allStores) {
        allStores.filter { it.active }.sortedWith(
            compareBy({ if (it.resolvedChannel == SalesChannel.RAMAYANA) 0 else 1 }, { it.name.lowercase() })
        )
    }

    var editingId by remember { mutableStateOf<String?>(null) }
    var selectedChannel by remember(isOwner) {
        mutableStateOf(if (isOwner) initialChannel else SalesChannel.RAMAYANA)
    }
    var selectedStoreId by remember { mutableStateOf("") }
    var selectedStoreName by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(ProductCategory.COUNTER) }
    var selectedStockBucket by remember { mutableStateOf(StockBucket.REGULAR) }
    var selectedScheme by remember { mutableStateOf(defaultBaseScheme(availableSchemes)) }
    var spgName by remember { mutableStateOf("") }
    var dateKey by remember { mutableStateOf(todayDateKey()) }
    var qtyText by remember { mutableStateOf("1") }
    var unitPriceText by remember { mutableStateOf("") }
    var cartItems by remember { mutableStateOf(listOf<DailySaleItemDraft>()) }
    var editingCartIndex by remember { mutableStateOf<Int?>(null) }

    var historyStoreFilterId by remember { mutableStateOf("ALL") }
    var showDatePicker by remember { mutableStateOf(false) }
    var showStoreSheet by remember { mutableStateOf(false) }
    var showStockMovementSheet by remember { mutableStateOf(false) }
    var stockMovementInitialType by remember { mutableStateOf(MovementType.TRANSFER_OUT) }
    var deleteTarget by remember { mutableStateOf<DailySaleEntry?>(null) }

    val channelStores = remember(activeStores, selectedChannel, isOwner) {
        val targetChannel = if (isOwner) selectedChannel else SalesChannel.RAMAYANA
        activeStores.filter { it.resolvedChannel == targetChannel }
    }

    LaunchedEffect(pendingStore, isOwner) {
        if (pendingStore != null) {
            if (isOwner || pendingStore.resolvedChannel == SalesChannel.RAMAYANA) {
                selectedChannel = pendingStore.resolvedChannel
                selectedStoreId = pendingStore.id
                selectedStoreName = pendingStore.name
                spgName = pendingStore.spgName
            }
            onPendingStoreConsumed()
        }
    }

    LaunchedEffect(channelStores, selectedChannel, isOwner) {
        if (!isOwner && selectedChannel != SalesChannel.RAMAYANA) {
            selectedChannel = SalesChannel.RAMAYANA
        }
        if (editingId == null && channelStores.isNotEmpty() && channelStores.none { it.id == selectedStoreId }) {
            val firstBranch = channelStores.first()
            selectedStoreId = firstBranch.id
            selectedStoreName = firstBranch.name
            if (spgName.isBlank()) spgName = firstBranch.spgName
        } else if (editingId == null && channelStores.isEmpty()) {
            selectedStoreId = ""
            selectedStoreName = ""
        }
    }

    LaunchedEffect(availableSchemes, editingId) {
        if (editingId == null) {
            val matched = availableSchemes.firstOrNull { it.id == selectedScheme.id }
                ?: availableSchemes.firstOrNull { it.label.equals(selectedScheme.label, ignoreCase = true) }
            selectedScheme = matched ?: defaultBaseScheme(availableSchemes)
        }
    }

    val (activeYear, activeMonth) = parseDateKeyParts(dateKey)
    val qtyValue = parseLongInput(qtyText, 10_000_000L)
    val unitPriceValue = parseLongInput(unitPriceText, 100_000_000_000L)
    val subtotalValue = qtyValue * unitPriceValue
    val discountValue = selectedScheme.discountAmount(subtotalValue)
    val netTotalValue = selectedScheme.netAmount(subtotalValue)
    val netUnitAsp = if (qtyValue > 0L) netTotalValue / qtyValue else 0L

    fun loadEntryIntoForm(entry: DailySaleEntry) {
        editingId = entry.id
        selectedChannel = entry.resolvedChannel
        selectedStoreId = entry.storeId.ifBlank {
            activeStores.firstOrNull { it.resolvedChannel == entry.resolvedChannel }?.id.orEmpty()
        }
        selectedStoreName = entry.storeName.ifBlank { entry.resolvedChannel.displayName }
        selectedCategory = entry.resolvedCategory
        selectedStockBucket = entry.resolvedBucket
        selectedScheme = resolveSchemeForEntry(entry, availableSchemes)
        spgName = entry.spgName
        dateKey = entry.dateKey
        qtyText = entry.qty.coerceAtLeast(1L).toString()
        val inferredUnitPrice = if (entry.unitPrice > 0L) {
            entry.unitPrice
        } else if (entry.qty > 0L) {
            (entry.revenue + entry.discountAmount) / entry.qty
        } else {
            entry.revenue + entry.discountAmount
        }
        unitPriceText = if (inferredUnitPrice > 0L) inferredUnitPrice.toString() else ""
        editingCartIndex = null
    }

    fun selectStoreForForm(store: StoreOutlet) {
        selectedChannel = if (isOwner) store.resolvedChannel else SalesChannel.RAMAYANA
        selectedStoreId = store.id
        selectedStoreName = store.name
        spgName = store.spgName
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Input Harian SPG",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FirestoreSyncStatusBadge(syncState = syncState)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (restrictToCurrentMonth2026) {
                                val storeTag = when {
                                    assignedStoreIds.size == 1 -> " · Toko: ${assignedStoreIds.first()}"
                                    assignedStoreIds.size in 2..3 -> " · ${assignedStoreIds.size} Toko: ${assignedStoreIds.joinToString(", ")}"
                                    assignedStoreIds.size > 3 -> " · ${assignedStoreIds.size} Toko dipilih"
                                    else -> ""
                                }
                                "Periode aktif: ${monthFullName(lockedMonth)} $SPG_LOCKED_YEAR · Cabang RAMAYANA dkk$storeTag"
                            } else {
                                "Diskon otomatis, kategori produk, & rekap stok real-time Firestore."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isOwner) {
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { showStoreSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.height(48.dp).testTag("open_manage_stores_button")
                        ) {
                            Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kelola Toko", maxLines = 1)
                        }
                    }
                }
            }

            // Quick Stock Movement Menu: Penerimaan dari Gudang, Mutasi & Retur
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            stockMovementInitialType = MovementType.IN_NEW
                            showStockMovementSheet = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("daily_quick_terima_button")
                    ) {
                        Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Terima", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            stockMovementInitialType = MovementType.TRANSFER_OUT
                            showStockMovementSheet = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("daily_quick_mutasi_button")
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Mutasi", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            stockMovementInitialType = MovementType.OUT_RETURN
                            showStockMovementSheet = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("daily_quick_retur_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retur HO", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Input Form Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (editingId == null) "Catat Penjualan Toko" else "Edit Entri Harian",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (editingId != null) {
                                TextButton(onClick = {
                                    editingId = null
                                    qtyText = "1"
                                    unitPriceText = ""
                                    selectedScheme = defaultBaseScheme(availableSchemes)
                                }) {
                                    Text("Batal Edit")
                                }
                            }
                        }

                        // Channel selector (hidden in SPG/SPV mode — locked to RAMAYANA dkk)
                        if (isOwner) {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SalesChannel.entries.forEachIndexed { idx, chan ->
                                    SegmentedButton(
                                        selected = selectedChannel == chan,
                                        onClick = {
                                            selectedChannel = chan
                                            val preferred = activeStores.firstOrNull { it.resolvedChannel == chan }
                                            if (preferred != null) {
                                                selectedStoreId = preferred.id
                                                selectedStoreName = preferred.name
                                                if (editingId == null) spgName = preferred.spgName
                                            }
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(idx, SalesChannel.entries.size),
                                        modifier = Modifier.testTag("daily_channel_${chan.name}")
                                    ) {
                                        Text(chan.displayName, maxLines = 1)
                                    }
                                }
                            }
                        }

                        // Branch Store Selector filtered by selected Induk Channel
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Pilih Cabang ${selectedChannel.displayName} (${channelStores.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                channelStores.forEach { store ->
                                    FilterChip(
                                        selected = selectedStoreId == store.id,
                                        onClick = { selectStoreForForm(store) },
                                        leadingIcon = if (selectedStoreId == store.id) {
                                            {
                                                Icon(
                                                    Icons.Rounded.Storefront,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null,
                                        label = { Text(store.name, maxLines = 1) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = if (store.resolvedChannel == SalesChannel.RAMAYANA) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            },
                                            selectedLabelColor = if (store.resolvedChannel == SalesChannel.RAMAYANA) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            }
                                        ),
                                        modifier = Modifier.testTag("select_store_${store.id}")
                                    )
                                }
                                if (isOwner) {
                                    FilterChip(
                                        selected = false,
                                        onClick = { showStoreSheet = true },
                                        label = { Text("+ Cabang ${selectedChannel.shortName}") },
                                        modifier = Modifier.testTag("quick_add_store_chip")
                                    )
                                }
                            }
                            if (channelStores.isEmpty()) {
                                Text(
                                    text = "Belum ada cabang di dalam ${selectedChannel.displayName}. Tekan \"+ Cabang ${selectedChannel.shortName}\" untuk menambahkan.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Tanggal Input Penjualan
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showDatePicker = true }
                                .testTag("daily_date_picker_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.CalendarToday,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Tanggal Input Penjualan",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = formatDateDisplay(dateKey),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Text(
                                    "Ubah Tanggal",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // Product Category Chips (SP, 1H, Counter, New Produk)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Kategori Produk Terjual",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ProductCategory.entries.forEach { cat ->
                                    FilterChip(
                                        selected = selectedCategory == cat,
                                        onClick = {
                                            selectedCategory = cat
                                            selectedStockBucket = cat.defaultStockBucket
                                        },
                                        label = { Text(cat.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.testTag("select_category_${cat.name}")
                                    )
                                }
                            }
                        }

                        // Live Stock Bucket Deduction Selector (auto-follows category, editable)
                        val rawCurrentEntries = (dailyState as? UiState.Success)?.data.orEmpty()
                        val (stockPeriodYear, stockPeriodMonth) = remember(dateKey, restrictToCurrentMonth2026, lockedMonth) {
                            if (restrictToCurrentMonth2026) {
                                SPG_LOCKED_YEAR to lockedMonth
                            } else {
                                parseDateKeyParts(dateKey)
                            }
                        }
                        val currentEntries = remember(rawCurrentEntries, stockPeriodYear, stockPeriodMonth) {
                            filterEntriesForStockPeriod(rawCurrentEntries, stockPeriodYear, stockPeriodMonth)
                        }
                        val periodStockMovements = remember(rawMovements, stockPeriodYear, stockPeriodMonth) {
                            filterMovementsForStockPeriod(rawMovements, stockPeriodYear, stockPeriodMonth)
                        }
                        val selectedStoreObj = allStores.firstOrNull { it.id == selectedStoreId }
                        val liveSnapshot = remember(selectedStoreObj, currentEntries, periodStockMovements) {
                            selectedStoreObj?.let { computeStoreStockSnapshot(it, currentEntries, periodStockMovements) }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Potong Stok Otomatis Dari",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    StockBucket.entries.forEach { bucket ->
                                        val isNew = bucket == StockBucket.NEW
                                        FilterChip(
                                            selected = selectedStockBucket == bucket,
                                            onClick = { selectedStockBucket = bucket },
                                            label = { Text(bucket.label, maxLines = 1) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = if (isNew) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                },
                                                selectedLabelColor = if (isNew) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                }
                                            ),
                                            modifier = Modifier.testTag("select_stock_bucket_${bucket.name}")
                                        )
                                    }
                                }
                                if (liveSnapshot != null) {
                                    val cartRegQty = cartItems.filterIndexed { i, item ->
                                        i != editingCartIndex && item.bucket == StockBucket.REGULAR
                                    }.sumOf { it.qty }
                                    val cartNewQty = cartItems.filterIndexed { i, item ->
                                        i != editingCartIndex && item.bucket == StockBucket.NEW
                                    }.sumOf { it.qty }
                                    val displayReg = liveSnapshot.remainingReg - cartRegQty
                                    val displayNew = liveSnapshot.remainingNew - cartNewQty
                                    val beforeQty = if (selectedStockBucket == StockBucket.NEW) displayNew else displayReg
                                    val afterQty = if (editingId == null) beforeQty - qtyValue else beforeQty
                                    Text(
                                        text = "Sisa ${selectedStoreObj?.name.orEmpty()}: Reguler ${formatNumber(displayReg)} pcs · Baru ${formatNumber(displayNew)} pcs",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = if (displayReg < 0L || displayNew < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (displayReg < 0L || displayNew < 0L) {
                                        Text(
                                            text = "Catatan: Sisa stok minus — periksa Stok Awal toko atau kiriman pending yang belum dikonfirmasi.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    if (cartRegQty > 0L || cartNewQty > 0L) {
                                        Text(
                                            text = "Termasuk keranjang: Reg -${formatNumber(cartRegQty)} pcs · Baru -${formatNumber(cartNewQty)} pcs",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    if (qtyValue > 0L && editingId == null) {
                                        Text(
                                            text = "Setelah simpan → Stok ${selectedStockBucket.shortLabel} menjadi ${formatNumber(afterQty)} pcs",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (afterQty < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        // SPG Name
                        OutlinedTextField(
                            value = spgName,
                            onValueChange = { if (it.length <= 60) spgName = it },
                            label = { Text("Nama SPG Pengisi (Opsional)") },
                            placeholder = { Text("Isi nama SPG yang melapor") },
                            leadingIcon = {
                                Icon(Icons.Rounded.PersonOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("daily_spg_name_input")
                        )

                        // Qty & Harga Satuan
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = qtyText,
                                onValueChange = { qtyText = it.filter { c -> c.isDigit() }.take(7) },
                                label = { Text("Qty (pcs)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(0.75f).testTag("daily_qty_input")
                            )
                            OutlinedTextField(
                                value = unitPriceText,
                                onValueChange = { unitPriceText = it.filter { c -> c.isDigit() }.take(11) },
                                label = { Text("Harga (Rp)") },
                                placeholder = { Text("Harga bandrol / normal") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                supportingText = {
                                    if (unitPriceValue > 0L) Text(formatRupiah(unitPriceValue))
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1.45f).testTag("daily_price_input")
                            )
                        }

                        // Dynamic Discount Scheme Buttons (Configured by Supervisor/Owner in Firestore)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Pilih Diskon",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                availableSchemes.forEach { scheme ->
                                    val isSelected = selectedScheme.id == scheme.id ||
                                        (selectedScheme.firstPct == scheme.firstPct &&
                                            selectedScheme.secondPct == scheme.secondPct &&
                                            selectedScheme.label.equals(scheme.label, ignoreCase = true))
                                    val isNormal = scheme.firstPct == 0 && scheme.secondPct == 0
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { selectedScheme = scheme },
                                        label = {
                                            Text(
                                                text = scheme.label,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = if (isNormal) {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            },
                                            selectedLabelColor = if (isNormal) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            }
                                        ),
                                        modifier = Modifier.testTag("discount_scheme_${scheme.id}")
                                    )
                                }
                            }
                        }

                        // Live Actual Price Summary Box
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Subtotal (${formatNumber(qtyValue)} pcs × ${formatRupiah(unitPriceValue)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatRupiah(subtotalValue),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val effText = if (selectedScheme.firstPct > 0 || selectedScheme.secondPct > 0) {
                                        val effPct = kotlin.math.round(selectedScheme.effectivePercent()).toInt()
                                        "Diskon ${selectedScheme.label} (efektif $effPct%)"
                                    } else {
                                        "Diskon"
                                    }
                                    Text(
                                        text = effText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (discountValue > 0L) "-${formatRupiah(discountValue)}" else "Rp 0",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = if (discountValue > 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Harga Aktual Setelah Diskon",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        if (qtyValue > 1L && netUnitAsp > 0L) {
                                            Text(
                                                text = "Per pcs: ${formatRupiah(netUnitAsp)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = formatRupiah(netTotalValue),
                                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.testTag("daily_net_total_text")
                                    )
                                }
                            }
                        }

                        if (cartItems.isNotEmpty() && editingId == null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("daily_cart_summary_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Keranjang Sementara (${cartItems.size} item)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Total: ${formatNumber(cartItems.sumOf { it.qty })} pcs · ${formatRupiah(cartItems.sumOf { it.netTotal })}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    cartItems.forEachIndexed { index, cartItem ->
                                        val isBeingEdited = editingCartIndex == index
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isBeingEdited) {
                                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerLowest
                                            },
                                            border = if (isBeingEdited) {
                                                BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
                                            } else null,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        CategoryBadge(cartItem.category)
                                                        Surface(
                                                            shape = RoundedCornerShape(4.dp),
                                                            color = if (cartItem.bucket == StockBucket.NEW) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                                                        ) {
                                                            Text(
                                                                text = cartItem.bucket.shortLabel,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                        if (cartItem.resolvedScheme.storedLabel.isNotBlank()) {
                                                            Surface(
                                                                shape = RoundedCornerShape(4.dp),
                                                                color = MaterialTheme.colorScheme.errorContainer
                                                            ) {
                                                                Text(
                                                                    text = cartItem.resolvedScheme.label,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = "${formatNumber(cartItem.qty)} pcs × ${formatRupiah(cartItem.unitPrice)} = ${formatRupiah(cartItem.netTotal)}",
                                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
                                                    )
                                                    if (cartItem.discountAmount > 0L) {
                                                        Text(
                                                            text = "Subtotal ${formatRupiah(cartItem.subtotal)} · Diskon -${formatRupiah(cartItem.discountAmount)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = {
                                                            editingCartIndex = index
                                                            selectedCategory = cartItem.category
                                                            selectedStockBucket = cartItem.bucket
                                                            selectedScheme = cartItem.resolvedScheme
                                                            qtyText = cartItem.qtyText
                                                            unitPriceText = cartItem.priceText
                                                        },
                                                        modifier = Modifier.testTag("edit_cart_item_$index")
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Edit,
                                                            contentDescription = "Ubah item",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            cartItems = cartItems.toMutableList().apply { removeAt(index) }
                                                            when {
                                                                editingCartIndex == index -> {
                                                                    editingCartIndex = null
                                                                    qtyText = "1"
                                                                    unitPriceText = ""
                                                                    selectedScheme = defaultBaseScheme(availableSchemes)
                                                                }
                                                                editingCartIndex != null && editingCartIndex!! > index -> {
                                                                    editingCartIndex = editingCartIndex!! - 1
                                                                }
                                                            }
                                                        },
                                                        modifier = Modifier.testTag("remove_cart_item_$index")
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.DeleteOutline,
                                                            contentDescription = "Hapus item",
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (editingCartIndex != null) {
                                        TextButton(
                                            onClick = {
                                                editingCartIndex = null
                                                qtyText = "1"
                                                unitPriceText = ""
                                                selectedScheme = defaultBaseScheme(availableSchemes)
                                            },
                                            modifier = Modifier.align(Alignment.End)
                                        ) {
                                            Text("Batal Ubah Item")
                                        }
                                    }
                                }
                            }
                        }

                        if (editingId == null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (qtyValue > 0L && unitPriceValue > 0L) {
                                            val updatedItem = DailySaleItemDraft(
                                                id = editingCartIndex?.let { cartItems.getOrNull(it)?.id } ?: java.util.UUID.randomUUID().toString(),
                                                category = selectedCategory,
                                                bucket = selectedStockBucket,
                                                discountScheme = selectedScheme,
                                                qtyText = qtyText,
                                                priceText = unitPriceText
                                            )
                                            val idx = editingCartIndex
                                            cartItems = if (idx != null && idx in cartItems.indices) {
                                                cartItems.toMutableList().apply { set(idx, updatedItem) }
                                            } else {
                                                cartItems + updatedItem
                                            }
                                            editingCartIndex = null
                                            qtyText = "1"
                                            unitPriceText = ""
                                            selectedScheme = defaultBaseScheme(availableSchemes)
                                        }
                                    },
                                    enabled = qtyValue > 0L && unitPriceValue > 0L,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("add_to_cart_button")
                                ) {
                                    Icon(
                                        if (editingCartIndex != null) Icons.Rounded.Edit else Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (editingCartIndex != null) "Simpan Ubah" else "+ Tambah Item", maxLines = 1)
                                }

                                val pendingValidForm = qtyValue > 0L && unitPriceValue > 0L && editingCartIndex == null
                                val totalBatchCount = cartItems.size + (if (pendingValidForm) 1 else 0)
                                Button(
                                    onClick = {
                                        val formDraft = if (pendingValidForm) {
                                            DailySaleItemDraft(
                                                category = selectedCategory,
                                                bucket = selectedStockBucket,
                                                discountScheme = selectedScheme,
                                                qtyText = qtyText,
                                                priceText = unitPriceText
                                            )
                                        } else null
                                        val itemsToSave = if (formDraft != null) {
                                            cartItems + formDraft
                                        } else {
                                            cartItems
                                        }
                                        val effChannel = if (isOwner) selectedChannel else SalesChannel.RAMAYANA
                                        onSaveEntriesBatch(
                                            effChannel,
                                            selectedStoreId,
                                            selectedStoreName.ifBlank { effChannel.displayName },
                                            spgName,
                                            dateKey,
                                            itemsToSave,
                                            EntryStatus.ACTUAL
                                        ) {
                                            cartItems = emptyList()
                                            editingCartIndex = null
                                            qtyText = "1"
                                            unitPriceText = ""
                                            selectedScheme = defaultBaseScheme(availableSchemes)
                                        }
                                    },
                                    enabled = !isSaving && totalBatchCount > 0,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("save_all_cart_button")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            isSaving -> "Menyimpan..."
                                            cartItems.isNotEmpty() -> "Simpan Semua ($totalBatchCount)"
                                            else -> "Simpan Penjualan"
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    onSaveEntry(
                                        editingId,
                                        selectedChannel,
                                        selectedStoreId,
                                        selectedStoreName.ifBlank { selectedChannel.displayName },
                                        spgName,
                                        dateKey,
                                        qtyValue,
                                        unitPriceValue,
                                        selectedScheme.storedLabel,
                                        discountValue,
                                        selectedCategory,
                                        selectedStockBucket,
                                        netTotalValue,
                                        EntryStatus.ACTUAL,
                                        ""
                                    ) {
                                        editingId = null
                                        qtyText = "1"
                                        unitPriceText = ""
                                        selectedScheme = defaultBaseScheme(availableSchemes)
                                    }
                                },
                                enabled = !isSaving && qtyValue > 0L && unitPriceValue > 0L,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_daily_entry_button")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (isSaving) "Menyimpan..." else "Perbarui · ${formatRupiah(netTotalValue)}")
                            }
                        }
                    }
                }
            }

            when (dailyState) {
                is UiState.Loading -> {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        FirestoreErrorBanner(
                            title = "Gagal memuat data penjualan harian",
                            message = dailyState.message,
                            onRetry = onRefreshData
                        )
                    }
                }
                is UiState.Success -> {
                    val entries = dailyState.data.let { raw ->
                        val byChannel = if (isOwner) raw else raw.filter { it.resolvedChannel == SalesChannel.RAMAYANA }
                        if (restrictToCurrentMonth2026) {
                            byChannel.filter { it.year.toInt() == SPG_LOCKED_YEAR && it.monthIndex.toInt() == lockedMonth }
                        } else {
                            byChannel
                        }
                    }
                    val dayEntries = entries.filter { it.dateKey == dateKey }

                    // Stock, Movement & Target Summary Card
                    item {
                        StockAndSalesSummaryCard(
                            stores = activeStores,
                            entries = entries,
                            movements = allMovements,
                            onManageStock = { showStoreSheet = true },
                            onOpenStockMovements = {
                                stockMovementInitialType = MovementType.TRANSFER_OUT
                                showStockMovementSheet = true
                            },
                            isOwner = isOwner
                        )
                    }

                    // Product Category Breakdown Card (SP, 1H, Counter, New Produk)
                    if (entries.isNotEmpty()) {
                        item {
                            ProductCategoryBreakdownCard(entries = entries)
                        }
                    }

                    // Store Status Tracker for active date
                    if (activeStores.isNotEmpty()) {
                        item {
                            DailyStoreProgressCard(
                                dateKey = dateKey,
                                activeStores = activeStores,
                                dayEntries = dayEntries,
                                onSelectPendingStore = { store -> selectStoreForForm(store) },
                                onEditReportedEntry = { entry -> loadEntryIntoForm(entry) },
                                isOwner = isOwner
                            )
                        }
                    }

                    // Monthly per-store breakdown + WhatsApp share
                    if (entries.isNotEmpty() || activeStores.isNotEmpty()) {
                        item {
                            MonthlyStoreBreakdownCard(
                                year = activeYear,
                                monthIndex = activeMonth,
                                entries = entries,
                                onShareWhatsApp = {
                                    val shareText = buildDailyRecapShareText(
                                        storeReportTitle = storeReportTitle,
                                        dateKey = dateKey,
                                        entries = entries,
                                        stores = allStores,
                                        stockMovements = allMovements
                                    )
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Bagikan Rekap Harian"))
                                }
                            )
                        }
                    }

                    // Monthly Accumulator & Sync to Sheet Card
                    val monthEntries = entries.filter {
                        it.resolvedChannel == selectedChannel &&
                            it.year.toInt() == activeYear &&
                            it.monthIndex.toInt() == activeMonth
                    }
                    val sumQty = monthEntries.sumOf { it.qty }
                    val sumDisc = monthEntries.sumOf { it.discountAmount }
                    val sumRev = monthEntries.sumOf { it.revenue }

                    if (monthEntries.isNotEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Total Gabungan ${selectedChannel.displayName} · ${monthFullName(activeMonth)} $activeYear",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(
                                                text = "${monthEntries.size} laporan · ${formatNumber(sumQty)} pcs",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            if (sumDisc > 0L) {
                                                Text(
                                                    text = "Total diskon: -${formatRupiah(sumDisc)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                                )
                                            }
                                        }
                                        Text(
                                            text = formatRupiah(sumRev),
                                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Text(
                                        text = "Terhitung otomatis secara real-time ke Dasbor, Rekap & Analitik via Firebase Firestore.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }

                    // History Header & Store Filter Chips
                    val distinctHistoryStores = entries
                        .filter { it.storeId.isNotBlank() && it.storeName.isNotBlank() }
                        .associate { it.storeId to it.storeName }

                    val filteredEntries = when (historyStoreFilterId) {
                        "ALL" -> entries
                        else -> entries.filter { it.storeId == historyStoreFilterId }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Riwayat Laporan Harian (${filteredEntries.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (distinctHistoryStores.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = historyStoreFilterId == "ALL",
                                        onClick = { historyStoreFilterId = "ALL" },
                                        label = { Text("Semua Toko") },
                                        modifier = Modifier.testTag("history_filter_all")
                                    )
                                    distinctHistoryStores.forEach { (id, name) ->
                                        FilterChip(
                                            selected = historyStoreFilterId == id,
                                            onClick = { historyStoreFilterId = id },
                                            label = { Text(name, maxLines = 1) },
                                            modifier = Modifier.testTag("history_filter_$id")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (filteredEntries.isEmpty()) {
                        item {
                            EmptyIllustrationCard(
                                title = "Belum ada entri harian",
                                description = "Pilih toko, kategori produk (SP / 1H / Counter / New Produk), harga, lalu pilih diskonnya."
                            )
                        }
                    } else {
                        items(filteredEntries, key = { it.id }) { entry ->
                            DailyHistoryCard(
                                entry = entry,
                                isOwner = isOwner,
                                onEdit = { loadEntryIntoForm(entry) },
                                onDelete = { deleteTarget = entry }
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            yearRange = if (restrictToCurrentMonth2026) SPG_LOCKED_YEAR..SPG_LOCKED_YEAR else 2024..2030,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    if (!restrictToCurrentMonth2026) return true
                    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                        timeInMillis = utcTimeMillis
                    }
                    return cal.get(Calendar.YEAR) == SPG_LOCKED_YEAR &&
                        (cal.get(Calendar.MONTH) + 1) == lockedMonth
                }

                override fun isSelectableYear(year: Int): Boolean =
                    if (restrictToCurrentMonth2026) year == SPG_LOCKED_YEAR else true
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val picked = dateKeyFromDate(Date(millis))
                        val (py, pm) = parseDateKeyParts(picked)
                        if (!restrictToCurrentMonth2026 || (py == SPG_LOCKED_YEAR && pm == lockedMonth)) {
                            dateKey = picked
                        }
                    }
                    showDatePicker = false
                }) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showStoreSheet) {
        StoreManagementSheet(
            stores = allStores,
            initialChannel = selectedChannel,
            isSaving = isSaving,
            onDismiss = { showStoreSheet = false },
            onSaveStore = onSaveStore,
            onSaveStoresBulk = onSaveStoresBulk,
            onDeleteStore = { deletedId ->
                if (selectedStoreId == deletedId) {
                    selectedStoreId = ""
                    selectedStoreName = ""
                }
                if (historyStoreFilterId == deletedId) {
                    historyStoreFilterId = "ALL"
                }
                onDeleteStore(deletedId)
            }
        )
    }

    if (showStockMovementSheet) {
        val sheetEntries = (dailyState as? UiState.Success)?.data.orEmpty().let { list ->
            if (restrictToCurrentMonth2026) {
                list.filter { it.year.toInt() == SPG_LOCKED_YEAR && it.monthIndex.toInt() == lockedMonth }
            } else list
        }
        StockMovementSheet(
            stores = allStores,
            movements = allMovements,
            entries = sheetEntries,
            initialStoreId = selectedStoreId,
            initialType = stockMovementInitialType,
            isSaving = isSaving,
            onDismiss = { showStockMovementSheet = false },
            onSaveMovement = onSaveStockMovement,
            onSaveStockMovementsBatch = onSaveStockMovementsBatch,
            onDeleteMovement = if (isOwner) onDeleteStockMovement else ({}),
            onEditMovement = if (isOwner || canEditSavedReturns) onEditStockMovement else null,
            isOwner = isOwner,
            canEditSavedReturns = isOwner || canEditSavedReturns,
            restrictToCurrentMonth2026 = restrictToCurrentMonth2026
        )
    }

    deleteTarget?.let { entry ->
        val storeDesc = if (entry.storeName.isNotBlank()) " · ${entry.storeName}" else ""
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus entri harian?") },
            text = {
                Text("Data ${entry.resolvedChannel.displayName}$storeDesc tanggal ${formatDateDisplay(entry.dateKey)} sebesar ${formatRupiah(entry.revenue)} akan dihapus.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteEntry(entry.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun DailyHistoryCard(
    entry: DailySaleEntry,
    isOwner: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChannelBadge(entry.resolvedChannel)
                    CategoryBadge(entry.resolvedCategory)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (entry.resolvedBucket == StockBucket.NEW) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Text(
                            text = if (entry.resolvedBucket == StockBucket.NEW) "Stok Baru" else "Stok Reguler",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (entry.resolvedBucket == StockBucket.NEW) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (entry.discountLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = entry.discountLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (entry.resolvedStatus == EntryStatus.PRJ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                "PRJ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.storeName.ifBlank { entry.resolvedChannel.displayName },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "· ${formatDateDisplay(entry.dateKey)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (entry.spgName.isNotBlank()) {
                    Text(
                        text = "SPG: ${entry.spgName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (entry.unitPrice > 0L || entry.discountAmount > 0L) {
                    val unitLabel = if (entry.unitPrice > 0L) " × ${formatRupiah(entry.unitPrice)}" else ""
                    Text(
                        text = "Qty ${formatNumber(entry.qty)} pcs$unitLabel = ${formatRupiah(entry.grossAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (entry.discountAmount > 0L) {
                        val tag = if (entry.discountLabel.isNotBlank()) " (${entry.discountLabel})" else ""
                        Text(
                            text = "Diskon$tag: -${formatRupiah(entry.discountAmount)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    Text(
                        text = "${formatNumber(entry.qty)} pcs · ASP ${formatRupiah(entry.asp)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (entry.createdAt != null) {
                    Text(
                        text = "Diinput: ${formatDateTime(entry.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }

                if (entry.submittedByEmail.isNotBlank()) {
                    Text(
                        text = "Oleh: ${entry.submittedByEmail}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }

                if (entry.note.isNotBlank()) {
                    Text(
                        text = entry.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Harga Aktual",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatRupiah(entry.revenue),
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                if (isOwner) {
                    Row {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit entri", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Hapus entri",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun defaultBaseScheme(schemes: List<DiscountScheme>): DiscountScheme =
    schemes.firstOrNull { it.firstPct == 0 && it.secondPct == 0 }
        ?: schemes.firstOrNull()
        ?: defaultDiscountSchemes().first()

private fun resolveSchemeForEntry(
    entry: DailySaleEntry,
    schemes: List<DiscountScheme>
): DiscountScheme {
    val cleanLabel = entry.discountLabel.trim()
    if (cleanLabel.isEmpty()) return defaultBaseScheme(schemes)
    schemes.firstOrNull {
        it.label.equals(cleanLabel, ignoreCase = true) ||
            it.storedLabel.equals(cleanLabel, ignoreCase = true)
    }?.let { return it }
    val digits = cleanLabel.removeSuffix("%").split("+").mapNotNull { it.trim().toIntOrNull() }
    if (digits.size == 1) {
        return DiscountScheme(
            id = "legacy_${digits[0]}",
            label = formatDiscountLabel(digits[0], 0),
            firstPct = digits[0].coerceIn(0, 100),
            secondPct = 0,
            active = true
        )
    }
    if (digits.size >= 2) {
        return DiscountScheme(
            id = "legacy_${digits[0]}_${digits[1]}",
            label = formatDiscountLabel(digits[0], digits[1]),
            firstPct = digits[0].coerceIn(0, 100),
            secondPct = digits[1].coerceIn(0, 100),
            active = true
        )
    }
    val preset = DiscountPreset.fromLabel(cleanLabel)
    return DiscountScheme(
        id = "preset_${preset.name.lowercase()}",
        label = preset.label,
        firstPct = preset.firstPct,
        secondPct = preset.secondPct,
        active = true
    )
}
