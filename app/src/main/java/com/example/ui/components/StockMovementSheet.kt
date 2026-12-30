package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.SelectableDates
import com.example.data.DailySaleEntry
import com.example.data.GarmentSize
import com.example.data.MovementStatus
import com.example.data.MovementType
import com.example.data.SPG_LOCKED_YEAR
import com.example.data.StockBucket
import com.example.data.StockMovement
import com.example.data.StoreOutlet
import com.example.data.StockMovementItemDraft
import com.example.data.SalesChannel
import com.example.data.ProductCategory
import androidx.compose.ui.platform.LocalContext
import com.example.data.buildSuratJalanShareText
import com.example.data.computeStoreStockSnapshot
import com.example.data.dateKeyFromDate
import com.example.data.formatDateDisplay
import com.example.data.formatNumber
import com.example.data.formatRupiah
import com.example.data.formatSjWithNote
import com.example.data.generateNextSjNumber
import com.example.data.generateSequentialSjNumbers
import com.example.data.monthFullName
import com.example.data.parseDateKeyParts
import com.example.data.parseLongInput
import com.example.data.prependItemRow
import com.example.data.splitSjAndNote
import com.example.data.todayDateKey
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

private enum class MovementGroup(val defaultLabel: String) {
    RECEIPT("Terima Gudang"),
    TRANSFER("Mutasi Antar Toko"),
    RETURN("Retur ke Gudang (HO)");

    fun segmentedLabel(isGudang: Boolean): String = when (this) {
        RECEIPT -> if (isGudang) "Terima Barang" else "Terima Gudang"
        TRANSFER -> if (isGudang) "Kirim Barang" else "Mutasi Toko"
        RETURN -> if (isGudang) "Terima Retur" else "Retur ke HO"
    }

    fun displayLabel(isGudang: Boolean): String = when (this) {
        RECEIPT -> if (isGudang) "Terima Barang (Supplier)" else "Terima Gudang"
        TRANSFER -> if (isGudang) "Kirim Barang" else "Mutasi Antar Toko"
        RETURN -> if (isGudang) "Terima Retur" else "Retur ke Gudang (HO)"
    }

    val types: List<MovementType>
        get() = when (this) {
            RECEIPT -> listOf(MovementType.IN_NEW, MovementType.IN_REGULAR)
            TRANSFER -> listOf(MovementType.TRANSFER_OUT, MovementType.TRANSFER_IN)
            RETURN -> listOf(MovementType.OUT_RETURN)
        }

