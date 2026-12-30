package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChannelFilter
import com.example.data.DailySaleEntry
import com.example.data.DiscountScheme
import com.example.data.FirestoreSyncState
import com.example.data.MovementStatus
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
import com.example.data.buildMonthlyRowsFromDailyEntries
import com.example.data.buildStoreImportTemplateCsv
import com.example.data.computeChannelTotals
import com.example.data.computeMoMPercent
import com.example.data.computeMonthlyAverage
import com.example.data.filterEntriesForStockPeriod
import com.example.data.filterMovementsForStockPeriod
import com.example.data.formatCompactRupiah
import com.example.data.formatDateDisplay
import com.example.data.formatNumber
import com.example.data.resolveCurrentStockMonth
import com.example.data.formatRupiah
import com.example.data.monthShortName
import com.example.data.computeStoreStockSnapshot
import com.example.data.storeImportTemplateFileName
import com.example.data.todayDateKey
import com.example.ui.components.DiscountConfigSheet
import com.example.ui.components.EmptyIllustrationCard
import com.example.ui.components.FirestoreErrorBanner
import com.example.ui.components.FirestoreSyncStatusBadge
import com.example.ui.components.GrowthPill
import com.example.ui.components.BranchCardItem
import com.example.ui.components.IndukCardHeader
import com.example.ui.components.IndukChannelBranchesSection
import com.example.ui.components.IndukEmptyCard
import com.example.ui.components.IndukSummaryStrip
import com.example.ui.components.PendingConfirmationSheet
import com.example.ui.components.PendingReturnApprovalBanner
import com.example.ui.components.ProductCategoryBreakdownCard
import com.example.ui.components.StockMovementSheet
import com.example.ui.components.StoreManagementSheet
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ThemeMode
import androidx.compose.runtime.mutableStateOf

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun DashboardScreen(
    profileState: UiState<UserProfile?>,
    storesState: UiState<List<StoreOutlet>>,
    stockMovementsState: UiState<List<StockMovement>>,
    dailyState: UiState<List<DailySaleEntry>>,
    syncState: FirestoreSyncState = FirestoreSyncState(),
    channelFilter: ChannelFilter,
    selectedYear: Int,
    isSaving: Boolean,
    onSelectChannelFilter: (ChannelFilter) -> Unit,
    onSelectYear: (Int) -> Unit,
    onOpenDaily: () -> Unit,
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
    onConfirmShipment: (
        movement: StockMovement,
        targetStatus: MovementStatus,
        quantityReceived: Long,
        confirmationNote: String,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _ -> },
    onApproveOrRejectReturn: (
        movement: StockMovement,
        approve: Boolean,
        approvalNote: String,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _ -> },
    onDeleteStockMovement: (String) -> Unit,
    onEditStockMovement: ((movementId: String, dateKey: String, qty: Long, unitPrice: Long, note: String, stockBucket: StockBucket?, productCategory: ProductCategory?, onDone: () -> Unit) -> Unit)? = null,
    onOpenSheet: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefreshData: () -> Unit = {},
    themeMode: ThemeMode = ThemeMode.DARK,
    onToggleTheme: () -> Unit = {},
    isOwner: Boolean = true,
    isRealOwner: Boolean = true,
    canApproveReturns: Boolean = isOwner,
    canEditSavedReturns: Boolean = isOwner,
    canConfigureDiscounts: Boolean = isOwner,
    discountSchemes: List<DiscountScheme> = emptyList(),
    onSaveDiscountScheme: (existingId: String?, label: String, firstPct: Int, secondPct: Int, description: String, active: Boolean, sortOrder: Int, onDone: () -> Unit) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onToggleDiscountScheme: (DiscountScheme, Boolean) -> Unit = { _, _ -> },
    onDeleteDiscountScheme: (DiscountScheme) -> Unit = {},
    onResetDiscountSchemes: (onDone: () -> Unit) -> Unit = { _ -> },
    previewSpgMode: Boolean = false,
    onExitPreviewSpg: () -> Unit = {}
) {
    val profile = (profileState as? UiState.Success)?.data
    val storeName = profile?.storeName ?: "IE-BE Sales"
    val ramayanaNote = profile?.ramayanaNote.orEmpty()
    val matahariNote = profile?.matahariNote.orEmpty()
    val allStores = (storesState as? UiState.Success)?.data.orEmpty()
    val allMovements = (stockMovementsState as? UiState.Success)?.data.orEmpty()
    val allEntries = (dailyState as? UiState.Success)?.data.orEmpty()
    val allRows = remember(allEntries) { buildMonthlyRowsFromDailyEntries(allEntries) }
    val pendingReceipts = remember(allMovements) { allMovements.filter { it.isPendingReceipt } }
    val pendingReturns = remember(allMovements) { allMovements.filter { it.isPendingReturnApproval } }
    val disputedOrRejected = remember(allMovements) {
        allMovements.filter {
            it.resolvedStatus == MovementStatus.REJECTED || it.resolvedStatus == MovementStatus.DISPUTED
        }
    }

    val context = LocalContext.current
    var manageBranchesChannel by remember { mutableStateOf<SalesChannel?>(null) }
    var manageBranchesStartBulk by remember { mutableStateOf(false) }
    var pendingOwnerExportCsv by remember { mutableStateOf<String?>(null) }
    val ownerExportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingOwnerExportCsv
        pendingOwnerExportCsv = null
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: error("Tidak dapat membuka lokasi penyimpanan.")
            }.onSuccess {
                Toast.makeText(
                    context,
                    "Templat/data CSV cabang Ramayana & Matahari berhasil diekspor.",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Gagal mengekspor CSV: ${err.localizedMessage ?: "terjadi kesalahan"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    var movementSheetRequest by remember { mutableStateOf<Pair<String, MovementType>?>(null) }
    var showPendingConfirmationSheet by remember { mutableStateOf(false) }
    var showDiscountConfigSheet by remember { mutableStateOf(false) }
    var pendingFilterStore by remember { mutableStateOf<StoreOutlet?>(null) }
    var ramayanaExpanded by remember { mutableStateOf(true) }
    var matahariExpanded by remember { mutableStateOf(false) }

    val activeStockMonth = remember(allEntries, allMovements) {
        resolveCurrentStockMonth(allEntries, allMovements, SPG_LOCKED_YEAR)
    }
    val stockEntries = remember(allEntries, activeStockMonth) {
        filterEntriesForStockPeriod(allEntries, SPG_LOCKED_YEAR, activeStockMonth)
    }
    val stockMovements = remember(allMovements, activeStockMonth) {
        filterMovementsForStockPeriod(allMovements, SPG_LOCKED_YEAR, activeStockMonth)
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = storeName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (!isOwner) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = if (canConfigureDiscounts || canApproveReturns) "Mode SPV" else "Mode SPG",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            } else {
                                FirestoreSyncStatusBadge(syncState = syncState)
                            }
                        }
                        Text(
                            text = when {
                                isOwner -> syncState.detail
                                canConfigureDiscounts || canApproveReturns -> "Supervisor · Kelola diskon, persetujuan & edit retur"
                                else -> "Akses SPG · Input jual, terima barang & mutasi"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            IconButton(
                                onClick = onToggleTheme,
                                modifier = Modifier.testTag("toggle_theme_button")
                            ) {
                                Icon(
                                    imageVector = if (themeMode == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = "Ganti tema terang atau gelap"
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("open_settings_button")
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Pengaturan dan akun")
                            }
                        }
                    }
                }
            }

            // Banner when Owner is previewing SPG UI
            if (isRealOwner && previewSpgMode) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth().testTag("spg_preview_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pratinjau Tampilan SPG",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "Hanya simulasi tampilan — akun Anda tetap Owner.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            androidx.compose.material3.TextButton(
                                onClick = onExitPreviewSpg,
                                modifier = Modifier.testTag("exit_spg_preview_button")
                            ) {
                                Text("Kembali")
                            }
                        }
                    }
                }
            }

            // Channel & Year Filters
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChannelFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = channelFilter == filter,
                                onClick = { onSelectChannelFilter(filter) },
                                label = { Text(filter.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("filter_${filter.name}")
                            )
                        }
                    }
                    val yearOptions = remember { com.example.ui.KasirViewModel.DASHBOARD_YEARS }
                    var yearMenuExpanded by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { yearMenuExpanded = true },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dashboard_year_dropdown")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarMonth,
                                    contentDescription = "Pilih tahun",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Tahun: $selectedYear",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = yearMenuExpanded,
                            onDismissRequest = { yearMenuExpanded = false },
                            modifier = Modifier
                                .heightIn(max = 320.dp)
                                .widthIn(min = 160.dp)
                        ) {
                            yearOptions.forEach { yr ->
                                val isSelected = yr == selectedYear
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (yr == com.example.ui.KasirViewModel.DEFAULT_DASHBOARD_YEAR) {
                                                "$yr (Default)"
                                            } else {
                                                "$yr"
                                            },
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Tahun terpilih",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        onSelectYear(yr)
                                        yearMenuExpanded = false
                                    },
                                    modifier = Modifier.testTag("year_option_$yr")
                                )
                            }
                        }
                    }
                }
            }

            val dashboardLoading = dailyState is UiState.Loading || storesState is UiState.Loading
            val dashboardError = (dailyState as? UiState.Error)?.message
                ?: (storesState as? UiState.Error)?.message
                ?: (stockMovementsState as? UiState.Error)?.message
                ?: (profileState as? UiState.Error)?.message

            when {
                dashboardLoading -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().testTag("dashboard_loading_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp, horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Memuat data penjualan & stok real-time dari Firestore...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                dashboardError != null -> {
                    item {
                        FirestoreErrorBanner(
                            title = "Koneksi Firestore Gagal",
                            message = dashboardError,
                            onRetry = onRefreshData
                        )
                    }
                }
                else -> {
                    val ramayanaRows = allRows.filter { it.resolvedChannel == SalesChannel.RAMAYANA }
                    val matahariRows = allRows.filter { it.resolvedChannel == SalesChannel.MATAHARI }

                    val activeRows = when (channelFilter) {
                        ChannelFilter.ALL -> allRows
                        ChannelFilter.RAMAYANA -> ramayanaRows
                        ChannelFilter.MATAHARI -> matahariRows
                    }
                    val activeTotals = computeChannelTotals(activeRows)
                    val ramayanaTotals = computeChannelTotals(ramayanaRows)
                    val matahariTotals = computeChannelTotals(matahariRows)

                    val selectedRev = activeTotals.revForYear(selectedYear)
                    val selectedQty = activeTotals.qtyForYear(selectedYear)
                    val prevRev = activeTotals.revForYear(selectedYear - 1)
                    val yoyGrowth = if (prevRev > 0L && selectedRev > 0L) {
                        ((selectedRev - prevRev).toDouble() / prevRev.toDouble()) * 100.0
                    } else null
                    val asp = if (selectedQty > 0L) selectedRev / selectedQty else 0L

                    // Current active month (Desember 2026) metrics for Hero card
                    val desRamayana = ramayanaRows.firstOrNull { it.monthIndex == 12L }
                    val desMatahari = matahariRows.firstOrNull { it.monthIndex == 12L }
                    val desRamRev = desRamayana?.rev2026 ?: 0L
                    val desMatRev = desMatahari?.rev2026 ?: 0L
                    val desTotalRev = when (channelFilter) {
                        ChannelFilter.ALL -> desRamRev + desMatRev
                        ChannelFilter.RAMAYANA -> desRamRev
                        ChannelFilter.MATAHARI -> desMatRev
                    }
                    val desTotalQty = when (channelFilter) {
                        ChannelFilter.ALL -> (desRamayana?.qty2026 ?: 0L) + (desMatahari?.qty2026 ?: 0L)
                        ChannelFilter.RAMAYANA -> desRamayana?.qty2026 ?: 0L
                        ChannelFilter.MATAHARI -> desMatahari?.qty2026 ?: 0L
                    }
                    val desPrevRev = when (channelFilter) {
                        ChannelFilter.ALL -> (desRamayana?.rev2025 ?: 0L) + (desMatahari?.rev2025 ?: 0L)
                        ChannelFilter.RAMAYANA -> desRamayana?.rev2025 ?: 0L
                        ChannelFilter.MATAHARI -> desMatahari?.rev2025 ?: 0L
                    }
                    val desGrowth = when {
                        desPrevRev > 0L && desTotalRev > 0L ->
                            ((desTotalRev - desPrevRev).toDouble() / desPrevRev.toDouble()) * 100.0
                        channelFilter == ChannelFilter.MATAHARI ->
                            computeMoMPercent(matahariRows, 12L, 2026, minMonthIndex = 6L)
                        else -> yoyGrowth
                    }
                    val desAsp = if (desTotalQty > 0L) desTotalRev / desTotalQty else asp

                    // Aggregate monthly series (1..12)
                    val monthlySeries24 = (1L..12L).map { m -> activeRows.filter { it.monthIndex == m }.sumOf { it.rev2024 } }
                    val monthlySeries25 = (1L..12L).map { m -> activeRows.filter { it.monthIndex == m }.sumOf { it.rev2025 } }
                    val monthlySeries26 = (1L..12L).map { m -> activeRows.filter { it.monthIndex == m }.sumOf { it.rev2026 } }
                    val monthlySeriesSelected = (1L..12L).map { m -> activeRows.filter { it.monthIndex == m }.sumOf { it.revForYear(selectedYear) } }
                    val monthlyQtySelected = (1L..12L).map { m -> activeRows.filter { it.monthIndex == m }.sumOf { it.qtyForYear(selectedYear) } }

                    // Hero KPI Emerald Card (fokus bulan berjalan: Desember 2026)
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(26.dp))
                                .background(
                                    Brush.linearGradient(listOf(EmeraldDeep, EmeraldPrimary, EmeraldBright))
                                )
                        ) {
                            Canvas(modifier = Modifier.matchParentSize()) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.08f),
                                    radius = size.minDimension * 0.65f,
                                    center = Offset(size.width * 0.92f, size.height * 0.14f)
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.05f),
                                    radius = size.minDimension * 0.4f,
                                    center = Offset(size.width * 0.08f, size.height * 0.95f)
                                )
                            }

                            Column(modifier = Modifier.padding(22.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Total Omzet Des 2026 · ${channelFilter.label}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White.copy(alpha = 0.86f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    GrowthPill(growth = desGrowth, onDarkBackground = true)
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = formatRupiah(desTotalRev),
                                    style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    HeroStatBox(
                                        label = "Total Qty",
                                        value = "${formatNumber(desTotalQty)} pcs",
                                        modifier = Modifier.weight(1f)
                                    )
                                    HeroStatBox(
                                        label = "ASP / Unit",
                                        value = formatRupiah(desAsp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Rata-rata Penjualan per Bulan (Tahunan)
                    val avgStats = computeMonthlyAverage(activeRows)
                    val avgActiveMonths = avgStats.activeMonthsForYear(selectedYear)
                    val avgYearRev = avgStats.avgRevForYear(selectedYear)
                    val avgYearQty = avgStats.avgQtyForYear(selectedYear)
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dashboard_annual_average_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Rata-rata Penjualan / Bulan ($selectedYear)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (avgActiveMonths > 0) {
                                            "Berdasarkan $avgActiveMonths bulan aktif · ${channelFilter.label}"
                                        } else {
                                            "Belum ada transaksi aktif di tahun $selectedYear"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatRupiah(avgYearRev),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${formatNumber(avgYearQty)} pcs / bln",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (allEntries.isEmpty()) {
                        item {
                            EmptyIllustrationCard(
                                title = "Belum ada data penjualan di Firestore",
                                description = "Dasbor terhubung real-time ke Firebase Firestore. Input penjualan harian SPG/SPV akan langsung muncul otomatis di sini.",
                                actionLabel = if (!isOwner) "Input Penjualan Harian" else "Segarkan Koneksi",
                                onAction = if (!isOwner) onOpenDaily else onRefreshData,
                                modifier = Modifier.testTag("dashboard_empty_sales_card")
                            )
                        }
                    }

                    if (pendingReturns.isNotEmpty()) {
                        item {
                            PendingReturnApprovalBanner(
                                pendingReturns = pendingReturns,
                                isSaving = isSaving,
                                canApprove = canApproveReturns,
                                onApproveOrRejectReturn = onApproveOrRejectReturn
                            )
                        }
                    }

                    // Pending & Disputed/Rejected Alerts
                    if (disputedOrRejected.isNotEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_shipment_alerts_card")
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
                                            text = "Notifikasi Selisih / Penolakan Kiriman (${disputedOrRejected.size})",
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
                                                        text = "Catatan SPG: ${mov.confirmationNote}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                                if (mov.confirmedBy.isNotBlank()) {
                                                    Text(
                                                        text = "Oleh: ${mov.confirmedBy}",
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
                    }

                    if (pendingReceipts.isNotEmpty()) {
                        item {
                            val totalPendingQty = pendingReceipts.sumOf { it.resolvedSentQty }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dashboard_pending_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocalShipping,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${pendingReceipts.size} Kiriman PENDING (${formatNumber(totalPendingQty)} pcs)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "Menunggu konfirmasi terima barang oleh SPG cabang.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            pendingFilterStore = null
                                            showPendingConfirmationSheet = true
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                            contentColor = MaterialTheme.colorScheme.onSecondary
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("dashboard_open_pending_confirmation_button")
                                    ) {
                                        Text(
                                            text = if (isOwner) "Lihat Detail" else "Konfirmasi",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Owner quick buttons: Input Cabang Ramayana & Matahari + Impor/Ekspor CSV
                    if (isOwner) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            manageBranchesStartBulk = false
                                            manageBranchesChannel = SalesChannel.RAMAYANA
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("owner_add_ramayana_branch_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Cabang Ramayana",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            manageBranchesStartBulk = false
                                            manageBranchesChannel = SalesChannel.MATAHARI
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                            contentColor = MaterialTheme.colorScheme.onSecondary
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("owner_add_matahari_branch_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Cabang Matahari",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            manageBranchesStartBulk = true
                                            manageBranchesChannel = when (channelFilter) {
                                                ChannelFilter.MATAHARI -> SalesChannel.MATAHARI
                                                else -> SalesChannel.RAMAYANA
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("owner_import_branches_button")
                                    ) {
                                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Impor Cabang",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val exportChannel = when (channelFilter) {
                                                ChannelFilter.RAMAYANA -> SalesChannel.RAMAYANA
                                                ChannelFilter.MATAHARI -> SalesChannel.MATAHARI
                                                ChannelFilter.ALL -> null
                                            }
                                            pendingOwnerExportCsv = buildStoreImportTemplateCsv(
                                                channel = exportChannel,
                                                existingStores = allStores
                                            )
                                            ownerExportCsvLauncher.launch(storeImportTemplateFileName(exportChannel))
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("owner_export_branches_button")
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Ekspor CSV",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Admin & Supervisor (SPV) Menu: Konfigurasi Skema Diskon
                    if (canConfigureDiscounts) {
                        item(key = "admin_discount_scheme_menu_card") {
                            val activeSchemeLabels = discountSchemes
                                .filter { it.active }
                                .sortedBy { it.sortOrder }
                                .map { it.label }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dashboard_discount_config_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalOffer,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(10.dp).size(22.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "Konfigurasi Skema Diskon",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (activeSchemeLabels.isNotEmpty()) {
                                                "${activeSchemeLabels.size} aktif: ${activeSchemeLabels.take(5).joinToString(" · ")}${if (activeSchemeLabels.size > 5) " ..." else ""}"
                                            } else {
                                                "Atur aturan diskon tunggal & bertingkat untuk kasir SPG"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Button(
                                        onClick = { showDiscountConfigSheet = true },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                            contentColor = MaterialTheme.colorScheme.onSecondary
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("dashboard_open_discount_config_button")
                                    ) {
                                        Text("Atur Diskon", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Induk Dashboard -> Expandable Branch Stores (RAMAYANA dkk & MATAHARI)
                    if (!isOwner) {
                        item(key = "induk_channel_branches_section_spg") {
                            IndukChannelBranchesSection(
                                channelFilter = channelFilter,
                                selectedYear = selectedYear,
                                stores = allStores,
                                entries = allEntries,
                                movements = allMovements,
                                ramayanaYearRev = ramayanaTotals.revForYear(selectedYear),
                                matahariYearRev = matahariTotals.revForYear(selectedYear),
                                onSelectChannelFilter = onSelectChannelFilter,
                                onOpenDailyForStore = onOpenDailyForStore,
                                onOpenMovementForStore = { store, type -> movementSheetRequest = store.id to type },
                                onManageBranches = { channel ->
                                    manageBranchesStartBulk = false
                                    manageBranchesChannel = channel
                                },
                                onOpenPendingForStore = { store ->
                                    pendingFilterStore = store
                                    showPendingConfirmationSheet = true
                                },
                                isOwner = false
                            )
                        }
                    } else {
                        item(key = "induk_section_title") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Induk Dashboard & Cabang",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Pemantauan stok & performa cabang RAMAYANA dkk / MATAHARI",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        val activeStores = allStores.filter { it.active }
                        val ramayanaBranches = activeStores
                            .filter { it.resolvedChannel == SalesChannel.RAMAYANA }
                            .sortedBy { it.name.lowercase() }
                        val matahariBranches = activeStores
                            .filter { it.resolvedChannel == SalesChannel.MATAHARI }
                            .sortedBy { it.name.lowercase() }

                        // RAMAYANA Induk Sticky Header (Tetap terlihat di atas saat scroll ke bawah)
                        if (channelFilter == ChannelFilter.ALL || channelFilter == ChannelFilter.RAMAYANA) {
                            val ramayanaSnapshots = ramayanaBranches.map { computeStoreStockSnapshot(it, stockEntries, stockMovements) }
                            val ramayanaExp = channelFilter == ChannelFilter.RAMAYANA || (channelFilter == ChannelFilter.ALL && ramayanaExpanded)
                            stickyHeader(key = "induk_sticky_header_RAMAYANA") {
                                Surface(
                                    color = MaterialTheme.colorScheme.background,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                        IndukCardHeader(
                                            channel = SalesChannel.RAMAYANA,
                                            year = selectedYear,
                                            yearRevenue = ramayanaTotals.revForYear(selectedYear),
                                            branches = ramayanaBranches,
                                            snapshots = ramayanaSnapshots,
                                            expanded = ramayanaExp,
                                            onToggleExpand = {
                                                if (channelFilter == ChannelFilter.RAMAYANA) {
                                                    onSelectChannelFilter(ChannelFilter.ALL)
                                                } else {
                                                    ramayanaExpanded = !ramayanaExpanded
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                            if (ramayanaExp) {
                                item(key = "induk_summary_RAMAYANA") {
                                    IndukSummaryStrip(
                                        channel = SalesChannel.RAMAYANA,
                                        snapshots = ramayanaSnapshots,
                                        targetRevenue = ramayanaBranches.sumOf { it.targetRevenue },
                                        isOwner = isOwner
                                    )
                                }
                                if (ramayanaBranches.isEmpty()) {
                                    item(key = "induk_empty_RAMAYANA") {
                                        IndukEmptyCard(channel = SalesChannel.RAMAYANA)
                                    }
                                } else {
                                    items(ramayanaSnapshots, key = { "branch_RAMAYANA_${it.store.id}" }) { snap ->
                                        BranchCardItem(
                                            snap = snap,
                                            isRamayana = true,
                                            isOwner = isOwner,
                                            onOpenDailyForStore = onOpenDailyForStore,
                                            onOpenMovementForStore = { store, type -> movementSheetRequest = store.id to type },
                                            onOpenPendingForStore = { store ->
                                                pendingFilterStore = store
                                                showPendingConfirmationSheet = true
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // MATAHARI Induk Sticky Header (Tetap terlihat di atas saat scroll ke bawah)
                        if (channelFilter == ChannelFilter.ALL || channelFilter == ChannelFilter.MATAHARI) {
                            val matahariSnapshots = matahariBranches.map { computeStoreStockSnapshot(it, stockEntries, stockMovements) }
                            val matahariExp = channelFilter == ChannelFilter.MATAHARI || (channelFilter == ChannelFilter.ALL && matahariExpanded)
                            stickyHeader(key = "induk_sticky_header_MATAHARI") {
                                Surface(
                                    color = MaterialTheme.colorScheme.background,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                        IndukCardHeader(
                                            channel = SalesChannel.MATAHARI,
                                            year = selectedYear,
                                            yearRevenue = matahariTotals.revForYear(selectedYear),
                                            branches = matahariBranches,
                                            snapshots = matahariSnapshots,
                                            expanded = matahariExp,
                                            onToggleExpand = {
                                                if (channelFilter == ChannelFilter.MATAHARI) {
                                                    onSelectChannelFilter(ChannelFilter.ALL)
                                                } else {
                                                    matahariExpanded = !matahariExpanded
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                            if (matahariExp) {
                                item(key = "induk_summary_MATAHARI") {
                                    IndukSummaryStrip(
                                        channel = SalesChannel.MATAHARI,
                                        snapshots = matahariSnapshots,
                                        targetRevenue = matahariBranches.sumOf { it.targetRevenue },
                                        isOwner = isOwner
                                    )
                                }
                                if (matahariBranches.isEmpty()) {
                                    item(key = "induk_empty_MATAHARI") {
                                        IndukEmptyCard(channel = SalesChannel.MATAHARI)
                                    }
                                } else {
                                    items(matahariSnapshots, key = { "branch_MATAHARI_${it.store.id}" }) { snap ->
                                        BranchCardItem(
                                            snap = snap,
                                            isRamayana = false,
                                            isOwner = isOwner,
                                            onOpenDailyForStore = onOpenDailyForStore,
                                            onOpenMovementForStore = { store, type -> movementSheetRequest = store.id to type },
                                            onOpenPendingForStore = { store ->
                                                pendingFilterStore = store
                                                showPendingConfirmationSheet = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Desember 2026 Channel & Progress Card
                    val dailyDec26 = (dailyState as? UiState.Success)?.data.orEmpty()
                        .filter { it.year == 2026L && it.monthIndex == 12L }

                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.CalendarMonth,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Snapshot Desember 2026", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = "Berjalan",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Column {
                                        Text("Omzet Des 26", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = formatRupiah(desTotalRev),
                                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Qty Des 26", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "${formatNumber(desTotalQty)} pcs",
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                if (channelFilter == ChannelFilter.ALL) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        SmallSnapshotBox("RAMAYANA dkk", formatCompactRupiah(desRamRev), desRamayana?.growth25To26, Modifier.weight(1f))
                                        SmallSnapshotBox("MATAHARI", formatCompactRupiah(desMatRev), computeMoMPercent(matahariRows, 12L, 2026, minMonthIndex = 6L), Modifier.weight(1f))
                                    }
                                }

                                val activeStores = (storesState as? UiState.Success)?.data.orEmpty().filter { it.active }
                                val allDailyEntries = (dailyState as? UiState.Success)?.data.orEmpty()
                                val todayKey = todayDateKey()
                                val todayReportedIds = allDailyEntries
                                    .filter { it.dateKey == todayKey && it.storeId.isNotBlank() }
                                    .map { it.storeId }
                                    .toSet()

                                if (activeStores.isNotEmpty()) {
                                    val doneCount = activeStores.count { it.id in todayReportedIds }
                                    val todayTotalRev = allDailyEntries
                                        .filter { it.dateKey == todayKey }
                                        .sumOf { it.revenue }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Progres SPG hari ini: $doneCount/${activeStores.size} toko sudah lapor (${formatRupiah(todayTotalRev)}).",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }

                                if (dailyDec26.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = if (isOwner) {
                                                "${dailyDec26.size} catatan harian Des 26 (${formatRupiah(dailyDec26.sumOf { it.revenue })}) tercatat dari laporan SPG & sistem."
                                            } else {
                                                "${dailyDec26.size} catatan harian Des 26 (${formatRupiah(dailyDec26.sumOf { it.revenue })}) tercatat di tab Harian."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Rincian Penjualan Kategori Desember 2026
                    val dailyDec26Filtered = when (channelFilter) {
                        ChannelFilter.ALL -> dailyDec26
                        ChannelFilter.RAMAYANA -> dailyDec26.filter { it.resolvedChannel == SalesChannel.RAMAYANA }
                        ChannelFilter.MATAHARI -> dailyDec26.filter { it.resolvedChannel == SalesChannel.MATAHARI }
                    }
                    val categorySubtitleChannel = when (channelFilter) {
                        ChannelFilter.ALL -> "Semua Induk"
                        ChannelFilter.RAMAYANA -> "Ramayana dkk"
                        ChannelFilter.MATAHARI -> "Matahari"
                    }
                    item {
                        ProductCategoryBreakdownCard(
                            entries = dailyDec26Filtered,
                            title = "Rincian Penjualan Kategori",
                            subtitle = "Desember 2026 · $categorySubtitleChannel",
                            showTotalFooter = true,
                            modifier = Modifier.testTag("dashboard_dec26_category_breakdown")
                        )
                    }

                    // Interactive Monthly Revenue Chart
                    item {
                        MultiYearMonthlyChartCard(
                            selectedYear = selectedYear,
                            series24 = monthlySeries24,
                            series25 = monthlySeries25,
                            series26 = monthlySeries26,
                            seriesSelected = monthlySeriesSelected,
                            qtySelected = monthlyQtySelected
                        )
                    }

                    // Channel Contribution Split Card (when viewing ALL)
                    if (channelFilter == ChannelFilter.ALL) {
                        val ramRev = ramayanaTotals.revForYear(selectedYear)
                        val matRev = matahariTotals.revForYear(selectedYear)
                        val sumRev = (ramRev + matRev).coerceAtLeast(1L)
                        val ramShare = ramRev.toFloat() / sumRev.toFloat()
                        val matShare = matRev.toFloat() / sumRev.toFloat()

                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.ShoppingBag, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Kontribusi Channel $selectedYear", style = MaterialTheme.typography.titleMedium)
                                    }
                                    ChannelContributionRow(
                                        name = "RAMAYANA dkk",
                                        revenue = ramRev,
                                        qty = ramayanaTotals.qtyForYear(selectedYear),
                                        fraction = ramShare,
                                        barColor = MaterialTheme.colorScheme.primary
                                    )
                                    ChannelContributionRow(
                                        name = "MATAHARI",
                                        revenue = matRev,
                                        qty = matahariTotals.qtyForYear(selectedYear),
                                        fraction = matShare,
                                        barColor = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }

                    // Analyst Notes Card (shown only when user has entered notes)
                    val showRamNote = channelFilter != ChannelFilter.MATAHARI && ramayanaNote.isNotBlank()
                    val showMatNote = channelFilter != ChannelFilter.RAMAYANA && matahariNote.isNotBlank()
                    if (showRamNote || showMatNote) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Catatan Channel", style = MaterialTheme.typography.titleSmall)
                                    }
                                    if (showRamNote) {
                                        Text(
                                            text = "RAMAYANA dkk: $ramayanaNote",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (showMatNote) {
                                        Text(
                                            text = "MATAHARI: $matahariNote",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }

    manageBranchesChannel?.let { targetChannel ->
        StoreManagementSheet(
            stores = allStores,
            initialChannel = targetChannel,
            initialShowBulkImport = manageBranchesStartBulk,
            isSaving = isSaving,
            onDismiss = {
                manageBranchesChannel = null
                manageBranchesStartBulk = false
            },
            onSaveStore = onSaveStore,
            onSaveStoresBulk = onSaveStoresBulk,
            onDeleteStore = onDeleteStore
        )
    }

    movementSheetRequest?.let { (initialStoreId, initialType) ->
        StockMovementSheet(
            stores = allStores,
            movements = allMovements,
            entries = allEntries,
            initialStoreId = initialStoreId,
            initialType = initialType,
            isSaving = isSaving,
            onDismiss = { movementSheetRequest = null },
            onSaveMovement = onSaveStockMovement,
            onSaveStockMovementsBatch = onSaveStockMovementsBatch,
            onDeleteMovement = onDeleteStockMovement,
            onEditMovement = if (isOwner || canEditSavedReturns) onEditStockMovement else null,
            isOwner = isOwner,
            canEditSavedReturns = isOwner || canEditSavedReturns
        )
    }

    if (showPendingConfirmationSheet) {
        PendingConfirmationSheet(
            pendingMovements = pendingReceipts,
            filterStoreId = pendingFilterStore?.id.orEmpty(),
            filterStoreName = pendingFilterStore?.name.orEmpty(),
            isSaving = isSaving,
            readOnly = isOwner,
            onClearStoreFilter = { pendingFilterStore = null },
            onConfirmShipment = onConfirmShipment,
            onDismiss = { showPendingConfirmationSheet = false }
        )
    }

    if (showDiscountConfigSheet && canConfigureDiscounts) {
        DiscountConfigSheet(
            schemes = discountSchemes,
            isSaving = isSaving,
            onDismiss = { showDiscountConfigSheet = false },
            onSaveScheme = onSaveDiscountScheme,
            onToggleActive = onToggleDiscountScheme,
            onDeleteScheme = onDeleteDiscountScheme,
            onResetDefaults = onResetDiscountSchemes
        )
    }
}

@Composable
private fun HeroStatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.14f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SmallSnapshotBox(
    label: String,
    compactRev: String,
    growth: Double?,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Rp $compactRev",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                GrowthPill(growth = growth)
            }
        }
    }
}

@Composable
private fun ChannelContributionRow(
    name: String,
    revenue: Long,
    qty: Long,
    fraction: Float,
    barColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("$name · ${formatNumber(qty)} pcs", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = "${formatCompactRupiah(revenue)} (${String.format("%.1f", fraction * 100f)}%)",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
private fun MultiYearMonthlyChartCard(
    selectedYear: Int,
    series24: List<Long>,
    series25: List<Long>,
    series26: List<Long>,
    seriesSelected: List<Long>,
    qtySelected: List<Long>
) {
    val maxVal = (listOf(series24.maxOrNull() ?: 0L, series25.maxOrNull() ?: 0L, series26.maxOrNull() ?: 0L, seriesSelected.maxOrNull() ?: 0L).maxOrNull() ?: 0L).coerceAtLeast(1L)
    var selectedMonthIdx by remember(seriesSelected) {
        val peak = seriesSelected.indices.maxByOrNull { seriesSelected[it] } ?: 11
        mutableIntStateOf(peak)
    }

    val col24 = MaterialTheme.colorScheme.outlineVariant
    val col25 = MaterialTheme.colorScheme.secondary.copy(alpha = 0.72f)
    val col26 = MaterialTheme.colorScheme.primary
    val gridCol = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text("Tren Bulanan 2024–2026", style = MaterialTheme.typography.titleMedium)
                    Text("Ketuk bulan pada grafik untuk detail", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${monthShortName((selectedMonthIdx + 1).toLong())} $selectedYear",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Rp ${formatCompactRupiah(seriesSelected.getOrElse(selectedMonthIdx) { 0L })}",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${formatNumber(qtySelected.getOrElse(selectedMonthIdx) { 0L })} pcs",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Legend
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LegendDot(col24, "2024")
                LegendDot(col25, "2025")
                LegendDot(col26, "2026")
            }

            Spacer(modifier = Modifier.height(14.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .pointerInput(seriesSelected) {
                        detectTapGestures { offset ->
                            if (size.width > 0) {
                                val slotW = size.width.toFloat() / 12f
                                selectedMonthIdx = (offset.x / slotW).toInt().coerceIn(0, 11)
                            }
                        }
                    }
            ) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                listOf(0f, 0.5f, 1f).forEach { f ->
                    val y = size.height * f
                    drawLine(
                        color = gridCol,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dash
                    )
                }

                val slotW = size.width / 12f
                val subW = (slotW * 0.22f).coerceAtLeast(3.dp.toPx())
                val gap = 1.5.dp.toPx()

                for (i in 0 until 12) {
                    val slotStart = i * slotW
                    if (i == selectedMonthIdx) {
                        drawRoundRect(
                            color = col26.copy(alpha = 0.08f),
                            topLeft = Offset(slotStart + 1.dp.toPx(), 0f),
                            size = Size(slotW - 2.dp.toPx(), size.height),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                    val groupW = subW * 3 + gap * 2
                    val startX = slotStart + (slotW - groupW) / 2f

                    val values = listOf(series24[i] to col24, series25[i] to col25, series26[i] to col26)
                    values.forEachIndexed { j, (valLong, color) ->
                        val hFrac = (valLong.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                        val barH = if (valLong > 0L) (size.height * hFrac).coerceAtLeast(4.dp.toPx()) else 0f
                        if (barH > 0f) {
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(startX + j * (subW + gap), size.height - barH),
                                size = Size(subW, barH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                for (i in 0 until 12) {
                    Text(
                        text = monthShortName((i + 1).toLong()).take(1),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (i == selectedMonthIdx) FontWeight.Bold else FontWeight.Normal,
                        color = if (i == selectedMonthIdx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
