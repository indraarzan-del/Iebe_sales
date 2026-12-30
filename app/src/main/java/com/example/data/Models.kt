package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val APP_OWNER_EMAIL = "indraarzan@gmail.com"
const val SPG_LOCKED_YEAR = 2026
const val MAX_ASSIGNED_STORES = 30

enum class WorkspaceRole {
    OWNER,
    SPV,
    SPG,
    GUDANG,
    UNAUTHORIZED
}

enum class AccessRole(val label: String, val shortLabel: String) {
    SPG("SPG", "SPG"),
    SPV("SPV / Supervisor", "SPV"),
    GUDANG("Gudang", "Gudang");

    companion object {
        fun fromRaw(raw: String?): AccessRole =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SPG
    }
}

data class WorkspaceSession(
    val role: WorkspaceRole = WorkspaceRole.UNAUTHORIZED,
    val workspaceOwnerUid: String = "",
    val ownerEmail: String = APP_OWNER_EMAIL,
    val userEmail: String = "",
    val assignedStoreIds: List<String> = emptyList(),
    val reason: String? = null
) {
    val assignedStoreId: String
        get() = assignedStoreIds.firstOrNull().orEmpty()

    val isSalesMember: Boolean
        get() = role == WorkspaceRole.SPG || role == WorkspaceRole.SPV

    val isStoreLocked: Boolean
        get() = (role == WorkspaceRole.SPG || role == WorkspaceRole.SPV || role == WorkspaceRole.GUDANG) &&
            assignedStoreIds.isNotEmpty()

    val canEditSavedReturns: Boolean
        get() = role == WorkspaceRole.OWNER || role == WorkspaceRole.SPV || role == WorkspaceRole.GUDANG

    val canConfigureDiscounts: Boolean
        get() = role == WorkspaceRole.OWNER || role == WorkspaceRole.SPV

    val canApproveReturns: Boolean
        get() = role == WorkspaceRole.OWNER || role == WorkspaceRole.SPV

    fun canAccessStore(storeId: String): Boolean {
        if (role == WorkspaceRole.OWNER) return true
        if (role != WorkspaceRole.SPG && role != WorkspaceRole.SPV && role != WorkspaceRole.GUDANG) return false
        if (assignedStoreIds.isEmpty()) return true
        if (role == WorkspaceRole.GUDANG && (storeId == "HO" || storeId == "GUDANG_HO")) return true
        return storeId.trim() in assignedStoreIds
    }
}

enum class SalesChannel(val displayName: String, val shortName: String) {
    RAMAYANA("RAMAYANA dkk", "Ramayana"),
    MATAHARI("MATAHARI", "Matahari");

    companion object {
        fun fromRaw(raw: String?): SalesChannel =
            entries.firstOrNull { it.name == raw } ?: RAMAYANA
    }
}

enum class ChannelFilter(val label: String) {
    ALL("Semua Channel"),
    RAMAYANA("RAMAYANA dkk"),
    MATAHARI("MATAHARI")
}

enum class EntryStatus(val label: String) {
    ACTUAL("Aktual"),
    PRJ("PRJ (Proyeksi)");

    companion object {
        fun fromRaw(raw: String?): EntryStatus =
            entries.firstOrNull { it.name == raw } ?: ACTUAL
    }
}

enum class DiscountPreset(val label: String, val firstPct: Int, val secondPct: Int = 0) {
    NONE("Normal", 0, 0),
    D20("20%", 20, 0),
    D30("30%", 30, 0),
    D50("50%", 50, 0),
    D60("60%", 60, 0),
    D10_20("10+20%", 10, 20),
    D50_20("50+20%", 50, 20);

    val storedLabel: String
        get() = if (this == NONE) "" else label

    fun effectivePercent(): Double {
        val remain = ((100 - firstPct) / 100.0) * ((100 - secondPct) / 100.0)
        return (1.0 - remain) * 100.0
    }

    fun netAmount(subtotal: Long): Long {
        if (subtotal <= 0L) return 0L
        val afterFirst = subtotal * (100 - firstPct) / 100.0
        val afterSecond = afterFirst * (100 - secondPct) / 100.0
        return kotlin.math.round(afterSecond).toLong().coerceIn(0L, subtotal)
    }

    fun discountAmount(subtotal: Long): Long =
        (subtotal - netAmount(subtotal)).coerceAtLeast(0L)

    companion object {
        fun fromLabel(raw: String?): DiscountPreset =
            entries.firstOrNull { it.label.equals(raw?.trim(), ignoreCase = true) } ?: NONE
    }
}

@Keep
@IgnoreExtraProperties
data class DiscountScheme(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val firstPct: Int = 0,
    val secondPct: Int = 0,
    val description: String = "",
    val active: Boolean = true,
    val sortOrder: Int = 0,
    val isDefault: Boolean = false,
    val updatedByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val storedLabel: String
        get() = if (firstPct <= 0 && secondPct <= 0) {
            ""
        } else {
            label.trim().ifBlank { formatDiscountLabel(firstPct, secondPct) }
        }

    fun effectivePercent(): Double {
        val p1 = firstPct.coerceIn(0, 100)
        val p2 = secondPct.coerceIn(0, 100)
        val remain = ((100 - p1) / 100.0) * ((100 - p2) / 100.0)
        return (1.0 - remain) * 100.0
    }

    fun netAmount(subtotal: Long): Long {
        if (subtotal <= 0L) return 0L
        val p1 = firstPct.coerceIn(0, 100)
        val p2 = secondPct.coerceIn(0, 100)
        val afterFirst = subtotal * (100 - p1) / 100.0
        val afterSecond = afterFirst * (100 - p2) / 100.0
        return kotlin.math.round(afterSecond).toLong().coerceIn(0L, subtotal)
    }

    fun discountAmount(subtotal: Long): Long =
        (subtotal - netAmount(subtotal)).coerceAtLeast(0L)
}

