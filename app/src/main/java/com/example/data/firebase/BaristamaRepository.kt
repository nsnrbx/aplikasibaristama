package com.example.data.firebase

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.R
import com.example.util.ApkInspectInfo
import com.example.util.ApkUpdateUtils
import com.example.util.DateUtils
import com.example.data.model.Achievement
import com.example.data.model.AgendaEvent
import com.example.data.model.Announcement
import com.example.data.model.AppRole
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.AttendanceStatus
import com.example.data.model.BaristamaAppConfig
import com.example.data.model.GalleryPhoto
import com.example.data.model.InventoryItem
import com.example.data.model.InventoryTransaction
import com.example.data.model.LearningMaterial
import com.example.data.model.MemberAssessment
import com.example.data.model.QuizAttempt
import com.example.data.model.QuizQuestion
import com.example.data.model.ScoutMember
import com.example.data.model.SkuSkkItem
import com.example.data.model.SkuSkkStatus
import com.example.data.model.StaffAccount
import com.example.data.model.UserPresence
import com.example.data.model.UserWorkspace
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

data class OnlineMemberSession(
    val account: StaffAccount,
    val hostUserId: String
)

sealed interface MemberLoginOutcome {
    data class Success(val session: OnlineMemberSession) : MemberLoginOutcome
    data class Inactive(val fullName: String) : MemberLoginOutcome
    data object NotFound : MemberLoginOutcome
}

class BaristamaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val appContext: Context? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth,
        appContext = context.applicationContext
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    @Volatile
    private var writeCooldownUntilMs: Long = 0L

    fun isInWriteCooldown(): Boolean = System.currentTimeMillis() < writeCooldownUntilMs

    fun markWriteCooldown(durationMs: Long = 90_000L) {
        writeCooldownUntilMs = System.currentTimeMillis() + durationMs
    }

    private fun cooldownException(): FirebaseFirestoreException =
        FirebaseFirestoreException(
            "Server sedang sibuk sementara.",
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
        )

    fun isQuotaExceededError(error: Throwable?): Boolean {
        if (error == null) return false
        return generateSequence(error) { it.cause }.any { cause ->
            (cause is FirebaseFirestoreException &&
                cause.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED) ||
                cause.message?.let { msg ->
                    val lower = msg.lowercase()
                    lower.contains("quota exceeded") ||
                        lower.contains("free daily write") ||
                        lower.contains("resource_exhausted") ||
                        lower.contains("http 429")
                } == true
        }
    }

    fun friendlyErrorMessage(error: Throwable?, fallback: String): String {
        if (error == null) return fallback
        if (isQuotaExceededError(error)) {
            markWriteCooldown()
            return "Server sedang sibuk. Perubahan tersimpan di perangkat."
        }
        val firestoreErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        val root = generateSequence(error) { it.cause }
            .firstOrNull { it !is CancellationException }
            ?: error
        return when {
            firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED -> {
                val signedEmail = auth.currentUser?.email.orEmpty()
                if (isAllowedAdminEmail(signedEmail)) {
                    "Server menolak perubahan data SKU/SKK. Coba simpan ulang atau perbarui sesi Admin ($signedEmail)."
                } else {
                    "Izin akses ditolak server. Pastikan login sebagai Admin $ALLOWED_ADMIN_EMAIL."
                }
            }
            firestoreErr?.code == FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "Sesi login Admin berakhir. Silakan login ulang dengan Google."
            root is TimeoutCancellationException ||
                root.message?.contains("timeout", ignoreCase = true) == true ->
                "Koneksi internet terlalu lambat atau timeout. Silakan coba lagi."
            else -> root.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
        }
    }

    fun normalizeMemberUsername(raw: String): String =
        raw.trim().filterNot { it.isWhitespace() }.removePrefix("@")

    fun computeMemberLoginKey(username: String, pinCode: String): String {
        val normalized = "${username.trim().lowercase()}|${pinCode.trim()}"
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    suspend fun authenticateMemberOnline(
        username: String,
        pinCode: String
    ): Result<MemberLoginOutcome> {
        val rawCleanUser = username.trim().filterNot { it.isWhitespace() }
        val cleanUser = rawCleanUser.removePrefix("@")
        val cleanPin = pinCode.trim().filter { it.isLetterOrDigit() }
        if (cleanUser.length < 2 || cleanPin.length < 4) {
            return Result.success(MemberLoginOutcome.NotFound)
        }

        val userCandidates = listOf(cleanUser, rawCleanUser, "@$cleanUser")
            .filter { it.length >= 2 }
            .distinctBy { it.lowercase() }
        val pinCandidates = listOf(cleanPin, cleanPin.lowercase(), cleanPin.uppercase()).distinct()
        val keysToTry = buildList {
            for (u in userCandidates) {
                for (p in pinCandidates) {
                    add(computeMemberLoginKey(u, p) to p)
                }
            }
        }.distinctBy { it.first }

        var lastNetworkError: Exception? = null
        var anyServerResponse = false

        val lookupResults = try {
            coroutineScope {
                keysToTry.map { (loginKey, matchedPin) ->
                    async {
                        val path = "memberLogins/$loginKey"
                        val docRef = db.collection("memberLogins").document(loginKey)
                        val snap = try {
                            withTimeout(10_000L) { docRef.get(Source.SERVER).await() }.also {
                                anyServerResponse = true
                            }
                        } catch (e: CancellationException) {
                            if (e is TimeoutCancellationException) {
                                lastNetworkError = e
                                runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                            } else {
                                throw e
                            }
                        } catch (e: Exception) {
                            val firestoreErr = generateSequence(e as Throwable) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                                handleFirestoreError(e, OperationType.GET, path)
                                throw e
                            }
                            lastNetworkError = e
                            runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                        }
                        matchedPin to snap
                    }
                }.awaitAll()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val resolvedEntries = lookupResults.mapNotNull { (matchedPin, snap) ->
            if (snap == null || !snap.exists()) return@mapNotNull null
            val hostUserId = snap.getString("hostUserId").orEmpty()
            if (hostUserId.isBlank()) return@mapNotNull null
            val active = snap.getBoolean("active") ?: false
            val staffId = snap.getString("staffId").orEmpty()
            val uname = snap.getString("username").orEmpty().ifBlank { cleanUser }
            val fullName = snap.getString("fullName").orEmpty().ifBlank { uname }
            val role = snap.getString("role").orEmpty().ifBlank { "ANGGOTA" }
            val linkedMemberId = snap.getString("linkedMemberId").orEmpty()
            Triple(
                active,
                fullName,
                OnlineMemberSession(
                    account = StaffAccount(
                        id = staffId,
                        userId = hostUserId,
                        username = uname,
                        pinCode = matchedPin,
                        fullName = fullName,
                        role = role,
                        linkedMemberId = linkedMemberId,
                        active = active
                    ),
                    hostUserId = hostUserId
                )
            )
        }

        resolvedEntries.firstOrNull { it.first }?.let { (_, _, session) ->
            val signedInUid = auth.currentUser?.uid.orEmpty()
            var healedSession = session
            if (signedInUid.isNotBlank() &&
                signedInUid == session.hostUserId &&
                session.account.appRole == AppRole.ANGGOTA &&
                session.account.linkedMemberId.isBlank()
            ) {
                runCatching {
                    val memberDocs = userDoc(signedInUid).collection("members").get().await().documents
                    val targetName = session.account.fullName.trim().replace(Regex("\\s+"), " ")
                    val targetUser = normalizeMemberUsername(session.account.username)
                    val matchedMemberId = memberDocs.firstOrNull { doc ->
                        val docName = doc.getString("fullName")?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
                        val docNia = doc.getString("nia")?.trim().orEmpty()
                        docName.equals(targetName, ignoreCase = true) ||
                            docNia.equals(targetUser, ignoreCase = true)
                    }?.id.orEmpty()
                    if (matchedMemberId.isNotBlank()) {
                        val updatedAcc = session.account.copy(linkedMemberId = matchedMemberId)
                        if (updatedAcc.id.isNotBlank()) {
                            userDoc(signedInUid).collection("staffAccounts").document(updatedAcc.id)
                                .update(
                                    mapOf(
                                        "linkedMemberId" to matchedMemberId,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                            upsertMemberLoginIndex(signedInUid, updatedAcc.id, updatedAcc)
                        }
                        healedSession = session.copy(account = updatedAcc)
                    }
                }
            }
            return Result.success(MemberLoginOutcome.Success(healedSession))
        }
        resolvedEntries.firstOrNull()?.let { (_, fullName, _) ->
            return Result.success(MemberLoginOutcome.Inactive(fullName))
        }

        // Shared-device resilience: if an Admin account is signed in on this device ("Kunci ke Login Anggota"),
        // verify directly against the signed-in host's staffAccounts and self-heal memberLogins.
        val signedInUid = auth.currentUser?.uid.orEmpty()
        if (signedInUid.isNotBlank()) {
            val directStaffDocs = runCatching {
                userDoc(signedInUid).collection("staffAccounts").get().await()
            }.getOrNull()
            val matchedDoc = directStaffDocs?.documents?.firstOrNull { doc ->
                val acc = doc.toObject(StaffAccount::class.java) ?: return@firstOrNull false
                val storedUser = normalizeMemberUsername(acc.username)
                val storedPin = acc.pinCode.trim().filter { it.isLetterOrDigit() }
                storedUser.equals(cleanUser, ignoreCase = true) &&
                    storedPin.equals(cleanPin, ignoreCase = true)
            }
            val matchedAcc = matchedDoc?.toObject(StaffAccount::class.java)?.copy(
                id = matchedDoc.id,
                userId = signedInUid
            )
            if (matchedAcc != null) {
                if (!matchedAcc.active) {
                    return Result.success(MemberLoginOutcome.Inactive(matchedAcc.fullName.ifBlank { cleanUser }))
                }
                runCatching { upsertMemberLoginIndex(signedInUid, matchedAcc.id, matchedAcc) }
                return Result.success(
                    MemberLoginOutcome.Success(
                        OnlineMemberSession(account = matchedAcc, hostUserId = signedInUid)
                    )
                )
            }
        }

        val netErr = lastNetworkError
        if (!anyServerResponse && netErr != null) {
            return Result.failure(netErr)
        }
        return Result.success(MemberLoginOutcome.NotFound)
    }

    private fun <T> observeSubcollection(
        uid: String,
        collectionName: String,
        clazz: Class<T>,
        requireOwnerAuth: Boolean = true
    ): Flow<List<T>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val currentUid = auth.currentUser?.uid
        if (requireOwnerAuth && (currentUid.isNullOrBlank() || currentUid != uid)) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/$collectionName"
        emitAll(
            userDoc(uid).collection(collectionName)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        clazz,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .retryWhen { error, attempt ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    val isTransient = firestoreError?.code in setOf(
                        FirebaseFirestoreException.Code.UNAVAILABLE,
                        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                        FirebaseFirestoreException.Code.ABORTED
                    )
                    if (isTransient && attempt < 3) {
                        delay(1_500L * (attempt + 1))
                        true
                    } else {
                        false
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSingleMember(uid: String, memberId: String): Flow<List<ScoutMember>> = flow {
        if (uid.isBlank() || memberId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/members/$memberId"
        emitAll(
            userDoc(uid).collection("members").document(memberId)
                .snapshots()
                .map { snapshot ->
                    val member = snapshot.toObject(
                        ScoutMember::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    listOfNotNull(member)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeStaffAccounts(uid: String): Flow<List<StaffAccount>> =
        observeSubcollection(uid, "staffAccounts", StaffAccount::class.java, requireOwnerAuth = true)

    fun observeMembers(uid: String): Flow<List<ScoutMember>> =
        observeSubcollection(uid, "members", ScoutMember::class.java, requireOwnerAuth = true)

    fun observeAttendanceSessions(uid: String, allowStudentRead: Boolean = false): Flow<List<AttendanceSession>> =
        observeSubcollection(uid, "attendanceSessions", AttendanceSession::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeAttendanceRecords(uid: String, allowStudentRead: Boolean = false): Flow<List<AttendanceRecord>> =
        observeSubcollection(uid, "attendanceRecords", AttendanceRecord::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeLearningMaterials(uid: String, allowStudentRead: Boolean = false): Flow<List<LearningMaterial>> =
        observeSubcollection(uid, "learningMaterials", LearningMaterial::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeQuizQuestions(uid: String, allowStudentRead: Boolean = false): Flow<List<QuizQuestion>> =
        observeSubcollection(uid, "quizQuestions", QuizQuestion::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeQuizAttempts(uid: String, allowStudentRead: Boolean = false): Flow<List<QuizAttempt>> =
        observeSubcollection(uid, "quizAttempts", QuizAttempt::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeAgendaEvents(uid: String, allowStudentRead: Boolean = false): Flow<List<AgendaEvent>> =
        observeSubcollection(uid, "agendaEvents", AgendaEvent::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeAssessments(uid: String, allowStudentRead: Boolean = false): Flow<List<MemberAssessment>> =
        observeSubcollection(uid, "assessments", MemberAssessment::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeSkuSkkItems(uid: String, allowStudentRead: Boolean = false): Flow<List<SkuSkkItem>> =
        observeSubcollection(uid, "skuSkkItems", SkuSkkItem::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeSkuSkkStatuses(uid: String, allowStudentRead: Boolean = false): Flow<List<SkuSkkStatus>> =
        observeSubcollection(uid, "skuSkkStatuses", SkuSkkStatus::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeAchievements(uid: String, allowStudentRead: Boolean = false): Flow<List<Achievement>> =
        observeSubcollection(uid, "achievements", Achievement::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeInventoryItems(uid: String): Flow<List<InventoryItem>> =
        observeSubcollection(uid, "inventoryItems", InventoryItem::class.java, requireOwnerAuth = true)

    fun observeInventoryTransactions(uid: String): Flow<List<InventoryTransaction>> =
        observeSubcollection(uid, "inventoryTransactions", InventoryTransaction::class.java, requireOwnerAuth = true)

    fun observeGalleryPhotos(uid: String, allowStudentRead: Boolean = false): Flow<List<GalleryPhoto>> =
        observeSubcollection(uid, "galleryPhotos", GalleryPhoto::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeAnnouncements(uid: String, allowStudentRead: Boolean = false): Flow<List<Announcement>> =
        observeSubcollection(uid, "announcements", Announcement::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeAppConfig(uid: String, allowStudentRead: Boolean = false): Flow<List<BaristamaAppConfig>> =
        observeSubcollection(uid, "appConfig", BaristamaAppConfig::class.java, requireOwnerAuth = !allowStudentRead)

    fun observeUserPresence(uid: String): Flow<List<UserPresence>> =
        observeSubcollection(uid, "memberPresence", UserPresence::class.java, requireOwnerAuth = true)

    fun observeMemberLoginAccount(username: String, pinCode: String): Flow<OnlineMemberSession?> = flow {
        val cleanUser = normalizeMemberUsername(username)
        val cleanPin = pinCode.trim().filter { it.isLetterOrDigit() }
        if (cleanUser.length < 2 || cleanPin.length < 4) {
            emit(null)
            return@flow
        }
        val loginKey = computeMemberLoginKey(cleanUser, cleanPin)
        emitAll(
            db.collection("memberLogins").document(loginKey)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) return@map null
                    val hostUserId = snap.getString("hostUserId").orEmpty()
                    if (hostUserId.isBlank()) return@map null
                    val active = snap.getBoolean("active") ?: false
                    val staffId = snap.getString("staffId").orEmpty()
                    val uname = snap.getString("username").orEmpty().ifBlank { cleanUser }
                    val fullName = snap.getString("fullName").orEmpty().ifBlank { uname }
                    val role = snap.getString("role").orEmpty().ifBlank { "ANGGOTA" }
                    val linkedMemberId = snap.getString("linkedMemberId").orEmpty()
                    OnlineMemberSession(
                        account = StaffAccount(
                            id = staffId,
                            userId = hostUserId,
                            username = uname,
                            pinCode = cleanPin,
                            fullName = fullName,
                            role = role,
                            linkedMemberId = linkedMemberId,
                            active = active
                        ),
                        hostUserId = hostUserId
                    )
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                }
        )
    }

    suspend fun updateUserPresence(
        hostUserId: String,
        memberId: String,
        staffId: String,
        fullName: String,
        online: Boolean
    ): Result<Unit> {
        if (isInWriteCooldown()) return Result.success(Unit)
        val uid = hostUserId.trim().ifBlank { auth.currentUser?.uid.orEmpty() }
        if (uid.isBlank()) return Result.success(Unit)
        val cleanMemberId = memberId.trim().take(128)
        val cleanStaffId = staffId.trim().take(128)
        val rawDocId = cleanMemberId.ifBlank {
            if (cleanStaffId.isNotBlank()) "staff_$cleanStaffId" else return Result.success(Unit)
        }
        val safeDocId = rawDocId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        if (safeDocId.isBlank()) return Result.success(Unit)
        val docRef = userDoc(uid).collection("memberPresence").document(safeDocId)
        val presence = UserPresence(
            id = safeDocId,
            userId = uid,
            memberId = cleanMemberId,
            staffId = cleanStaffId,
            fullName = fullName.trim().ifBlank { "Anggota" }.take(120),
            online = online
        )
        return try {
            try {
                docRef.update(presence.toUpdateMap()).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                when (e.code) {
                    FirebaseFirestoreException.Code.NOT_FOUND ->
                        docRef.set(presence.toWriteMap(uid)).await()
                    FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> {
                        markWriteCooldown()
                        return Result.success(Unit)
                    }
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                        return Result.success(Unit)
                    else -> throw e
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) {
                markWriteCooldown()
                Result.success(Unit)
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun saveAppConfig(config: BaristamaAppConfig): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/appConfig/main"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("appConfig").document("main")
            try {
                ref.update(config.toUpdateMap()).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                    ref.set(config.toSaveMap(uid)).await()
                } else {
                    throw e
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun syncAdminInstalledVersion(
        uid: String,
        installedVersionCode: Int,
        installedVersionName: String
    ): Result<Unit> {
        if (uid.isBlank() || isInWriteCooldown()) return Result.success(Unit)
        val currentUid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (currentUid != uid) return Result.success(Unit)
        return try {
            val ref = userDoc(uid).collection("appConfig").document("main")
            val snap = withTimeout(6_000L) { ref.get(Source.SERVER).await() }
            if (!snap.exists()) {
                val seeded = BaristamaAppConfig(
                    latestAppVersionCode = installedVersionCode.toLong().coerceAtLeast(1L),
                    latestAppVersionName = installedVersionName.trim()
                )
                ref.set(seeded.toSaveMap(uid)).await()
            } else {
                val serverCode = snap.getLong("latestAppVersionCode") ?: 1L
                val serverName = snap.getString("latestAppVersionName").orEmpty().trim()
                val targetCode = installedVersionCode.toLong().coerceAtLeast(1L)
                val targetName = installedVersionName.trim()
                if (targetCode > serverCode || serverName.isBlank()) {
                    ref.update(
                        mapOf(
                            "latestAppVersionCode" to maxOf(serverCode, targetCode),
                            "latestAppVersionName" to if (targetCode > serverCode || serverName.isBlank()) targetName else serverName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) {
                markWriteCooldown()
                Result.success(Unit)
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun migrateCategoryNames(
        collectionName: String,
        renames: Map<String, String>
    ): Result<Unit> {
        if (renames.isEmpty()) return Result.success(Unit)
        return try {
            val uid = requireUserId()
            val colRef = userDoc(uid).collection(collectionName)
            val snap = colRef.get().await()
            val updates = snap.documents.mapNotNull { doc ->
                val currentCat = doc.getString("category").orEmpty()
                val newCat = renames[currentCat]
                if (!newCat.isNullOrBlank() && newCat != currentCat) {
                    doc.reference to newCat
                } else null
            }
            updates.chunked(300).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, newCat) ->
                    batch.update(
                        ref,
                        mapOf(
                            "category" to newCat,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}/$collectionName")
            Result.failure(e)
        }
    }

    suspend fun ensureWorkspaceSeeded(
        uid: String,
        displayName: String,
        email: String
    ): Result<Unit> {
        val docPath = "users/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Sesi pengguna berubah." }
            val snap = userDoc(uid).get().await()
            val workspace = snap.toObject(UserWorkspace::class.java)
            if (workspace != null && workspace.workspaceInitialized) {
                purgeLegacyDemoRecordsIfPresent(uid)
                return Result.success(Unit)
            }
            seedAllDemoData(uid, displayName, email)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun purgeLegacyDemoRecordsIfPresent(uid: String) {
        val hasOldMember = userDoc(uid).collection("members").document("mem_01").get().await().exists()
        val hasOldStaff = userDoc(uid).collection("staffAccounts").document("staff_pembina_1").get().await().exists()
        val hasOldStaffAdmin = userDoc(uid).collection("staffAccounts").document("staff_admin").get().await().exists()
        if (!hasOldMember && !hasOldStaff && !hasOldStaffAdmin) return

        val deletes = mutableListOf<com.google.firebase.firestore.DocumentReference>()
        BaristamaSeedData.LEGACY_DEMO_IDS.forEach { (col, ids) ->
            ids.forEach { id -> deletes += userDoc(uid).collection(col).document(id) }
        }
        deletes.chunked(350).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { ref -> batch.delete(ref) }
            batch.commit().await()
        }

        // Clean fictitious author names on seeded curriculum materials
        val matOps = BaristamaSeedData.learningMaterials()
        matOps.chunked(350).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { (id, mat) ->
                batch.set(userDoc(uid).collection("learningMaterials").document(id), mat.toCreateMap(uid))
            }
            batch.commit().await()
        }
    }

    suspend fun resetAndReseedDemoData(
        uid: String,
        displayName: String,
        email: String
    ): Result<Unit> {
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Sesi pengguna berubah." }
            val staffDocs = userDoc(uid).collection("staffAccounts").get().await()
            staffDocs.documents.forEach { doc ->
                val uname = doc.getString("username").orEmpty()
                val pin = doc.getString("pinCode").orEmpty()
                if (uname.isNotBlank() && pin.isNotBlank()) {
                    listOf(
                        computeMemberLoginKey(uname, pin),
                        computeMemberLoginKey(normalizeMemberUsername(uname), pin)
                    ).distinct().forEach { loginKey ->
                        runCatching { db.collection("memberLogins").document(loginKey).delete().await() }
                    }
                }
            }
            val collections = listOf(
                "staffAccounts", "members", "memberPresence", "attendanceSessions", "attendanceRecords",
                "learningMaterials", "quizQuestions", "quizAttempts", "agendaEvents",
                "assessments", "skuSkkStatuses", "achievements", "inventoryItems", "inventoryTransactions",
                "galleryPhotos", "announcements"
            )
            for (col in collections) {
                val docs = userDoc(uid).collection(col).get().await()
                val chunks = docs.documents.chunked(400)
                for (chunk in chunks) {
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            seedAllDemoData(uid, displayName, email)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    private suspend fun seedAllDemoData(
        uid: String,
        displayName: String,
        email: String
    ): Result<Unit> {
        val safeName = displayName.trim().ifBlank { "Admin Baristama" }.take(120)
        val safeEmail = email.trim().take(200)
        val workspacePayload = buildMap<String, Any> {
            put("userId", uid)
            put("displayName", safeName)
            if (safeEmail.isNotBlank()) put("email", safeEmail)
            put("workspaceInitialized", true)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
        val rootExists = userDoc(uid).get().await().exists()
        if (!rootExists) {
            userDoc(uid).set(workspacePayload).await()
        } else {
            userDoc(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "workspaceInitialized" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        // Only seed clean official curriculum & quiz bank (no fictitious names/data)
        val operations = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()
        BaristamaSeedData.learningMaterials().forEach { (id, item) ->
            operations += userDoc(uid).collection("learningMaterials").document(id) to item.toCreateMap(uid)
        }
        BaristamaSeedData.quizQuestions().forEach { (id, item) ->
            operations += userDoc(uid).collection("quizQuestions").document(id) to item.toCreateMap(uid)
        }

        operations.chunked(350).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { (ref, payload) -> batch.set(ref, payload) }
            batch.commit().await()
        }
        return Result.success(Unit)
    }

    private suspend fun createDoc(
        collectionName: String,
        payloadBuilder: (String) -> Map<String, Any>,
        docId: String? = null
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/$collectionName"
        return try {
            val uid = requireUserId()
            val colRef = userDoc(uid).collection(collectionName)
            val docRef = if (docId.isNullOrBlank()) colRef.document() else colRef.document(docId)
            path = docRef.path
            docRef.set(payloadBuilder(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun updateDoc(
        collectionName: String,
        docId: String,
        payload: Map<String, Any>
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/$collectionName/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank()) { "ID dokumen tidak boleh kosong" }
            val docRef = userDoc(uid).collection(collectionName).document(docId)
            path = docRef.path
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun deleteDoc(collectionName: String, docId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/$collectionName/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank()) { "ID dokumen tidak boleh kosong" }
            val docRef = userDoc(uid).collection(collectionName).document(docId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun upsertMemberLoginIndex(
        uid: String,
        staffId: String,
        account: StaffAccount
    ) {
        val cleanUsername = normalizeMemberUsername(account.username).take(60)
        val cleanFullName = account.fullName.trim().take(120)
        val cleanPin = account.pinCode.trim().filter { it.isLetterOrDigit() }.take(20)
        val cleanLinkedId = account.linkedMemberId.trim().take(128)
        val loginKey = computeMemberLoginKey(cleanUsername, cleanPin)
        val loginRef = db.collection("memberLogins").document(loginKey)
        val existing = try {
            withTimeout(4_000L) { loginRef.get(Source.SERVER).await() }
        } catch (e: TimeoutCancellationException) {
            runCatching { loginRef.get().await() }.getOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            runCatching { loginRef.get().await() }.getOrNull()
        }
        val payload = buildMap<String, Any> {
            put("hostUserId", uid)
            put("staffId", staffId)
            put("username", cleanUsername)
            put("fullName", cleanFullName)
            put("role", account.appRole.name)
            put("linkedMemberId", cleanLinkedId)
            put("active", account.active)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
        val updateMap = payload.toMutableMap().apply {
            remove("hostUserId")
            remove("createdAt")
        }

        if (existing?.exists() == true) {
            val existingHostUid = existing.getString("hostUserId").orEmpty()
            if (existingHostUid == uid) {
                try {
                    loginRef.update(updateMap).await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    runCatching { loginRef.delete().await() }
                    loginRef.set(payload).await()
                }
            } else {
                try {
                    loginRef.delete().await()
                    loginRef.set(payload).await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    throw IllegalStateException(
                        "Kombinasi Username & PIN ini sudah dipakai di akun Admin lain. Ubah username atau PIN agar unik."
                    )
                }
            }
        } else {
            // Try update first when existing status is unknown (e.g. offline/timeout) so we never fail createdAt immutability on set()
            try {
                loginRef.set(payload).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    try {
                        loginRef.update(updateMap).await()
                    } catch (uErr: CancellationException) {
                        throw uErr
                    } catch (_: Exception) {
                        runCatching { loginRef.delete().await() }
                        loginRef.set(payload).await()
                    }
                } else {
                    throw e
                }
            }
        }
    }

    suspend fun syncAllMemberLoginsForUser(uid: String): Result<Int> {
        if (isInWriteCooldown()) return Result.failure(cooldownException())
        return try {
            val staffDocs = runCatching {
                withTimeout(10_000L) { userDoc(uid).collection("staffAccounts").get(Source.SERVER).await() }
            }.getOrElse {
                userDoc(uid).collection("staffAccounts").get().await()
            }
            val memberDocs = runCatching {
                withTimeout(10_000L) { userDoc(uid).collection("members").get(Source.SERVER).await() }
            }.getOrElse {
                runCatching { userDoc(uid).collection("members").get().await() }.getOrNull()
            }
            val validMemberIds = memberDocs?.documents?.map { it.id }?.toSet().orEmpty()
            val memberIdByName = memberDocs?.documents
                ?.mapNotNull { doc ->
                    val name = doc.getString("fullName")?.trim()
                        ?.replace(Regex("\\s+"), " ")
                        ?.lowercase().orEmpty()
                    if (name.isBlank()) null else name to doc.id
                }
                ?.toMap()
                .orEmpty()
            val memberIdByNia = memberDocs?.documents
                ?.mapNotNull { doc ->
                    val nia = doc.getString("nia")?.trim()?.lowercase().orEmpty()
                    if (nia.isBlank()) null else nia to doc.id
                }
                ?.toMap()
                .orEmpty()

            var syncedCount = 0
            staffDocs.documents.forEach { doc ->
                val rawAcc = doc.toObject(StaffAccount::class.java)?.copy(id = doc.id) ?: return@forEach
                val normalizedName = rawAcc.fullName.trim().replace(Regex("\\s+"), " ").lowercase()
                val normalizedUser = normalizeMemberUsername(rawAcc.username)
                val existingLinkedValid = rawAcc.linkedMemberId.isNotBlank() &&
                    (memberDocs == null || rawAcc.linkedMemberId in validMemberIds)
                val resolvedId = if (rawAcc.appRole == AppRole.ANGGOTA) {
                    if (existingLinkedValid) {
                        rawAcc.linkedMemberId
                    } else {
                        memberIdByName[normalizedName]
                            ?: memberIdByNia[normalizedUser.lowercase()]
                            ?: ""
                    }
                } else {
                    if (existingLinkedValid) rawAcc.linkedMemberId else ""
                }
                val cleanPin = rawAcc.pinCode.trim().filter { it.isLetterOrDigit() }
                val needsUsernameClean = normalizedUser != rawAcc.username.trim()
                val needsPinClean = cleanPin != rawAcc.pinCode.trim()
                val acc = rawAcc.copy(
                    username = normalizedUser,
                    pinCode = cleanPin,
                    linkedMemberId = resolvedId
                )
                if (resolvedId != rawAcc.linkedMemberId || needsUsernameClean || needsPinClean) {
                    runCatching {
                        doc.reference.update(
                            buildMap {
                                put("username", acc.username)
                                if (cleanPin.length >= 4) put("pinCode", cleanPin)
                                put("linkedMemberId", acc.linkedMemberId)
                                put("updatedAt", FieldValue.serverTimestamp())
                            }
                        ).await()
                    }
                    if ((needsUsernameClean || needsPinClean) && rawAcc.username.isNotBlank() && rawAcc.pinCode.isNotBlank()) {
                        val legacyKey = computeMemberLoginKey(rawAcc.username, rawAcc.pinCode)
                        runCatching { db.collection("memberLogins").document(legacyKey).delete().await() }
                    }
                }
                if (acc.username.length >= 2 && acc.pinCode.length >= 4) {
                    val loginKey = computeMemberLoginKey(acc.username, acc.pinCode)
                    val existingLogin = runCatching {
                        db.collection("memberLogins").document(loginKey).get(Source.SERVER).await()
                    }.getOrNull()
                    val needsUpsert = existingLogin == null ||
                        !existingLogin.exists() ||
                        existingLogin.getString("hostUserId") != uid ||
                        existingLogin.getString("staffId") != doc.id ||
                        existingLogin.getBoolean("active") != acc.active ||
                        existingLogin.getString("linkedMemberId").orEmpty() != acc.linkedMemberId ||
                        existingLogin.getString("username").orEmpty() != acc.username ||
                        existingLogin.getString("fullName").orEmpty() != acc.fullName.trim() ||
                        existingLogin.getString("role").orEmpty() != acc.appRole.name
                    if (needsUpsert) {
                        runCatching {
                            upsertMemberLoginIndex(uid, doc.id, acc)
                            syncedCount++
                        }
                    }
                }
            }
            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Staff Accounts
    suspend fun saveStaffAccount(account: StaffAccount): Result<StaffAccount> {
        return try {
            val cleanUsername = normalizeMemberUsername(account.username).take(60)
            val cleanPin = account.pinCode.trim().filter { it.isLetterOrDigit() }.take(20)
            val cleanFullName = account.fullName.trim().take(120)
            require(cleanUsername.length >= 2) { "Username minimal 2 karakter (tanpa spasi & @)" }
            require(cleanPin.length >= 4) { "PIN minimal 4 karakter" }
            require(cleanFullName.length >= 2) { "Nama lengkap minimal 2 karakter" }

            val uid = requireUserId()
            val normalizedTargetName = cleanFullName.replace(Regex("\\s+"), " ")
            val (memberDocs, staffSnap) = coroutineScope {
                val membersAsync = async {
                    try {
                        withTimeout(4_000L) { userDoc(uid).collection("members").get(Source.SERVER).await() }
                    } catch (_: TimeoutCancellationException) {
                        runCatching { userDoc(uid).collection("members").get().await() }.getOrNull()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        runCatching { userDoc(uid).collection("members").get().await() }.getOrNull()
                    }
                }
                val staffAsync = async {
                    try {
                        withTimeout(4_000L) { userDoc(uid).collection("staffAccounts").get(Source.SERVER).await() }
                    } catch (_: TimeoutCancellationException) {
                        runCatching { userDoc(uid).collection("staffAccounts").get().await() }.getOrNull()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        runCatching { userDoc(uid).collection("staffAccounts").get().await() }.getOrNull()
                    }
                }
                membersAsync.await() to staffAsync.await()
            }
            val requestedLinkedId = account.linkedMemberId.trim()
            val linkedIdExists = requestedLinkedId.isNotBlank() &&
                (memberDocs == null || memberDocs.documents.isEmpty() || memberDocs.documents.any { it.id == requestedLinkedId })
            val resolvedLinkedId = if (account.appRole == AppRole.ANGGOTA) {
                if (linkedIdExists) {
                    requestedLinkedId
                } else {
                    memberDocs?.documents?.firstOrNull { doc ->
                        val docName = doc.getString("fullName")?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
                        val docNia = doc.getString("nia")?.trim().orEmpty()
                        docName.equals(normalizedTargetName, ignoreCase = true) ||
                            docNia.equals(cleanUsername, ignoreCase = true)
                    }?.id.orEmpty()
                }
            } else {
                if (linkedIdExists) requestedLinkedId else ""
            }

            val currentStaffDocs = staffSnap?.documents.orEmpty()

            var targetDocId = account.id.trim()
            if (targetDocId.isBlank()) {
                val reusableDoc = currentStaffDocs.firstOrNull { doc ->
                    val existingLinkedId = doc.getString("linkedMemberId").orEmpty().trim()
                    val existingName = doc.getString("fullName").orEmpty().trim().replace(Regex("\\s+"), " ")
                    val existingUsername = normalizeMemberUsername(doc.getString("username").orEmpty())
                    val existingRole = AppRole.fromRaw(doc.getString("role"))
                    (resolvedLinkedId.isNotBlank() && existingLinkedId == resolvedLinkedId) ||
                        (existingLinkedId.isBlank() &&
                            existingRole == AppRole.ANGGOTA &&
                            existingName.equals(normalizedTargetName, ignoreCase = true) &&
                            existingUsername.equals(cleanUsername, ignoreCase = true))
                }
                if (reusableDoc != null) {
                    targetDocId = reusableDoc.id
                }
            }

            val conflictDoc = currentStaffDocs.firstOrNull { doc ->
                doc.id != targetDocId &&
                    normalizeMemberUsername(doc.getString("username").orEmpty())
                        .equals(cleanUsername, ignoreCase = true)
            }
            if (conflictDoc != null) {
                val conflictName = conflictDoc.getString("fullName").orEmpty().ifBlank { cleanUsername }
                throw IllegalArgumentException(
                    "Username \"$cleanUsername\" sudah digunakan oleh $conflictName."
                )
            }

            val resolvedAccount = account.copy(
                id = targetDocId,
                userId = uid,
                username = cleanUsername,
                pinCode = cleanPin,
                fullName = cleanFullName,
                linkedMemberId = resolvedLinkedId
            )

            val projectId = getProjectId()
            val databaseId = getDatabaseId()
            val idToken = getFirebaseIdToken(forceRefresh = false)

            if (resolvedAccount.id.isBlank()) {
                val docRef = userDoc(uid).collection("staffAccounts").document()
                val newKey = computeMemberLoginKey(cleanUsername, cleanPin)
                val finalAcc = resolvedAccount.copy(id = docRef.id)
                if (idToken != null) {
                    val staffFields = buildStaffRestFields(uid, finalAcc, includeOwnerAndCreate = true)
                    val loginFields = buildMemberLoginRestFields(uid, docRef.id, finalAcc, includeHost = true)
                    val existingLogin = runCatching {
                        withTimeout(4_000L) { db.collection("memberLogins").document(newKey).get(Source.SERVER).await() }
                    }.getOrNull()
                    val canUpdateLogin = existingLogin?.exists() == true &&
                        existingLogin.getString("hostUserId") == uid &&
                        existingLogin.getTimestamp("createdAt") != null
                    if (existingLogin?.exists() == true && !canUpdateLogin) {
                        val preDelete = JSONArray().apply {
                            put(JSONObject().put("delete", restDocFullName(projectId, databaseId, "memberLogins/$newKey")))
                        }
                        runCatching { commitFirestoreWritesViaRest(projectId, databaseId, preDelete, idToken) }
                    }
                    val writes = JSONArray().apply {
                        if (canUpdateLogin) {
                            put(
                                buildRestWriteObj(
                                    projectId = projectId,
                                    databaseId = databaseId,
                                    docRelativePath = "memberLogins/$newKey",
                                    fields = buildMemberLoginRestFields(uid, docRef.id, finalAcc, includeHost = false),
                                    serverTimestampFields = listOf("updatedAt"),
                                    updateMaskFields = listOf("staffId", "username", "fullName", "role", "linkedMemberId", "active")
                                )
                            )
                        } else {
                            put(
                                buildRestWriteObj(
                                    projectId = projectId,
                                    databaseId = databaseId,
                                    docRelativePath = "memberLogins/$newKey",
                                    fields = loginFields,
                                    serverTimestampFields = listOf("createdAt", "updatedAt")
                                )
                            )
                        }
                        put(
                            buildRestWriteObj(
                                projectId = projectId,
                                databaseId = databaseId,
                                docRelativePath = docRef.path,
                                fields = staffFields,
                                serverTimestampFields = listOf("createdAt", "updatedAt")
                            )
                        )
                    }
                    commitFirestoreWritesViaRest(projectId, databaseId, writes, idToken)
                    runCatching { withTimeoutOrNull(2_000L) { docRef.get(Source.SERVER).await() } }
                } else {
                    withTimeout(12_000L) {
                        upsertMemberLoginIndex(uid, docRef.id, finalAcc)
                        docRef.set(finalAcc.toCreateMap(uid)).await()
                    }
                }
                Result.success(finalAcc)
            } else {
                val docRef = userDoc(uid).collection("staffAccounts").document(resolvedAccount.id)
                val oldSnap = currentStaffDocs.firstOrNull { it.id == resolvedAccount.id }
                    ?: try {
                        withTimeout(3_000L) { docRef.get(Source.SERVER).await() }
                    } catch (_: TimeoutCancellationException) {
                        runCatching { docRef.get().await() }.getOrNull()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        runCatching { docRef.get().await() }.getOrNull()
                    }
                val oldUsername = oldSnap?.getString("username").orEmpty()
                val oldPin = oldSnap?.getString("pinCode").orEmpty()
                val newKey = computeMemberLoginKey(resolvedAccount.username, resolvedAccount.pinCode)
                val staleKeys = if (oldUsername.isNotBlank() && oldPin.isNotBlank()) {
                    listOf(
                        computeMemberLoginKey(oldUsername, oldPin),
                        computeMemberLoginKey(normalizeMemberUsername(oldUsername), oldPin)
                    ).distinct().filter { it != newKey }
                } else {
                    emptyList()
                }

                if (idToken != null) {
                    val existingNewLogin = runCatching {
                        withTimeout(4_000L) { db.collection("memberLogins").document(newKey).get(Source.SERVER).await() }
                    }.getOrNull()

                    val canUpdateLogin = existingNewLogin?.exists() == true &&
                        existingNewLogin.getString("hostUserId") == uid &&
                        existingNewLogin.getTimestamp("createdAt") != null

                    val canPartialUpdateStaff = oldSnap?.exists() == true &&
                        oldSnap.getString("userId") == uid &&
                        oldSnap.getTimestamp("createdAt") != null

                    // Never place two writes for the same doc path in one REST :commit call
                    val preDeletes = JSONArray()
                    if (existingNewLogin?.exists() == true && !canUpdateLogin) {
                        preDeletes.put(JSONObject().put("delete", restDocFullName(projectId, databaseId, "memberLogins/$newKey")))
                    }
                    if (!canPartialUpdateStaff && oldSnap?.exists() == true) {
                        preDeletes.put(JSONObject().put("delete", restDocFullName(projectId, databaseId, docRef.path)))
                    }
                    if (preDeletes.length() > 0) {
                        runCatching { commitFirestoreWritesViaRest(projectId, databaseId, preDeletes, idToken) }
                    }

                    val writes = JSONArray().apply {
                        if (canUpdateLogin) {
                            put(
                                buildRestWriteObj(
                                    projectId = projectId,
                                    databaseId = databaseId,
                                    docRelativePath = "memberLogins/$newKey",
                                    fields = buildMemberLoginRestFields(uid, resolvedAccount.id, resolvedAccount, includeHost = false),
                                    serverTimestampFields = listOf("updatedAt"),
                                    updateMaskFields = listOf("staffId", "username", "fullName", "role", "linkedMemberId", "active")
                                )
                            )
                        } else {
                            put(
                                buildRestWriteObj(
                                    projectId = projectId,
                                    databaseId = databaseId,
                                    docRelativePath = "memberLogins/$newKey",
                                    fields = buildMemberLoginRestFields(uid, resolvedAccount.id, resolvedAccount, includeHost = true),
                                    serverTimestampFields = listOf("createdAt", "updatedAt")
                                )
                            )
                        }
                        staleKeys.forEach { stale ->
                            put(JSONObject().put("delete", restDocFullName(projectId, databaseId, "memberLogins/$stale")))
                        }
                        if (canPartialUpdateStaff) {
                            put(
                                buildRestWriteObj(
                                    projectId = projectId,
                                    databaseId = databaseId,
                                    docRelativePath = docRef.path,
                                    fields = buildStaffRestFields(uid, resolvedAccount, includeOwnerAndCreate = false),
                                    serverTimestampFields = listOf("updatedAt"),
                                    updateMaskFields = listOf("username", "pinCode", "fullName", "role", "linkedMemberId", "active")
                                )
                            )
                        } else {
                            put(
                                buildRestWriteObj(
                                    projectId = projectId,
                                    databaseId = databaseId,
                                    docRelativePath = docRef.path,
                                    fields = buildStaffRestFields(uid, resolvedAccount, includeOwnerAndCreate = true),
                                    serverTimestampFields = listOf("createdAt", "updatedAt")
                                )
                            )
                        }
                    }

                    try {
                        commitFirestoreWritesViaRest(projectId, databaseId, writes, idToken)
                    } catch (restErr: Exception) {
                        if (restErr is CancellationException) throw restErr
                        if (isQuotaExceededError(restErr)) throw restErr
                        if (restErr is FirebaseFirestoreException &&
                            restErr.code == FirebaseFirestoreException.Code.UNAUTHENTICATED
                        ) {
                            throw restErr
                        }
                        // Recreate cleanly in two steps only if document shape drifted on server
                        val deleteFirst = JSONArray().apply {
                            put(JSONObject().put("delete", restDocFullName(projectId, databaseId, docRef.path)))
                            put(JSONObject().put("delete", restDocFullName(projectId, databaseId, "memberLogins/$newKey")))
                        }
                        runCatching { commitFirestoreWritesViaRest(projectId, databaseId, deleteFirst, idToken) }
                        val createWrites = JSONArray().apply {
                            put(
                                buildRestWriteObj(
                                    projectId = projectId,
                                    databaseId = databaseId,
                                    docRelativePath = docRef.path,
                                    fields = buildStaffRestFields(uid, resolvedAccount, includeOwnerAndCreate = true),
                                    serverTimestampFields = listOf("createdAt", "updatedAt")
                                )
                            )
                            put(
                                buildRestWriteObj(
                                    projectId = projectId,
                                    databaseId = databaseId,
                                    docRelativePath = "memberLogins/$newKey",
                                    fields = buildMemberLoginRestFields(uid, resolvedAccount.id, resolvedAccount, includeHost = true),
                                    serverTimestampFields = listOf("createdAt", "updatedAt")
                                )
                            )
                        }
                        commitFirestoreWritesViaRest(projectId, databaseId, createWrites, idToken)
                    }
                    runCatching { withTimeoutOrNull(2_000L) { docRef.get(Source.SERVER).await() } }
                } else {
                    withTimeout(12_000L) {
                        upsertMemberLoginIndex(uid, resolvedAccount.id, resolvedAccount)
                        staleKeys.forEach { staleKey ->
                            runCatching { db.collection("memberLogins").document(staleKey).delete().await() }
                        }
                        try {
                            docRef.update(resolvedAccount.toUpdateMap()).await()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: FirebaseFirestoreException) {
                            if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                                docRef.set(resolvedAccount.toCreateMap(uid)).await()
                            } else {
                                runCatching { docRef.delete().await() }
                                docRef.set(resolvedAccount.toCreateMap(uid)).await()
                            }
                        } catch (_: Exception) {
                            runCatching { docRef.delete().await() }
                            docRef.set(resolvedAccount.toCreateMap(uid)).await()
                        }
                    }
                }
                Result.success(resolvedAccount)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}/staffAccounts")
            Result.failure(e)
        }
    }

    suspend fun deleteStaffAccount(id: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("staffAccounts").document(id)
            val oldSnap = runCatching { withTimeoutOrNull(3_000L) { docRef.get().await() } }.getOrNull()
            val oldUsername = oldSnap?.getString("username").orEmpty()
            val oldPin = oldSnap?.getString("pinCode").orEmpty()
            val oldKeys = if (oldUsername.isNotBlank() && oldPin.isNotBlank()) {
                listOf(
                    computeMemberLoginKey(oldUsername, oldPin),
                    computeMemberLoginKey(normalizeMemberUsername(oldUsername), oldPin)
                ).distinct()
            } else {
                emptyList()
            }
            val idToken = getFirebaseIdToken(forceRefresh = false)
            if (idToken != null) {
                val projectId = getProjectId()
                val databaseId = getDatabaseId()
                val writes = JSONArray().apply {
                    oldKeys.forEach { oldKey ->
                        put(JSONObject().put("delete", restDocFullName(projectId, databaseId, "memberLogins/$oldKey")))
                    }
                    put(JSONObject().put("delete", restDocFullName(projectId, databaseId, docRef.path)))
                    put(JSONObject().put("delete", restDocFullName(projectId, databaseId, "users/$uid/memberPresence/staff_$id")))
                }
                commitFirestoreWritesViaRest(projectId, databaseId, writes, idToken)
            } else {
                oldKeys.forEach { oldKey ->
                    runCatching { db.collection("memberLogins").document(oldKey).delete().await() }
                }
                docRef.delete().await()
                runCatching { userDoc(uid).collection("memberPresence").document("staff_$id").delete().await() }
            }
            runCatching {
                withTimeoutOrNull(4_000L) {
                    userDoc(uid).collection("memberPresence")
                        .whereEqualTo("staffId", id)
                        .get()
                        .await()
                        .documents
                        .forEach { runCatching { it.reference.delete().await() } }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/staffAccounts/$id")
            Result.failure(e)
        }
    }

    // Members
    suspend fun saveMember(member: ScoutMember): Result<ScoutMember> {
        return try {
            val cleanNia = member.nia.trim().take(40)
            val cleanName = member.fullName.trim().take(120)
            require(cleanNia.length >= 2) { "NIA minimal 2 karakter" }
            require(cleanName.length >= 2) { "Nama anggota minimal 2 karakter" }

            val uid = requireUserId()
            val cleanGender = if (member.gender == "Putri") "Putri" else "Putra"
            val cleanRegu = member.regu.trim()
                .ifBlank { if (cleanGender == "Putri") "Bougenville" else "Meong Congkok" }
                .take(80)
            val cleanStatus = if (member.status in listOf("Aktif", "Tidak Aktif", "Alumni")) member.status else "Aktif"
            val cleanMember = member.copy(
                id = member.id.trim(),
                userId = uid,
                nia = cleanNia,
                fullName = cleanName,
                gender = cleanGender,
                birthPlace = member.birthPlace.trim().take(80),
                birthDate = member.birthDate.trim().take(40),
                className = member.className.trim().ifBlank { "Kelas 5" }.take(30),
                regu = cleanRegu,
                roleInRegu = member.roleInRegu.trim().ifBlank { "Anggota" }.take(60),
                address = member.address.trim().take(300),
                parentName = member.parentName.trim().take(120),
                parentPhone = member.parentPhone.trim().take(30),
                joinDate = member.joinDate.trim().take(40),
                status = cleanStatus,
                photoUri = member.photoUri.trim().let { if (it.length > 350_000) "" else it },
                qrCode = member.qrCode.trim().ifBlank { "BARISTAMA:$cleanNia" }.take(120)
            )

            val projectId = getProjectId()
            val databaseId = getDatabaseId()
            val idToken = getFirebaseIdToken(forceRefresh = false)

            val savedMember = if (cleanMember.id.isBlank()) {
                val docRef = userDoc(uid).collection("members").document()
                val created = cleanMember.copy(id = docRef.id)
                if (idToken != null) {
                    val fields = buildMemberRestFields(uid, created, includeOwner = true)
                    val writeObj = buildRestWriteObj(
                        projectId = projectId,
                        databaseId = databaseId,
                        docRelativePath = docRef.path,
                        fields = fields,
                        serverTimestampFields = listOf("createdAt", "updatedAt")
                    )
                    commitFirestoreWritesViaRest(projectId, databaseId, JSONArray().put(writeObj), idToken)
                    runCatching { withTimeoutOrNull(2_000L) { docRef.get(Source.SERVER).await() } }
                } else {
                    withTimeout(12_000L) {
                        docRef.set(created.toCreateMap(uid)).await()
                    }
                }
                created
            } else {
                val docRef = userDoc(uid).collection("members").document(cleanMember.id)
                if (idToken != null) {
                    val oldSnap = try {
                        withTimeout(3_000L) { docRef.get(Source.SERVER).await() }
                    } catch (_: TimeoutCancellationException) {
                        runCatching { docRef.get().await() }.getOrNull()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        runCatching { docRef.get().await() }.getOrNull()
                    }
                    val canPartialUpdate = oldSnap == null ||
                        (oldSnap.exists() &&
                            oldSnap.getString("userId") == uid &&
                            oldSnap.getTimestamp("createdAt") != null)
                    if (canPartialUpdate) {
                        val updateWrite = buildRestWriteObj(
                            projectId = projectId,
                            databaseId = databaseId,
                            docRelativePath = docRef.path,
                            fields = buildMemberRestFields(uid, cleanMember, includeOwner = false),
                            serverTimestampFields = listOf("updatedAt"),
                            updateMaskFields = listOf(
                                "nia", "fullName", "gender", "birthPlace", "birthDate",
                                "className", "regu", "roleInRegu", "address",
                                "parentName", "parentPhone", "joinDate", "status",
                                "photoUri", "qrCode"
                            )
                        )
                        try {
                            commitFirestoreWritesViaRest(projectId, databaseId, JSONArray().put(updateWrite), idToken)
                        } catch (restErr: Exception) {
                            if (restErr is CancellationException) throw restErr
                            if (isQuotaExceededError(restErr)) throw restErr
                            if (restErr is FirebaseFirestoreException &&
                                restErr.code == FirebaseFirestoreException.Code.UNAUTHENTICATED
                            ) {
                                throw restErr
                            }
                            if (oldSnap?.exists() == true) {
                                val delArr = JSONArray().apply {
                                    put(JSONObject().put("delete", restDocFullName(projectId, databaseId, docRef.path)))
                                }
                                runCatching { commitFirestoreWritesViaRest(projectId, databaseId, delArr, idToken) }
                            }
                            val createWrite = buildRestWriteObj(
                                projectId = projectId,
                                databaseId = databaseId,
                                docRelativePath = docRef.path,
                                fields = buildMemberRestFields(uid, cleanMember, includeOwner = true),
                                serverTimestampFields = listOf("createdAt", "updatedAt")
                            )
                            commitFirestoreWritesViaRest(projectId, databaseId, JSONArray().put(createWrite), idToken)
                        }
                    } else {
                        if (oldSnap?.exists() == true) {
                            val delArr = JSONArray().apply {
                                put(JSONObject().put("delete", restDocFullName(projectId, databaseId, docRef.path)))
                            }
                            runCatching { commitFirestoreWritesViaRest(projectId, databaseId, delArr, idToken) }
                        }
                        val createWrite = buildRestWriteObj(
                            projectId = projectId,
                            databaseId = databaseId,
                            docRelativePath = docRef.path,
                            fields = buildMemberRestFields(uid, cleanMember, includeOwner = true),
                            serverTimestampFields = listOf("createdAt", "updatedAt")
                        )
                        commitFirestoreWritesViaRest(projectId, databaseId, JSONArray().put(createWrite), idToken)
                    }
                    runCatching { withTimeoutOrNull(2_000L) { docRef.get(Source.SERVER).await() } }
                } else {
                    withTimeout(12_000L) {
                        try {
                            docRef.update(cleanMember.toUpdateMap()).await()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: FirebaseFirestoreException) {
                            if (isQuotaExceededError(e)) throw e
                            if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                                docRef.set(cleanMember.toCreateMap(uid)).await()
                            } else {
                                runCatching { docRef.delete().await() }
                                docRef.set(cleanMember.toCreateMap(uid)).await()
                            }
                        } catch (e: Exception) {
                            if (isQuotaExceededError(e)) throw e
                            runCatching { docRef.delete().await() }
                            docRef.set(cleanMember.toCreateMap(uid)).await()
                        }
                    }
                }
                cleanMember
            }

            // Link only unlinked/stale matching PIN accounts; skip unnecessary writes when already linked
            runCatching {
                val staffDocs = runCatching {
                    userDoc(uid).collection("staffAccounts").get(Source.CACHE).await()
                }.getOrElse {
                    withTimeoutOrNull(3_000L) { userDoc(uid).collection("staffAccounts").get().await() }
                }
                if (staffDocs != null && !staffDocs.isEmpty) {
                    val targetName = savedMember.fullName.trim().replace(Regex("\\s+"), " ")
                    val targetNia = savedMember.nia.trim()
                    staffDocs.documents.forEach { doc ->
                        val acc = doc.toObject(StaffAccount::class.java)?.copy(id = doc.id) ?: return@forEach
                        val accName = acc.fullName.trim().replace(Regex("\\s+"), " ")
                        val accUser = normalizeMemberUsername(acc.username)
                        val nameOrNiaMatches = accName.equals(targetName, ignoreCase = true) ||
                            accUser.equals(targetNia, ignoreCase = true)
                        if (acc.appRole == AppRole.ANGGOTA &&
                            acc.linkedMemberId != savedMember.id &&
                            acc.linkedMemberId.isBlank() &&
                            nameOrNiaMatches
                        ) {
                            val updatedAcc = acc.copy(linkedMemberId = savedMember.id)
                            doc.reference.update(
                                mapOf(
                                    "linkedMemberId" to savedMember.id,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            if (updatedAcc.username.length >= 2 && updatedAcc.pinCode.length >= 4) {
                                upsertMemberLoginIndex(uid, doc.id, updatedAcc)
                            }
                        }
                    }
                }
            }
            Result.success(savedMember)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}/members")
            Result.failure(e)
        }
    }

    suspend fun deleteMember(id: String): Result<Unit> {
        val cleanId = id.trim()
        if (cleanId.isBlank()) return Result.failure(IllegalArgumentException("ID anggota kosong"))
        return try {
            val uid = requireUserId()
            // Read student name & NIA BEFORE deleting doc so we can also clear any unlinked PIN account for that student
            val memberSnap = runCatching {
                userDoc(uid).collection("members").document(cleanId).get().await()
            }.getOrNull()
            val targetNameNorm = memberSnap?.getString("fullName")
                ?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
            val targetNia = memberSnap?.getString("nia")?.trim().orEmpty()

            // 1. Delete linked (and legacy unlinked matching) PIN accounts & their public memberLogins entries
            val allStaffDocs = runCatching {
                userDoc(uid).collection("staffAccounts").get().await().documents
            }.getOrDefault(emptyList())
            val matchingStaffDocs = allStaffDocs.filter { doc ->
                val linkedId = doc.getString("linkedMemberId").orEmpty().trim()
                val role = AppRole.fromRaw(doc.getString("role"))
                val accName = doc.getString("fullName").orEmpty().trim().replace(Regex("\\s+"), " ")
                val accUser = normalizeMemberUsername(doc.getString("username").orEmpty())
                linkedId == cleanId || (
                    linkedId.isBlank() &&
                        role == AppRole.ANGGOTA &&
                        (
                            (targetNameNorm.isNotBlank() && accName.equals(targetNameNorm, ignoreCase = true)) ||
                                (targetNia.isNotBlank() && accUser.equals(targetNia, ignoreCase = true))
                            )
                    )
            }
            matchingStaffDocs.forEach { doc ->
                val uname = doc.getString("username").orEmpty()
                val pin = doc.getString("pinCode").orEmpty()
                if (uname.isNotBlank() && pin.isNotBlank()) {
                    listOf(
                        computeMemberLoginKey(uname, pin),
                        computeMemberLoginKey(normalizeMemberUsername(uname), pin)
                    ).distinct().forEach { loginKey ->
                        runCatching { db.collection("memberLogins").document(loginKey).delete().await() }
                    }
                }
                runCatching { doc.reference.delete().await() }
            }

            // 2. Delete all attendance records belonging to this student so Presensi stays clear
            val memberAttendanceDocs = runCatching {
                userDoc(uid).collection("attendanceRecords")
                    .whereEqualTo("memberId", cleanId)
                    .get()
                    .await()
                    .documents
            }.getOrDefault(emptyList())
            memberAttendanceDocs.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }

            // 3. Delete all assessments belonging to this student so no orphan memberId appears
            val memberAssessmentDocs = runCatching {
                userDoc(uid).collection("assessments")
                    .whereEqualTo("memberId", cleanId)
                    .get()
                    .await()
                    .documents
            }.getOrDefault(emptyList())
            memberAssessmentDocs.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }

            // 4. Delete all SKU & SKK statuses belonging to this student
            val memberSkuDocs = runCatching {
                userDoc(uid).collection("skuSkkStatuses")
                    .whereEqualTo("memberId", cleanId)
                    .get()
                    .await()
                    .documents
            }.getOrDefault(emptyList())
            memberSkuDocs.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }

            // 5. Delete any presence document belonging to this student or their staff accounts
            runCatching { userDoc(uid).collection("memberPresence").document(cleanId).delete().await() }
            runCatching {
                userDoc(uid).collection("memberPresence")
                    .whereEqualTo("memberId", cleanId)
                    .get()
                    .await()
                    .documents
                    .forEach { runCatching { it.reference.delete().await() } }
            }

            // 6. Delete member profile document itself
            userDoc(uid).collection("members").document(cleanId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/members/$cleanId")
            Result.failure(e)
        }
    }

    suspend fun clearAllPinAccounts(): Result<Int> {
        return try {
            val uid = requireUserId()
            val staffDocs = userDoc(uid).collection("staffAccounts").get().await().documents
            staffDocs.forEach { doc ->
                val uname = doc.getString("username").orEmpty()
                val pin = doc.getString("pinCode").orEmpty()
                if (uname.isNotBlank() && pin.isNotBlank()) {
                    listOf(
                        computeMemberLoginKey(uname, pin),
                        computeMemberLoginKey(normalizeMemberUsername(uname), pin)
                    ).distinct().forEach { loginKey ->
                        runCatching { db.collection("memberLogins").document(loginKey).delete().await() }
                    }
                }
            }
            staffDocs.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            val presenceDocs = runCatching { userDoc(uid).collection("memberPresence").get().await().documents }.getOrDefault(emptyList())
            presenceDocs.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(staffDocs.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/staffAccounts")
            Result.failure(e)
        }
    }

    suspend fun clearAllAttendanceData(): Result<Int> {
        return try {
            val uid = requireUserId()
            val recordDocs = userDoc(uid).collection("attendanceRecords").get().await().documents
            recordDocs.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            val sessionDocs = userDoc(uid).collection("attendanceSessions").get().await().documents
            sessionDocs.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(recordDocs.size + sessionDocs.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/attendanceSessions")
            Result.failure(e)
        }
    }

    /**
     * Automatically prunes orphaned student attendanceRecords & linked staffAccounts whose member
     * no longer exists on the server so deleted students don't clutter Presensi or block PIN usernames.
     */
    suspend fun purgeOrphanedStudentRecords(): Result<Int> {
        if (isInWriteCooldown()) return Result.success(0)
        return try {
            val uid = requireUserId()
            // Strictly require Source.SERVER for members so we never purge based on an incomplete offline cache
            val serverMembers = withTimeout(10_000L) {
                userDoc(uid).collection("members").get(Source.SERVER).await()
            }
            val validMemberIds = serverMembers.documents.map { it.id }.toSet()
            var removedCount = 0

            val serverRecords = runCatching {
                withTimeout(10_000L) {
                    userDoc(uid).collection("attendanceRecords").get(Source.SERVER).await()
                }
            }.getOrNull()
            val orphanedRecords = serverRecords?.documents?.filter { doc ->
                val memberId = doc.getString("memberId").orEmpty().trim()
                memberId.isNotBlank() && memberId !in validMemberIds
            }.orEmpty()
            orphanedRecords.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
                removedCount += chunk.size
            }

            val serverStaff = runCatching {
                withTimeout(10_000L) {
                    userDoc(uid).collection("staffAccounts").get(Source.SERVER).await()
                }
            }.getOrNull()
            val orphanedStaff = serverStaff?.documents?.filter { doc ->
                val linkedMemberId = doc.getString("linkedMemberId").orEmpty().trim()
                linkedMemberId.isNotBlank() && linkedMemberId !in validMemberIds
            }.orEmpty()
            orphanedStaff.forEach { doc ->
                val uname = doc.getString("username").orEmpty()
                val pin = doc.getString("pinCode").orEmpty()
                if (uname.isNotBlank() && pin.isNotBlank()) {
                    listOf(
                        computeMemberLoginKey(uname, pin),
                        computeMemberLoginKey(normalizeMemberUsername(uname), pin)
                    ).distinct().forEach { loginKey ->
                        runCatching { db.collection("memberLogins").document(loginKey).delete().await() }
                    }
                }
            }
            orphanedStaff.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
                removedCount += chunk.size
            }

            val serverAssessments = runCatching {
                withTimeout(10_000L) {
                    userDoc(uid).collection("assessments").get(Source.SERVER).await()
                }
            }.getOrNull()
            val orphanedAssessments = serverAssessments?.documents?.filter { doc ->
                val memberId = doc.getString("memberId").orEmpty().trim()
                memberId.isNotBlank() && memberId !in validMemberIds
            }.orEmpty()
            orphanedAssessments.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
                removedCount += chunk.size
            }

            val serverPresence = runCatching {
                withTimeout(10_000L) {
                    userDoc(uid).collection("memberPresence").get(Source.SERVER).await()
                }
            }.getOrNull()
            val orphanedPresence = serverPresence?.documents?.filter { doc ->
                val memberId = doc.getString("memberId").orEmpty().trim()
                memberId.isNotBlank() && memberId !in validMemberIds
            }.orEmpty()
            orphanedPresence.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
                removedCount += chunk.size
            }

            val serverSkuStatuses = runCatching {
                withTimeout(10_000L) {
                    userDoc(uid).collection("skuSkkStatuses").get(Source.SERVER).await()
                }
            }.getOrNull()
            val orphanedSkuStatuses = serverSkuStatuses?.documents?.filter { doc ->
                val memberId = doc.getString("memberId").orEmpty().trim()
                memberId.isNotBlank() && memberId !in validMemberIds
            }.orEmpty()
            orphanedSkuStatuses.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
                removedCount += chunk.size
            }

            Result.success(removedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) {
                markWriteCooldown()
                Result.success(0)
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun updateStudentProfile(
        hostUserId: String,
        memberId: String,
        birthPlace: String,
        birthDate: String,
        parentName: String,
        parentPhone: String,
        address: String,
        photoUri: String
    ): Result<Unit> {
        val uid = hostUserId.trim().ifBlank { auth.currentUser?.uid.orEmpty() }
        if (uid.isBlank() || memberId.isBlank()) {
            return Result.failure(IllegalStateException("Profil anggota belum tertaut ke data KTA."))
        }
        val path = "users/$uid/members/$memberId"
        return try {
            val payload = ScoutMember(
                id = memberId,
                birthPlace = birthPlace,
                birthDate = birthDate,
                parentName = parentName,
                parentPhone = parentPhone,
                address = address,
                photoUri = photoUri
            ).toStudentBiodataUpdateMap()
            userDoc(uid).collection("members").document(memberId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun sanitizeSessionCode(raw: String): String =
        raw.trim().filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(64)

    private fun validateOptionalSessionCode(raw: String): String {
        if (raw.isBlank()) return ""
        val clean = sanitizeSessionCode(raw)
        require(clean.length >= 3) { "Kode sesi manual minimal 3 karakter (huruf, angka, _ atau -)." }
        return clean
    }

    // Attendance
    suspend fun saveAttendanceSessionAndRecords(
        session: AttendanceSession,
        entries: List<AttendanceRecord>,
        desiredSessionCode: String = ""
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/attendanceSessions"
        return try {
            val uid = requireUserId()
            val cleanTopic = session.topic.trim().ifBlank { "Latihan Rutin" }.take(160)
            val cleanDate = DateUtils.formatDdMmYyyy(session.date.trim().ifBlank { DateUtils.todayDdMmYyyy() }).take(30)
            val cleanCustomCode = validateOptionalSessionCode(desiredSessionCode)
            val normalizedSession = session.copy(topic = cleanTopic, date = cleanDate)
            require(normalizedSession.topic.length >= 2) { "Materi latihan wajib diisi" }
            require(normalizedSession.date.length >= 4) { "Tanggal wajib diisi" }

            val validEntries = entries
                .filter { it.memberId.isNotBlank() }
                .distinctBy { it.memberId.trim() }

            // Handle renaming existing session ID when Admin edits the manual session code
            val existingId = normalizedSession.id.trim()
            if (existingId.isNotBlank() && cleanCustomCode.isNotBlank() && cleanCustomCode != existingId) {
                val renameResult = renameAttendanceSessionInternal(
                    uid = uid,
                    oldSessionId = existingId,
                    newCode = cleanCustomCode,
                    updatedSession = normalizedSession.copy(id = cleanCustomCode),
                    explicitEntries = validEntries
                )
                return Result.success(renameResult.id)
            }

            val sessionRef = when {
                existingId.isNotBlank() -> userDoc(uid).collection("attendanceSessions").document(existingId)
                cleanCustomCode.isNotBlank() -> userDoc(uid).collection("attendanceSessions").document(cleanCustomCode)
                else -> userDoc(uid).collection("attendanceSessions").document()
            }
            path = sessionRef.path
            val sessionId = sessionRef.id

            val sessionExists = if (existingId.isBlank() && cleanCustomCode.isBlank()) {
                false
            } else {
                runCatching {
                    withTimeout(8_000L) { sessionRef.get(Source.SERVER).await() }.exists()
                }.getOrElse {
                    runCatching { sessionRef.get().await().exists() }.getOrDefault(false)
                }
            }

            if (existingId.isBlank() && cleanCustomCode.isNotBlank() && sessionExists) {
                throw IllegalArgumentException(
                    "Kode sesi \"$cleanCustomCode\" sudah dipakai oleh sesi lain. Gunakan kode lain atau edit sesi tersebut."
                )
            }

            if (!sessionExists) {
                // Brand-new session: commit session + first batch of records atomically
                val firstChunk = validEntries.take(250)
                val remainingChunks = validEntries.drop(250).chunked(250)
                val firstBatch = db.batch()
                firstBatch.set(sessionRef, normalizedSession.toCreateMap(uid))
                firstChunk.forEach { rec ->
                    val recId = "${sessionId}_${rec.memberId.trim()}"
                    val recRef = userDoc(uid).collection("attendanceRecords").document(recId)
                    val fixed = rec.copy(id = recId, sessionId = sessionId, date = cleanDate)
                    firstBatch.set(recRef, fixed.toCreateMap(uid))
                }
                firstBatch.commit().await()

                remainingChunks.forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { rec ->
                        val recId = "${sessionId}_${rec.memberId.trim()}"
                        val recRef = userDoc(uid).collection("attendanceRecords").document(recId)
                        val fixed = rec.copy(id = recId, sessionId = sessionId, date = cleanDate)
                        batch.set(recRef, fixed.toCreateMap(uid))
                    }
                    batch.commit().await()
                }
            } else {
                sessionRef.update(normalizedSession.toUpdateMap()).await()

                val existingRecordIds = runCatching {
                    withTimeout(8_000L) {
                        userDoc(uid).collection("attendanceRecords")
                            .whereEqualTo("sessionId", sessionId)
                            .get(Source.SERVER)
                            .await()
                    }
                }.getOrElse {
                    runCatching {
                        userDoc(uid).collection("attendanceRecords")
                            .whereEqualTo("sessionId", sessionId)
                            .get()
                            .await()
                    }.getOrNull()
                }?.documents?.map { it.id }?.toSet().orEmpty()

                validEntries.chunked(250).forEach { chunk ->
                    try {
                        val batch = db.batch()
                        chunk.forEach { rec ->
                            val recId = rec.id.ifBlank { "${sessionId}_${rec.memberId.trim()}" }
                            val recRef = userDoc(uid).collection("attendanceRecords").document(recId)
                            val fixed = rec.copy(id = recId, sessionId = sessionId, date = cleanDate)
                            if (recId in existingRecordIds) {
                                batch.update(recRef, fixed.toUpdateMap())
                            } else {
                                batch.set(recRef, fixed.toCreateMap(uid))
                            }
                        }
                        batch.commit().await()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Resilient per-record fallback in case a single record differed from cached state
                        chunk.forEach { rec ->
                            val recId = rec.id.ifBlank { "${sessionId}_${rec.memberId.trim()}" }
                            val recRef = userDoc(uid).collection("attendanceRecords").document(recId)
                            val fixed = rec.copy(id = recId, sessionId = sessionId, date = cleanDate)
                            val recExists = runCatching {
                                withTimeout(6_000L) { recRef.get(Source.SERVER).await().exists() }
                            }.getOrElse {
                                runCatching { recRef.get().await().exists() }.getOrDefault(false)
                            }
                            if (recExists) {
                                recRef.update(fixed.toUpdateMap()).await()
                            } else {
                                recRef.set(fixed.toCreateMap(uid)).await()
                            }
                        }
                    }
                }
            }
            Result.success(sessionId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun renameAttendanceSessionInternal(
        uid: String,
        oldSessionId: String,
        newCode: String,
        updatedSession: AttendanceSession? = null,
        explicitEntries: List<AttendanceRecord>? = null
    ): AttendanceSession {
        val oldRef = userDoc(uid).collection("attendanceSessions").document(oldSessionId)
        val newRef = userDoc(uid).collection("attendanceSessions").document(newCode)

        val newAlreadyExists = runCatching {
            withTimeout(7_000L) { newRef.get(Source.SERVER).await() }.exists()
        }.getOrElse {
            runCatching { newRef.get().await().exists() }.getOrDefault(false)
        }
        if (newAlreadyExists) {
            throw IllegalArgumentException("Kode sesi \"$newCode\" sudah digunakan oleh sesi lain.")
        }

        val oldSnap = runCatching {
            withTimeout(7_000L) { oldRef.get(Source.SERVER).await() }
        }.getOrElse {
            oldRef.get().await()
        }
        val baseSession = updatedSession
            ?: oldSnap.toObject(AttendanceSession::class.java)
            ?: throw IllegalStateException("Sesi lama tidak ditemukan.")
        val cleanDate = DateUtils.formatDdMmYyyy(baseSession.date.trim().ifBlank { DateUtils.todayDdMmYyyy() }).take(30)
        val cleanTopic = baseSession.topic.trim().ifBlank { "Latihan Rutin" }.take(160)
        val finalSession = baseSession.copy(
            id = newCode,
            userId = uid,
            date = cleanDate,
            topic = cleanTopic
        )

        val oldRecordsDocs = runCatching {
            withTimeout(8_000L) {
                userDoc(uid).collection("attendanceRecords")
                    .whereEqualTo("sessionId", oldSessionId)
                    .get(Source.SERVER)
                    .await()
            }.documents
        }.getOrElse {
            runCatching {
                userDoc(uid).collection("attendanceRecords")
                    .whereEqualTo("sessionId", oldSessionId)
                    .get()
                    .await()
            }.getOrNull()?.documents.orEmpty()
        }

        val mergedRecords = buildList {
            val seenMembers = mutableSetOf<String>()
            explicitEntries.orEmpty().forEach { rec ->
                val mId = rec.memberId.trim()
                if (mId.isNotBlank() && seenMembers.add(mId)) {
                    add(rec.copy(id = "${newCode}_${mId}", userId = uid, sessionId = newCode, memberId = mId, date = cleanDate))
                }
            }
            oldRecordsDocs.forEach { doc ->
                val existingRec = doc.toObject(AttendanceRecord::class.java) ?: return@forEach
                val mId = existingRec.memberId.trim()
                if (mId.isNotBlank() && seenMembers.add(mId)) {
                    add(existingRec.copy(id = "${newCode}_${mId}", userId = uid, sessionId = newCode, memberId = mId, date = cleanDate))
                }
            }
        }

        newRef.set(finalSession.toCreateMap(uid)).await()

        mergedRecords.chunked(250).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { rec ->
                val recRef = userDoc(uid).collection("attendanceRecords").document(rec.id)
                batch.set(recRef, rec.toCreateMap(uid))
            }
            batch.commit().await()
        }

        oldRecordsDocs.chunked(300).forEach { chunk ->
            val delBatch = db.batch()
            chunk.forEach { delBatch.delete(it.reference) }
            delBatch.commit().await()
        }
        if (oldSnap.exists()) {
            oldRef.delete().await()
        }
        return finalSession
    }

    suspend fun renameAttendanceSession(
        oldSessionId: String,
        newRawCode: String,
        updatedSession: AttendanceSession? = null
    ): Result<AttendanceSession> {
        val cleanOldId = oldSessionId.trim()
        return try {
            val uid = requireUserId()
            require(cleanOldId.isNotBlank()) { "ID sesi asal kosong." }
            val newCode = validateOptionalSessionCode(newRawCode)
            require(newCode.length >= 3) { "Kode sesi manual minimal 3 karakter (huruf, angka, _ atau -)." }
            if (newCode == cleanOldId) {
                val curSnap = userDoc(uid).collection("attendanceSessions").document(cleanOldId).get().await()
                val cur = curSnap.toObject(AttendanceSession::class.java)?.copy(id = cleanOldId)
                    ?: updatedSession?.copy(id = cleanOldId)
                    ?: throw IllegalStateException("Sesi tidak ditemukan.")
                return Result.success(cur)
            }
            Result.success(renameAttendanceSessionInternal(uid, cleanOldId, newCode, updatedSession))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}/attendanceSessions/$cleanOldId")
            Result.failure(e)
        }
    }

    suspend fun deleteAttendanceSession(sessionId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val records = userDoc(uid).collection("attendanceRecords")
                .whereEqualTo("sessionId", sessionId)
                .get()
                .await()
            records.documents.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            userDoc(uid).collection("attendanceSessions").document(sessionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/attendanceSessions/$sessionId")
            Result.failure(e)
        }
    }

    suspend fun ensureOrCreateAttendanceSession(
        session: AttendanceSession,
        desiredSessionCode: String = ""
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/attendanceSessions"
        return try {
            val uid = requireUserId()
            require(session.topic.trim().length >= 2) { "Materi latihan wajib diisi" }
            require(session.date.trim().length >= 4) { "Tanggal wajib diisi" }
            val cleanCustomCode = validateOptionalSessionCode(desiredSessionCode)
            val existingId = session.id.trim()
            if (existingId.isNotBlank() && cleanCustomCode.isNotBlank() && cleanCustomCode != existingId) {
                val renamed = renameAttendanceSessionInternal(uid, existingId, cleanCustomCode, session)
                return Result.success(renamed.id)
            }
            val sessionRef = when {
                existingId.isNotBlank() -> userDoc(uid).collection("attendanceSessions").document(existingId)
                cleanCustomCode.isNotBlank() -> userDoc(uid).collection("attendanceSessions").document(cleanCustomCode)
                else -> userDoc(uid).collection("attendanceSessions").document()
            }
            path = sessionRef.path
            val exists = if (existingId.isBlank() && cleanCustomCode.isBlank()) {
                false
            } else {
                runCatching {
                    withTimeout(7_000L) { sessionRef.get(Source.SERVER).await() }.exists()
                }.getOrElse {
                    runCatching { sessionRef.get().await().exists() }.getOrDefault(false)
                }
            }
            if (existingId.isBlank() && cleanCustomCode.isNotBlank() && exists) {
                throw IllegalArgumentException(
                    "Kode sesi \"$cleanCustomCode\" sudah digunakan oleh sesi lain."
                )
            }
            if (!exists) {
                sessionRef.set(session.toCreateMap(uid)).await()
            } else {
                sessionRef.update(session.toUpdateMap()).await()
            }
            Result.success(sessionRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun submitStudentQrAttendance(
        hostUserId: String,
        memberId: String,
        studentName: String,
        sessionId: String,
        sessionDate: String
    ): Result<Boolean> {
        val uid = hostUserId.trim().ifBlank { auth.currentUser?.uid.orEmpty() }
        if (uid.isBlank() || memberId.isBlank()) {
            return Result.failure(IllegalStateException("Akun siswa belum tertaut ke data anggota KTA."))
        }
        val cleanInput = sanitizeSessionCode(sessionId)
        if (cleanInput.length < 3) {
            return Result.failure(IllegalArgumentException("Kode sesi presensi tidak valid."))
        }
        var path = "users/$uid/attendanceRecords/${cleanInput}_${memberId}"
        return try {
            val candidates = listOf(cleanInput, cleanInput.uppercase(), cleanInput.lowercase()).distinct()
            var sessionSnap: DocumentSnapshot? = null
            for (cand in candidates) {
                val snap = runCatching {
                    withTimeout(7_000L) { userDoc(uid).collection("attendanceSessions").document(cand).get(Source.SERVER).await() }
                }.getOrElse {
                    userDoc(uid).collection("attendanceSessions").document(cand).get().await()
                }
                if (snap.exists()) {
                    sessionSnap = snap
                    break
                }
            }
            if (sessionSnap == null || !sessionSnap.exists()) {
                return Result.failure(IllegalStateException("Kode atau QR presensi tidak ditemukan atau sesi latihan telah ditutup."))
            }
            val resolvedSessionId = sessionSnap.id
            val recId = "${resolvedSessionId}_${memberId}"
            path = "users/$uid/attendanceRecords/$recId"
            val resolvedDate = DateUtils.formatDdMmYyyy(
                sessionSnap.getString("date").orEmpty().ifBlank { sessionDate.ifBlank { DateUtils.todayDdMmYyyy() } }
            )
            val recRef = userDoc(uid).collection("attendanceRecords").document(recId)
            val existing = recRef.get().await()
            if (existing.exists() && existing.getString("status") == AttendanceStatus.HADIR.name) {
                return Result.success(false)
            }
            val rec = AttendanceRecord(
                sessionId = resolvedSessionId,
                memberId = memberId,
                date = resolvedDate,
                status = AttendanceStatus.HADIR.name,
                note = "Hadir via Scan QR (${studentName.trim().take(40)})"
            )
            if (existing.exists()) {
                recRef.update(rec.toUpdateMap()).await()
            } else {
                recRef.set(rec.toCreateMap(uid)).await()
            }
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // Learning Materials (with optional PDF attachment + view-only cloud chunks)
    suspend fun saveLearningMaterial(material: LearningMaterial): Result<Unit> =
        saveLearningMaterialWithPdf(material, null)

    private fun localPdfCacheFile(materialId: String): File? {
        val ctx = appContext ?: return null
        if (materialId.isBlank()) return null
        val dir = File(ctx.filesDir, "baristama_pdf_cache").apply { mkdirs() }
        return File(dir, "${materialId}.pdf")
    }

    private fun localPdfMetaFile(materialId: String): File? {
        val ctx = appContext ?: return null
        if (materialId.isBlank()) return null
        val dir = File(ctx.filesDir, "baristama_pdf_cache").apply { mkdirs() }
        return File(dir, "${materialId}.meta")
    }

    internal fun cachePdfLocally(material: LearningMaterial, bytes: ByteArray) {
        runCatching {
            val dataFile = localPdfCacheFile(material.id) ?: return
            val metaFile = localPdfMetaFile(material.id) ?: return
            dataFile.writeBytes(bytes)
            metaFile.writeText("${material.pdfFileName}|${material.pdfPageCount}|${material.pdfChunkCount}|${bytes.size}")
        }
    }

    private fun readCachedPdfLocally(material: LearningMaterial): ByteArray? {
        return runCatching {
            val dataFile = localPdfCacheFile(material.id) ?: return null
            val metaFile = localPdfMetaFile(material.id) ?: return null
            if (!dataFile.exists() || !metaFile.exists()) return null
            val expectedPrefix = "${material.pdfFileName}|${material.pdfPageCount}|${material.pdfChunkCount}|"
            if (!metaFile.readText().startsWith(expectedPrefix)) return null
            dataFile.readBytes().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    suspend fun saveLearningMaterialWithPdf(
        material: LearningMaterial,
        pdfBytes: ByteArray?
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/learningMaterials"
        return try {
            val uid = requireUserId()
            require(material.title.trim().length >= 2) { "Judul materi wajib diisi" }
            require(
                material.content.trim().length >= 2 ||
                    pdfBytes != null ||
                    material.hasPdf
            ) { "Isi materi atau file PDF wajib diisi" }

            val colRef = userDoc(uid).collection("learningMaterials")
            val isNew = material.id.isBlank()
            val docRef = if (isNew) colRef.document() else colRef.document(material.id)
            path = docRef.path

            val prepared = withContext(Dispatchers.IO) {
                if (pdfBytes != null) {
                    val b64 = Base64.encodeToString(pdfBytes, Base64.NO_WRAP)
                    if (b64.length <= 650_000) {
                        val mat = material.copy(
                            id = docRef.id,
                            pdfData = b64,
                            pdfChunkCount = 0L
                        )
                        cachePdfLocally(mat, pdfBytes)
                        mat to emptyList<String>()
                    } else {
                        val chunkSize = 480_000
                        val chunks = b64.chunked(chunkSize)
                        require(chunks.size <= 30) { "Ukuran PDF terlalu besar (maksimal sekitar 8 MB)." }
                        val mat = material.copy(
                            id = docRef.id,
                            pdfData = "",
                            pdfChunkCount = chunks.size.toLong()
                        )
                        cachePdfLocally(mat, pdfBytes)
                        mat to chunks
                    }
                } else {
                    material.copy(id = docRef.id) to null
                }
            }

            val finalMaterial = prepared.first
            val chunksToWrite = prepared.second

            withTimeout(45_000L) {
                // Upload all PDF chunks in parallel BEFORE committing the parent material document,
                // so listeners never see a material whose chunks are not yet available on the server.
                if (chunksToWrite != null) {
                    if (chunksToWrite.isNotEmpty()) {
                        coroutineScope {
                            chunksToWrite.chunked(6).forEachIndexed { groupIdx, group ->
                                group.mapIndexed { offset, chunkStr ->
                                    val index = groupIdx * 6 + offset
                                    async {
                                        val chunkPayload = mapOf(
                                            "userId" to uid,
                                            "materialId" to docRef.id,
                                            "chunkIndex" to index,
                                            "chunkData" to chunkStr,
                                            "createdAt" to FieldValue.serverTimestamp()
                                        )
                                        docRef.collection("pdfChunks")
                                            .document(index.toString())
                                            .set(chunkPayload)
                                            .await()
                                    }
                                }.awaitAll()
                            }
                        }
                    }

                    if (!isNew) {
                        val existingChunks = runCatching { docRef.collection("pdfChunks").get().await() }.getOrNull()
                        if (existingChunks != null && !existingChunks.isEmpty) {
                            val staleRefs = existingChunks.documents.filter { doc ->
                                val idx = (doc.getLong("chunkIndex") ?: doc.id.toLongOrNull() ?: -1L).toInt()
                                chunksToWrite.isEmpty() || idx >= chunksToWrite.size || idx < 0
                            }
                            staleRefs.chunked(300).forEach { batchDocs ->
                                val delBatch = db.batch()
                                batchDocs.forEach { delBatch.delete(it.reference) }
                                delBatch.commit().await()
                            }
                        }
                    }
                }

                if (isNew) {
                    docRef.set(finalMaterial.toCreateMap(uid)).await()
                } else {
                    docRef.update(finalMaterial.toUpdateMap()).await()
                }
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Waktu unggah PDF habis. Periksa koneksi internet Anda dan coba lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun loadLearningMaterialPdfBytes(
        hostUserId: String,
        material: LearningMaterial
    ): Result<ByteArray> {
        val uid = hostUserId.trim().ifBlank { auth.currentUser?.uid.orEmpty() }
        return try {
            if (material.pdfData.isNotBlank()) {
                val decoded = withContext(Dispatchers.IO) {
                    Base64.decode(material.pdfData, Base64.DEFAULT)
                        .also { cachePdfLocally(material, it) }
                }
                return Result.success(decoded)
            }
            val cachedLocal = withContext(Dispatchers.IO) { readCachedPdfLocally(material) }
            if (cachedLocal != null) {
                return Result.success(cachedLocal)
            }
            if (uid.isBlank() || material.id.isBlank()) {
                return Result.failure(IllegalStateException("Workspace belum terhubung untuk membaca PDF."))
            }

            val chunksRef = userDoc(uid).collection("learningMaterials")
                .document(material.id)
                .collection("pdfChunks")
            var chunksSnap = chunksRef.get().await()
            if (chunksSnap.isEmpty) {
                chunksSnap = runCatching { chunksRef.get(Source.SERVER).await() }.getOrDefault(chunksSnap)
            }
            if (!chunksSnap.isEmpty) {
                val bytes = withContext(Dispatchers.IO) {
                    val combinedB64 = chunksSnap.documents
                        .sortedBy { it.getLong("chunkIndex") ?: it.id.toLongOrNull() ?: 0L }
                        .joinToString("") { it.getString("chunkData").orEmpty() }
                    require(combinedB64.isNotBlank()) { "Data PDF kosong." }
                    Base64.decode(combinedB64, Base64.DEFAULT).also {
                        cachePdfLocally(material, it)
                    }
                }
                return Result.success(bytes)
            }

            // Fallback: fetch latest material doc from server in case inline pdfData was stored there
            val serverDoc = runCatching {
                userDoc(uid).collection("learningMaterials")
                    .document(material.id)
                    .get(Source.SERVER)
                    .await()
            }.getOrNull()
            val serverInlineData = serverDoc?.getString("pdfData").orEmpty()
            if (serverInlineData.isNotBlank()) {
                val bytes = withContext(Dispatchers.IO) {
                    Base64.decode(serverInlineData, Base64.DEFAULT).also {
                        cachePdfLocally(material, it)
                    }
                }
                return Result.success(bytes)
            }

            Result.failure(IllegalStateException("Dokumen PDF tidak ditemukan di server."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$uid/learningMaterials/${material.id}/pdfChunks")
            Result.failure(e)
        }
    }

    suspend fun toggleMaterialCompleted(material: LearningMaterial): Result<Unit> =
        updateDoc(
            "learningMaterials",
            material.id,
            mapOf(
                "completed" to !material.completed,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

    suspend fun deleteLearningMaterial(id: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val matRef = userDoc(uid).collection("learningMaterials").document(id)
            val chunksSnap = runCatching { matRef.collection("pdfChunks").get().await() }.getOrNull()
            if (chunksSnap != null && !chunksSnap.isEmpty) {
                chunksSnap.documents.chunked(300).forEach { batchDocs ->
                    val batch = db.batch()
                    batchDocs.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            matRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/learningMaterials/$id")
            Result.failure(e)
        }
    }

    // Quiz
    suspend fun saveQuizQuestion(question: QuizQuestion): Result<Unit> {
        require(question.prompt.trim().length >= 2) { "Pertanyaan wajib diisi" }
        require(question.correctAnswer.trim().isNotBlank()) { "Jawaban benar wajib diisi" }
        return if (question.id.isBlank()) {
            createDoc("quizQuestions", { uid -> question.toCreateMap(uid) }).map { }
        } else {
            updateDoc("quizQuestions", question.id, question.toUpdateMap())
        }
    }

    suspend fun deleteQuizQuestion(id: String): Result<Unit> = deleteDoc("quizQuestions", id)

    suspend fun saveQuizAttempt(attempt: QuizAttempt, hostUidOverride: String = ""): Result<Unit> {
        val uid = hostUidOverride.trim().ifBlank { auth.currentUser?.uid.orEmpty() }
        if (uid.isBlank()) return Result.failure(IllegalStateException("Workspace belum terhubung."))
        val docRef = userDoc(uid).collection("quizAttempts").document()
        return try {
            docRef.set(attempt.toCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteQuizAttempt(id: String): Result<Unit> = deleteDoc("quizAttempts", id)

    suspend fun deleteQuizAttempts(ids: List<String>): Result<Unit> {
        val cleanIds = ids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return Result.success(Unit)
        return try {
            val uid = requireUserId()
            cleanIds.chunked(300).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { docId ->
                    batch.delete(userDoc(uid).collection("quizAttempts").document(docId))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/quizAttempts")
            Result.failure(e)
        }
    }

    // Agenda
    suspend fun saveAgendaEvent(event: AgendaEvent): Result<Unit> {
        require(event.title.trim().length >= 2) { "Nama kegiatan wajib diisi" }
        require(event.location.trim().length >= 2) { "Lokasi wajib diisi" }
        return if (event.id.isBlank()) {
            createDoc("agendaEvents", { uid -> event.toCreateMap(uid) }).map { }
        } else {
            updateDoc("agendaEvents", event.id, event.toUpdateMap())
        }
    }

    suspend fun deleteAgendaEvent(id: String): Result<Unit> = deleteDoc("agendaEvents", id)

    // Assessments
    suspend fun saveAssessment(assessment: MemberAssessment): Result<Unit> {
        require(assessment.memberId.isNotBlank()) { "Anggota wajib dipilih" }
        val res = createDoc("assessments", { uid -> assessment.toCreateMap(uid) }).map { }
        val uid = auth.currentUser?.uid.orEmpty()
        if (res.isSuccess && uid.isNotBlank()) {
            runCatching {
                val memberSnap = userDoc(uid).collection("members").document(assessment.memberId).get().await()
                if (memberSnap.exists()) {
                    val memberName = memberSnap.getString("fullName")?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
                    val memberNia = memberSnap.getString("nia")?.trim().orEmpty()
                    val staffDocs = userDoc(uid).collection("staffAccounts").get().await().documents
                    staffDocs.forEach { doc ->
                        val acc = doc.toObject(StaffAccount::class.java)?.copy(id = doc.id) ?: return@forEach
                        val accName = acc.fullName.trim().replace(Regex("\\s+"), " ")
                        val accUser = normalizeMemberUsername(acc.username)
                        val alreadyLinked = acc.linkedMemberId == assessment.memberId
                        val shouldAutoLink = acc.appRole == AppRole.ANGGOTA &&
                            acc.linkedMemberId.isBlank() &&
                            ((memberName.isNotBlank() && accName.equals(memberName, ignoreCase = true)) ||
                                (memberNia.isNotBlank() && accUser.equals(memberNia, ignoreCase = true)))
                        if (alreadyLinked || shouldAutoLink) {
                            val updatedAcc = acc.copy(linkedMemberId = assessment.memberId)
                            if (shouldAutoLink) {
                                doc.reference.update(
                                    mapOf(
                                        "linkedMemberId" to assessment.memberId,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                            }
                            if (updatedAcc.username.length >= 2 && updatedAcc.pinCode.length >= 4) {
                                upsertMemberLoginIndex(uid, doc.id, updatedAcc)
                            }
                        }
                    }
                }
            }
        }
        return res
    }

    suspend fun deleteAssessment(id: String): Result<Unit> = deleteDoc("assessments", id)

    // SKU & SKK (Shared table & PDF materials — no per-student statuses)
    private fun localSkuPdfCacheFile(itemId: String): File? {
        val ctx = appContext ?: return null
        val safeId = itemId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        if (safeId.isBlank()) return null
        val dir = File(ctx.filesDir, "baristama_sku_pdf_cache").apply { mkdirs() }
        return File(dir, "$safeId.pdf")
    }

    private fun localSkuPdfMetaFile(itemId: String): File? {
        val ctx = appContext ?: return null
        val safeId = itemId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        if (safeId.isBlank()) return null
        val dir = File(ctx.filesDir, "baristama_sku_pdf_cache").apply { mkdirs() }
        return File(dir, "$safeId.meta")
    }

    internal fun cacheSkuPdfLocally(item: SkuSkkItem, bytes: ByteArray): String {
        return runCatching {
            val dataFile = localSkuPdfCacheFile(item.id) ?: return ""
            val metaFile = localSkuPdfMetaFile(item.id) ?: return ""
            dataFile.writeBytes(bytes)
            metaFile.writeText("${item.pdfFileName}|${item.pdfPageCount}|${item.pdfChunkCount}|${bytes.size}")
            dataFile.absolutePath
        }.getOrDefault("")
    }

    internal fun readCachedSkuPdfLocally(item: SkuSkkItem): ByteArray? {
        if (item.localPdfPath.isNotBlank()) {
            val direct = runCatching {
                val f = File(item.localPdfPath)
                if (f.exists() && f.length() > 0L) f.readBytes() else null
            }.getOrNull()
            if (direct != null) return direct
        }
        return runCatching {
            val dataFile = localSkuPdfCacheFile(item.id) ?: return null
            val metaFile = localSkuPdfMetaFile(item.id) ?: return null
            if (!dataFile.exists() || !metaFile.exists()) return null
            val expectedPrefix = "${item.pdfFileName}|${item.pdfPageCount}|${item.pdfChunkCount}|"
            if (!metaFile.readText().startsWith(expectedPrefix)) return null
            dataFile.readBytes().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    internal fun deleteCachedSkuPdfLocally(item: SkuSkkItem?) {
        if (item == null) return
        if (item.localPdfPath.isNotBlank()) {
            runCatching { File(item.localPdfPath).delete() }
        }
        if (item.id.isNotBlank()) {
            runCatching { localSkuPdfCacheFile(item.id)?.delete() }
            runCatching { localSkuPdfMetaFile(item.id)?.delete() }
        }
    }

    suspend fun fetchServerSkuSkkItemIds(uid: String): Result<Set<String>> {
        if (uid.isBlank()) return Result.success(emptySet())
        return try {
            val snap = withTimeout(8_000L) {
                userDoc(uid).collection("skuSkkItems").get(Source.SERVER).await()
            }
            Result.success(snap.documents.map { it.id }.toSet())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveSkuSkkItem(item: SkuSkkItem): Result<SkuSkkItem> =
        saveSkuSkkItemWithPdf(item, pdfBytes = null, removeExistingPdf = false)

    suspend fun saveSkuSkkItemWithPdf(
        item: SkuSkkItem,
        pdfBytes: ByteArray?,
        removeExistingPdf: Boolean = false
    ): Result<SkuSkkItem> {
        require(item.pointTitle.trim().isNotEmpty()) { "Poin SKU/SKK tidak boleh kosong" }
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/skuSkkItems"
        return try {
            val uid = requireUserId()
            val cleanCat = SkuSkkItem.normalizeCategory(item.category)
            val colRef = userDoc(uid).collection("skuSkkItems")
            val sanitizedId = item.id.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
            val isNew = sanitizedId.isBlank()
            val docRef = if (isNew) colRef.document() else colRef.document(sanitizedId)
            path = docRef.path

            val prepared: Pair<SkuSkkItem, List<String>?> = withContext(Dispatchers.IO) {
                val baseItem = item.copy(
                    id = docRef.id,
                    userId = uid,
                    orderNo = item.orderNo.coerceIn(1L, 500L),
                    pointTitle = item.pointTitle.trim().take(500),
                    category = cleanCat,
                    materialNote = item.materialNote.trim().take(500)
                )
                if (pdfBytes != null) {
                    val b64 = Base64.encodeToString(pdfBytes, Base64.NO_WRAP)
                    if (b64.length <= 650_000) {
                        val preparedItem = baseItem.copy(
                            pdfFileName = item.pdfFileName.trim().take(200),
                            pdfPageCount = item.pdfPageCount.coerceIn(0L, 5000L),
                            pdfData = b64,
                            pdfChunkCount = 0L
                        )
                        val savedPath = cacheSkuPdfLocally(preparedItem, pdfBytes)
                        preparedItem.copy(localPdfPath = savedPath) to emptyList()
                    } else {
                        val chunkSize = 480_000
                        val chunks = b64.chunked(chunkSize)
                        require(chunks.size <= 50) { "Ukuran PDF terlalu besar (maksimal sekitar 16 MB)." }
                        val preparedItem = baseItem.copy(
                            pdfFileName = item.pdfFileName.trim().take(200),
                            pdfPageCount = item.pdfPageCount.coerceIn(0L, 5000L),
                            pdfData = "",
                            pdfChunkCount = chunks.size.toLong()
                        )
                        val savedPath = cacheSkuPdfLocally(preparedItem, pdfBytes)
                        preparedItem.copy(localPdfPath = savedPath) to chunks
                    }
                } else if (removeExistingPdf) {
                    deleteCachedSkuPdfLocally(baseItem)
                    baseItem.copy(
                        pdfFileName = "",
                        pdfPageCount = 0L,
                        pdfData = "",
                        pdfChunkCount = 0L,
                        localPdfPath = ""
                    ) to emptyList()
                } else {
                    baseItem.copy(
                        pdfFileName = item.pdfFileName.trim().take(200),
                        pdfPageCount = item.pdfPageCount.coerceIn(0L, 5000L)
                    ) to null
                }
            }

            val finalItem = prepared.first
            val chunksToWrite = prepared.second

            withTimeout(45_000L) {
                val existingServerSnap = if (isNew) {
                    null
                } else {
                    try {
                        docRef.get(Source.SERVER).await()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        runCatching { docRef.get().await() }.getOrNull()
                    }
                }
                val serverExists = existingServerSnap?.exists() == true
                val canUpdateExisting = serverExists &&
                    existingServerSnap?.getString("userId") == uid &&
                    existingServerSnap?.getTimestamp("createdAt") != null

                if (chunksToWrite != null) {
                    if (chunksToWrite.isNotEmpty()) {
                        coroutineScope {
                            chunksToWrite.chunked(6).forEachIndexed { groupIdx, group ->
                                group.mapIndexed { offset, chunkStr ->
                                    val index = groupIdx * 6 + offset
                                    async {
                                        val chunkPayload = mapOf(
                                            "userId" to uid,
                                            "itemId" to docRef.id,
                                            "chunkIndex" to index,
                                            "chunkData" to chunkStr,
                                            "createdAt" to FieldValue.serverTimestamp()
                                        )
                                        docRef.collection("pdfChunks")
                                            .document(index.toString())
                                            .set(chunkPayload)
                                            .await()
                                    }
                                }.awaitAll()
                            }
                        }
                    }

                    if (serverExists) {
                        val existingChunks = runCatching { docRef.collection("pdfChunks").get().await() }.getOrNull()
                        if (existingChunks != null && !existingChunks.isEmpty) {
                            val staleRefs = existingChunks.documents.filter { doc ->
                                val idx = (doc.getLong("chunkIndex") ?: doc.id.toLongOrNull() ?: -1L).toInt()
                                chunksToWrite.isEmpty() || idx >= chunksToWrite.size || idx < 0
                            }
                            staleRefs.chunked(300).forEach { batchDocs ->
                                val delBatch = db.batch()
                                batchDocs.forEach { delBatch.delete(it.reference) }
                                delBatch.commit().await()
                            }
                        }
                    }
                }

                if (isNew || !serverExists) {
                    docRef.set(finalItem.toCreateMap(uid)).await()
                } else if (!canUpdateExisting) {
                    runCatching { docRef.delete().await() }
                    docRef.set(finalItem.toCreateMap(uid)).await()
                } else {
                    val updatePayload = if (chunksToWrite == null) {
                        mapOf(
                            "orderNo" to finalItem.orderNo.coerceIn(1L, 500L),
                            "pointTitle" to finalItem.pointTitle,
                            "category" to finalItem.category,
                            "materialNote" to finalItem.materialNote,
                            "pdfFileName" to finalItem.pdfFileName,
                            "pdfPageCount" to finalItem.pdfPageCount.coerceIn(0L, 5000L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    } else {
                        finalItem.toUpdateMap()
                    }
                    try {
                        docRef.update(updatePayload).await()
                    } catch (e: FirebaseFirestoreException) {
                        if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                            docRef.set(finalItem.toCreateMap(uid)).await()
                        } else {
                            throw e
                        }
                    }
                }
            }
            Result.success(finalItem)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Waktu unggah PDF habis. Periksa koneksi internet Anda dan coba lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun loadSkuPdfBytes(
        hostUserId: String,
        item: SkuSkkItem
    ): Result<ByteArray> {
        val uid = hostUserId.trim().ifBlank { auth.currentUser?.uid.orEmpty() }
        return try {
            if (item.pdfData.isNotBlank()) {
                val decoded = withContext(Dispatchers.IO) {
                    Base64.decode(item.pdfData, Base64.DEFAULT).also {
                        cacheSkuPdfLocally(item, it)
                    }
                }
                return Result.success(decoded)
            }
            val cachedLocal = withContext(Dispatchers.IO) { readCachedSkuPdfLocally(item) }
            if (cachedLocal != null) {
                return Result.success(cachedLocal)
            }
            if (uid.isBlank() || item.id.isBlank()) {
                return Result.failure(IllegalStateException("Workspace belum terhubung untuk membaca PDF."))
            }

            val chunksRef = userDoc(uid).collection("skuSkkItems")
                .document(item.id)
                .collection("pdfChunks")
            var chunksSnap = chunksRef.get().await()
            if (chunksSnap.isEmpty) {
                chunksSnap = runCatching { chunksRef.get(Source.SERVER).await() }.getOrDefault(chunksSnap)
            }
            if (!chunksSnap.isEmpty) {
                val bytes = withContext(Dispatchers.IO) {
                    val combinedB64 = chunksSnap.documents
                        .sortedBy { it.getLong("chunkIndex") ?: it.id.toLongOrNull() ?: 0L }
                        .joinToString("") { it.getString("chunkData").orEmpty() }
                    require(combinedB64.isNotBlank()) { "Data PDF kosong." }
                    Base64.decode(combinedB64, Base64.DEFAULT).also {
                        cacheSkuPdfLocally(item, it)
                    }
                }
                return Result.success(bytes)
            }

            val serverDoc = runCatching {
                userDoc(uid).collection("skuSkkItems")
                    .document(item.id)
                    .get(Source.SERVER)
                    .await()
            }.getOrNull()
            val serverInlineData = serverDoc?.getString("pdfData").orEmpty()
            if (serverInlineData.isNotBlank()) {
                val bytes = withContext(Dispatchers.IO) {
                    Base64.decode(serverInlineData, Base64.DEFAULT).also {
                        cacheSkuPdfLocally(item, it)
                    }
                }
                return Result.success(bytes)
            }

            Result.failure(IllegalStateException("File PDF belum dilampirkan atau tidak ditemukan di server."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$uid/skuSkkItems/${item.id}/pdfChunks")
            Result.failure(e)
        }
    }

    suspend fun deleteSkuSkkItem(itemId: String): Result<Unit> {
        val cleanId = itemId.trim()
        if (cleanId.isBlank()) return Result.failure(IllegalArgumentException("ID poin SKU/SKK kosong"))
        return try {
            val uid = requireUserId()
            val itemRef = userDoc(uid).collection("skuSkkItems").document(cleanId)
            val chunkDocs = runCatching {
                withTimeoutOrNull(6_000L) { itemRef.collection("pdfChunks").get().await().documents }
            }.getOrNull().orEmpty()
            chunkDocs.chunked(300).forEach { chunk ->
                val b = db.batch()
                chunk.forEach { b.delete(it.reference) }
                b.commit().await()
            }
            itemRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/skuSkkItems/$cleanId")
            Result.failure(e)
        }
    }

    suspend fun seedDefaultSkuSkkRows(itemsToInsert: List<SkuSkkItem>): Result<List<SkuSkkItem>> {
        if (itemsToInsert.isEmpty()) return Result.success(emptyList())
        return try {
            val uid = requireUserId()
            val prepared = itemsToInsert.map { raw ->
                val cleanCat = SkuSkkItem.normalizeCategory(raw.category)
                val sanitizedId = raw.id.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
                val docRef = if (sanitizedId.isBlank()) {
                    userDoc(uid).collection("skuSkkItems").document()
                } else {
                    userDoc(uid).collection("skuSkkItems").document(sanitizedId)
                }
                docRef to raw.copy(
                    id = docRef.id,
                    userId = uid,
                    category = cleanCat
                )
            }
            prepared.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, item) ->
                    batch.set(ref, item.toCreateMap(uid))
                }
                batch.commit().await()
            }
            Result.success(prepared.map { it.second })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}/skuSkkItems")
            Result.failure(e)
        }
    }

    suspend fun adjustSkuSkkRowCount(
        targetCount: Int,
        category: String = "SKU Ramu",
        currentItems: List<SkuSkkItem>,
        precomputedAddItems: List<SkuSkkItem> = emptyList()
    ): Result<List<SkuSkkItem>> {
        val safeTarget = targetCount.coerceIn(0, 100)
        val cleanCat = SkuSkkItem.normalizeCategory(category)
        return try {
            val uid = requireUserId()
            val sorted = currentItems.sortedBy { it.orderNo }
            val resultItems = sorted.toMutableList()

            if (safeTarget > sorted.size) {
                val startNo = (sorted.maxOfOrNull { it.orderNo } ?: 0L).coerceAtLeast(sorted.size.toLong())
                val toAddCount = safeTarget - sorted.size
                val newDocs = (0 until toAddCount).map { idx ->
                    val template = precomputedAddItems.getOrNull(idx)
                    val nextNo = template?.orderNo ?: (startNo + idx + 1L).coerceIn(1L, 500L)
                    val templateId = template?.id?.trim()?.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")?.take(128).orEmpty()
                    val ref = if (templateId.isNotBlank()) {
                        userDoc(uid).collection("skuSkkItems").document(templateId)
                    } else {
                        userDoc(uid).collection("skuSkkItems").document()
                    }
                    val item = SkuSkkItem(
                        id = ref.id,
                        userId = uid,
                        orderNo = nextNo,
                        pointTitle = template?.pointTitle?.ifBlank { null }
                            ?: "Poin $cleanCat No. $nextNo (ketuk untuk sunting)",
                        category = cleanCat
                    )
                    ref to item
                }
                newDocs.chunked(200).forEach { chunk ->
                    val b = db.batch()
                    chunk.forEach { (ref, item) -> b.set(ref, item.toCreateMap(uid)) }
                    b.commit().await()
                }
                resultItems.addAll(newDocs.map { it.second })
            } else if (safeTarget < sorted.size) {
                val toRemove = sorted.drop(safeTarget)
                val chunkDeleteRefs = mutableListOf<com.google.firebase.firestore.DocumentReference>()
                toRemove.forEach { item ->
                    if (item.pdfChunkCount > 0L) {
                        val cSnap = runCatching {
                            withTimeoutOrNull(4_000L) {
                                userDoc(uid).collection("skuSkkItems").document(item.id)
                                    .collection("pdfChunks").get().await()
                            }
                        }.getOrNull()
                        if (cSnap != null) chunkDeleteRefs += cSnap.documents.map { it.reference }
                    }
                }
                val deleteRefs = chunkDeleteRefs + toRemove.map {
                    userDoc(uid).collection("skuSkkItems").document(it.id)
                }
                deleteRefs.chunked(200).forEach { chunk ->
                    val b = db.batch()
                    chunk.forEach { b.delete(it) }
                    b.commit().await()
                }
                resultItems.subList(safeTarget, resultItems.size).clear()
            }
            Result.success(resultItems)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isQuotaExceededError(e)) markWriteCooldown()
            handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}/skuSkkItems")
            Result.failure(e)
        }
    }

    // Achievements
    suspend fun saveAchievement(achievement: Achievement): Result<Unit> {
        require(achievement.title.trim().length >= 2) { "Nama kejuaraan wajib diisi" }
        return if (achievement.id.isBlank()) {
            createDoc("achievements", { uid -> achievement.toCreateMap(uid) }).map { }
        } else {
            updateDoc("achievements", achievement.id, achievement.toUpdateMap())
        }
    }

    suspend fun deleteAchievement(id: String): Result<Unit> = deleteDoc("achievements", id)

    // Inventory & Transactions
    suspend fun saveInventoryItem(item: InventoryItem): Result<Unit> {
        require(item.name.trim().length >= 2) { "Nama barang wajib diisi" }
        return if (item.id.isBlank()) {
            createDoc("inventoryItems", { uid -> item.toCreateMap(uid) }).map { }
        } else {
            updateDoc("inventoryItems", item.id, item.toUpdateMap())
        }
    }

    suspend fun deleteInventoryItem(id: String): Result<Unit> = deleteDoc("inventoryItems", id)

    suspend fun recordInventoryTransaction(
        item: InventoryItem,
        txType: String,
        qty: Long,
        note: String,
        date: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(qty >= 1L) { "Jumlah transaksi minimal 1" }
            val (newTotal, newAvail) = when (txType) {
                "MASUK" -> (item.quantity + qty) to (item.availableQty + qty)
                "KELUAR" -> {
                    require(item.quantity >= qty && item.availableQty >= qty) { "Stok tersedia tidak mencukupi" }
                    (item.quantity - qty) to (item.availableQty - qty)
                }
                "PINJAM" -> {
                    require(item.availableQty >= qty) { "Stok tersedia tidak mencukupi untuk dipinjam" }
                    item.quantity to (item.availableQty - qty)
                }
                "KEMBALI" -> {
                    item.quantity to (item.availableQty + qty).coerceAtMost(item.quantity)
                }
                else -> error("Tipe transaksi tidak valid")
            }
            val batch = db.batch()
            val itemRef = userDoc(uid).collection("inventoryItems").document(item.id)
            batch.update(
                itemRef,
                mapOf(
                    "quantity" to newTotal,
                    "availableQty" to newAvail,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val txRef = userDoc(uid).collection("inventoryTransactions").document()
            val tx = InventoryTransaction(
                itemId = item.id,
                itemName = item.name,
                txType = txType,
                quantity = qty,
                borrowerOrNote = note,
                date = date
            )
            batch.set(txRef, tx.toCreateMap(uid))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}/inventoryItems/${item.id}")
            Result.failure(e)
        }
    }

    // Gallery
    suspend fun saveGalleryPhoto(photo: GalleryPhoto): Result<Unit> {
        require(photo.title.trim().length >= 2) { "Judul foto wajib diisi" }
        return if (photo.id.isBlank()) {
            createDoc("galleryPhotos", { uid -> photo.toCreateMap(uid) }).map { }
        } else {
            updateDoc("galleryPhotos", photo.id, photo.toUpdateMap())
        }
    }

    suspend fun deleteGalleryPhoto(id: String): Result<Unit> = deleteDoc("galleryPhotos", id)

    // Announcements
    suspend fun saveAnnouncement(announcement: Announcement): Result<Unit> {
        require(announcement.title.trim().length >= 2) { "Judul pengumuman wajib diisi" }
        require(announcement.body.trim().length >= 2) { "Isi pengumuman wajib diisi" }
        return if (announcement.id.isBlank()) {
            createDoc("announcements", { uid -> announcement.toCreateMap(uid) }).map { }
        } else {
            updateDoc("announcements", announcement.id, announcement.toUpdateMap())
        }
    }

    suspend fun deleteAnnouncement(id: String): Result<Unit> = deleteDoc("announcements", id)

    // Backup & Restore (JSON)
    fun buildBackupJson(
        members: List<ScoutMember>,
        agendaEvents: List<AgendaEvent>,
        achievements: List<Achievement>,
        inventoryItems: List<InventoryItem>,
        announcements: List<Announcement>
    ): String {
        val root = JSONObject()
        root.put("app", "Baristama SDN Kencana Indah 02")
        root.put("gudep", "22.119-22.120")
        root.put("members", JSONArray().apply {
            members.forEach { m ->
                put(JSONObject().apply {
                    put("nia", m.nia)
                    put("fullName", m.fullName)
                    put("gender", m.gender)
                    put("birthPlace", m.birthPlace)
                    put("birthDate", m.birthDate)
                    put("className", m.className)
                    put("regu", m.regu)
                    put("roleInRegu", m.roleInRegu)
                    put("address", m.address)
                    put("parentName", m.parentName)
                    put("parentPhone", m.parentPhone)
                    put("joinDate", m.joinDate)
                    put("status", m.status)
                })
            }
        })
        root.put("agendaCount", agendaEvents.size)
        root.put("achievementCount", achievements.size)
        root.put("inventoryCount", inventoryItems.size)
        root.put("announcementCount", announcements.size)
        return root.toString(2)
    }

    suspend fun restoreMembersFromBackupJson(jsonText: String): Result<Int> {
        return try {
            val uid = requireUserId()
            val root = JSONObject(jsonText)
            val membersArr = root.optJSONArray("members") ?: JSONArray()
            var imported = 0
            val batch = db.batch()
            for (i in 0 until membersArr.length()) {
                val obj = membersArr.optJSONObject(i) ?: continue
                val nia = obj.optString("nia").trim()
                val fullName = obj.optString("fullName").trim()
                if (nia.length >= 2 && fullName.length >= 2) {
                    val member = ScoutMember(
                        nia = nia,
                        fullName = fullName,
                        gender = obj.optString("gender", "Putra"),
                        birthPlace = obj.optString("birthPlace", ""),
                        birthDate = obj.optString("birthDate", ""),
                        className = obj.optString("className", "Kelas 5"),
                        regu = obj.optString("regu", "Meong Congkok"),
                        roleInRegu = obj.optString("roleInRegu", "Anggota"),
                        address = obj.optString("address", ""),
                        parentName = obj.optString("parentName", ""),
                        parentPhone = obj.optString("parentPhone", ""),
                        joinDate = obj.optString("joinDate", DateUtils.todayDdMmYyyy()),
                        status = obj.optString("status", "Aktif"),
                        qrCode = "BARISTAMA:$nia"
                    )
                    val ref = userDoc(uid).collection("members").document()
                    batch.set(ref, member.toCreateMap(uid))
                    imported++
                }
            }
            if (imported > 0) {
                batch.commit().await()
            }
            Result.success(imported)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun refreshWorkspaceFromServer(
        hostUserId: String,
        isStudentSession: Boolean,
        linkedMemberId: String
    ): Result<Unit> {
        if (hostUserId.isBlank()) return Result.success(Unit)
        return try {
            coroutineScope {
                val baseCollections = mutableListOf(
                    "appConfig",
                    "attendanceSessions",
                    "attendanceRecords",
                    "learningMaterials",
                    "skuSkkItems",
                    "quizQuestions",
                    "quizAttempts",
                    "agendaEvents",
                    "assessments",
                    "achievements",
                    "galleryPhotos",
                    "announcements"
                )
                if (!isStudentSession) {
                    baseCollections += listOf(
                        "staffAccounts",
                        "members",
                        "memberPresence",
                        "inventoryItems",
                        "inventoryTransactions"
                    )
                }
                val tasks = baseCollections.map { col ->
                    async {
                        runCatching {
                            withTimeout(7_000L) {
                                userDoc(hostUserId).collection(col).get(Source.SERVER).await()
                            }
                        }
                    }
                }
                val memberTask = if (isStudentSession && linkedMemberId.isNotBlank()) {
                    async {
                        runCatching {
                            withTimeout(7_000L) {
                                userDoc(hostUserId).collection("members").document(linkedMemberId).get(Source.SERVER).await()
                            }
                        }
                    }
                } else {
                    null
                }
                val outcomes: List<Result<*>> = tasks.awaitAll() + listOfNotNull(memberTask?.await())
                val anySucceeded = outcomes.any { it.isSuccess }
                if (!anySucceeded) {
                    val firstErr = outcomes.firstNotNullOfOrNull { it.exceptionOrNull() }
                    throw (firstErr ?: IllegalStateException("Tidak dapat terhubung ke server"))
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun getProjectId(): String =
        db.app.options.projectId?.trim().takeIf { !it.isNullOrBlank() }
            ?: "gen-lang-client-0257992793"

    private fun getDatabaseId(): String =
        runCatching { appContext?.getString(R.string.firestore_database_id)?.trim() }
            .getOrNull()
            .orEmpty()
            .ifBlank { "ai-studio-android-baristam-f56e140f-00b9-4bcf-9b0c-655b3f6d5cd7" }

    private fun restDocFullName(projectId: String, databaseId: String, docRelativePath: String): String =
        "projects/$projectId/databases/$databaseId/documents/$docRelativePath"

    private fun buildRestWriteObj(
        projectId: String,
        databaseId: String,
        docRelativePath: String,
        fields: JSONObject,
        serverTimestampFields: List<String>,
        updateMaskFields: List<String>? = null
    ): JSONObject {
        val docFullName = restDocFullName(projectId, databaseId, docRelativePath)
        val transforms = JSONArray().apply {
            serverTimestampFields.forEach { fieldName ->
                put(
                    JSONObject()
                        .put("fieldPath", fieldName)
                        .put("setToServerValue", "REQUEST_TIME")
                )
            }
        }
        return JSONObject().apply {
            put(
                "update",
                JSONObject()
                    .put("name", docFullName)
                    .put("fields", fields)
            )
            if (!updateMaskFields.isNullOrEmpty()) {
                put(
                    "updateMask",
                    JSONObject().put("fieldPaths", JSONArray(updateMaskFields))
                )
                put("currentDocument", JSONObject().put("exists", true))
            }
            if (transforms.length() > 0) {
                put("updateTransforms", transforms)
            }
        }
    }

    private fun buildStaffRestFields(
        uid: String,
        account: StaffAccount,
        includeOwnerAndCreate: Boolean
    ): JSONObject = JSONObject().apply {
        if (includeOwnerAndCreate) {
            put("userId", JSONObject().put("stringValue", uid))
        }
        put("username", JSONObject().put("stringValue", account.username.trim()))
        put("pinCode", JSONObject().put("stringValue", account.pinCode.trim()))
        put("fullName", JSONObject().put("stringValue", account.fullName.trim()))
        put("role", JSONObject().put("stringValue", account.appRole.name))
        if (account.linkedMemberId.isNotBlank() || !includeOwnerAndCreate) {
            put("linkedMemberId", JSONObject().put("stringValue", account.linkedMemberId.trim()))
        }
        put("active", JSONObject().put("booleanValue", account.active))
    }

    private fun buildMemberLoginRestFields(
        uid: String,
        staffId: String,
        account: StaffAccount,
        includeHost: Boolean
    ): JSONObject = JSONObject().apply {
        if (includeHost) {
            put("hostUserId", JSONObject().put("stringValue", uid))
        }
        put("staffId", JSONObject().put("stringValue", staffId))
        put("username", JSONObject().put("stringValue", account.username.trim()))
        put("fullName", JSONObject().put("stringValue", account.fullName.trim()))
        put("role", JSONObject().put("stringValue", account.appRole.name))
        put("linkedMemberId", JSONObject().put("stringValue", account.linkedMemberId.trim()))
        put("active", JSONObject().put("booleanValue", account.active))
    }

    private fun buildMemberRestFields(
        uid: String,
        member: ScoutMember,
        includeOwner: Boolean
    ): JSONObject = JSONObject().apply {
        if (includeOwner) {
            put("userId", JSONObject().put("stringValue", uid))
        }
        put("nia", JSONObject().put("stringValue", member.nia))
        put("fullName", JSONObject().put("stringValue", member.fullName))
        put("gender", JSONObject().put("stringValue", member.gender))
        put("birthPlace", JSONObject().put("stringValue", member.birthPlace))
        put("birthDate", JSONObject().put("stringValue", member.birthDate))
        put("className", JSONObject().put("stringValue", member.className))
        put("regu", JSONObject().put("stringValue", member.regu))
        put("roleInRegu", JSONObject().put("stringValue", member.roleInRegu))
        put("address", JSONObject().put("stringValue", member.address))
        put("parentName", JSONObject().put("stringValue", member.parentName))
        put("parentPhone", JSONObject().put("stringValue", member.parentPhone))
        put("joinDate", JSONObject().put("stringValue", member.joinDate))
        put("status", JSONObject().put("stringValue", member.status))
        put("photoUri", JSONObject().put("stringValue", member.photoUri))
        put("qrCode", JSONObject().put("stringValue", member.qrCode))
    }

    private suspend fun getFirebaseIdToken(forceRefresh: Boolean = false): String? {
        val user = auth.currentUser ?: return null
        return runCatching {
            withTimeout(12_000L) {
                user.getIdToken(forceRefresh).await().token
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private suspend fun commitFirestoreWritesViaRest(
        projectId: String,
        databaseId: String,
        writes: JSONArray,
        initialToken: String?
    ): String? {
        var token = initialToken ?: getFirebaseIdToken(forceRefresh = false)
            ?: return null

        val endpoint = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$databaseId/documents:commit"
        val bodyBytes = JSONObject()
            .put("writes", writes)
            .toString()
            .toByteArray(Charsets.UTF_8)

        var attempt = 0
        val maxAttempts = 4
        while (true) {
            coroutineContext.ensureActive()
            try {
                val (statusCode, errorBody) = withTimeout(45_000L) {
                    withContext(Dispatchers.IO) {
                        coroutineContext.ensureActive()
                        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                            requestMethod = "POST"
                            doOutput = true
                            useCaches = false
                            connectTimeout = 20_000
                            readTimeout = 40_000
                            setRequestProperty("Authorization", "Bearer $token")
                            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                            setRequestProperty("Accept", "application/json")
                            setFixedLengthStreamingMode(bodyBytes.size)
                        }
                        try {
                            conn.outputStream.use { os ->
                                os.write(bodyBytes)
                                os.flush()
                            }
                            val code = conn.responseCode
                            val err = if (code in 200..299) {
                                runCatching { conn.inputStream?.bufferedReader()?.readText() }
                                ""
                            } else {
                                runCatching { conn.errorStream?.bufferedReader()?.readText().orEmpty() }
                                    .getOrDefault("")
                            }
                            code to err
                        } finally {
                            runCatching { conn.disconnect() }
                        }
                    }
                }
                if (statusCode in 200..299) {
                    return token
                }
                val lowerErr = errorBody.lowercase()
                if (statusCode == 401) {
                    val refreshed = getFirebaseIdToken(forceRefresh = true)
                    if (!refreshed.isNullOrBlank() && attempt < maxAttempts - 1) {
                        token = refreshed
                        attempt++
                        delay(400L)
                        continue
                    }
                    throw FirebaseFirestoreException(
                        "Sesi autentikasi berakhir. Silakan login ulang sebagai Admin.",
                        FirebaseFirestoreException.Code.UNAUTHENTICATED
                    )
                }
                if (statusCode == 403 || lowerErr.contains("permission_denied") || lowerErr.contains("missing or insufficient permissions")) {
                    val msg = runCatching {
                        JSONObject(errorBody).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("").ifBlank { "Izin akses ditolak server." }
                    throw FirebaseFirestoreException(msg, FirebaseFirestoreException.Code.PERMISSION_DENIED)
                }
                if (statusCode == 429 ||
                    lowerErr.contains("quota exceeded") ||
                    lowerErr.contains("free daily write") ||
                    lowerErr.contains("resource_exhausted")
                ) {
                    markWriteCooldown()
                    throw FirebaseFirestoreException(
                        "Server sedang sibuk memproses permintaan.",
                        FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
                    )
                }
                val isRetryable = statusCode == 408 || statusCode >= 500
                if (!isRetryable || attempt >= maxAttempts - 1) {
                    val msg = runCatching {
                        JSONObject(errorBody).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("").ifBlank { "Server mengembalikan kode HTTP $statusCode" }
                    throw IOException(msg)
                }
                attempt++
                delay(750L * attempt)
            } catch (e: TimeoutCancellationException) {
                coroutineContext.ensureActive()
                if (attempt >= maxAttempts - 1) {
                    throw IllegalStateException("Koneksi timeout saat mengunggah file APK.", e)
                }
                attempt++
                delay(800L * attempt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                coroutineContext.ensureActive()
                if (attempt >= maxAttempts - 1) throw e
                attempt++
                delay(750L * attempt)
            }
        }
    }

    private suspend fun commitFirestoreDocViaRest(
        projectId: String,
        databaseId: String,
        docRelativePath: String,
        fields: JSONObject,
        serverTimestampFields: List<String>,
        initialToken: String?
    ): String? {
        val writes = JSONArray().apply {
            put(
                buildRestWriteObj(
                    projectId = projectId,
                    databaseId = databaseId,
                    docRelativePath = docRelativePath,
                    fields = fields,
                    serverTimestampFields = serverTimestampFields
                )
            )
        }
        return commitFirestoreWritesViaRest(projectId, databaseId, writes, initialToken)
    }

    suspend fun uploadAppUpdateApk(
        context: Context,
        uri: Uri,
        inspectInfo: ApkInspectInfo,
        currentConfig: BaristamaAppConfig,
        onStageChange: ((String) -> Unit)? = null,
        onProgress: (uploadedChunks: Int, totalChunks: Int) -> Unit
    ): Result<BaristamaAppConfig> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/appUpdates"
        var createdUpdateRef: com.google.firebase.firestore.DocumentReference? = null
        try {
            if (isInWriteCooldown()) return Result.failure(cooldownException())
            val uid = requireUserId()
            val rawChunkBytes = 450_000 // divisible by 3 -> 600,000 Base64 chars (< 650,000 rule limit & < 1 MiB doc limit)
            val actualSize = inspectInfo.stagedFile?.takeIf { it.exists() }?.length() ?: inspectInfo.fileSizeBytes
            val totalChunks = ((actualSize + rawChunkBytes - 1L) / rawChunkBytes)
                .toInt()
                .coerceAtLeast(1)
            require(totalChunks <= 1200) {
                "Ukuran APK terlalu besar (maksimal 500 MB)."
            }

            val updateId = "apk_${inspectInfo.versionCode}_${System.currentTimeMillis()}"
            val updateRef = userDoc(uid).collection("appUpdates").document(updateId)
            createdUpdateRef = updateRef
            path = updateRef.path

            val safeFileName = inspectInfo.fileName.take(120)
            val safeVersionCode = inspectInfo.versionCode.coerceIn(1L, 2_147_483_647L)
            val safeVersionName = inspectInfo.versionName.take(40)

            val projectId = db.app.options.projectId?.trim().takeIf { !it.isNullOrBlank() }
                ?: "gen-lang-client-0257992793"
            val databaseId = runCatching { context.getString(R.string.firestore_database_id).trim() }
                .getOrDefault("")
                .ifBlank { "ai-studio-android-baristam-f56e140f-00b9-4bcf-9b0c-655b3f6d5cd7" }

            withContext(Dispatchers.Main) {
                onStageChange?.invoke("Menghubungkan & menyiapkan sesi unggah...")
            }

            var cachedToken = getFirebaseIdToken(forceRefresh = false)
            if (cachedToken != null) {
                val parentFields = JSONObject().apply {
                    put("userId", JSONObject().put("stringValue", uid))
                    put("updateId", JSONObject().put("stringValue", updateId))
                    put("fileName", JSONObject().put("stringValue", safeFileName))
                    put("fileSizeBytes", JSONObject().put("integerValue", actualSize.toString()))
                    put("versionCode", JSONObject().put("integerValue", safeVersionCode.toString()))
                    put("versionName", JSONObject().put("stringValue", safeVersionName))
                    put("chunkCount", JSONObject().put("integerValue", totalChunks.toString()))
                }
                val newToken = commitFirestoreDocViaRest(
                    projectId = projectId,
                    databaseId = databaseId,
                    docRelativePath = updateRef.path,
                    fields = parentFields,
                    serverTimestampFields = listOf("createdAt", "updatedAt"),
                    initialToken = cachedToken
                )
                if (newToken != null) {
                    cachedToken = newToken
                }
            }

            if (cachedToken == null) {
                val parentPayload = mapOf(
                    "userId" to uid,
                    "updateId" to updateId,
                    "fileName" to safeFileName,
                    "fileSizeBytes" to actualSize,
                    "versionCode" to safeVersionCode,
                    "versionName" to safeVersionName,
                    "chunkCount" to totalChunks,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                var parentAttempt = 0
                while (true) {
                    coroutineContext.ensureActive()
                    try {
                        withTimeout(30_000L) {
                            updateRef.set(parentPayload).await()
                        }
                        break
                    } catch (e: TimeoutCancellationException) {
                        coroutineContext.ensureActive()
                        if (parentAttempt >= 2) {
                            throw IllegalStateException("Koneksi timeout saat membuat sesi unggah APK.", e)
                        }
                        parentAttempt++
                        delay(800L * parentAttempt)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val nonRetryable = isQuotaExceededError(e) || (
                            e is FirebaseFirestoreException &&
                                e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                            )
                        if (nonRetryable || parentAttempt >= 2) throw e
                        parentAttempt++
                        delay(800L * parentAttempt)
                    }
                }
            }

            withContext(Dispatchers.Main) {
                onStageChange?.invoke("Mengunggah $safeFileName (${ApkUpdateUtils.formatFileSize(actualSize)})...")
                onProgress(0, totalChunks)
            }

            val tokenRef = java.util.concurrent.atomic.AtomicReference(cachedToken)
            val uploadedCounter = java.util.concurrent.atomic.AtomicInteger(0)
            withContext(Dispatchers.IO) {
                val staged = inspectInfo.stagedFile?.takeIf { it.exists() && it.length() > 0L }
                val stream = staged?.inputStream()
                    ?: context.contentResolver.openInputStream(uri)
                    ?: error("Tidak dapat membaca file APK dari perangkat.")
                stream.use { input ->
                    val buffer = ByteArray(rawChunkBytes)
                    var chunkIdx = 0
                    val batchSize = 5 // ~3 MB per REST :commit (safe under 10 MB Firestore limit)
                    while (true) {
                        coroutineContext.ensureActive()
                        val chunkGroup = mutableListOf<Pair<Int, String>>()
                        while (chunkGroup.size < batchSize) {
                            var filled = 0
                            while (filled < rawChunkBytes) {
                                val n = input.read(buffer, filled, rawChunkBytes - filled)
                                if (n <= 0) break
                                filled += n
                            }
                            if (filled <= 0) break
                            val b64 = Base64.encodeToString(buffer, 0, filled, Base64.NO_WRAP)
                            chunkGroup.add(chunkIdx to b64)
                            chunkIdx++
                        }
                        if (chunkGroup.isEmpty()) break

                        val activeToken = tokenRef.get()
                        if (!activeToken.isNullOrBlank()) {
                            val batchWrites = JSONArray().apply {
                                chunkGroup.forEach { (idx, b64) ->
                                    val chunkDocRef = updateRef.collection("chunks").document(idx.toString())
                                    val chunkFields = JSONObject().apply {
                                        put("userId", JSONObject().put("stringValue", uid))
                                        put("updateId", JSONObject().put("stringValue", updateId))
                                        put("chunkIndex", JSONObject().put("integerValue", idx.toString()))
                                        put("chunkData", JSONObject().put("stringValue", b64))
                                    }
                                    put(
                                        buildRestWriteObj(
                                            projectId = projectId,
                                            databaseId = databaseId,
                                            docRelativePath = chunkDocRef.path,
                                            fields = chunkFields,
                                            serverTimestampFields = listOf("createdAt")
                                        )
                                    )
                                }
                            }
                            val updatedToken = commitFirestoreWritesViaRest(
                                projectId = projectId,
                                databaseId = databaseId,
                                writes = batchWrites,
                                initialToken = activeToken
                            )
                            if (!updatedToken.isNullOrBlank()) {
                                tokenRef.set(updatedToken)
                            }
                            val doneNow = uploadedCounter.addAndGet(chunkGroup.size).coerceAtMost(totalChunks)
                            withContext(Dispatchers.Main) {
                                onProgress(doneNow, totalChunks)
                            }
                        } else {
                            coroutineScope {
                                chunkGroup.chunked(3).forEach { sdkGroup ->
                                    sdkGroup.map { (idx, b64) ->
                                        async {
                                            val chunkDocRef = updateRef.collection("chunks").document(idx.toString())
                                            val chunkPayload = mapOf(
                                                "userId" to uid,
                                                "updateId" to updateId,
                                                "chunkIndex" to idx,
                                                "chunkData" to b64,
                                                "createdAt" to FieldValue.serverTimestamp()
                                            )
                                            var attempt = 0
                                            while (true) {
                                                coroutineContext.ensureActive()
                                                try {
                                                    withTimeout(30_000L) {
                                                        chunkDocRef.set(chunkPayload).await()
                                                    }
                                                    break
                                                } catch (e: TimeoutCancellationException) {
                                                    coroutineContext.ensureActive()
                                                    if (attempt >= 2) {
                                                        throw IllegalStateException("Koneksi timeout saat mengunggah bagian APK #$idx.", e)
                                                    }
                                                    attempt++
                                                    delay(800L * attempt)
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    val nonRetryable = isQuotaExceededError(e) || (
                                                        e is FirebaseFirestoreException &&
                                                            e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                                                        )
                                                    if (nonRetryable || attempt >= 2) throw e
                                                    attempt++
                                                    delay(800L * attempt)
                                                }
                                            }
                                            val doneNow = uploadedCounter.incrementAndGet().coerceAtMost(totalChunks)
                                            withContext(Dispatchers.Main) {
                                                onProgress(doneNow, totalChunks)
                                            }
                                        }
                                    }.awaitAll()
                                }
                            }
                        }
                    }
                }
            }

            withContext(Dispatchers.Main) {
                onStageChange?.invoke("Menyimpan informasi pembaruan...")
            }

            val uploadedCount = uploadedCounter.get().coerceAtLeast(1)
            val updatedConfig = currentConfig.copy(
                id = "main",
                latestAppVersionCode = maxOf(
                    safeVersionCode,
                    currentConfig.latestAppVersionCode
                ),
                latestAppVersionName = safeVersionName,
                appApkFileName = safeFileName,
                appApkFileSizeBytes = actualSize,
                appApkChunkCount = uploadedCount.toLong(),
                appApkUpdateId = updateId
            )
            saveAppConfig(updatedConfig).getOrThrow()

            // Remove older APK update docs after new config is safely stored
            runCatching {
                val allUpdates = withTimeoutOrNull(8_000L) {
                    userDoc(uid).collection("appUpdates").get().await()
                }
                allUpdates?.documents?.filter { it.id != updateId }?.forEach { oldDoc ->
                    val oldChunks = withTimeoutOrNull(6_000L) {
                        oldDoc.reference.collection("chunks").get().await()
                    }
                    oldChunks?.documents?.chunked(200)?.forEach { group ->
                        val b = db.batch()
                        group.forEach { b.delete(it.reference) }
                        runCatching { withTimeoutOrNull(6_000L) { b.commit().await() } }
                    }
                    runCatching { withTimeoutOrNull(5_000L) { oldDoc.reference.delete().await() } }
                }
            }

            return Result.success(updatedConfig)
        } catch (e: CancellationException) {
            val partialRef = createdUpdateRef
            if (partialRef != null) {
                withContext(kotlinx.coroutines.NonCancellable) {
                    runCatching {
                        withTimeoutOrNull(8_000L) {
                            val partialChunks = runCatching { partialRef.collection("chunks").get().await() }.getOrNull()
                            partialChunks?.documents?.chunked(200)?.forEach { group ->
                                val b = db.batch()
                                group.forEach { b.delete(it.reference) }
                                runCatching { b.commit().await() }
                            }
                            runCatching { partialRef.delete().await() }
                        }
                    }
                }
            }
            throw e
        } catch (e: Exception) {
            val partialRef = createdUpdateRef
            if (partialRef != null && !isQuotaExceededError(e)) {
                withContext(kotlinx.coroutines.NonCancellable) {
                    runCatching {
                        withTimeoutOrNull(8_000L) {
                            val partialChunks = runCatching { partialRef.collection("chunks").get().await() }.getOrNull()
                            partialChunks?.documents?.chunked(200)?.forEach { group ->
                                val b = db.batch()
                                group.forEach { b.delete(it.reference) }
                                runCatching { b.commit().await() }
                            }
                            runCatching { partialRef.delete().await() }
                        }
                    }
                }
            }
            handleFirestoreError(e, OperationType.WRITE, path)
            return Result.failure(e)
        } finally {
            runCatching { inspectInfo.stagedFile?.delete() }
        }
    }

    suspend fun clearUploadedUpdateApk(currentConfig: BaristamaAppConfig): Result<BaristamaAppConfig> {
        val path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/appUpdates"
        return try {
            val uid = requireUserId()
            val updatedConfig = currentConfig.copy(
                id = "main",
                appApkFileName = "",
                appApkFileSizeBytes = 0L,
                appApkChunkCount = 0L,
                appApkUpdateId = ""
            )
            saveAppConfig(updatedConfig).getOrThrow()

            runCatching {
                val allUpdates = userDoc(uid).collection("appUpdates").get().await()
                allUpdates.documents.forEach { doc ->
                    val chunks = runCatching { doc.reference.collection("chunks").get().await() }.getOrNull()
                    chunks?.documents?.chunked(200)?.forEach { group ->
                        val b = db.batch()
                        group.forEach { b.delete(it.reference) }
                        runCatching { b.commit().await() }
                    }
                    runCatching { doc.reference.delete().await() }
                }
            }

            Result.success(updatedConfig)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun downloadAppUpdateApk(
        context: Context,
        hostUserId: String,
        config: BaristamaAppConfig,
        onProgress: (downloadedChunks: Int, totalChunks: Int) -> Unit
    ): Result<File> {
        val uid = hostUserId.trim().ifBlank { auth.currentUser?.uid.orEmpty() }
        val updateId = config.appApkUpdateId.trim()
        val totalChunks = config.appApkChunkCount.toInt()
        if (uid.isBlank() || updateId.isBlank() || totalChunks <= 0) {
            return Result.failure(IllegalStateException("File APK pembaruan langsung belum tersedia."))
        }
        val path = "users/$uid/appUpdates/$updateId"
        return try {
            val targetFile = ApkUpdateUtils.getCachedApkFile(context, updateId)
            if (targetFile.exists() && config.appApkFileSizeBytes > 0L && targetFile.length() == config.appApkFileSizeBytes) {
                onProgress(totalChunks, totalChunks)
                return Result.success(targetFile)
            }

            ApkUpdateUtils.clearOldCachedApks(context, keepUpdateId = updateId)
            val tempFile = File(ApkUpdateUtils.getUpdatesCacheDir(context), "${updateId}.part")
            val chunksCol = userDoc(uid).collection("appUpdates").document(updateId).collection("chunks")

            withContext(Dispatchers.IO) {
                FileOutputStream(tempFile).use { fos ->
                    var downloaded = 0
                    val allIndices = (0 until totalChunks).toList()
                    for (group in allIndices.chunked(3)) {
                        coroutineContext.ensureActive()
                        val snaps = coroutineScope {
                            group.map { idx ->
                                async {
                                    var attempt = 0
                                    while (true) {
                                        coroutineContext.ensureActive()
                                        try {
                                            return@async withTimeout(35_000L) {
                                                chunksCol.document(idx.toString()).get().await()
                                            }
                                        } catch (e: TimeoutCancellationException) {
                                            coroutineContext.ensureActive()
                                            if (attempt >= 2) {
                                                throw IllegalStateException("Koneksi timeout saat mengunduh bagian APK #$idx.", e)
                                            }
                                            attempt++
                                            delay(700L * attempt)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            val isPermission = e is FirebaseFirestoreException &&
                                                e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                                            if (isPermission || attempt >= 2) throw e
                                            attempt++
                                            delay(700L * attempt)
                                        }
                                    }
                                    @Suppress("UNREACHABLE_CODE")
                                    error("Unreachable")
                                }
                            }.awaitAll()
                        }
                        for (snap in snaps) {
                            val b64 = snap.getString("chunkData").orEmpty()
                            if (b64.isBlank()) {
                                error("Potongan file APK tidak lengkap di server. Coba lagi sebentar.")
                            }
                            val decoded = Base64.decode(b64, Base64.DEFAULT)
                            fos.write(decoded)
                        }
                        downloaded += group.size
                        withContext(Dispatchers.Main) {
                            onProgress(downloaded.coerceAtMost(totalChunks), totalChunks)
                        }
                    }
                    fos.flush()
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
            }
            Result.success(targetFile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }
}
