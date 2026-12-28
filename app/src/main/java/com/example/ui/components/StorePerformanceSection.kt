package com.example.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChannelFilter
import com.example.data.DailySaleEntry
import com.example.data.PERFORMANCE_LOW_THRESHOLD
import com.example.data.SalesChannel
import com.example.data.StockMovement
import com.example.data.StoreOutlet
import com.example.data.StorePerformanceIndicator
import com.example.data.StorePerformanceRow
import com.example.data.buildStorePerformanceCsvText
import com.example.data.computeStorePerformanceRows
import com.example.data.formatCompactRupiah
import com.example.data.formatNumber
import com.example.data.formatRupiah
import com.example.data.parseLongInput
import com.example.ui.theme.IndicatorOrange
import com.example.ui.theme.IndicatorOrangeContainer
import com.example.ui.theme.IndicatorRed
import com.example.ui.theme.IndicatorRedContainer
import com.example.ui.theme.IndicatorYellow
import com.example.ui.theme.IndicatorYellowContainer
import com.example.ui.theme.JetBrainsMonoFamily

private val PERF_COL_STORE = 148.dp
private val PERF_COL_STOCK = 82.dp
private val PERF_COL_TOTAL = 96.dp
private val PERF_COL_MONEY = 112.dp
private val PERF_COL_BADGE = 88.dp

@Composable
private fun indicatorForegroundColor(indicator: StorePerformanceIndicator): Color = when (indicator) {
    StorePerformanceIndicator.YELLOW -> IndicatorYellow
    StorePerformanceIndicator.ORANGE -> IndicatorOrange
    StorePerformanceIndicator.RED -> IndicatorRed
    StorePerformanceIndicator.NORMAL -> MaterialTheme.colorScheme.primary
}