fun formatDiscountLabel(firstPct: Int, secondPct: Int = 0): String {
    val p1 = firstPct.coerceIn(0, 100)
    val p2 = secondPct.coerceIn(0, 100)
    return when {
        p1 == 0 && p2 == 0 -> "Normal"
        p2 > 0 -> "$p1+$p2%"
        else -> "$p1%"
    }
}

fun defaultDiscountSchemes(userId: String = ""): List<DiscountScheme> = listOf(
    DiscountScheme(
        id = "default_normal",
        userId = userId,
        label = "Normal",
        firstPct = 0,
        secondPct = 0,
        description = "Harga normal tanpa potongan",
        active = true,
        sortOrder = 0,
        isDefault = true
    ),
    DiscountScheme(
        id = "default_20",
        userId = userId,
        label = "20%",
        firstPct = 20,
        secondPct = 0,
        description = "Diskon reguler 20%",
        active = true,
        sortOrder = 1,
        isDefault = true
    ),
    DiscountScheme(
        id = "default_30",
        userId = userId,
        label = "30%",
        firstPct = 30,
        secondPct = 0,
        description = "Diskon reguler 30%",
        active = true,
        sortOrder = 2,
        isDefault = true
    ),
    DiscountScheme(
        id = "default_50",
        userId = userId,
        label = "50%",
        firstPct = 50,
        secondPct = 0,
        description = "Diskon promo 50%",
        active = true,
        sortOrder = 3,
        isDefault = true
    ),
    DiscountScheme(
        id = "default_60",
        userId = userId,
        label = "60%",
        firstPct = 60,
        secondPct = 0,
        description = "Diskon promo besar 60%",
        active = true,
        sortOrder = 4,
        isDefault = true
    ),
    DiscountScheme(
        id = "default_10_20",
        userId = userId,
        label = "10+20%",
        firstPct = 10,
        secondPct = 20,
        description = "Diskon bertingkat 10% + 20%",
        active = true,
        sortOrder = 5,
        isDefault = true
    ),
    DiscountScheme(
        id = "default_50_20",
        userId = userId,
        label = "50+20%",
        firstPct = 50,
        secondPct = 20,
        description = "Diskon bertingkat 50% + 20%",
        active = true,
        sortOrder = 6,
        isDefault = true
    )
)

fun resolveDiscountSchemes(remoteSchemes: List<DiscountScheme>, userId: String = ""): List<DiscountScheme> {
    val source = if (remoteSchemes.isEmpty()) defaultDiscountSchemes(userId) else remoteSchemes
    return source.sortedWith(compareBy<DiscountScheme>({ it.sortOrder }, { it.firstPct }, { it.secondPct }, { it.label }))
}

fun activeDiscountSchemes(allSchemes: List<DiscountScheme>, userId: String = ""): List<DiscountScheme> {
    val active = allSchemes
        .filter { it.active }
        .sortedWith(compareBy<DiscountScheme>({ it.sortOrder }, { it.firstPct }, { it.secondPct }, { it.label }))
    return if (active.isNotEmpty()) active else listOf(defaultDiscountSchemes(userId).first())
}

enum class StockBucket(val label: String, val shortLabel: String) {
    REGULAR("Barang Reguler (Lama)", "Reguler"),
    NEW("Barang Baru", "Baru");

    companion object {
        fun fromRaw(raw: String?, fallback: StockBucket = REGULAR): StockBucket =
            entries.firstOrNull { it.name == raw } ?: fallback
    }
}

enum class ProductCategory(val label: String, val defaultStockBucket: StockBucket) {
    SP("SP", StockBucket.REGULAR),
    H1("1H", StockBucket.REGULAR),
    COUNTER("Counter", StockBucket.REGULAR),
    NEW_PRODUCT("New Produk", StockBucket.NEW);

    companion object {
        fun fromRaw(raw: String?): ProductCategory =
            entries.firstOrNull { it.name == raw } ?: COUNTER
    }
}

enum class GarmentSize(val label: String) {
    S("S"),
    M("M"),
    L("L"),
    XXL("2XL"),
    XXXL("3XL"),
    XXXXL("4XL"),
    XXXXXL("5XL");

    companion object {
        fun fromRaw(raw: String?): GarmentSize? {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull {
                it.label.equals(clean, ignoreCase = true) || it.name.equals(clean, ignoreCase = true)
            }
        }

        fun normalize(raw: String?): String = fromRaw(raw)?.label.orEmpty()
    }
}

enum class MovementType(val label: String, val shortLabel: String, val sign: Int, val fixedBucket: StockBucket? = null) {
    STOK_AWAL("Stok Awal Gudang", "+Saldo Awal", 1, null),
    IN_NEW("Terima Gudang · Barang Baru", "+Baru", 1, StockBucket.NEW),
    IN_REGULAR("Terima Gudang · Reguler", "+Reg", 1, StockBucket.REGULAR),
    TRANSFER_IN("Mutasi Masuk (dari Toko)", "+Mutasi", 1, null),
    TRANSFER_OUT("Mutasi Keluar (ke Toko)", "-Mutasi", -1, null),
    RETURN_NEW("Retur ke HO · Barang Baru", "-RetBaru", -1, StockBucket.NEW),
    RETURN_OLD("Retur ke HO · Barang Lama", "-RetLama", -1, StockBucket.REGULAR),
    OUT_RETURN("Retur ke Gudang (HO)", "-Retur", -1, null);

    val isReturnType: Boolean
        get() = this == RETURN_NEW || this == RETURN_OLD || this == OUT_RETURN

    companion object {
        fun fromRaw(raw: String?): MovementType =
            entries.firstOrNull { it.name == raw } ?: IN_NEW
    }
}

enum class MovementStatus(val label: String) {
    PENDING("Menunggu Konfirmasi"),
    CONFIRMED("Diterima"),
    DISPUTED("Selisih"),
    REJECTED("Ditolak");

    companion object {
        fun fromRaw(raw: String?): MovementStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: CONFIRMED
    }
}

