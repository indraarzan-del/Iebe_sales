package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DailySaleEntry
import com.example.data.FirestoreSyncState
import com.example.data.MonthlySheetRow
import com.example.data.SalesChannel
import com.example.data.StockMovement
import com.example.data.StoreOutlet
import com.example.data.UiState
import com.example.data.buildMonthlyRowsFromDailyEntries
import com.example.data.computeChannelTotals
import com.example.data.computeMonthlyAverage
import com.example.data.formatCompactRupiah
import com.example.data.formatNumber
import com.example.data.formatPercent
import com.example.data.formatRupiah
import com.example.data.monthShortName
import com.example.ui.components.EmptyIllustrationCard
import com.example.ui.components.FirestoreErrorBanner
import com.example.ui.components.FirestoreSyncStatusBadge
import com.example.ui.components.GrowthPill
import com.example.ui.components.StorePerformanceSection
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.abs
import androidx.compose.runtime.remember

@Composable
fun AnalyticsScreen(
    storesState: UiState<List<StoreOutlet>> = UiState.Success(emptyList()),
    stockMovementsState: UiState<List<StockMovement>> = UiState.Success(emptyList()),
    dailyState: UiState<List<DailySaleEntry>> = UiState.Success(emptyList()),
    syncState: FirestoreSyncState = FirestoreSyncState(),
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
    ) -> Unit)? = null,
    onRefreshData: () -> Unit = {}
) {
    val allStores = (storesState as? UiState.Success)?.data.orEmpty()
    val allMovements = (stockMovementsState as? UiState.Success)?.data.orEmpty()
    val allEntries = (dailyState as? UiState.Success)?.data.orEmpty()
    val allMonthlyRows = remember(allEntries) { buildMonthlyRowsFromDailyEntries(allEntries) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Analitik & Performa",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        FirestoreSyncStatusBadge(syncState = syncState)
                    }
                    Text(
                        text = "Performa toko (< 8 Jt), YoY RAMAYANA dkk & MoM MATAHARI (mulai Juni).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Interactive Store Performance & Actual Sales Summary Dashboard
            item {
                StorePerformanceSection(
                    stores = allStores,
                    entries = allEntries,
                    movements = allMovements,
                    onRefreshData = onRefreshData,
                    year = 2026,
                    isSaving = isSaving,
                    onSaveStore = onSaveStore
                )
            }

            val analyticsLoading = dailyState is UiState.Loading || storesState is UiState.Loading
            val analyticsError = (dailyState as? UiState.Error)?.message
                ?: (storesState as? UiState.Error)?.message
                ?: (stockMovementsState as? UiState.Error)?.message

            when {
                analyticsLoading -> {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                analyticsError != null -> {
                    item {
                        FirestoreErrorBanner(
                            title = "Gagal memuat analitik Firestore",
                            message = analyticsError,
                            onRetry = onRefreshData
                        )
                    }
                }
                else -> {
                    val ramayana = allMonthlyRows
                        .filter { it.resolvedChannel == SalesChannel.RAMAYANA }
                        .sortedBy { it.monthIndex }
                    val matahari = allMonthlyRows
                        .filter { it.resolvedChannel == SalesChannel.MATAHARI }
                        .sortedBy { it.monthIndex }

                    val ramTotals = computeChannelTotals(ramayana)
                    val matTotals = computeChannelTotals(matahari)
                    val hasAnyData = (ramTotals.rev2024 + ramTotals.rev2025 + ramTotals.rev2026 + ramTotals.rev2027 +
                        matTotals.rev2024 + matTotals.rev2025 + matTotals.rev2026 + matTotals.rev2027) > 0L

                    if (!hasAnyData) {
                        item {
                            EmptyIllustrationCard(
                                title = "Belum ada data analitik",
                                description = "Data analitik dan grafik pertumbuhan dihitung otomatis secara real-time dari koleksi penjualan harian & mutasi stok di Firebase Firestore.",
                                actionLabel = "Segarkan Koneksi",
                                onAction = onRefreshData,
                                modifier = Modifier.testTag("analytics_empty_card")
                            )
                        }
                    } else {
                        val peakRam = ramayana.filter { it.rev2026 > 0L }.maxByOrNull { it.rev2026 }
                        val avgRam = computeMonthlyAverage(ramayana).avgRev2026

                        // Head to head 2026 Summary
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ChannelSummaryTile(
                                    title = "RAMAYANA dkk",
                                    revenue = ramTotals.rev2026,
                                    qty = ramTotals.qty2026,
                                    growth = ramTotals.growth25To26,
                                    subtitle = "YoY 25/26",
                                    isPrimary = true,
                                    modifier = Modifier.weight(1f)
                                )
                                val matGrowthLaunch = run {
                                    val first = matahari.firstOrNull { it.rev2026 > 0L }?.rev2026 ?: 0L
                                    val last = matahari.lastOrNull { it.rev2026 > 0L }?.rev2026 ?: 0L
                                    if (first > 0L && last > 0L && first != last) {
                                        ((last - first).toDouble() / first.toDouble()) * 100.0
                                    } else null
                                }
                                ChannelSummaryTile(
                                    title = "MATAHARI",
                                    revenue = matTotals.rev2026,
                                    qty = matTotals.qty2026,
                                    growth = matGrowthLaunch,
                                    subtitle = "Total 2026",
                                    isPrimary = false,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Peak & Average Highlights
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Bulan Puncak 2026", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(peakRam?.monthName ?: "-", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "Rp ${formatCompactRupiah(peakRam?.rev2026 ?: 0L)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Rata-rata / Bulan", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text("RAMAYANA dkk", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "Rp ${formatCompactRupiah(avgRam)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        // RAMAYANA YoY % Diverging Bar Chart
                        item {
                            YoYDivergingChartCard(rows = ramayana)
                        }

                        // MATAHARI MoM Ramp-Up Line/Area Chart (strictly from June onward)
                        val matActive = matahari.filter { it.monthIndex >= 6L && it.rev2026 > 0L }
                        if (matActive.size >= 2) {
                            item {
                                MatahariTrendChartCard(rows = matActive)
                            }
                        }

                        // Desember Comparison Card (2024 vs 2025 vs 2026)
                        val desRam = ramayana.firstOrNull { it.monthIndex == 12L }
                        val desMat = matahari.firstOrNull { it.monthIndex == 12L }
                        if (desRam != null) {
                            item {
                                DecemberComparisonCard(
                                    desRam = desRam,
                                    desMatQty = desMat?.qty2026 ?: 0L,
                                    desMatRev = desMat?.rev2026 ?: 0L
                                )
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun ChannelSummaryTile(
    title: String,
    revenue: Long,
    qty: Long,
    growth: Double?,
    subtitle: String,
    isPrimary: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = if (isPrimary) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Rp ${formatCompactRupiah(revenue)}",
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
            Text(
                text = "${formatNumber(qty)} pcs · $subtitle",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            GrowthPill(growth = growth)
        }
    }
}

@Composable
private fun YoYDivergingChartCard(rows: List<MonthlySheetRow>) {
    val values = rows.map { it.growth25To26 ?: 0.0 }
    val maxAbs = (values.maxOfOrNull { abs(it) } ?: 10.0).coerceAtLeast(10.0)
    val posColor = MaterialTheme.colorScheme.primary
    val negColor = MaterialTheme.colorScheme.error
    val zeroColor = MaterialTheme.colorScheme.outline

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text("Pertumbuhan YoY 25/26 · RAMAYANA dkk", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Hijau = naik dibanding 2025 · Merah = turun (Des belum closing)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
            ) {
                val midY = size.height / 2f
                drawLine(
                    color = zeroColor.copy(alpha = 0.5f),
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 1.dp.toPx()
                )
                val slotW = size.width / values.size.coerceAtLeast(1)
                val barW = (slotW * 0.58f).coerceIn(6.dp.toPx(), 24.dp.toPx())
                values.forEachIndexed { idx, pct ->
                    val frac = (abs(pct) / maxAbs).toFloat().coerceIn(0f, 1f)
                    val barH = (midY * 0.88f * frac).coerceAtLeast(3.dp.toPx())
                    val left = idx * slotW + (slotW - barW) / 2f
                    val top = if (pct >= 0) midY - barH else midY
                    drawRoundRect(
                        color = if (pct >= 0) posColor else negColor,
                        topLeft = Offset(left, top),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                rows.forEach { row ->
                    Text(
                        text = monthShortName(row.monthIndex).take(1),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            val best = rows.maxByOrNull { it.growth25To26 ?: Double.NEGATIVE_INFINITY }
            if (best != null) {
                Text(
                    text = "Kenaikan tertinggi: ${best.monthName} (${formatPercent(best.growth25To26)})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun MatahariTrendChartCard(rows: List<MonthlySheetRow>) {
    val maxRev = (rows.maxOfOrNull { it.rev2026 } ?: 1L).coerceAtLeast(1L)
    val lineColor = MaterialTheme.colorScheme.secondary
    val fillTop = lineColor.copy(alpha = 0.28f)
    val fillBottom = lineColor.copy(alpha = 0.02f)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = lineColor, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Tren Pertumbuhan MATAHARI (MoM)", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = "Sejak mulai beroperasi Juni 2026 hingga Desember 2026",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                val points = rows.mapIndexed { idx, row ->
                    val x = if (rows.size == 1) size.width / 2f else idx * (size.width / (rows.size - 1))
                    val y = size.height - ((row.rev2026.toFloat() / maxRev.toFloat()) * size.height * 0.85f) - 8.dp.toPx()
                    Offset(x, y)
                }

                val areaPath = Path().apply {
                    moveTo(points.first().x, size.height)
                    points.forEach { lineTo(it.x, it.y) }
                    lineTo(points.last().x, size.height)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(listOf(fillTop, fillBottom))
                )

                val linePath = Path().apply {
                    points.forEachIndexed { idx, pt ->
                        if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                }
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                points.forEach { pt ->
                    drawCircle(color = lineColor, radius = 5.dp.toPx(), center = pt)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                rows.forEach { row ->
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(monthShortName(row.monthIndex), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Text(formatCompactRupiah(row.rev2026), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun DecemberComparisonCard(desRam: MonthlySheetRow, desMatQty: Long, desMatRev: Long) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Perbandingan Desember (2024–2026)", style = MaterialTheme.typography.titleMedium)
            DecRow("Des 2024 (RAMAYANA dkk)", desRam.qty2024, desRam.rev2024)
            DecRow("Des 2025 (RAMAYANA dkk)", desRam.qty2025, desRam.rev2025)
            DecRow("Des 2026 (RAMAYANA dkk · Berjalan)", desRam.qty2026, desRam.rev2026, highlight = true)
            DecRow("Des 2026 (Gabungan + MATAHARI)", desRam.qty2026 + desMatQty, desRam.rev2026 + desMatRev, highlight = true)
        }
    }
}

@Composable
private fun DecRow(label: String, qty: Long, rev: Long, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
                color = if (highlight) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text("${formatNumber(qty)} pcs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            text = formatRupiah(rev),
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )
    }
}
