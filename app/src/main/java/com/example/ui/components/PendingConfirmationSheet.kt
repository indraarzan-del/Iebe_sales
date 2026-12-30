package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.WarningAmber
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
import com.example.data.MovementStatus
import com.example.data.StockMovement
import com.example.data.formatDateDisplay
import com.example.data.formatNumber
import com.example.data.parseLongInput
import com.example.data.splitSjAndNote
import com.example.ui.theme.JetBrainsMonoFamily

private enum class ConfirmationEditMode {
    NONE,
    DISPUTED,
    REJECTED
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingConfirmationSheet(
    pendingMovements: List<StockMovement>,
    filterStoreId: String = "",
    filterStoreName: String = "",
    isSaving: Boolean,
    readOnly: Boolean = false,
    onClearStoreFilter: () -> Unit = {},
    onConfirmShipment: (
        movement: StockMovement,
        targetStatus: MovementStatus,
        quantityReceived: Long,
        confirmationNote: String,
        onDone: () -> Unit
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scopedList = remember(pendingMovements, filterStoreId) {
        if (filterStoreId.isNotBlank()) {
            pendingMovements.filter { it.storeId == filterStoreId }
        } else {
            pendingMovements
        }
    }
    val totalPendingQty = scopedList.sumOf { it.resolvedSentQty }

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
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.LocalShipping,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (readOnly) "Pantau Kiriman PENDING" else "Konfirmasi Terima Barang",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                readOnly && filterStoreName.isNotBlank() ->
                                    "Cabang: $filterStoreName · ${scopedList.size} kiriman PENDING"
                                readOnly ->
                                    "${scopedList.size} kiriman masuk menunggu konfirmasi SPG"
                                filterStoreName.isNotBlank() ->
                                    "Cabang: $filterStoreName · ${scopedList.size} kiriman PENDING"
                                else ->
                                    "${scopedList.size} kiriman masuk menunggu konfirmasi SPG"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_pending_confirmation_sheet")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup konfirmasi barang")
                }
            }

            // Filter reset chip if scoped to single store while other stores also have pending
            if (filterStoreId.isNotBlank() && pendingMovements.size > scopedList.size) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Menampilkan ${scopedList.size} dari ${pendingMovements.size} total kiriman",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onClearStoreFilter,
                            modifier = Modifier.testTag("pending_show_all_stores_button")
                        ) {
                            Text("Lihat Semua")
                        }
                    }
                }
            }

            // Summary Banner
            if (scopedList.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Total Menunggu: ${scopedList.size} Surat Jalan (${formatNumber(totalPendingQty)} pcs)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = if (readOnly) {
                                    "Mode pantau gudang/owner. Konfirmasi penerimaan dilakukan oleh SPG cabang."
                                } else {
                                    "Stok cabang baru bertambah setelah Anda menekan Konfirmasi Terima."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (scopedList.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Semua kiriman masuk sudah dikonfirmasi",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tidak ada pengiriman berstatus PENDING saat ini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("pending_empty_close_button")
                        ) {
                            Text("Tutup")
                        }
                    }
                }
            } else {
                scopedList.forEach { mov ->
                    PendingShipmentItemCard(
                        movement = mov,
                        isSaving = isSaving,
                        readOnly = readOnly,
                        onConfirmShipment = onConfirmShipment
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingShipmentItemCard(
    movement: StockMovement,
    isSaving: Boolean,
    readOnly: Boolean = false,
    onConfirmShipment: (
        movement: StockMovement,
        targetStatus: MovementStatus,
        quantityReceived: Long,
        confirmationNote: String,
        onDone: () -> Unit
    ) -> Unit
) {
    var editMode by remember(movement.id) { mutableStateOf(ConfirmationEditMode.NONE) }
    var receivedQtyText by remember(movement.id) { mutableStateOf("") }
    var noteInput by remember(movement.id) { mutableStateOf("") }

    val (sjNo, extraNote) = splitSjAndNote(movement.note)
    val effectiveSj = movement.referenceNo.ifBlank { sjNo }
    val senderName = movement.counterpartStoreName.ifBlank { "Gudang HO" }
    val senderEmail = movement.sentBy.ifBlank { movement.submittedByEmail }
    val sentQty = movement.resolvedSentQty

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pending_item_card_${movement.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Store + PENDING badge + Sent Qty
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "PENDING",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (effectiveSj.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = effectiveSj,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${movement.storeName} (${movement.storeId})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("Dari: $senderName")
                            append(" · Tgl ${formatDateDisplay(movement.dateKey)}")
                            if (movement.sku.isNotBlank()) {
                                append(" · SKU: ${movement.sku}")
                            }
                            if (movement.resolvedSizeLabel.isNotBlank()) {
                                append(" · Size: ${movement.resolvedSizeLabel}")
                            }
                            if (!readOnly && movement.productCategory.isNotBlank()) {
                                append(" · ${movement.resolvedCategory.label}")
                            }
                            if (!readOnly && movement.stockBucket.isNotBlank()) {
                                append(" · ${movement.resolvedBucket.shortLabel}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (senderEmail.isNotBlank()) {
                        Text(
                            text = "Dikirim oleh: $senderEmail",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                        )
                    }
                    if (extraNote.isNotBlank()) {
                        Text(
                            text = "Catatan kirim: $extraNote",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Dikirim",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${formatNumber(sentQty)} pcs",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            if (readOnly) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Menunggu konfirmasi penerimaan oleh SPG cabang.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            } else {
            // Primary Action Buttons
            Button(
                onClick = {
                    onConfirmShipment(
                        movement,
                        MovementStatus.CONFIRMED,
                        sentQty,
                        ""
                    ) {
                        editMode = ConfirmationEditMode.NONE
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("confirm_full_${movement.id}")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isSaving) "Memproses..." else "Terima Sesuai (${formatNumber(sentQty)} pcs)",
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
                        editMode = if (editMode == ConfirmationEditMode.DISPUTED) {
                            ConfirmationEditMode.NONE
                        } else {
                            receivedQtyText = ""
                            noteInput = ""
                            ConfirmationEditMode.DISPUTED
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("confirm_disputed_toggle_${movement.id}")
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sebagian / Selisih", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = {
                        editMode = if (editMode == ConfirmationEditMode.REJECTED) {
                            ConfirmationEditMode.NONE
                        } else {
                            noteInput = ""
                            ConfirmationEditMode.REJECTED
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .height(48.dp)
                        .testTag("confirm_reject_toggle_${movement.id}")
                ) {
                    Icon(Icons.Rounded.ReportProblem, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Tolak Kiriman", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // Inline form for DISPUTED or REJECTED
            AnimatedVisibility(visible = editMode != ConfirmationEditMode.NONE) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(
                        1.dp,
                        if (editMode == ConfirmationEditMode.REJECTED) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (editMode == ConfirmationEditMode.DISPUTED) {
                            val parsedActual = parseLongInput(receivedQtyText, 10_000_000L)
                            val validQty = parsedActual >= 1L && parsedActual != sentQty
                            val validNote = noteInput.trim().length >= 3

                            Text(
                                text = "Terima Sebagian / Selisih",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            OutlinedTextField(
                                value = receivedQtyText,
                                onValueChange = { receivedQtyText = it.filter { c -> c.isDigit() }.take(7) },
                                label = { Text("Jumlah Aktual Diterima (pcs) *") },
                                placeholder = { Text("Contoh: ${(sentQty - 1L).coerceAtLeast(1L)}") },
                                supportingText = {
                                    Text(
                                        text = when {
                                            receivedQtyText.isBlank() -> "Jumlah dikirim: ${formatNumber(sentQty)} pcs"
                                            parsedActual == sentQty -> "Jumlah sama dengan kiriman, gunakan tombol Terima Sesuai"
                                            parsedActual < 1L -> "Minimal 1 pcs (untuk 0 pcs gunakan Tolak Kiriman)"
                                            else -> "Selisih ${formatNumber(kotlin.math.abs(sentQty - parsedActual))} pcs dari kiriman"
                                        }
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("disputed_qty_input_${movement.id}")
                            )
                            OutlinedTextField(
                                value = noteInput,
                                onValueChange = { if (it.length <= 280) noteInput = it },
                                label = { Text("Alasan Selisih / Barang Rusak *") },
                                placeholder = { Text("Contoh: Kurang 2 pcs saat hitung fisik / dus penyok") },
                                singleLine = false,
                                maxLines = 3,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("disputed_note_input_${movement.id}")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { editMode = ConfirmationEditMode.NONE },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Batal")
                                }
                                Button(
                                    onClick = {
                                        onConfirmShipment(
                                            movement,
                                            MovementStatus.DISPUTED,
                                            parsedActual,
                                            noteInput.trim()
                                        ) {
                                            editMode = ConfirmationEditMode.NONE
                                        }
                                    },
                                    enabled = !isSaving && validQty && validNote,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary
                                    ),
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .height(48.dp)
                                        .testTag("confirm_disputed_submit_${movement.id}")
                                ) {
                                    Text("Simpan Selisih", fontWeight = FontWeight.Bold)
                                }
                            }
                        } else if (editMode == ConfirmationEditMode.REJECTED) {
                            val validNote = noteInput.trim().length >= 3
                            Text(
                                text = "Tolak Kiriman / Salah Kirim",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "Stok cabang tidak akan bertambah (0 pcs) dan Admin/Gudang akan mendapat peringatan penolakan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = noteInput,
                                onValueChange = { if (it.length <= 280) noteInput = it },
                                label = { Text("Alasan Penolakan *") },
                                placeholder = { Text("Contoh: Barang salah kirim ke toko ini / batal kirim") },
                                singleLine = false,
                                maxLines = 3,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reject_note_input_${movement.id}")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { editMode = ConfirmationEditMode.NONE },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Batal")
                                }
                                Button(
                                    onClick = {
                                        onConfirmShipment(
                                            movement,
                                            MovementStatus.REJECTED,
                                            0L,
                                            noteInput.trim()
                                        ) {
                                            editMode = ConfirmationEditMode.NONE
                                        }
                                    },
                                    enabled = !isSaving && validNote,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .height(48.dp)
                                        .testTag("confirm_reject_submit_${movement.id}")
                                ) {
                                    Text("Konfirmasi Tolak", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}