data class BulkStoreDraft(
    val name: String,
    val targetRevenue: Long = 0L,
    val initialStockRegular: Long = 0L,
    val initialStockNew: Long = 0L,
    val contactEmail: String = "",
    val contactPhone: String = "",
    val channel: SalesChannel? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class FirestoreSyncStatus {
    LOADING,
    LIVE,
    SYNCING,
    OFFLINE_CACHE,
    ERROR
}

data class FirestoreSyncState(
    val status: FirestoreSyncStatus = FirestoreSyncStatus.LOADING,
    val detail: String = "Menghubungkan ke Firestore..."
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val storeName: String = "IE-BE Sales",
    val displayName: String = "",
    val dailyTarget: Long = 0L,
    val ramayanaNote: String = "",
    val matahariNote: String = "",
    val ownerEmail: String = APP_OWNER_EMAIL,
    val spgEmails: List<String> = emptyList(),
    val spgStoreIdsMap: Map<String, List<String>> = emptyMap(),
    val spgRoleIdsMap: Map<String, AccessRole> = emptyMap(),
    val gudangInitialStock: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MonthlySheetRow(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channel: String = SalesChannel.RAMAYANA.name,
    val monthIndex: Long = 1L,
    val monthName: String = "JANUARI",
    val qty2024: Long = 0L,
    val rev2024: Long = 0L,
    val qty2025: Long = 0L,
    val rev2025: Long = 0L,
    val qty2026: Long = 0L,
    val rev2026: Long = 0L,
    val qty2027: Long = 0L,
    val rev2027: Long = 0L,
    val tag2025: String = "",
    val tag2026: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedChannel: SalesChannel
        get() = SalesChannel.fromRaw(channel)

    fun qtyForYear(year: Int): Long = when (year) {
        2024 -> qty2024
        2025 -> qty2025
        2026 -> qty2026
        2027 -> qty2027
        else -> 0L
    }

    fun revForYear(year: Int): Long = when (year) {
        2024 -> rev2024
        2025 -> rev2025
        2026 -> rev2026
        2027 -> rev2027
        else -> 0L
    }

    val growth24To25: Double?
        get() = if (rev2024 > 0L && rev2025 > 0L) ((rev2025 - rev2024).toDouble() / rev2024.toDouble()) * 100.0 else null

    val growth25To26: Double?
        get() = if (rev2025 > 0L && rev2026 > 0L) ((rev2026 - rev2025).toDouble() / rev2025.toDouble()) * 100.0 else null

    val growth26To27: Double?
        get() = if (rev2026 > 0L && rev2027 > 0L) ((rev2027 - rev2026).toDouble() / rev2026.toDouble()) * 100.0 else null
}

@Keep
@IgnoreExtraProperties
data class StoreOutlet(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channel: String = SalesChannel.RAMAYANA.name,
    val name: String = "",
    val spgName: String = "",
    val city: String = "",
    val contactEmail: String = "",
    val contactPhone: String = "",
    val initialStock: Long = 0L,
    val initialStockRegular: Long = 0L,
    val initialStockNew: Long = 0L,
    val targetRevenue: Long = 0L,
    val targetQty: Long = 0L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedChannel: SalesChannel
        get() = SalesChannel.fromRaw(channel)

    val resolvedInitialRegular: Long
        get() = when {
            initialStockRegular > 0L -> initialStockRegular
            initialStockRegular == 0L && initialStockNew == 0L && initialStock > 0L -> initialStock
            initialStockRegular == 0L && initialStock > initialStockNew -> (initialStock - initialStockNew).coerceAtLeast(0L)
            else -> initialStockRegular.coerceAtLeast(0L)
        }

    val resolvedInitialNew: Long
        get() = initialStockNew.coerceAtLeast(0L)

    val totalInitialStock: Long
        get() = resolvedInitialRegular + resolvedInitialNew
}

@Keep
@IgnoreExtraProperties
data class StockMovement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val storeId: String = "",
    val storeName: String = "",
    val channel: String = SalesChannel.RAMAYANA.name,
    val dateKey: String = "",
    val year: Long = 2026L,
    val monthIndex: Long = 12L,
    val type: String = MovementType.IN_NEW.name,
    val sku: String = "",
    val size: String = "",
    val stockBucket: String = "",
    val qty: Long = 0L,
    val counterpartStoreId: String = "",
    val counterpartStoreName: String = "",
    val productCategory: String = "",
    val unitPrice: Long = 0L,
    val subtotal: Long = 0L,
    val note: String = "",
    val status: String = "",
    val quantitySent: Long = 0L,
    val quantityReceived: Long = 0L,
    val previousStock: Long = 0L,
    val finalStock: Long = 0L,
    val referenceNo: String = "",
    val sentBy: String = "",
    val sentAt: Timestamp? = null,
    val confirmedBy: String = "",
    val confirmedAt: Timestamp? = null,
    val confirmationNote: String = "",
    val pairedTransferOutId: String = "",
    val submittedByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedChannel: SalesChannel
        get() = SalesChannel.fromRaw(channel)

    val resolvedType: MovementType
        get() = MovementType.fromRaw(type)

    val resolvedSizeLabel: String
        get() = GarmentSize.normalize(size)

    val resolvedBucket: StockBucket
        get() = resolvedType.fixedBucket ?: StockBucket.fromRaw(stockBucket, StockBucket.REGULAR)

    val resolvedCategory: ProductCategory
        get() = ProductCategory.fromRaw(productCategory)

    val resolvedStatus: MovementStatus
        get() = MovementStatus.fromRaw(status)

    val resolvedSentQty: Long
        get() = if (quantitySent > 0L) quantitySent else qty

    val effectiveConfirmedQty: Long
        get() = when (resolvedStatus) {
            MovementStatus.PENDING, MovementStatus.REJECTED -> 0L
            MovementStatus.DISPUTED -> quantityReceived.coerceAtLeast(0L)
            MovementStatus.CONFIRMED -> if (quantityReceived > 0L) quantityReceived else qty
        }

    val isPendingReceipt: Boolean
        get() = resolvedStatus == MovementStatus.PENDING &&
            resolvedType in setOf(MovementType.IN_NEW, MovementType.IN_REGULAR, MovementType.TRANSFER_IN)

    val isPendingReturnApproval: Boolean
        get() = resolvedStatus == MovementStatus.PENDING && resolvedType.isReturnType

    val resolvedReferenceNo: String
        get() = referenceNo
            .ifBlank { splitSjAndNote(note).first }
            .ifBlank { extractManualSjReference(note) }

    val signedQty: Long
        get() = qty * resolvedType.sign
}

@Keep
@IgnoreExtraProperties
data class DailySaleEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channel: String = SalesChannel.RAMAYANA.name,
    val storeId: String = "",
    val storeName: String = "",
    val spgName: String = "",
    val dateKey: String = "",
    val year: Long = 2026L,
    val monthIndex: Long = 12L,
    val qty: Long = 0L,
    val unitPrice: Long = 0L,
    val discountLabel: String = "",
    val discountAmount: Long = 0L,
    val productCategory: String = ProductCategory.COUNTER.name,
    val stockBucket: String = "",
    val revenue: Long = 0L,
    val status: String = EntryStatus.ACTUAL.name,
    val note: String = "",
    val submittedByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedChannel: SalesChannel
        get() = SalesChannel.fromRaw(channel)

    val resolvedStatus: EntryStatus
        get() = EntryStatus.fromRaw(status)

    val resolvedCategory: ProductCategory
        get() = ProductCategory.fromRaw(productCategory)

    val resolvedBucket: StockBucket
        get() = StockBucket.fromRaw(stockBucket, resolvedCategory.defaultStockBucket)

    val grossAmount: Long
        get() = if (unitPrice > 0L && qty > 0L) qty * unitPrice else revenue + discountAmount

    val asp: Long
        get() = if (qty > 0L) revenue / qty else 0L
}

