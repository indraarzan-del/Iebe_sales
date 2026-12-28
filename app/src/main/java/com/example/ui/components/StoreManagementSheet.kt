package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChannelFilter
import com.example.data.SalesChannel
import com.example.data.StoreOutlet
import com.example.data.buildStoreImportTemplateCsv
import com.example.data.formatCompactRupiah
import com.example.data.formatNumber
import com.example.data.formatRupiah
import com.example.data.parseBulkStoreImportLines
import com.example.data.parseLongInput
import com.example.data.storeImportTemplateFileName

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreManagementSheet(
    stores: List<StoreOutlet>,
    initialChannel: SalesChannel = SalesChannel.RAMAYANA,
    initialShowBulkImport: Boolean = false,
    isSaving: Boolean,
    onDismiss: () -> Unit,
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
    onDeleteStore: (String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingId by remember { mutableStateOf<String?>(null) }
    var customIdText by remember { mutableStateOf("") }
    var formChannel by remember { mutableStateOf(initialChannel) }
    var nameText by remember { mutableStateOf("") }
    var spgText by remember { mutableStateOf("") }
    var cityText by remember { mutableStateOf("") }
    var stockRegText by remember { mutableStateOf("") }
    var stockNewText by remember { mutableStateOf("") }
    var stockEntryMode by remember { mutableStateOf("BOTH") } // BOTH, REGULAR, NEW
    var targetRevText by remember { mutableStateOf("") }
    var targetQtyText by remember { mutableStateOf("") }
    var activeToggle by remember { mutableStateOf(true) }

    var showBulkBox by remember(initialShowBulkImport) { mutableStateOf(initialShowBulkImport) }
    var bulkChannel by remember { mutableStateOf(initialChannel) }
    var bulkNamesText by remember { mutableStateOf("") }
    var bulkTargetText by remember { mutableStateOf("") }
    var bulkStockRegText by remember { mutableStateOf("") }
    var bulkStockNewText by remember { mutableStateOf("") }

    var pendingExportCsv by remember { mutableStateOf<String?>(null) }
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingExportCsv
        pendingExportCsv = null
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: error("Tidak dapat membuka lokasi penyimpanan.")
            }.onSuccess {
                Toast.makeText(context, "File CSV cabang berhasil diekspor.", Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Gagal mengekspor CSV: ${err.localizedMessage ?: "terjadi kesalahan"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: error("File tidak dapat dibaca.")
            }.onSuccess { raw ->
                bulkNamesText = raw
                showBulkBox = true
                val count = parseBulkStoreImportLines(raw, bulkChannel).size
                Toast.makeText(
                    context,
                    if (count > 0) "$count cabang siap diimpor. Periksa lalu tekan Simpan Semua Cabang."
                    else "File terbaca, namun belum ada baris cabang valid.",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Gagal membaca CSV: ${err.localizedMessage ?: "format tidak didukung"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    fun launchExport(channel: SalesChannel?) {
        pendingExportCsv = buildStoreImportTemplateCsv(channel = channel, existingStores = stores)
        exportCsvLauncher.launch(storeImportTemplateFileName(channel))
    }

    var filterChannel by remember { mutableStateOf(ChannelFilter.ALL) }
    var deleteTarget by remember { mutableStateOf<StoreOutlet?>(null) }

    val filteredStores = remember(stores, filterChannel) {
        when (filterChannel) {
            ChannelFilter.ALL -> stores
            ChannelFilter.RAMAYANA -> stores.filter { it.resolvedChannel == SalesChannel.RAMAYANA }
            ChannelFilter.MATAHARI -> stores.filter { it.resolvedChannel == SalesChannel.MATAHARI }
        }
    }

    fun resetForm() {
        editingId = null
        customIdText = ""
        nameText = ""
        spgText = ""
        cityText = ""
        stockRegText = ""
        stockNewText = ""
        stockEntryMode = "BOTH"
        targetRevText = ""
        targetQtyText = ""
        activeToggle = true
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storefront,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Kelola Toko, Target & Stok",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${stores.count { it.active }} aktif dari ${stores.size} toko terdaftar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_store_sheet_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                }
            }

            // Single Store Form Surface
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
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
                            text = if (editingId == null) "Tambah Toko / Gerai Baru" else "Edit Toko, Target & Stok",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (editingId != null) {
                            TextButton(onClick = { resetForm() }) {
                                Text("Batal Edit")
                            }
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SalesChannel.entries.forEachIndexed { idx, chan ->
                            SegmentedButton(
                                selected = formChannel == chan,
                                onClick = { formChannel = chan },
                                shape = SegmentedButtonDefaults.itemShape(idx, SalesChannel.entries.size),
                                modifier = Modifier.testTag("store_form_channel_${chan.name}")
                            ) {
                                Text(chan.displayName, maxLines = 1)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = nameText,
                        onValueChange = { if (it.length <= 60) nameText = it },
                        label = { Text("Nama Toko / Cabang *") },
                        placeholder = { Text("Masukkan nama cabang / toko") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("store_outlet_name_input")
                    )

                    if (editingId == null) {
                        val suggestedCode = remember(nameText) {
                            val firstToken = nameText.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
                            if (firstToken.length in 2..16 &&
                                firstToken.any { it.isDigit() } &&
                                firstToken.matches(Regex("^[A-Za-z0-9_\\-]+$"))
                            ) firstToken.uppercase() else ""
                        }
                        OutlinedTextField(
                            value = customIdText,
                            onValueChange = { raw ->
                                customIdText = raw.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(128)
                            },
                            label = { Text("ID Toko (Opsional, mis. CAB01)") },
                            placeholder = { Text("Kosongkan untuk ID otomatis") },
                            supportingText = {
                                Text("Gunakan ID seperti CAB01 atau R21 agar mudah dipilih di chip akses SPG.")
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("store_custom_id_input")
                        )
                        if (suggestedCode.isNotEmpty() && customIdText != suggestedCode) {
                            FilterChip(
                                selected = false,
                                onClick = { customIdText = suggestedCode },
                                label = { Text("Gunakan ID: $suggestedCode") },
                                modifier = Modifier.testTag("suggest_store_id_chip")
                            )
                        }
                    }

                    // Split Initial Stock with Option: Barang Reguler (Lama) / Barang Baru / Keduanya
                    val regVal = parseLongInput(stockRegText, 100_000_000L)
                    val newVal = parseLongInput(stockNewText, 100_000_000L)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Pengisian Stok Awal (Total: ${formatNumber(regVal + newVal)} pcs)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                "BOTH" to "2 Stok",
                                "REGULAR" to "Barang Lama",
                                "NEW" to "Barang Baru"
                            ).forEach { (modeKey, modeLabel) ->
                                FilterChip(
                                    selected = stockEntryMode == modeKey,
                                    onClick = { stockEntryMode = modeKey },
                                    label = { Text(modeLabel, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = if (modeKey == "NEW") {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        },
                                        selectedLabelColor = if (modeKey == "NEW") {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        }
                                    ),
                                    modifier = Modifier.testTag("stock_entry_mode_$modeKey")
                                )
                            }
                        }
                        if (stockEntryMode == "BOTH") {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = stockRegText,
                                    onValueChange = { stockRegText = it.filter { c -> c.isDigit() }.take(8) },
                                    label = { Text("Stok Reguler (Lama)") },
                                    placeholder = { Text("pcs") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("store_initial_stock_regular_input")
                                )
                                OutlinedTextField(
                                    value = stockNewText,
                                    onValueChange = { stockNewText = it.filter { c -> c.isDigit() }.take(8) },
                                    label = { Text("Stok Barang Baru") },
                                    placeholder = { Text("pcs") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("store_initial_stock_new_input")
                                )
                            }
                        } else if (stockEntryMode == "REGULAR") {
                            OutlinedTextField(
                                value = stockRegText,
                                onValueChange = { stockRegText = it.filter { c -> c.isDigit() }.take(8) },
                                label = { Text("Stok Awal Barang Reguler / Lama") },
                                placeholder = { Text("0") },
                                supportingText = {
                                    Text("Stok Barang Baru tersimpan: ${formatNumber(newVal)} pcs")
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("store_initial_stock_regular_input")
                            )
                        } else {
                            OutlinedTextField(
                                value = stockNewText,
                                onValueChange = { stockNewText = it.filter { c -> c.isDigit() }.take(8) },
                                label = { Text("Stok Awal Barang Baru") },
                                placeholder = { Text("0") },
                                supportingText = {
                                    Text("Stok Barang Reguler (Lama) tersimpan: ${formatNumber(regVal)} pcs")
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("store_initial_stock_new_input")
                            )
                        }
                        Text(
                            text = "Otomatis berkurang sesuai kategori saat ada penjualan (New Produk → Barang Baru, lainnya → Reguler/Lama).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = targetRevText,
                        onValueChange = { targetRevText = it.filter { c -> c.isDigit() }.take(12) },
                        label = { Text("Target Penjualan Bulanan (Rp)") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        supportingText = {
                            val t = parseLongInput(targetRevText, 1_000_000_000_000L)
                            if (t > 0L) Text(formatRupiah(t))
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("store_target_rev_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = spgText,
                            onValueChange = { if (it.length <= 60) spgText = it },
                            label = { Text("Nama SPG") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.1f).testTag("store_spg_name_input")
                        )
                        OutlinedTextField(
                            value = targetQtyText,
                            onValueChange = { targetQtyText = it.filter { c -> c.isDigit() }.take(7) },
                            label = { Text("Target Qty") },
                            placeholder = { Text("pcs") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(0.8f).testTag("store_target_qty_input")
                        )
                    }

                    OutlinedTextField(
                        value = cityText,
                        onValueChange = { if (it.length <= 40) cityText = it },
                        label = { Text("Kota / Area (Opsional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("store_city_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Status Toko Aktif", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                text = "Tampilkan pada pilihan input harian SPG",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = activeToggle,
                            onCheckedChange = { activeToggle = it },
                            modifier = Modifier.testTag("store_active_switch")
                        )
                    }

                    Button(
                        onClick = {
                            onSaveStore(
                                editingId,
                                formChannel,
                                nameText,
                                spgText,
                                cityText,
                                parseLongInput(stockRegText, 100_000_000L),
                                parseLongInput(stockNewText, 100_000_000L),
                                parseLongInput(targetRevText, 1_000_000_000_000L),
                                parseLongInput(targetQtyText, 100_000_000L),
                                activeToggle,
                                customIdText
                            ) {
                                resetForm()
                            }
                        },
                        enabled = !isSaving && nameText.trim().isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_store_button")
                    ) {
                        Icon(
                            imageVector = if (editingId == null) Icons.Rounded.Add else Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (isSaving) "Menyimpan..."
                            else if (editingId == null) "Tambahkan Toko"
                            else "Simpan Perubahan Toko"
                        )
                    }
                }
            }

            // Bulk Destor Importer
            OutlinedButton(
                onClick = { showBulkBox = !showBulkBox },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("toggle_bulk_stores_button")
            ) {
                Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (showBulkBox) "Tutup Impor & Ekspor Cabang" else "Impor / Ekspor Cabang (CSV & Sheet)")
            }

            if (showBulkBox) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Impor & Ekspor Cabang (CSV / Google Sheets)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Format templat (7 kolom): Grup, Nama Cabang, Target Rp, Stok Awal Reguler, Stok Awal Baru, Kontak Email, No. Handphone\n(Format lama 1–4 kolom tetap didukung; baris header otomatis dilewati).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    importCsvLauncher.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "*/*"))
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("import_csv_file_button")
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pilih File CSV", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { launchExport(null) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("export_store_csv_all_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ekspor CSV", maxLines = 1)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { launchExport(SalesChannel.RAMAYANA) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("export_store_csv_ramayana_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Templat Ramayana", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { launchExport(SalesChannel.MATAHARI) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("export_store_csv_matahari_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Templat Matahari", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SalesChannel.entries.forEachIndexed { idx, chan ->
                                SegmentedButton(
                                    selected = bulkChannel == chan,
                                    onClick = { bulkChannel = chan },
                                    shape = SegmentedButtonDefaults.itemShape(idx, SalesChannel.entries.size)
                                ) {
                                    Text(chan.displayName, maxLines = 1)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = bulkNamesText,
                            onValueChange = { bulkNamesText = it },
                            label = { Text("Daftar Destor / Cabang") },
                            placeholder = { Text("RAMAYANA, Cabang A, 15000000, 100, 25, spg@email.com, 0812...") },
                            minLines = 4,
                            maxLines = 8,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("bulk_store_names_input")
                        )
                        OutlinedTextField(
                            value = bulkTargetText,
                            onValueChange = { bulkTargetText = it.filter { c -> c.isDigit() }.take(12) },
                            label = { Text("Target Default Rp (Opsional)") },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = bulkStockRegText,
                                onValueChange = { bulkStockRegText = it.filter { c -> c.isDigit() }.take(8) },
                                label = { Text("Default Reguler") },
                                placeholder = { Text("pcs") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = bulkStockNewText,
                                onValueChange = { bulkStockNewText = it.filter { c -> c.isDigit() }.take(8) },
                                label = { Text("Default Baru") },
                                placeholder = { Text("pcs") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Button(
                            onClick = {
                                onSaveStoresBulk(
                                    bulkChannel,
                                    bulkNamesText,
                                    parseLongInput(bulkStockRegText, 100_000_000L),
                                    parseLongInput(bulkStockNewText, 100_000_000L),
                                    parseLongInput(bulkTargetText, 1_000_000_000_000L)
                                ) {
                                    bulkNamesText = ""
                                    bulkTargetText = ""
                                    bulkStockRegText = ""
                                    bulkStockNewText = ""
                                    showBulkBox = false
                                }
                            },
                            enabled = !isSaving && bulkNamesText.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_bulk_stores_button")
                        ) {
                            Text(if (isSaving) "Mengimpor..." else "Simpan Semua Cabang")
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // List Header + Filter
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Daftar Toko (${filteredStores.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChannelFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = filterChannel == filter,
                            onClick = { filterChannel = filter },
                            label = { Text(if (filter == ChannelFilter.ALL) "Semua" else filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("store_filter_${filter.name}")
                        )
                    }
                }
            }

            if (filteredStores.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tidak ada toko pada filter channel ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredStores.forEach { store ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (store.active) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ChannelBadge(store.resolvedChannel)
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Text(
                                                text = "ID: ${store.id}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (!store.active) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                                            ) {
                                                Text(
                                                    text = "Nonaktif",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = store.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "Reg: ${formatNumber(store.resolvedInitialRegular)} · Baru: ${formatNumber(store.resolvedInitialNew)} (${formatNumber(store.totalInitialStock)} pcs)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (store.targetRevenue > 0L) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "Target: ${formatCompactRupiah(store.targetRevenue)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (store.spgName.isNotBlank() || store.city.isNotBlank()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            if (store.spgName.isNotBlank()) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Rounded.PersonOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(store.spgName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            if (store.city.isNotBlank()) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                                                    Spacer(modifier = Modifier.width(2.dp))
                                                    Text(store.city, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                    if (store.contactEmail.isNotBlank() || store.contactPhone.isNotBlank()) {
                                        val contactParts = listOfNotNull(
                                            store.contactEmail.takeIf { it.isNotBlank() },
                                            store.contactPhone.takeIf { it.isNotBlank() }
                                        ).joinToString(" · ")
                                        Text(
                                            text = contactParts,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row {
                                    IconButton(
                                        onClick = {
                                            editingId = store.id
                                            formChannel = store.resolvedChannel
                                            nameText = store.name
                                            spgText = store.spgName
                                            cityText = store.city
                                            stockRegText = if (store.resolvedInitialRegular > 0L) store.resolvedInitialRegular.toString() else ""
                                            stockNewText = if (store.resolvedInitialNew > 0L) store.resolvedInitialNew.toString() else ""
                                            stockEntryMode = "BOTH"
                                            targetRevText = if (store.targetRevenue > 0L) store.targetRevenue.toString() else ""
                                            targetQtyText = if (store.targetQty > 0L) store.targetQty.toString() else ""
                                            activeToggle = store.active
                                        },
                                        modifier = Modifier.testTag("edit_store_${store.id}")
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit toko ${store.name}", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { deleteTarget = store },
                                        modifier = Modifier.testTag("delete_store_${store.id}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Hapus toko ${store.name}",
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

    deleteTarget?.let { store ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus toko?") },
            text = {
                Text("Toko \"${store.name}\" (${store.resolvedChannel.displayName}) akan dihapus dari daftar. Riwayat penjualan harian yang sudah tercatat tidak akan terhapus.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteStore(store.id)
                        if (editingId == store.id) resetForm()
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
