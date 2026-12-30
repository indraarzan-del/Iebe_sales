package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.ui.platform.LocalContext
import com.example.data.AccessRole
import com.example.data.FirestoreSyncState
import com.example.data.FirestoreSyncStatus
import com.example.data.MAX_ASSIGNED_STORES
import com.example.data.SalesChannel
import com.example.data.StoreOutlet
import com.example.data.buildStoreImportTemplateCsv
import com.example.data.formatPercent
import com.example.data.formatRupiah
import com.example.data.parseLongInput
import com.example.data.storeImportTemplateFileName
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ThemeMode

@Composable
fun GrowthPill(
    growth: Double?,
    onDarkBackground: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (growth == null) {
        Text(
            text = "-",
            style = MaterialTheme.typography.labelSmall,
            color = if (onDarkBackground) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
        return
    }
    val positive = growth >= 0.0
    val bgColor = when {
        onDarkBackground && positive -> Color.White.copy(alpha = 0.18f)
        onDarkBackground -> Color(0xFF991B1B).copy(alpha = 0.5f)
        positive -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val fgColor = when {
        onDarkBackground -> Color.White
        positive -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (positive) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = formatPercent(growth),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = fgColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ChannelBadge(channel: SalesChannel) {
    val isRamayana = channel == SalesChannel.RAMAYANA
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isRamayana) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = channel.shortName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isRamayana) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun FirestoreSyncStatusBadge(
    syncState: FirestoreSyncState,
    modifier: Modifier = Modifier
) {
    val (bgColor, fgColor, icon, label) = when (syncState.status) {
        FirestoreSyncStatus.LIVE -> Quad(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.CloudDone,
            "Firestore Live"
        )
        FirestoreSyncStatus.SYNCING -> Quad(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Rounded.CloudSync,
            "Menyinkronkan..."
        )
        FirestoreSyncStatus.LOADING -> Quad(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.CloudSync,
            "Memuat Firestore..."
        )
        FirestoreSyncStatus.OFFLINE_CACHE -> Quad(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Rounded.CloudOff,
            "Cache Offline"
        )
        FirestoreSyncStatus.ERROR -> Quad(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Rounded.ReportProblem,
            "Koneksi Gagal"
        )
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        modifier = modifier.testTag("firestore_sync_status_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fgColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = fgColor,
                maxLines = 1
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun FirestoreErrorBanner(
    title: String = "Gagal memuat data dari Firebase Firestore",
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth().testTag("firestore_error_banner")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ReportProblem,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                text = message.ifBlank { "Periksa koneksi internet Anda lalu coba muat ulang." },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            OutlinedButton(
                onClick = onRetry,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.4f)),
                modifier = Modifier.testTag("firestore_retry_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Coba Lagi",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun EmptyIllustrationCard(
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_sales)
    } else null

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = R.drawable.img_empty_sales,
                contentDescription = "Ilustrasi buku catatan penjualan",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(16.dp))
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StoreSettingsSheet(
    currentStoreName: String,
    currentDailyTarget: Long,
    currentRamayanaNote: String,
    currentMatahariNote: String,
    currentGudangInitialStock: Long = 0L,
    userEmail: String = "",
    ownerEmail: String = "",
    isRealOwner: Boolean = true,
    isGudangUser: Boolean = false,
    spgEmails: List<String> = emptyList(),
    spgStoreIdsMap: Map<String, List<String>> = emptyMap(),
    spgRoleIdsMap: Map<String, AccessRole> = emptyMap(),
    stores: List<StoreOutlet> = emptyList(),
    assignedStoreIds: List<String> = emptyList(),
    previewSpgMode: Boolean = false,
    previewGudangMode: Boolean = false,
    themeMode: ThemeMode = ThemeMode.DARK,
    onSelectThemeMode: (ThemeMode) -> Unit = {},
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Long, String, String, Long) -> Unit,
    onAddSpgEmail: (String, List<String>, AccessRole) -> Unit = { _, _, _ -> },
    onRemoveSpgEmail: (String) -> Unit = {},
    onTogglePreviewSpg: (Boolean) -> Unit = {},
    onTogglePreviewGudang: (Boolean) -> Unit = {},
    onResetAllData: () -> Unit = {},
    onSignOut: () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var storeName by remember(currentStoreName) { mutableStateOf(currentStoreName) }
    var targetText by remember(currentDailyTarget) {
        mutableStateOf(if (currentDailyTarget > 0L) currentDailyTarget.toString() else "")
    }
    var gudangInitStockText by remember(currentGudangInitialStock) {
        mutableStateOf(if (currentGudangInitialStock > 0L) currentGudangInitialStock.toString() else "")
    }
    var ramayanaNote by remember(currentRamayanaNote) { mutableStateOf(currentRamayanaNote) }
    var matahariNote by remember(currentMatahariNote) { mutableStateOf(currentMatahariNote) }
    var newSpgEmail by remember { mutableStateOf("") }
    var newSpgRole by remember { mutableStateOf(AccessRole.SPG) }
    var newSpgStoreIds by remember { mutableStateOf(emptySet<String>()) }
    var showPurgeStep1 by remember { mutableStateOf(false) }
    var showPurgeStep2 by remember { mutableStateOf(false) }
    var purgeConfirmText by remember { mutableStateOf("") }
    val settingsContext = LocalContext.current
    var pendingTemplateCsv by remember { mutableStateOf<String?>(null) }
    val saveTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val csvContent = pendingTemplateCsv
        pendingTemplateCsv = null
        if (uri != null && csvContent != null) {
            runCatching {
                settingsContext.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csvContent.toByteArray(Charsets.UTF_8))
                } ?: error("Tidak dapat membuka lokasi penyimpanan.")
            }.onSuccess {
                Toast.makeText(
                    settingsContext,
                    "Templat CSV berhasil disimpan. Siap dibuka di Google Sheets / Excel.",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    settingsContext,
                    "Gagal menyimpan templat: ${err.localizedMessage ?: "terjadi kesalahan"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    fun downloadTemplate(channel: SalesChannel?) {
        pendingTemplateCsv = buildStoreImportTemplateCsv(channel = channel, existingStores = stores)
        saveTemplateLauncher.launch(storeImportTemplateFileName(channel))
    }
    fun shareTemplate(channel: SalesChannel?) {
        val csv = buildStoreImportTemplateCsv(channel = channel, existingStores = stores)
        val fileName = storeImportTemplateFileName(channel)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Templat Impor Cabang IE-BE Sales ($fileName)")
            putExtra(Intent.EXTRA_TEXT, csv)
        }
        settingsContext.startActivity(Intent.createChooser(intent, "Bagikan Templat Impor Cabang"))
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
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        when {
                            isRealOwner -> "Pengaturan Cloud"
                            isGudangUser -> "Akun Gudang"
                            else -> "Akun SPG / SPV"
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                }
            }

            // Account & Cloud Status Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (isRealOwner) Icons.Rounded.AdminPanelSettings else Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = userEmail.ifBlank { "Akun Google Aktif" },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    isRealOwner -> "Tersinkronisasi ke Firebase Firestore cloud."
                                    isGudangUser && assignedStoreIds.isNotEmpty() ->
                                        "Mutasi & Retur khusus ${assignedStoreIds.size} toko (${assignedStoreIds.joinToString(", ")}) · Owner: ${ownerEmail.ifBlank { "-" }}"
                                    isGudangUser ->
                                        "Akses khusus Kirim Mutasi & Terima Retur · Owner: ${ownerEmail.ifBlank { "-" }}"
                                    assignedStoreIds.isNotEmpty() ->
                                        "Terkunci ke ${assignedStoreIds.size} toko (${assignedStoreIds.joinToString(", ")}) · Owner: ${ownerEmail.ifBlank { "-" }}"
                                    else -> "Terhubung ke workspace Owner: ${ownerEmail.ifBlank { "-" }}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isGudangUser) MaterialTheme.colorScheme.tertiaryContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = when {
                                isRealOwner -> "OWNER"
                                isGudangUser -> "GUDANG"
                                else -> "SPG"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isGudangUser) MaterialTheme.colorScheme.onTertiaryContainer
                            else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Theme Switcher (Light / Dark) — visible for all roles
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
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
                            imageVector = if (themeMode == ThemeMode.DARK) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Tampilan Aplikasi",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = themeMode == mode,
                                onClick = { onSelectThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size),
                                icon = {
                                    SegmentedButtonDefaults.Icon(active = themeMode == mode) {
                                        Icon(
                                            imageVector = if (mode == ThemeMode.DARK) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                            ) {
                                Text("Mode ${mode.label}")
                            }
                        }
                    }
                }
            }

            if (isRealOwner) {
                // SPG Email Invites Management
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.PersonOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Akses Email & Peran (${spgEmails.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Pilih peran SPG/SPV (penjualan & stok) atau Gudang (khusus kirim Mutasi & terima Retur tanpa menu input penjualan harian), lalu tentukan toko yang diizinkan.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newSpgEmail,
                                onValueChange = { if (it.length <= 120) newSpgEmail = it },
                                label = { Text("Email Google Akun") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("spg_email_input")
                            )
                            val isEditingExisting = spgEmails.any { it.equals(newSpgEmail.trim(), ignoreCase = true) }
                            Button(
                                onClick = {
                                    val candidate = newSpgEmail.trim()
                                    if (candidate.isNotBlank()) {
                                        onAddSpgEmail(candidate, newSpgStoreIds.toList(), newSpgRole)
                                        newSpgEmail = ""
                                    }
                                },
                                enabled = !isSaving && newSpgEmail.trim().contains("@"),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(52.dp).testTag("add_spg_email_button")
                            ) {
                                Icon(
                                    imageVector = if (isEditingExisting) Icons.Rounded.Check else Icons.Rounded.Add,
                                    contentDescription = if (isEditingExisting) "Simpan perubahan akses" else "Tambah akun",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Role Selector: SPG vs SPV (Supervisor) vs Gudang
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Peran Hak Akses",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AccessRole.entries.forEach { role ->
                                    val isSelected = newSpgRole == role
                                    val chipLabel = when (role) {
                                        AccessRole.SPG -> "SPG (Kasir & Stok)"
                                        AccessRole.SPV -> "SPV (Dashboard, Diskon & Edit Retur)"
                                        AccessRole.GUDANG -> "Gudang (Mutasi & Edit Retur)"
                                    }
                                    val chipBg = when (role) {
                                        AccessRole.GUDANG -> MaterialTheme.colorScheme.tertiaryContainer
                                        AccessRole.SPV -> MaterialTheme.colorScheme.secondaryContainer
                                        AccessRole.SPG -> MaterialTheme.colorScheme.primaryContainer
                                    }
                                    val chipFg = when (role) {
                                        AccessRole.GUDANG -> MaterialTheme.colorScheme.onTertiaryContainer
                                        AccessRole.SPV -> MaterialTheme.colorScheme.onSecondaryContainer
                                        AccessRole.SPG -> MaterialTheme.colorScheme.onPrimaryContainer
                                    }
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { newSpgRole = role },
                                        leadingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null,
                                        label = {
                                            Text(
                                                text = chipLabel,
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = chipBg,
                                            selectedLabelColor = chipFg,
                                            selectedLeadingIconColor = chipFg
                                        ),
                                        modifier = Modifier.testTag("access_role_chip_${role.name.lowercase()}")
                                    )
                                }
                            }
                            Text(
                                text = when (newSpgRole) {
                                    AccessRole.GUDANG ->
                                        "Akun Gudang dapat mengirim mutasi barang, menerima retur, serta mengedit data retur yang sudah tersimpan."
                                    AccessRole.SPV ->
                                        "Akun SPV (Supervisor) mendapat akses Dasbor, konfigurasi Skema Diskon, persetujuan retur, serta edit data retur tersimpan."
                                    AccessRole.SPG ->
                                        "Akun SPG dapat menginput penjualan harian, terima barang, mutasi & ajukan retur (tanpa izin edit retur tersimpan)."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        DynamicStoreIdChipSelector(
                            stores = stores,
                            spgStoreIdsMap = spgStoreIdsMap,
                            selectedStoreIds = newSpgStoreIds,
                            onToggleStoreId = { toggledId ->
                                newSpgStoreIds = if (toggledId in newSpgStoreIds) {
                                    newSpgStoreIds - toggledId
                                } else if (newSpgStoreIds.size < MAX_ASSIGNED_STORES) {
                                    newSpgStoreIds + toggledId
                                } else {
                                    newSpgStoreIds
                                }
                            },
                            onClearToAllStores = { newSpgStoreIds = emptySet() },
                            onAddCustomStoreIds = { customIds ->
                                newSpgStoreIds = (newSpgStoreIds + customIds).take(MAX_ASSIGNED_STORES).toSet()
                            }
                        )

                        if (spgEmails.isEmpty()) {
                            Text(
                                text = "Belum ada email SPG, SPV, atau Gudang terdaftar.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            spgEmails.forEach { email ->
                                val normalizedEmail = email.trim().lowercase()
                                val mappedIds = spgStoreIdsMap[normalizedEmail].orEmpty()
                                val mappedRole = spgRoleIdsMap[normalizedEmail] ?: AccessRole.SPG
                                val roleBadgeBg = when (mappedRole) {
                                    AccessRole.GUDANG -> MaterialTheme.colorScheme.tertiaryContainer
                                    AccessRole.SPV -> MaterialTheme.colorScheme.secondaryContainer
                                    AccessRole.SPG -> MaterialTheme.colorScheme.primaryContainer
                                }
                                val roleBadgeFg = when (mappedRole) {
                                    AccessRole.GUDANG -> MaterialTheme.colorScheme.onTertiaryContainer
                                    AccessRole.SPV -> MaterialTheme.colorScheme.onSecondaryContainer
                                    AccessRole.SPG -> MaterialTheme.colorScheme.onPrimaryContainer
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = email,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = roleBadgeBg
                                                ) {
                                                    Text(
                                                        text = mappedRole.shortLabel.uppercase(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = roleBadgeFg,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            if (mappedIds.isEmpty()) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                                ) {
                                                    Text(
                                                        text = "Akses: Semua Toko",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            } else {
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    mappedIds.forEach { storeId ->
                                                        val storeObj = stores.firstOrNull { it.id == storeId }
                                                        val badgeText = if (storeObj != null && !storeObj.name.equals(storeId, ignoreCase = true)) {
                                                            "${storeObj.name} ($storeId)"
                                                        } else {
                                                            storeId
                                                        }
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = MaterialTheme.colorScheme.secondaryContainer
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.Lock,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                                    modifier = Modifier.size(11.dp)
                                                                )
                                                                Text(
                                                                    text = badgeText,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = {
                                                    newSpgEmail = email
                                                    newSpgRole = mappedRole
                                                    newSpgStoreIds = mappedIds.toSet()
                                                },
                                                enabled = !isSaving,
                                                modifier = Modifier.testTag("edit_spg_email_${normalizedEmail}")
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Edit,
                                                    contentDescription = "Ubah toko untuk $email",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onRemoveSpgEmail(email) },
                                                enabled = !isSaving
                                            ) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Hapus akses $email",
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

                // Mode Preview Switches (SPG & Gudang)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Pratinjau Mode SPG",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Lihat tampilan ringkas seperti yang digunakan SPG.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = previewSpgMode,
                                onCheckedChange = onTogglePreviewSpg,
                                modifier = Modifier.testTag("toggle_preview_spg_switch")
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Pratinjau Mode Gudang",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Kelola Stok Awal Gudang, kirim barang, retur & supplier.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = previewGudangMode,
                                onCheckedChange = onTogglePreviewGudang,
                                modifier = Modifier.testTag("toggle_preview_gudang_switch")
                            )
                        }
                    }
                }

                HorizontalDivider()

                // Downloadable Branch Import Template Card (Ramayana & Matahari)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth().testTag("branch_import_template_card")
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
                                imageVector = Icons.Rounded.TableChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Templat Impor Cabang (CSV)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Siap diunduh (CSV UTF-8) untuk impor massal cabang RAMAYANA dkk & MATAHARI.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Kolom: Grup · Nama Cabang · Target Omzet · Stok Awal Reguler · Stok Awal Baru · Kontak Email · No. Handphone",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { downloadTemplate(null) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("download_template_combined_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Unduh Templat Gabungan", maxLines = 1)
                            }
                            IconButton(
                                onClick = { shareTemplate(null) },
                                modifier = Modifier.testTag("share_template_combined_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Bagikan templat impor cabang",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { downloadTemplate(SalesChannel.RAMAYANA) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("download_template_ramayana_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Ramayana", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { downloadTemplate(SalesChannel.MATAHARI) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("download_template_matahari_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Matahari", maxLines = 1)
                            }
                        }
                    }
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = storeName,
                    onValueChange = { if (it.length <= 60) storeName = it },
                    label = { Text("Judul Laporan / Toko") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("store_name_input")
                )

                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { c -> c.isDigit() }.take(11) },
                    label = { Text("Target Omzet Harian (Rp)") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    supportingText = {
                        val t = parseLongInput(targetText, 100_000_000_000L)
                        if (t > 0L) Text("Target: ${formatRupiah(t)}")
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = gudangInitStockText,
                    onValueChange = { gudangInitStockText = it.filter { c -> c.isDigit() }.take(9) },
                    label = { Text("Stok Awal Gudang HO (pcs)") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    supportingText = {
                        val s = parseLongInput(gudangInitStockText, 100_000_000L)
                        Text("Stok awal gudang pusat: ${com.example.data.formatNumber(s)} pcs")
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("gudang_initial_stock_settings_input")
                )

                OutlinedTextField(
                    value = ramayanaNote,
                    onValueChange = { if (it.length <= 500) ramayanaNote = it },
                    label = { Text("Catatan RAMAYANA dkk") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = matahariNote,
                    onValueChange = { if (it.length <= 500) matahariNote = it },
                    label = { Text("Catatan MATAHARI") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        onSave(
                            storeName,
                            parseLongInput(targetText, 100_000_000_000L),
                            ramayanaNote,
                            matahariNote,
                            parseLongInput(gudangInitStockText, 100_000_000L)
                        )
                    },
                    enabled = !isSaving && storeName.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_settings_button")
                ) {
                    Text(if (isSaving) "Menyimpan..." else "Simpan Perubahan")
                }

                // Admin-Only Firebase Cleanup Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Zona Admin · Bersihkan Database",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "Hapus permanen seluruh dokumen cabang, penjualan harian, dan mutasi stok di Firebase Firestore (termasuk sisa data contoh). Daftar email SPG tetap dipertahankan agar sinkronisasi antar HP SPG tetap berjalan.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { showPurgeStep1 = true },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_purge_data_button")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Hapus Semua Data di Firebase")
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onSignOut,
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button")
            ) {
                Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Keluar Akun")
            }
        }
    }

    if (showPurgeStep1) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showPurgeStep1 = false },
            title = { Text("Konfirmasi 1/2: Bersihkan Firebase?") },
            text = {
                Text(
                    "Semua dokumen pada koleksi cabang (stores), penjualan harian (daily_sales), dan mutasi stok (stock_movements) di Firestore akan dihapus permanen tanpa mengisi ulang data contoh.\n\nAkses email SPG tetap dipertahankan agar sinkronisasi antar HP SPG tetap normal dari database kosong."
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showPurgeStep1 = false
                        purgeConfirmText = ""
                        showPurgeStep2 = true
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("admin_purge_step1_next_button")
                ) { Text("Lanjutkan") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showPurgeStep1 = false }) { Text("Batal") }
            }
        )
    }

    if (showPurgeStep2) {
        val isConfirmed = purgeConfirmText.trim().equals("HAPUS", ignoreCase = true)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                showPurgeStep2 = false
                purgeConfirmText = ""
            },
            title = { Text("Konfirmasi 2/2: Tindakan Permanen") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Tindakan ini tidak dapat dibatalkan. Ketik HAPUS di bawah untuk menghapus seluruh dokumen data di Firebase Firestore."
                    )
                    OutlinedTextField(
                        value = purgeConfirmText,
                        onValueChange = { if (it.length <= 16) purgeConfirmText = it },
                        label = { Text("Ketik HAPUS") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("admin_purge_confirm_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPurgeStep2 = false
                        purgeConfirmText = ""
                        onResetAllData()
                    },
                    enabled = isConfirmed && !isSaving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("admin_purge_confirm_button")
                ) { Text("Hapus Permanen") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showPurgeStep2 = false
                        purgeConfirmText = ""
                    }
                ) { Text("Batal") }
            }
        )
    }
}