data class StoreStockSnapshot(
    val store: StoreOutlet,
    val initReg: Long,
    val initNew: Long,
    val inReg: Long,
    val inNew: Long,
    val trInReg: Long,
    val trInNew: Long,
    val trOutReg: Long,
    val trOutNew: Long,
    val retOld: Long,
    val retNew: Long,
    val soldReg: Long,
    val soldNew: Long,
    val soldRev: Long,
    val pendingIncomingCount: Int = 0,
    val pendingIncomingQty: Long = 0L
) {
    val initTotal: Long get() = initReg + initNew
    val trInTotal: Long get() = trInReg + trInNew
    val trOutTotal: Long get() = trOutReg + trOutNew
    val soldTotal: Long get() = soldReg + soldNew

    val remainingReg: Long
        get() = initReg + inReg + trInReg - trOutReg - retOld - soldReg

    val remainingNew: Long
        get() = initNew + inNew + trInNew - trOutNew - retNew - soldNew

    val remainingTotal: Long
        get() = remainingReg + remainingNew

    val targetPct: Double?
        get() = if (store.targetRevenue > 0L) {
            (soldRev.toDouble() / store.targetRevenue.toDouble()) * 100.0
        } else null

    val goodsInTotal: Long get() = inReg + inNew + trInTotal
    val goodsOutTotal: Long get() = trOutTotal + retOld + retNew
    val turnoverPct: Double
        get() = if (initTotal > 0L) (soldTotal.toDouble() / initTotal.toDouble()) * 100.0 else 0.0
}

fun resolveCurrentStockMonth(
    entries: List<DailySaleEntry>,
    movements: List<StockMovement>,
    year: Int = SPG_LOCKED_YEAR
): Int {
    val todayParts = parseDateKeyParts(todayDateKey())
    val maxDataMonth = (
        entries.asSequence().filter { it.year.toInt() == year }.map { it.monthIndex.toInt() } +
            movements.asSequence().filter { it.year.toInt() == year }.map { it.monthIndex.toInt() }
        ).maxOrNull()
    return if (todayParts.first == year) {
        maxOf(todayParts.second, maxDataMonth ?: todayParts.second)
    } else {
        maxDataMonth ?: 12
    }.coerceIn(1, 12)
}

fun filterEntriesForStockPeriod(
    entries: List<DailySaleEntry>,
    year: Int = SPG_LOCKED_YEAR,
    monthIndex: Int
): List<DailySaleEntry> = entries.filter {
    it.year.toInt() == year && it.monthIndex.toInt() == monthIndex
}

fun filterMovementsForStockPeriod(
    movements: List<StockMovement>,
    year: Int = SPG_LOCKED_YEAR,
    monthIndex: Int
): List<StockMovement> = movements.filter {
    (it.year.toInt() == year && it.monthIndex.toInt() == monthIndex) ||
        it.isPendingReceipt ||
        it.isPendingReturnApproval
}

