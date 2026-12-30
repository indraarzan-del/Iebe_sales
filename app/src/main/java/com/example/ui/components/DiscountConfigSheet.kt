package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.data.DiscountScheme
import com.example.data.formatDiscountLabel
import com.example.data.formatRupiah
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiscountConfigSheet(
    schemes: List<DiscountScheme>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSaveScheme: (
        existingId: String?,
        label: String,
        firstPct: Int,
        secondPct: Int,
        description: String,
        active: Boolean,
        sortOrder: Int,
        onDone: () -> Unit
    ) -> Unit,
    onToggleActive: (DiscountScheme, Boolean) -> Unit,
    onDeleteScheme: (DiscountScheme) -> Unit,
    onResetDefaults: (onDone: () -> Unit) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sortedSchemes = remember(schemes) {
        schemes.sortedWith(compareBy({ it.sortOrder }, { it.firstPct }, { it.secondPct }))
    }
    val activeCount = remember(sortedSchemes) { sortedSchemes.count { it.active } }

    var showForm by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var firstPctText by remember { mutableStateOf("25") }
    var useTiered by remember { mutableStateOf(false) }
    var secondPctText by remember { mutableStateOf("0") }
    var labelText by remember { mutableStateOf("") }
    var descriptionText by remember { mutableStateOf("") }
    var sortOrderText by remember { mutableStateOf("") }
    var activeInput by remember { mutableStateOf(true) }

    var deleteTarget by remember { mutableStateOf<DiscountScheme?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    fun resetFormState() {
        editingId = null
        firstPctText = "25"
        useTiered = false
        secondPctText = "0"
        labelText = ""
        descriptionText = ""
        sortOrderText = sortedSchemes.size.toString()
        activeInput = true
    }

    fun startEditScheme(scheme: DiscountScheme) {
        editingId = scheme.id
        firstPctText = scheme.firstPct.toString()
        useTiered = scheme.secondPct > 0
        secondPctText = scheme.secondPct.toString()
        labelText = scheme.label
        descriptionText = scheme.description
        sortOrderText = scheme.sortOrder.toString()
        activeInput = scheme.active
        showForm = true
    }

    val parsedFirst = firstPctText.toIntOrNull()?.coerceIn(0, 100) ?: 0
    val parsedSecond = if (useTiered) {
        secondPctText.toIntOrNull()?.coerceIn(0, 100) ?: 0
    } else {
        0
    }
    val autoLabel = formatDiscountLabel(parsedFirst, parsedSecond)
    val effectiveLabelPreview = labelText.trim().ifBlank { autoLabel }
    val previewScheme = DiscountScheme(
        id = editingId.orEmpty(),
        label = effectiveLabelPreview,
        firstPct = parsedFirst,
        secondPct = parsedSecond,
        active = activeInput
    )
    val samplePrice = 100_000L
    val sampleNet = previewScheme.netAmount(samplePrice)
    val effectivePercentRounded = (previewScheme.effectivePercent() * 10.0).roundToInt() / 10.0
    val effectivePercentLabel = if (effectivePercentRounded % 1.0 == 0.0) {
        "${effectivePercentRounded.toInt()}%"
    } else {
        "$effectivePercentRounded%"
    }
    val canSubmitForm = firstPctText.isNotBlank() &&
        (firstPctText.toIntOrNull() in 0..100) &&
        (!useTiered || (secondPctText.isNotBlank() && secondPctText.toIntOrNull() in 0..100))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalOffer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp).size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Konfigurasi Skema Diskon",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$activeCount dari ${sortedSchemes.size} skema aktif · Live ke kasir SPG",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_discount_config_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup konfigurasi diskon")
                }
            }

            // Quick Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (showForm && editingId == null) {
                            showForm = false
                        } else {
                            resetFormState()
                            showForm = true
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("discount_add_toggle_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (showForm && editingId == null) "Tutup Form" else "Tambah Skema",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("discount_reset_defaults_button")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset Default", maxLines = 1)
                }
            }

            // Collapsible Add / Edit Form
            if (showForm) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discount_form_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (editingId == null) "Tambah Skema Diskon Baru" else "Ubah Skema Diskon",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = {
                                    resetFormState()
                                    showForm = false
                                }
                            ) {
                                Text("Batal")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = firstPctText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(3)
                                    firstPctText = digits
                                },
                                label = { Text("Diskon 1 (%) *") },
                                placeholder = { Text("0–100") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                isError = firstPctText.isNotEmpty() && (firstPctText.toIntOrNull() !in 0..100),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("discount_first_pct_input")
                            )
                            if (useTiered) {
                                OutlinedTextField(
                                    value = secondPctText,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(3)
                                        secondPctText = digits
                                    },
                                    label = { Text("Diskon 2 (%)") },
                                    placeholder = { Text("0–100") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    isError = secondPctText.isNotEmpty() && (secondPctText.toIntOrNull() !in 0..100),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("discount_second_pct_input")
                                )
                            } else {
                                OutlinedTextField(
                                    value = sortOrderText,
                                    onValueChange = { raw ->
                                        sortOrderText = raw.filter { it.isDigit() }.take(3)
                                    },
                                    label = { Text("Urutan") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(0.75f)
                                        .testTag("discount_sort_order_input")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Checkbox(
                                    checked = useTiered,
                                    onCheckedChange = { checked ->
                                        useTiered = checked
                                        if (!checked) secondPctText = "0"
                                        else if (secondPctText == "0" || secondPctText.isBlank()) secondPctText = "20"
                                    },
                                    modifier = Modifier.testTag("discount_tiered_checkbox")
                                )
                                Text(
                                    text = "Diskon bertingkat (A+B%)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (useTiered) {
                                OutlinedTextField(
                                    value = sortOrderText,
                                    onValueChange = { raw ->
                                        sortOrderText = raw.filter { it.isDigit() }.take(3)
                                    },
                                    label = { Text("Urutan") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .width(92.dp)
                                        .testTag("discount_sort_order_input")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = labelText,
                            onValueChange = { if (it.length <= 24) labelText = it },
                            label = { Text("Label Tombol (Opsional)") },
                            placeholder = { Text("Otomatis: $autoLabel") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("discount_label_input")
                        )

                        OutlinedTextField(
                            value = descriptionText,
                            onValueChange = { if (it.length <= 120) descriptionText = it },
                            label = { Text("Keterangan Aturan Diskon") },
                            placeholder = { Text("Contoh: Promo akhir pekan atau Clearance Sale") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("discount_description_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Aktifkan di Layar Input Kasir SPG",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "SPG hanya bisa memilih skema yang berstatus aktif",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = activeInput,
                                onCheckedChange = { activeInput = it },
                                modifier = Modifier.testTag("discount_active_switch")
                            )
                        }

                        // Live Calculation Preview Box
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Simulasi Harga Bandrol ${formatRupiah(samplePrice)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$effectiveLabelPreview (efektif $effectivePercentLabel)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = formatRupiah(sampleNet),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                val parsedSort = sortOrderText.toIntOrNull()?.coerceIn(0, 999) ?: sortedSchemes.size
                                onSaveScheme(
                                    editingId,
                                    effectiveLabelPreview,
                                    parsedFirst,
                                    parsedSecond,
                                    descriptionText.trim(),
                                    activeInput,
                                    parsedSort
                                ) {
                                    resetFormState()
                                    showForm = false
                                }
                            },
                            enabled = !isSaving && canSubmitForm,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("discount_save_button")
                        ) {
                            Text(
                                text = when {
                                    isSaving -> "Menyimpan..."
                                    editingId != null -> "Simpan Perubahan Diskon"
                                    else -> "Simpan Skema Baru"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            Text(
                text = "Daftar Aturan Diskon (${sortedSchemes.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            sortedSchemes.forEach { scheme ->
                val effRounded = (scheme.effectivePercent() * 10.0).roundToInt() / 10.0
                val effText = if (effRounded % 1.0 == 0.0) "${effRounded.toInt()}%" else "$effRounded%"
                val isLastActive = scheme.active && activeCount <= 1

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (scheme.active) {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (scheme.active) {
                            MaterialTheme.colorScheme.outlineVariant
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discount_scheme_card_${scheme.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (scheme.firstPct == 0 && scheme.secondPct == 0) {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    }
                                ) {
                                    Text(
                                        text = scheme.label.ifBlank { formatDiscountLabel(scheme.firstPct, scheme.secondPct) },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (scheme.firstPct == 0 && scheme.secondPct == 0) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                ) {
                                    Text(
                                        text = "Efektif $effText",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                                if (scheme.isDefault) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Text(
                                            text = "Default",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                if (!scheme.active) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = "Nonaktif",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            if (scheme.description.isNotBlank()) {
                                Text(
                                    text = scheme.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Rp 100.000 → ${formatRupiah(scheme.netAmount(100_000L))} · Urutan #${scheme.sortOrder + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = scheme.active,
                                onCheckedChange = { checked ->
                                    if (!isSaving && (checked || !isLastActive)) {
                                        onToggleActive(scheme, checked)
                                    }
                                },
                                enabled = !isSaving && (!scheme.active || !isLastActive),
                                modifier = Modifier.testTag("toggle_discount_${scheme.id}")
                            )
                            IconButton(
                                onClick = { startEditScheme(scheme) },
                                enabled = !isSaving,
                                modifier = Modifier.testTag("edit_discount_${scheme.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit skema diskon ${scheme.label}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { deleteTarget = scheme },
                                enabled = !isSaving && !isLastActive,
                                modifier = Modifier.testTag("delete_discount_${scheme.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Hapus skema diskon ${scheme.label}",
                                    tint = if (isLastActive) {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus skema diskon \"${target.label}\"?") },
            text = {
                Text("Skema diskon ini akan dihapus dari pilihan kasir SPG. Entri penjualan yang sudah tersimpan sebelumnya tetap aman.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteScheme(target)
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

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset ke 7 skema diskon bawaan?") },
            text = {
                Text("Semua skema diskon kustom akan diganti dengan daftar standar (Normal, 20%, 30%, 50%, 60%, 10+20%, 50+20%).")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetDefaults {
                            resetFormState()
                            showForm = false
                        }
                        showResetConfirm = false
                    }
                ) { Text("Reset Default") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Batal") }
            }
        )
    }
}