private data class StoreChipOption(
    val id: String,
    val label: String,
    val storeName: String = ""
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DynamicStoreIdChipSelector(
    stores: List<StoreOutlet>,
    spgStoreIdsMap: Map<String, List<String>>,
    selectedStoreIds: Set<String>,
    onToggleStoreId: (String) -> Unit,
    onClearToAllStores: () -> Unit,
    onAddCustomStoreIds: (List<String>) -> Unit
) {
    var manualInput by remember { mutableStateOf("") }

    val options = remember(stores, spgStoreIdsMap, selectedStoreIds) {
        val seenIds = mutableSetOf<String>()
        buildList {
            // Live stores registered in Firestore (e.g., R21 Bekasi, R100 Cirebon)
            stores
                .filter { it.id.isNotBlank() }
                .sortedWith(compareBy({ it.channel }, { it.name.lowercase() }))
                .forEach { st ->
                    if (seenIds.add(st.id)) {
                        val isReadableCode = st.id.length <= 14 && !st.id.matches(Regex("^[A-Za-z0-9]{20}$"))
                        val chipLabel = when {
                            st.name.isBlank() -> st.id
                            st.name.startsWith(st.id, ignoreCase = true) -> st.name
                            !isReadableCode -> st.name
                            else -> "${st.id} · ${st.name}"
                        }
                        add(StoreChipOption(id = st.id, label = chipLabel, storeName = st.name))
                    }
                }



            // Any additional store IDs already referenced in existing SPG/SPV mappings or current selection
            (spgStoreIdsMap.values.flatten() + selectedStoreIds)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .sortedBy { it.lowercase() }
                .forEach { mappedId ->
                    if (seenIds.add(mappedId)) {
                        add(StoreChipOption(id = mappedId, label = mappedId))
                    }
                }
        }
    }

    val selectedSummary = remember(selectedStoreIds, options) {
        if (selectedStoreIds.isEmpty()) {
            "Dipilih: Semua Toko (tanpa pembatasan cabang)."
        } else {
            val labels = selectedStoreIds.map { id ->
                val opt = options.firstOrNull { it.id == id }
                if (opt != null && opt.storeName.isNotBlank() && !opt.storeName.equals(id, ignoreCase = true)) {
                    "${opt.storeName} ($id)"
                } else {
                    id
                }
            }
            "Dipilih ${selectedStoreIds.size} toko: ${labels.joinToString(", ")}"
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Pilih ID Toko Terkunci (${options.size} kode · bisa pilih lebih dari 1)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().testTag("spg_dynamic_store_chips"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val allSelected = selectedStoreIds.isEmpty()
            FilterChip(
                selected = allSelected,
                onClick = onClearToAllStores,
                leadingIcon = if (allSelected) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else null,
                label = { Text("Semua Toko", maxLines = 1) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.testTag("spg_store_chip_all")
            )
            options.forEach { option ->
                val isSelected = option.id in selectedStoreIds
                FilterChip(
                    selected = isSelected,
                    onClick = { onToggleStoreId(option.id) },
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    label = { Text(option.label, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("spg_store_chip_${option.id}")
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = manualInput,
                onValueChange = { raw ->
                    manualInput = raw.filter { it.isLetterOrDigit() || it == '_' || it == '-' || it == ',' || it == ' ' }.take(200)
                },
                label = { Text("Tambah ID manual (opsional)") },
                placeholder = { Text("Mis. R100, R21") },
                supportingText = { Text(selectedSummary) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).testTag("spg_store_id_input")
            )
            val parsedManual = manualInput.split(",", " ")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            OutlinedButton(
                onClick = {
                    if (parsedManual.isNotEmpty()) {
                        onAddCustomStoreIds(parsedManual)
                        manualInput = ""
                    }
                },
                enabled = parsedManual.isNotEmpty() && selectedStoreIds.size < MAX_ASSIGNED_STORES,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.padding(top = 8.dp).height(52.dp).testTag("spg_add_custom_store_id_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Tambah ID toko", modifier = Modifier.size(18.dp))
            }
        }
    }
}