fun computeStoreStockSnapshot(
    store: StoreOutlet,
    entries: List<DailySaleEntry>,
    movements: List<StockMovement>
): StoreStockSnapshot {
    val storeMovs = movements.filter { it.storeId == store.id }
    val storeSales = entries.filter { it.storeId == store.id }
    val pendingIncoming = storeMovs.filter { it.isPendingReceipt }
    val extraInitReg = storeMovs
        .filter { it.resolvedType == MovementType.STOK_AWAL && it.resolvedBucket == StockBucket.REGULAR }
        .sumOf { it.effectiveConfirmedQty }
    val extraInitNew = storeMovs
        .filter { it.resolvedType == MovementType.STOK_AWAL && it.resolvedBucket == StockBucket.NEW }
        .sumOf { it.effectiveConfirmedQty }
    return StoreStockSnapshot(
        store = store,
        initReg = store.resolvedInitialRegular + extraInitReg,
        initNew = store.resolvedInitialNew + extraInitNew,
        inReg = storeMovs.filter { it.resolvedType == MovementType.IN_REGULAR }.sumOf { it.effectiveConfirmedQty },
        inNew = storeMovs.filter { it.resolvedType == MovementType.IN_NEW }.sumOf { it.effectiveConfirmedQty },
        trInReg = storeMovs.filter { it.resolvedType == MovementType.TRANSFER_IN && it.resolvedBucket == StockBucket.REGULAR }.sumOf { it.effectiveConfirmedQty },
        trInNew = storeMovs.filter { it.resolvedType == MovementType.TRANSFER_IN && it.resolvedBucket == StockBucket.NEW }.sumOf { it.effectiveConfirmedQty },
        trOutReg = storeMovs.filter {
            it.resolvedType == MovementType.TRANSFER_OUT &&
                it.resolvedBucket == StockBucket.REGULAR &&
                it.resolvedStatus != MovementStatus.REJECTED
        }.sumOf { it.qty },
        trOutNew = storeMovs.filter {
            it.resolvedType == MovementType.TRANSFER_OUT &&
                it.resolvedBucket == StockBucket.NEW &&
                it.resolvedStatus != MovementStatus.REJECTED
        }.sumOf { it.qty },
        retOld = storeMovs.filter {
            (it.resolvedType == MovementType.RETURN_OLD ||
                (it.resolvedType == MovementType.OUT_RETURN && it.resolvedBucket == StockBucket.REGULAR)) &&
                it.resolvedStatus != MovementStatus.REJECTED
        }.sumOf { it.qty },
        retNew = storeMovs.filter {
            (it.resolvedType == MovementType.RETURN_NEW ||
                (it.resolvedType == MovementType.OUT_RETURN && it.resolvedBucket == StockBucket.NEW)) &&
                it.resolvedStatus != MovementStatus.REJECTED
        }.sumOf { it.qty },
        soldReg = storeSales.filter { it.resolvedBucket == StockBucket.REGULAR }.sumOf { it.qty },
        soldNew = storeSales.filter { it.resolvedBucket == StockBucket.NEW }.sumOf { it.qty },
        soldRev = storeSales.sumOf { it.revenue },
        pendingIncomingCount = pendingIncoming.size,
        pendingIncomingQty = pendingIncoming.sumOf { it.resolvedSentQty }
    )
}

data class ChannelTotals(
    val qty2024: Long = 0L,
    val rev2024: Long = 0L,
    val qty2025: Long = 0L,
    val rev2025: Long = 0L,
    val qty2026: Long = 0L,
    val rev2026: Long = 0L,
    val qty2027: Long = 0L,
    val rev2027: Long = 0L
) {
    fun qtyForYear(year: Int): Long = when (year) {
        2024 -> qty2024
        2025 -> qty2025
        2026 -> qty2026
        2027 -> qty2027
        else -> 0L
    }

    fun revForYear(year: Int): Long = when (year) {
        2024 -> rev2024
        2025 -> rev2025
        2026 -> rev2026
        2027 -> rev2027
        else -> 0L
    }

    val growth24To25: Double?
        get() = if (rev2024 > 0L && rev2025 > 0L) ((rev2025 - rev2024).toDouble() / rev2024.toDouble()) * 100.0 else null

    val growth25To26: Double?
        get() = if (rev2025 > 0L && rev2026 > 0L) ((rev2026 - rev2025).toDouble() / rev2025.toDouble()) * 100.0 else null

    val growth26To27: Double?
        get() = if (rev2026 > 0L && rev2027 > 0L) ((rev2027 - rev2026).toDouble() / rev2026.toDouble()) * 100.0 else null
}

data class StockMovementItemDraft(
    val id: String = java.util.UUID.randomUUID().toString(),
    val category: ProductCategory = ProductCategory.SP,
    val bucket: StockBucket = StockBucket.REGULAR,
    val sku: String = "",
    val size: String = "",
    val includeCategoryMetadata: Boolean = true,
    val qtyText: String = "",
    val priceText: String = ""
) {
    val cleanSku: String get() = sku.trim().take(80)
    val cleanSize: String get() = GarmentSize.normalize(size)
    val qty: Long get() = parseLongInput(qtyText, 10_000_000L)
    val unitPrice: Long get() = parseLongInput(priceText, 100_000_000_000L)
    val subtotal: Long get() = qty * unitPrice
}

data class DailySaleItemDraft(
    val id: String = java.util.UUID.randomUUID().toString(),
    val category: ProductCategory = ProductCategory.COUNTER,
    val bucket: StockBucket = StockBucket.REGULAR,
    val discount: DiscountPreset = DiscountPreset.NONE,
    val discountScheme: DiscountScheme? = null,
    val qtyText: String = "1",
    val priceText: String = ""
) {
    val resolvedScheme: DiscountScheme
        get() = discountScheme ?: DiscountScheme(
            id = "preset_${discount.name.lowercase()}",
            label = discount.label,
            firstPct = discount.firstPct,
            secondPct = discount.secondPct,
            active = true
        )
    val qty: Long get() = parseLongInput(qtyText, 10_000_000L)
    val unitPrice: Long get() = parseLongInput(priceText, 100_000_000_000L)
    val subtotal: Long get() = qty * unitPrice
    val discountAmount: Long get() = resolvedScheme.discountAmount(subtotal)
    val netTotal: Long get() = resolvedScheme.netAmount(subtotal)
}

fun isWarehouseEntityId(storeId: String, storeName: String = ""): Boolean {
    val cleanId = storeId.trim()
    return cleanId == "HO" || cleanId == "GUDANG_HO" || storeName.contains("Gudang", ignoreCase = true)
}

fun isWarehouseMovement(mov: StockMovement): Boolean = when (mov.resolvedType) {
    MovementType.STOK_AWAL -> true
    MovementType.TRANSFER_OUT -> isWarehouseEntityId(mov.storeId, mov.storeName)
    MovementType.IN_NEW, MovementType.IN_REGULAR ->
        mov.counterpartStoreId.trim() == "SUPPLIER" || isWarehouseEntityId(mov.storeId, mov.storeName)
    MovementType.RETURN_OLD, MovementType.RETURN_NEW, MovementType.OUT_RETURN -> true
    MovementType.TRANSFER_IN -> false
}

