package com.example.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FirestoreSyncState
import com.example.data.GudangBucketFilter
import com.example.data.MovementStatus
import com.example.data.MovementType
import com.example.data.ProductCategory
import com.example.data.SalesChannel
import com.example.data.StockBucket
import com.example.data.StockMovement
import com.example.data.StockMovementItemDraft
import com.example.data.StoreOutlet
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.computeFilteredWarehouseSnapshot
import com.example.data.computeWarehouseDailyActivitySummary
import com.example.data.computeWarehouseRunningBalances
import com.example.data.computeWarehouseSkuStatusRows
import com.example.data.computeWarehouseStockSnapshot
import com.example.data.dateKeyFromDate
import com.example.data.filterWarehouseMovements
import com.example.data.formatDateDisplay
import com.example.data.formatNumber
import com.example.data.formatRupiah
import com.example.data.isWarehouseMovement
import com.example.data.monthFullName
import com.example.data.parseDateKeyParts
import com.example.data.parseLongInput
import com.example.data.splitSjAndNote
import com.example.data.stripManualRefPrefix
import com.example.data.todayDateKey
import com.example.ui.components.FirestoreErrorBanner
import com.example.ui.components.FirestoreSyncStatusBadge
import com.example.ui.components.PendingConfirmationSheet
import com.example.ui.components.PendingReturnApprovalBanner
import com.example.ui.components.SavedSuratJalanPreviewDialog
import com.example.ui.components.StockMovementSheet
import com.example.ui.components.WarehouseDailyActivityCard
import com.example.ui.components.WarehouseSkuStatusTable
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ThemeMode
import java.util.Date