    companion object {
        fun fromType(type: MovementType): MovementGroup = when (type) {
            MovementType.TRANSFER_OUT, MovementType.TRANSFER_IN -> TRANSFER
            MovementType.RETURN_OLD, MovementType.RETURN_NEW, MovementType.OUT_RETURN -> RETURN
            MovementType.STOK_AWAL, MovementType.IN_NEW, MovementType.IN_REGULAR -> RECEIPT
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StockMovementSheet(
    stores: List<StoreOutlet>,
    movements: List<StockMovement>,
    entries: List<DailySaleEntry> = emptyList(),
    initialStoreId: String,
    initialType: MovementType = MovementType.TRANSFER_OUT,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSaveMovement: (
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
    onSaveStockMovementsMultiStore: ((
        originStore: StoreOutlet,
        destinationStores: List<StoreOutlet>,
        type: MovementType,
        dateKey: String,
        items: List<StockMovementItemDraft>,
        autoPairTransfer: Boolean,
        extraNote: String,
        onDone: () -> Unit
    ) -> Unit)? = null,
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
    onDeleteMovement: (String) -> Unit,
    onEditMovement: ((movementId: String, dateKey: String, qty: Long, unitPrice: Long, note: String, stockBucket: StockBucket?, productCategory: ProductCategory?, onDone: () -> Unit) -> Unit)? = null,
    onEditMovementWithSku: ((movementId: String, dateKey: String, sku: String, size: String, qty: Long, unitPrice: Long, note: String, stockBucket: StockBucket?, productCategory: ProductCategory?, onDone: () -> Unit) -> Unit)? = null,
    availableWarehouseStock: Long? = null,
    runningBalances: Map<String, Long> = emptyMap(),
    isOwner: Boolean = true,
    canEditSavedReturns: Boolean = false,
    restrictToCurrentMonth2026: Boolean = false,
    isGudangMode: Boolean = false,
    preferNewProductSupplier: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeStores = remember(stores) { stores.filter { it.active } }
    val availableSkus = remember(movements) {
        movements.mapNotNull { it.sku.trim().takeIf { s -> s.isNotEmpty() } }
            .distinct()
            .sorted()
    }
    val lockedMonth = remember { parseDateKeyParts(todayDateKey()).second }
    val visibleMovements = remember(movements, restrictToCurrentMonth2026, lockedMonth) {
        if (restrictToCurrentMonth2026) {
            movements.filter { it.year.toInt() == SPG_LOCKED_YEAR && it.monthIndex.toInt() == lockedMonth }
        } else {
            movements
        }
    }
    val visibleEntries = remember(entries, restrictToCurrentMonth2026, lockedMonth) {
        if (restrictToCurrentMonth2026) {
            entries.filter { it.year.toInt() == SPG_LOCKED_YEAR && it.monthIndex.toInt() == lockedMonth }
        } else {
            entries
        }
    }

    var selectedStoreId by remember(activeStores, initialStoreId, isGudangMode) {
        val pool = if (isGudangMode) {
            activeStores.filter { it.id != "HO" && it.id != "GUDANG_HO" }.ifEmpty { activeStores }
        } else {
            activeStores
        }
        mutableStateOf(
            pool.firstOrNull { it.id == initialStoreId }?.id
                ?: pool.firstOrNull()?.id.orEmpty()
        )
    }
    val availableGroups = remember(isGudangMode) {
        if (isGudangMode) {
            listOf(MovementGroup.TRANSFER, MovementGroup.RETURN, MovementGroup.RECEIPT)
        } else {
            listOf(MovementGroup.RECEIPT, MovementGroup.TRANSFER, MovementGroup.RETURN)
        }
    }
    var selectedType by remember(initialType, isGudangMode) {
        val safeInitial = when {
            isGudangMode -> when (initialType) {
                MovementType.IN_NEW, MovementType.IN_REGULAR -> MovementType.IN_REGULAR
                MovementType.RETURN_OLD, MovementType.RETURN_NEW, MovementType.OUT_RETURN -> MovementType.OUT_RETURN
                else -> MovementType.TRANSFER_OUT
            }
            initialType.isReturnType -> MovementType.OUT_RETURN
            else -> initialType
        }
        mutableStateOf(safeInitial)
    }
    var transferBucket by remember(initialType) {
        mutableStateOf(initialType.fixedBucket ?: StockBucket.REGULAR)
    }
    var counterpartStoreId by remember(initialStoreId, initialType, isGudangMode) {
        mutableStateOf(
            if (isGudangMode &&
                initialType == MovementType.TRANSFER_OUT &&
                initialStoreId.isNotBlank() &&
                initialStoreId != "HO" &&
                initialStoreId != "GUDANG_HO"
            ) {
                initialStoreId
            } else {
                ""
            }
        )
    }
    var selectedDestinationIds by remember(initialStoreId, initialType, isGudangMode) {
        mutableStateOf(
            if (isGudangMode &&
                initialType == MovementType.TRANSFER_OUT &&
                initialStoreId.isNotBlank() &&
                initialStoreId != "HO" &&
                initialStoreId != "GUDANG_HO"
            ) {
                setOf(initialStoreId)
            } else {
                emptySet()
            }
        )
    }
    var autoPairTransfer by remember { mutableStateOf(true) }
    var dateKey by remember { mutableStateOf(todayDateKey()) }
    var qtyText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<StockMovement?>(null) }
    var editTarget by remember { mutableStateOf<StockMovement?>(null) }

    var itemRows by remember(isGudangMode) {
        mutableStateOf(listOf(StockMovementItemDraft(includeCategoryMetadata = !isGudangMode)))
    }
    var showPreviewModal by remember { mutableStateOf(false) }
    var showAddStoreDialog by remember { mutableStateOf(false) }

    // Retur ke HO state
    var returnItemRows by remember(isGudangMode) {
        mutableStateOf(listOf(StockMovementItemDraft(includeCategoryMetadata = !isGudangMode)))
    }
    var showReturnPreviewModal by remember { mutableStateOf(false) }

    // Terima Barang dari Supplier state
    var supplierName by remember { mutableStateOf("") }
    var supplierDocRef by remember { mutableStateOf("") }
    var supplierItemRows by remember(isGudangMode, preferNewProductSupplier) {
        mutableStateOf(listOf(StockMovementItemDraft(includeCategoryMetadata = !isGudangMode)))
    }
    var showSupplierPreviewModal by remember { mutableStateOf(false) }

    val selectedGroup = MovementGroup.fromType(selectedType)
    val isGudangPengiriman = isGudangMode && selectedGroup == MovementGroup.TRANSFER
    val isGudangRetur = isGudangMode && selectedGroup == MovementGroup.RETURN
    val isGudangSupplier = isGudangMode && selectedGroup == MovementGroup.RECEIPT

    val effectiveType = when {
        isGudangPengiriman -> MovementType.TRANSFER_OUT
        isGudangRetur -> MovementType.OUT_RETURN
        isGudangSupplier -> MovementType.IN_REGULAR
        else -> selectedType
    }
    val gudangHoStore = remember(activeStores) {
        activeStores.firstOrNull { it.id == "HO" || it.id == "GUDANG_HO" }
            ?: StoreOutlet(
                id = "HO",
                name = "Gudang HO (Pusat Distribusi)",
                channel = SalesChannel.RAMAYANA.name,
                active = true,
                city = "Pusat"
            )
    }
    val destinationStores = remember(activeStores) {
        val nonHo = activeStores.filter { it.id != "HO" && it.id != "GUDANG_HO" }
        if (nonHo.isNotEmpty()) nonHo else activeStores
    }
    androidx.compose.runtime.LaunchedEffect(destinationStores, isGudangPengiriman, isGudangRetur) {
        if (isGudangPengiriman && destinationStores.isNotEmpty()) {
            val validIds = destinationStores.map { it.id }.toSet()
            val cleaned = selectedDestinationIds.intersect(validIds)
            if (cleaned.isEmpty()) {
                val defaultId = counterpartStoreId.takeIf { it in validIds } ?: destinationStores.first().id
                selectedDestinationIds = setOf(defaultId)
                counterpartStoreId = defaultId
            } else if (cleaned != selectedDestinationIds) {
                selectedDestinationIds = cleaned
                counterpartStoreId = cleaned.first()
            }
        }
        if (isGudangRetur &&
            destinationStores.isNotEmpty() &&
            (selectedStoreId.isBlank() || destinationStores.none { it.id == selectedStoreId })
        ) {
            selectedStoreId = destinationStores.first().id
        }
    }

    val selectedDestinationStores = remember(destinationStores, selectedDestinationIds) {
        destinationStores.filter { it.id in selectedDestinationIds }
    }
    val selectedStore = activeStores.firstOrNull { it.id == selectedStoreId }
    val isTransfer = effectiveType == MovementType.TRANSFER_OUT || effectiveType == MovementType.TRANSFER_IN
    val counterpartOptions = remember(activeStores, selectedStoreId) {
        activeStores.filter { it.id != selectedStoreId }
    }
    androidx.compose.runtime.LaunchedEffect(counterpartOptions, effectiveType, isGudangMode) {
        if (!isGudangMode &&
            (effectiveType == MovementType.TRANSFER_OUT || effectiveType == MovementType.TRANSFER_IN) &&
            counterpartOptions.isNotEmpty() &&
            (counterpartStoreId.isBlank() || counterpartOptions.none { it.id == counterpartStoreId })
        ) {
            counterpartStoreId = counterpartOptions.first().id
        }
    }
    val selectedCounterpart = selectedDestinationStores.firstOrNull()
        ?: destinationStores.firstOrNull { it.id == counterpartStoreId }
        ?: counterpartOptions.firstOrNull { it.id == counterpartStoreId }
    val activeBucket = effectiveType.fixedBucket ?: transferBucket
    val qtyValue = parseLongInput(qtyText, 10_000_000L)
    val nextSjNumber = remember(effectiveType, dateKey, movements, isGudangPengiriman, isGudangSupplier) {
        generateNextSjNumber(
            type = effectiveType,
            dateKey = dateKey,
            existingMovements = movements,
            isGudangPengiriman = isGudangPengiriman,
            isSupplierReceipt = isGudangSupplier
        )
    }
    val dispatchSjNumbers = remember(effectiveType, dateKey, movements, isGudangPengiriman, selectedDestinationStores.size) {
        if (isGudangPengiriman && selectedDestinationStores.size > 1) {
            generateSequentialSjNumbers(
                type = effectiveType,
                dateKey = dateKey,
                existingMovements = movements,
                count = selectedDestinationStores.size,
                isGudangPengiriman = true
            )
        } else {
            listOf(nextSjNumber)
        }
    }
    val saveTransferBatch: () -> Unit = {
        val effectiveOrigin = if (isGudangPengiriman) gudangHoStore else selectedStore
        val validItems = itemRows.filter {
            it.qty > 0L && (!isGudangPengiriman || (it.cleanSku.isNotBlank() && it.cleanSize.isNotBlank()))
        }
        if (effectiveOrigin != null && validItems.isNotEmpty()) {
            if (isGudangPengiriman && selectedDestinationStores.isNotEmpty() && onSaveStockMovementsMultiStore != null) {
                onSaveStockMovementsMultiStore(
                    effectiveOrigin,
                    selectedDestinationStores,
                    effectiveType,
                    dateKey,
                    validItems,
                    autoPairTransfer,
                    noteText.trim()
                ) {
                    showPreviewModal = false
                    noteText = ""
                    itemRows = listOf(StockMovementItemDraft(includeCategoryMetadata = !isGudangMode))
                    onDismiss()
                }
            } else if (selectedCounterpart != null) {
                val combinedNote = formatSjWithNote(nextSjNumber, noteText)
                onSaveStockMovementsBatch(
                    effectiveOrigin,
                    effectiveType,
                    dateKey,
                    validItems,
                    selectedCounterpart,
                    autoPairTransfer,
                    combinedNote
                ) {
                    showPreviewModal = false
                    noteText = ""
                    itemRows = listOf(StockMovementItemDraft(includeCategoryMetadata = !isGudangMode))
                    onDismiss()
                }
            }
        }
    }
    val saveReturnBatch: () -> Unit = {
        val validItems = returnItemRows.filter {
            it.qty > 0L && it.cleanSku.isNotBlank() && it.cleanSize.isNotBlank()
        }
        if (selectedStore != null && validItems.isNotEmpty()) {
            val combinedNote = formatSjWithNote(nextSjNumber, noteText)
            onSaveStockMovementsBatch(
                selectedStore,
                MovementType.OUT_RETURN,
                dateKey,
                validItems,
                gudangHoStore,
                false,
                combinedNote
            ) {
                showReturnPreviewModal = false
                noteText = ""
                returnItemRows = listOf(StockMovementItemDraft(includeCategoryMetadata = !isGudangMode))
                onDismiss()
            }
        }
    }
    val saveSupplierBatch: () -> Unit = {
        val validItems = supplierItemRows.filter {
            it.qty > 0L && it.cleanSku.isNotBlank() && it.cleanSize.isNotBlank()
        }
        if (supplierName.isNotBlank() && validItems.isNotEmpty()) {
            val manualSj = supplierDocRef.trim().ifBlank { nextSjNumber }
            val extraParts = buildList {
                add("Ref: $manualSj")
                if (noteText.isNotBlank()) add(noteText.trim())
            }.joinToString(" · ")
            val combinedNote = if (manualSj.startsWith("SJ-SP-")) {
                formatSjWithNote(manualSj, noteText.trim())
            } else {
                extraParts.take(200)
            }
            val supplierCounterpart = StoreOutlet(
                id = "SUPPLIER",
                name = supplierName.trim().take(60),
                channel = SalesChannel.RAMAYANA.name,
                active = true
            )
            onSaveStockMovementsBatch(
                gudangHoStore,
                MovementType.IN_REGULAR,
                dateKey,
                validItems,
                supplierCounterpart,
                false,
                combinedNote
            ) {
                showSupplierPreviewModal = false
                supplierName = ""
                supplierDocRef = ""
                noteText = ""
                supplierItemRows = listOf(StockMovementItemDraft(includeCategoryMetadata = !isGudangMode))
                onDismiss()
            }
        }
    }

    val sourceSnapshot = remember(selectedStore, visibleEntries, visibleMovements) {
        selectedStore?.let { computeStoreStockSnapshot(it, visibleEntries, visibleMovements) }
    }
    val counterpartSnapshot = remember(selectedCounterpart, visibleEntries, visibleMovements) {
        selectedCounterpart?.let { computeStoreStockSnapshot(it, visibleEntries, visibleMovements) }
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            when {
                                isGudangMode -> "Operasional Gudang IE-BE"
                                isOwner -> "Terima Gudang, Mutasi & Retur"
                                else -> "Terima Gudang & Mutasi Barang"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            when {
                                isGudangMode -> "Kirim ke Toko · Retur ke HO · Terima Supplier"
                                restrictToCurrentMonth2026 ->
                                    "Periode ${monthFullName(lockedMonth)} $SPG_LOCKED_YEAR · Terima, Mutasi & Retur HO"
                                isOwner -> "Terima Gudang · Mutasi Antar Toko · Retur ke Gudang (HO)"
                                else -> "Mode SPG/SPV · Terima, Mutasi & Ajukan Retur ke HO"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_stock_movement_sheet")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                }
            }

            // Form Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Segmented Group Selector
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        availableGroups.forEachIndexed { idx, group ->
                            SegmentedButton(
                                selected = selectedGroup == group,
                                onClick = {
                                    if (selectedGroup != group) {
                                        selectedType = if (isGudangMode) {
                                            when (group) {
                                                MovementGroup.TRANSFER -> MovementType.TRANSFER_OUT
                                                MovementGroup.RETURN -> MovementType.OUT_RETURN
                                                MovementGroup.RECEIPT -> MovementType.IN_REGULAR
                                            }
                                        } else {
                                            group.types.first()
                                        }
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(idx, availableGroups.size),
                                modifier = Modifier.testTag("movement_group_${group.name}")
                            ) {
                                Text(
                                    text = group.segmentedLabel(isGudangMode),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    when {
                        isGudangPengiriman -> {
                            GudangPengirimanSection(
                                gudangHoStore = gudangHoStore,
                                destinationStores = destinationStores,
                                selectedDestinationIds = selectedDestinationIds,
                                selectedDestinationStores = selectedDestinationStores,
                                availableWarehouseStock = availableWarehouseStock,
                                availableSkus = availableSkus,
                                autoPairTransfer = autoPairTransfer,
                                dateKey = dateKey,
                                sjNumbers = dispatchSjNumbers,
                                itemRows = itemRows,
                                noteText = noteText,
                                isSaving = isSaving,
                                onSelectedDestinationsChange = { ids ->
                                    selectedDestinationIds = ids
                                    counterpartStoreId = ids.firstOrNull().orEmpty()
                                },
                                onToggleAutoPair = { autoPairTransfer = it },
                                onOpenAddStore = { showAddStoreDialog = true },
                                onOpenDatePicker = { showDatePicker = true },
                                onUpdateItems = { itemRows = it },
                                onNoteChange = { noteText = it },
                                onSaveDirectClick = saveTransferBatch,
                                onPreviewClick = { showPreviewModal = true }
                            )
                        }
                        isGudangRetur -> {
                            GudangReturSection(
                                stores = destinationStores,
                                selectedStoreId = selectedStoreId,
                                selectedStore = selectedStore,
                                gudangHoStore = gudangHoStore,
                                availableWarehouseStock = availableWarehouseStock,
                                availableSkus = availableSkus,
                                dateKey = dateKey,
                                nextSjNumber = nextSjNumber,
                                itemRows = returnItemRows,
                                noteText = noteText,
                                isSaving = isSaving,
                                onSelectStore = { selectedStoreId = it },
                                onOpenDatePicker = { showDatePicker = true },
                                onUpdateItems = { returnItemRows = it },
                                onNoteChange = { noteText = it },
                                onSaveDirectClick = saveReturnBatch,
                                onPreviewClick = { showReturnPreviewModal = true }
                            )
                        }
                        isGudangSupplier -> {
                            GudangSupplierSection(
                                gudangHoStore = gudangHoStore,
                                supplierName = supplierName,
                                supplierDocRef = supplierDocRef,
                                availableSkus = availableSkus,
                                dateKey = dateKey,
                                nextSjNumber = nextSjNumber,
                                itemRows = supplierItemRows,
                                noteText = noteText,
                                isSaving = isSaving,
                                onSupplierNameChange = { supplierName = it },
                                onSupplierDocRefChange = { supplierDocRef = it },
                                onOpenDatePicker = { showDatePicker = true },
                                onUpdateItems = { supplierItemRows = it },
                                onNoteChange = { noteText = it },
                                onSaveDirectClick = saveSupplierBatch,
                                onPreviewClick = { showSupplierPreviewModal = true }
                            )
                        }
                        else -> {
                            // Standard Owner / SPG flow
                            val isStandardReturn = effectiveType.isReturnType
                            SingleStoreDropdownPicker(
                                label = when {
                                    effectiveType == MovementType.STOK_AWAL -> "Gudang HO (Stok Awal)"
                                    effectiveType == MovementType.TRANSFER_OUT -> "Toko Asal (yang Mengirim)"
                                    effectiveType == MovementType.TRANSFER_IN -> "Toko Penerima"
                                    isStandardReturn -> "Toko Asal (yang Retur ke Gudang HO)"
                                    else -> "Toko Penerima dari Gudang"
                                },
                                stores = activeStores,
                                selectedStoreId = selectedStoreId,
                                onSelectStore = { newId ->
                                    selectedStoreId = newId
                                    if (counterpartStoreId == newId) counterpartStoreId = ""
                                },
                                testTagPrefix = "movement_store"
                            )

                            if (selectedGroup == MovementGroup.RETURN) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth().testTag("standard_retur_target_ho_box")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "Retur ke ${gudangHoStore.name}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                            Text(
                                                text = "Tujuan otomatis ke Gudang HO (tanpa pilih Toko Tujuan) · Tercatat sebagai OUT_RETURN menunggu persetujuan SPV.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (selectedGroup == MovementGroup.TRANSFER) {
                                            "Arah Mutasi Antar Toko"
                                        } else {
                                            "Detail Penerimaan Gudang"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        selectedGroup.types.forEach { type ->
                                            val isAdd = type.sign > 0
                                            FilterChip(
                                                selected = effectiveType == type,
                                                onClick = { selectedType = type },
                                                label = { Text(type.label) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = if (isAdd) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.errorContainer
                                                    },
                                                    selectedLabelColor = if (isAdd) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onErrorContainer
                                                    }
                                                ),
                                                modifier = Modifier.testTag("movement_type_${type.name}")
                                            )
                                        }
                                    }
                                }
                            }

                            if (!isTransfer) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (isStandardReturn) "Jenis Barang Retur *" else "Jenis Barang",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        StockBucket.entries.forEach { bucket ->
                                            FilterChip(
                                                selected = transferBucket == bucket,
                                                onClick = { transferBucket = bucket },
                                                label = { Text(bucket.label) },
                                                modifier = Modifier.testTag("transfer_bucket_${bucket.name}")
                                            )
                                        }
                                    }
                                }
                            }

                            if (isTransfer) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Toko Tujuan *",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (isOwner || isGudangMode) {
                                            TextButton(
                                                onClick = { showAddStoreDialog = true },
                                                modifier = Modifier.testTag("quick_add_destination_store_button")
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Tambah Toko Tujuan")
                                            }
                                        }
                                    }

                                    if (counterpartOptions.isEmpty()) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                            modifier = Modifier.fillMaxWidth().testTag("empty_destination_warning_banner")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.WarningAmber,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Text(
                                                    text = "Belum ada toko tujuan yang terdaftar. Silakan klik tombol \"Tambah Toko Tujuan\" di atas.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            }
                                        }
                                    } else {
                                        SingleStoreDropdownPicker(
                                            label = "Pilih Toko Tujuan Langsung",
                                            stores = counterpartOptions,
                                            selectedStoreId = counterpartStoreId,
                                            onSelectStore = { counterpartStoreId = it },
                                            testTagPrefix = "movement_counterpart"
                                        )
                                        if (selectedCounterpart != null) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Toko Tujuan: ${selectedCounterpart.name} (ID: ${selectedCounterpart.id})",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                        Text(
                                                            text = "Stok otomatis dicatat keluar dari ${selectedStore?.name.orEmpty()} dan masuk ke ${selectedCounterpart.name}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Switch(checked = autoPairTransfer, onCheckedChange = { autoPairTransfer = it })
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            DateAndSjStrip(
                                dateKey = dateKey,
                                nextSjNumber = nextSjNumber,
                                sjLabel = if (effectiveType.isReturnType) {
                                    "No. SJ Retur Otomatis (SJ-RT)"
                                } else {
                                    "No. SJ Otomatis (Running Number)"
                                },
                                onOpenDatePicker = { showDatePicker = true }
                            )

                            if (isTransfer) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Rincian Barang Mutasi (${itemRows.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    TextButton(
                                        onClick = { itemRows = prependItemRow(itemRows, StockMovementItemDraft()) },
                                        modifier = Modifier.testTag("add_item_row_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Tambah Baris")
                                    }
                                }

                                itemRows.forEachIndexed { index, rowItem ->
                                    key(rowItem.id) {
                                        ItemRowCard(
                                            index = index,
                                            totalRows = itemRows.size,
                                            rowItem = rowItem,
                                            canDelete = itemRows.size > 1,
                                            priceLabel = "Harga Satuan (Rp) *",
                                            onDelete = { itemRows = itemRows.filterIndexed { i, _ -> i != index } },
                                            onUpdate = { updated ->
                                                itemRows = itemRows.mapIndexed { i, it -> if (i == index) updated else it }
                                            }
                                        )
                                    }
                                }

                                val totalQtyAll = itemRows.sumOf { it.qty }
                                val totalValAll = itemRows.sumOf { it.subtotal }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Total Barang:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "${formatNumber(totalQtyAll)} pcs · ${formatRupiah(totalValAll)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = noteText,
                                    onValueChange = { if (it.length <= 160) noteText = it },
                                    label = { Text("Catatan Tambahan") },
                                    placeholder = { Text("Opsional (dus/kurir/keterangan)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("movement_note_input")
                                )
                            } else if (effectiveType.isReturnType) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = qtyText,
                                        onValueChange = { qtyText = it.filter { c -> c.isDigit() }.take(7) },
                                        label = { Text("Qty Retur (pcs) *") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("movement_qty_input")
                                    )
                                    OutlinedTextField(
                                        value = noteText,
                                        onValueChange = { if (it.length <= 160) noteText = it },
                                        label = { Text("Alasan Retur (Opsional)") },
                                        placeholder = { Text("Opsional (mis. barang cacat / overstock / tukar ukuran)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("retur_reason_input")
                                    )
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = qtyText,
                                        onValueChange = { qtyText = it.filter { c -> c.isDigit() }.take(7) },
                                        label = { Text("Qty (pcs) *") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(0.85f).testTag("movement_qty_input")
                                    )
                                    OutlinedTextField(
                                        value = noteText,
                                        onValueChange = { if (it.length <= 160) noteText = it },
                                        label = { Text("Catatan Tambahan") },
                                        placeholder = { Text("Opsional (dus/kurir)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1.35f).testTag("movement_note_input")
                                    )
                                }
                            }

                            var standardValidationError by remember(selectedStoreId, counterpartStoreId, effectiveType, qtyText, itemRows) {
                                mutableStateOf<String?>(null)
                            }
                            val canProceed = selectedStore != null && (!isTransfer || (selectedCounterpart != null && itemRows.any { it.qty > 0L })) && (isTransfer || qtyValue > 0L)
                            val totalItemQty = if (isTransfer) itemRows.sumOf { it.qty } else qtyValue

                            val missingHint = when {
                                selectedStore == null -> "Pilih toko asal terlebih dahulu."
                                isTransfer && counterpartOptions.isEmpty() -> "Belum ada toko tujuan lain. Minta Owner menambahkan cabang."
                                isTransfer && selectedCounterpart == null -> "Pilih toko tujuan terlebih dahulu."
                                isTransfer && itemRows.none { it.qty > 0L } -> "Isi minimal 1 barang dengan Qty > 0 pcs."
                                !isTransfer && qtyValue <= 0L -> "Isi Qty lebih dari 0 pcs."
                                else -> null
                            }

                            if (standardValidationError != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth().testTag("standard_movement_validation_error")
                                ) {
                                    Text(
                                        text = standardValidationError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            } else if (!canProceed && missingHint != null) {
                                Text(
                                    text = missingHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (isTransfer) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (canProceed) {
                                                standardValidationError = null
                                                saveTransferBatch()
                                            } else {
                                                standardValidationError = missingHint ?: "Lengkapi data mutasi terlebih dahulu."
                                            }
                                        },
                                        enabled = !isSaving,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1.25f)
                                            .height(48.dp)
                                            .testTag("save_transfer_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isSaving) "Menyimpan..." else "Simpan Mutasi (${formatNumber(totalItemQty)} pcs)",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    androidx.compose.material3.OutlinedButton(
                                        onClick = {
                                            if (canProceed) {
                                                standardValidationError = null
                                                showPreviewModal = true
                                            } else {
                                                standardValidationError = missingHint ?: "Lengkapi data mutasi terlebih dahulu."
                                            }
                                        },
                                        enabled = !isSaving,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(0.95f)
                                            .height(48.dp)
                                            .testTag("preview_surat_jalan_button")
                                    ) {
                                        Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Pratinjau", maxLines = 1)
                                    }
                                }
                            } else if (isStandardReturn) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (selectedStore != null && qtyValue > 0L) {
                                                standardValidationError = null
                                                val combinedNote = formatSjWithNote(nextSjNumber, noteText)
                                                onSaveMovement(
                                                    selectedStore,
                                                    effectiveType,
                                                    activeBucket,
                                                    dateKey,
                                                    qtyValue,
                                                    gudangHoStore,
                                                    false,
                                                    combinedNote
                                                ) {
                                                    qtyText = ""
                                                    noteText = ""
                                                }
                                            } else {
                                                standardValidationError = missingHint ?: "Isi Qty retur lebih dari 0 pcs."
                                            }
                                        },
                                        enabled = !isSaving,
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1.25f).height(48.dp).testTag("save_stock_movement_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isSaving) "Menyimpan..." else "Simpan Retur (${formatNumber(qtyValue)} pcs)",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    androidx.compose.material3.OutlinedButton(
                                        onClick = {
                                            if (selectedStore != null && qtyValue > 0L) {
                                                standardValidationError = null
                                                showReturnPreviewModal = true
                                            } else {
                                                standardValidationError = missingHint ?: "Isi Qty retur lebih dari 0 pcs."
                                            }
                                        },
                                        enabled = !isSaving,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(0.95f).height(48.dp).testTag("preview_standard_retur_button")
                                    ) {
                                        Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Pratinjau", maxLines = 1)
                                    }
                                }
                            } else {
                                Button(
                                    onClick = {
                                        if (selectedStore != null && qtyValue > 0L) {
                                            standardValidationError = null
                                            val combinedNote = formatSjWithNote(nextSjNumber, noteText)
                                            onSaveMovement(
                                                selectedStore,
                                                effectiveType,
                                                activeBucket,
                                                dateKey,
                                                qtyValue,
                                                null,
                                                false,
                                                combinedNote
                                            ) {
                                                qtyText = ""
                                                noteText = ""
                                            }
                                        } else {
                                            standardValidationError = missingHint ?: "Isi Qty lebih dari 0 pcs."
                                        }
                                    },
                                    enabled = !isSaving,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_stock_movement_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isSaving) "Menyimpan..." else "Simpan ${effectiveType.shortLabel} (${formatNumber(qtyValue)} pcs)",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Recent history
            Text(
                text = if (isGudangMode) "Riwayat Operasional Gudang (${visibleMovements.size})" else "Riwayat Pergerakan Stok (${visibleMovements.size})",
                style = MaterialTheme.typography.titleMedium
            )

            if (visibleMovements.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when {
                            isGudangMode -> "Belum ada pengiriman barang ke toko, retur ke HO, atau penerimaan dari supplier."
                            restrictToCurrentMonth2026 ->
                                "Belum ada penerimaan gudang atau mutasi antar toko pada ${monthFullName(lockedMonth)} $SPG_LOCKED_YEAR."
                            else -> "Belum ada pengiriman barang, mutasi antar toko, atau retur yang dicatat."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleMovements.take(50).forEach { mov ->
                        val isStokAwal = mov.resolvedType == MovementType.STOK_AWAL
                        val isAdd = mov.resolvedType.sign > 0
                        val isReturnMov = mov.resolvedType.isReturnType
                        val isSupplierReceipt = isGudangMode && (mov.resolvedType == MovementType.IN_NEW || mov.resolvedType == MovementType.IN_REGULAR)
                        val isGudangKirimMov = isGudangMode && mov.resolvedType == MovementType.TRANSFER_OUT

                        val badgeLabel = when {
                            isStokAwal -> "Stok Awal"
                            isSupplierReceipt -> "Supplier"
                            isGudangKirimMov -> "Kirim"
                            isReturnMov -> if (mov.resolvedType == MovementType.OUT_RETURN) "Retur HO (OUT_RETURN)" else "Retur HO"
                            else -> mov.resolvedType.shortLabel
                        }
                        val rowTitle = when {
                            isStokAwal -> "Stok Awal Gudang${if (mov.sku.isNotBlank()) " · ${mov.sku}" else ""}${if (mov.resolvedSizeLabel.isNotBlank()) " (${mov.resolvedSizeLabel})" else ""}"
                            isSupplierReceipt -> "Gudang HO ← ${mov.counterpartStoreName.ifBlank { "Supplier" }}"
                            isGudangKirimMov && mov.counterpartStoreName.isNotBlank() -> "${mov.storeName} → ${mov.counterpartStoreName}"
                            isReturnMov -> "${mov.storeName} → Gudang HO"
                            else -> mov.storeName
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = when {
                                                isStokAwal -> MaterialTheme.colorScheme.secondaryContainer
                                                isAdd -> MaterialTheme.colorScheme.primaryContainer
                                                else -> MaterialTheme.colorScheme.errorContainer
                                            }
                                        ) {
                                            Text(
                                                text = badgeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = when {
                                                    isStokAwal -> MaterialTheme.colorScheme.onSecondaryContainer
                                                    isAdd -> MaterialTheme.colorScheme.onPrimaryContainer
                                                    else -> MaterialTheme.colorScheme.onErrorContainer
                                                },
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = rowTitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (mov.status.isNotBlank()) {
                                            val st = mov.resolvedStatus
                                            val stBg = when (st) {
                                                MovementStatus.PENDING -> MaterialTheme.colorScheme.secondaryContainer
                                                MovementStatus.CONFIRMED -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                                MovementStatus.DISPUTED -> MaterialTheme.colorScheme.secondaryContainer
                                                MovementStatus.REJECTED -> MaterialTheme.colorScheme.errorContainer
                                            }
                                            val stFg = when (st) {
                                                MovementStatus.PENDING -> MaterialTheme.colorScheme.onSecondaryContainer
                                                MovementStatus.CONFIRMED -> MaterialTheme.colorScheme.onPrimaryContainer
                                                MovementStatus.DISPUTED -> MaterialTheme.colorScheme.onSecondaryContainer
                                                MovementStatus.REJECTED -> MaterialTheme.colorScheme.onErrorContainer
                                            }
                                            Surface(shape = RoundedCornerShape(6.dp), color = stBg) {
                                                Text(
                                                    text = st.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = stFg,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    val (sjNo, extraNote) = splitSjAndNote(mov.note)
                                    val pairInfo = if (!isGudangMode && !isReturnMov && mov.counterpartStoreName.isNotBlank()) {
                                        val dir = if (mov.resolvedType == MovementType.TRANSFER_OUT) "ke" else "dari"
                                        " · $dir ${mov.counterpartStoreName}"
                                    } else ""
                                    val skuInfo = if (mov.sku.isNotBlank()) " · SKU: ${mov.sku}" else ""
                                    val sizeInfo = if (mov.resolvedSizeLabel.isNotBlank()) " · Size: ${mov.resolvedSizeLabel}" else ""
                                    val catInfo = if (!isGudangMode && mov.productCategory.isNotBlank()) " · ${mov.resolvedCategory.label}" else ""
                                    val bucketInfo = if (!isGudangMode) " · ${mov.resolvedBucket.shortLabel}" else ""
                                    val priceInfo = if (mov.subtotal > 0L) " · ${formatRupiah(mov.subtotal)}" else ""
                                    Text(
                                        text = "${formatDateDisplay(mov.dateKey)}$bucketInfo$catInfo$skuInfo$sizeInfo$pairInfo$priceInfo",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (sjNo.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                        ) {
                                            Text(
                                                text = "No. SJ: $sjNo",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (extraNote.isNotBlank()) {
                                        Text(
                                            text = if (isReturnMov) "Alasan retur: $extraNote" else extraNote,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (mov.confirmationNote.isNotBlank()) {
                                        Text(
                                            text = "Catatan terima: ${mov.confirmationNote}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (mov.resolvedStatus == MovementStatus.REJECTED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    if (mov.confirmedBy.isNotBlank() && (mov.previousStock != 0L || mov.finalStock != 0L)) {
                                        Text(
                                            text = "Stok cabang: ${formatNumber(mov.previousStock)} -> ${formatNumber(mov.finalStock)} · Konfirmasi: ${mov.confirmedBy}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                                        )
                                    } else if (mov.submittedByEmail.isNotBlank()) {
                                        Text(
                                            text = "Oleh: ${mov.submittedByEmail}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${if (isAdd) "+" else "-"}${formatNumber(mov.qty)}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isAdd) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                    )
                                    val balanceAfter = runningBalances[mov.id]
                                    if (balanceAfter != null) {
                                        Text(
                                            text = "Saldo: ${formatNumber(balanceAfter)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                val canEditRow = (onEditMovementWithSku != null || onEditMovement != null) &&
                                    (isOwner || (canEditSavedReturns && mov.resolvedType.isReturnType))
                                if (canEditRow) {
                                    IconButton(
                                        onClick = { editTarget = mov },
                                        modifier = Modifier.testTag("edit_movement_${mov.id}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Ubah riwayat stok",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (isOwner) {
                                    IconButton(onClick = { deleteTarget = mov }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Hapus riwayat stok",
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
        }
    }

    if (showPreviewModal) {
        val effectiveOrigin = if (isGudangPengiriman) gudangHoStore else selectedStore
        if (effectiveOrigin != null) {
            SuratJalanPreviewDialog(
                sjNumber = nextSjNumber,
                sjNumbers = dispatchSjNumbers,
                dateKey = dateKey,
                sourceStore = effectiveOrigin,
                destStore = selectedCounterpart,
                destStores = if (isGudangPengiriman) selectedDestinationStores else listOfNotNull(selectedCounterpart),
                items = itemRows.filter {
                    it.qty > 0L && (!isGudangPengiriman || (it.cleanSku.isNotBlank() && it.cleanSize.isNotBlank()))
                },
                note = noteText,
                isSaving = isSaving,
                isGudangMode = isGudangMode,
                onDismiss = { showPreviewModal = false },
                onConfirmSave = saveTransferBatch
            )
        }
    }

    if (showReturnPreviewModal && selectedStore != null) {
        val previewReturnTypeLabel = if (!isGudangRetur && effectiveType == MovementType.OUT_RETURN) {
            "Retur ke Gudang (HO) · ${activeBucket.shortLabel} (OUT_RETURN)"
        } else null
        val previewReturnItems = if (isGudangRetur) {
            returnItemRows.filter { it.qty > 0L && it.cleanSku.isNotBlank() && it.cleanSize.isNotBlank() }
        } else {
            listOf(
                StockMovementItemDraft(
                    category = if (activeBucket == StockBucket.NEW) ProductCategory.NEW_PRODUCT else ProductCategory.COUNTER,
                    bucket = activeBucket,
                    qtyText = qtyValue.toString()
                )
            ).filter { it.qty > 0L }
        }
        SuratJalanReturPreviewDialog(
            sjNumber = nextSjNumber,
            dateKey = dateKey,
            sourceStore = selectedStore,
            gudangHoStore = gudangHoStore,
            returnTypeLabel = previewReturnTypeLabel,
            hideCategory = isGudangMode,
            items = previewReturnItems,
            note = noteText,
            isSaving = isSaving,
            onDismiss = { showReturnPreviewModal = false },
            onConfirmSave = {
                if (isGudangRetur) {
                    saveReturnBatch()
                } else {
                    val combinedNote = formatSjWithNote(nextSjNumber, noteText)
                    onSaveMovement(
                        selectedStore,
                        effectiveType,
                        activeBucket,
                        dateKey,
                        qtyValue,
                        gudangHoStore,
                        false,
                        combinedNote
                    ) {
                        showReturnPreviewModal = false
                        qtyText = ""
                        noteText = ""
                        onDismiss()
                    }
                }
            }
        )
    }

    if (showSupplierPreviewModal) {
        val manualSj = supplierDocRef.trim().ifBlank { nextSjNumber }
        SupplierReceiptPreviewDialog(
            sjNumber = manualSj,
            dateKey = dateKey,
            supplierName = supplierName.trim(),
            supplierDocRef = manualSj,
            gudangHoStore = gudangHoStore,
            items = supplierItemRows.filter { it.qty > 0L && it.cleanSku.isNotBlank() && it.cleanSize.isNotBlank() },
            note = noteText,
            isSaving = isSaving,
            hideCategory = isGudangMode,
            onDismiss = { showSupplierPreviewModal = false },
            onConfirmSave = saveSupplierBatch
        )
    }

    if (showAddStoreDialog) {
        AddDestinationStoreDialog(
            onDismiss = { showAddStoreDialog = false },
            onSaveStore = onSaveStore,
            onStoreAdded = { newId ->
                counterpartStoreId = newId
            }
        )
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
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Batal") } }
        ) {
            DatePicker(state = pickerState)
        }
    }

    deleteTarget?.let { mov ->
        val pairNote = if (mov.counterpartStoreName.isNotBlank() &&
            (mov.resolvedType == MovementType.TRANSFER_OUT || mov.resolvedType == MovementType.TRANSFER_IN)
        ) {
            "\n\nJika mutasi ini dicatat berpasangan, hapus juga catatan pasangannya di ${mov.counterpartStoreName}."
        } else ""
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus catatan stok?") },
            text = { Text("${mov.resolvedType.label} sebesar ${formatNumber(mov.qty)} pcs di ${mov.storeName} akan dihapus & saldo stok dihitung ulang.$pairNote") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteMovement(mov.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Batal") } }
        )
    }

    editTarget?.let { mov ->
        val editWithSku = onEditMovementWithSku
        val editLegacy = onEditMovement
        if (editWithSku != null || editLegacy != null) {
            val isReturnEdit = mov.resolvedType.isReturnType
            var editSkuText by remember(mov.id) { mutableStateOf(mov.sku) }
            var editSize by remember(mov.id) { mutableStateOf(mov.resolvedSizeLabel) }
            var editQtyText by remember(mov.id) { mutableStateOf(mov.qty.toString()) }
            var editPriceText by remember(mov.id) { mutableStateOf(if (mov.unitPrice > 0L) mov.unitPrice.toString() else "") }
            var editDateKey by remember(mov.id) { mutableStateOf(mov.dateKey) }
            var editNoteText by remember(mov.id) { mutableStateOf(mov.note) }
            var editBucket by remember(mov.id) { mutableStateOf(mov.resolvedBucket) }
            var editCategory by remember(mov.id) { mutableStateOf(mov.resolvedCategory) }
            val parsedQty = parseLongInput(editQtyText, 10_000_000L)
            val parsedPrice = parseLongInput(editPriceText, 100_000_000_000L)
            AlertDialog(
                onDismissRequest = { editTarget = null },
                title = {
                    Text(if (isReturnEdit) "Ubah Data Retur Tersimpan" else "Ubah Transaksi Stok")
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${mov.resolvedType.label} · ${mov.counterpartStoreName.ifBlank { mov.storeName }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isGudangMode) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                OutlinedTextField(
                                    value = editSkuText,
                                    onValueChange = { editSkuText = it.take(80) },
                                    label = { Text("SKU / Artikel") },
                                    placeholder = { Text("Mis. KAO-001") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("edit_movement_sku_input")
                                )
                                GarmentSizeDropdown(
                                    selectedSize = editSize,
                                    onSelectSize = { editSize = it },
                                    label = "Size",
                                    allowClear = true,
                                    modifier = Modifier.width(114.dp),
                                    testTag = "edit_movement_size_dropdown"
                                )
                            }
                        } else if (isReturnEdit) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Jenis Stok Retur",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    StockBucket.entries.forEach { b ->
                                        FilterChip(
                                            selected = editBucket == b,
                                            onClick = { editBucket = b },
                                            label = { Text(b.shortLabel) },
                                            modifier = Modifier.testTag("edit_return_bucket_${b.name}")
                                        )
                                    }
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Kategori Produk",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ProductCategory.entries.forEach { cat ->
                                        FilterChip(
                                            selected = editCategory == cat,
                                            onClick = {
                                                editCategory = cat
                                                editBucket = cat.defaultStockBucket
                                            },
                                            label = { Text(cat.label) },
                                            modifier = Modifier.testTag("edit_return_cat_${cat.name}")
                                        )
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = editQtyText,
                            onValueChange = { editQtyText = it.filter { c -> c.isDigit() }.take(7) },
                            label = { Text("Jumlah (pcs) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("edit_movement_qty_input")
                        )
                        OutlinedTextField(
                            value = editDateKey,
                            onValueChange = { editDateKey = it.take(10) },
                            label = { Text("Tanggal (YYYY-MM-DD)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("edit_movement_date_input")
                        )
                        OutlinedTextField(
                            value = editPriceText,
                            onValueChange = { editPriceText = it.filter { c -> c.isDigit() }.take(11) },
                            label = { Text("Harga Satuan (Rp)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("edit_movement_price_input")
                        )
                        OutlinedTextField(
                            value = editNoteText,
                            onValueChange = { editNoteText = it.take(200) },
                            label = { Text("No. SJ & Catatan") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("edit_movement_note_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (isGudangMode && editWithSku != null) {
                                editWithSku(
                                    mov.id,
                                    editDateKey,
                                    editSkuText.trim(),
                                    editSize,
                                    parsedQty,
                                    parsedPrice,
                                    editNoteText,
                                    null,
                                    null
                                ) {
                                    editTarget = null
                                }
                            } else if (editLegacy != null) {
                                editLegacy(
                                    mov.id,
                                    editDateKey,
                                    parsedQty,
                                    parsedPrice,
                                    editNoteText,
                                    if (!isGudangMode && isReturnEdit) editBucket else null,
                                    if (!isGudangMode && isReturnEdit) editCategory else null
                                ) {
                                    editTarget = null
                                }
                            }
                        },
                        enabled = !isSaving && parsedQty > 0L && editDateKey.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$")),
                        modifier = Modifier.testTag("confirm_edit_movement_button")
                    ) {
                        Text(if (isSaving) "Menyimpan..." else "Simpan & Hitung Ulang")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editTarget = null }) { Text("Batal") }
                }
            )
        }
    }
}

@Composable
private fun AddDestinationStoreDialog(
    onDismiss: () -> Unit,
    onSaveStore: (String?, SalesChannel, String, String, String, Long, Long, Long, Long, Boolean, String, () -> Unit) -> Unit,
    onStoreAdded: (String) -> Unit
) {
    var storeName by remember { mutableStateOf("") }
    var storeIdText by remember { mutableStateOf("") }
    var channel by remember { mutableStateOf(SalesChannel.RAMAYANA) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Toko Tujuan Baru") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = storeName,
                    onValueChange = { storeName = it.take(60) },
                    label = { Text("Nama Toko *") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("quick_store_name_input")
                )
                OutlinedTextField(
                    value = storeIdText,
                    onValueChange = { storeIdText = it.filter { c -> c.isLetterOrDigit() || c == '_' || c == '-' }.take(32) },
                    label = { Text("ID Toko (Opsional, mis. R21)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("quick_store_id_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SalesChannel.entries.forEach { ch ->
                        FilterChip(
                            selected = channel == ch,
                            onClick = { channel = ch },
                            label = { Text(ch.displayName) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (storeName.isNotBlank()) {
                        val cleanId = storeIdText.trim()
                        onSaveStore(
                            null,
                            channel,
                            storeName.trim(),
                            "",
                            "",
                            0L,
                            0L,
                            0L,
                            0L,
                            true,
                            cleanId
                        ) {
                            val savedId = cleanId.ifBlank { storeName.trim() }
                            onStoreAdded(savedId)
                            onDismiss()
                        }
                    }
                },
                enabled = storeName.isNotBlank()
            ) {
                Text("Simpan & Pilih")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun GudangPengirimanSection(
    gudangHoStore: StoreOutlet,
    destinationStores: List<StoreOutlet>,
    selectedDestinationIds: Set<String>,
    selectedDestinationStores: List<StoreOutlet>,
    availableWarehouseStock: Long?,
    availableSkus: List<String>,
    autoPairTransfer: Boolean,
    dateKey: String,
    sjNumbers: List<String>,
    itemRows: List<StockMovementItemDraft>,
    noteText: String,
    isSaving: Boolean,
    onSelectedDestinationsChange: (Set<String>) -> Unit,
    onToggleAutoPair: (Boolean) -> Unit,
    onOpenAddStore: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onUpdateItems: (List<StockMovementItemDraft>) -> Unit,
    onNoteChange: (String) -> Unit,
    onSaveDirectClick: () -> Unit,
    onPreviewClick: () -> Unit
) {
    val branchCount = selectedDestinationStores.size
    val perBranchQty = itemRows.sumOf { it.qty }
    val totalShipQty = perBranchQty * branchCount.toLong()
    val availStock = availableWarehouseStock
    val isInsufficientStock = availStock != null && totalShipQty > availStock
    val sjDisplay = when {
        sjNumbers.isEmpty() -> "-"
        sjNumbers.size == 1 -> sjNumbers.first()
        else -> "${sjNumbers.first()} s.d. ${sjNumbers.last()}"
    }

    // 1. Gudang Asal (Default Read-only Gudang HO)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Gudang Asal (Default)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(
                1.dp,
                if (isInsufficientStock) MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth().testTag("gudang_asal_box")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalShipping,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = gudangHoStore.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Pusat Distribusi · Pengiriman langsung ke cabang",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (availStock != null) {
                    val stockLow = availStock <= 0L || isInsufficientStock
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (stockLow) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Stok Akhir: ${formatNumber(availStock.coerceAtLeast(0L))} pcs",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold,
                            color = if (stockLow) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }

    // 2. Toko Tujuan * (Menu Pilihan Toko Langsung — Multi-Cabang)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Menu Pilihan Cabang Tujuan *",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (destinationStores.isEmpty()) {
                TextButton(
                    onClick = onOpenAddStore,
                    modifier = Modifier.testTag("quick_add_destination_store_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Tambah Toko")
                }
            } else {
                Text(
                    text = "$branchCount/${destinationStores.size} dipilih",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (destinationStores.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().testTag("empty_destination_warning_banner")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Belum ada cabang aktif terdaftar. Klik \"Tambah Toko\" di atas untuk mendaftarkan cabang pertama.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        } else {
            MultiStoreSelectionMenu(
                stores = destinationStores,
                selectedStoreIds = selectedDestinationIds,
                onSelectedStoreIdsChange = onSelectedDestinationsChange
            )
            if (selectedDestinationStores.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (branchCount == 1) {
                                    "Tujuan: ${selectedDestinationStores.first().name}"
                                } else {
                                    "Mutasi Serentak ke $branchCount Cabang"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (branchCount == 1) {
                                    "Otomatis catat stok keluar Gudang HO & kirim notif SPG tujuan"
                                } else {
                                    "Otomatis buat $branchCount Surat Jalan terpisah & notif semua SPG cabang"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = autoPairTransfer, onCheckedChange = onToggleAutoPair)
                    }
                }
            }
        }
    }

    // 3. Date & Auto SJ
    DateAndSjStrip(
        dateKey = dateKey,
        nextSjNumber = sjDisplay,
        sjLabel = if (branchCount > 1) "No. SJ Otomatis ($branchCount Surat Jalan)" else "No. SJ Pengiriman (Otomatis)",
        onOpenDatePicker = onOpenDatePicker
    )

    // 4. Rincian Daftar SKU / Artikel Pengiriman
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = "Daftar SKU / Artikel Kirim (${itemRows.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Semua varian SKU disimpan dalam 1 No. Surat Jalan",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    itemRows.forEachIndexed { index, rowItem ->
        key(rowItem.id) {
            GudangSkuItemRowCard(
                index = index,
                totalRows = itemRows.size,
                rowItem = rowItem,
                availableSkus = availableSkus,
                canDelete = itemRows.size > 1,
                priceLabel = "Harga Satuan (Rp)",
                onDelete = { onUpdateItems(itemRows.filterIndexed { i, _ -> i != index }) },
                onUpdate = { updated ->
                    onUpdateItems(itemRows.mapIndexed { i, it -> if (i == index) updated else it })
                }
            )
        }
    }

    androidx.compose.material3.OutlinedButton(
        onClick = {
            onUpdateItems(
                prependItemRow(
                    itemRows,
                    StockMovementItemDraft(includeCategoryMetadata = false)
                )
            )
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("add_item_row_button")
    ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("+ Tambah Varian SKU", fontWeight = FontWeight.Bold)
    }

    val totalQtyPerBranch = itemRows.sumOf { it.qty }
    val totalValPerBranch = itemRows.sumOf { it.subtotal }
    val grandTotalQty = totalQtyPerBranch * branchCount.coerceAtLeast(0).toLong()
    val grandTotalVal = totalValPerBranch * branchCount.coerceAtLeast(0).toLong()
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (branchCount > 1) "Total Qty per Cabang:" else "Total Qty:",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${formatNumber(totalQtyPerBranch)} pcs",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (branchCount > 1) "Total Nilai per Cabang:" else "Total Nilai:",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = formatRupiah(totalValPerBranch),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (branchCount > 1) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Total Keluar HO ($branchCount cabang):",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${formatNumber(grandTotalQty)} pcs · ${formatRupiah(grandTotalVal)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        fontWeight = FontWeight.Bold,
                        color = if (isInsufficientStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    OutlinedTextField(
        value = noteText,
        onValueChange = { if (it.length <= 160) onNoteChange(it) },
        label = { Text("Catatan Tambahan") },
        placeholder = { Text("Opsional (dus/ekspedisi/keterangan)") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("movement_note_input")
    )

    if (isInsufficientStock && grandTotalQty > 0L && availStock != null) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().testTag("insufficient_warehouse_stock_warning")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Stok gudang tidak mencukupi! Tersedia ${formatNumber(availStock.coerceAtLeast(0L))} pcs, dibutuhkan ${formatNumber(grandTotalQty)} pcs (${formatNumber(totalQtyPerBranch)} pcs × $branchCount cabang).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }

    var transferValidationError by remember(selectedDestinationStores, itemRows, isInsufficientStock) {
        mutableStateOf<String?>(null)
    }
    val hasValidSkuRows = itemRows.isNotEmpty() && itemRows.all {
        it.cleanSku.isNotBlank() && it.cleanSize.isNotBlank() && it.qty > 0L
    }
    val canProceed = selectedDestinationStores.isNotEmpty() && hasValidSkuRows && !isInsufficientStock
    val missingTransferHint = when {
        selectedDestinationStores.isEmpty() -> "Pilih minimal 1 cabang tujuan dari menu di atas."
        itemRows.any { it.cleanSku.isBlank() } -> "Isi kode SKU / Artikel pada setiap baris barang."
        itemRows.any { it.cleanSize.isBlank() } -> "Pilih varian Size (S–5XL) pada setiap baris barang."
        itemRows.any { it.qty <= 0L } -> "Isi Qty lebih dari 0 pcs pada setiap baris barang."
        isInsufficientStock -> "Stok Gudang HO tidak mencukupi total pengiriman."
        else -> null
    }
    if (transferValidationError != null) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().testTag("transfer_validation_error")
        ) {
            Text(
                text = transferValidationError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(10.dp)
            )
        }
    } else if (!canProceed && !isInsufficientStock && missingTransferHint != null) {
        Text(
            text = missingTransferHint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = {
                if (canProceed) {
                    transferValidationError = null
                    onSaveDirectClick()
                } else {
                    transferValidationError = missingTransferHint ?: "Lengkapi SKU / Artikel dan Qty pengiriman terlebih dahulu."
                }
            },
            enabled = !isSaving && !isInsufficientStock,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1.4f).height(50.dp).testTag("save_gudang_transfer_button")
        ) {
            Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = when {
                    isSaving -> "Menyimpan..."
                    branchCount > 1 -> "Catat & Kirim Serentak ($branchCount)"
                    else -> "Catat & Kirim (${formatNumber(grandTotalQty)} pcs)"
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Bold
            )
        }
        androidx.compose.material3.OutlinedButton(
            onClick = {
                if (canProceed) {
                    transferValidationError = null
                    onPreviewClick()
                } else {
                    transferValidationError = missingTransferHint ?: "Lengkapi SKU / Artikel dan Qty pengiriman terlebih dahulu."
                }
            },
            enabled = !isSaving && !isInsufficientStock,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(0.85f).height(50.dp).testTag("preview_surat_jalan_button")
        ) {
            Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Pratinjau", maxLines = 1)
        }
    }
}

@Composable
private fun GudangReturSection(
    stores: List<StoreOutlet>,
    selectedStoreId: String,
    selectedStore: StoreOutlet?,
    gudangHoStore: StoreOutlet,
    availableWarehouseStock: Long?,
    availableSkus: List<String>,
    dateKey: String,
    nextSjNumber: String,
    itemRows: List<StockMovementItemDraft>,
    noteText: String,
    isSaving: Boolean,
    onSelectStore: (String) -> Unit,
    onOpenDatePicker: () -> Unit,
    onUpdateItems: (List<StockMovementItemDraft>) -> Unit,
    onNoteChange: (String) -> Unit,
    onSaveDirectClick: () -> Unit,
    onPreviewClick: () -> Unit
) {
    val totalReturQty = itemRows.sumOf { it.qty }
    val availStock = availableWarehouseStock
    val isInsufficientStock = availStock != null && totalReturQty > availStock

    // 1. Toko Asal Retur (Menu Pilihan Toko Langsung)
    SingleStoreDropdownPicker(
        label = "Toko Asal (yang Mengembalikan) *",
        stores = stores,
        selectedStoreId = selectedStoreId,
        onSelectStore = onSelectStore,
        testTagPrefix = "retur_store"
    )

    // 2. Tujuan Retur (Read-only Gudang HO)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
        border = BorderStroke(
            1.dp,
            if (isInsufficientStock) MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth().testTag("retur_target_ho_box")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tujuan Pengembalian: ${gudangHoStore.name}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = if (selectedStore != null) {
                        "Dari ${selectedStore.name} (ID: ${selectedStore.id}) → ${gudangHoStore.name}"
                    } else {
                        "Pilih toko asal yang melakukan retur ke Gudang HO"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (availStock != null) {
                val stockLow = availStock <= 0L || isInsufficientStock
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (stockLow) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "Stok: ${formatNumber(availStock.coerceAtLeast(0L))}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        fontWeight = FontWeight.Bold,
                        color = if (stockLow) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }

    // 3. Date & Auto SJ
    DateAndSjStrip(
        dateKey = dateKey,
        nextSjNumber = nextSjNumber,
        sjLabel = "No. SJ Retur (Otomatis)",
        onOpenDatePicker = onOpenDatePicker
    )

    // 4. Rincian Daftar SKU / Artikel Retur
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column {
        Text(
            text = "Daftar SKU / Artikel Retur (${itemRows.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Semua varian SKU retur tercatat dalam 1 No. SJ Retur",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    itemRows.forEachIndexed { index, rowItem ->
        key(rowItem.id) {
            GudangSkuItemRowCard(
                index = index,
                totalRows = itemRows.size,
                rowItem = rowItem,
                availableSkus = availableSkus,
                canDelete = itemRows.size > 1,
                priceLabel = "Harga Satuan (Rp)",
                onDelete = { onUpdateItems(itemRows.filterIndexed { i, _ -> i != index }) },
                onUpdate = { updated ->
                    onUpdateItems(itemRows.mapIndexed { i, it -> if (i == index) updated else it })
                }
            )
        }
    }

    androidx.compose.material3.OutlinedButton(
        onClick = {
            onUpdateItems(
                prependItemRow(
                    itemRows,
                    StockMovementItemDraft(includeCategoryMetadata = false)
                )
            )
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("add_retur_row_button")
    ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("+ Tambah Varian SKU", fontWeight = FontWeight.Bold)
    }

    val totalQty = itemRows.sumOf { it.qty }
    val totalVal = itemRows.sumOf { it.subtotal }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Total Qty Retur:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${formatNumber(totalQty)} pcs",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Total Nilai Retur:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = formatRupiah(totalVal),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    OutlinedTextField(
        value = noteText,
        onValueChange = { if (it.length <= 160) onNoteChange(it) },
        label = { Text("Alasan / Catatan Retur") },
        placeholder = { Text("Opsional (alasan retur / kondisi dus)") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("retur_note_input")
    )

    var returValidationError by remember(selectedStoreId, itemRows) { mutableStateOf<String?>(null) }

    if (isInsufficientStock && totalQty > 0L && availStock != null) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("retur_warehouse_stock_info")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Info: Total retur (${formatNumber(totalQty)} pcs) melebihi saldo Gudang HO tercatat (${formatNumber(availStock.coerceAtLeast(0L))} pcs), tetap dapat disimpan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }

    val hasValidSkuRows = itemRows.isNotEmpty() && itemRows.all {
        it.cleanSku.isNotBlank() && it.cleanSize.isNotBlank() && it.qty > 0L
    }
    val canProceed = selectedStore != null && hasValidSkuRows
    val missingReturHint = when {
        selectedStore == null -> "Pilih toko asal retur terlebih dahulu."
        itemRows.any { it.cleanSku.isBlank() } -> "Isi kode SKU / Artikel pada setiap baris barang retur."
        itemRows.any { it.cleanSize.isBlank() } -> "Pilih varian Size (S–5XL) pada setiap baris barang retur."
        itemRows.any { it.qty <= 0L } -> "Isi Qty lebih dari 0 pcs pada setiap baris barang retur."
        else -> null
    }
    if (returValidationError != null) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().testTag("retur_validation_error")
        ) {
            Text(
                text = returValidationError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(10.dp)
            )
        }
    } else if (!canProceed && missingReturHint != null) {
        Text(
            text = missingReturHint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = {
                if (canProceed) {
                    returValidationError = null
                    onSaveDirectClick()
                } else {
                    returValidationError = missingReturHint ?: "Lengkapi data retur terlebih dahulu."
                }
            },
            enabled = !isSaving,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1.25f).height(48.dp).testTag("save_gudang_retur_button")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isSaving) "Menyimpan..." else "Simpan Retur (${formatNumber(totalQty)} pcs)",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        androidx.compose.material3.OutlinedButton(
            onClick = {
                if (canProceed) {
                    returValidationError = null
                    onPreviewClick()
                } else {
                    returValidationError = missingReturHint ?: "Lengkapi data retur terlebih dahulu."
                }
            },
            enabled = !isSaving,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(0.95f).height(48.dp).testTag("preview_retur_sj_button")
        ) {
            Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Pratinjau", maxLines = 1)
        }
    }
}

@Composable
private fun GudangSupplierSection(
    gudangHoStore: StoreOutlet,
    supplierName: String,
    supplierDocRef: String,
    availableSkus: List<String>,
    dateKey: String,
    nextSjNumber: String,
    itemRows: List<StockMovementItemDraft>,
    noteText: String,
    isSaving: Boolean,
    onSupplierNameChange: (String) -> Unit,
    onSupplierDocRefChange: (String) -> Unit,
    onOpenDatePicker: () -> Unit,
    onUpdateItems: (List<StockMovementItemDraft>) -> Unit,
    onNoteChange: (String) -> Unit,
    onSaveDirectClick: () -> Unit,
    onPreviewClick: () -> Unit
) {
    // 1. Tujuan Penerimaan: Gudang Pusat (HO)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("supplier_target_ho_box")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AddCircleOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tujuan Masuk: ${gudangHoStore.name}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    text = "Stok dari pabrik/supplier langsung tercatat masuk ke Gudang Pusat (HO)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // 2. Nama Supplier & No. Surat Jalan Supplier (Manual)
    OutlinedTextField(
        value = supplierName,
        onValueChange = { if (it.length <= 60) onSupplierNameChange(it) },
        label = { Text("Nama Supplier / Pabrik *") },
        placeholder = { Text("Mis. Pabrik Garment Bandung / PT Mitra") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("supplier_name_input")
    )

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "No. Surat Jalan Supplier (Opsional)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = { onSupplierDocRefChange(nextSjNumber) },
                modifier = Modifier.testTag("fill_auto_supplier_sj_button")
            ) {
                Text("Isi Otomatis")
            }
        }
        OutlinedTextField(
            value = supplierDocRef,
            onValueChange = { if (it.length <= 50) onSupplierDocRefChange(it) },
            placeholder = { Text("Manual (mis. SJ-SUP-088) atau kosongkan ($nextSjNumber)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("supplier_doc_ref_input")
        )
    }

    // 3. Tanggal Penerimaan
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenDatePicker)
            .testTag("movement_date_picker_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Tanggal: ${formatDateDisplay(dateKey)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Text("Ubah", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }

    // 4. Daftar SKU / Artikel Barang Masuk dari Supplier
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column {
        Text(
            text = "Daftar SKU / Artikel Terima Barang (${itemRows.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Seluruh varian SKU disimpan dalam 1 No. dokumen referensi penerimaan",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    itemRows.forEachIndexed { index, rowItem ->
        key(rowItem.id) {
            GudangSkuItemRowCard(
                index = index,
                totalRows = itemRows.size,
                rowItem = rowItem,
                availableSkus = availableSkus,
                canDelete = itemRows.size > 1,
                priceLabel = "Harga Satuan (Rp)",
                onDelete = { onUpdateItems(itemRows.filterIndexed { i, _ -> i != index }) },
                onUpdate = { updated ->
                    onUpdateItems(itemRows.mapIndexed { i, it -> if (i == index) updated else it })
                }
            )
        }
    }

    androidx.compose.material3.OutlinedButton(
        onClick = {
            onUpdateItems(
                prependItemRow(
                    itemRows,
                    StockMovementItemDraft(includeCategoryMetadata = false)
                )
            )
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("add_supplier_row_button")
    ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("+ Tambah Varian SKU", fontWeight = FontWeight.Bold)
    }

    val totalQty = itemRows.sumOf { it.qty }
    val totalVal = itemRows.sumOf { it.subtotal }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Total Qty Masuk:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${formatNumber(totalQty)} pcs",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Total Nilai Masuk:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = formatRupiah(totalVal),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    OutlinedTextField(
        value = noteText,
        onValueChange = { if (it.length <= 160) onNoteChange(it) },
        label = { Text("Catatan Penerimaan") },
        placeholder = { Text("Opsional (jumlah koli/kondisi barang)") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("supplier_note_input")
    )

    var supplierValidationError by remember(supplierName, supplierDocRef, itemRows) { mutableStateOf<String?>(null) }
    val hasValidSkuRows = itemRows.isNotEmpty() && itemRows.all {
        it.cleanSku.isNotBlank() && it.cleanSize.isNotBlank() && it.qty > 0L
    }
    val canProceed = supplierName.isNotBlank() && hasValidSkuRows
    val missingSupplierHint = if (!canProceed) {
        val missing = buildList {
            if (supplierName.isBlank()) add("Nama Supplier / Pabrik")
            if (itemRows.any { it.cleanSku.isBlank() }) add("SKU / Artikel tiap baris")
            if (itemRows.any { it.cleanSize.isBlank() }) add("Varian Size (S–5XL) tiap baris")
            if (itemRows.any { it.qty <= 0L }) add("Qty > 0 pcs tiap baris")
        }.joinToString(", ")
        "Lengkapi terlebih dahulu: $missing (No. SJ otomatis: $nextSjNumber bila kosong)."
    } else null

    if (supplierValidationError != null) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().testTag("supplier_validation_error")
        ) {
            Text(
                text = supplierValidationError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(10.dp)
            )
        }
    } else if (missingSupplierHint != null) {
        Text(
            text = missingSupplierHint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = {
                if (canProceed) {
                    supplierValidationError = null
                    onSaveDirectClick()
                } else {
                    supplierValidationError = missingSupplierHint ?: "Lengkapi data penerimaan supplier terlebih dahulu."
                }
            },
            enabled = !isSaving,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1.25f).height(48.dp).testTag("save_gudang_supplier_button")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isSaving) "Menyimpan..." else "Simpan (${formatNumber(totalQty)} pcs)",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        androidx.compose.material3.OutlinedButton(
            onClick = {
                if (canProceed) {
                    supplierValidationError = null
                    onPreviewClick()
                } else {
                    supplierValidationError = missingSupplierHint ?: "Lengkapi data penerimaan supplier terlebih dahulu."
                }
            },
            enabled = !isSaving,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(0.95f).height(48.dp).testTag("preview_supplier_receipt_button")
        ) {
            Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Pratinjau", maxLines = 1)
        }
    }
}

@Composable
private fun DateAndSjStrip(
    dateKey: String,
    nextSjNumber: String,
    sjLabel: String,
    onOpenDatePicker: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenDatePicker)
            .testTag("movement_date_picker_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Tanggal: ${formatDateDisplay(dateKey)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Text("Ubah", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth().testTag("movement_auto_sj_box")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Rounded.ReceiptLong,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = sjLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = nextSjNumber,
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("movement_auto_sj_text")
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "AUTO",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun GarmentSizeDropdown(
    selectedSize: String,
    onSelectSize: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Size *",
    allowClear: Boolean = false,
    testTag: String = "size_dropdown"
) {
    var expanded by remember { mutableStateOf(false) }
    val normalized = GarmentSize.normalize(selectedSize)
    Box(modifier = modifier) {
        OutlinedTextField(
            value = normalized.ifBlank { if (allowClear) "-" else "" },
            onValueChange = {},
            readOnly = true,
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            placeholder = { Text("Pilih") },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = "Pilih varian size"
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.DropdownList) {
                    expanded = true
                }
                .testTag(testTag)
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            if (allowClear) {
                DropdownMenuItem(
                    text = { Text("- (Tanpa Size)") },
                    onClick = {
                        onSelectSize("")
                        expanded = false
                    },
                    modifier = Modifier.testTag("${testTag}_none")
                )
            }
            GarmentSize.entries.forEach { sizeOption ->
                val isSelected = normalized == sizeOption.label
                DropdownMenuItem(
                    text = {
                        Text(
                            text = sizeOption.label,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        onSelectSize(sizeOption.label)
                        expanded = false
                    },
                    modifier = Modifier.testTag("${testTag}_${sizeOption.label}")
                )
            }
        }
    }
}

@Composable
private fun GudangSkuItemRowCard(
    index: Int,
    rowItem: StockMovementItemDraft,
    availableSkus: List<String>,
    canDelete: Boolean,
    priceLabel: String,
    totalRows: Int = 1,
    onDelete: () -> Unit,
    onUpdate: (StockMovementItemDraft) -> Unit
) {
    val isNewTopRow = index == 0 && totalRows > 1 &&
        rowItem.sku.isEmpty() && rowItem.size.isEmpty() && rowItem.qtyText.isEmpty() && rowItem.priceText.isEmpty()
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isNewTopRow) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = BorderStroke(
            width = if (isNewTopRow) 1.5.dp else 1.dp,
            color = if (isNewTopRow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Item SKU #${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isNewTopRow) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "Baru · #1",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_row_$index")
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus baris SKU",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                OutlinedTextField(
                    value = rowItem.sku,
                    onValueChange = { raw ->
                        onUpdate(rowItem.copy(sku = raw.take(80), includeCategoryMetadata = false))
                    },
                    label = { Text("SKU / Artikel *") },
                    placeholder = { Text("Mis. KAO-001") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("row_${index}_sku_input")
                )
                GarmentSizeDropdown(
                    selectedSize = rowItem.size,
                    onSelectSize = { selectedSize ->
                        onUpdate(rowItem.copy(size = selectedSize, includeCategoryMetadata = false))
                    },
                    label = "Size *",
                    allowClear = false,
                    modifier = Modifier.width(114.dp),
                    testTag = "row_${index}_size_dropdown"
                )
            }

            if (availableSkus.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableSkus.take(10).forEach { existingSku ->
                        FilterChip(
                            selected = rowItem.cleanSku.equals(existingSku, ignoreCase = true),
                            onClick = {
                                onUpdate(rowItem.copy(sku = existingSku, includeCategoryMetadata = false))
                            },
                            label = { Text(existingSku, maxLines = 1) }
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = rowItem.qtyText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { c -> c.isDigit() }.take(7)
                        onUpdate(rowItem.copy(qtyText = filtered, includeCategoryMetadata = false))
                    },
                    label = { Text("Qty (pcs) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("row_${index}_qty_input")
                )
                OutlinedTextField(
                    value = rowItem.priceText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { c -> c.isDigit() }.take(12)
                        onUpdate(rowItem.copy(priceText = filtered, includeCategoryMetadata = false))
                    },
                    label = { Text(priceLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("row_${index}_price_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Subtotal Baris:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatRupiah(rowItem.subtotal),
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ItemRowCard(
    index: Int,
    rowItem: StockMovementItemDraft,
    canDelete: Boolean,
    priceLabel: String,
    totalRows: Int = 1,
    showBucketPicker: Boolean = true,
    onDelete: () -> Unit,
    onUpdate: (StockMovementItemDraft) -> Unit
) {
    val isNewTopRow = index == 0 && totalRows > 1 && rowItem.qtyText.isEmpty() && rowItem.priceText.isEmpty()
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isNewTopRow) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = BorderStroke(
            width = if (isNewTopRow) 1.5.dp else 1.dp,
            color = if (isNewTopRow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Barang #${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isNewTopRow) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "Baru · #1",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_row_$index")
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus baris",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Kategori Barang *", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProductCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = rowItem.category == cat,
                            onClick = { onUpdate(rowItem.copy(category = cat, bucket = cat.defaultStockBucket)) },
                            label = { Text(cat.label, maxLines = 1) },
                            modifier = Modifier.testTag("row_${index}_cat_${cat.name}")
                        )
                    }
                }
            }

            if (showBucketPicker) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Jenis Barang *", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StockBucket.entries.forEach { bkt ->
                            FilterChip(
                                selected = rowItem.bucket == bkt,
                                onClick = { onUpdate(rowItem.copy(bucket = bkt)) },
                                label = { Text(bkt.label, maxLines = 1) },
                                modifier = Modifier.testTag("row_${index}_bkt_${bkt.name}")
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = rowItem.qtyText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { c -> c.isDigit() }.take(7)
                        onUpdate(rowItem.copy(qtyText = filtered))
                    },
                    label = { Text("Qty (pcs) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("row_${index}_qty_input")
                )
                OutlinedTextField(
                    value = rowItem.priceText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { c -> c.isDigit() }.take(12)
                        onUpdate(rowItem.copy(priceText = filtered))
                    },
                    label = { Text(priceLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1.3f).testTag("row_${index}_price_input")
                )
            }

            if (rowItem.subtotal > 0L) {
                Text(
                    text = "Subtotal: ${formatRupiah(rowItem.subtotal)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun SuratJalanPreviewDialog(
    sjNumber: String,
    sjNumbers: List<String> = listOf(sjNumber),
    dateKey: String,
    sourceStore: StoreOutlet?,
    destStore: StoreOutlet?,
    destStores: List<StoreOutlet> = listOfNotNull(destStore),
    items: List<StockMovementItemDraft>,
    note: String,
    isSaving: Boolean,
    isGudangMode: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmSave: () -> Unit
) {
    val effectiveDestinations = if (destStores.isNotEmpty()) destStores else listOfNotNull(destStore)
    val isMultiBranch = effectiveDestinations.size > 1
    val totalQty = items.sumOf { it.qty }
    val totalValue = items.sumOf { it.subtotal }
    val grandQtyAll = totalQty * effectiveDestinations.size.coerceAtLeast(1).toLong()
    val grandValAll = totalValue * effectiveDestinations.size.coerceAtLeast(1).toLong()
    val sjRangeText = when {
        sjNumbers.isEmpty() -> sjNumber
        sjNumbers.size == 1 -> sjNumbers.first()
        else -> "${sjNumbers.first()} s.d. ${sjNumbers.last()}"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    when {
                        isMultiBranch -> "Pratinjau Mutasi Serentak (${effectiveDestinations.size} Cabang)"
                        isGudangMode -> "Pratinjau Surat Jalan Pengiriman"
                        else -> "Pratinjau Surat Jalan Mutasi"
                    }
                )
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
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isMultiBranch) "Rentang No. SJ: $sjRangeText" else "No. SJ: $sjRangeText",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold
                        )
                        Text("Tanggal: ${formatDateDisplay(dateKey)}", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = "${if (isGudangMode) "Gudang Asal" else "Pengirim"}: ${sourceStore?.name.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (isMultiBranch) {
                            Text(
                                text = "Cabang Tujuan (${effectiveDestinations.size} toko):",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            effectiveDestinations.forEachIndexed { idx, store ->
                                val storeSj = sjNumbers.getOrNull(idx).orEmpty()
                                Text(
                                    text = "• ${store.name} (${store.resolvedChannel.displayName})${if (storeSj.isNotBlank()) " · $storeSj" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Text(
                                text = "Toko Tujuan: ${effectiveDestinations.firstOrNull()?.name.orEmpty()}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Text(
                    text = if (isMultiBranch) "Rincian Barang per Cabang (${items.size} item):" else if (isGudangMode) "Rincian Barang Pengiriman (${items.size} item):" else "Rincian Barang Mutasi (${items.size} item):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )

                PreviewItemsTable(items = items, hideCategory = isGudangMode)

                PreviewGrandTotalStrip(totalQty = totalQty, totalValue = totalValue)

                if (note.isNotBlank()) {
                    Text("Catatan Tambahan: $note", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                if (isGudangMode) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isMultiBranch) {
                                "Notifikasi konfirmasi kiriman otomatis dikirim serentak ke seluruh SPG dari ${effectiveDestinations.size} cabang tujuan."
                            } else {
                                "Notifikasi konfirmasi kiriman otomatis dikirim ke SPG ${effectiveDestinations.firstOrNull()?.name.orEmpty()} saat disimpan."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                val shareCtx = LocalContext.current
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = {
                            com.example.ui.printSuratJalan(
                                context = shareCtx,
                                title = if (isGudangMode) "Surat Jalan Pengiriman" else "Surat Jalan Mutasi",
                                sjNumber = sjNumber,
                                dateKey = dateKey,
                                sourceLabel = sourceStore?.name.orEmpty(),
                                destLabel = destStore?.name.orEmpty(),
                                items = items,
                                note = note,
                                leftSignatureLabel = if (isGudangMode) "Pengirim / Gudang HO" else "Pengirim / Gudang",
                                rightSignatureLabel = "Penerima / Toko",
                                hideCategory = isGudangMode
                            )
                        },
                        modifier = Modifier.testTag("print_preview_sj_button")
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = "Cetak Surat Jalan", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cetak SJ")
                    }
                    TextButton(
                        onClick = {
                            val text = buildSuratJalanShareText(
                                title = if (isGudangMode) "Surat Jalan Pengiriman" else "Surat Jalan Mutasi",
                                sjNumber = sjNumber,
                                dateKey = dateKey,
                                sourceLabel = sourceStore?.name.orEmpty(),
                                destLabel = destStore?.name.orEmpty(),
                                items = items,
                                note = note,
                                hideCategory = isGudangMode
                            )
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Surat Jalan $sjNumber")
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            shareCtx.startActivity(Intent.createChooser(intent, "Bagikan Surat Jalan"))
                        },
                        modifier = Modifier.testTag("share_preview_sj_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan SJ")
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                PreviewSignatureRow(
                    leftLabel = if (isGudangMode) "Pengirim / Gudang HO" else "Pengirim / Gudang",
                    rightLabel = "Penerima / Toko"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmSave,
                enabled = !isSaving,
                modifier = Modifier.testTag("confirm_save_sj_button")
            ) {
                Text(if (isSaving) "Menyimpan..." else "Konfirmasi & Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("edit_sj_button")) {
                Text("Kembali / Edit")
            }
        }
    )
}

@Composable
private fun SuratJalanReturPreviewDialog(
    sjNumber: String,
    dateKey: String,
    sourceStore: StoreOutlet,
    gudangHoStore: StoreOutlet,
    returnTypeLabel: String? = null,
    hideCategory: Boolean = false,
    items: List<StockMovementItemDraft>,
    note: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirmSave: () -> Unit
) {
    val totalQty = items.sumOf { it.qty }
    val totalValue = items.sumOf { it.subtotal }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text("Pratinjau Surat Jalan Retur")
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
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("No. SJ Retur: $sjNumber", style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily), fontWeight = FontWeight.Bold)
                        Text("Tanggal: ${formatDateDisplay(dateKey)}", style = MaterialTheme.typography.bodySmall)
                        if (!hideCategory && !returnTypeLabel.isNullOrBlank()) {
                            Text("Jenis Retur: $returnTypeLabel", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = "Asal Toko: ${sourceStore.name} (ID: ${sourceStore.id})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Tujuan: ${gudangHoStore.name} (ID: ${gudangHoStore.id})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text(
                    text = "Rincian Barang Retur (${items.size} item):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )

                PreviewItemsTable(items = items, hideCategory = hideCategory)

                PreviewGrandTotalStrip(totalQty = totalQty, totalValue = totalValue)

                if (note.isNotBlank()) {
                    Text("Alasan Retur: $note", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Dokumen retur akan berstatus Menunggu Persetujuan SPV / Owner setelah disimpan.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                val returCtx = LocalContext.current
                val extraHdr = if (!hideCategory && !returnTypeLabel.isNullOrBlank()) "Jenis Retur: $returnTypeLabel" else ""
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = {
                            com.example.ui.printSuratJalan(
                                context = returCtx,
                                title = "Surat Jalan Retur ke HO",
                                sjNumber = sjNumber,
                                dateKey = dateKey,
                                sourceLabel = sourceStore.name,
                                destLabel = gudangHoStore.name,
                                items = items,
                                note = note,
                                extraHeaderLine = extraHdr,
                                leftSignatureLabel = "Pengirim / Toko",
                                rightSignatureLabel = "Penerima / Gudang HO",
                                hideCategory = hideCategory
                            )
                        },
                        modifier = Modifier.testTag("print_preview_retur_sj_button")
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = "Cetak Surat Jalan Retur", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cetak SJ")
                    }
                    TextButton(
                        onClick = {
                            val text = buildSuratJalanShareText(
                                title = "Surat Jalan Retur ke HO",
                                sjNumber = sjNumber,
                                dateKey = dateKey,
                                sourceLabel = sourceStore.name,
                                destLabel = gudangHoStore.name,
                                items = items,
                                note = note,
                                extraHeaderLine = extraHdr,
                                hideCategory = hideCategory
                            )
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Surat Jalan Retur $sjNumber")
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            returCtx.startActivity(Intent.createChooser(intent, "Bagikan Surat Jalan Retur"))
                        },
                        modifier = Modifier.testTag("share_preview_retur_sj_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan SJ")
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                PreviewSignatureRow(leftLabel = "Pengirim / Toko", rightLabel = "Penerima / Gudang HO")
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmSave,
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_save_retur_sj_button")
            ) {
                Text(if (isSaving) "Menyimpan..." else "Konfirmasi & Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("edit_retur_sj_button")) {
                Text("Kembali / Edit")
            }
        }
    )
}

@Composable
private fun SupplierReceiptPreviewDialog(
    sjNumber: String,
    dateKey: String,
    supplierName: String,
    supplierDocRef: String,
    gudangHoStore: StoreOutlet,
    items: List<StockMovementItemDraft>,
    note: String,
    isSaving: Boolean,
    hideCategory: Boolean = true,
    onDismiss: () -> Unit,
    onConfirmSave: () -> Unit
) {
    val totalQty = items.sumOf { it.qty }
    val totalValue = items.sumOf { it.subtotal }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                Text("Pratinjau Terima dari Supplier")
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
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("No. Bukti: $sjNumber", style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily), fontWeight = FontWeight.Bold)
                        Text("Tanggal: ${formatDateDisplay(dateKey)}", style = MaterialTheme.typography.bodySmall)
                        if (supplierDocRef.isNotBlank()) {
                            Text("Ref. SJ Pabrik: $supplierDocRef", style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = "Supplier / Pabrik: $supplierName",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Masuk ke: ${gudangHoStore.name} (ID: ${gudangHoStore.id})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text(
                    text = "Daftar Barang Masuk (${items.size} item):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )

                PreviewItemsTable(items = items, hideCategory = hideCategory)

                PreviewGrandTotalStrip(totalQty = totalQty, totalValue = totalValue)

                if (note.isNotBlank()) {
                    Text("Catatan: $note", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                val shareCtx = LocalContext.current
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = {
                            com.example.ui.printSuratJalan(
                                context = shareCtx,
                                title = "Bukti Terima dari Supplier",
                                sjNumber = sjNumber,
                                dateKey = dateKey,
                                sourceLabel = supplierName,
                                destLabel = gudangHoStore.name,
                                items = items,
                                note = note,
                                extraHeaderLine = if (supplierDocRef.isNotBlank()) "Ref. SJ Pabrik: $supplierDocRef" else "",
                                leftSignatureLabel = "Supplier / Ekspedisi",
                                rightSignatureLabel = "Penerima / Gudang HO",
                                hideCategory = hideCategory
                            )
                        },
                        modifier = Modifier.testTag("print_preview_supplier_sj_button")
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = "Cetak Bukti Terima Supplier", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cetak SJ")
                    }
                    TextButton(
                        onClick = {
                            val text = buildSuratJalanShareText(
                                title = "Bukti Terima dari Supplier",
                                sjNumber = sjNumber,
                                dateKey = dateKey,
                                sourceLabel = supplierName,
                                destLabel = gudangHoStore.name,
                                items = items,
                                note = note,
                                extraHeaderLine = if (supplierDocRef.isNotBlank()) "Ref. SJ Pabrik: $supplierDocRef" else "",
                                hideCategory = hideCategory
                            )
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Bukti Terima Supplier $sjNumber")
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            shareCtx.startActivity(Intent.createChooser(intent, "Bagikan Bukti Terima"))
                        },
                        modifier = Modifier.testTag("share_preview_supplier_sj_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan SJ")
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                PreviewSignatureRow(leftLabel = "Supplier / Ekspedisi", rightLabel = "Penerima / Gudang HO")
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmSave,
                enabled = !isSaving,
                modifier = Modifier.testTag("confirm_save_supplier_button")
            ) {
                Text(if (isSaving) "Menyimpan..." else "Konfirmasi & Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("edit_supplier_button")) {
                Text("Kembali / Edit")
            }
        }
    )
}

@Composable
private fun PreviewItemsTable(
    items: List<StockMovementItemDraft>,
    hideCategory: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEachIndexed { index, item ->
                val sizeSuffix = item.cleanSize.takeIf { it.isNotBlank() }?.let { " · Size $it" }.orEmpty()
                val itemTitle = when {
                    item.cleanSku.isNotBlank() -> "${index + 1}. ${item.cleanSku}$sizeSuffix"
                    hideCategory || !item.includeCategoryMetadata -> "${index + 1}. Item #${index + 1}$sizeSuffix"
                    else -> "${index + 1}. ${item.category.label} · ${item.bucket.shortLabel}$sizeSuffix"
                }
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = itemTitle,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Text("${formatNumber(item.qty)} pcs", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily), fontWeight = FontWeight.Bold)
                    }
                    if (item.unitPrice > 0L || item.subtotal > 0L) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("@ ${formatRupiah(item.unitPrice)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Subtotal: ${formatRupiah(item.subtotal)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (index < items.size - 1) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewGrandTotalStrip(totalQty: Long, totalValue: Long) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Grand Total Qty:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text("${formatNumber(totalQty)} pcs", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily), fontWeight = FontWeight.Bold)
            }
            if (totalValue > 0L) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Grand Total Nilai:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text(formatRupiah(totalValue), style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun PreviewSignatureRow(leftLabel: String, rightLabel: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(leftLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(36.dp))
            Text("( ........................ )", style = MaterialTheme.typography.labelSmall)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(rightLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(36.dp))
            Text("( ........................ )", style = MaterialTheme.typography.labelSmall)
        }
    }
}
