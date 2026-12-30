package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AccessDeniedScreen
import com.example.auth.AuthScreen
import com.example.auth.signOutUser
import com.example.data.APP_OWNER_EMAIL
import com.example.data.KasirRepository
import com.example.data.UiState
import com.example.data.WorkspaceRole
import com.example.data.WorkspaceSession
import com.example.ui.KasirTab
import com.example.ui.KasirViewModel
import com.example.ui.components.StoreSettingsSheet
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.DailySalesScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GudangHomeScreen
import com.example.ui.screens.SheetScreen
import com.example.ui.screens.SpgHomeScreen
import com.example.ui.theme.KasirKuTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            var themeMode by remember { mutableStateOf(ThemePreferences.load(context)) }
            val updateTheme: (ThemeMode) -> Unit = { mode ->
                themeMode = mode
                ThemePreferences.save(context, mode)
            }
            KasirKuTheme(darkTheme = themeMode == ThemeMode.DARK) {
                AppContent(
                    themeMode = themeMode,
                    onSelectThemeMode = updateTheme
                )
            }
        }
    }
}

private data class NavItem(
    val tab: KasirTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val ownerNavItems = listOf(
    NavItem(KasirTab.DASHBOARD, R.string.tab_home, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    NavItem(KasirTab.SHEET, R.string.tab_sheet, Icons.Rounded.TableChart, Icons.Outlined.TableChart, "nav_sheet"),
    NavItem(KasirTab.ANALYTICS, R.string.tab_analytics, Icons.Rounded.Assessment, Icons.Outlined.Assessment, "nav_analytics")
)

private val spgNavItems = listOf(
    NavItem(KasirTab.SPG_HOME, R.string.tab_spg_home, Icons.Rounded.Storefront, Icons.Outlined.Storefront, "nav_spg_home"),
    NavItem(KasirTab.DAILY, R.string.tab_daily, Icons.Rounded.EditCalendar, Icons.Outlined.EditCalendar, "nav_daily")
)

private val spvNavItems = listOf(
    NavItem(KasirTab.DASHBOARD, R.string.tab_home, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    NavItem(KasirTab.SPG_HOME, R.string.tab_spg_home, Icons.Rounded.Storefront, Icons.Outlined.Storefront, "nav_spg_home"),
    NavItem(KasirTab.DAILY, R.string.tab_daily, Icons.Rounded.EditCalendar, Icons.Outlined.EditCalendar, "nav_daily")
)

private val gudangNavItems = listOf(
    NavItem(KasirTab.GUDANG_HOME, R.string.tab_gudang_home, Icons.Rounded.LocalShipping, Icons.Outlined.LocalShipping, "nav_gudang_home")
)

@Composable
fun AppContent(
    themeMode: ThemeMode = ThemeMode.DARK,
    onSelectThemeMode: (ThemeMode) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            val vm: KasirViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                        KasirViewModel(
                            repository = KasirRepository(db),
                            currentUserId = user.uid,
                            userDisplayName = user.displayName.orEmpty(),
                            userEmail = user.email.orEmpty()
                        )
                    }
                }
            )
            KasirWorkspaceGate(
                viewModel = vm,
                userEmail = user.email.orEmpty(),
                themeMode = themeMode,
                onSelectThemeMode = onSelectThemeMode,
                onSignOut = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = { currentUser = null }
                    )
                }
            )
        }
    }
}

@Composable
private fun KasirWorkspaceGate(
    viewModel: KasirViewModel,
    userEmail: String,
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSignOut: () -> Unit
) {
    val workspaceState by viewModel.workspaceState.collectAsStateWithLifecycle()

    when (val state = workspaceState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Menghubungkan ke Firebase Firestore...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        is UiState.Error -> {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Gagal terhubung ke cloud",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = viewModel::refreshWorkspace) {
                        Text("Coba Lagi")
                    }
                }
            }
        }
        is UiState.Success -> {
            val session = state.data
            if (session.role == WorkspaceRole.UNAUTHORIZED) {
                AccessDeniedScreen(
                    email = userEmail,
                    reason = session.reason,
                    onRetry = viewModel::refreshWorkspace,
                    onSignOut = onSignOut
                )
            } else {
                KasirMainShell(
                    viewModel = viewModel,
                    session = session,
                    themeMode = themeMode,
                    onSelectThemeMode = onSelectThemeMode,
                    onSignOut = onSignOut
                )
            }
        }
    }
}