fun warehouseStockDelta(mov: StockMovement): Long {
    if (!isWarehouseMovement(mov)) return 0L
    if (mov.resolvedStatus == MovementStatus.REJECTED) return 0L
    return when (mov.resolvedType) {
        MovementType.STOK_AWAL -> mov.qty
        MovementType.IN_NEW, MovementType.IN_REGULAR -> mov.qty
        MovementType.TRANSFER_OUT -> -mov.qty
        MovementType.RETURN_OLD, MovementType.RETURN_NEW, MovementType.OUT_RETURN -> -mov.qty
        MovementType.TRANSFER_IN -> 0L
    }
}

enum class GudangBucketFilter(val label: String) {
    ALL("Semua Jenis"),
    REGULAR("Reguler (Lama)"),
    NEW("New Produk Baru")
}

data class WarehouseStockSnapshot(
    val baseProfileInitialStock: Long = 0L,
    val stokAwalEntriesTotal: Long = 0L,
    val supplierIn: Long = 0L,
    val returnFromStores: Long = 0L,
    val transferOutToStores: Long = 0L
) {
    val initialStock: Long
        get() = baseProfileInitialStock + stokAwalEntriesTotal

    val currentStock: Long
        get() = initialStock + supplierIn - transferOutToStores - returnFromStores
}

fun filterWarehouseMovements(
    movements: List<StockMovement>,
    monthPrefixFilter: String = "",
    bucketFilter: GudangBucketFilter = GudangBucketFilter.ALL,
    categoryFilter: ProductCategory? = null,
    skuFilter: String = ""
): List<StockMovement> {
    val cleanMonth = monthPrefixFilter.trim()
    val cleanSku = skuFilter.trim()
    return movements.filter { mov ->
        val matchesMonth = cleanMonth.isEmpty() || mov.dateKey.startsWith(cleanMonth)
        val matchesBucket = when (bucketFilter) {
            GudangBucketFilter.ALL -> true
            GudangBucketFilter.REGULAR -> mov.resolvedBucket == StockBucket.REGULAR
            GudangBucketFilter.NEW -> mov.resolvedBucket == StockBucket.NEW
        }
        val matchesCat = categoryFilter == null || mov.productCategory == categoryFilter.name
        val matchesSku = cleanSku.isEmpty() ||
            mov.sku.contains(cleanSku, ignoreCase = true) ||
            mov.resolvedSizeLabel.contains(cleanSku, ignoreCase = true) ||
            mov.note.contains(cleanSku, ignoreCase = true) ||
            mov.referenceNo.contains(cleanSku, ignoreCase = true)
        matchesMonth && matchesBucket && matchesCat && matchesSku
    }
}

fun computeWarehouseStockSnapshot(
    initialStock: Long,
    movements: List<StockMovement>
): WarehouseStockSnapshot {
    val warehouseMovs = movements.filter {
        isWarehouseMovement(it) && it.resolvedStatus != MovementStatus.REJECTED
    }
    return WarehouseStockSnapshot(
        baseProfileInitialStock = initialStock.coerceAtLeast(0L),
        stokAwalEntriesTotal = warehouseMovs.filter {
            it.resolvedType == MovementType.STOK_AWAL
        }.sumOf { it.qty },
        supplierIn = warehouseMovs.filter {
            it.resolvedType == MovementType.IN_NEW || it.resolvedType == MovementType.IN_REGULAR
        }.sumOf { it.qty },
        returnFromStores = warehouseMovs.filter {
            it.resolvedType.isReturnType
        }.sumOf { it.qty },
        transferOutToStores = warehouseMovs.filter {
            it.resolvedType == MovementType.TRANSFER_OUT
        }.sumOf { it.qty }
    )
}

fun computeFilteredWarehouseSnapshot(
    legacyInitialStock: Long,
    allWarehouseMovements: List<StockMovement>,
    monthPrefixFilter: String,
    bucketFilter: GudangBucketFilter,
    categoryFilter: ProductCategory?,
    skuFilter: String
): WarehouseStockSnapshot {
    val cleanMonth = monthPrefixFilter.trim()
    val cleanSku = skuFilter.trim()
    val hasDimensionFilter = bucketFilter != GudangBucketFilter.ALL ||
        categoryFilter != null ||
        cleanSku.isNotEmpty()
    val priorDelta = if (cleanMonth.isNotEmpty() && !hasDimensionFilter) {
        val monthStartKey = "$cleanMonth-01"
        allWarehouseMovements
            .filter { it.dateKey.isNotBlank() && it.dateKey < monthStartKey }
            .sumOf(::warehouseStockDelta)
    } else {
        0L
    }
    val effectiveBase = when {
        !hasDimensionFilter -> (legacyInitialStock.coerceAtLeast(0L) + priorDelta).coerceAtLeast(0L)
        cleanMonth.isEmpty() && cleanSku.isEmpty() && categoryFilter == null && bucketFilter == GudangBucketFilter.REGULAR ->
            legacyInitialStock.coerceAtLeast(0L)
        else -> 0L
    }
    val filtered = filterWarehouseMovements(
        movements = allWarehouseMovements,
        monthPrefixFilter = cleanMonth,
        bucketFilter = bucketFilter,
        categoryFilter = categoryFilter,
        skuFilter = cleanSku
    )
    return computeWarehouseStockSnapshot(effectiveBase, filtered)
}

fun computeWarehouseRunningBalances(
    initialStock: Long,
    movements: List<StockMovement>
): Map<String, Long> {
    var running = initialStock.coerceAtLeast(0L)
    val chronological = movements
        .filter { isWarehouseMovement(it) && it.resolvedStatus != MovementStatus.REJECTED }
        .sortedWith(
            compareBy<StockMovement>(
                { it.dateKey },
                { if (it.resolvedType == MovementType.STOK_AWAL) 0 else 1 },
                { it.createdAt?.seconds ?: 0L },
                { it.createdAt?.nanoseconds ?: 0 },
                { it.id }
            )
        )
    val balances = LinkedHashMap<String, Long>(chronological.size)
    chronological.forEach { mov ->
        running += warehouseStockDelta(mov)
        balances[mov.id] = running
    }
    return balances
}

