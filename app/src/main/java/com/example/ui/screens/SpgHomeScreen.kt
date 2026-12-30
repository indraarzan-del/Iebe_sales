package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Switch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.data.computeSpgCutoffNoticeWib
import com.example.data.formatNumber
import com.example.data.monthFullName
import com.example.data.monthShortName
import com.example.data.parseDateKeyParts
import com.example.data.todayDateKey
import com.example.ui.SpgCutoffNotifier
import com.example.ui.components.DiscountConfigSheet
import com.example.ui.components.FirestoreErrorBanner
import com.example.ui.components.FirestoreSyncStatusBadge
import com.example.ui.components.IndukChannelBranchesSection
import com.example.ui.components.PendingConfirmationSheet
import com.example.ui.components.PendingReturnApprovalBanner
import com.example.ui.components.StockMovementSheet
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.delay

@Composable
fun SpgHomeScreen(
    profileState: UiState<UserProfile?>,
    storesState: UiState<List<StoreOutlet>>,
    stockMovementsState: UiState<List<StockMovement>>,
    dailyState: UiState<List<DailySaleEntry>>,
    channelFilter: ChannelFilter,
    isSaving: Boolean,
    isRealOwner: Boolean,
    previewSpgMode: Boolean,
    onSelectChannelFilter: (ChannelFilter) -> Unit,
    onOpenDaily: () -> Unit,
    onOpenDailyForStore: (StoreOutlet) -> Unit,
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
    themeMode: ThemeMode = ThemeMode.DARK,
    onToggleTheme: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onExitPreviewSpg: () -> Unit,
    assignedStoreIds: List<String> = emptyList(),
    isSpvUser: Boolean = false,
    canEditSavedReturns: Boolean = false,
    canConfigureDiscounts: Boolean = false,
    discountSchemes: List<DiscountScheme> = emptyList(),
    onEditStockMovement: ((movementId: String, dateKey: String, qty: Long, unitPrice: Long, note: String, stockBucket: StockBucket?, productCategory: ProductCategory?, onDone: () -> Unit) -> Unit)? = null,
    onSaveDiscountScheme: (existingId: String?, label: String, firstPct: Int, secondPct: Int, description: String, active: Boolean, sortOrder: Int, onDone: () -> Unit) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onToggleDiscountScheme: (DiscountScheme, Boolean) -> Unit = { _, _ -> },
    onDeleteDiscountScheme: (DiscountScheme) -> Unit = {},
    onResetDiscountSchemes: (onDone: () -> Unit) -> Unit = { _ -> },
    syncState: FirestoreSyncState = FirestoreSyncState(),
    onRefreshData: () -> Unit = {}
) {
    val profile = (profileState as? UiState.Success)?.data
    val reportTitle = profile?.storeName ?: "IE-BE Sales"
    val allStores = (storesState as? UiState.Success)?.data.orEmpty()
    val stores = remember(allStores) {
        allStores.filter { it.resolvedChannel == SalesChannel.RAMAYANA }
    }
    val ramayanaStoreIds = remember(stores) { stores.map { it.id }.toSet() }
    val allEntries = (dailyState as? UiState.Success)?.data.orEmpty()
    val allMovements = (stockMovementsState as? UiState.Success)?.data.orEmpty()

    val currentMonth = remember { parseDateKeyParts(todayDateKey()).second }
    val monthFull = remember(currentMonth) { monthFullName(currentMonth) }
    val monthShort = remember(currentMonth) { monthShortName(currentMonth.toLong()) }

    val periodEntries = remember(allEntries, currentMonth, ramayanaStoreIds) {
        allEntries.filter {
            it.year.toInt() == SPG_LOCKED_YEAR &&
                it.monthIndex.toInt() == currentMonth &&
                (it.resolvedChannel == SalesChannel.RAMAYANA || it.storeId in ramayanaStoreIds)
        }
    }
    val periodMovements = remember(allMovements, currentMonth, ramayanaStoreIds) {
        allMovements.filter {
            it.year.toInt() == SPG_LOCKED_YEAR &&
                it.monthIndex.toInt() == currentMonth &&
                (ramayanaStoreIds.isEmpty() || it.storeId in ramayanaStoreIds || it.counterpartStoreId in ramayanaStoreIds)
        }
    }
    val pendingReceipts = remember(allMovements, ramayanaStoreIds) {
        allMovements.filter {
            it.isPendingReceipt && (it.storeId in ramayanaStoreIds || it.storeId.startsWith("R", ignoreCase = true))
        }
    }
    val pendingReturns = remember(allMovements, ramayanaStoreIds) {
        allMovements.filter {
            it.isPendingReturnApproval && (ramayanaStoreIds.isEmpty() || it.storeId in ramayanaStoreIds)
        }
    }
    val spgSectionMovements = remember(periodMovements, pendingReceipts) {
        (periodMovements + pendingReceipts).distinctBy { it.id }
    }

    var showStockMovementSheet by remember { mutableStateOf(false) }
    var stockMovementInitialStoreId by remember { mutableStateOf("") }
    var stockMovementInitialType by remember { mutableStateOf(MovementType.IN_NEW) }
    var showPendingConfirmationSheet by remember { mutableStateOf(false) }
    var showDiscountConfigSheet by remember { mutableStateOf(false) }
    var pendingFilterStore by remember { mutableStateOf<StoreOutlet?>(null) }

    val context = LocalContext.current
    var cutoffNotice by remember { mutableStateOf(computeSpgCutoffNoticeWib()) }
    var autoNotifEnabled by remember { mutableStateOf(SpgCutoffNotifier.isAutoReminderEnabled(context)) }
    var notifPermissionGranted by remember {
        mutableStateOf(SpgCutoffNotifier.isNotificationPermissionGranted(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifPermissionGranted = granted
        if (granted) {
            SpgCutoffNotifier.scheduleMidnightReminder(context)
            autoNotifEnabled = true
        } else {
            SpgCutoffNotifier.cancelMidnightReminder(context)
            autoNotifEnabled = false
        }
    }

    // Auto-enable & schedule midnight reminder on SPG entry + tick countdown every 30s
    LaunchedEffect(Unit) {
        if (autoNotifEnabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !SpgCutoffNotifier.isNotificationPermissionGranted(context)
            ) {
                if (!SpgCutoffNotifier.hasPromptedPermission(context)) {
                    SpgCutoffNotifier.markPermissionPrompted(context)
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                SpgCutoffNotifier.scheduleMidnightReminder(context)
                notifPermissionGranted = true
            }
        }
        while (true) {
            cutoffNotice = computeSpgCutoffNoticeWib()
            delay(30_000L)
        }
    }

    // Trigger automatic notification when new pending shipments from Gudang arrive
    LaunchedEffect(pendingReceipts) {
        if (pendingReceipts.isNotEmpty() && notifPermissionGranted) {
            val sig = pendingReceipts.map { it.id }.sorted().joinToString(",")
            val totalQty = pendingReceipts.sumOf { it.resolvedSentQty }
            val storeSummary = pendingReceipts.map { it.storeName }.distinct().take(2).joinToString(", ")
            SpgCutoffNotifier.notifyPendingShipmentIfNew(
                context = context,
                signature = sig,
                count = pendingReceipts.size,
                totalQty = totalQty,
                storeSummary = storeSummary.ifBlank { "Cabang Anda" }
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top bar (no executive dashboard controls)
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
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = when {
                                        assignedStoreIds.size == 1 ->
                                            "Mode SPG/SPV · Toko ${assignedStoreIds.first()} · $monthShort $SPG_LOCKED_YEAR"
                                        assignedStoreIds.size in 2..3 ->
                                            "Mode SPV · ${assignedStoreIds.size} Toko (${assignedStoreIds.joinToString(", ")}) · $monthShort $SPG_LOCKED_YEAR"
                                        assignedStoreIds.size > 3 ->
                                            "Mode SPV · ${assignedStoreIds.size} Toko · $monthShort $SPG_LOCKED_YEAR"
                                        else ->
                                            "Mode SPG/SPV · $monthShort $SPG_LOCKED_YEAR"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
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
                                contentDescription = "Pengaturan dan Akun",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            // Preview banner for Owner inspecting SPG mode
            if (isRealOwner && previewSpgMode) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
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
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Pratinjau Mode SPG aktif",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            TextButton(
                                onClick = onExitPreviewSpg,
                                modifier = Modifier.testTag("exit_spg_preview_button")
                            ) {
                                Text("Kembali")
                            }
                        }
                    }
                }
            }

            // Locked Active Period Strip + 00:00 WIB Cutoff Notice + Auto Notification Toggle
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Periode Aktif: $monthFull $SPG_LOCKED_YEAR",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Cabang RAMAYANA dkk · Input penjualan, terima gudang, atau mutasi barang bulan berjalan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("spg_cutoff_wib_notice")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (autoNotifEnabled && notifPermissionGranted) {
                                    Icons.Rounded.NotificationsActive
                                } else {
                                    Icons.Rounded.Schedule
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cutoffNotice,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = if (autoNotifEnabled && notifPermissionGranted) {
                                        "Notifikasi otomatis aktif (23:00 WIB & kiriman baru) · Edit stok dikunci untuk peran SPG."
                                    } else {
                                        "Edit stok dikunci untuk peran SPG. Aktifkan pengingat otomatis jam 12 malam."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoNotifEnabled && notifPermissionGranted,
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            !SpgCutoffNotifier.isNotificationPermissionGranted(context)
                                        ) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            SpgCutoffNotifier.scheduleMidnightReminder(context)
                                            notifPermissionGranted = true
                                            autoNotifEnabled = true
                                        }
                                    } else {
                                        SpgCutoffNotifier.cancelMidnightReminder(context)
                                        autoNotifEnabled = false
                                    }
                                },
                                modifier = Modifier.testTag("spg_cutoff_notif_toggle")
                            )
                        }
                    }
                }
            }

            // Pending incoming deliveries banner
            if (pendingReceipts.isNotEmpty()) {
                item {
                    val totalPendingQty = pendingReceipts.sumOf { it.resolvedSentQty }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("spg_pending_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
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
                                        text = "${pendingReceipts.size} Kiriman Masuk Menunggu Konfirmasi",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "Total ${formatNumber(totalPendingQty)} pcs belum masuk ke stok cabang sebelum Anda konfirmasi terima.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    pendingFilterStore = null
                                    showPendingConfirmationSheet = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("spg_open_pending_confirmation_button")
                            ) {
                                Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Konfirmasi Terima (${pendingReceipts.size})",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (pendingReturns.isNotEmpty()) {
                item {
                    PendingReturnApprovalBanner(
                        pendingReturns = pendingReturns,
                        isSaving = isSaving,
                        canApprove = isRealOwner || isSpvUser,
                        onApproveOrRejectReturn = onApproveOrRejectReturn
                    )
                }
            }

            // Primary SPG Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenDaily,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("spg_cta_input_penjualan")
                    ) {
                        Icon(Icons.Rounded.EditCalendar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Input Penjualan ($monthShort $SPG_LOCKED_YEAR)",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                stockMovementInitialStoreId = stores.firstOrNull { it.active }?.id.orEmpty()
                                stockMovementInitialType = MovementType.IN_NEW
                                showStockMovementSheet = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cta_terima_gudang")
                        ) {
                            Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Terima", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = {
                                stockMovementInitialStoreId = stores.firstOrNull { it.active }?.id.orEmpty()
                                stockMovementInitialType = MovementType.TRANSFER_OUT
                                showStockMovementSheet = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cta_mutasi_retur")
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Mutasi", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = {
                                stockMovementInitialStoreId = stores.firstOrNull { it.active }?.id.orEmpty()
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
                                .testTag("cta_retur_ho")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Retur HO", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (canConfigureDiscounts) {
                        val activeSchemeCount = discountSchemes.count { it.active }
                        OutlinedButton(
                            onClick = { showDiscountConfigSheet = true },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("spg_open_discount_config_button")
                        ) {
                            Icon(Icons.Rounded.LocalOffer, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Atur Skema Diskon ($activeSchemeCount aktif)",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Toko Induk & Cabang Section
            when (storesState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        FirestoreErrorBanner(
                            title = "Gagal memuat daftar cabang dari Firestore",
                            message = storesState.message,
                            onRetry = onRefreshData
                        )
                    }
                }
                is UiState.Success -> {
                    if (assignedStoreIds.isNotEmpty() && stores.isEmpty()) {
                        item {
                            val idsText = assignedStoreIds.joinToString(", ")
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Akun Anda dikunci khusus ke ID toko: $idsText. Saat ini toko dengan ID tersebut belum dibuat oleh Owner. Hubungi Owner untuk menambahkan cabang terkait.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        item {
                            IndukChannelBranchesSection(
                                channelFilter = channelFilter,
                                selectedYear = SPG_LOCKED_YEAR,
                                stores = stores,
                                entries = periodEntries,
                                movements = spgSectionMovements,
                                ramayanaYearRev = 0L,
                                matahariYearRev = 0L,
                                onSelectChannelFilter = onSelectChannelFilter,
                                onOpenDailyForStore = onOpenDailyForStore,
                                onOpenMovementForStore = { store, type ->
                                    stockMovementInitialStoreId = store.id
                                    stockMovementInitialType = type
                                    showStockMovementSheet = true
                                },
                                onManageBranches = {},
                                onOpenPendingForStore = { store ->
                                    pendingFilterStore = store
                                    showPendingConfirmationSheet = true
                                },
                                isOwner = false
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showStockMovementSheet) {
        StockMovementSheet(
            stores = stores,
            movements = spgSectionMovements,
            entries = periodEntries,
            initialStoreId = stockMovementInitialStoreId,
            initialType = stockMovementInitialType,
            isSaving = isSaving,
            onDismiss = { showStockMovementSheet = false },
            onSaveMovement = onSaveStockMovement,
            onSaveStockMovementsBatch = onSaveStockMovementsBatch,
            onDeleteMovement = {},
            onEditMovement = if (isRealOwner || canEditSavedReturns) onEditStockMovement else null,
            isOwner = false,
            canEditSavedReturns = canEditSavedReturns,
            restrictToCurrentMonth2026 = true
        )
    }

    if (showPendingConfirmationSheet) {
        PendingConfirmationSheet(
            pendingMovements = pendingReceipts,
            filterStoreId = pendingFilterStore?.id.orEmpty(),
            filterStoreName = pendingFilterStore?.name.orEmpty(),
            isSaving = isSaving,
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