private data class PendingStokAwalSave(
    val conflictId: String?,
    val existingQty: Long?,
    val existingLabel: String,
    val dateKey: String,
    val sku: String,
    val productCategory: ProductCategory,
    val stockBucket: StockBucket,
    val qty: Long,
    val note: String
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun GudangHomeScreen(
    profileState: UiState<UserProfile?>,
    storesState: UiState<List<StoreOutlet>>,
    stockMovementsState: UiState<List<StockMovement>>,
    isSaving: Boolean,
    assignedStoreIds: List<String> = emptyList(),
    isRealOwner: Boolean = false,
    previewGudangMode: Boolean = false,
    onExitPreviewGudang: () -> Unit = {},
    onUpdateGudangInitialStock: (initialStock: Long, onDone: () -> Unit) -> Unit = { _, _ -> },
    onSaveGudangStokAwal: (
        existingId: String?,
        dateKey: String,
        sku: String,
        productCategory: ProductCategory,
        stockBucket: StockBucket,
        qty: Long,
        note: String,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onEditStockMovement: (movementId: String, dateKey: String, qty: Long, unitPrice: Long, note: String, onDone: () -> Unit) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteStockMovement: (String) -> Unit = {},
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
    themeMode: ThemeMode = ThemeMode.DARK,
    onToggleTheme: () -> Unit = {},
    onOpenSettings: () -> Unit,
    syncState: FirestoreSyncState = FirestoreSyncState(),
    onRefreshData: () -> Unit = {}
) {
    val profile = (profileState as? UiState.Success)?.data
    val reportTitle = profile?.storeName ?: "IE-BE Sales"
    val legacyInitialWarehouseStock = profile?.gudangInitialStock ?: 0L
    val stores = (storesState as? UiState.Success)?.data.orEmpty().filter { it.active }
    val branchStores = remember(stores) {
        stores.filter { it.id != "HO" && it.id != "GUDANG_HO" }
    }
    val allMovements = (stockMovementsState as? UiState.Success)?.data.orEmpty()
    val warehouseMovements = remember(allMovements) {
        allMovements.filter(::isWarehouseMovement)
    }
    val warehouseSnapshot = remember(legacyInitialWarehouseStock, warehouseMovements) {
        computeWarehouseStockSnapshot(legacyInitialWarehouseStock, warehouseMovements)
    }
    val runningBalances = remember(legacyInitialWarehouseStock, warehouseMovements) {
        computeWarehouseRunningBalances(legacyInitialWarehouseStock, warehouseMovements)
    }
    val dailyActivitySummary = remember(warehouseMovements) {
        computeWarehouseDailyActivitySummary(warehouseMovements, todayDateKey())
    }
    val skuStatusRows = remember(warehouseMovements, legacyInitialWarehouseStock) {
        computeWarehouseSkuStatusRows(warehouseMovements, legacyInitialWarehouseStock)
    }

    // Filter states for real-time per-periode / kategori / jenis / SKU breakdown
    var selectedMonthFilter by remember { mutableStateOf("") }
    var selectedBucketFilter by remember { mutableStateOf(GudangBucketFilter.ALL) }
    var selectedCategoryFilter by remember { mutableStateOf<ProductCategory?>(null) }
    var skuSearchQuery by remember { mutableStateOf("") }

    val availableMonthKeys = remember(warehouseMovements) {
        val currentMonth = todayDateKey().take(7)
        (warehouseMovements.mapNotNull { mov ->
            if (mov.dateKey.length >= 7) mov.dateKey.take(7) else null
        } + currentMonth)
            .distinct()
            .sortedDescending()
    }
    val availableSkus = remember(warehouseMovements) {
        warehouseMovements.mapNotNull { it.sku.trim().takeIf { s -> s.isNotEmpty() } }
            .distinct()
            .sorted()
    }
    val hasActiveFilter = selectedMonthFilter.isNotEmpty() ||
        selectedBucketFilter != GudangBucketFilter.ALL ||
        selectedCategoryFilter != null ||
        skuSearchQuery.isNotBlank()

    val filteredWarehouseMovements = remember(
        warehouseMovements,
        selectedMonthFilter,
        selectedBucketFilter,
        selectedCategoryFilter,
        skuSearchQuery
    ) {
        filterWarehouseMovements(
            movements = warehouseMovements,
            monthPrefixFilter = selectedMonthFilter,
            bucketFilter = selectedBucketFilter,
            categoryFilter = selectedCategoryFilter,
            skuFilter = skuSearchQuery
        )
    }
    val filteredSnapshot = remember(
        hasActiveFilter,
        legacyInitialWarehouseStock,
        warehouseSnapshot,
        warehouseMovements,
        selectedMonthFilter,
        selectedBucketFilter,
        selectedCategoryFilter,
        skuSearchQuery
    ) {
        if (!hasActiveFilter) {
            warehouseSnapshot
        } else {
            computeFilteredWarehouseSnapshot(
                legacyInitialStock = legacyInitialWarehouseStock,
                allWarehouseMovements = warehouseMovements,
                monthPrefixFilter = selectedMonthFilter,
                bucketFilter = selectedBucketFilter,
                categoryFilter = selectedCategoryFilter,
                skuFilter = skuSearchQuery
            )
        }
    }

    val disputedOrRejected = remember(allMovements) {
        allMovements.filter {
            it.resolvedStatus == MovementStatus.REJECTED || it.resolvedStatus == MovementStatus.DISPUTED
        }
    }
    val pendingBranchReceipts = remember(allMovements) {
        allMovements.filter { it.isPendingReceipt }
    }
    val pendingReturns = remember(allMovements) {
        allMovements.filter { it.isPendingReturnApproval }
    }

    var showStockMovementSheet by remember { mutableStateOf(false) }
    var showPendingConfirmationSheet by remember { mutableStateOf(false) }
    var stockMovementInitialStoreId by remember { mutableStateOf("") }
    var stockMovementInitialType by remember { mutableStateOf(MovementType.TRANSFER_OUT) }
    var receiveNewMode by remember { mutableStateOf(false) }
    var previewSavedMovement by remember { mutableStateOf<StockMovement?>(null) }
    var showStokAwalDialog by remember { mutableStateOf(false) }
    var editingStokAwalTarget by remember { mutableStateOf<StockMovement?>(null) }
    var showLegacyInitialStockDialog by remember { mutableStateOf(false) }
    var deleteMovementTarget by remember { mutableStateOf<StockMovement?>(null) }
    var editMovementTarget by remember { mutableStateOf<StockMovement?>(null) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = reportTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = when {
                                        assignedStoreIds.size == 1 ->
                                            "Mode Gudang · Toko ${assignedStoreIds.first()}"
                                        assignedStoreIds.size in 2..3 ->
                                            "Mode Gudang · ${assignedStoreIds.size} Toko (${assignedStoreIds.joinToString(", ")})"
                                        assignedStoreIds.size > 3 ->
                                            "Mode Gudang · ${assignedStoreIds.size} Toko"
                                        else ->
                                            "Mode Gudang · Semua Toko"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        FirestoreSyncStatusBadge(syncState = syncState)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleTheme,
                            modifier = Modifier.testTag("toggle_theme_button")
                        ) {
                            Icon(
                                imageVector = if (themeMode == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = "Ganti tema terang atau gelap",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("open_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Pengaturan & Akun",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            if (isRealOwner && previewGudangMode) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Pratinjau Mode Gudang (Admin)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            TextButton(
                                onClick = onExitPreviewGudang,
                                modifier = Modifier.testTag("exit_preview_gudang_button")
                            ) {
                                Text("Kembali", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            val warehouseError = (stockMovementsState as? UiState.Error)?.message
                ?: (storesState as? UiState.Error)?.message
            if (warehouseError != null) {
                item {
                    FirestoreErrorBanner(
                        title = "Gagal menyinkronkan data gudang",
                        message = warehouseError,
                        onRetry = onRefreshData
                    )
                }
            }

            // Hero Action Card: Operasional Gudang + Input Stok Awal
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocalShipping,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Operasional Gudang",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Kirim Barang (notif SPG), Terima Barang (konfirmasi SPG), Supplier & Retur (persetujuan SPV).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Row 1 Actions: Kirim Barang ke Toko & Terima Baru
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    receiveNewMode = false
                                    stockMovementInitialStoreId = branchStores.firstOrNull()?.id ?: stores.firstOrNull()?.id.orEmpty()
                                    stockMovementInitialType = MovementType.TRANSFER_OUT
                                    showStockMovementSheet = true
                                },
                                enabled = branchStores.isNotEmpty() && !isSaving,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("gudang_send_transfer_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalShipping,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Kirim Barang",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = {
                                    receiveNewMode = true
                                    stockMovementInitialStoreId = stores.firstOrNull()?.id.orEmpty()
                                    stockMovementInitialType = MovementType.IN_NEW
                                    showStockMovementSheet = true
                                },
                                enabled = !isSaving,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("gudang_receive_new_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NewReleases,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Terima Barang",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Row 2 Actions: Terima dari Supplier & Terima Retur
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    receiveNewMode = false
                                    stockMovementInitialStoreId = stores.firstOrNull()?.id.orEmpty()
                                    stockMovementInitialType = MovementType.IN_NEW
                                    showStockMovementSheet = true
                                },
                                enabled = !isSaving,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gudang_receive_supplier_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddCircleOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Terima Supplier", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                            }

                            OutlinedButton(
                                onClick = {
                                    receiveNewMode = false
                                    stockMovementInitialStoreId = branchStores.firstOrNull()?.id ?: stores.firstOrNull()?.id.orEmpty()
                                    stockMovementInitialType = MovementType.RETURN_OLD
                                    showStockMovementSheet = true
                                },
                                enabled = branchStores.isNotEmpty() && !isSaving,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gudang_receive_return_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Terima Retur", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        // Input / Atur Stok Awal Gudang (Accessible to Admin & Gudang)
                        OutlinedButton(
                            onClick = {
                                editingStokAwalTarget = null
                                showStokAwalDialog = true
                            },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("gudang_input_stok_awal_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Input / Atur Stok Awal Gudang",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                    }
                }
            }

            if (pendingReturns.isNotEmpty()) {
                item {
                    PendingReturnApprovalBanner(
                        pendingReturns = pendingReturns,
                        isSaving = isSaving,
                        canApprove = false,
                        onApproveOrRejectReturn = { _, _, _, _ -> }
                    )
                }
            }

            // KPI Cards Grid: Stok Awal Gudang & Stok Akhir Gudang (2 top) + Formula + 3 Operational KPIs
            item {
                val stockLow = filteredSnapshot.currentStock <= 0L
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Card 1: Stok Awal Gudang (with edit/input icon button)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gudang_kpi_stok_awal_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(start = 12.dp, top = 10.dp, end = 4.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Stok Awal Gudang",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            editingStokAwalTarget = null
                                            showStokAwalDialog = true
                                        },
                                        enabled = !isSaving,
                                        modifier = Modifier.testTag("gudang_kpi_stok_awal_edit_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Input atau ubah Stok Awal Gudang",
                                            tint = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${formatNumber(filteredSnapshot.initialStock)} pcs",
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (hasActiveFilter) "Sesuai filter aktif" else "Saldo cutoff & awal",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Card 2: Stok Akhir Gudang
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(
                                1.dp,
                                if (stockLow) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gudang_current_stock_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Inventory2,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Stok Akhir Gudang",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${formatNumber(filteredSnapshot.currentStock)} pcs",
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = if (stockLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (hasActiveFilter) "Sesuai filter aktif" else "Total stok tersedia",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Formula strip: Stok Akhir = Stok Awal + Supplier - Kirim - Retur
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().testTag("gudang_formula_strip")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Rumus: Stok Awal + Supplier − Kirim ke Toko − Retur ke HO",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${formatNumber(filteredSnapshot.initialStock)} + ${formatNumber(filteredSnapshot.supplierIn)} − ${formatNumber(filteredSnapshot.transferOutToStores)} − ${formatNumber(filteredSnapshot.returnFromStores)} = ${formatNumber(filteredSnapshot.currentStock)} pcs",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                fontWeight = FontWeight.Bold,
                                color = if (stockLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // 3 Operational KPI Boxes: Kirim ke Toko, Dari Supplier, Retur ke HO
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GudangStatBox(
                            label = "Kirim ke Toko",
                            value = "${formatNumber(filteredSnapshot.transferOutToStores)} pcs",
                            modifier = Modifier.weight(1f)
                        )
                        GudangStatBox(
                            label = "Dari Supplier",
                            value = "${formatNumber(filteredSnapshot.supplierIn)} pcs",
                            modifier = Modifier.weight(1f)
                        )
                        GudangStatBox(
                            label = "Retur ke HO",
                            value = "${formatNumber(filteredSnapshot.returnFromStores)} pcs",
                            isError = filteredSnapshot.returnFromStores > 0L,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Live Filter Section: Periode, Jenis, Kategori, & SKU
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().testTag("gudang_filter_card")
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
                            Text(
                                text = "Filter Stok & Riwayat Gudang",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (hasActiveFilter) {
                                TextButton(
                                    onClick = {
                                        selectedMonthFilter = ""
                                        selectedBucketFilter = GudangBucketFilter.ALL
                                        selectedCategoryFilter = null
                                        skuSearchQuery = ""
                                    },
                                    modifier = Modifier.testTag("gudang_reset_filter_button")
                                ) {
                                    Text("Reset")
                                }
                            }
                        }

                        // Period chips
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedMonthFilter.isEmpty(),
                                onClick = { selectedMonthFilter = "" },
                                label = { Text("Semua Periode") },
                                modifier = Modifier.testTag("filter_period_all")
                            )
                            availableMonthKeys.forEach { ym ->
                                val parts = ym.split("-")
                                val y = parts.getOrNull(0).orEmpty()
                                val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
                                FilterChip(
                                    selected = selectedMonthFilter == ym,
                                    onClick = { selectedMonthFilter = if (selectedMonthFilter == ym) "" else ym },
                                    label = { Text("${monthFullName(m)} $y") },
                                    modifier = Modifier.testTag("filter_period_$ym")
                                )
                            }
                        }

                        // Bucket + Category chips
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            GudangBucketFilter.entries.forEach { bFilter ->
                                FilterChip(
                                    selected = selectedBucketFilter == bFilter,
                                    onClick = { selectedBucketFilter = bFilter },
                                    label = { Text(bFilter.label) },
                                    modifier = Modifier.testTag("filter_bucket_${bFilter.name}")
                                )
                            }
                            ProductCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategoryFilter == cat,
                                    onClick = {
                                        selectedCategoryFilter = if (selectedCategoryFilter == cat) null else cat
                                    },
                                    label = { Text(cat.label) },
                                    modifier = Modifier.testTag("filter_cat_${cat.name}")
                                )
                            }
                        }

                        // SKU Search & quick chips
                        OutlinedTextField(
                            value = skuSearchQuery,
                            onValueChange = { skuSearchQuery = it.take(60) },
                            label = { Text("Cari SKU / Produk / Catatan") },
                            placeholder = { Text("Mis. SKU-001 atau nama produk") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = if (skuSearchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { skuSearchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian SKU")
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("gudang_sku_filter_input")
                        )

                        if (availableSkus.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                availableSkus.take(12).forEach { sku ->
                                    FilterChip(
                                        selected = skuSearchQuery.equals(sku, ignoreCase = true),
                                        onClick = {
                                            skuSearchQuery = if (skuSearchQuery.equals(sku, ignoreCase = true)) "" else sku
                                        },
                                        label = { Text(sku, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (disputedOrRejected.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gudang_shipment_alerts_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ReportProblem,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Notifikasi Kiriman Ditolak / Selisih (${disputedOrRejected.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            disputedOrRejected.take(5).forEach { mov ->
                                val isRejected = mov.resolvedStatus == MovementStatus.REJECTED
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${mov.storeName}${mov.resolvedReferenceNo.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (isRejected) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                Text(
                                                    text = if (isRejected) "DITOLAK" else "SELISIH",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isRejected) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (isRejected) {
                                                "Tgl ${formatDateDisplay(mov.dateKey)} · Dikirim ${formatNumber(mov.resolvedSentQty)} pcs · Diterima 0 pcs"
                                            } else {
                                                "Tgl ${formatDateDisplay(mov.dateKey)} · Dikirim ${formatNumber(mov.resolvedSentQty)} pcs · Diterima ${formatNumber(mov.quantityReceived)} pcs"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (mov.confirmationNote.isNotBlank()) {
                                            Text(
                                                text = "Alasan SPG: ${mov.confirmationNote}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (pendingBranchReceipts.isNotEmpty()) {
                item {
                    val totalWaitingQty = pendingBranchReceipts.sumOf { it.resolvedSentQty }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPendingConfirmationSheet = true }
                            .testTag("gudang_pending_summary_strip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalShipping,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${pendingBranchReceipts.size} pengiriman (${formatNumber(totalWaitingQty)} pcs) masih berstatus PENDING konfirmasi SPG toko.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Lihat",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            // Store quick-access list
            item {
                Text(
                    text = "Pilih Toko (${stores.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            when (storesState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Text(
                            text = storesState.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                is UiState.Success -> {
                    if (stores.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (assignedStoreIds.isNotEmpty()) {
                                        "Akun Gudang dikunci ke toko: ${assignedStoreIds.joinToString(", ")}. Toko tersebut belum dibuat oleh Owner."
                                    } else {
                                        "Belum ada cabang toko aktif yang terdaftar di sistem. Hubungi Owner untuk menambahkan cabang toko."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(stores, key = { it.id }) { store ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Storefront,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = store.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${store.resolvedChannel.displayName} · ID: ${store.id}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                stockMovementInitialStoreId = store.id
                                                stockMovementInitialType = MovementType.TRANSFER_OUT
                                                showStockMovementSheet = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("gudang_transfer_store_${store.id}")
                                        ) {
                                            Text("Kirim", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                stockMovementInitialStoreId = store.id
                                                stockMovementInitialType = MovementType.RETURN_OLD
                                                showStockMovementSheet = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            ),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("gudang_return_store_${store.id}")
                                        ) {
                                            Text("Retur", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Riwayat Operasional Gudang
            item {
                Text(
                    text = if (hasActiveFilter) {
                        "Riwayat Operasional Gudang (${filteredWarehouseMovements.size} dari ${warehouseMovements.size})"
                    } else {
                        "Riwayat Operasional Gudang (${warehouseMovements.size})"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (filteredWarehouseMovements.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (hasActiveFilter) {
                                "Tidak ada transaksi gudang yang cocok dengan filter aktif."
                            } else {
                                "Belum ada transaksi operasional gudang yang tercatat."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(filteredWarehouseMovements.take(50), key = { it.id }) { mov ->
                    val sj = splitSjAndNote(mov.note).first
                    val cleanNote = stripManualRefPrefix(mov.note)
                    val isStokAwal = mov.resolvedType == MovementType.STOK_AWAL
                    val isReturn = mov.resolvedType.isReturnType
                    val isSupplier = mov.resolvedType == MovementType.IN_NEW || mov.resolvedType == MovementType.IN_REGULAR
                    val isTransferOut = mov.resolvedType == MovementType.TRANSFER_OUT

                    val opTitle = when {
                        isStokAwal -> "Stok Awal Gudang${if (mov.sku.isNotBlank()) " · ${mov.sku}" else ""}"
                        isTransferOut -> "Kirim ke Toko · ${mov.counterpartStoreName.ifBlank { mov.storeName }}"
                        isReturn -> {
                            val retLabel = when {
                                mov.productCategory == ProductCategory.SP.name -> "SP"
                                mov.resolvedType == MovementType.RETURN_NEW ||
                                    (mov.resolvedType == MovementType.OUT_RETURN && mov.resolvedBucket == StockBucket.NEW) -> "Barang Baru"
                                else -> "Barang Lama"
                            }
                            "Retur ke HO ($retLabel) · dari ${mov.storeName}"
                        }
                        isSupplier -> "Terima dari Supplier · ${mov.counterpartStoreName.ifBlank { "Pabrik/Supplier" }}"
                        else -> "${mov.resolvedType.label} · ${mov.storeName}"
                    }

                    val badgeBg = when {
                        isStokAwal -> MaterialTheme.colorScheme.surfaceContainerHigh
                        isReturn -> MaterialTheme.colorScheme.errorContainer
                        isSupplier -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f)
                    }
                    val badgeFg = when {
                        isStokAwal -> MaterialTheme.colorScheme.onSurface
                        isReturn -> MaterialTheme.colorScheme.onErrorContainer
                        isSupplier -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.onErrorContainer
                    }
                    val badgeAction = when {
                        isStokAwal -> "Saldo Awal"
                        isReturn && mov.isPendingReturnApproval -> "Menunggu SPV"
                        isReturn && mov.resolvedStatus == MovementStatus.REJECTED -> "Retur Ditolak"
                        isReturn -> "Retur HO"
                        isSupplier -> "Masuk"
                        else -> "Kirim"
                    }
                    val signStr = if (isTransferOut || isReturn) "-" else "+"
                    val balanceAfter = runningBalances[mov.id]

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = opTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val displaySj = mov.resolvedReferenceNo.ifBlank { sj }
                                val detailParts = buildList {
                                    add(formatDateDisplay(mov.dateKey))
                                    if (mov.sku.isNotBlank() && !isStokAwal) add("SKU: ${mov.sku}")
                                    if (mov.productCategory.isNotBlank()) add(mov.resolvedCategory.label)
                                    add(mov.resolvedBucket.shortLabel)
                                    if (displaySj.isNotBlank()) add(displaySj)
                                    if (mov.subtotal > 0L) add(formatRupiah(mov.subtotal))
                                }
                                Text(
                                    text = detailParts.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (cleanNote.isNotBlank()) {
                                    Text(
                                        text = cleanNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (mov.submittedByEmail.isNotBlank()) {
                                    Text(
                                        text = "Oleh: ${mov.submittedByEmail}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = badgeBg,
                                        border = if (isStokAwal) {
                                            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                        } else null
                                    ) {
                                        Text(
                                            text = "$signStr${formatNumber(mov.qty)} pcs ($badgeAction)",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                            fontWeight = FontWeight.Bold,
                                            color = badgeFg,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    if (balanceAfter != null) {
                                        Text(
                                            text = "Saldo: ${formatNumber(balanceAfter)} pcs",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { previewSavedMovement = mov },
                                    modifier = Modifier.testTag("preview_gudang_sj_${mov.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ReceiptLong,
                                        contentDescription = "Pratinjau surat jalan",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (isRealOwner || isStokAwal) {
                                    IconButton(
                                        onClick = {
                                            if (isStokAwal) {
                                                editingStokAwalTarget = mov
                                                showStokAwalDialog = true
                                            } else {
                                                editMovementTarget = mov
                                            }
                                        },
                                        enabled = !isSaving,
                                        modifier = Modifier.testTag("edit_gudang_movement_${mov.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Ubah transaksi gudang",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (isRealOwner) {
                                    IconButton(
                                        onClick = { deleteMovementTarget = mov },
                                        enabled = !isSaving,
                                        modifier = Modifier.testTag("delete_gudang_movement_${mov.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Hapus transaksi gudang",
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

            // Bottom Area: Ringkasan Aktivitas Harian & Tabel Status SKU Real-Time
            item {
                Spacer(modifier = Modifier.height(4.dp))
                WarehouseDailyActivityCard(summary = dailyActivitySummary)
            }

            item {
                WarehouseSkuStatusTable(
                    rows = skuStatusRows,
                    activeSkuFilter = skuSearchQuery,
                    onSelectSku = { skuSearchQuery = it }
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    previewSavedMovement?.let { mov ->
        SavedSuratJalanPreviewDialog(
            movement = mov,
            allMovements = warehouseMovements,
            onDismiss = { previewSavedMovement = null }
        )
    }

    if (showStokAwalDialog) {
        GudangStokAwalDialog(
            editingTarget = editingStokAwalTarget,
            existingStokAwalMovements = warehouseMovements.filter { it.resolvedType == MovementType.STOK_AWAL },
            availableSkus = availableSkus,
            currentWarehouseSnapshot = warehouseSnapshot,
            isRealOwner = isRealOwner,
            isSaving = isSaving,
            onDismiss = {
                showStokAwalDialog = false
                editingStokAwalTarget = null
            },
            onOpenLegacyGlobal = {
                showStokAwalDialog = false
                editingStokAwalTarget = null
                showLegacyInitialStockDialog = true
            },
            onSaveConfirmed = { targetId, dateKey, sku, category, bucket, qty, note ->
                onSaveGudangStokAwal(targetId, dateKey, sku, category, bucket, qty, note) {
                    showStokAwalDialog = false
                    editingStokAwalTarget = null
                }
            }
        )
    }

    if (showLegacyInitialStockDialog && isRealOwner) {
        var initInput by remember(legacyInitialWarehouseStock) {
            mutableStateOf(if (legacyInitialWarehouseStock > 0L) legacyInitialWarehouseStock.toString() else "")
        }
        val parsedInit = parseLongInput(initInput, 100_000_000L)
        val previewEnding = (parsedInit + warehouseSnapshot.stokAwalEntriesTotal) +
            warehouseSnapshot.supplierIn -
            warehouseSnapshot.transferOutToStores -
            warehouseSnapshot.returnFromStores
        AlertDialog(
            onDismissRequest = { showLegacyInitialStockDialog = false },
            title = { Text("Pengaturan Saldo Global Lama") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Saldo awal global ini digabungkan dengan catatan Stok Awal Gudang per SKU/periode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = initInput,
                        onValueChange = { initInput = it.filter { c -> c.isDigit() }.take(9) },
                        label = { Text("Saldo Global Awal (pcs)") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("gudang_initial_stock_dialog_input")
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Estimasi Stok Akhir: ${formatNumber(previewEnding)} pcs",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold,
                            color = if (previewEnding < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateGudangInitialStock(parsedInit) {
                            showLegacyInitialStockDialog = false
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("save_gudang_initial_stock_button")
                ) {
                    Text(if (isSaving) "Menyimpan..." else "Simpan Saldo Global")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLegacyInitialStockDialog = false }) { Text("Batal") }
            }
        )
    }

    deleteMovementTarget?.let { mov ->
        AlertDialog(
            onDismissRequest = { deleteMovementTarget = null },
            title = { Text("Hapus transaksi gudang?") },
            text = {
                Text(
                    "Transaksi sebesar ${formatNumber(mov.qty)} pcs pada ${formatDateDisplay(mov.dateKey)} akan dihapus dan saldo stok gudang akan otomatis dihitung ulang."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteStockMovement(mov.id)
                        deleteMovementTarget = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deleteMovementTarget = null }) { Text("Batal") }
            }
        )
    }

    editMovementTarget?.let { mov ->
        var editQtyText by remember(mov.id) { mutableStateOf(mov.qty.toString()) }
        var editPriceText by remember(mov.id) { mutableStateOf(if (mov.unitPrice > 0L) mov.unitPrice.toString() else "") }
        var editDateKey by remember(mov.id) { mutableStateOf(mov.dateKey) }
        var editNoteText by remember(mov.id) { mutableStateOf(mov.note) }
        val parsedQty = parseLongInput(editQtyText, 10_000_000L)
        val parsedPrice = parseLongInput(editPriceText, 100_000_000_000L)
        AlertDialog(
            onDismissRequest = { editMovementTarget = null },
            title = { Text("Ubah Transaksi Gudang") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${mov.resolvedType.label} · ${mov.counterpartStoreName.ifBlank { mov.storeName }}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = editQtyText,
                        onValueChange = { editQtyText = it.filter { c -> c.isDigit() }.take(7) },
                        label = { Text("Jumlah (pcs) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editDateKey,
                        onValueChange = { editDateKey = it.take(10) },
                        label = { Text("Tanggal (YYYY-MM-DD)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editPriceText,
                        onValueChange = { editPriceText = it.filter { c -> c.isDigit() }.take(11) },
                        label = { Text("Harga Satuan (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editNoteText,
                        onValueChange = { editNoteText = it.take(200) },
                        label = { Text("No. SJ & Catatan") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditStockMovement(mov.id, editDateKey, parsedQty, parsedPrice, editNoteText) {
                            editMovementTarget = null
                        }
                    },
                    enabled = !isSaving && parsedQty > 0L && editDateKey.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))
                ) {
                    Text(if (isSaving) "Menyimpan..." else "Simpan & Hitung Ulang")
                }
            },
            dismissButton = {
                TextButton(onClick = { editMovementTarget = null }) { Text("Batal") }
            }
        )
    }

    if (showStockMovementSheet) {
        StockMovementSheet(
            stores = stores,
            movements = warehouseMovements,
            entries = emptyList(),
            initialStoreId = stockMovementInitialStoreId,
            initialType = stockMovementInitialType,
            isSaving = isSaving,
            onDismiss = { showStockMovementSheet = false },
            onSaveMovement = { store, type, bucket, dateKey, qty, counterpart, autoPair, note, onDone ->
                onSaveStockMovement(store, type, bucket, dateKey, qty, counterpart, autoPair, note) {
                    onDone()
                    showStockMovementSheet = false
                }
            },
            onSaveStockMovementsBatch = { store, type, dateKey, items, counterpart, autoPair, note, onDone ->
                onSaveStockMovementsBatch(store, type, dateKey, items, counterpart, autoPair, note) {
                    onDone()
                    showStockMovementSheet = false
                }
            },
            onSaveStore = onSaveStore,
            onDeleteMovement = onDeleteStockMovement,
            onEditMovement = if (isRealOwner) onEditStockMovement else null,
            availableWarehouseStock = warehouseSnapshot.currentStock,
            runningBalances = runningBalances,
            isOwner = isRealOwner,
            restrictToCurrentMonth2026 = false,
            isGudangMode = true,
            preferNewProductSupplier = receiveNewMode
        )
    }

    if (showPendingConfirmationSheet) {
        PendingConfirmationSheet(
            pendingMovements = pendingBranchReceipts,
            isSaving = false,
            readOnly = true,
            onConfirmShipment = { _, _, _, _, _ -> },
            onDismiss = { showPendingConfirmationSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GudangStokAwalDialog(
    editingTarget: StockMovement?,
    existingStokAwalMovements: List<StockMovement>,
    availableSkus: List<String>,
    currentWarehouseSnapshot: com.example.data.WarehouseStockSnapshot,
    isRealOwner: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onOpenLegacyGlobal: () -> Unit,
    onSaveConfirmed: (
        existingId: String?,
        dateKey: String,
        sku: String,
        productCategory: ProductCategory,
        stockBucket: StockBucket,
        qty: Long,
        note: String
    ) -> Unit
) {
    var dateKey by remember(editingTarget?.id) {
        mutableStateOf(editingTarget?.dateKey?.ifBlank { todayDateKey() } ?: todayDateKey())
    }
    var skuText by remember(editingTarget?.id) { mutableStateOf(editingTarget?.sku.orEmpty()) }
    var selectedCategory by remember(editingTarget?.id) {
        mutableStateOf(editingTarget?.resolvedCategory ?: ProductCategory.COUNTER)
    }
    var selectedBucket by remember(editingTarget?.id) {
        mutableStateOf(editingTarget?.resolvedBucket ?: StockBucket.REGULAR)
    }
    var qtyText by remember(editingTarget?.id) {
        mutableStateOf(if (editingTarget != null) editingTarget.qty.toString() else "")
    }
    var noteText by remember(editingTarget?.id) { mutableStateOf(editingTarget?.note.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var pendingOverwriteConfirm by remember { mutableStateOf<PendingStokAwalSave?>(null) }

    val parsedQty = parseLongInput(qtyText, 10_000_000L)
    val isQtyValid = qtyText.isNotBlank() && parsedQty >= 0L
    val isDateValid = dateKey.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))

    val deltaQty = if (editingTarget != null) {
        parsedQty - editingTarget.qty
    } else {
        parsedQty
    }
    val previewEnding = currentWarehouseSnapshot.currentStock + deltaQty

    val firstOfMonthKey = remember {
        val (y, m) = parseDateKeyParts(todayDateKey())
        "${y}-${m.toString().padStart(2, '0')}-01"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (editingTarget != null) "Ubah Stok Awal Gudang" else "Input / Atur Stok Awal Gudang",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Catat saldo awal per tanggal cutoff, SKU/produk, & kategori. Nilai 0 diperbolehkan; angka negatif ditolak.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Tanggal Cutoff
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Cutoff: ${formatDateDisplay(dateKey)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            TextButton(
                                onClick = { showDatePicker = true },
                                modifier = Modifier.testTag("stok_awal_date_picker_button")
                            ) {
                                Text("Ubah")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = dateKey == firstOfMonthKey,
                                onClick = { dateKey = firstOfMonthKey },
                                label = { Text("Awal Bulan") }
                            )
                            FilterChip(
                                selected = dateKey == todayDateKey(),
                                onClick = { dateKey = todayDateKey() },
                                label = { Text("Hari Ini") }
                            )
                        }
                    }
                }

                // SKU / Produk
                OutlinedTextField(
                    value = skuText,
                    onValueChange = { skuText = it.take(80) },
                    label = { Text("SKU / Nama Produk (Opsional)") },
                    placeholder = { Text("Mis. SKU-001 / Kaos Polos") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("stok_awal_sku_input")
                )

                if (availableSkus.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableSkus.take(8).forEach { sku ->
                            FilterChip(
                                selected = skuText.equals(sku, ignoreCase = true),
                                onClick = { skuText = sku },
                                label = { Text(sku, maxLines = 1) }
                            )
                        }
                    }
                }

                // Kategori
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Kategori Produk", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ProductCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = {
                                    selectedCategory = cat
                                    selectedBucket = cat.defaultStockBucket
                                },
                                label = { Text(cat.label) },
                                modifier = Modifier.testTag("stok_awal_cat_${cat.name}")
                            )
                        }
                    }
                }

                // Jenis Stok (Reguler / New Produk Baru)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Jenis Stok *", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StockBucket.entries.forEach { bkt ->
                            FilterChip(
                                selected = selectedBucket == bkt,
                                onClick = { selectedBucket = bkt },
                                label = { Text(bkt.label) },
                                modifier = Modifier.testTag("stok_awal_bucket_${bkt.name}")
                            )
                        }
                    }
                }

                // Qty Stok Awal (>= 0)
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter { c -> c.isDigit() }.take(7) },
                    label = { Text("Qty Stok Awal (pcs) *") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("stok_awal_qty_input")
                )

                // Catatan
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it.take(200) },
                    label = { Text("Catatan") },
                    placeholder = { Text("Mis. Stock opname awal bulan") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("stok_awal_note_input")
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Estimasi Stok Akhir Gudang: ${formatNumber(previewEnding)} pcs",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                        fontWeight = FontWeight.Bold,
                        color = if (previewEnding < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (isRealOwner && editingTarget == null) {
                    TextButton(
                        onClick = onOpenLegacyGlobal,
                        modifier = Modifier.testTag("open_legacy_global_stok_awal_button")
                    ) {
                        Text("Atur Saldo Global Lama (${formatNumber(currentWarehouseSnapshot.baseProfileInitialStock)} pcs)")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanSku = skuText.trim()
                    val matchingExisting = editingTarget ?: existingStokAwalMovements.firstOrNull { existing ->
                        existing.dateKey == dateKey &&
                            existing.resolvedBucket == selectedBucket &&
                            existing.sku.trim().equals(cleanSku, ignoreCase = true)
                    }
                    if (matchingExisting != null) {
                        pendingOverwriteConfirm = PendingStokAwalSave(
                            conflictId = matchingExisting.id,
                            existingQty = matchingExisting.qty,
                            existingLabel = buildString {
                                append(formatDateDisplay(matchingExisting.dateKey))
                                if (matchingExisting.sku.isNotBlank()) append(" · ${matchingExisting.sku}")
                                append(" · ${matchingExisting.resolvedBucket.shortLabel}")
                            },
                            dateKey = dateKey,
                            sku = cleanSku,
                            productCategory = selectedCategory,
                            stockBucket = selectedBucket,
                            qty = parsedQty,
                            note = noteText.trim()
                        )
                    } else {
                        onSaveConfirmed(
                            null,
                            dateKey,
                            cleanSku,
                            selectedCategory,
                            selectedBucket,
                            parsedQty,
                            noteText.trim()
                        )
                    }
                },
                enabled = !isSaving && isQtyValid && isDateValid,
                modifier = Modifier.testTag("save_stok_awal_button")
            ) {
                Text(if (isSaving) "Menyimpan..." else if (editingTarget != null) "Perbarui Stok Awal" else "Simpan Stok Awal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(yearRange = 2024..2030)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        dateKey = dateKeyFromDate(Date(millis))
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

    pendingOverwriteConfirm?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingOverwriteConfirm = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Timpa Data Stok Awal?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Data Stok Awal Gudang untuk ${pending.existingLabel} sudah tercatat sebesar ${formatNumber(pending.existingQty ?: 0L)} pcs.\n\nApakah Anda yakin ingin menimpa menjadi ${formatNumber(pending.qty)} pcs?",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingOverwriteConfirm = null
                        onSaveConfirmed(
                            pending.conflictId,
                            pending.dateKey,
                            pending.sku,
                            pending.productCategory,
                            pending.stockBucket,
                            pending.qty,
                            pending.note
                        )
                    },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("confirm_overwrite_stok_awal_button")
                ) {
                    Text("Ya, Timpa & Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingOverwriteConfirm = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun GudangStatBox(
    label: String,
    value: String,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                fontWeight = FontWeight.Bold,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