@Composable
private fun KasirMainShell(
    viewModel: KasirViewModel,
    session: WorkspaceSession,
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSignOut: () -> Unit
) {
    val onToggleTheme = remember(themeMode, onSelectThemeMode) {
        { onSelectThemeMode(if (themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK) }
    }
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val channelFilter by viewModel.channelFilter.collectAsStateWithLifecycle()
    val selectedYear by viewModel.selectedYear.collectAsStateWithLifecycle()
    val sheetChannel by viewModel.sheetChannel.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val storesState by viewModel.storesState.collectAsStateWithLifecycle()
    val stockMovementsState by viewModel.stockMovementsState.collectAsStateWithLifecycle()
    val dailyState by viewModel.dailyState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val dailySelectedChannel by viewModel.dailySelectedChannel.collectAsStateWithLifecycle()
    val pendingDailyStore by viewModel.pendingDailyStore.collectAsStateWithLifecycle()
    val previewSpgMode by viewModel.previewSpgMode.collectAsStateWithLifecycle()
    val previewGudangMode by viewModel.previewGudangMode.collectAsStateWithLifecycle()
    val allDiscountSchemes by viewModel.allDiscountSchemes.collectAsStateWithLifecycle()
    val activeDiscountSchemes by viewModel.activeDiscountSchemesFlow.collectAsStateWithLifecycle()

    val isRealOwner = session.role == WorkspaceRole.OWNER
    val isGudang = session.role == WorkspaceRole.GUDANG
    val isSpv = session.role == WorkspaceRole.SPV
    val showGudangScreen = isGudang || (isRealOwner && previewGudangMode)
    val effectiveIsOwner = isRealOwner && !previewSpgMode && !previewGudangMode
    val canEditSavedReturns = session.canEditSavedReturns && !previewSpgMode
    val canConfigureDiscounts = session.canConfigureDiscounts && !previewSpgMode && !previewGudangMode
    val canApproveReturns = session.canApproveReturns && !previewSpgMode && !previewGudangMode
    val activeNavItems = when {
        showGudangScreen -> gudangNavItems
        effectiveIsOwner -> ownerNavItems
        isSpv && !previewSpgMode -> spvNavItems
        else -> spgNavItems
    }
    val homeTab = when {
        showGudangScreen -> KasirTab.GUDANG_HOME
        effectiveIsOwner || (isSpv && !previewSpgMode) -> KasirTab.DASHBOARD
        else -> KasirTab.SPG_HOME
    }

    val profile = (profileState as? UiState.Success)?.data
    val storeName = profile?.storeName ?: KasirRepository.DEFAULT_STORE_NAME
    val dailyTarget = profile?.dailyTarget ?: 0L
    val gudangInitialStock = profile?.gudangInitialStock ?: 0L
    val ramayanaNote = profile?.ramayanaNote.orEmpty()
    val matahariNote = profile?.matahariNote.orEmpty()
    val spgEmails = profile?.spgEmails.orEmpty()
    val spgStoreIdsMap = profile?.spgStoreIdsMap.orEmpty()
    val spgRoleIdsMap = profile?.spgRoleIdsMap.orEmpty()
    val allStoresList = (storesState as? UiState.Success)?.data.orEmpty()
    val ownerEmail = profile?.ownerEmail?.ifBlank { APP_OWNER_EMAIL } ?: APP_OWNER_EMAIL

    var showSettingsSheet by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    BackHandler(enabled = selectedTab != homeTab) {
        viewModel.selectTab(homeTab)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        activeNavItems.forEach { item ->
                            val isSelected = selectedTab == item.tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        activeNavItems.forEach { item ->
                            val isSelected = selectedTab == item.tab
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when {
                        showGudangScreen -> GudangHomeScreen(
                            profileState = profileState,
                            storesState = storesState,
                            stockMovementsState = stockMovementsState,
                            isSaving = isSaving,
                            assignedStoreIds = session.assignedStoreIds,
                            isRealOwner = isRealOwner,
                            canEditSavedReturns = canEditSavedReturns || isRealOwner,
                            previewGudangMode = previewGudangMode,
                            onExitPreviewGudang = { viewModel.togglePreviewGudangMode(false) },
                            onUpdateGudangInitialStock = viewModel::updateGudangInitialStock,
                            onSaveGudangStokAwal = viewModel::saveGudangStokAwal,
                            onEditStockMovement = viewModel::updateStockMovement,
                            onEditStockMovementWithSku = viewModel::updateStockMovementWithSku,
                            onDeleteStockMovement = viewModel::deleteStockMovement,
                            onSaveStockMovement = viewModel::saveStockMovement,
                            onSaveStockMovementsBatch = viewModel::saveStockMovementsBatch,
                            onSaveStockMovementsMultiStore = viewModel::saveStockMovementsToMultipleStores,
                            onSaveStore = viewModel::saveStore,
                            themeMode = themeMode,
                            onToggleTheme = onToggleTheme,
                            onOpenSettings = { showSettingsSheet = true },
                            syncState = syncState,
                            onRefreshData = viewModel::refreshDataKeepTab
                        )
                        selectedTab == KasirTab.SPG_HOME || (!effectiveIsOwner && !isSpv && selectedTab != KasirTab.DAILY) -> SpgHomeScreen(
                            profileState = profileState,
                            storesState = storesState,
                            stockMovementsState = stockMovementsState,
                            dailyState = dailyState,
                            channelFilter = channelFilter,
                            isSaving = isSaving,
                            isRealOwner = isRealOwner,
                            previewSpgMode = previewSpgMode,
                            onSelectChannelFilter = viewModel::selectChannelFilter,
                            onOpenDaily = { viewModel.selectTab(KasirTab.DAILY) },
                            onOpenDailyForStore = viewModel::openDailyForStore,
                            onSaveStockMovement = viewModel::saveStockMovement,
                            onSaveStockMovementsBatch = viewModel::saveStockMovementsBatch,
                            onConfirmShipment = viewModel::confirmOrRejectShipmentReceipt,
                            onApproveOrRejectReturn = viewModel::approveOrRejectReturn,
                            themeMode = themeMode,
                            onToggleTheme = onToggleTheme,
                            onOpenSettings = { showSettingsSheet = true },
                            onExitPreviewSpg = { viewModel.togglePreviewSpgMode(false) },
                            assignedStoreIds = session.assignedStoreIds,
                            isSpvUser = isSpv,
                            canEditSavedReturns = canEditSavedReturns,
                            canConfigureDiscounts = canConfigureDiscounts,
                            discountSchemes = allDiscountSchemes,
                            onEditStockMovement = viewModel::updateStockMovement,
                            onSaveDiscountScheme = viewModel::saveDiscountScheme,
                            onToggleDiscountScheme = viewModel::toggleDiscountSchemeActive,
                            onDeleteDiscountScheme = viewModel::deleteDiscountScheme,
                            onResetDiscountSchemes = viewModel::resetDiscountSchemesToDefaults,
                            syncState = syncState,
                            onRefreshData = viewModel::refreshDataKeepTab
                        )
                        selectedTab == KasirTab.DAILY && !effectiveIsOwner -> DailySalesScreen(
                            storeReportTitle = storeName,
                            storesState = storesState,
                            stockMovementsState = stockMovementsState,
                            dailyState = dailyState,
                            initialChannel = dailySelectedChannel,
                            pendingStore = pendingDailyStore,
                            onPendingStoreConsumed = viewModel::consumePendingDailyStore,
                            isSaving = isSaving,
                            onSaveStore = viewModel::saveStore,
                            onSaveStoresBulk = viewModel::saveStoresBulk,
                            onDeleteStore = viewModel::deleteStore,
                            onSaveStockMovement = viewModel::saveStockMovement,
                            onSaveStockMovementsBatch = viewModel::saveStockMovementsBatch,
                            onDeleteStockMovement = viewModel::deleteStockMovement,
                            onEditStockMovement = viewModel::updateStockMovement,
                            onSaveEntry = viewModel::saveDailyEntry,
                            onSaveEntriesBatch = viewModel::saveDailyEntriesBatch,
                            onDeleteEntry = viewModel::deleteDailyEntry,
                            discountSchemes = activeDiscountSchemes,
                            isOwner = effectiveIsOwner,
                            canEditSavedReturns = canEditSavedReturns,
                            restrictToCurrentMonth2026 = !effectiveIsOwner,
                            assignedStoreIds = session.assignedStoreIds,
                            syncState = syncState,
                            onRefreshData = viewModel::refreshDataKeepTab
                        )
                        selectedTab == KasirTab.SHEET && effectiveIsOwner -> SheetScreen(
                            profileState = profileState,
                            storesState = storesState,
                            stockMovementsState = stockMovementsState,
                            dailyState = dailyState,
                            syncState = syncState,
                            sheetChannel = sheetChannel,
                            isSaving = isSaving,
                            onSelectChannel = viewModel::selectSheetChannel,
                            onOpenDailyForStore = viewModel::openDailyForStore,
                            onSaveStore = viewModel::saveStore,
                            onSaveStockMovement = viewModel::saveStockMovement,
                            onSaveStockMovementsBatch = viewModel::saveStockMovementsBatch,
                            onDeleteStockMovement = viewModel::deleteStockMovement,
                            onEditStockMovement = viewModel::updateStockMovement,
                            onRefreshData = viewModel::refreshDataKeepTab,
                            isOwner = effectiveIsOwner,
                            isReadOnly = false
                        )
                        selectedTab == KasirTab.ANALYTICS && effectiveIsOwner -> AnalyticsScreen(
                            storesState = storesState,
                            stockMovementsState = stockMovementsState,
                            dailyState = dailyState,
                            syncState = syncState,
                            isSaving = isSaving,
                            onSaveStore = viewModel::saveStore,
                            onRefreshData = viewModel::refreshDataKeepTab
                        )
                        else -> DashboardScreen(
                            profileState = profileState,
                            storesState = storesState,
                            stockMovementsState = stockMovementsState,
                            dailyState = dailyState,
                            syncState = syncState,
                            channelFilter = channelFilter,
                            selectedYear = selectedYear,
                            isSaving = isSaving,
                            onSelectChannelFilter = viewModel::selectChannelFilter,
                            onSelectYear = viewModel::selectYear,
                            onOpenDaily = { viewModel.selectTab(KasirTab.DAILY) },
                            onOpenDailyForStore = viewModel::openDailyForStore,
                            onSaveStore = viewModel::saveStore,
                            onSaveStoresBulk = viewModel::saveStoresBulk,
                            onDeleteStore = viewModel::deleteStore,
                            onSaveStockMovement = viewModel::saveStockMovement,
                            onSaveStockMovementsBatch = viewModel::saveStockMovementsBatch,
                            onConfirmShipment = viewModel::confirmOrRejectShipmentReceipt,
                            onApproveOrRejectReturn = viewModel::approveOrRejectReturn,
                            onDeleteStockMovement = viewModel::deleteStockMovement,
                            onEditStockMovement = viewModel::updateStockMovement,
                            onOpenSheet = { viewModel.selectTab(KasirTab.SHEET) },
                            onOpenSettings = { showSettingsSheet = true },
                            onRefreshData = viewModel::refreshDataKeepTab,
                            themeMode = themeMode,
                            onToggleTheme = onToggleTheme,
                            isOwner = effectiveIsOwner,
                            isRealOwner = isRealOwner,
                            canApproveReturns = canApproveReturns,
                            canEditSavedReturns = canEditSavedReturns || effectiveIsOwner,
                            canConfigureDiscounts = canConfigureDiscounts,
                            discountSchemes = allDiscountSchemes,
                            onSaveDiscountScheme = viewModel::saveDiscountScheme,
                            onToggleDiscountScheme = viewModel::toggleDiscountSchemeActive,
                            onDeleteDiscountScheme = viewModel::deleteDiscountScheme,
                            onResetDiscountSchemes = viewModel::resetDiscountSchemesToDefaults,
                            previewSpgMode = previewSpgMode,
                            onExitPreviewSpg = { viewModel.togglePreviewSpgMode(false) }
                        )
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        StoreSettingsSheet(
            currentStoreName = storeName,
            currentDailyTarget = dailyTarget,
            currentRamayanaNote = ramayanaNote,
            currentMatahariNote = matahariNote,
            currentGudangInitialStock = gudangInitialStock,
            userEmail = session.userEmail,
            ownerEmail = ownerEmail,
            isRealOwner = isRealOwner,
            isGudangUser = isGudang,
            spgEmails = spgEmails,
            spgStoreIdsMap = spgStoreIdsMap,
            spgRoleIdsMap = spgRoleIdsMap,
            stores = allStoresList,
            assignedStoreIds = session.assignedStoreIds,
            previewSpgMode = previewSpgMode,
            previewGudangMode = previewGudangMode,
            themeMode = themeMode,
            onSelectThemeMode = onSelectThemeMode,
            isSaving = isSaving,
            onDismiss = { showSettingsSheet = false },
            onSave = { name, target, rNote, mNote, gudangInit ->
                viewModel.updateStoreSettings(name, target, rNote, mNote, gudangInit) {
                    showSettingsSheet = false
                }
            },
            onAddSpgEmail = viewModel::addSpgEmail,
            onRemoveSpgEmail = viewModel::removeSpgEmail,
            onTogglePreviewSpg = viewModel::togglePreviewSpgMode,
            onTogglePreviewGudang = viewModel::togglePreviewGudangMode,
            onResetAllData = {
                viewModel.purgeAllData {
                    showSettingsSheet = false
                }
            },
            onSignOut = {
                showSettingsSheet = false
                onSignOut()
            }
        )
    }
}
