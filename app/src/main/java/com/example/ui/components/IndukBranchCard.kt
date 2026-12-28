package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChannelFilter
import com.example.data.DailySaleEntry
import com.example.data.MovementType
import com.example.data.SalesChannel
import com.example.data.StockMovement
import com.example.data.StoreOutlet
import com.example.data.computeStoreStockSnapshot
import com.example.data.formatCompactRupiah
import com.example.data.formatNumber
import com.example.data.formatRupiah
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun IndukChannelBranchesSection(
    channelFilter: ChannelFilter,
    selectedYear: Int,
    stores: List<StoreOutlet>,
    entries: List<DailySaleEntry>,
    movements: List<StockMovement>,
    ramayanaYearRev: Long,
    matahariYearRev: Long,
    onSelectChannelFilter: (ChannelFilter) -> Unit,
    onOpenDailyForStore: (StoreOutlet) -> Unit,
    onOpenMovementForStore: (StoreOutlet, MovementType) -> Unit,
    onManageBranches: (SalesChannel) -> Unit,
    onOpenPendingForStore: (StoreOutlet) -> Unit = {},
    isOwner: Boolean = true
) {
    val activeStores = stores.filter { it.active }
    val ramayanaBranches = activeStores
        .filter { it.resolvedChannel == SalesChannel.RAMAYANA }
        .sortedBy { it.name.lowercase() }
    val matahariBranches = activeStores
        .filter { it.resolvedChannel == SalesChannel.MATAHARI }
        .sortedBy { it.name.lowercase() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isOwner) "Induk Dashboard & Cabang" else "Cabang RAMAYANA dkk",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = if (isOwner) {
                        "Pemantauan stok & performa cabang RAMAYANA dkk / MATAHARI"
                    } else {
                        "Daftar cabang RAMAYANA dkk · Input penjualan, terima barang & mutasi"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!isOwner) {
            // SPG / SPV Mode: Render RAMAYANA dkk branch cards directly (no Induk wrapper)
            val branchSnapshots = ramayanaBranches.map { computeStoreStockSnapshot(it, entries, movements) }
            val totalRemReg = branchSnapshots.sumOf { it.remainingReg }
            val totalRemNew = branchSnapshots.sumOf { it.remainingNew }
            val soldQty = branchSnapshots.sumOf { it.soldTotal }
            val totalEndStock = branchSnapshots.sumOf { it.remainingTotal }

            if (ramayanaBranches.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Ringkasan Stok Cabang (${ramayanaBranches.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Akhir: ${formatNumber(totalEndStock)} pcs",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                fontWeight = FontWeight.Bold,
                                color = if (totalEndStock < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MiniSummaryStat("Sisa Reg", formatNumber(totalRemReg), Modifier.weight(1f))
                            MiniSummaryStat("Sisa Baru", formatNumber(totalRemNew), Modifier.weight(1f))
                            MiniSummaryStat("Terjual", formatNumber(soldQty), Modifier.weight(1f))
                        }
                    }
                }
            }

            if (branchSnapshots.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Belum ada cabang RAMAYANA dkk yang tersedia.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                branchSnapshots.forEach { snap ->
                    BranchCardItem(
                        snap = snap,
                        isRamayana = true,
                        isOwner = false,
                        onOpenDailyForStore = onOpenDailyForStore,
                        onOpenMovementForStore = onOpenMovementForStore,
                        onOpenPendingForStore = onOpenPendingForStore
                    )
                }
            }
        } else {
            // Owner Mode: Dual Induk Dashboard & Cabang (read-only stock summaries)
            IndukChannelCard(
                channel = SalesChannel.RAMAYANA,
                year = selectedYear,
                yearRevenue = ramayanaYearRev,
                branches = ramayanaBranches,
                entries = entries,
                movements = movements,
                expanded = channelFilter == ChannelFilter.RAMAYANA,
                onToggleExpand = {
                    onSelectChannelFilter(
                        if (channelFilter == ChannelFilter.RAMAYANA) ChannelFilter.ALL
                        else ChannelFilter.RAMAYANA
                    )
                },
                onOpenDailyForStore = onOpenDailyForStore,
                onOpenMovementForStore = onOpenMovementForStore,
                onAddBranch = { onManageBranches(SalesChannel.RAMAYANA) },
                onOpenPendingForStore = onOpenPendingForStore,
                isOwner = true
            )

            IndukChannelCard(
                channel = SalesChannel.MATAHARI,
                year = selectedYear,
                yearRevenue = matahariYearRev,
                branches = matahariBranches,
                entries = entries,
                movements = movements,
                expanded = channelFilter == ChannelFilter.MATAHARI,
                onToggleExpand = {
                    onSelectChannelFilter(
                        if (channelFilter == ChannelFilter.MATAHARI) ChannelFilter.ALL
                        else ChannelFilter.MATAHARI
                    )
                },
                onOpenDailyForStore = onOpenDailyForStore,
                onOpenMovementForStore = onOpenMovementForStore,
                onAddBranch = { onManageBranches(SalesChannel.MATAHARI) },
                onOpenPendingForStore = onOpenPendingForStore,
                isOwner = true
            )
        }
    }
}

