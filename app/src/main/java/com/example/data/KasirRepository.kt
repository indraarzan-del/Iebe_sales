package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.Locale

class KasirRepository(
    private val db: FirebaseFirestore
) {
    private val auth = Firebase.auth

    private fun requireSignedInUid(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Silakan masuk dengan akun Google terlebih dahulu.")
    }

    private fun currentEmailLower(): String =
        auth.currentUser?.email?.trim()?.lowercase(Locale.US).orEmpty()

    private fun userDocRef(workspaceOwnerUid: String) =
        db.collection("users").document(workspaceOwnerUid)

    private fun storesRef(workspaceOwnerUid: String) =
        userDocRef(workspaceOwnerUid).collection("stores")

    private fun legacyMonthlyRef(workspaceOwnerUid: String) =
        userDocRef(workspaceOwnerUid).collection("monthly_sheets")

    private fun dailyRef(workspaceOwnerUid: String) =
        userDocRef(workspaceOwnerUid).collection("daily_sales")

    private fun movementsRef(workspaceOwnerUid: String) =
        userDocRef(workspaceOwnerUid).collection("stock_movements")

    private fun discountSchemesRef(workspaceOwnerUid: String) =
        userDocRef(workspaceOwnerUid).collection("discount_schemes")

    private fun spgInvitesRef() =
        db.collection("spg_invites")

    private fun spgInviteDocId(normalizedEmail: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalizedEmail.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "spg_${digest.take(28)}"
    }

    private fun parseStoreIdList(raw: Any?): List<String> {
        return when (raw) {
            is String -> raw.trim().takeIf { it.isNotEmpty() }?.let { listOf(it) }.orEmpty()
            is List<*> -> raw.mapNotNull { it as? String }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(MAX_ASSIGNED_STORES)
            else -> emptyList()
        }
    }

    private fun parseSpgStoreMap(raw: Any?): Map<String, List<String>> {
        val map = raw as? Map<*, *> ?: return emptyMap()
        return map.entries.mapNotNull { (k, v) ->
            val key = (k as? String)?.trim()?.lowercase(Locale.US)
            val ids = parseStoreIdList(v)
            if (!key.isNullOrBlank() && ids.isNotEmpty()) key to ids else null
        }.toMap()
    }

    private fun parseAccessRole(raw: Any?): AccessRole {
        val label = (raw as? String)?.trim()?.uppercase(Locale.US)
        return when (label) {
            AccessRole.GUDANG.name -> AccessRole.GUDANG
            AccessRole.SPV.name -> AccessRole.SPV
            else -> AccessRole.SPG
        }
    }

    private fun parseSpgRoleMap(raw: Any?): Map<String, AccessRole> {
        val map = raw as? Map<*, *> ?: return emptyMap()
        return map.entries.mapNotNull { (k, v) ->
            val key = (k as? String)?.trim()?.lowercase(Locale.US)
            if (!key.isNullOrBlank() && v is String) key to parseAccessRole(v) else null
        }.toMap()
    }

    suspend fun resolveWorkspace(): Result<WorkspaceSession> {
        val user = auth.currentUser
            ?: return Result.success(
                WorkspaceSession(
                    role = WorkspaceRole.UNAUTHORIZED,
                    reason = "Sesi Google belum aktif."
                )
            )
        val emailLower = user.email?.trim()?.lowercase(Locale.US).orEmpty()
        if (emailLower.isBlank()) {
            return Result.success(
                WorkspaceSession(
                    role = WorkspaceRole.UNAUTHORIZED,
                    reason = "Akun Google tidak memiliki alamat email yang valid."
                )
            )
        }
        if (!user.isEmailVerified) {
            return Result.success(
                WorkspaceSession(
                    role = WorkspaceRole.UNAUTHORIZED,
                    userEmail = emailLower,
                    reason = "Email Google Anda belum terverifikasi."
                )
            )
        }
        if (emailLower == APP_OWNER_EMAIL) {
            return Result.success(
                WorkspaceSession(
                    role = WorkspaceRole.OWNER,
                    workspaceOwnerUid = user.uid,
                    ownerEmail = APP_OWNER_EMAIL,
                    userEmail = emailLower
                )
            )
        }

        val queryPath = "spg_invites"
        return try {
            val snap = spgInvitesRef()
                .whereEqualTo("spgEmail", emailLower)
                .get()
                .await()
            val validInvite = snap.documents.firstOrNull { doc ->
                val ownerUid = doc.getString("ownerUid").orEmpty()
                val ownerEmail = doc.getString("ownerEmail").orEmpty().lowercase(Locale.US)
                ownerUid.isNotBlank() && (ownerEmail.isBlank() || ownerEmail == APP_OWNER_EMAIL)
            }
            if (validInvite != null) {
                val ownerUid = validInvite.getString("ownerUid").orEmpty()
                val inviteStoreIds = parseStoreIdList(validInvite.get("assignedStoreIds"))
                    .ifEmpty { parseStoreIdList(validInvite.get("assignedStoreId")) }
                val profileSnap = try {
                    userDocRef(ownerUid).get().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                val mapStoreIds = parseSpgStoreMap(profileSnap?.get("spgStoreMap"))[emailLower].orEmpty()
                val resolvedStoreIds = mapStoreIds.ifEmpty { inviteStoreIds }
                val mapRole = parseSpgRoleMap(profileSnap?.get("spgRoleMap"))[emailLower]
                val inviteRole = validInvite.getString("role")?.let { parseAccessRole(it) }
                val resolvedAccessRole = mapRole ?: inviteRole ?: AccessRole.SPG
                val workspaceRole = when (resolvedAccessRole) {
                    AccessRole.GUDANG -> WorkspaceRole.GUDANG
                    AccessRole.SPV -> WorkspaceRole.SPV
                    AccessRole.SPG -> WorkspaceRole.SPG
                }
                Result.success(
                    WorkspaceSession(
                        role = workspaceRole,
                        workspaceOwnerUid = ownerUid,
                        ownerEmail = APP_OWNER_EMAIL,
                        userEmail = emailLower,
                        assignedStoreIds = resolvedStoreIds
                    )
                )
            } else {
                Result.success(
                    WorkspaceSession(
                        role = WorkspaceRole.UNAUTHORIZED,
                        userEmail = emailLower,
                        reason = "Email $emailLower belum terdaftar sebagai SPG/SPV atau Gudang di IE-BE Sales."
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, queryPath)
            Result.failure(e)
        }
    }


    fun observeProfile(workspaceOwnerUid: String): Flow<UserProfile?> = flow {
        val currentUid = requireSignedInUid()
        if (workspaceOwnerUid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$workspaceOwnerUid"
        emitAll(
            userDocRef(workspaceOwnerUid)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val base = snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    base?.copy(
                        spgStoreIdsMap = parseSpgStoreMap(snapshot.get("spgStoreMap")),
                        spgRoleIdsMap = parseSpgRoleMap(snapshot.get("spgRoleMap"))
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeStores(workspaceOwnerUid: String, assignedStoreIds: List<String> = emptyList()): Flow<List<StoreOutlet>> = flow {
        val currentUid = requireSignedInUid()
        if (workspaceOwnerUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val cleanStoreIds = assignedStoreIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_ASSIGNED_STORES)
        if (cleanStoreIds.size == 1) {
            val singleId = cleanStoreIds.first()
            val path = "users/$workspaceOwnerUid/stores/$singleId"
            emitAll(
                storesRef(workspaceOwnerUid)
                    .document(singleId)
                    .snapshots(MetadataChanges.INCLUDE)
                    .map { snapshot ->
                        if (snapshot.exists()) {
                            listOfNotNull(
                                snapshot.toObject(StoreOutlet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            )
                        } else {
                            emptyList()
                        }
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null && auth.currentUser?.uid == currentUid) {
                            handleFirestoreError(exceptionToLog, OperationType.GET, path)
                        }
                        throw error
                    }
            )
        } else if (cleanStoreIds.size > 1) {
            val path = "users/$workspaceOwnerUid/stores"
            val perDocFlows = cleanStoreIds.map { id ->
                storesRef(workspaceOwnerUid)
                    .document(id)
                    .snapshots(MetadataChanges.INCLUDE)
                    .map { snapshot ->
                        if (snapshot.exists()) {
                            snapshot.toObject(StoreOutlet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else {
                            null
                        }
                    }
            }
            emitAll(
                combine(perDocFlows) { storeArray ->
                    storeArray.filterNotNull()
                        .sortedWith(compareBy({ it.channel }, { it.name.lowercase(Locale.US) }))
                }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null && auth.currentUser?.uid == currentUid) {
                            handleFirestoreError(exceptionToLog, OperationType.GET, path)
                        }
                        throw error
                    }
            )
        } else {
            val path = "users/$workspaceOwnerUid/stores"
            emitAll(
                storesRef(workspaceOwnerUid)
                    .snapshots(MetadataChanges.INCLUDE)
                    .map { snapshot ->
                        snapshot.toObjects(StoreOutlet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedWith(compareBy({ it.channel }, { it.name.lowercase(Locale.US) }))
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null && auth.currentUser?.uid == currentUid) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }

    fun observeStockMovements(
        workspaceOwnerUid: String,
        assignedStoreIds: List<String> = emptyList(),
        includeAllForGudang: Boolean = false
    ): Flow<List<StockMovement>> = flow {
        val currentUid = requireSignedInUid()
        if (workspaceOwnerUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val cleanStoreIds = assignedStoreIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_ASSIGNED_STORES)
        val path = "users/$workspaceOwnerUid/stock_movements"
        val query = when {
            includeAllForGudang -> movementsRef(workspaceOwnerUid).orderBy("dateKey", Query.Direction.DESCENDING)
            cleanStoreIds.size == 1 -> movementsRef(workspaceOwnerUid).whereEqualTo("storeId", cleanStoreIds.first())
            cleanStoreIds.size > 1 -> movementsRef(workspaceOwnerUid).whereIn("storeId", cleanStoreIds)
            else -> movementsRef(workspaceOwnerUid).orderBy("dateKey", Query.Direction.DESCENDING)
        }
        emitAll(
            query
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    snapshot.toObjects(StockMovement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<StockMovement> { it.dateKey }
                                .thenByDescending { it.createdAt?.seconds ?: 0L }
                        )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeDailySales(workspaceOwnerUid: String, assignedStoreIds: List<String> = emptyList()): Flow<List<DailySaleEntry>> = flow {
        val currentUid = requireSignedInUid()
        if (workspaceOwnerUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val cleanStoreIds = assignedStoreIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_ASSIGNED_STORES)
        val path = "users/$workspaceOwnerUid/daily_sales"
        val query = when {
            cleanStoreIds.size == 1 -> dailyRef(workspaceOwnerUid).whereEqualTo("storeId", cleanStoreIds.first())
            cleanStoreIds.size > 1 -> dailyRef(workspaceOwnerUid).whereIn("storeId", cleanStoreIds)
            else -> dailyRef(workspaceOwnerUid).orderBy("dateKey", Query.Direction.DESCENDING)
        }
        emitAll(
            query
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    snapshot.toObjects(DailySaleEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<DailySaleEntry> { it.dateKey }
                                .thenByDescending { it.createdAt?.seconds ?: 0L }
                        )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeDiscountSchemes(workspaceOwnerUid: String): Flow<List<DiscountScheme>> = flow {
        val currentUid = requireSignedInUid()
        if (workspaceOwnerUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$workspaceOwnerUid/discount_schemes"
        emitAll(
            discountSchemesRef(workspaceOwnerUid)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    snapshot.toObjects(DiscountScheme::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<DiscountScheme>({ it.sortOrder }, { it.firstPct }, { it.secondPct }, { it.label }))
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSyncStatus(
        workspaceOwnerUid: String,
        assignedStoreIds: List<String> = emptyList(),
        isGudang: Boolean = false
    ): Flow<FirestoreSyncState> = flow {
        requireSignedInUid()
        if (workspaceOwnerUid.isBlank()) {
            emit(FirestoreSyncState(FirestoreSyncStatus.ERROR, "Workspace cloud tidak tersedia."))
            return@flow
        }
        emit(FirestoreSyncState(FirestoreSyncStatus.LOADING, "Menghubungkan real-time ke Firestore..."))
        val cleanStoreIds = assignedStoreIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_ASSIGNED_STORES)
        val query = if (isGudang) {
            movementsRef(workspaceOwnerUid).orderBy("dateKey", Query.Direction.DESCENDING)
        } else {
            when {
                cleanStoreIds.size == 1 -> dailyRef(workspaceOwnerUid).whereEqualTo("storeId", cleanStoreIds.first())
                cleanStoreIds.size > 1 -> dailyRef(workspaceOwnerUid).whereIn("storeId", cleanStoreIds)
                else -> dailyRef(workspaceOwnerUid).orderBy("dateKey", Query.Direction.DESCENDING)
            }
        }
        emitAll(
            query
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val count = snapshot.size()
                    when {
                        snapshot.metadata.hasPendingWrites() ->
                            FirestoreSyncState(FirestoreSyncStatus.SYNCING, "Menyinkronkan perubahan ke Firestore ($count dok)...")
                        snapshot.metadata.isFromCache() ->
                            FirestoreSyncState(FirestoreSyncStatus.OFFLINE_CACHE, "Mode Cache Offline · menunggu koneksi Firestore")
                        else ->
                            FirestoreSyncState(FirestoreSyncStatus.LIVE, "Firestore Live · Real-time ($count dok)")
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    emit(
                        FirestoreSyncState(
                            status = FirestoreSyncStatus.ERROR,
                            detail = root.localizedMessage ?: "Gagal terhubung ke Firestore."
                        )
                    )
                }
        )
    }

    suspend fun addSpgEmail(
        workspaceOwnerUid: String,
        rawEmail: String,
        assignedStoreIds: List<String> = emptyList(),
        accessRole: AccessRole = AccessRole.SPG,
        ownerDisplayName: String = ""
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid"
        return try {
            val uid = requireSignedInUid()
            require(uid == workspaceOwnerUid && currentEmailLower() == APP_OWNER_EMAIL) {
                "Hanya Owner yang dapat menambahkan email akses."
            }
            val normalized = rawEmail.trim().lowercase(Locale.US)
            require(normalized.length in 3..120 && normalized.contains("@") && normalized.contains(".")) {
                "Format email akses tidak valid."
            }
            require(normalized != APP_OWNER_EMAIL) {
                "Email Owner sudah memiliki akses penuh."
            }
            val cleanStoreIds = assignedStoreIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            require(cleanStoreIds.size <= MAX_ASSIGNED_STORES) {
                "Maksimal $MAX_ASSIGNED_STORES ID toko per akun."
            }
            cleanStoreIds.forEach { id ->
                require(VALID_ID_REGEX.matches(id)) {
                    "ID toko \"$id\" hanya boleh berisi huruf, angka, garis bawah (_), atau tanda hubung (-)."
                }
            }
            val profileRef = userDocRef(workspaceOwnerUid)
            val profileSnap = profileRef.get().await()
            val currentList = (profileSnap.get("spgEmails") as? List<*>)
                ?.mapNotNull { it as? String }
                ?.map { it.trim().lowercase(Locale.US) }
                ?.distinct()
                .orEmpty()
            require(currentList.size < 50 || normalized in currentList) {
                "Maksimal 50 email akses terdaftar."
            }
            val updatedList = (currentList + normalized).distinct()

            val currentStoreMap = parseSpgStoreMap(profileSnap.get("spgStoreMap")).toMutableMap()
            if (cleanStoreIds.isNotEmpty()) {
                currentStoreMap[normalized] = cleanStoreIds
            } else {
                currentStoreMap.remove(normalized)
            }

            val currentRoleMap = parseSpgRoleMap(profileSnap.get("spgRoleMap"))
                .mapValues { it.value.name }
                .toMutableMap()
            currentRoleMap[normalized] = accessRole.name

            val inviteId = spgInviteDocId(normalized)
            val inviteRef = spgInvitesRef().document(inviteId)
            docPath = inviteRef.path

            val batch = db.batch()
            val invitePayload = mapOf<String, Any?>(
                "ownerUid" to workspaceOwnerUid,
                "ownerEmail" to APP_OWNER_EMAIL,
                "spgEmail" to normalized,
                "assignedStoreId" to cleanStoreIds.firstOrNull().orEmpty(),
                "assignedStoreIds" to cleanStoreIds,
                "role" to accessRole.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(inviteRef, invitePayload)

            if (profileSnap.exists()) {
                batch.update(
                    profileRef,
                    mapOf(
                        "spgEmails" to updatedList,
                        "spgStoreMap" to currentStoreMap,
                        "spgRoleMap" to currentRoleMap,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val profilePayload = mapOf<String, Any?>(
                    "userId" to workspaceOwnerUid,
                    "storeName" to DEFAULT_STORE_NAME,
                    "displayName" to ownerDisplayName.trim().take(80),
                    "dailyTarget" to 0L,
                    "ramayanaNote" to "",
                    "matahariNote" to "",
                    "ownerEmail" to APP_OWNER_EMAIL,
                    "spgEmails" to updatedList,
                    "spgStoreMap" to currentStoreMap,
                    "spgRoleMap" to currentRoleMap,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(profileRef, profilePayload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeSpgEmail(workspaceOwnerUid: String, rawEmail: String): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid"
        return try {
            val uid = requireSignedInUid()
            require(uid == workspaceOwnerUid && currentEmailLower() == APP_OWNER_EMAIL) {
                "Hanya Owner yang dapat menghapus email SPG."
            }
            val normalized = rawEmail.trim().lowercase(Locale.US)
            val profileRef = userDocRef(workspaceOwnerUid)
            val profileSnap = profileRef.get().await()
            val currentList = (profileSnap.get("spgEmails") as? List<*>)
                ?.mapNotNull { it as? String }
                ?.map { it.trim().lowercase(Locale.US) }
                ?.distinct()
                .orEmpty()
            val updatedList = currentList.filterNot { it == normalized }

            val updatedStoreMap = parseSpgStoreMap(profileSnap.get("spgStoreMap"))
                .filterKeys { it != normalized }
            val updatedRoleMap = parseSpgRoleMap(profileSnap.get("spgRoleMap"))
                .filterKeys { it != normalized }
                .mapValues { it.value.name }

            val inviteRef = spgInvitesRef().document(spgInviteDocId(normalized))
            val existingInvites = spgInvitesRef()
                .whereEqualTo("ownerUid", workspaceOwnerUid)
                .get()
                .await()
                .documents
                .filter { it.getString("spgEmail")?.trim()?.lowercase(Locale.US) == normalized }

            docPath = profileRef.path
            val batch = db.batch()
            if (existingInvites.isNotEmpty()) {
                existingInvites.forEach { batch.delete(it.reference) }
            } else {
                batch.delete(inviteRef)
            }
            if (profileSnap.exists()) {
                batch.update(
                    profileRef,
                    mapOf(
                        "spgEmails" to updatedList,
                        "spgStoreMap" to updatedStoreMap,
                        "spgRoleMap" to updatedRoleMap,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateStoreSettings(
        workspaceOwnerUid: String,
        storeName: String,
        dailyTarget: Long,
        ramayanaNote: String,
        matahariNote: String,
        gudangInitialStock: Long? = null,
        ownerDisplayName: String = ""
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid"
        return try {
            val uid = requireSignedInUid()
            require(uid == workspaceOwnerUid && currentEmailLower() == APP_OWNER_EMAIL) {
                "Hanya Owner yang dapat mengubah pengaturan."
            }
            val cleanName = storeName.trim().ifBlank { DEFAULT_STORE_NAME }.take(60)
            val cleanTarget = dailyTarget.coerceIn(0L, 100_000_000_000L)
            val cleanRNote = ramayanaNote.trim().take(500)
            val cleanMNote = matahariNote.trim().take(500)
            val safeGudangInit = gudangInitialStock?.coerceIn(0L, MAX_QTY_SHEET)
            val ref = userDocRef(workspaceOwnerUid)
            docPath = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "storeName" to cleanName,
                    "dailyTarget" to cleanTarget,
                    "ramayanaNote" to cleanRNote,
                    "matahariNote" to cleanMNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeGudangInit != null) {
                    updates["gudangInitialStock"] = safeGudangInit
                }
                ref.update(updates).await()
            } else {
                val payload = mapOf<String, Any?>(
                    "userId" to workspaceOwnerUid,
                    "storeName" to cleanName,
                    "displayName" to ownerDisplayName.trim().take(80),
                    "dailyTarget" to cleanTarget,
                    "ramayanaNote" to cleanRNote,
                    "matahariNote" to cleanMNote,
                    "gudangInitialStock" to (safeGudangInit ?: 0L),
                    "ownerEmail" to APP_OWNER_EMAIL,
                    "spgEmails" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateGudangInitialStock(
        workspaceOwnerUid: String,
        initialStock: Long,
        ownerDisplayName: String = ""
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid"
        return try {
            val uid = requireSignedInUid()
            require(uid == workspaceOwnerUid && currentEmailLower() == APP_OWNER_EMAIL) {
                "Hanya Admin/Owner yang dapat mengatur stok awal gudang."
            }
            val safeStock = initialStock.coerceIn(0L, MAX_QTY_SHEET)
            val ref = userDocRef(workspaceOwnerUid)
            docPath = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "gudangInitialStock" to safeStock,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val payload = mapOf<String, Any?>(
                    "userId" to workspaceOwnerUid,
                    "storeName" to DEFAULT_STORE_NAME,
                    "displayName" to ownerDisplayName.trim().take(80),
                    "dailyTarget" to 0L,
                    "ramayanaNote" to "",
                    "matahariNote" to "",
                    "gudangInitialStock" to safeStock,
                    "ownerEmail" to APP_OWNER_EMAIL,
                    "spgEmails" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveStore(
        workspaceOwnerUid: String,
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
        customStoreId: String = ""
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid/stores"
        return try {
            requireSignedInUid()
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Nama toko wajib diisi." }
            val safeReg = initialStockRegular.coerceIn(0L, MAX_QTY_SHEET)
            val safeNew = initialStockNew.coerceIn(0L, MAX_QTY_SHEET)
            val safeTotal = (safeReg + safeNew).coerceIn(0L, MAX_QTY_SHEET)
            val safeTargetRev = targetRevenue.coerceIn(0L, MAX_REV_SHEET)
            val safeTargetQty = targetQty.coerceIn(0L, MAX_QTY_SHEET)
            val cleanSpg = spgName.trim().take(60)
            val cleanCity = city.trim().take(40)
            val cleanCustomId = customStoreId.trim()

            if (existingId.isNullOrBlank()) {
                val docRef = if (cleanCustomId.isNotEmpty()) {
                    require(VALID_ID_REGEX.matches(cleanCustomId)) {
                        "ID toko hanya boleh berisi huruf, angka, garis bawah (_), atau tanda hubung (-)."
                    }
                    val targetRef = storesRef(workspaceOwnerUid).document(cleanCustomId)
                    require(!targetRef.get().await().exists()) {
                        "ID toko \"$cleanCustomId\" sudah digunakan oleh toko lain."
                    }
                    targetRef
                } else {
                    storesRef(workspaceOwnerUid).document()
                }
                docPath = docRef.path
                val payload = mapOf<String, Any?>(
                    "userId" to workspaceOwnerUid,
                    "channel" to channel.name,
                    "name" to cleanName,
                    "spgName" to cleanSpg,
                    "city" to cleanCity,
                    "initialStock" to safeTotal,
                    "initialStockRegular" to safeReg,
                    "initialStockNew" to safeNew,
                    "targetRevenue" to safeTargetRev,
                    "targetQty" to safeTargetQty,
                    "active" to active,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val docRef = storesRef(workspaceOwnerUid).document(existingId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "channel" to channel.name,
                        "name" to cleanName,
                        "spgName" to cleanSpg,
                        "city" to cleanCity,
                        "initialStock" to safeTotal,
                        "initialStockRegular" to safeReg,
                        "initialStockNew" to safeNew,
                        "targetRevenue" to safeTargetRev,
                        "targetQty" to safeTargetQty,
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveStoresBulk(
        workspaceOwnerUid: String,
        channel: SalesChannel,
        drafts: List<BulkStoreDraft>,
        defaultInitialRegular: Long,
        defaultInitialNew: Long,
        defaultTargetRevenue: Long
    ): Result<Int> {
        val docPath = "users/$workspaceOwnerUid/stores"
        return try {
            requireSignedInUid()
            val cleaned = drafts
                .mapNotNull { draft ->
                    val cleanName = draft.name.trim().take(60)
                    if (cleanName.isEmpty()) null else draft.copy(name = cleanName)
                }
                .take(100)
            require(cleaned.isNotEmpty()) { "Tidak ada nama cabang valid untuk ditambahkan." }

            cleaned.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { draft ->
                    val safeReg = (if (draft.initialStockRegular > 0L) draft.initialStockRegular else defaultInitialRegular)
                        .coerceIn(0L, MAX_QTY_SHEET)
                    val safeNew = (if (draft.initialStockNew > 0L) draft.initialStockNew else defaultInitialNew)
                        .coerceIn(0L, MAX_QTY_SHEET)
                    val safeTotal = (safeReg + safeNew).coerceIn(0L, MAX_QTY_SHEET)
                    val safeTargetRev = (if (draft.targetRevenue > 0L) draft.targetRevenue else defaultTargetRevenue)
                        .coerceIn(0L, MAX_REV_SHEET)

                    val rowChannel = draft.channel ?: channel
                    val cleanEmail = draft.contactEmail.trim().take(120)
                    val cleanPhone = draft.contactPhone.trim().take(30)
                    val ref = storesRef(workspaceOwnerUid).document()
                    val payload = mapOf<String, Any?>(
                        "userId" to workspaceOwnerUid,
                        "channel" to rowChannel.name,
                        "name" to draft.name,
                        "spgName" to "",
                        "city" to "",
                        "contactEmail" to cleanEmail,
                        "contactPhone" to cleanPhone,
                        "initialStock" to safeTotal,
                        "initialStockRegular" to safeReg,
                        "initialStockNew" to safeNew,
                        "targetRevenue" to safeTargetRev,
                        "targetQty" to 0L,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(ref, payload)
                }
                batch.commit().await()
            }
            Result.success(cleaned.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStore(workspaceOwnerUid: String, storeId: String): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid/stores/$storeId"
        return try {
            requireSignedInUid()
            require(storeId.isNotBlank()) { "ID toko tidak valid." }
            val ref = storesRef(workspaceOwnerUid).document(storeId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveStockMovement(
        workspaceOwnerUid: String,
        store: StoreOutlet,
        type: MovementType,
        stockBucket: StockBucket,
        dateKey: String,
        qty: Long,
        counterpartStore: StoreOutlet?,
        autoPairTransfer: Boolean,
        note: String,
        createPendingForDestination: Boolean = false
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid/stock_movements"
        return try {
            requireSignedInUid()
            val safeQty = qty.coerceIn(0L, MAX_QTY_DAILY)
            require(safeQty >= 1L) { "Qty pergerakan stok minimal 1 pcs." }
            val (year, month) = parseDateKeyParts(dateKey)
            val resolvedBucket = type.fixedBucket ?: stockBucket
            val submittedEmail = currentEmailLower().take(120)
            val cleanNote = note.trim().take(200)
            val sjNo = splitSjAndNote(cleanNote).first
                .ifBlank { extractManualSjReference(cleanNote) }
                .take(60)

            val isPrimaryWarehouse = isWarehouseEntityId(store.id, store.name) || counterpartStore?.id == "SUPPLIER"
            val isPrimaryPending = type.isReturnType || (
                createPendingForDestination &&
                    !isPrimaryWarehouse &&
                    (type == MovementType.IN_NEW || type == MovementType.IN_REGULAR || type == MovementType.TRANSFER_IN)
                )

            val batch = db.batch()
            val primaryRef = movementsRef(workspaceOwnerUid).document()
            docPath = primaryRef.path
            val primaryPayload = mapOf<String, Any?>(
                "userId" to workspaceOwnerUid,
                "storeId" to store.id.take(128),
                "storeName" to store.name.trim().take(60),
                "channel" to store.channel,
                "dateKey" to dateKey,
                "year" to year.toLong(),
                "monthIndex" to month.toLong(),
                "type" to type.name,
                "stockBucket" to resolvedBucket.name,
                "qty" to safeQty,
                "counterpartStoreId" to counterpartStore?.id.orEmpty().take(128),
                "counterpartStoreName" to counterpartStore?.name.orEmpty().trim().take(60),
                "note" to cleanNote,
                "status" to (if (isPrimaryPending) MovementStatus.PENDING.name else MovementStatus.CONFIRMED.name),
                "quantitySent" to safeQty,
                "quantityReceived" to (if (isPrimaryPending) 0L else safeQty),
                "referenceNo" to sjNo.ifBlank { null },
                "sentBy" to submittedEmail.ifBlank { null },
                "sentAt" to FieldValue.serverTimestamp(),
                "submittedByEmail" to submittedEmail.ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(primaryRef, primaryPayload)

            if (autoPairTransfer && counterpartStore != null && counterpartStore.id != store.id) {
                val mirrorType = when (type) {
                    MovementType.TRANSFER_OUT -> MovementType.TRANSFER_IN
                    MovementType.TRANSFER_IN -> MovementType.TRANSFER_OUT
                    else -> null
                }
                if (mirrorType != null) {
                    val isMirrorWarehouse = isWarehouseEntityId(counterpartStore.id, counterpartStore.name)
                    val isMirrorPending = createPendingForDestination &&
                        !isMirrorWarehouse &&
                        mirrorType == MovementType.TRANSFER_IN
                    val mirrorRef = movementsRef(workspaceOwnerUid).document()
                    val mirrorPayload = mapOf<String, Any?>(
                        "userId" to workspaceOwnerUid,
                        "storeId" to counterpartStore.id.take(128),
                        "storeName" to counterpartStore.name.trim().take(60),
                        "channel" to counterpartStore.channel,
                        "dateKey" to dateKey,
                        "year" to year.toLong(),
                        "monthIndex" to month.toLong(),
                        "type" to mirrorType.name,
                        "stockBucket" to resolvedBucket.name,
                        "qty" to safeQty,
                        "counterpartStoreId" to store.id.take(128),
                        "counterpartStoreName" to store.name.trim().take(60),
                        "note" to cleanNote,
                        "status" to (if (isMirrorPending) MovementStatus.PENDING.name else MovementStatus.CONFIRMED.name),
                        "quantitySent" to safeQty,
                        "quantityReceived" to (if (isMirrorPending) 0L else safeQty),
                        "referenceNo" to sjNo.ifBlank { null },
                        "sentBy" to submittedEmail.ifBlank { null },
                        "sentAt" to FieldValue.serverTimestamp(),
                        "pairedTransferOutId" to primaryRef.id,
                        "submittedByEmail" to submittedEmail.ifBlank { null },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(mirrorRef, mirrorPayload)
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveStockMovementsBatch(
        workspaceOwnerUid: String,
        store: StoreOutlet,
        type: MovementType,
        dateKey: String,
        items: List<StockMovementItemDraft>,
        counterpartStore: StoreOutlet?,
        autoPairTransfer: Boolean,
        note: String,
        createPendingForDestination: Boolean = false,
        omitCategoryMetadata: Boolean = false
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid/stock_movements"
        return try {
            requireSignedInUid()
            require(items.isNotEmpty()) { "Minimal 1 baris barang harus ditambahkan." }
            val (year, month) = parseDateKeyParts(dateKey)
            val submittedEmail = currentEmailLower().take(120)
            val cleanNote = note.trim().take(200)
            val sjNo = splitSjAndNote(cleanNote).first
                .ifBlank { extractManualSjReference(cleanNote) }
                .take(60)
            val isPrimaryWarehouse = isWarehouseEntityId(store.id, store.name) || counterpartStore?.id == "SUPPLIER"

            val batch = db.batch()
            items.forEach { item ->
                val safeQty = item.qty.coerceIn(1L, 10_000_000L)
                val safePrice = item.unitPrice.coerceIn(0L, 100_000_000_000L)
                val safeSubtotal = item.subtotal.coerceIn(0L, 100_000_000_000L)
                val itemOmitCategory = omitCategoryMetadata || !item.includeCategoryMetadata
                val cleanSku = item.cleanSku
                val cleanSize = item.cleanSize
                val itemType = if (itemOmitCategory) {
                    type
                } else {
                    when (type) {
                        MovementType.IN_NEW, MovementType.IN_REGULAR ->
                            if (item.category == ProductCategory.NEW_PRODUCT || item.bucket == StockBucket.NEW) MovementType.IN_NEW else MovementType.IN_REGULAR
                        MovementType.RETURN_NEW, MovementType.RETURN_OLD ->
                            if (item.category == ProductCategory.NEW_PRODUCT || item.bucket == StockBucket.NEW) MovementType.RETURN_NEW else MovementType.RETURN_OLD
                        else -> type
                    }
                }
                val resolvedBucketName = if (itemOmitCategory) {
                    null
                } else {
                    (itemType.fixedBucket ?: item.bucket).name
                }
                val resolvedCategoryName = if (itemOmitCategory) null else item.category.name
                val isReturnType = itemType.isReturnType
                val isPrimaryPending = isReturnType || (
                    createPendingForDestination &&
                        !isPrimaryWarehouse &&
                        (itemType == MovementType.IN_NEW || itemType == MovementType.IN_REGULAR || itemType == MovementType.TRANSFER_IN)
                    )

                val primaryRef = movementsRef(workspaceOwnerUid).document()
                docPath = primaryRef.path
                val primaryPayload = mapOf<String, Any?>(
                    "userId" to workspaceOwnerUid,
                    "storeId" to store.id.take(128),
                    "storeName" to store.name.trim().take(60),
                    "channel" to store.channel,
                    "dateKey" to dateKey,
                    "year" to year.toLong(),
                    "monthIndex" to month.toLong(),
                    "type" to itemType.name,
                    "sku" to cleanSku.ifBlank { null },
                    "size" to cleanSize.ifBlank { null },
                    "stockBucket" to resolvedBucketName,
                    "qty" to safeQty,
                    "counterpartStoreId" to counterpartStore?.id.orEmpty().take(128),
                    "counterpartStoreName" to counterpartStore?.name.orEmpty().trim().take(60),
                    "productCategory" to resolvedCategoryName,
                    "unitPrice" to safePrice,
                    "subtotal" to safeSubtotal,
                    "note" to cleanNote,
                    "status" to (if (isPrimaryPending) MovementStatus.PENDING.name else MovementStatus.CONFIRMED.name),
                    "quantitySent" to safeQty,
                    "quantityReceived" to (if (isPrimaryPending) 0L else safeQty),
                    "referenceNo" to sjNo.ifBlank { null },
                    "sentBy" to submittedEmail.ifBlank { null },
                    "sentAt" to FieldValue.serverTimestamp(),
                    "submittedByEmail" to submittedEmail.ifBlank { null },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(primaryRef, primaryPayload)

                if (autoPairTransfer && counterpartStore != null && counterpartStore.id != store.id) {
                    val mirrorType = when (itemType) {
                        MovementType.TRANSFER_OUT -> MovementType.TRANSFER_IN
                        MovementType.TRANSFER_IN -> MovementType.TRANSFER_OUT
                        else -> null
                    }
                    if (mirrorType != null) {
                        val isMirrorWarehouse = isWarehouseEntityId(counterpartStore.id, counterpartStore.name)
                        val isMirrorPending = createPendingForDestination &&
                            !isMirrorWarehouse &&
                            mirrorType == MovementType.TRANSFER_IN
                        val mirrorRef = movementsRef(workspaceOwnerUid).document()
                        val mirrorPayload = mapOf<String, Any?>(
                            "userId" to workspaceOwnerUid,
                            "storeId" to counterpartStore.id.take(128),
                            "storeName" to counterpartStore.name.trim().take(60),
                            "channel" to counterpartStore.channel,
                            "dateKey" to dateKey,
                            "year" to year.toLong(),
                            "monthIndex" to month.toLong(),
                            "type" to mirrorType.name,
                            "sku" to cleanSku.ifBlank { null },
                            "size" to cleanSize.ifBlank { null },
                            "stockBucket" to resolvedBucketName,
                            "qty" to safeQty,
                            "counterpartStoreId" to store.id.take(128),
                            "counterpartStoreName" to store.name.trim().take(60),
                            "productCategory" to resolvedCategoryName,
                            "unitPrice" to safePrice,
                            "subtotal" to safeSubtotal,
                            "note" to cleanNote,
                            "status" to (if (isMirrorPending) MovementStatus.PENDING.name else MovementStatus.CONFIRMED.name),
                            "quantitySent" to safeQty,
                            "quantityReceived" to (if (isMirrorPending) 0L else safeQty),
                            "referenceNo" to sjNo.ifBlank { null },
                            "sentBy" to submittedEmail.ifBlank { null },
                            "sentAt" to FieldValue.serverTimestamp(),
                            "pairedTransferOutId" to primaryRef.id,
                            "submittedByEmail" to submittedEmail.ifBlank { null },
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        batch.set(mirrorRef, mirrorPayload)
                    }
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveStockMovementsToMultipleStores(
        workspaceOwnerUid: String,
        originStore: StoreOutlet,
        destinationStores: List<StoreOutlet>,
        type: MovementType,
        dateKey: String,
        items: List<StockMovementItemDraft>,
        sjNumbersPerStore: List<String>,
        autoPairTransfer: Boolean,
        extraNote: String,
        createPendingForDestination: Boolean = false,
        omitCategoryMetadata: Boolean = false
    ): Result<Int> {
        var docPath = "users/$workspaceOwnerUid/stock_movements"
        return try {
            requireSignedInUid()
            val cleanDestinations = destinationStores
                .filter { it.id.isNotBlank() && it.id != originStore.id }
                .distinctBy { it.id }
            require(cleanDestinations.isNotEmpty()) { "Pilih minimal 1 toko tujuan." }
            require(items.isNotEmpty() && items.any { it.qty > 0L }) { "Minimal 1 baris barang valid harus ditambahkan." }
            val validItems = items.filter { it.qty > 0L }
            val (year, month) = parseDateKeyParts(dateKey)
            val submittedEmail = currentEmailLower().take(120)

            val pendingOps = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()
            cleanDestinations.forEachIndexed { idx, dest ->
                val sjNo = sjNumbersPerStore.getOrNull(idx).orEmpty().trim().take(60)
                val cleanNote = formatSjWithNote(sjNo, extraNote).take(200)
                val resolvedSj = sjNo.ifBlank { splitSjAndNote(cleanNote).first }.take(60)

                validItems.forEach { item ->
                    val safeQty = item.qty.coerceIn(1L, 10_000_000L)
                    val safePrice = item.unitPrice.coerceIn(0L, 100_000_000_000L)
                    val safeSubtotal = item.subtotal.coerceIn(0L, 100_000_000_000L)
                    val itemOmitCategory = omitCategoryMetadata || !item.includeCategoryMetadata
                    val cleanSku = item.cleanSku
                    val cleanSize = item.cleanSize
                    val resolvedBucketName = if (itemOmitCategory) null else (type.fixedBucket ?: item.bucket).name
                    val resolvedCategoryName = if (itemOmitCategory) null else item.category.name

                    val primaryRef = movementsRef(workspaceOwnerUid).document()
                    docPath = primaryRef.path
                    val primaryPayload = mapOf<String, Any?>(
                        "userId" to workspaceOwnerUid,
                        "storeId" to originStore.id.take(128),
                        "storeName" to originStore.name.trim().take(60),
                        "channel" to originStore.channel,
                        "dateKey" to dateKey,
                        "year" to year.toLong(),
                        "monthIndex" to month.toLong(),
                        "type" to type.name,
                        "sku" to cleanSku.ifBlank { null },
                        "size" to cleanSize.ifBlank { null },
                        "stockBucket" to resolvedBucketName,
                        "qty" to safeQty,
                        "counterpartStoreId" to dest.id.take(128),
                        "counterpartStoreName" to dest.name.trim().take(60),
                        "productCategory" to resolvedCategoryName,
                        "unitPrice" to safePrice,
                        "subtotal" to safeSubtotal,
                        "note" to cleanNote,
                        "status" to MovementStatus.CONFIRMED.name,
                        "quantitySent" to safeQty,
                        "quantityReceived" to safeQty,
                        "referenceNo" to resolvedSj.ifBlank { null },
                        "sentBy" to submittedEmail.ifBlank { null },
                        "sentAt" to FieldValue.serverTimestamp(),
                        "submittedByEmail" to submittedEmail.ifBlank { null },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }.mapValues { it.value!! }
                    pendingOps.add(primaryRef to primaryPayload)

                    if (autoPairTransfer && type == MovementType.TRANSFER_OUT) {
                        val isMirrorWarehouse = isWarehouseEntityId(dest.id, dest.name)
                        val isMirrorPending = createPendingForDestination && !isMirrorWarehouse
                        val mirrorRef = movementsRef(workspaceOwnerUid).document()
                        val mirrorPayload = mapOf<String, Any?>(
                            "userId" to workspaceOwnerUid,
                            "storeId" to dest.id.take(128),
                            "storeName" to dest.name.trim().take(60),
                            "channel" to dest.channel,
                            "dateKey" to dateKey,
                            "year" to year.toLong(),
                            "monthIndex" to month.toLong(),
                            "type" to MovementType.TRANSFER_IN.name,
                            "sku" to cleanSku.ifBlank { null },
                            "size" to cleanSize.ifBlank { null },
                            "stockBucket" to resolvedBucketName,
                            "qty" to safeQty,
                            "counterpartStoreId" to originStore.id.take(128),
                            "counterpartStoreName" to originStore.name.trim().take(60),
                            "productCategory" to resolvedCategoryName,
                            "unitPrice" to safePrice,
                            "subtotal" to safeSubtotal,
                            "note" to cleanNote,
                            "status" to (if (isMirrorPending) MovementStatus.PENDING.name else MovementStatus.CONFIRMED.name),
                            "quantitySent" to safeQty,
                            "quantityReceived" to (if (isMirrorPending) 0L else safeQty),
                            "referenceNo" to resolvedSj.ifBlank { null },
                            "sentBy" to submittedEmail.ifBlank { null },
                            "sentAt" to FieldValue.serverTimestamp(),
                            "pairedTransferOutId" to primaryRef.id,
                            "submittedByEmail" to submittedEmail.ifBlank { null },
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }.mapValues { it.value!! }
                        pendingOps.add(mirrorRef to mirrorPayload)
                    }
                }
            }

            pendingOps.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, payload) -> batch.set(ref, payload) }
                batch.commit().await()
            }
            Result.success(cleanDestinations.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun confirmOrRejectShipmentReceipt(
        workspaceOwnerUid: String,
        movementId: String,
        targetStatus: MovementStatus,
        quantityReceived: Long,
        previousBranchStock: Long,
        confirmationNote: String
    ): Result<Unit> {
        val docPath = "users/$workspaceOwnerUid/stock_movements/$movementId"
        return try {
            requireSignedInUid()
            val confirmerEmail = currentEmailLower().take(120)
            require(confirmerEmail.isNotBlank()) { "Email akun tidak valid untuk konfirmasi." }
            require(movementId.isNotBlank()) { "ID pengiriman tidak valid." }
            require(
                targetStatus == MovementStatus.CONFIRMED ||
                    targetStatus == MovementStatus.DISPUTED ||
                    targetStatus == MovementStatus.REJECTED
            ) { "Status konfirmasi tidak valid." }

            val cleanNote = confirmationNote.trim().take(300)
            if (targetStatus == MovementStatus.DISPUTED || targetStatus == MovementStatus.REJECTED) {
                require(cleanNote.length >= 3) {
                    "Catatan alasan selisih atau penolakan wajib diisi minimal 3 karakter."
                }
            }

            val ref = movementsRef(workspaceOwnerUid).document(movementId)
            db.runTransaction { transaction ->
                val snapshot = transaction.get(ref)
                if (!snapshot.exists()) {
                    throw IllegalStateException("Dokumen kiriman tidak ditemukan.")
                }
                val currentStatus = snapshot.getString("status").orEmpty()
                if (currentStatus != MovementStatus.PENDING.name) {
                    throw IllegalStateException("Kiriman ini sudah dikonfirmasi atau diproses sebelumnya.")
                }
                val movType = MovementType.fromRaw(snapshot.getString("type"))
                if (movType !in setOf(MovementType.IN_NEW, MovementType.IN_REGULAR, MovementType.TRANSFER_IN)) {
                    throw IllegalStateException("Hanya kiriman masuk cabang yang dapat dikonfirmasi.")
                }

                val existingQty = snapshot.getLong("qty") ?: 0L
                val existingSent = snapshot.getLong("quantitySent")?.takeIf { it > 0L } ?: existingQty
                if (existingSent < 1L) {
                    throw IllegalStateException("Jumlah kiriman tidak valid.")
                }

                val resolvedReceivedQty: Long
                val resolvedDocQty: Long
                when (targetStatus) {
                    MovementStatus.CONFIRMED -> {
                        resolvedReceivedQty = existingSent
                        resolvedDocQty = existingSent
                    }
                    MovementStatus.DISPUTED -> {
                        val safeReceived = quantityReceived.coerceIn(1L, MAX_QTY_DAILY)
                        resolvedReceivedQty = safeReceived
                        resolvedDocQty = safeReceived
                    }
                    MovementStatus.REJECTED -> {
                        resolvedReceivedQty = 0L
                        resolvedDocQty = existingQty.coerceIn(1L, MAX_QTY_DAILY)
                    }
                    MovementStatus.PENDING -> throw IllegalStateException("Status tidak valid.")
                }

                val safePrevStock = previousBranchStock.coerceIn(-100_000_000L, 100_000_000L)
                val safeFinalStock = if (targetStatus == MovementStatus.REJECTED) {
                    safePrevStock
                } else {
                    (safePrevStock + resolvedReceivedQty).coerceIn(-100_000_000L, 100_000_000L)
                }

                val updates = hashMapOf<String, Any>(
                    "status" to targetStatus.name,
                    "quantityReceived" to resolvedReceivedQty,
                    "qty" to resolvedDocQty,
                    "previousStock" to safePrevStock,
                    "finalStock" to safeFinalStock,
                    "confirmedBy" to confirmerEmail,
                    "confirmedAt" to FieldValue.serverTimestamp(),
                    "confirmationNote" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                transaction.update(ref, updates)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun approveOrRejectReturn(
        workspaceOwnerUid: String,
        movementId: String,
        approve: Boolean,
        approvalNote: String
    ): Result<Unit> {
        val docPath = "users/$workspaceOwnerUid/stock_movements/$movementId"
        return try {
            requireSignedInUid()
            val approverEmail = currentEmailLower().take(120)
            require(approverEmail.isNotBlank()) { "Email akun tidak valid untuk persetujuan retur." }
            require(movementId.isNotBlank()) { "ID dokumen retur tidak valid." }

            val cleanNote = approvalNote.trim().take(300)
            if (!approve) {
                require(cleanNote.length >= 3) {
                    "Alasan penolakan retur wajib diisi minimal 3 karakter."
                }
            }

            val ref = movementsRef(workspaceOwnerUid).document(movementId)
            db.runTransaction { transaction ->
                val snapshot = transaction.get(ref)
                if (!snapshot.exists()) {
                    throw IllegalStateException("Dokumen retur tidak ditemukan.")
                }
                val currentStatus = snapshot.getString("status").orEmpty()
                if (currentStatus != MovementStatus.PENDING.name) {
                    throw IllegalStateException("Retur ini sudah diproses sebelumnya.")
                }
                val movType = MovementType.fromRaw(snapshot.getString("type"))
                if (!movType.isReturnType) {
                    throw IllegalStateException("Hanya dokumen retur yang memerlukan persetujuan SPV.")
                }
                val existingQty = snapshot.getLong("qty") ?: 0L
                val existingSent = snapshot.getLong("quantitySent")?.takeIf { it > 0L } ?: existingQty
                if (existingSent < 1L) {
                    throw IllegalStateException("Jumlah retur tidak valid.")
                }
                val targetStatus = if (approve) MovementStatus.CONFIRMED else MovementStatus.REJECTED
                val receivedQty = if (approve) existingSent else 0L
                val updates = hashMapOf<String, Any>(
                    "status" to targetStatus.name,
                    "quantityReceived" to receivedQty,
                    "qty" to existingSent,
                    "confirmedBy" to approverEmail,
                    "confirmedAt" to FieldValue.serverTimestamp(),
                    "confirmationNote" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                transaction.update(ref, updates)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateStockMovement(
        workspaceOwnerUid: String,
        movementId: String,
        dateKey: String,
        qty: Long,
        unitPrice: Long,
        note: String,
        stockBucket: StockBucket? = null,
        productCategory: ProductCategory? = null,
        sku: String? = null,
        size: String? = null
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid/stock_movements/$movementId"
        return try {
            val uid = requireSignedInUid()
            val emailLower = currentEmailLower()
            require(movementId.isNotBlank()) { "ID pergerakan stok tidak valid." }

            val ref = movementsRef(workspaceOwnerUid).document(movementId)
            docPath = ref.path
            val existingSnap = ref.get().await()
            require(existingSnap.exists()) { "Dokumen pergerakan stok tidak ditemukan." }

            val existingType = MovementType.fromRaw(existingSnap.getString("type"))
            val existingStoreId = existingSnap.getString("storeId").orEmpty()
            val existingStatus = MovementStatus.fromRaw(existingSnap.getString("status"))
            val isOwner = uid == workspaceOwnerUid && emailLower == APP_OWNER_EMAIL

            if (!isOwner) {
                val profileSnap = userDocRef(workspaceOwnerUid).get().await()
                val spgEmails = (profileSnap.get("spgEmails") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.map { it.trim().lowercase(Locale.US) }
                    .orEmpty()
                val role = parseSpgRoleMap(profileSnap.get("spgRoleMap"))[emailLower]
                val isAuthorizedRole = emailLower in spgEmails &&
                    (role == AccessRole.SPV || role == AccessRole.GUDANG)
                require(isAuthorizedRole) {
                    "Hanya akun SPV, Gudang, atau Owner yang memiliki izin mengedit transaksi ini."
                }
                require(existingType.isReturnType) {
                    "Akun SPV/Gudang hanya diizinkan mengedit transaksi retur yang sudah tersimpan."
                }
                val mappedStores = parseSpgStoreMap(profileSnap.get("spgStoreMap"))[emailLower].orEmpty()
                val isGudangWarehouse = role == AccessRole.GUDANG && (existingStoreId == "HO" || existingStoreId == "GUDANG_HO")
                require(mappedStores.isEmpty() || isGudangWarehouse || existingStoreId in mappedStores) {
                    "Akun ini tidak memiliki akses mengedit retur pada toko tersebut."
                }
            }

            val (year, month) = parseDateKeyParts(dateKey)
            val safeQty = qty.coerceIn(1L, 10_000_000L)
            val safePrice = unitPrice.coerceIn(0L, 100_000_000_000L)
            val safeSubtotal = (safeQty * safePrice).coerceIn(0L, 100_000_000_000L)
            val cleanNote = note.trim().take(200)
            val sjNo = splitSjAndNote(cleanNote).first
                .ifBlank { extractManualSjReference(cleanNote) }
                .take(60)

            val updates = mutableMapOf<String, Any>(
                "dateKey" to dateKey,
                "year" to year.toLong(),
                "monthIndex" to month.toLong(),
                "qty" to safeQty,
                "unitPrice" to safePrice,
                "subtotal" to safeSubtotal,
                "note" to cleanNote,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sku != null) {
                updates["sku"] = sku.trim().take(80)
            }
            if (size != null) {
                updates["size"] = GarmentSize.normalize(size)
            }
            if (sjNo.isNotBlank()) {
                updates["referenceNo"] = sjNo
            }
            if (existingType.isReturnType) {
                updates["quantitySent"] = safeQty
                updates["quantityReceived"] = when (existingStatus) {
                    MovementStatus.PENDING, MovementStatus.REJECTED -> 0L
                    MovementStatus.CONFIRMED, MovementStatus.DISPUTED -> safeQty
                }
                if (stockBucket != null) {
                    updates["stockBucket"] = stockBucket.name
                    if (existingType == MovementType.RETURN_OLD || existingType == MovementType.RETURN_NEW) {
                        updates["type"] = if (stockBucket == StockBucket.NEW) {
                            MovementType.RETURN_NEW.name
                        } else {
                            MovementType.RETURN_OLD.name
                        }
                    }
                }
                if (productCategory != null) {
                    updates["productCategory"] = productCategory.name
                }
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun requireOwnerOrSpvAccess(workspaceOwnerUid: String): String {
        val uid = requireSignedInUid()
        val emailLower = currentEmailLower()
        require(emailLower.isNotBlank()) { "Email Google tidak valid." }
        if (uid == workspaceOwnerUid && emailLower == APP_OWNER_EMAIL) return emailLower
        val profileSnap = userDocRef(workspaceOwnerUid).get().await()
        val spgEmails = (profileSnap.get("spgEmails") as? List<*>)
            ?.mapNotNull { it as? String }
            ?.map { it.trim().lowercase(Locale.US) }
            .orEmpty()
        val role = parseSpgRoleMap(profileSnap.get("spgRoleMap"))[emailLower]
        require(emailLower in spgEmails && role == AccessRole.SPV) {
            "Hanya Supervisor (SPV) atau Owner yang dapat mengatur skema diskon."
        }
        return emailLower
    }

    suspend fun saveDiscountScheme(
        workspaceOwnerUid: String,
        existingId: String?,
        label: String,
        firstPct: Int,
        secondPct: Int,
        description: String,
        active: Boolean,
        sortOrder: Int
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid/discount_schemes"
        return try {
            val actorEmail = requireOwnerOrSpvAccess(workspaceOwnerUid).take(120)
            val safeFirst = firstPct.coerceIn(0, 100)
            val safeSecond = secondPct.coerceIn(0, 100)
            val cleanLabel = label.trim().ifBlank { formatDiscountLabel(safeFirst, safeSecond) }.take(24)
            require(cleanLabel.isNotEmpty()) { "Label skema diskon wajib diisi." }
            val cleanDesc = description.trim().take(160)
            val safeOrder = sortOrder.coerceIn(0, 10_000)

            val existingRemoteDocs = discountSchemesRef(workspaceOwnerUid).get().await().documents
            val batch = db.batch()
            if (existingRemoteDocs.isEmpty()) {
                defaultDiscountSchemes(workspaceOwnerUid)
                    .filter { it.id != existingId }
                    .forEach { def ->
                        val seedRef = discountSchemesRef(workspaceOwnerUid).document(def.id)
                        batch.set(
                            seedRef,
                            mapOf<String, Any?>(
                                "userId" to workspaceOwnerUid,
                                "label" to def.label,
                                "firstPct" to def.firstPct,
                                "secondPct" to def.secondPct,
                                "description" to def.description,
                                "active" to def.active,
                                "sortOrder" to def.sortOrder,
                                "isDefault" to true,
                                "updatedByEmail" to actorEmail,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            ).filterValues { it != null }
                        )
                    }
            }

            if (existingId.isNullOrBlank()) {
                val newRef = discountSchemesRef(workspaceOwnerUid).document()
                docPath = newRef.path
                val payload = mapOf<String, Any?>(
                    "userId" to workspaceOwnerUid,
                    "label" to cleanLabel,
                    "firstPct" to safeFirst,
                    "secondPct" to safeSecond,
                    "description" to cleanDesc,
                    "active" to active,
                    "sortOrder" to safeOrder,
                    "isDefault" to false,
                    "updatedByEmail" to actorEmail,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(newRef, payload)
            } else {
                val targetRef = discountSchemesRef(workspaceOwnerUid).document(existingId)
                docPath = targetRef.path
                val existingDoc = existingRemoteDocs.firstOrNull { it.id == existingId }
                if (existingDoc != null && existingDoc.exists()) {
                    batch.update(
                        targetRef,
                        mapOf(
                            "label" to cleanLabel,
                            "firstPct" to safeFirst,
                            "secondPct" to safeSecond,
                            "description" to cleanDesc,
                            "active" to active,
                            "sortOrder" to safeOrder,
                            "updatedByEmail" to actorEmail,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val payload = mapOf<String, Any?>(
                        "userId" to workspaceOwnerUid,
                        "label" to cleanLabel,
                        "firstPct" to safeFirst,
                        "secondPct" to safeSecond,
                        "description" to cleanDesc,
                        "active" to active,
                        "sortOrder" to safeOrder,
                        "isDefault" to existingId.startsWith("default_"),
                        "updatedByEmail" to actorEmail,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    batch.set(targetRef, payload)
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleDiscountSchemeActive(
        workspaceOwnerUid: String,
        scheme: DiscountScheme,
        active: Boolean
    ): Result<Unit> = saveDiscountScheme(
        workspaceOwnerUid = workspaceOwnerUid,
        existingId = scheme.id,
        label = scheme.label,
        firstPct = scheme.firstPct,
        secondPct = scheme.secondPct,
        description = scheme.description,
        active = active,
        sortOrder = scheme.sortOrder
    )

    suspend fun deleteDiscountScheme(workspaceOwnerUid: String, schemeId: String): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid/discount_schemes/$schemeId"
        return try {
            requireOwnerOrSpvAccess(workspaceOwnerUid)
            require(schemeId.isNotBlank()) { "ID skema diskon tidak valid." }
            val ref = discountSchemesRef(workspaceOwnerUid).document(schemeId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun resetDiscountSchemesToDefaults(workspaceOwnerUid: String): Result<Unit> {
        val docPath = "users/$workspaceOwnerUid/discount_schemes"
        return try {
            val actorEmail = requireOwnerOrSpvAccess(workspaceOwnerUid).take(120)
            val existingDocs = discountSchemesRef(workspaceOwnerUid).get().await().documents
            val batch = db.batch()
            existingDocs.forEach { batch.delete(it.reference) }
            defaultDiscountSchemes(workspaceOwnerUid).forEach { def ->
                val ref = discountSchemesRef(workspaceOwnerUid).document(def.id)
                batch.set(
                    ref,
                    mapOf<String, Any?>(
                        "userId" to workspaceOwnerUid,
                        "label" to def.label,
                        "firstPct" to def.firstPct,
                        "secondPct" to def.secondPct,
                        "description" to def.description,
                        "active" to def.active,
                        "sortOrder" to def.sortOrder,
                        "isDefault" to true,
                        "updatedByEmail" to actorEmail,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveGudangStokAwal(
        workspaceOwnerUid: String,
        existingId: String?,
        dateKey: String,
        sku: String,
        productCategory: ProductCategory,
        stockBucket: StockBucket,
        qty: Long,
        note: String,
        size: String = ""
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid/stock_movements"
        return try {
            requireSignedInUid()
            val (year, month) = parseDateKeyParts(dateKey)
            val safeQty = qty.coerceIn(0L, MAX_QTY_DAILY)
            val cleanSku = sku.trim().take(80)
            val cleanSize = GarmentSize.normalize(size)
            val cleanNote = note.trim().take(200)
            val submittedEmail = currentEmailLower().take(120)

            if (existingId.isNullOrBlank()) {
                val ref = movementsRef(workspaceOwnerUid).document()
                docPath = ref.path
                val payload = mapOf<String, Any?>(
                    "userId" to workspaceOwnerUid,
                    "storeId" to "HO",
                    "storeName" to "Gudang HO (Pusat Distribusi)",
                    "channel" to SalesChannel.RAMAYANA.name,
                    "dateKey" to dateKey,
                    "year" to year.toLong(),
                    "monthIndex" to month.toLong(),
                    "type" to MovementType.STOK_AWAL.name,
                    "sku" to cleanSku,
                    "size" to cleanSize.ifBlank { null },
                    "stockBucket" to stockBucket.name,
                    "productCategory" to productCategory.name,
                    "qty" to safeQty,
                    "note" to cleanNote,
                    "status" to MovementStatus.CONFIRMED.name,
                    "submittedByEmail" to submittedEmail.ifBlank { null },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            } else {
                val ref = movementsRef(workspaceOwnerUid).document(existingId)
                docPath = ref.path
                val updates = mutableMapOf<String, Any>(
                    "dateKey" to dateKey,
                    "year" to year.toLong(),
                    "monthIndex" to month.toLong(),
                    "sku" to cleanSku,
                    "size" to cleanSize,
                    "productCategory" to productCategory.name,
                    "stockBucket" to stockBucket.name,
                    "qty" to safeQty,
                    "note" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (submittedEmail.isNotBlank()) {
                    updates["submittedByEmail"] = submittedEmail
                }
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStockMovement(workspaceOwnerUid: String, movementId: String): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid/stock_movements/$movementId"
        return try {
            requireSignedInUid()
            require(movementId.isNotBlank()) { "ID pergerakan stok tidak valid." }
            val ref = movementsRef(workspaceOwnerUid).document(movementId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveDailyEntry(
        workspaceOwnerUid: String,
        existingId: String?,
        channel: SalesChannel,
        storeId: String,
        storeName: String,
        spgName: String,
        dateKey: String,
        qty: Long,
        unitPrice: Long,
        discountLabel: String,
        discountAmount: Long,
        productCategory: ProductCategory,
        stockBucket: StockBucket,
        revenue: Long,
        status: EntryStatus,
        note: String
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid/daily_sales"
        return try {
            requireSignedInUid()
            val (year, month) = parseDateKeyParts(dateKey)
            val safeQty = qty.coerceIn(0L, MAX_QTY_DAILY)
            val safeUnitPrice = unitPrice.coerceIn(0L, MAX_REV_DAILY)
            val safeDiscount = discountAmount.coerceIn(0L, MAX_REV_DAILY)
            val safeRevenue = revenue.coerceIn(0L, MAX_REV_DAILY)
            val submittedEmail = currentEmailLower().take(120)

            if (existingId.isNullOrBlank()) {
                val docRef = dailyRef(workspaceOwnerUid).document()
                docPath = docRef.path
                val payload = mapOf<String, Any?>(
                    "userId" to workspaceOwnerUid,
                    "channel" to channel.name,
                    "storeId" to storeId.trim().take(128),
                    "storeName" to storeName.trim().take(60),
                    "spgName" to spgName.trim().take(60),
                    "dateKey" to dateKey,
                    "year" to year.toLong(),
                    "monthIndex" to month.toLong(),
                    "qty" to safeQty,
                    "unitPrice" to safeUnitPrice,
                    "discountLabel" to discountLabel.trim().take(20),
                    "discountAmount" to safeDiscount,
                    "productCategory" to productCategory.name,
                    "stockBucket" to stockBucket.name,
                    "revenue" to safeRevenue,
                    "status" to status.name,
                    "note" to note.trim().take(200),
                    "submittedByEmail" to submittedEmail.ifBlank { null },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val docRef = dailyRef(workspaceOwnerUid).document(existingId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "channel" to channel.name,
                        "storeId" to storeId.trim().take(128),
                        "storeName" to storeName.trim().take(60),
                        "spgName" to spgName.trim().take(60),
                        "dateKey" to dateKey,
                        "year" to year.toLong(),
                        "monthIndex" to month.toLong(),
                        "qty" to safeQty,
                        "unitPrice" to safeUnitPrice,
                        "discountLabel" to discountLabel.trim().take(20),
                        "discountAmount" to safeDiscount,
                        "productCategory" to productCategory.name,
                        "stockBucket" to stockBucket.name,
                        "revenue" to safeRevenue,
                        "status" to status.name,
                        "note" to note.trim().take(200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveDailyEntriesBatch(
        workspaceOwnerUid: String,
        channel: SalesChannel,
        storeId: String,
        storeName: String,
        spgName: String,
        dateKey: String,
        items: List<DailySaleItemDraft>,
        status: EntryStatus
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid/daily_sales"
        return try {
            requireSignedInUid()
            require(items.isNotEmpty()) { "Minimal 1 item barang harus ada di keranjang." }
            val (year, month) = parseDateKeyParts(dateKey)
            val submittedEmail = currentEmailLower().take(120)
            val batch = db.batch()
            items.forEach { item ->
                val safeQty = item.qty.coerceIn(1L, MAX_QTY_DAILY)
                val safeUnitPrice = item.unitPrice.coerceIn(0L, MAX_REV_DAILY)
                val safeDiscount = item.discountAmount.coerceIn(0L, MAX_REV_DAILY)
                val safeRevenue = item.netTotal.coerceIn(0L, MAX_REV_DAILY)
                val docRef = dailyRef(workspaceOwnerUid).document()
                docPath = docRef.path
                val payload = mapOf<String, Any?>(
                    "userId" to workspaceOwnerUid,
                    "channel" to channel.name,
                    "storeId" to storeId.trim().take(128),
                    "storeName" to storeName.trim().take(60),
                    "spgName" to spgName.trim().take(60),
                    "dateKey" to dateKey,
                    "year" to year.toLong(),
                    "monthIndex" to month.toLong(),
                    "qty" to safeQty,
                    "unitPrice" to safeUnitPrice,
                    "discountLabel" to item.resolvedScheme.storedLabel.take(20),
                    "discountAmount" to safeDiscount,
                    "productCategory" to item.category.name,
                    "stockBucket" to item.bucket.name,
                    "revenue" to safeRevenue,
                    "status" to status.name,
                    "note" to "",
                    "submittedByEmail" to submittedEmail.ifBlank { null },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(docRef, payload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDailyEntry(workspaceOwnerUid: String, entryId: String): Result<Unit> {
        var docPath = "users/$workspaceOwnerUid/daily_sales/$entryId"
        return try {
            requireSignedInUid()
            require(entryId.isNotBlank()) { "ID entri harian tidak valid." }
            val ref = dailyRef(workspaceOwnerUid).document(entryId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Admin-only cleanup: deletes ALL documents across stores, daily_sales, stock_movements,
     * and any legacy monthly_sheets docs without re-seeding anything. Preserves spgEmails/ownerEmail
     * so registered SPG phones remain linked and synced to the empty database.
     */
    suspend fun purgeAllData(workspaceOwnerUid: String): Result<Int> {
        var docPath = "users/$workspaceOwnerUid"
        return try {
            val uid = requireSignedInUid()
            require(uid == workspaceOwnerUid && currentEmailLower() == APP_OWNER_EMAIL) {
                "Hanya Owner yang dapat menghapus seluruh data di Firebase."
            }
            val storeDocs = storesRef(workspaceOwnerUid).get().await().documents
            val salesDocs = dailyRef(workspaceOwnerUid).get().await().documents
            val movDocs = movementsRef(workspaceOwnerUid).get().await().documents
            val legacyMonthlyDocs = legacyMonthlyRef(workspaceOwnerUid).get().await().documents

            val toDelete = storeDocs + salesDocs + movDocs + legacyMonthlyDocs
            toDelete.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }

            docPath = "users/$workspaceOwnerUid"
            val profileRef = userDocRef(workspaceOwnerUid)
            if (profileRef.get().await().exists()) {
                profileRef.update(
                    mapOf(
                        "storeName" to DEFAULT_STORE_NAME,
                        "dailyTarget" to 0L,
                        "ramayanaNote" to "",
                        "matahariNote" to "",
                        "gudangInitialStock" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(toDelete.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val DEFAULT_STORE_NAME = "IE-BE Sales"
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
        private const val MAX_QTY_SHEET = 100_000_000L
        private const val MAX_REV_SHEET = 1_000_000_000_000L
        private const val MAX_QTY_DAILY = 10_000_000L
        private const val MAX_REV_DAILY = 100_000_000_000L
    }
}
