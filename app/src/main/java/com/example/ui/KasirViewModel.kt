package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccessRole
import com.example.data.BulkStoreDraft
import com.example.data.ChannelFilter
import com.example.data.DailySaleEntry
import com.example.data.DailySaleItemDraft
import com.example.data.DiscountScheme
import com.example.data.EntryStatus
import com.example.data.FirestoreSyncState
import com.example.data.FirestoreSyncStatus
import com.example.data.KasirRepository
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
import com.example.data.WorkspaceRole
import com.example.data.WorkspaceSession
import com.example.data.activeDiscountSchemes
import com.example.data.computeStoreStockSnapshot
import com.example.data.computeWarehouseStockSnapshot
import com.example.data.defaultDiscountSchemes
import com.example.data.formatNumber
import com.example.data.formatRupiah
import com.example.data.isWarehouseEntityId
import com.example.data.isWarehouseMovement
import com.example.data.monthFullName
import com.example.data.parseDateKeyParts
import com.example.data.parseLongInput
import com.example.data.resolveDiscountSchemes
import com.example.data.splitSjAndNote
import com.example.data.todayDateKey
import com.example.data.warehouseStockDelta
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class KasirTab {
    SPG_HOME, GUDANG_HOME, DASHBOARD, DAILY, SHEET, ANALYTICS
}