fun StockMovement.effectiveStockCategory(): ProductCategory {
    if (productCategory.isNotBlank()) {
        ProductCategory.entries.firstOrNull { it.name == productCategory }?.let { return it }
    }
    return if (resolvedBucket == StockBucket.NEW) ProductCategory.NEW_PRODUCT else ProductCategory.COUNTER
}

fun DailySaleEntry.effectiveStockCategory(): ProductCategory {
    if (productCategory.isNotBlank()) {
        ProductCategory.entries.firstOrNull { it.name == productCategory }?.let { return it }
    }
    return if (resolvedBucket == StockBucket.NEW) ProductCategory.NEW_PRODUCT else ProductCategory.COUNTER
}

data class StoreCategoryStockRow(
    val store: StoreOutlet,
    val stockSnapshot: StoreStockSnapshot,
    val remainingByCategory: Map<ProductCategory, Long>
) {
    fun remainingFor(category: ProductCategory): Long =
        remainingByCategory[category] ?: 0L

    fun totalFor(categories: List<ProductCategory>): Long =
        categories.sumOf { remainingFor(it) }
}

fun computeStoreCategoryStockRow(
    store: StoreOutlet,
    entries: List<DailySaleEntry>,
    movements: List<StockMovement>
): StoreCategoryStockRow {
    val snapshot = computeStoreStockSnapshot(store, entries, movements)
    val byCat = ProductCategory.entries.associateWith { 0L }.toMutableMap()

    // Base initial stock per store splits into NEW_PRODUCT (Baru) and COUNTER (Reguler)
    byCat[ProductCategory.NEW_PRODUCT] = (byCat[ProductCategory.NEW_PRODUCT] ?: 0L) + store.resolvedInitialNew
    byCat[ProductCategory.COUNTER] = (byCat[ProductCategory.COUNTER] ?: 0L) + store.resolvedInitialRegular

    movements
        .asSequence()
        .filter { it.storeId == store.id }
        .forEach { mov ->
            val cat = mov.effectiveStockCategory()
            val delta = when (mov.resolvedType) {
                MovementType.STOK_AWAL,
                MovementType.IN_REGULAR,
                MovementType.IN_NEW,
                MovementType.TRANSFER_IN -> mov.effectiveConfirmedQty
                MovementType.TRANSFER_OUT,
                MovementType.RETURN_OLD,
                MovementType.RETURN_NEW,
                MovementType.OUT_RETURN -> if (mov.resolvedStatus == MovementStatus.REJECTED) 0L else -mov.qty
            }
            if (delta != 0L) {
                byCat[cat] = (byCat[cat] ?: 0L) + delta
            }
        }

    entries
        .asSequence()
        .filter { it.storeId == store.id }
        .forEach { entry ->
            val cat = entry.effectiveStockCategory()
            if (entry.qty != 0L) {
                byCat[cat] = (byCat[cat] ?: 0L) - entry.qty
            }
        }

    // StoreOutlet holds a single combined initialStockRegular pool (placed in COUNTER);
    // allow SP / 1H sales or outbound movements to draw from that Counter regular pool
    // so regular items do not display spurious negative SP / 1H stock while keeping total Reguler exact.
    var counterPool = (byCat[ProductCategory.COUNTER] ?: 0L).coerceAtLeast(0L)
    if (counterPool > 0L) {
        listOf(ProductCategory.SP, ProductCategory.H1).forEach { subCat ->
            val current = byCat[subCat] ?: 0L
            if (current < 0L && counterPool > 0L) {
                val transfer = minOf(-current, counterPool)
                byCat[subCat] = current + transfer
                byCat[ProductCategory.COUNTER] = (byCat[ProductCategory.COUNTER] ?: 0L) - transfer
                counterPool -= transfer
            }
        }
    }

    return StoreCategoryStockRow(
        store = store,
        stockSnapshot = snapshot,
        remainingByCategory = byCat.toMap()
    )
}

data class MonthlyStockRollup(
    val monthIndex: Long,
    val hasActivity: Boolean = false,
    val stokAwal: Long = 0L,
    val barangMasuk: Long = 0L,
    val retur: Long = 0L,
    val terjual: Long = 0L
) {
    val stokAkhir: Long
        get() = if (hasActivity) stokAwal + barangMasuk - retur - terjual else 0L

    val turnoverPct: Double?
        get() = if (hasActivity && stokAwal > 0L) (terjual.toDouble() / stokAwal.toDouble()) * 100.0 else null
}

data class MonthlyStockTotals(
    val stokAwal: Long = 0L,
    val barangMasuk: Long = 0L,
    val retur: Long = 0L,
    val terjual: Long = 0L
) {
    val stokAkhir: Long
        get() = stokAwal + barangMasuk - retur - terjual

    val turnoverPct: Double?
        get() = if (stokAwal > 0L) (terjual.toDouble() / stokAwal.toDouble()) * 100.0 else null
}