@Composable
private fun IndukChannelCard(
    channel: SalesChannel,
    year: Int,
    yearRevenue: Long,
    branches: List<StoreOutlet>,
    entries: List<DailySaleEntry>,
    movements: List<StockMovement>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenDailyForStore: (StoreOutlet) -> Unit,
    onOpenMovementForStore: (StoreOutlet, MovementType) -> Unit,
    onAddBranch: () -> Unit,
    onOpenPendingForStore: (StoreOutlet) -> Unit = {},
    isOwner: Boolean = true
) {
    val isRamayana = channel == SalesChannel.RAMAYANA
    val accentBg = if (isRamayana) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val accentFg = if (isRamayana) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val borderColor = if (expanded) {
        if (isRamayana) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    val branchSnapshots = branches.map { computeStoreStockSnapshot(it, entries, movements) }
    val totalRemReg = branchSnapshots.sumOf { it.remainingReg }
    val totalRemNew = branchSnapshots.sumOf { it.remainingNew }
    val soldQty = branchSnapshots.sumOf { it.soldTotal }
    val soldRev = branchSnapshots.sumOf { it.soldRev }
    val totalEndStock = branchSnapshots.sumOf { it.remainingTotal }
    val totalTarget = branches.sumOf { it.targetRevenue }
    val totalPendingCount = branchSnapshots.sumOf { it.pendingIncomingCount }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(if (expanded) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("induk_card_${channel.name}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Clickable Induk Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accentBg,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Business,
                        contentDescription = null,
                        tint = accentFg,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = channel.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accentBg.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "INDUK",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentFg,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                        if (totalPendingCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "$totalPendingCount PENDING",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${branches.size} toko cabang · Omzet $year: Rp ${formatCompactRupiah(yearRevenue)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                    contentDescription = if (expanded) "Tutup cabang ${channel.displayName}" else "Buka cabang ${channel.displayName}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Expanded Branch List Inside Induk
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Induk Aggregate Summary Strip
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accentBg.copy(alpha = 0.32f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Ringkasan Stok Induk",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accentFg
                                )
                                Text(
                                    text = "Akhir: ${formatNumber(totalEndStock)} pcs",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = if (totalEndStock < 0L) MaterialTheme.colorScheme.error else accentFg
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MiniSummaryStat("Sisa Reg", "${formatNumber(totalRemReg)}", Modifier.weight(1f))
                                MiniSummaryStat("Sisa Baru", "${formatNumber(totalRemNew)}", Modifier.weight(1f))
                                MiniSummaryStat("Terjual", "${formatNumber(soldQty)}", Modifier.weight(1f))
                            }
                            if (isOwner && totalTarget > 0L) {
                                val pct = (soldRev.toFloat() / totalTarget.toFloat()).coerceIn(0f, 1f)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Aktual vs Target Cabang",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${formatCompactRupiah(soldRev)} / ${formatCompactRupiah(totalTarget)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { pct },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = if (isRamayana) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }
                    }

                    // Branch list
                    if (branches.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Belum ada cabang di dalam ${channel.displayName} pada data sinkronisasi saat ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        branchSnapshots.forEach { snap ->
                            BranchCardItem(
                                snap = snap,
                                isRamayana = isRamayana,
                                isOwner = isOwner,
                                onOpenDailyForStore = onOpenDailyForStore,
                                onOpenMovementForStore = onOpenMovementForStore,
                                onOpenPendingForStore = onOpenPendingForStore
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BranchCardItem(
    snap: com.example.data.StoreStockSnapshot,
    isRamayana: Boolean,
    isOwner: Boolean,
    onOpenDailyForStore: (StoreOutlet) -> Unit,
    onOpenMovementForStore: (StoreOutlet, MovementType) -> Unit,
    onOpenPendingForStore: (StoreOutlet) -> Unit
) {
    val branch = snap.store
    val bSoldRev = snap.soldRev
    val bRemReg = snap.remainingReg
    val bRemNew = snap.remainingNew
    val bEnd = snap.remainingTotal
    val accentBg = if (isRamayana) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val accentFg = if (isRamayana) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (!isOwner) Modifier.clickable { onOpenDailyForStore(branch) } else Modifier)
            .testTag("branch_row_${branch.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Storefront,
                    contentDescription = null,
                    tint = if (isRamayana) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = branch.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (branch.spgName.isNotBlank() || branch.city.isNotBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (branch.spgName.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.PersonOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(branch.spgName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (branch.city.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(branch.city, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                Text(
                    text = if (isOwner) formatRupiah(bSoldRev) else "${formatNumber(snap.soldTotal)} pcs",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Stock split (live remaining after sales, transfer & return)
            Text(
                text = "Sisa Reg: ${formatNumber(bRemReg)} · Baru: ${formatNumber(bRemNew)} · Akhir: ${formatNumber(bEnd)} pcs",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = if (bRemReg < 0L || bRemNew < 0L || bEnd < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (snap.pendingIncomingCount > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("branch_pending_badge_${branch.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${snap.pendingIncomingCount} Kiriman PENDING",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "+${formatNumber(snap.pendingIncomingQty)} pcs",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (!isOwner) {
                            Button(
                                onClick = { onOpenPendingForStore(branch) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("branch_confirm_pending_btn_${branch.id}")
                            ) {
                                Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Konfirmasi Terima (${snap.pendingIncomingCount})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (isOwner && branch.targetRevenue > 0L) {
                val frac = (bSoldRev.toFloat() / branch.targetRevenue.toFloat()).coerceIn(0f, 1f)
                val pctNum = (bSoldRev.toDouble() / branch.targetRevenue.toDouble()) * 100.0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = if (isRamayana) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        strokeCap = StrokeCap.Round
                    )
                    Text(
                        text = "Tgt ${formatCompactRupiah(branch.targetRevenue)} (${String.format("%.0f", pctNum)}%)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Operational actions strictly in SPG/SPV mode (Owner branch cards are read-only)
            if (!isOwner) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenMovementForStore(branch, MovementType.IN_NEW) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("branch_receive_btn_${branch.id}")
                        ) {
                            Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Terima Gudang", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onOpenMovementForStore(branch, MovementType.TRANSFER_OUT) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("branch_movement_btn_${branch.id}")
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Mutasi Barang",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Button(
                        onClick = { onOpenDailyForStore(branch) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentBg,
                            contentColor = accentFg
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("branch_input_btn_${branch.id}")
                    ) {
                        Text("Input Jual Harian", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniSummaryStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