@OptIn(ExperimentalCoroutinesApi::class)
class KasirViewModel(
    private val repository: KasirRepository,
    val currentUserId: String,
    val userDisplayName: String = "",
    val userEmail: String = ""
) : ViewModel() {

    private val _workspaceState = MutableStateFlow<UiState<WorkspaceSession>>(UiState.Loading)
    val workspaceState: StateFlow<UiState<WorkspaceSession>> = _workspaceState.asStateFlow()

    private val _previewSpgMode = MutableStateFlow(false)
    val previewSpgMode: StateFlow<Boolean> = _previewSpgMode.asStateFlow()

    private val _previewGudangMode = MutableStateFlow(false)
    val previewGudangMode: StateFlow<Boolean> = _previewGudangMode.asStateFlow()

    private val _selectedTab = MutableStateFlow(KasirTab.DASHBOARD)
    val selectedTab: StateFlow<KasirTab> = _selectedTab.asStateFlow()

    private val _channelFilter = MutableStateFlow(ChannelFilter.ALL)
    val channelFilter: StateFlow<ChannelFilter> = _channelFilter.asStateFlow()

    private val _selectedYear = MutableStateFlow(DEFAULT_DASHBOARD_YEAR)
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    private val _sheetChannel = MutableStateFlow(SalesChannel.RAMAYANA)
    val sheetChannel: StateFlow<SalesChannel> = _sheetChannel.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _dailySelectedChannel = MutableStateFlow(SalesChannel.RAMAYANA)
    val dailySelectedChannel: StateFlow<SalesChannel> = _dailySelectedChannel.asStateFlow()

    private val _pendingDailyStore = MutableStateFlow<StoreOutlet?>(null)
    val pendingDailyStore: StateFlow<StoreOutlet?> = _pendingDailyStore.asStateFlow()

    private val _retryEpoch = MutableStateFlow(0)
    private val sessionFlow = _workspaceState.map { (it as? UiState.Success)?.data }
    private val activeSessionFlow = combine(sessionFlow, _retryEpoch) { session, _ -> session }

    val profileState: StateFlow<UiState<UserProfile?>> = activeSessionFlow
        .flatMapLatest { session ->
            if (session == null || session.role == WorkspaceRole.UNAUTHORIZED || session.workspaceOwnerUid.isBlank()) {
                flowOf(UiState.Loading)
            } else {
                repository.observeProfile(session.workspaceOwnerUid)
                    .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
                    .catch { error -> emitFirestoreError("profil", error) }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val syncState: StateFlow<FirestoreSyncState> = activeSessionFlow
        .flatMapLatest { session ->
            if (session == null || session.role == WorkspaceRole.UNAUTHORIZED || session.workspaceOwnerUid.isBlank()) {
                flowOf(FirestoreSyncState(FirestoreSyncStatus.LOADING, "Menunggu sesi workspace Firestore..."))
            } else {
                repository.observeSyncStatus(
                    workspaceOwnerUid = session.workspaceOwnerUid,
                    assignedStoreIds = session.assignedStoreIds,
                    isGudang = (session.role == WorkspaceRole.GUDANG)
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = FirestoreSyncState()
        )

    val storesState: StateFlow<UiState<List<StoreOutlet>>> = activeSessionFlow
        .flatMapLatest { session ->
            if (session == null || session.role == WorkspaceRole.UNAUTHORIZED || session.workspaceOwnerUid.isBlank()) {
                flowOf(UiState.Loading)
            } else {
                repository.observeStores(session.workspaceOwnerUid, session.assignedStoreIds)
                    .map<List<StoreOutlet>, UiState<List<StoreOutlet>>> { UiState.Success(it) }
                    .catch { error -> emitFirestoreError("daftar toko", error) }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val stockMovementsState: StateFlow<UiState<List<StockMovement>>> = activeSessionFlow
        .flatMapLatest { session ->
            if (session == null || session.role == WorkspaceRole.UNAUTHORIZED || session.workspaceOwnerUid.isBlank()) {
                flowOf(UiState.Loading)
            } else {
                repository.observeStockMovements(
                    workspaceOwnerUid = session.workspaceOwnerUid,
                    assignedStoreIds = session.assignedStoreIds,
                    includeAllForGudang = (session.role == WorkspaceRole.GUDANG)
                )
                    .map<List<StockMovement>, UiState<List<StockMovement>>> { UiState.Success(it) }
                    .catch { error -> emitFirestoreError("riwayat stok", error) }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val dailyState: StateFlow<UiState<List<DailySaleEntry>>> = activeSessionFlow
        .flatMapLatest { session ->
            if (session == null || session.role == WorkspaceRole.UNAUTHORIZED || session.workspaceOwnerUid.isBlank()) {
                flowOf(UiState.Loading)
            } else if (session.role == WorkspaceRole.GUDANG) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeDailySales(session.workspaceOwnerUid, session.assignedStoreIds)
                    .map<List<DailySaleEntry>, UiState<List<DailySaleEntry>>> { UiState.Success(it) }
                    .catch { error -> emitFirestoreError("penjualan harian", error) }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val discountSchemesState: StateFlow<UiState<List<DiscountScheme>>> = activeSessionFlow
        .flatMapLatest { session ->
            if (session == null || session.role == WorkspaceRole.UNAUTHORIZED || session.workspaceOwnerUid.isBlank()) {
                flowOf(UiState.Loading)
            } else {
                repository.observeDiscountSchemes(session.workspaceOwnerUid)
                    .map<List<DiscountScheme>, UiState<List<DiscountScheme>>> { UiState.Success(it) }
                    .catch { error -> emitFirestoreError("skema diskon", error) }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val allDiscountSchemes: StateFlow<List<DiscountScheme>> = combine(discountSchemesState, activeSessionFlow) { state, session ->
        val remote = (state as? UiState.Success)?.data.orEmpty()
        resolveDiscountSchemes(remote, session?.workspaceOwnerUid.orEmpty())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = defaultDiscountSchemes()
    )

    val activeDiscountSchemesFlow: StateFlow<List<DiscountScheme>> = combine(allDiscountSchemes, activeSessionFlow) { all, session ->
        activeDiscountSchemes(all, session?.workspaceOwnerUid.orEmpty())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = defaultDiscountSchemes()
    )

    init {
        refreshWorkspace()
    }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<UiState<T>>.emitFirestoreError(
        label: String,
        error: Throwable
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $label", rootError)
        emit(UiState.Error(rootError.message ?: "Gagal memuat $label."))
    }

    fun refreshWorkspace() {
        _workspaceState.value = UiState.Loading
        viewModelScope.launch {
            val result = repository.resolveWorkspace()
            result.fold(
                onSuccess = { session ->
                    if (session.role == WorkspaceRole.OWNER) {
                        _selectedTab.value = when {
                            _previewGudangMode.value -> KasirTab.GUDANG_HOME
                            _previewSpgMode.value -> KasirTab.SPG_HOME
                            else -> KasirTab.DASHBOARD
                        }
                    } else if (session.role == WorkspaceRole.SPV) {
                        _previewSpgMode.value = false
                        _previewGudangMode.value = false
                        _selectedTab.value = KasirTab.DASHBOARD
                    } else if (session.role == WorkspaceRole.SPG) {
                        _previewSpgMode.value = false
                        _previewGudangMode.value = false
                        _selectedTab.value = KasirTab.SPG_HOME
                    } else if (session.role == WorkspaceRole.GUDANG) {
                        _previewSpgMode.value = false
                        _previewGudangMode.value = false
                        _selectedTab.value = KasirTab.GUDANG_HOME
                    }
                    _workspaceState.value = UiState.Success(session)
                },
                onFailure = { error ->
                    _workspaceState.value = UiState.Error(error.localizedMessage ?: "Gagal memeriksa akses cloud.")
                }
            )
        }
    }

    fun refreshDataKeepTab() {
        val currentTab = _selectedTab.value
        _retryEpoch.value += 1
        viewModelScope.launch {
            val result = repository.resolveWorkspace()
            result.fold(
                onSuccess = { session ->
                    _workspaceState.value = UiState.Success(session)
                    _selectedTab.value = currentTab
                    _message.value = "Koneksi real-time Firebase Firestore disegarkan."
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal menyegarkan data Firestore."
                }
            )
        }
    }

    private fun currentSession(): WorkspaceSession? =
        (_workspaceState.value as? UiState.Success)?.data

    private fun requireWorkspaceUid(): String? {
        val session = currentSession()
        if (session == null || session.role == WorkspaceRole.UNAUTHORIZED || session.workspaceOwnerUid.isBlank()) {
            _message.value = "Akses workspace cloud belum tersedia."
            return null
        }
        return session.workspaceOwnerUid
    }

    private fun requireOwnerUid(): String? {
        val session = currentSession()
        if (session == null || session.role != WorkspaceRole.OWNER || session.workspaceOwnerUid.isBlank()) {
            _message.value = "Tindakan ini hanya tersedia untuk Owner."
            return null
        }
        return session.workspaceOwnerUid
    }

    private fun isEffectiveSpg(): Boolean {
        val session = currentSession()
        return session?.role == WorkspaceRole.SPG || _previewSpgMode.value
    }

    private fun requireStoreAllowed(storeId: String): Boolean {
        val session = currentSession()
        if (session?.isStoreLocked == true && !session.canAccessStore(storeId)) {
            val allowedLabel = session.assignedStoreIds.joinToString(", ")
            _message.value = "Akun ini hanya diizinkan mengakses toko: $allowedLabel."
            return false
        }
        return true
    }

    private fun isSpgLockedPeriodValid(dateKey: String): Boolean {
        val currentMonth = parseDateKeyParts(todayDateKey()).second
        val (year, month) = parseDateKeyParts(dateKey)
        return year == SPG_LOCKED_YEAR && month == currentMonth
    }

    fun togglePreviewSpgMode(enabled: Boolean) {
        if (currentSession()?.role != WorkspaceRole.OWNER) return
        if (enabled) _previewGudangMode.value = false
        _previewSpgMode.value = enabled
        _selectedTab.value = if (enabled) KasirTab.SPG_HOME else KasirTab.DASHBOARD
    }

    fun togglePreviewGudangMode(enabled: Boolean) {
        if (currentSession()?.role != WorkspaceRole.OWNER) return
        if (enabled) _previewSpgMode.value = false
        _previewGudangMode.value = enabled
        _selectedTab.value = if (enabled) KasirTab.GUDANG_HOME else KasirTab.DASHBOARD
    }

    fun selectTab(tab: KasirTab) {
        val session = currentSession()
        if (session?.role == WorkspaceRole.GUDANG || _previewGudangMode.value) {
            _selectedTab.value = KasirTab.GUDANG_HOME
            return
        }
        if (session?.role == WorkspaceRole.SPV) {
            _selectedTab.value = if (tab == KasirTab.DASHBOARD || tab == KasirTab.SPG_HOME || tab == KasirTab.DAILY) {
                tab
            } else {
                KasirTab.DASHBOARD
            }
            return
        }
        val effectiveOwner = !isEffectiveSpg()
        _selectedTab.value = if (!effectiveOwner && tab != KasirTab.SPG_HOME && tab != KasirTab.DAILY) {
            KasirTab.SPG_HOME
        } else {
            tab
        }
    }

    fun selectChannelFilter(filter: ChannelFilter) {
        _channelFilter.value = filter
    }

    fun selectYear(year: Int) {
        _selectedYear.value = year.coerceIn(MIN_DASHBOARD_YEAR, MAX_DASHBOARD_YEAR)
    }

    fun selectSheetChannel(channel: SalesChannel) {
        _sheetChannel.value = channel
    }

    fun clearMessage() {
        _message.value = null
    }

    fun openDailyForChannel(channel: SalesChannel) {
        _dailySelectedChannel.value = channel
        _selectedTab.value = KasirTab.DAILY
    }

    fun openDailyForStore(store: StoreOutlet) {
        _dailySelectedChannel.value = store.resolvedChannel
        _pendingDailyStore.value = store
        _selectedTab.value = KasirTab.DAILY
    }

    fun consumePendingDailyStore() {
        _pendingDailyStore.value = null
    }

    fun addSpgEmail(
        email: String,
        assignedStoreIds: List<String> = emptyList(),
        accessRole: AccessRole = AccessRole.SPG
    ) {
        val ownerUid = requireOwnerUid() ?: return
        val cleanStoreIds = assignedStoreIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.addSpgEmail(ownerUid, email, cleanStoreIds, accessRole, userDisplayName)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val scopeLabel = when {
                        cleanStoreIds.isEmpty() -> " (semua toko)"
                        cleanStoreIds.size == 1 -> " (khusus toko ${cleanStoreIds.first()})"
                        else -> " (${cleanStoreIds.size} toko: ${cleanStoreIds.joinToString(", ")})"
                    }
                    _message.value = "Akses ${accessRole.shortLabel} ${email.trim().lowercase()} disimpan$scopeLabel."
                },
                onFailure = { error -> _message.value = error.localizedMessage ?: "Gagal menyimpan akses akun." }
            )
        }
    }

    fun removeSpgEmail(email: String) {
        val ownerUid = requireOwnerUid() ?: return
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.removeSpgEmail(ownerUid, email)
            _isSaving.value = false
            result.fold(
                onSuccess = { _message.value = "Akses SPG ${email.trim().lowercase()} dihapus." },
                onFailure = { error -> _message.value = error.localizedMessage ?: "Gagal menghapus email SPG." }
            )
        }
    }

    fun purgeAllData(onComplete: () -> Unit = {}) {
        val ownerUid = requireOwnerUid() ?: return
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.purgeAllData(ownerUid)
            _isSaving.value = false
            result.fold(
                onSuccess = { count ->
                    _message.value = if (count > 0) {
                        "Pembersihan selesai: $count dokumen dihapus dari Firebase."
                    } else {
                        "Database Firebase sudah kosong (0 dokumen)."
                    }
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal menghapus data di Firebase."
                }
            )
        }
    }

    fun saveStore(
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
        customStoreId: String = "",
        onComplete: () -> Unit = {}
    ) {
        val ownerUid = requireOwnerUid() ?: return
        if (name.trim().isEmpty()) {
            _message.value = "Nama toko wajib diisi."
            return
        }
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.saveStore(
                workspaceOwnerUid = ownerUid,
                existingId = existingId,
                channel = channel,
                name = name,
                spgName = spgName,
                city = city,
                initialStockRegular = initialStockRegular,
                initialStockNew = initialStockNew,
                targetRevenue = targetRevenue,
                targetQty = targetQty,
                active = active,
                customStoreId = customStoreId
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _message.value = if (existingId.isNullOrBlank()) {
                        val idSuffix = if (customStoreId.trim().isNotEmpty()) " (ID: ${customStoreId.trim()})" else ""
                        "Cabang ${name.trim()}$idSuffix ditambahkan ke ${channel.displayName}."
                    } else {
                        "Data cabang, target & stok awal diperbarui."
                    }
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal menyimpan data toko."
                }
            )
        }
    }

    fun saveStoresBulk(
        channel: SalesChannel,
        rawLines: String,
        defaultInitialRegular: Long,
        defaultInitialNew: Long,
        defaultTargetRevenue: Long,
        onComplete: () -> Unit = {}
    ) {
        val ownerUid = requireOwnerUid() ?: return
        val drafts = com.example.data.parseBulkStoreImportLines(rawLines, channel)
        if (drafts.isEmpty()) {
            _message.value = "Tempel minimal 1 nama cabang."
            return
        }
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.saveStoresBulk(
                workspaceOwnerUid = ownerUid,
                channel = channel,
                drafts = drafts,
                defaultInitialRegular = defaultInitialRegular,
                defaultInitialNew = defaultInitialNew,
                defaultTargetRevenue = defaultTargetRevenue
            )
            _isSaving.value = false
            result.fold(
                onSuccess = { count ->
                    val uniqueGroups = drafts.mapNotNull { it.channel }.distinct()
                    val groupLabel = if (uniqueGroups.size == 1) uniqueGroups.first().displayName else "RAMAYANA & MATAHARI"
                    _message.value = "$count cabang $groupLabel berhasil ditambahkan."
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal menambahkan cabang."
                }
            )
        }
    }

    fun saveStockMovement(
        store: StoreOutlet,
        type: MovementType,
        stockBucket: StockBucket,
        dateKey: String,
        qty: Long,
        counterpartStore: StoreOutlet?,
        autoPairTransfer: Boolean,
        note: String,
        onComplete: () -> Unit = {}
    ) {
        val workspaceUid = requireWorkspaceUid() ?: return
        val session = currentSession()
        val isReturnType = type.isReturnType
        val allowGudangReturnStore = session?.role == WorkspaceRole.GUDANG && isReturnType
        if (!allowGudangReturnStore && !requireStoreAllowed(store.id)) return
        val canPairCounterpart = counterpartStore == null || session?.canAccessStore(counterpartStore.id) != false
        val effectiveAutoPair = if (session?.isStoreLocked == true && !canPairCounterpart) false else autoPairTransfer
        if (isEffectiveSpg()) {
            if (type == MovementType.RETURN_OLD || type == MovementType.RETURN_NEW) {
                _message.value = "Gunakan opsi Retur ke Gudang (HO) untuk mengajukan retur dari mode SPG/SPV."
                return
            }
            if (!isSpgLockedPeriodValid(dateKey)) {
                val currentMonth = parseDateKeyParts(todayDateKey()).second
                _message.value = "Mode SPG hanya dapat menginput periode ${monthFullName(currentMonth)} $SPG_LOCKED_YEAR."
                return
            }
        }
        if (qty <= 0L) {
            _message.value = "Masukkan jumlah (qty) lebih dari 0."
            return
        }
        val reducesWarehouseStock = type == MovementType.TRANSFER_OUT && isWarehouseEntityId(store.id, store.name)
        if (reducesWarehouseStock) {
            val initialStock = (profileState.value as? UiState.Success)?.data?.gudangInitialStock ?: 0L
            val movements = (stockMovementsState.value as? UiState.Success)?.data.orEmpty()
            val available = computeWarehouseStockSnapshot(initialStock, movements).currentStock
            if (qty > available) {
                _message.value = "Stok gudang tidak mencukupi! Tersedia ${formatNumber(available.coerceAtLeast(0L))} pcs, diminta ${formatNumber(qty)} pcs."
                return
            }
        }
        val createPendingForDestination = session?.role == WorkspaceRole.GUDANG ||
            (session?.role == WorkspaceRole.OWNER && !_previewSpgMode.value)
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.saveStockMovement(
                workspaceOwnerUid = workspaceUid,
                store = store,
                type = type,
                stockBucket = stockBucket,
                dateKey = dateKey,
                qty = qty,
                counterpartStore = counterpartStore,
                autoPairTransfer = effectiveAutoPair,
                note = note,
                createPendingForDestination = createPendingForDestination
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val sj = splitSjAndNote(note).first
                    val sjTag = if (sj.isNotBlank()) "[$sj] " else ""
                    val isPendingTransfer = createPendingForDestination &&
                        type == MovementType.TRANSFER_OUT &&
                        effectiveAutoPair &&
                        counterpartStore != null &&
                        !isWarehouseEntityId(counterpartStore.id, counterpartStore.name)
                    val isPendingBranchInbound = createPendingForDestination &&
                        !isWarehouseEntityId(store.id, store.name) &&
                        counterpartStore?.id != "SUPPLIER" &&
                        (type == MovementType.IN_NEW || type == MovementType.IN_REGULAR || type == MovementType.TRANSFER_IN)
                    val isPendingReturn = isReturnType
                    val deltaMsg = when {
                        isPendingReturn ->
                            "${sjTag}Retur $qty pcs dari ${store.name} ke Gudang HO tersimpan (Menunggu persetujuan SPV)."
                        isPendingTransfer && counterpartStore != null ->
                            "${sjTag}Kiriman $qty pcs ke ${counterpartStore.name} tersimpan (Status: PENDING konfirmasi SPG)."
                        isPendingBranchInbound ->
                            "${sjTag}${type.label} $qty pcs tersimpan (Status: PENDING konfirmasi SPG)."
                        type == MovementType.TRANSFER_OUT && effectiveAutoPair && counterpartStore != null ->
                            "${sjTag}Mutasi $qty pcs dari ${store.name} ke ${counterpartStore.name} tersimpan!"
                        type == MovementType.TRANSFER_IN && effectiveAutoPair && counterpartStore != null ->
                            "${sjTag}Mutasi masuk $qty pcs dari ${counterpartStore.name} ke ${store.name} tersimpan!"
                        else ->
                            "${sjTag}${type.label} $qty pcs tersimpan!"
                    }
                    _message.value = deltaMsg
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal menyimpan pergerakan stok."
                }
            )
        }
    }

    fun saveStockMovementsBatch(
        store: StoreOutlet,
        type: MovementType,
        dateKey: String,
        items: List<StockMovementItemDraft>,
        counterpartStore: StoreOutlet?,
        autoPairTransfer: Boolean,
        note: String,
        onComplete: () -> Unit = {}
    ) {
        val workspaceUid = requireWorkspaceUid() ?: return
        val session = currentSession()
        val isReturnType = type.isReturnType
        val allowGudangReturnStore = session?.role == WorkspaceRole.GUDANG && isReturnType
        if (!allowGudangReturnStore && !requireStoreAllowed(store.id)) return
        val canPairCounterpart = counterpartStore == null || session?.canAccessStore(counterpartStore.id) != false
        val effectiveAutoPair = if (session?.isStoreLocked == true && !canPairCounterpart) false else autoPairTransfer
        if (isEffectiveSpg() && !isSpgLockedPeriodValid(dateKey)) {
            val currentMonth = parseDateKeyParts(todayDateKey()).second
            _message.value = "Mode SPG hanya dapat menginput periode ${monthFullName(currentMonth)} $SPG_LOCKED_YEAR."
            return
        }
        if (items.isEmpty() || items.any { it.qty <= 0L }) {
            _message.value = "Pastikan setiap baris barang memiliki qty minimal 1 pcs."
            return
        }
        val reducesWarehouseStock = type == MovementType.TRANSFER_OUT && isWarehouseEntityId(store.id, store.name)
        if (reducesWarehouseStock) {
            val initialStock = (profileState.value as? UiState.Success)?.data?.gudangInitialStock ?: 0L
            val movements = (stockMovementsState.value as? UiState.Success)?.data.orEmpty()
            val available = computeWarehouseStockSnapshot(initialStock, movements).currentStock
            val requested = items.sumOf { it.qty }
            if (requested > available) {
                _message.value = "Stok gudang tidak mencukupi! Tersedia ${formatNumber(available.coerceAtLeast(0L))} pcs, akan dikirim ${formatNumber(requested)} pcs."
                return
            }
        }
        val createPendingForDestination = session?.role == WorkspaceRole.GUDANG ||
            (session?.role == WorkspaceRole.OWNER && !_previewSpgMode.value)
        val omitCategoryMetadata = session?.role == WorkspaceRole.GUDANG ||
            _previewGudangMode.value ||
            items.all { !it.includeCategoryMetadata }
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.saveStockMovementsBatch(
                workspaceOwnerUid = workspaceUid,
                store = store,
                type = type,
                dateKey = dateKey,
                items = items,
                counterpartStore = counterpartStore,
                autoPairTransfer = effectiveAutoPair,
                note = note,
                createPendingForDestination = createPendingForDestination,
                omitCategoryMetadata = omitCategoryMetadata
            )
            _isSaving.value = false
            result.onSuccess {
                val sj = splitSjAndNote(note).first
                val sjTag = if (sj.isNotBlank()) "[$sj] " else ""
                val totalQty = items.sumOf { it.qty }
                val isPendingTransfer = createPendingForDestination &&
                    type == MovementType.TRANSFER_OUT &&
                    effectiveAutoPair &&
                    counterpartStore != null &&
                    !isWarehouseEntityId(counterpartStore.id, counterpartStore.name)
                val opLabel = when {
                    type == MovementType.TRANSFER_OUT -> "Pengiriman Barang ke ${counterpartStore?.name ?: store.name}"
                    type.isReturnType -> "Retur dari ${store.name} ke Gudang HO"
                    type == MovementType.IN_NEW || type == MovementType.IN_REGULAR -> "Penerimaan dari ${counterpartStore?.name ?: "Supplier"}"
                    else -> "Transaksi Surat Jalan"
                }
                val isPendingReturn = type.isReturnType
                val pendingSuffix = when {
                    isPendingTransfer -> " · Notifikasi konfirmasi telah dikirim ke SPG ${counterpartStore?.name.orEmpty()}."
                    isPendingReturn -> " · Menunggu persetujuan SPV."
                    else -> "."
                }
                _message.value = "${sjTag}$opLabel: ${items.size} item ($totalQty pcs) berhasil disimpan$pendingSuffix"
                onComplete()
            }.onFailure { err ->
                _message.value = err.localizedMessage ?: "Gagal menyimpan transaksi."
            }
        }
    }

    fun saveStockMovementsToMultipleStores(
        originStore: StoreOutlet,
        destinationStores: List<StoreOutlet>,
        type: MovementType,
        dateKey: String,
        items: List<StockMovementItemDraft>,
        autoPairTransfer: Boolean,
        extraNote: String,
        onComplete: () -> Unit = {}
    ) {
        val workspaceUid = requireWorkspaceUid() ?: return
        val session = currentSession()
        if (!requireStoreAllowed(originStore.id)) return
        val uniqueDestinations = destinationStores
            .filter { it.id.isNotBlank() && it.id != originStore.id }
            .distinctBy { it.id }
        if (uniqueDestinations.isEmpty()) {
            _message.value = "Pilih minimal 1 cabang tujuan."
            return
        }
        val validItems = items.filter { it.qty > 0L }
        if (validItems.isEmpty()) {
            _message.value = "Pastikan setiap baris barang memiliki qty minimal 1 pcs."
            return
        }
        val perStoreQty = validItems.sumOf { it.qty }
        val totalRequestedQty = perStoreQty * uniqueDestinations.size.toLong()
        val movements = (stockMovementsState.value as? UiState.Success)?.data.orEmpty()
        val reducesWarehouseStock = type == MovementType.TRANSFER_OUT && isWarehouseEntityId(originStore.id, originStore.name)
        if (reducesWarehouseStock) {
            val initialStock = (profileState.value as? UiState.Success)?.data?.gudangInitialStock ?: 0L
            val available = computeWarehouseStockSnapshot(initialStock, movements).currentStock
            if (totalRequestedQty > available) {
                _message.value = "Stok gudang tidak mencukupi! Tersedia ${formatNumber(available.coerceAtLeast(0L))} pcs, dibutuhkan ${formatNumber(totalRequestedQty)} pcs (${formatNumber(perStoreQty)} pcs × ${uniqueDestinations.size} cabang)."
                return
            }
        }
        val isGudangDispatch = isWarehouseEntityId(originStore.id, originStore.name)
        val sjNumbers = com.example.data.generateSequentialSjNumbers(
            type = type,
            dateKey = dateKey,
            existingMovements = movements,
            count = uniqueDestinations.size,
            isGudangPengiriman = isGudangDispatch
        )
        val createPendingForDestination = session?.role == WorkspaceRole.GUDANG ||
            (session?.role == WorkspaceRole.OWNER && !_previewSpgMode.value)
        val canPairAll = uniqueDestinations.all { session?.canAccessStore(it.id) != false }
        val effectiveAutoPair = if (session?.isStoreLocked == true && !canPairAll) false else autoPairTransfer
        val omitCategoryMetadata = session?.role == WorkspaceRole.GUDANG ||
            _previewGudangMode.value ||
            validItems.all { !it.includeCategoryMetadata }

        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.saveStockMovementsToMultipleStores(
                workspaceOwnerUid = workspaceUid,
                originStore = originStore,
                destinationStores = uniqueDestinations,
                type = type,
                dateKey = dateKey,
                items = validItems,
                sjNumbersPerStore = sjNumbers,
                autoPairTransfer = effectiveAutoPair,
                extraNote = extraNote,
                createPendingForDestination = createPendingForDestination,
                omitCategoryMetadata = omitCategoryMetadata
            )
            _isSaving.value = false
            result.onSuccess { branchCount ->
                val sjRange = if (sjNumbers.size == 1) {
                    "[${sjNumbers.first()}]"
                } else {
                    "[${sjNumbers.first()} s.d. ${sjNumbers.last()}]"
                }
                val pendingSuffix = if (createPendingForDestination && effectiveAutoPair && isGudangDispatch) {
                    " · Notifikasi konfirmasi dikirim ke seluruh SPG cabang."
                } else {
                    "."
                }
                _message.value = "$sjRange Mutasi serentak ke $branchCount cabang berhasil dicatat (${formatNumber(totalRequestedQty)} pcs total)$pendingSuffix"
                onComplete()
            }.onFailure { err ->
                _message.value = err.localizedMessage ?: "Gagal mencatat mutasi serentak ke cabang."
            }
        }
    }

    fun confirmOrRejectShipmentReceipt(
        movement: StockMovement,
        targetStatus: MovementStatus,
        quantityReceived: Long,
        confirmationNote: String,
        onComplete: () -> Unit = {}
    ) {
        val workspaceUid = requireWorkspaceUid() ?: return
        val session = currentSession()
        if (session?.role == WorkspaceRole.GUDANG) {
            _message.value = "Konfirmasi penerimaan barang cabang dilakukan oleh SPG toko terkait."
            return
        }
        if (!requireStoreAllowed(movement.storeId)) return
        if (!movement.isPendingReceipt) {
            _message.value = "Kiriman ini sudah tidak berstatus PENDING."
            return
        }
        val cleanNote = confirmationNote.trim()
        if (targetStatus == MovementStatus.DISPUTED) {
            if (quantityReceived < 1L) {
                _message.value = "Masukkan jumlah diterima yang valid (minimal 1 pcs)."
                return
            }
            if (quantityReceived == movement.resolvedSentQty) {
                _message.value = "Jika jumlah diterima sama (${formatNumber(movement.resolvedSentQty)} pcs), gunakan tombol Terima Sesuai."
                return
            }
            if (cleanNote.length < 3) {
                _message.value = "Isi catatan alasan selisih minimal 3 karakter."
                return
            }
        } else if (targetStatus == MovementStatus.REJECTED) {
            if (cleanNote.length < 3) {
                _message.value = "Isi alasan penolakan minimal 3 karakter."
                return
            }
        }

        val stores = (storesState.value as? UiState.Success)?.data.orEmpty()
        val entries = (dailyState.value as? UiState.Success)?.data.orEmpty()
        val movements = (stockMovementsState.value as? UiState.Success)?.data.orEmpty()
        val branchStore = stores.firstOrNull { it.id == movement.storeId }
        val prevBranchStock = if (branchStore != null) {
            computeStoreStockSnapshot(branchStore, entries, movements).remainingTotal
        } else {
            0L
        }

        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.confirmOrRejectShipmentReceipt(
                workspaceOwnerUid = workspaceUid,
                movementId = movement.id,
                targetStatus = targetStatus,
                quantityReceived = quantityReceived,
                previousBranchStock = prevBranchStock,
                confirmationNote = cleanNote
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val sjTag = movement.resolvedReferenceNo.takeIf { it.isNotBlank() }?.let { "[$it] " }.orEmpty()
                    _message.value = when (targetStatus) {
                        MovementStatus.CONFIRMED ->
                            "${sjTag}Penerimaan ${formatNumber(movement.resolvedSentQty)} pcs di ${movement.storeName} dikonfirmasi. Stok cabang bertambah."
                        MovementStatus.DISPUTED ->
                            "${sjTag}Penerimaan selisih ${formatNumber(quantityReceived)}/${formatNumber(movement.resolvedSentQty)} pcs dicatat & stok disesuaikan."
                        MovementStatus.REJECTED ->
                            "${sjTag}Kiriman ke ${movement.storeName} ditolak. Admin/Gudang akan menerima notifikasi."
                        MovementStatus.PENDING -> ""
                    }
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal memproses konfirmasi penerimaan barang."
                }
            )
        }
    }

    fun approveOrRejectReturn(
        movement: StockMovement,
        approve: Boolean,
        approvalNote: String,
        onComplete: () -> Unit = {}
    ) {
        val workspaceUid = requireWorkspaceUid() ?: return
        val session = currentSession()
        if (session?.role == WorkspaceRole.GUDANG) {
            _message.value = "Persetujuan retur dilakukan oleh SPV atau Owner."
            return
        }
        if (!movement.isPendingReturnApproval) {
            _message.value = "Dokumen retur ini sudah tidak berstatus menunggu persetujuan SPV."
            return
        }
        val cleanNote = approvalNote.trim()
        if (!approve && cleanNote.length < 3) {
            _message.value = "Isi alasan penolakan retur minimal 3 karakter."
            return
        }
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.approveOrRejectReturn(
                workspaceOwnerUid = workspaceUid,
                movementId = movement.id,
                approve = approve,
                approvalNote = cleanNote
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val sjTag = movement.resolvedReferenceNo.takeIf { it.isNotBlank() }?.let { "[$it] " }.orEmpty()
                    _message.value = if (approve) {
                        "${sjTag}Retur ${formatNumber(movement.resolvedSentQty)} pcs dari ${movement.storeName} disetujui SPV."
                    } else {
                        "${sjTag}Retur dari ${movement.storeName} ditolak SPV."
                    }
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal memproses persetujuan retur."
                }
            )
        }
    }

    fun updateStockMovement(
        movementId: String,
        dateKey: String,
        qty: Long,
        unitPrice: Long,
        note: String,
        stockBucket: StockBucket? = null,
        productCategory: ProductCategory? = null,
        onComplete: () -> Unit = {}
    ) = updateStockMovementWithSku(
        movementId = movementId,
        dateKey = dateKey,
        sku = null,
        qty = qty,
        unitPrice = unitPrice,
        note = note,
        stockBucket = stockBucket,
        productCategory = productCategory,
        onComplete = onComplete
    )

    fun updateStockMovementWithSku(
        movementId: String,
        dateKey: String,
        sku: String?,
        size: String? = null,
        qty: Long,
        unitPrice: Long,
        note: String,
        stockBucket: StockBucket? = null,
        productCategory: ProductCategory? = null,
        onComplete: () -> Unit = {}
    ) {
        val workspaceUid = requireWorkspaceUid() ?: return
        val session = currentSession()
        val movements = (stockMovementsState.value as? UiState.Success)?.data.orEmpty()
        val existing = movements.firstOrNull { it.id == movementId }

        if (session?.role != WorkspaceRole.OWNER) {
            if (session?.canEditSavedReturns != true) {
                _message.value = "Hanya SPV, Gudang, atau Owner yang dapat mengedit data retur yang sudah tersimpan."
                return
            }
            if (existing == null || !existing.resolvedType.isReturnType) {
                _message.value = "Akun SPV/Gudang hanya diizinkan mengedit transaksi retur yang sudah tersimpan."
                return
            }
            if (session.isStoreLocked && !session.canAccessStore(existing.storeId)) {
                val allowedLabel = session.assignedStoreIds.joinToString(", ")
                _message.value = "Akun ini hanya diizinkan mengakses toko: $allowedLabel."
                return
            }
        }
        if (qty <= 0L) {
            _message.value = "Jumlah (qty) harus minimal 1 pcs."
            return
        }
        val existingReducesWarehouse = existing != null &&
            existing.resolvedStatus != MovementStatus.REJECTED &&
            ((existing.resolvedType == MovementType.TRANSFER_OUT && isWarehouseMovement(existing)) ||
                existing.resolvedType.isReturnType)
        if (existing != null && existingReducesWarehouse && qty > existing.qty) {
            val initialStock = (profileState.value as? UiState.Success)?.data?.gudangInitialStock ?: 0L
            val currentAvailable = computeWarehouseStockSnapshot(initialStock, movements).currentStock
            val availableWithoutExisting = currentAvailable - warehouseStockDelta(existing)
            if (qty > availableWithoutExisting) {
                _message.value = "Jumlah baru melebihi stok gudang tersedia (${formatNumber(availableWithoutExisting.coerceAtLeast(0L))} pcs)."
                return
            }
        }
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.updateStockMovement(
                workspaceOwnerUid = workspaceUid,
                movementId = movementId,
                dateKey = dateKey,
                qty = qty,
                unitPrice = unitPrice,
                note = note,
                stockBucket = stockBucket,
                productCategory = productCategory,
                sku = sku,
                size = size
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _message.value = if (existing?.resolvedType?.isReturnType == true) {
                        "Data retur diperbarui & stok dihitung ulang."
                    } else {
                        "Transaksi diperbarui & stok gudang dihitung ulang."
                    }
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal memperbarui catatan stok."
                }
            )
        }
    }

    fun saveDiscountScheme(
        existingId: String?,
        label: String,
        firstPct: Int,
        secondPct: Int,
        description: String,
        active: Boolean,
        sortOrder: Int,
        onComplete: () -> Unit = {}
    ) {
        val workspaceUid = requireWorkspaceUid() ?: return
        if (currentSession()?.canConfigureDiscounts != true) {
            _message.value = "Hanya Supervisor (SPV) atau Owner yang dapat mengatur skema diskon."
            return
        }
        if (firstPct !in 0..100 || secondPct !in 0..100) {
            _message.value = "Persentase diskon harus berada di antara 0% hingga 100%."
            return
        }
        val effectiveLabel = label.trim().ifBlank { com.example.data.formatDiscountLabel(firstPct, secondPct) }
        if (effectiveLabel.isBlank()) {
            _message.value = "Nama/label skema diskon wajib diisi."
            return
        }
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.saveDiscountScheme(
                workspaceOwnerUid = workspaceUid,
                existingId = existingId,
                label = effectiveLabel,
                firstPct = firstPct,
                secondPct = secondPct,
                description = description,
                active = active,
                sortOrder = sortOrder
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _message.value = "Skema diskon \"$effectiveLabel\" disimpan & langsung disinkronkan ke kasir."
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal menyimpan skema diskon."
                }
            )
        }
    }

    fun toggleDiscountSchemeActive(scheme: DiscountScheme, active: Boolean) {
        val workspaceUid = requireWorkspaceUid() ?: return
        if (currentSession()?.canConfigureDiscounts != true) {
            _message.value = "Hanya Supervisor (SPV) atau Owner yang dapat mengatur skema diskon."
            return
        }
        val currentActiveCount = allDiscountSchemes.value.count { it.active }
        if (!active && scheme.active && currentActiveCount <= 1) {
            _message.value = "Minimal harus ada 1 skema diskon aktif untuk transaksi SPG."
            return
        }
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.toggleDiscountSchemeActive(workspaceUid, scheme, active)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val stateLabel = if (active) "diaktifkan" else "dinonaktifkan"
                    _message.value = "Skema \"${scheme.label}\" $stateLabel."
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal mengubah status skema diskon."
                }
            )
        }
    }

    fun deleteDiscountScheme(scheme: DiscountScheme) {
        val workspaceUid = requireWorkspaceUid() ?: return
        if (currentSession()?.canConfigureDiscounts != true) {
            _message.value = "Hanya Supervisor (SPV) atau Owner yang dapat menghapus skema diskon."
            return
        }
        val remainingActive = allDiscountSchemes.value.count { it.id != scheme.id && it.active }
        if (remainingActive <= 0) {
            _message.value = "Minimal harus menyisakan 1 skema diskon aktif."
            return
        }
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.deleteDiscountScheme(workspaceUid, scheme.id)
            _isSaving.value = false
            result.fold(
                onSuccess = { _message.value = "Skema diskon \"${scheme.label}\" dihapus." },
                onFailure = { error -> _message.value = error.localizedMessage ?: "Gagal menghapus skema diskon." }
            )
        }
    }

    fun resetDiscountSchemesToDefaults(onComplete: () -> Unit = {}) {
        val workspaceUid = requireWorkspaceUid() ?: return
        if (currentSession()?.canConfigureDiscounts != true) {
            _message.value = "Hanya Supervisor (SPV) atau Owner yang dapat mereset skema diskon."
            return
        }
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.resetDiscountSchemesToDefaults(workspaceUid)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _message.value = "Skema diskon dikembalikan ke 7 aturan standar."
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal mereset skema diskon."
                }
            )
        }
    }

    fun deleteStockMovement(movementId: String) {
        val ownerUid = requireOwnerUid() ?: return
        viewModelScope.launch {
            val result = repository.deleteStockMovement(ownerUid, movementId)
            result.fold(
                onSuccess = { _message.value = "Catatan pergerakan stok dihapus & saldo dihitung ulang." },
                onFailure = { error -> _message.value = error.localizedMessage ?: "Gagal menghapus catatan stok." }
            )
        }
    }

    fun deleteStore(storeId: String) {
        val ownerUid = requireOwnerUid() ?: return
        viewModelScope.launch {
            val result = repository.deleteStore(ownerUid, storeId)
            result.fold(
                onSuccess = { _message.value = "Toko dihapus dari daftar." },
                onFailure = { error -> _message.value = error.localizedMessage ?: "Gagal menghapus toko." }
            )
        }
    }

    fun saveDailyEntry(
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
        onComplete: () -> Unit = {}
    ) {
        val workspaceUid = requireWorkspaceUid() ?: return
        if (currentSession()?.role == WorkspaceRole.GUDANG) {
            _message.value = "Akun Gudang tidak memiliki akses input penjualan harian."
            return
        }
        if (!requireStoreAllowed(storeId)) return
        if (!existingId.isNullOrBlank() && currentSession()?.role != WorkspaceRole.OWNER) {
            _message.value = "Hanya Owner yang dapat mengubah laporan yang sudah masuk."
            return
        }
        if (isEffectiveSpg() && !isSpgLockedPeriodValid(dateKey)) {
            val currentMonth = parseDateKeyParts(todayDateKey()).second
            _message.value = "Mode SPG hanya dapat menginput periode ${monthFullName(currentMonth)} $SPG_LOCKED_YEAR."
            return
        }
        if (qty <= 0L && revenue <= 0L && unitPrice <= 0L) {
            _message.value = "Masukkan Qty dan Harga lebih dari 0."
            return
        }
        val gross = if (unitPrice > 0L && qty > 0L) qty * unitPrice else revenue + discountAmount
        if (discountAmount > gross && gross > 0L) {
            _message.value = "Diskon tidak boleh melebihi total harga sebelum diskon."
            return
        }
        val netRevenue = if (unitPrice > 0L && qty > 0L) (gross - discountAmount).coerceAtLeast(0L) else revenue
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.saveDailyEntry(
                workspaceOwnerUid = workspaceUid,
                existingId = existingId,
                channel = channel,
                storeId = storeId,
                storeName = storeName,
                spgName = spgName,
                dateKey = dateKey,
                qty = qty,
                unitPrice = unitPrice,
                discountLabel = discountLabel,
                discountAmount = discountAmount,
                productCategory = productCategory,
                stockBucket = stockBucket,
                revenue = netRevenue,
                status = status,
                note = note
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val targetLabel = storeName.ifBlank { channel.displayName }
                    _message.value = if (existingId.isNullOrBlank()) {
                        "Tersimpan di cloud! Stok ${stockBucket.shortLabel} $targetLabel berkurang $qty pcs."
                    } else {
                        "Penjualan harian & sisa stok diperbarui."
                    }
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal menyimpan penjualan harian."
                }
            )
        }
    }

    fun saveDailyEntriesBatch(
        channel: SalesChannel,
        storeId: String,
        storeName: String,
        spgName: String,
        dateKey: String,
        items: List<DailySaleItemDraft>,
        status: EntryStatus,
        onComplete: () -> Unit = {}
    ) {
        val workspaceUid = requireWorkspaceUid() ?: return
        if (currentSession()?.role == WorkspaceRole.GUDANG) {
            _message.value = "Akun Gudang tidak memiliki akses input penjualan harian."
            return
        }
        if (!requireStoreAllowed(storeId)) return
        if (isEffectiveSpg() && !isSpgLockedPeriodValid(dateKey)) {
            val currentMonth = parseDateKeyParts(todayDateKey()).second
            _message.value = "Mode SPG hanya dapat menginput periode ${monthFullName(currentMonth)} $SPG_LOCKED_YEAR."
            return
        }
        if (items.isEmpty()) {
            _message.value = "Keranjang masih kosong. Tambahkan minimal 1 item."
            return
        }
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.saveDailyEntriesBatch(
                workspaceOwnerUid = workspaceUid,
                channel = channel,
                storeId = storeId,
                storeName = storeName,
                spgName = spgName,
                dateKey = dateKey,
                items = items,
                status = status
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val totalQty = items.sumOf { it.qty }
                    val totalRev = items.sumOf { it.netTotal }
                    _message.value = "${items.size} item (${formatNumber(totalQty)} pcs, ${formatRupiah(totalRev)}) berhasil disimpan ke cloud!"
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal menyimpan penjualan keranjang."
                }
            )
        }
    }

    fun deleteDailyEntry(entryId: String) {
        val ownerUid = requireOwnerUid() ?: return
        viewModelScope.launch {
            val result = repository.deleteDailyEntry(ownerUid, entryId)
            result.fold(
                onSuccess = { _message.value = "Entri harian dihapus." },
                onFailure = { error -> _message.value = error.localizedMessage ?: "Gagal menghapus entri." }
            )
        }
    }

    fun updateStoreSettings(
        storeName: String,
        dailyTarget: Long,
        ramayanaNote: String,
        matahariNote: String,
        gudangInitialStock: Long? = null,
        onComplete: () -> Unit = {}
    ) {
        val ownerUid = requireOwnerUid() ?: return
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.updateStoreSettings(
                workspaceOwnerUid = ownerUid,
                storeName = storeName,
                dailyTarget = dailyTarget,
                ramayanaNote = ramayanaNote,
                matahariNote = matahariNote,
                gudangInitialStock = gudangInitialStock,
                ownerDisplayName = userDisplayName
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _message.value = "Pengaturan & stok awal tersimpan di cloud."
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal menyimpan pengaturan."
                }
            )
        }
    }

    fun updateGudangInitialStock(
        initialStock: Long,
        onComplete: () -> Unit = {}
    ) {
        val ownerUid = requireOwnerUid() ?: return
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.updateGudangInitialStock(
                workspaceOwnerUid = ownerUid,
                initialStock = initialStock,
                ownerDisplayName = userDisplayName
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _message.value = "Stok Awal Gudang diperbarui ke ${formatNumber(initialStock.coerceAtLeast(0L))} pcs."
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal memperbarui stok awal gudang."
                }
            )
        }
    }

    fun saveGudangStokAwal(
        existingId: String?,
        dateKey: String,
        sku: String,
        size: String = "",
        productCategory: ProductCategory,
        stockBucket: StockBucket,
        qty: Long,
        note: String,
        onComplete: () -> Unit = {}
    ) {
        val workspaceUid = requireWorkspaceUid() ?: return
        val session = currentSession()
        if (session?.role != WorkspaceRole.OWNER && session?.role != WorkspaceRole.GUDANG) {
            _message.value = "Hanya Admin/Owner atau Gudang yang dapat mengatur Stok Awal Gudang."
            return
        }
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dateKey)) {
            _message.value = "Format tanggal cutoff harus YYYY-MM-DD."
            return
        }
        if (qty < 0L) {
            _message.value = "Stok awal gudang tidak boleh bernilai negatif."
            return
        }
        _isSaving.value = true
        viewModelScope.launch {
            val result = repository.saveGudangStokAwal(
                workspaceOwnerUid = workspaceUid,
                existingId = existingId,
                dateKey = dateKey,
                sku = sku,
                productCategory = productCategory,
                stockBucket = stockBucket,
                qty = qty,
                note = note,
                size = size
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val cleanSku = sku.trim()
                    val cleanSize = com.example.data.GarmentSize.normalize(size)
                    val skuLabel = listOfNotNull(
                        cleanSku.takeIf { it.isNotEmpty() },
                        cleanSize.takeIf { it.isNotEmpty() }?.let { "Size $it" }
                    ).joinToString(" · ")
                    val skuPart = if (skuLabel.isNotEmpty()) " ($skuLabel)" else ""
                    _message.value = if (existingId.isNullOrBlank()) {
                        "Stok Awal Gudang$skuPart sebesar ${formatNumber(qty)} pcs tersimpan."
                    } else {
                        "Stok Awal Gudang$skuPart diperbarui ke ${formatNumber(qty)} pcs."
                    }
                    onComplete()
                },
                onFailure = { error ->
                    _message.value = error.localizedMessage ?: "Gagal menyimpan Stok Awal Gudang."
                }
            )
        }
    }

    companion object {
        const val MIN_DASHBOARD_YEAR = 2004
        const val MAX_DASHBOARD_YEAR = 2030
        const val DEFAULT_DASHBOARD_YEAR = 2026
        val DASHBOARD_YEARS: List<Int> = (MIN_DASHBOARD_YEAR..MAX_DASHBOARD_YEAR).toList()
        private const val TAG = "KasirVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
