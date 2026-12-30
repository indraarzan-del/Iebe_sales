package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SalesChannel
import com.example.data.StoreOutlet

@Composable
fun SingleStoreDropdownPicker(
    label: String,
    stores: List<StoreOutlet>,
    selectedStoreId: String,
    onSelectStore: (String) -> Unit,
    placeholder: String = "Pilih toko dari daftar...",
    testTagPrefix: String = "store_picker",
    modifier: Modifier = Modifier
) {
    var showDialog by remember { mutableStateOf(false) }
    val selectedStore = stores.firstOrNull { it.id == selectedStoreId }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(
                width = 1.dp,
                color = if (selectedStore != null) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = stores.isNotEmpty()) { showDialog = true }
                .testTag("${testTagPrefix}_trigger")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storefront,
                        contentDescription = null,
                        tint = if (selectedStore != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedStore?.name ?: placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selectedStore != null) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selectedStore != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (selectedStore != null) {
                            Text(
                                text = "${selectedStore.resolvedChannel.displayName} · ID: ${selectedStore.id}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = "Buka daftar toko",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showDialog) {
        var search by remember { mutableStateOf("") }
        var channelFilter by remember { mutableStateOf<SalesChannel?>(null) }
        val filtered = remember(stores, search, channelFilter) {
            val q = search.trim()
            stores.filter { s ->
                (channelFilter == null || s.resolvedChannel == channelFilter) &&
                    (q.isEmpty() ||
                        s.name.contains(q, ignoreCase = true) ||
                        s.id.contains(q, ignoreCase = true) ||
                        s.city.contains(q, ignoreCase = true))
            }
        }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(label.removeSuffix(" *"), fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it.take(50) },
                        placeholder = { Text("Cari nama toko / ID...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = if (search.isNotEmpty()) {
                            {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian")
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${testTagPrefix}_search")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = channelFilter == null,
                            onClick = { channelFilter = null },
                            label = { Text("Semua (${stores.size})") }
                        )
                        SalesChannel.entries.forEach { ch ->
                            val count = stores.count { it.resolvedChannel == ch }
                            if (count > 0) {
                                FilterChip(
                                    selected = channelFilter == ch,
                                    onClick = { channelFilter = if (channelFilter == ch) null else ch },
                                    label = { Text("${ch.displayName} ($count)") }
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (filtered.isEmpty()) {
                            Text(
                                text = "Tidak ada toko yang cocok dengan pencarian.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        } else {
                            filtered.forEach { store ->
                                val isSelected = store.id == selectedStoreId
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            onSelectStore(store.id)
                                            showDialog = false
                                        }
                                        .testTag("${testTagPrefix}_option_${store.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = store.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${store.resolvedChannel.displayName} · ID: ${store.id}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Terpilih",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) { Text("Tutup") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiStoreSelectionMenu(
    stores: List<StoreOutlet>,
    selectedStoreIds: Set<String>,
    onSelectedStoreIdsChange: (Set<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    var showMultiPickerDialog by remember { mutableStateOf(false) }
    val selectedStores = remember(stores, selectedStoreIds) {
        stores.filter { it.id in selectedStoreIds }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(
                width = 1.dp,
                color = if (selectedStores.isNotEmpty()) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = stores.isNotEmpty()) { showMultiPickerDialog = true }
                .testTag("multi_store_picker_trigger")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storefront,
                        contentDescription = null,
                        tint = if (selectedStores.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                selectedStores.isEmpty() -> "Pilih satu atau banyak cabang tujuan..."
                                selectedStores.size == 1 -> selectedStores.first().name
                                else -> "${selectedStores.size} Cabang Tujuan Terpilih"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selectedStores.isNotEmpty()) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedStores.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                selectedStores.isEmpty() -> "Ketuk untuk membuka menu pilihan toko (${stores.size} tersedia)"
                                selectedStores.size == 1 -> "${selectedStores.first().resolvedChannel.displayName} · ID: ${selectedStores.first().id}"
                                else -> selectedStores.take(3).joinToString(", ") { it.name } +
                                    if (selectedStores.size > 3) " +${selectedStores.size - 3} lainnya" else ""
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = "Buka menu pilihan cabang",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Quick selection strip (no typing ID/name required!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedStoreIds.size == stores.size && stores.isNotEmpty(),
                onClick = {
                    onSelectedStoreIdsChange(
                        if (selectedStoreIds.size == stores.size) emptySet()
                        else stores.map { it.id }.toSet()
                    )
                },
                label = { Text("Pilih Semua (${stores.size})") },
                modifier = Modifier.testTag("multi_store_select_all_chip")
            )
            SalesChannel.entries.forEach { ch ->
                val groupIds = stores.filter { it.resolvedChannel == ch }.map { it.id }.toSet()
                if (groupIds.isNotEmpty()) {
                    val allGroupSelected = groupIds.all { it in selectedStoreIds }
                    FilterChip(
                        selected = allGroupSelected,
                        onClick = {
                            onSelectedStoreIdsChange(
                                if (allGroupSelected) selectedStoreIds - groupIds
                                else selectedStoreIds + groupIds
                            )
                        },
                        label = { Text("${ch.displayName} (${groupIds.size})") },
                        modifier = Modifier.testTag("multi_store_group_${ch.name}")
                    )
                }
            }
            if (selectedStoreIds.isNotEmpty()) {
                FilterChip(
                    selected = false,
                    onClick = { onSelectedStoreIdsChange(emptySet()) },
                    label = { Text("Reset") },
                    modifier = Modifier.testTag("multi_store_reset_chip")
                )
            }
        }

        // Removable summary chips for selected stores
        if (selectedStores.isNotEmpty() && selectedStores.size <= 8) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                selectedStores.forEach { store ->
                    FilterChip(
                        selected = true,
                        onClick = { onSelectedStoreIdsChange(selectedStoreIds - store.id) },
                        label = { Text(store.name, maxLines = 1) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Hapus ${store.name}",
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        modifier = Modifier.testTag("movement_counterpart_${store.id}")
                    )
                }
            }
        }
    }

    if (showMultiPickerDialog) {
        var search by remember { mutableStateOf("") }
        var channelFilter by remember { mutableStateOf<SalesChannel?>(null) }
        var draftSelected by remember(selectedStoreIds) { mutableStateOf(selectedStoreIds) }
        val filtered = remember(stores, search, channelFilter) {
            val q = search.trim()
            stores.filter { s ->
                (channelFilter == null || s.resolvedChannel == channelFilter) &&
                    (q.isEmpty() ||
                        s.name.contains(q, ignoreCase = true) ||
                        s.id.contains(q, ignoreCase = true) ||
                        s.city.contains(q, ignoreCase = true))
            }
        }

        AlertDialog(
            onDismissRequest = { showMultiPickerDialog = false },
            title = {
                Text(
                    text = "Pilih Cabang Tujuan (${draftSelected.size})",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it.take(50) },
                        placeholder = { Text("Cari nama toko / kota / ID...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = if (search.isNotEmpty()) {
                            {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian")
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("multi_store_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = channelFilter == null,
                            onClick = { channelFilter = null },
                            label = { Text("Semua") }
                        )
                        SalesChannel.entries.forEach { ch ->
                            val count = stores.count { it.resolvedChannel == ch }
                            if (count > 0) {
                                FilterChip(
                                    selected = channelFilter == ch,
                                    onClick = { channelFilter = if (channelFilter == ch) null else ch },
                                    label = { Text("${ch.displayName} ($count)") }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                val ids = filtered.map { it.id }.toSet()
                                draftSelected = draftSelected + ids
                            },
                            modifier = Modifier.testTag("multi_store_dialog_select_visible")
                        ) {
                            Text("Centang Semua")
                        }
                        TextButton(
                            onClick = { draftSelected = emptySet() },
                            modifier = Modifier.testTag("multi_store_dialog_clear")
                        ) {
                            Text("Kosongkan")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (filtered.isEmpty()) {
                            Text(
                                text = "Tidak ada cabang yang cocok.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        } else {
                            filtered.forEach { store ->
                                val isChecked = store.id in draftSelected
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isChecked) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            draftSelected = if (isChecked) {
                                                draftSelected - store.id
                                            } else {
                                                draftSelected + store.id
                                            }
                                        }
                                        .testTag("multi_store_option_${store.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                draftSelected = if (checked) {
                                                    draftSelected + store.id
                                                } else {
                                                    draftSelected - store.id
                                                }
                                            }
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = store.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${store.resolvedChannel.displayName} · ID: ${store.id}",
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
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSelectedStoreIdsChange(draftSelected)
                        showMultiPickerDialog = false
                    },
                    modifier = Modifier.testTag("multi_store_confirm_button")
                ) {
                    Text("Gunakan (${draftSelected.size})")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMultiPickerDialog = false }) { Text("Batal") }
            }
        )
    }
}