fun computeMonthlyStockRollups(
    channel: SalesChannel,
    year: Int = 2026,
    stores: List<StoreOutlet>,
    entries: List<DailySaleEntry>,
    movements: List<StockMovement>,
    @Suppress("UNUSED_PARAMETER") sheetRows: List<MonthlySheetRow> = emptyList()
): List<MonthlyStockRollup> {
    val channelStores = stores.filter { it.active && it.resolvedChannel == channel }
    val storeIds = channelStores.map { it.id }.toSet()
    val baseInitial = channelStores.sumOf { it.resolvedInitialRegular + it.resolvedInitialNew }

    val channelMovs = movements.filter {
        it.year.toInt() == year && it.storeId in storeIds
    }
    val channelEntries = entries.filter {
        it.year.toInt() == year && (it.storeId in storeIds || it.resolvedChannel == channel)
    }

    return (1L..12L).map { m ->
        val mMovs = channelMovs.filter { it.monthIndex == m }
        val extraStokAwal = mMovs
            .filter { it.resolvedType == MovementType.STOK_AWAL }
            .sumOf { it.effectiveConfirmedQty }
        val barangMasuk = mMovs
            .filter {
                it.resolvedType == MovementType.IN_REGULAR ||
                    it.resolvedType == MovementType.IN_NEW ||
                    it.resolvedType == MovementType.TRANSFER_IN
            }
            .sumOf { it.effectiveConfirmedQty }
        val retur = mMovs
            .filter {
                (it.resolvedType == MovementType.TRANSFER_OUT || it.resolvedType.isReturnType) &&
                    it.resolvedStatus != MovementStatus.REJECTED
            }
            .sumOf { it.qty }
        val dailyQty = channelEntries
            .filter { it.monthIndex == m }
            .sumOf { it.qty }
        val effectiveStokAwal = baseInitial + extraStokAwal
        val hasActivity = barangMasuk > 0L || retur > 0L || dailyQty > 0L || extraStokAwal > 0L || (m == 12L && baseInitial > 0L)
        MonthlyStockRollup(
            monthIndex = m,
            hasActivity = hasActivity,
            stokAwal = if (hasActivity) effectiveStokAwal else 0L,
            barangMasuk = barangMasuk,
            retur = retur,
            terjual = if (hasActivity) dailyQty else 0L
        )
    }
}

fun computeMonthlyStockTotals(
    channel: SalesChannel,
    stores: List<StoreOutlet>,
    rollups: List<MonthlyStockRollup>
): MonthlyStockTotals {
    val baseInitial = stores
        .filter { it.active && it.resolvedChannel == channel }
        .sumOf { it.resolvedInitialRegular + it.resolvedInitialNew }
    return MonthlyStockTotals(
        stokAwal = baseInitial,
        barangMasuk = rollups.sumOf { it.barangMasuk },
        retur = rollups.sumOf { it.retur },
        terjual = rollups.filter { it.hasActivity }.sumOf { it.terjual }
    )
}

const val PERFORMANCE_LOW_THRESHOLD = 8_000_000L

enum class StorePerformanceIndicator(val label: String, val shortLabel: String) {
    NORMAL("Normal (≥ 8 Jt)", "Normal"),
    YELLOW("Kuning · 1x < 8 Jt", "Kuning"),
    ORANGE("Oranye · 2x < 8 Jt", "Oranye"),
    RED("Merah · 3x < 8 Jt", "Merah")
}

data class StorePerformanceRow(
    val store: StoreOutlet,
    val stokSp: Long,
    val stok1H: Long,
    val stokCounter: Long,
    val barangBaru: Long,
    val octRevenue: Long,
    val novRevenue: Long,
    val decRevenue: Long,
    val sameMonthLastYearRevenue: Long,
    val annualTotalRevenue: Long
) {
    val stokReguler: Long get() = stokSp + stok1H + stokCounter
    val totalQuantity: Long get() = stokReguler + barangBaru
    val monthlyAverageRevenue: Long get() = annualTotalRevenue / 12L
    val last3MonthsRevenue: List<Long> get() = listOf(octRevenue, novRevenue, decRevenue)
    val below8MCountLast3Months: Int
        get() = last3MonthsRevenue.count { it < PERFORMANCE_LOW_THRESHOLD }
    val indicator: StorePerformanceIndicator
        get() = when {
            octRevenue < PERFORMANCE_LOW_THRESHOLD &&
                novRevenue < PERFORMANCE_LOW_THRESHOLD &&
                decRevenue < PERFORMANCE_LOW_THRESHOLD -> StorePerformanceIndicator.RED
            below8MCountLast3Months == 2 -> StorePerformanceIndicator.ORANGE
            below8MCountLast3Months == 1 -> StorePerformanceIndicator.YELLOW
            else -> StorePerformanceIndicator.NORMAL
        }
    val isCurrentMonthBelow8M: Boolean get() = decRevenue < PERFORMANCE_LOW_THRESHOLD
    val isAnnualAverageBelow8M: Boolean get() = monthlyAverageRevenue < PERFORMANCE_LOW_THRESHOLD
}

fun computeStorePerformanceRows(
    stores: List<StoreOutlet>,
    entries: List<DailySaleEntry>,
    movements: List<StockMovement>,
    year: Int = 2026,
    stockMonth: Int? = null
): List<StorePerformanceRow> {
    val activeStores = stores.filter { it.active }
    val resolvedStockMonth = stockMonth ?: resolveCurrentStockMonth(entries, movements, year)
    val stockEntries = filterEntriesForStockPeriod(entries, year, resolvedStockMonth)
    val stockMovements = filterMovementsForStockPeriod(movements, year, resolvedStockMonth)
    return activeStores
        .sortedWith(compareBy({ if (it.resolvedChannel == SalesChannel.RAMAYANA) 0 else 1 }, { it.name.lowercase() }))
        .map { store ->
            val catRow = computeStoreCategoryStockRow(store, stockEntries, stockMovements)
            val storeEntries = entries.filter { it.storeId == store.id }
            val yearEntries = storeEntries.filter { it.year.toInt() == year }
            val prevYearDecRev = storeEntries
                .filter { it.year.toInt() == year - 1 && it.monthIndex == 12L }
                .sumOf { it.revenue }
            StorePerformanceRow(
                store = store,
                stokSp = catRow.remainingFor(ProductCategory.SP),
                stok1H = catRow.remainingFor(ProductCategory.H1),
                stokCounter = catRow.remainingFor(ProductCategory.COUNTER),
                barangBaru = catRow.remainingFor(ProductCategory.NEW_PRODUCT),
                octRevenue = yearEntries.filter { it.monthIndex == 10L }.sumOf { it.revenue },
                novRevenue = yearEntries.filter { it.monthIndex == 11L }.sumOf { it.revenue },
                decRevenue = yearEntries.filter { it.monthIndex == 12L }.sumOf { it.revenue },
                sameMonthLastYearRevenue = prevYearDecRev,
                annualTotalRevenue = yearEntries.sumOf { it.revenue }
            )
        }
}

