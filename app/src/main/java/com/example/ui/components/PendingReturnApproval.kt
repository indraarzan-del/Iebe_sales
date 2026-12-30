package com.example.ui.components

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StockMovement
import com.example.data.formatDateDisplay
import com.example.data.formatNumber
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun PendingReturnApprovalBanner(
    pendingReturns: List<StockMovement>,
    isSaving: Boolean,
    canApprove: Boolean,
    onApproveOrRejectReturn: (StockMovement, Boolean, String, () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    if (pendingReturns.isEmpty()) return
    var selectedReturn by remember { mutableStateOf<StockMovement?>(null) }
    val totalQty = pendingReturns.sumOf { it.resolvedSentQty }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("pending_return_approval_banner")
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
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${pendingReturns.size} Retur Menunggu Persetujuan SPV",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "Total ${formatNumber(totalQty)} pcs menunggu verifikasi SPV / Owner.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            pendingReturns.take(4).forEach { mov ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${mov.storeName}${mov.resolvedReferenceNo.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val itemLabel = when {
                                mov.sku.isNotBlank() -> buildString {
                                    append(" · SKU: ${mov.sku}")
                                    if (mov.resolvedSizeLabel.isNotBlank()) append(" (${mov.resolvedSizeLabel})")
                                }
                                mov.productCategory.isNotBlank() -> " · ${mov.resolvedCategory.label}"
                                else -> ""
                            }
                            Text(
                                text = "${formatDateDisplay(mov.dateKey)}$itemLabel · ${formatNumber(mov.resolvedSentQty)} pcs",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (canApprove) {
                            Button(
                                onClick = { selectedReturn = mov },
                                enabled = !isSaving,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("review_return_button_${mov.id}")
                            ) {
                                Text("Tinjau SPV", maxLines = 1, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "Menunggu SPV",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedReturn?.let { target ->
        SpvReturnApprovalDialog(
            movement = target,
            isSaving = isSaving,
            onDismiss = { selectedReturn = null },
            onApprove = { note ->
                onApproveOrRejectReturn(target, true, note) {
                    selectedReturn = null
                }
            },
            onReject = { note ->
                onApproveOrRejectReturn(target, false, note) {
                    selectedReturn = null
                }
            }
        )
    }
}

@Composable
private fun SpvReturnApprovalDialog(
    movement: StockMovement,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit
) {
    var note by remember(movement.id) { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text("Persetujuan Retur SPV")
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
                            text = "No. SJ: ${movement.resolvedReferenceNo.ifBlank { "-" }}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold
                        )
                        Text("Asal: ${movement.storeName}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "Tujuan: ${movement.counterpartStoreName.ifBlank { "Gudang HO" }}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text("Tanggal: ${formatDateDisplay(movement.dateKey)}", style = MaterialTheme.typography.bodySmall)
                        val detailSummary = buildString {
                            if (movement.sku.isNotBlank()) {
                                append("SKU: ${movement.sku}")
                                if (movement.resolvedSizeLabel.isNotBlank()) {
                                    append(" (Size ${movement.resolvedSizeLabel})")
                                }
                                append(" · ")
                            } else if (movement.productCategory.isNotBlank()) {
                                append("${movement.resolvedCategory.label} · ${movement.resolvedBucket.shortLabel} · ")
                            }
                            append("${formatNumber(movement.resolvedSentQty)} pcs")
                        }
                        Text(
                            text = detailSummary,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = {
                        if (it.length <= 300) note = it
                        showError = false
                    },
                    label = { Text("Catatan SPV (wajib min 3 karakter jika tolak)") },
                    isError = showError,
                    supportingText = if (showError) {
                        { Text("Isi alasan penolakan minimal 3 karakter.") }
                    } else null,
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("spv_return_approval_note_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (note.trim().length < 3) {
                                showError = true
                            } else {
                                onReject(note)
                            }
                        },
                        enabled = !isSaving,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reject_return_spv_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tolak")
                    }

                    Button(
                        onClick = { onApprove(note) },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("approve_return_spv_button")
                    ) {
                        Icon(Icons.Rounded.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Setujui")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