@Composable
private fun indicatorContainerColor(indicator: StorePerformanceIndicator): Color = when (indicator) {
    StorePerformanceIndicator.YELLOW -> IndicatorYellowContainer
    StorePerformanceIndicator.ORANGE -> IndicatorOrangeContainer
    StorePerformanceIndicator.RED -> IndicatorRedContainer
    StorePerformanceIndicator.NORMAL -> MaterialTheme.colorScheme.primaryContainer
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorePerformanceSection(
    stores: List<StoreOutlet>,
    entries: List<DailySaleEntry>,
    movements: List<StockMovement>,
    onRefreshData: () -> Unit,
    year: Int = 2026,
    isSaving: Boolean = false,
    onSaveStore: ((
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
    ) -> Unit)? = null
) {
    val context = LocalContext.current
    var groupFilter by remember { mutableStateOf(ChannelFilter.ALL) }
    var indicatorFilter by remember { mutableStateOf<StorePerformanceIndicator?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedStoreRow by remember { mutableStateOf<StorePerformanceRow?>(null) }
    var editInitialStockTarget by remember { mutableStateOf<StoreOutlet?>(null) }
    var showFormulaCard by remember { mutableStateOf(false) }

    val allRows = remember(stores, entries, movements, year) {
        computeStorePerformanceRows(stores, entries, movements, year)
    }

    val groupRows = remember(allRows, groupFilter) {
        when (groupFilter) {
            ChannelFilter.ALL -> allRows
            ChannelFilter.RAMAYANA -> allRows.filter { it.store.resolvedChannel == SalesChannel.RAMAYANA }
            ChannelFilter.MATAHARI -> allRows.filter { it.store.resolvedChannel == SalesChannel.MATAHARI }
        }
    }

    val filteredRows = remember(groupRows, indicatorFilter, searchQuery) {
        val cleanQuery = searchQuery.trim()
        groupRows
            .let { list ->
                indicatorFilter?.let { target -> list.filter { it.indicator == target } } ?: list
            }
            .let { list ->
                if (cleanQuery.isEmpty()) list
                else list.filter {
                    it.store.name.contains(cleanQuery, ignoreCase = true) ||
                        it.store.id.contains(cleanQuery, ignoreCase = true) ||
                        it.store.city.contains(cleanQuery, ignoreCase = true)
                }
            }
    }

    // Ringkasan Penjualan Aktual metrics (computed strictly from Firestore daily_sales)
    val actualDesRev = groupRows.sumOf { it.decRevenue }
    val sameMonthPrevRev = groupRows.sumOf { it.sameMonthLastYearRevenue }
    val totalQuantityAll = groupRows.sumOf { it.totalQuantity }
    val totalStokRegulerAll = groupRows.sumOf { it.stokReguler }

    // Counts for < 8M summary
    val countDecBelow8M = groupRows.count { it.isCurrentMonthBelow8M }
    val countAvgBelow8M = groupRows.count { it.isAnnualAverageBelow8M }
    val countYellow = groupRows.count { it.indicator == StorePerformanceIndicator.YELLOW }
    val countOrange = groupRows.count { it.indicator == StorePerformanceIndicator.ORANGE }
    val countRed = groupRows.count { it.indicator == StorePerformanceIndicator.RED }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Dasbor Ringkasan Penjualan Aktual Card + Refresh & Export CSV
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("actual_sales_summary_card")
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
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Ringkasan Penjualan Aktual",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "Real-Time",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${groupFilter.label} · Des $year · Terhubung Langsung ke Firestore",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onRefreshData,
                            modifier = Modifier.testTag("perf_refresh_data_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh Data",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = {
                                val csv = buildStorePerformanceCsvText(
                                    rows = filteredRows,
                                    groupFilter = groupFilter,
                                    indicatorFilter = indicatorFilter,
                                    year = year
                                )
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Performa Toko ${groupFilter.label} $year")
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                                context.startActivity(Intent.createChooser(share, "Ekspor CSV Performa Toko"))
                            },
                            modifier = Modifier.testTag("perf_export_csv_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Ekspor CSV",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PerfSummaryMetric("Omzet Aktual", "Rp ${formatCompactRupiah(actualDesRev)}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    PerfSummaryMetric("Thn Lalu*", "Rp ${formatCompactRupiah(sameMonthPrevRev)}", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PerfSummaryMetric("Total Quantity", "${formatNumber(totalQuantityAll)} pcs", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    PerfSummaryMetric("Stok Reguler", "${formatNumber(totalStokRegulerAll)} pcs", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onRefreshData,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("perf_refresh_data_btn_full")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Refresh Data", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val csv = buildStorePerformanceCsvText(
                                rows = filteredRows,
                                groupFilter = groupFilter,
                                indicatorFilter = indicatorFilter,
                                year = year
                            )
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Performa Toko ${groupFilter.label} $year")
                                putExtra(Intent.EXTRA_TEXT, csv)
                            }
                            context.startActivity(Intent.createChooser(share, "Ekspor CSV Performa Toko"))
                        },
                        enabled = filteredRows.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("perf_export_csv_btn_full")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ekspor CSV", maxLines = 1)
                    }
                }
            }
        }

        // 2. Ringkasan Toko < 8 Juta
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("low_revenue_summary_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Ringkasan Toko < 8 Juta (${groupFilter.label})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PerfSummaryMetric(
                        label = "Omzet Des < 8 Jt",
                        value = "$countDecBelow8M / ${groupRows.size} toko",
                        accent = if (countDecBelow8M > 0) IndicatorOrange else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    PerfSummaryMetric(
                        label = "Rata² Thn < 8 Jt",
                        value = "$countAvgBelow8M / ${groupRows.size} toko",
                        accent = if (countAvgBelow8M > 0) IndicatorRed else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Indikator 3 bln terakhir (Okt–Des $year): 1× = Kuning ($countYellow) · 2× = Oranye ($countOrange) · 3× berturut = Merah ($countRed)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 3. Store Search + Combinable Group & Indicator Filters
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it.take(60) },
                label = { Text("Cari toko / cabang") },
                placeholder = { Text("Ketik nama, kota, atau ID toko...") },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian")
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("perf_store_search_input")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChannelFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = groupFilter == filter,
                        onClick = { groupFilter = filter },
                        label = { Text(filter.label, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("perf_group_${filter.name}")
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = indicatorFilter == null,
                    onClick = { indicatorFilter = null },
                    label = { Text("Semua Warna (${groupRows.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier.testTag("perf_color_ALL")
                )
                listOf(
                    Triple(StorePerformanceIndicator.YELLOW, "Kuning ($countYellow)", IndicatorYellow),
                    Triple(StorePerformanceIndicator.ORANGE, "Oranye ($countOrange)", IndicatorOrange),
                    Triple(StorePerformanceIndicator.RED, "Merah ($countRed)", IndicatorRed)
                ).forEach { (ind, label, dotColor) ->
                    FilterChip(
                        selected = indicatorFilter == ind,
                        onClick = { indicatorFilter = if (indicatorFilter == ind) null else ind },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        },
                        label = { Text(label, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = indicatorContainerColor(ind),
                            selectedLabelColor = dotColor
                        ),
                        modifier = Modifier.testTag("perf_color_${ind.name}")
                    )
                }
            }
        }

        // Warning banner when any branch has negative stock so Owner can inspect / adjust Stok Awal
        val negativeStockStoresCount = groupRows.count {
            it.stokSp < 0L || it.stok1H < 0L || it.stokCounter < 0L || it.barangBaru < 0L || it.totalQuantity < 0L
        }
        if (negativeStockStoresCount > 0) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("perf_negative_stock_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "$negativeStockStoresCount cabang memiliki sisa stok minus. Ketuk nama toko di tabel untuk memeriksa atau mengubah Stok Awal.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 4. Sticky-Left Tabel Performa Toko (Exact Column Order)
        if (filteredRows.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (allRows.isEmpty()) {
                        "Belum ada cabang aktif untuk ditampilkan di Tabel Performa Toko."
                    } else if (searchQuery.isNotBlank()) {
                        "Tidak ada toko yang cocok dengan \"$searchQuery\" dan filter yang dipilih."
                    } else {
                        "Tidak ada toko yang cocok dengan kombinasi filter grup & warna indikator."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            val hScroll = rememberScrollState()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("perf_store_table")
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    // Sticky Left Column: TOKO / CABANG
                    Column(modifier = Modifier.width(PERF_COL_STORE)) {
                        PerfHeaderCell("TOKO / CABANG", PERF_COL_STORE, TextAlign.Start)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        filteredRows.forEachIndexed { idx, row ->
                            val rowBg = if (idx % 2 == 1) {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            }
                            val dotColor = indicatorForegroundColor(row.indicator)
                            Box(
                                modifier = Modifier
                                    .width(PERF_COL_STORE)
                                    .height(50.dp)
                                    .background(rowBg)
                                    .clickable { selectedStoreRow = row }
                                    .padding(horizontal = 10.dp)
                                    .testTag("perf_row_${row.store.id}"),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Column {
                                        Text(
                                            text = row.store.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = row.store.resolvedChannel.shortName,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                        Box(
                            modifier = Modifier
                                .width(PERF_COL_STORE)
                                .height(46.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "GT (${filteredRows.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    // Scrollable Columns in Exact Requested Order:
                    // 1. Stok SP, 2. Stok 1H, 3. Stok Counter, 4. Barang Baru, 5. Total Quantity
                    // + Rata-rata Omset Bulanan (1 Thn), Omzet Des 26, Thn Lalu*, Indikator
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(hScroll)
                    ) {
                        Row {
                            PerfHeaderCell("STOK SP", PERF_COL_STOCK)
                            PerfHeaderCell("STOK 1H", PERF_COL_STOCK)
                            PerfHeaderCell("STOK COUNTER", PERF_COL_TOTAL)
                            PerfHeaderCell("BARANG BARU", PERF_COL_TOTAL)
                            PerfHeaderCell("TOTAL QTY", PERF_COL_TOTAL)
                            PerfHeaderCell("RATA²/BLN", PERF_COL_MONEY)
                            PerfHeaderCell("OMZET DES", PERF_COL_MONEY)
                            PerfHeaderCell("THN LALU*", PERF_COL_MONEY)
                            PerfHeaderCell("INDIKATOR", PERF_COL_BADGE, TextAlign.Center)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        filteredRows.forEachIndexed { idx, row ->
                            val rowBg = if (idx % 2 == 1) {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            }
                            Row(
                                modifier = Modifier
                                    .background(rowBg)
                                    .clickable { selectedStoreRow = row },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PerfNumCell(
                                    formatNumber(row.stokSp),
                                    PERF_COL_STOCK,
                                    color = if (row.stokSp < 0L) MaterialTheme.colorScheme.error else Color.Unspecified
                                )
                                PerfNumCell(
                                    formatNumber(row.stok1H),
                                    PERF_COL_STOCK,
                                    color = if (row.stok1H < 0L) MaterialTheme.colorScheme.error else Color.Unspecified
                                )
                                PerfNumCell(
                                    formatNumber(row.stokCounter),
                                    PERF_COL_TOTAL,
                                    color = if (row.stokCounter < 0L) MaterialTheme.colorScheme.error else Color.Unspecified
                                )
                                PerfNumCell(
                                    formatNumber(row.barangBaru),
                                    PERF_COL_TOTAL,
                                    color = if (row.barangBaru < 0L) MaterialTheme.colorScheme.error else Color.Unspecified
                                )
                                PerfNumCell(
                                    formatNumber(row.totalQuantity),
                                    PERF_COL_TOTAL,
                                    highlight = true,
                                    color = if (row.totalQuantity < 0L) MaterialTheme.colorScheme.error else Color.Unspecified
                                )
                                PerfNumCell(
                                    formatCompactRupiah(row.monthlyAverageRevenue),
                                    PERF_COL_MONEY,
                                    color = if (row.isAnnualAverageBelow8M) IndicatorOrange else MaterialTheme.colorScheme.onSurface
                                )
                                PerfNumCell(
                                    formatCompactRupiah(row.decRevenue),
                                    PERF_COL_MONEY,
                                    highlight = true,
                                    color = if (row.isCurrentMonthBelow8M) indicatorForegroundColor(row.indicator) else MaterialTheme.colorScheme.primary
                                )
                                PerfNumCell(
                                    if (row.sameMonthLastYearRevenue > 0L) formatCompactRupiah(row.sameMonthLastYearRevenue) else "-",
                                    PERF_COL_MONEY
                                )
                                Box(
                                    modifier = Modifier
                                        .width(PERF_COL_BADGE)
                                        .height(50.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = indicatorContainerColor(row.indicator)
                                    ) {
                                        Text(
                                            text = row.indicator.shortLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = indicatorForegroundColor(row.indicator),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }

                        // Grand Total (GT) Row
                        val gtSp = filteredRows.sumOf { it.stokSp }
                        val gt1H = filteredRows.sumOf { it.stok1H }
                        val gtCounter = filteredRows.sumOf { it.stokCounter }
                        val gtBaru = filteredRows.sumOf { it.barangBaru }
                        val gtTotalQty = filteredRows.sumOf { it.totalQuantity }
                        Row(
                            modifier = Modifier
                                .height(46.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PerfNumCell(formatNumber(gtSp), PERF_COL_STOCK, bold = true, color = if (gtSp < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer)
                            PerfNumCell(formatNumber(gt1H), PERF_COL_STOCK, bold = true, color = if (gt1H < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer)
                            PerfNumCell(formatNumber(gtCounter), PERF_COL_TOTAL, bold = true, color = if (gtCounter < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer)
                            PerfNumCell(formatNumber(gtBaru), PERF_COL_TOTAL, bold = true, color = if (gtBaru < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer)
                            PerfNumCell(formatNumber(gtTotalQty), PERF_COL_TOTAL, bold = true, color = if (gtTotalQty < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer)
                            PerfNumCell(formatCompactRupiah(filteredRows.sumOf { it.monthlyAverageRevenue }), PERF_COL_MONEY, bold = true, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            PerfNumCell(formatCompactRupiah(filteredRows.sumOf { it.decRevenue }), PERF_COL_MONEY, bold = true, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            PerfNumCell(formatCompactRupiah(filteredRows.sumOf { it.sameMonthLastYearRevenue }), PERF_COL_MONEY, bold = true, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Spacer(modifier = Modifier.width(PERF_COL_BADGE))
                        }
                    }
                }
            }
        }

        // 5. Verifikasi Formula & Referensi Integrasi Firestore / SJ
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("formula_verification_card")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showFormulaCard = !showFormulaCard }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Verifikasi Formula & Sumber Data Firestore",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Icon(
                        imageVector = if (showFormulaCard) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showFormulaCard) "Tutup detail formula" else "Buka detail formula",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AnimatedVisibility(visible = showFormulaCard) {
                    Column(
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FormulaLine("Bulan Sama Thn Lalu*", "Total penjualan Desember ${year - 1} langsung dari koleksi Firestore (daily_sales).")
                        FormulaLine("Stok Reguler", "Stok SP + Stok 1H + Stok Counter (sisa stok cabang aktif periode berjalan).")
                        FormulaLine("Total Quantity", "Stok Reguler + Barang Baru (sama dengan Total Stok di tab Rekap Stok).")
                        FormulaLine("Rata² Omset Bulanan", "Total omzet setahun ($year) ÷ 12 bulan.")
                        FormulaLine("Aturan Perbandingan", "RAMAYANA dkk = Year-over-Year (YoY) · MATAHARI = Month-over-Month (MoM mulai Juni $year).")
                        FormulaLine("Indikator < Rp 8 Jt", "3 bulan terakhir (Okt–Des $year): 1× Kuning · 2× Oranye · 3× berturut Merah.")
                        FormulaLine("Format Surat Jalan (Ref)", "SJ-PB-2612-001 · PT BAM · 27 Des 2026 · New Produk (Barang Baru) · 250 pcs.")
                        Text(
                            text = "Seluruh penjualan harian, mutasi gudang, dan stok cabang ditarik real-time dari Firebase Firestore. Ketuk toko pada tabel bila perlu menyesuaikan catatan Stok Awal.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    selectedStoreRow?.let { row ->
        val hasNeg = row.stokSp < 0L || row.stok1H < 0L || row.stokCounter < 0L || row.barangBaru < 0L || row.totalQuantity < 0L
        AlertDialog(
            onDismissRequest = { selectedStoreRow = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(row.store.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { selectedStoreRow = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${row.store.resolvedChannel.displayName} · Status: ${row.indicator.label}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = indicatorForegroundColor(row.indicator)
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FormulaLine(
                        "Stok Awal (Reg / Baru)",
                        "${formatNumber(row.store.resolvedInitialRegular)} / ${formatNumber(row.store.resolvedInitialNew)} pcs"
                    )
                    FormulaLine("Stok SP / 1H / Counter", "${formatNumber(row.stokSp)} / ${formatNumber(row.stok1H)} / ${formatNumber(row.stokCounter)}")
                    FormulaLine("Barang Baru", "${formatNumber(row.barangBaru)} pcs")
                    FormulaLine("Stok Reguler", "${formatNumber(row.stokReguler)} pcs")
                    FormulaLine("Total Quantity", "${formatNumber(row.totalQuantity)} pcs")
                    if (hasNeg) {
                        Text(
                            text = "Stok minus terdeteksi. Pastikan catatan Stok Awal Reguler & Barang Baru sudah terisi sesuai stok fisik awal periode.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FormulaLine("Okt $year", "${formatRupiah(row.octRevenue)}${if (row.octRevenue < PERFORMANCE_LOW_THRESHOLD) " (< 8 Jt)" else ""}")
                    FormulaLine("Nov $year", "${formatRupiah(row.novRevenue)}${if (row.novRevenue < PERFORMANCE_LOW_THRESHOLD) " (< 8 Jt)" else ""}")
                    FormulaLine("Des $year", "${formatRupiah(row.decRevenue)}${if (row.decRevenue < PERFORMANCE_LOW_THRESHOLD) " (< 8 Jt)" else ""}")
                    FormulaLine("Bulan Sama Thn Lalu*", formatRupiah(row.sameMonthLastYearRevenue))
                    FormulaLine("Rata² Omset/Bln ($year)", formatRupiah(row.monthlyAverageRevenue))
                }
            },
            confirmButton = {
                if (onSaveStore != null) {
                    Button(
                        onClick = {
                            editInitialStockTarget = row.store
                            selectedStoreRow = null
                        },
                        modifier = Modifier.testTag("perf_detail_edit_stok_awal_button")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit Stok Awal")
                    }
                } else {
                    TextButton(onClick = { selectedStoreRow = null }) { Text("Tutup") }
                }
            },
            dismissButton = if (onSaveStore != null) {
                {
                    TextButton(onClick = { selectedStoreRow = null }) { Text("Tutup") }
                }
            } else null
        )
    }

    editInitialStockTarget?.let { store ->
        if (onSaveStore != null) {
            var regText by remember(store.id) { mutableStateOf(store.resolvedInitialRegular.toString()) }
            var newText by remember(store.id) { mutableStateOf(store.resolvedInitialNew.toString()) }
            val parsedReg = parseLongInput(regText, 100_000_000L)
            val parsedNew = parseLongInput(newText, 100_000_000L)

            AlertDialog(
                onDismissRequest = { editInitialStockTarget = null },
                title = { Text("Edit Stok Awal · ${store.name}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Perbarui catatan Stok Awal di Firestore (ID: ${store.id}). Sisa stok pada Performa Toko, Rekap Stok, dan Dashboard langsung dihitung ulang.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = regText,
                            onValueChange = { regText = it.filter { c -> c.isDigit() }.take(8) },
                            label = { Text("Stok Awal Reguler / Counter (pcs)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("perf_edit_stock_reg_input")
                        )
                        OutlinedTextField(
                            value = newText,
                            onValueChange = { newText = it.filter { c -> c.isDigit() }.take(8) },
                            label = { Text("Stok Awal New Produk (pcs)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("perf_edit_stock_new_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onSaveStore(
                                store.id,
                                store.resolvedChannel,
                                store.name,
                                store.spgName,
                                store.city,
                                parsedReg,
                                parsedNew,
                                store.targetRevenue,
                                store.targetQty,
                                store.active,
                                ""
                            ) {
                                editInitialStockTarget = null
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("perf_save_edit_stock_button")
                    ) {
                        Text(if (isSaving) "Menyimpan..." else "Simpan Stok Awal")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editInitialStockTarget = null }) { Text("Batal") }
                }
            )
        }
    }
}

@Composable
private fun PerfSummaryMetric(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PerfHeaderCell(
    text: String,
    width: Dp,
    align: TextAlign = TextAlign.End
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(42.dp)
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 8.dp),
        contentAlignment = when (align) {
            TextAlign.Start -> Alignment.CenterStart
            TextAlign.Center -> Alignment.Center
            else -> Alignment.CenterEnd
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PerfNumCell(
    text: String,
    width: Dp,
    highlight: Boolean = false,
    bold: Boolean = false,
    color: Color = Color.Unspecified
) {
    val resolved = when {
        color != Color.Unspecified -> color
        highlight -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .width(width)
            .height(50.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp
            ),
            color = resolved,
            fontWeight = if (bold || highlight) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun FormulaLine(title: String, desc: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = desc,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}
