package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.firebase.BaristamaRepository
import com.example.data.firebase.MemberLoginOutcome
import com.example.data.local.CachedPortalSnapshot
import com.example.data.local.LocalPortalCache
import com.example.data.local.PendingLocalOverrides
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
import com.example.util.ApkUpdateUtils
import com.example.util.DateUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class MemberAttendanceStat(
    val member: ScoutMember,
    val hadir: Int,
    val izin: Int,
    val sakit: Int,
    val alpa: Int,
    val totalMeetings: Int,
    val percentage: Double
) {
    val categoryLabel: String
        get() = when {
            percentage >= 90.0 -> "Sangat Baik"
            percentage >= 80.0 -> "Baik"
            percentage >= 70.0 -> "Cukup"
            else -> "Perlu Perhatian"
        }
}

class BaristamaViewModel(
    private val repository: BaristamaRepository,
    private val portalCache: LocalPortalCache,
    val currentUserId: String,
    val userEmail: String,
    val userDisplayName: String,
    val initialPinAccount: StaffAccount? = null
) : ViewModel() {

    val isMemberPinSession: Boolean = initialPinAccount != null
    val hasFirebaseHostSession: Boolean = currentUserId.isNotBlank() && !isMemberPinSession

    private val _activeRole = MutableStateFlow(initialPinAccount?.appRole ?: AppRole.ADMIN)
    val activeRole: StateFlow<AppRole> = _activeRole.asStateFlow()

    private val _activePortalName = MutableStateFlow(
        initialPinAccount?.fullName?.ifBlank { initialPinAccount.username }
            ?: userDisplayName.ifBlank { "Admin Baristama" }
    )
    val activePortalName: StateFlow<String> = _activePortalName.asStateFlow()

    private val _linkedMemberId = MutableStateFlow(initialPinAccount?.linkedMemberId.orEmpty())
    val linkedMemberId: StateFlow<String> = _linkedMemberId.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _sessionInvalidatedMessage = MutableStateFlow<String?>(null)
    val sessionInvalidatedMessage: StateFlow<String?> = _sessionInvalidatedMessage.asStateFlow()

    private val _latestPinAccount = MutableStateFlow(initialPinAccount)
    private var isSessionForeground = false
    private var lastPresenceSentAtMs = 0L
    private var lastPresenceOnlineState: Boolean? = null

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _apkTransferProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val apkTransferProgress: StateFlow<Pair<Int, Int>?> = _apkTransferProgress.asStateFlow()

    private val _apkTransferLabel = MutableStateFlow<String?>(null)
    val apkTransferLabel: StateFlow<String?> = _apkTransferLabel.asStateFlow()

    private var apkTransferJob: Job? = null

    private val cacheLock = Any()
    private val _cachedSnapshot = MutableStateFlow(portalCache.load())
    private val _pendingOverrides = MutableStateFlow(
        portalCache.loadPending().let { loaded ->
            if (currentUserId.isNotBlank() && loaded.hostUserId.isNotBlank() && loaded.hostUserId != currentUserId) {
                PendingLocalOverrides(
                    hostUserId = currentUserId,
                    seededHostUids = loaded.seededHostUids,
                    syncedVersionByUid = loaded.syncedVersionByUid
                )
            } else {
                loaded.copy(hostUserId = currentUserId.ifBlank { loaded.hostUserId })
            }
        }
    )
    private val _cacheDirtyCounter = MutableStateFlow(0L)
    private val _pendingDirtyCounter = MutableStateFlow(0L)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _cacheDirtyCounter.collectLatest { count ->
                if (count <= 0L) return@collectLatest
                delay(400L)
                val latest = synchronized(cacheLock) { _cachedSnapshot.value }
                portalCache.save(latest)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _pendingDirtyCounter.collectLatest { count ->
                if (count <= 0L) return@collectLatest
                delay(200L)
                val latest = synchronized(cacheLock) { _pendingOverrides.value }
                portalCache.savePending(latest)
            }
        }
    }

    private fun updatePortalSnapshot(transform: (CachedPortalSnapshot) -> CachedPortalSnapshot) {
        synchronized(cacheLock) {
            val updated = transform(_cachedSnapshot.value)
            if (updated == _cachedSnapshot.value) return
            _cachedSnapshot.value = updated
            _cacheDirtyCounter.value = _cacheDirtyCounter.value + 1L
        }
    }

    private fun updatePendingOverrides(transform: (PendingLocalOverrides) -> PendingLocalOverrides) {
        synchronized(cacheLock) {
            val current = _pendingOverrides.value
            val updated = transform(current)
            if (updated == current) return
            _pendingOverrides.value = updated
            _pendingDirtyCounter.value = _pendingDirtyCounter.value + 1L
        }
    }

    private fun <T> applyOverrides(
        base: List<T>,
        idOf: (T) -> String,
        upserted: Map<String, T>,
        deletedIds: Set<String>
    ): List<T> {
        if (upserted.isEmpty() && deletedIds.isEmpty()) return base
        return base.filterNot { idOf(it) in deletedIds || idOf(it) in upserted } + upserted.values
    }

    private fun isLocalFallbackEligible(err: Throwable?): Boolean {
        if (err == null) return false
        if (repository.isQuotaExceededError(err)) return true
        val firestoreErr = generateSequence(err) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            firestoreErr?.code == FirebaseFirestoreException.Code.UNAUTHENTICATED
        ) {
            return false
        }
        return err !is IllegalArgumentException
    }

    private fun <T> Flow<List<T>>.toSafeStateFlow(
        tag: String,
        allowOnlineRead: Boolean = currentUserId.isNotBlank() && !isMemberPinSession,
        cacheSelector: (CachedPortalSnapshot) -> List<T>,
        onSync: (CachedPortalSnapshot, List<T>) -> CachedPortalSnapshot
    ): StateFlow<UiState<List<T>>> {
        return if (allowOnlineRead && currentUserId.isNotBlank()) {
            this.map<List<T>, UiState<List<T>>> { list ->
                updatePortalSnapshot { snap -> onSync(snap, list) }
                UiState.Success(list)
            }.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w("BaristamaVM", "Error observing $tag", rootError)
                val cached = cacheSelector(_cachedSnapshot.value)
                if (cached.isNotEmpty()) {
                    emit(UiState.Success(cached))
                } else {
                    emit(UiState.Error(rootError.message ?: "Gagal memuat $tag"))
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Success(cacheSelector(_cachedSnapshot.value))
            )
        } else {
            _cachedSnapshot
                .map<CachedPortalSnapshot, UiState<List<T>>> { snap ->
                    UiState.Success(cacheSelector(snap))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000L),
                    initialValue = UiState.Success(cacheSelector(_cachedSnapshot.value))
                )
        }
    }

    private val rawStaffAccountsState = repository.observeStaffAccounts(currentUserId).toSafeStateFlow(
        tag = "akun",
        allowOnlineRead = currentUserId.isNotBlank() && !isMemberPinSession,
        cacheSelector = { it.staffAccounts },
        onSync = { snap, list -> snap.copy(hostUserId = currentUserId, hostAdminName = userDisplayName, staffAccounts = list) }
    )
    val staffAccountsState: StateFlow<UiState<List<StaffAccount>>> = combine(
        rawStaffAccountsState,
        _pendingOverrides
    ) { state, pending ->
        if (state !is UiState.Success || (pending.upsertedStaff.isEmpty() && pending.deletedStaffIds.isEmpty())) state
        else {
            val base = state.data.filterNot { acc ->
                acc.id in pending.deletedStaffIds ||
                    acc.id in pending.upsertedStaff ||
                    pending.upsertedStaff.values.any { p ->
                        p.linkedMemberId.isNotBlank() && p.linkedMemberId == acc.linkedMemberId
                    }
            }
            UiState.Success(base + pending.upsertedStaff.values)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = rawStaffAccountsState.value
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val rawMembersState = if (isMemberPinSession) {
        _linkedMemberId.flatMapLatest { mId ->
            repository.observeSingleMember(currentUserId, mId)
        }.toSafeStateFlow(
            tag = "profil anggota",
            allowOnlineRead = currentUserId.isNotBlank(),
            cacheSelector = { it.members },
            onSync = { snap, list ->
                if (list.isEmpty()) snap
                else snap.copy(members = (snap.members.filterNot { m -> m.id == list.first().id } + list))
            }
        )
    } else {
        repository.observeMembers(currentUserId).toSafeStateFlow(
            tag = "anggota",
            allowOnlineRead = currentUserId.isNotBlank(),
            cacheSelector = { it.members },
            onSync = { snap, list -> snap.copy(members = list) }
        )
    }
    val membersState: StateFlow<UiState<List<ScoutMember>>> = combine(
        rawMembersState,
        _pendingOverrides
    ) { state, pending ->
        if (state !is UiState.Success || (pending.upsertedMembers.isEmpty() && pending.deletedMemberIds.isEmpty())) state
        else UiState.Success(applyOverrides(state.data, { it.id }, pending.upsertedMembers, pending.deletedMemberIds))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = rawMembersState.value
    )

    private val rawSessionsState = repository.observeAttendanceSessions(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "sesi absensi",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.sessions },
        onSync = { snap, list -> snap.copy(sessions = list) }
    )
    val sessionsState: StateFlow<UiState<List<AttendanceSession>>> = combine(rawSessionsState, _pendingOverrides) { s, p ->
        if (s !is UiState.Success || (p.upsertedSessions.isEmpty() && p.deletedSessionIds.isEmpty())) s
        else UiState.Success(applyOverrides(s.data, { it.id }, p.upsertedSessions, p.deletedSessionIds))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), rawSessionsState.value)

    private val rawRecordsState = repository.observeAttendanceRecords(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "catatan absensi",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.records },
        onSync = { snap, list -> snap.copy(records = list) }
    )
    val recordsState: StateFlow<UiState<List<AttendanceRecord>>> = combine(rawRecordsState, _pendingOverrides) { s, p ->
        if (s !is UiState.Success || (p.upsertedRecords.isEmpty() && p.deletedRecordIds.isEmpty())) s
        else UiState.Success(applyOverrides(s.data, { it.id }, p.upsertedRecords, p.deletedRecordIds))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), rawRecordsState.value)

    private val rawMaterialsState = repository.observeLearningMaterials(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "bahan ajar",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.materials },
        onSync = { snap, list -> snap.copy(materials = list) }
    )
    val materialsState: StateFlow<UiState<List<LearningMaterial>>> = combine(rawMaterialsState, _pendingOverrides) { s, p ->
        if (s !is UiState.Success || (p.upsertedMaterials.isEmpty() && p.deletedMaterialIds.isEmpty())) s
        else UiState.Success(applyOverrides(s.data, { it.id }, p.upsertedMaterials, p.deletedMaterialIds))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), rawMaterialsState.value)

    private val rawQuizQuestionsState = repository.observeQuizQuestions(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "soal kuis",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.quizQuestions },
        onSync = { snap, list -> snap.copy(quizQuestions = list) }
    )
    val quizQuestionsState: StateFlow<UiState<List<QuizQuestion>>> = combine(rawQuizQuestionsState, _pendingOverrides) { s, p ->
        if (s !is UiState.Success || (p.upsertedQuestions.isEmpty() && p.deletedQuestionIds.isEmpty())) s
        else UiState.Success(applyOverrides(s.data, { it.id }, p.upsertedQuestions, p.deletedQuestionIds))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), rawQuizQuestionsState.value)

    val quizAttemptsState = repository.observeQuizAttempts(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "riwayat kuis",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.quizAttempts },
        onSync = { snap, list -> snap.copy(quizAttempts = list) }
    )

    private val rawAgendaState = repository.observeAgendaEvents(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "agenda",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.agendaEvents },
        onSync = { snap, list -> snap.copy(agendaEvents = list) }
    )
    val agendaState: StateFlow<UiState<List<AgendaEvent>>> = combine(rawAgendaState, _pendingOverrides) { s, p ->
        if (s !is UiState.Success || (p.upsertedAgenda.isEmpty() && p.deletedAgendaIds.isEmpty())) s
        else UiState.Success(applyOverrides(s.data, { it.id }, p.upsertedAgenda, p.deletedAgendaIds))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), rawAgendaState.value)

    private val rawAssessmentsState = repository.observeAssessments(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "penilaian",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.assessments },
        onSync = { snap, list -> snap.copy(assessments = list) }
    )
    val assessmentsState: StateFlow<UiState<List<MemberAssessment>>> = combine(rawAssessmentsState, _pendingOverrides) { s, p ->
        if (s !is UiState.Success || (p.upsertedAssessments.isEmpty() && p.deletedAssessmentIds.isEmpty())) s
        else UiState.Success(applyOverrides(s.data, { it.id }, p.upsertedAssessments, p.deletedAssessmentIds))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), rawAssessmentsState.value)

    // SKU & SKK: shared table with PDF learning materials (Firestore-synced, zero per-student statuses)
    private val rawSkuSkkItemsState = repository.observeSkuSkkItems(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "SKU & SKK",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.skuSkkItems },
        onSync = { snap, list -> snap.copy(skuSkkItems = list) }
    )
    val skuSkkItemsState: StateFlow<UiState<List<SkuSkkItem>>> = combine(rawSkuSkkItemsState, _pendingOverrides) { s, p ->
        if (s !is UiState.Success) {
            s
        } else {
            val merged = applyOverrides(s.data, { it.id }, p.upsertedSkuItems, p.deletedSkuItemIds)
            UiState.Success(merged.sortedWith(compareBy<SkuSkkItem> { it.orderNo }.thenBy { it.pointTitle.lowercase() }))
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Success(
            _cachedSnapshot.value.skuSkkItems.sortedWith(compareBy<SkuSkkItem> { it.orderNo }.thenBy { it.pointTitle.lowercase() })
        )
    )

    private val rawAchievementsState = repository.observeAchievements(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "prestasi",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.achievements },
        onSync = { snap, list -> snap.copy(achievements = list) }
    )
    val achievementsState: StateFlow<UiState<List<Achievement>>> = combine(rawAchievementsState, _pendingOverrides) { s, p ->
        if (s !is UiState.Success || (p.upsertedAchievements.isEmpty() && p.deletedAchievementIds.isEmpty())) s
        else UiState.Success(applyOverrides(s.data, { it.id }, p.upsertedAchievements, p.deletedAchievementIds))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), rawAchievementsState.value)

    private val rawInventoryState = repository.observeInventoryItems(currentUserId).toSafeStateFlow(
        tag = "inventaris",
        allowOnlineRead = currentUserId.isNotBlank() && !isMemberPinSession,
        cacheSelector = { it.inventoryItems },
        onSync = { snap, list -> snap.copy(inventoryItems = list) }
    )
    val inventoryState: StateFlow<UiState<List<InventoryItem>>> = combine(rawInventoryState, _pendingOverrides) { s, p ->
        if (s !is UiState.Success || (p.upsertedInventory.isEmpty() && p.deletedInventoryIds.isEmpty())) s
        else UiState.Success(applyOverrides(s.data, { it.id }, p.upsertedInventory, p.deletedInventoryIds))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), rawInventoryState.value)

    val transactionsState = repository.observeInventoryTransactions(currentUserId).toSafeStateFlow(
        tag = "transaksi inventaris",
        allowOnlineRead = currentUserId.isNotBlank() && !isMemberPinSession,
        cacheSelector = { it.inventoryTransactions },
        onSync = { snap, list -> snap.copy(inventoryTransactions = list) }
    )

    private val rawGalleryState = repository.observeGalleryPhotos(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "galeri",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.galleryPhotos },
        onSync = { snap, list -> snap.copy(galleryPhotos = list) }
    )
    val galleryState: StateFlow<UiState<List<GalleryPhoto>>> = combine(rawGalleryState, _pendingOverrides) { s, p ->
        if (s !is UiState.Success || (p.upsertedGallery.isEmpty() && p.deletedGalleryIds.isEmpty())) s
        else UiState.Success(applyOverrides(s.data, { it.id }, p.upsertedGallery, p.deletedGalleryIds))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), rawGalleryState.value)

    private val rawAnnouncementsState = repository.observeAnnouncements(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "pengumuman",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.announcements },
        onSync = { snap, list -> snap.copy(announcements = list) }
    )
    val announcementsState: StateFlow<UiState<List<Announcement>>> = combine(rawAnnouncementsState, _pendingOverrides) { s, p ->
        if (s !is UiState.Success || (p.upsertedAnnouncements.isEmpty() && p.deletedAnnouncementIds.isEmpty())) s
        else UiState.Success(applyOverrides(s.data, { it.id }, p.upsertedAnnouncements, p.deletedAnnouncementIds))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), rawAnnouncementsState.value)

    private val _appConfigLocal = MutableStateFlow(_pendingOverrides.value.appConfigOverride ?: _cachedSnapshot.value.appConfig)
    val appConfigState: StateFlow<BaristamaAppConfig> = if (currentUserId.isNotBlank()) {
        combine(
            repository.observeAppConfig(currentUserId, allowStudentRead = isMemberPinSession),
            _pendingOverrides
        ) { list, pending ->
            pending.appConfigOverride ?: (list.firstOrNull { it.id == "main" } ?: list.firstOrNull() ?: _appConfigLocal.value).also { cfg ->
                _appConfigLocal.value = cfg
                updatePortalSnapshot { it.copy(appConfig = cfg) }
            }
        }
            .catch { emit(_appConfigLocal.value) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = _appConfigLocal.value
            )
    } else {
        _cachedSnapshot
            .map { it.appConfig }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = _cachedSnapshot.value.appConfig
            )
    }

    val presenceState: StateFlow<UiState<List<UserPresence>>> = if (hasFirebaseHostSession) {
        repository.observeUserPresence(currentUserId)
            .map<List<UserPresence>, UiState<List<UserPresence>>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(UiState.Success(emptyList()))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Success(emptyList())
            )
    } else {
        MutableStateFlow<UiState<List<UserPresence>>>(UiState.Success(emptyList())).asStateFlow()
    }

    init {
        if (currentUserId.isNotBlank() && initialPinAccount == null) {
            val cachedSkuAtStartup = _cachedSnapshot.value.skuSkkItems
                .filter { it.id.isNotBlank() && it.pointTitle.isNotBlank() }
            viewModelScope.launch {
                val alreadySeeded = withContext(Dispatchers.IO) { portalCache.isWorkspaceSeeded(currentUserId) }
                if (!alreadySeeded) {
                    repository.ensureWorkspaceSeeded(currentUserId, userDisplayName, userEmail)
                        .onSuccess {
                            withContext(Dispatchers.IO) { portalCache.markWorkspaceSeeded(currentUserId) }
                        }
                        .onFailure { err ->
                            if (!repository.isQuotaExceededError(err)) {
                                _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal menyiapkan ruang kerja.")
                            }
                        }
                }
                val lastSyncedVer = withContext(Dispatchers.IO) { portalCache.getLastSyncedVersionCode(currentUserId) }
                if (lastSyncedVer < BuildConfig.VERSION_CODE) {
                    repository.syncAdminInstalledVersion(
                        uid = currentUserId,
                        installedVersionCode = BuildConfig.VERSION_CODE,
                        installedVersionName = BuildConfig.VERSION_NAME
                    ).onSuccess {
                        withContext(Dispatchers.IO) { portalCache.markVersionSynced(currentUserId, BuildConfig.VERSION_CODE) }
                    }
                }
                if (cachedSkuAtStartup.isNotEmpty()) {
                    val serverIds = repository.fetchServerSkuSkkItemIds(currentUserId).getOrNull()
                    if (serverIds != null && serverIds.isEmpty()) {
                        val toMigrate = cachedSkuAtStartup.filter { it.id !in _pendingOverrides.value.deletedSkuItemIds }
                        if (toMigrate.isNotEmpty()) {
                            updatePendingOverrides { p ->
                                p.copy(upsertedSkuItems = toMigrate.associateBy { it.id } + p.upsertedSkuItems)
                            }
                            toMigrate.forEach { localItem ->
                                val pdfBytes = withContext(Dispatchers.IO) {
                                    portalCache.readSkuPdfBytes(localItem.localPdfPath)
                                        ?: repository.readCachedSkuPdfLocally(localItem)
                                }
                                repository.saveSkuSkkItemWithPdf(
                                    item = localItem,
                                    pdfBytes = pdfBytes,
                                    removeExistingPdf = false
                                ).onSuccess { saved ->
                                    updatePendingOverrides { p ->
                                        p.copy(upsertedSkuItems = p.upsertedSkuItems - localItem.id - saved.id)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (isMemberPinSession && initialPinAccount != null && currentUserId.isNotBlank()) {
            viewModelScope.launch {
                var verifiedServerDoc = false
                repository.authenticateMemberOnline(initialPinAccount.username, initialPinAccount.pinCode)
                    .onSuccess { outcome ->
                        when (outcome) {
                            is MemberLoginOutcome.Success -> {
                                verifiedServerDoc = true
                                val fresh = outcome.session.account
                                val prevLinked = _linkedMemberId.value
                                _latestPinAccount.value = fresh
                                _linkedMemberId.value = fresh.linkedMemberId
                                _activeRole.value = fresh.appRole
                                _activePortalName.value = fresh.fullName.ifBlank { fresh.username }
                                withContext(Dispatchers.IO) {
                                    portalCache.cacheAuthenticatedMember(fresh, outcome.session.hostUserId)
                                }
                                if (isSessionForeground && fresh.linkedMemberId != prevLinked) {
                                    sendPresenceUpdate(online = true)
                                }
                            }
                            is MemberLoginOutcome.Inactive -> {
                                withContext(Dispatchers.IO) { portalCache.setAutoRestoreSession(false) }
                                _sessionInvalidatedMessage.value =
                                    "Akun \"${outcome.fullName}\" sedang dinonaktifkan oleh Admin."
                            }
                            MemberLoginOutcome.NotFound -> {
                                withContext(Dispatchers.IO) { portalCache.setAutoRestoreSession(false) }
                                _sessionInvalidatedMessage.value =
                                    "Username atau PIN akun Anda telah diubah atau dihapus oleh Admin. Silakan masuk ulang."
                            }
                        }
                    }

                repository.observeMemberLoginAccount(initialPinAccount.username, initialPinAccount.pinCode)
                    .collect { liveSession ->
                        if (liveSession == null) {
                            if (verifiedServerDoc) {
                                withContext(Dispatchers.IO) { portalCache.setAutoRestoreSession(false) }
                                _sessionInvalidatedMessage.value =
                                    "Username atau PIN akun Anda telah diubah atau dihapus oleh Admin. Silakan masuk ulang."
                            }
                            return@collect
                        }
                        verifiedServerDoc = true
                        val fresh = liveSession.account
                        if (!fresh.active) {
                            withContext(Dispatchers.IO) { portalCache.setAutoRestoreSession(false) }
                            _sessionInvalidatedMessage.value =
                                "Akun \"${fresh.fullName}\" sedang dinonaktifkan oleh Admin."
                            return@collect
                        }
                        val prevLinked = _linkedMemberId.value
                        _latestPinAccount.value = fresh
                        _linkedMemberId.value = fresh.linkedMemberId
                        _activeRole.value = fresh.appRole
                        _activePortalName.value = fresh.fullName.ifBlank { fresh.username }
                        withContext(Dispatchers.IO) {
                            portalCache.cacheAuthenticatedMember(fresh, liveSession.hostUserId)
                        }
                        if (isSessionForeground && fresh.linkedMemberId != prevLinked) {
                            sendPresenceUpdate(online = true)
                        }
                    }
            }
        }
    }

    private suspend fun sendPresenceUpdate(online: Boolean, force: Boolean = false) {
        if (!isMemberPinSession || currentUserId.isBlank() || repository.isInWriteCooldown()) return
        val now = System.currentTimeMillis()
        if (!force && lastPresenceOnlineState == online && (now - lastPresenceSentAtMs) < 10 * 60_000L) {
            return
        }
        val acc = _latestPinAccount.value ?: return
        val memberId = _linkedMemberId.value.ifBlank { acc.linkedMemberId }
        val fullName = _activePortalName.value.ifBlank { acc.fullName.ifBlank { acc.username } }
        lastPresenceOnlineState = online
        lastPresenceSentAtMs = now
        repository.updateUserPresence(
            hostUserId = currentUserId,
            memberId = memberId,
            staffId = acc.id,
            fullName = fullName,
            online = online
        )
    }

    fun setSessionForegroundActive(active: Boolean) {
        if (active == isSessionForeground) return
        isSessionForeground = active
        if (!isMemberPinSession || currentUserId.isBlank() || repository.isInWriteCooldown()) return
        if (active) {
            val now = System.currentTimeMillis()
            if (lastPresenceOnlineState != true || (now - lastPresenceSentAtMs) >= 10 * 60_000L) {
                viewModelScope.launch { sendPresenceUpdate(online = true) }
            }
        } else {
            if (lastPresenceOnlineState != true) return
            val hostUid = currentUserId
            val acc = _latestPinAccount.value ?: return
            val memberId = _linkedMemberId.value.ifBlank { acc.linkedMemberId }
            val fullName = _activePortalName.value.ifBlank { acc.fullName.ifBlank { acc.username } }
            lastPresenceOnlineState = false
            lastPresenceSentAtMs = System.currentTimeMillis()
            CoroutineScope(Dispatchers.IO).launch {
                withTimeoutOrNull(4_000L) {
                    repository.updateUserPresence(hostUid, memberId, acc.id, fullName, online = false)
                }
            }
        }
    }

    fun markSessionOffline() {
        isSessionForeground = false
        if (!isMemberPinSession || currentUserId.isBlank() || repository.isInWriteCooldown()) return
        if (lastPresenceOnlineState != true) return
        val hostUid = currentUserId
        val acc = _latestPinAccount.value ?: return
        val memberId = _linkedMemberId.value.ifBlank { acc.linkedMemberId }
        val fullName = _activePortalName.value.ifBlank { acc.fullName.ifBlank { acc.username } }
        lastPresenceOnlineState = false
        lastPresenceSentAtMs = System.currentTimeMillis()
        CoroutineScope(Dispatchers.IO).launch {
            withTimeoutOrNull(4_000L) {
                repository.updateUserPresence(hostUid, memberId, acc.id, fullName, online = false)
            }
        }
    }

    fun refreshStudentSessionSync() {
        val acc = _latestPinAccount.value ?: return
        if (!isMemberPinSession || currentUserId.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.authenticateMemberOnline(acc.username, acc.pinCode)
                    .onSuccess { outcome ->
                        when (outcome) {
                            is MemberLoginOutcome.Success -> {
                                val fresh = outcome.session.account
                                _latestPinAccount.value = fresh
                                _linkedMemberId.value = fresh.linkedMemberId
                                _activeRole.value = fresh.appRole
                                _activePortalName.value = fresh.fullName.ifBlank { fresh.username }
                                withContext(Dispatchers.IO) {
                                    portalCache.cacheAuthenticatedMember(fresh, outcome.session.hostUserId)
                                }
                                _feedbackMessage.value = if (fresh.linkedMemberId.isNotBlank()) {
                                    "Data akun siswa berhasil disinkronkan!"
                                } else {
                                    "Akun aktif, namun Admin belum menautkan akun ini ke Data Anggota."
                                }
                            }
                            is MemberLoginOutcome.Inactive -> {
                                _feedbackMessage.value = "Akun sedang dinonaktifkan oleh Admin."
                            }
                            MemberLoginOutcome.NotFound -> {
                                _feedbackMessage.value = "Akun tidak ditemukan di server."
                            }
                        }
                    }
                    .onFailure {
                        _feedbackMessage.value = "Gagal menyinkronkan akun. Periksa koneksi internet."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun refreshPageData(onNetworkRefresh: () -> Unit = {}) {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            onNetworkRefresh()
            try {
                if (currentUserId.isBlank()) {
                    delay(350)
                    _feedbackMessage.value = "Tampilan halaman diperbarui."
                    return@launch
                }
                if (isMemberPinSession) {
                    val acc = _latestPinAccount.value
                    if (acc != null) {
                        repository.authenticateMemberOnline(acc.username, acc.pinCode)
                            .onSuccess { outcome ->
                                when (outcome) {
                                    is MemberLoginOutcome.Success -> {
                                        val fresh = outcome.session.account
                                        _latestPinAccount.value = fresh
                                        _linkedMemberId.value = fresh.linkedMemberId
                                        _activeRole.value = fresh.appRole
                                        _activePortalName.value = fresh.fullName.ifBlank { fresh.username }
                                        withContext(Dispatchers.IO) {
                                            portalCache.cacheAuthenticatedMember(fresh, outcome.session.hostUserId)
                                        }
                                    }
                                    is MemberLoginOutcome.Inactive -> {
                                        withContext(Dispatchers.IO) { portalCache.setAutoRestoreSession(false) }
                                        _sessionInvalidatedMessage.value =
                                            "Akun \"${outcome.fullName}\" sedang dinonaktifkan oleh Admin."
                                    }
                                    MemberLoginOutcome.NotFound -> {
                                        withContext(Dispatchers.IO) { portalCache.setAutoRestoreSession(false) }
                                        _sessionInvalidatedMessage.value =
                                            "Username atau PIN akun Anda telah diubah atau dihapus oleh Admin. Silakan masuk ulang."
                                    }
                                }
                            }
                    }
                } else {
                    syncPendingCoreOverridesToServer()
                    val lastVer = withContext(Dispatchers.IO) { portalCache.getLastSyncedVersionCode(currentUserId) }
                    if (lastVer < BuildConfig.VERSION_CODE) {
                        repository.syncAdminInstalledVersion(
                            uid = currentUserId,
                            installedVersionCode = BuildConfig.VERSION_CODE,
                            installedVersionName = BuildConfig.VERSION_NAME
                        ).onSuccess {
                            withContext(Dispatchers.IO) { portalCache.markVersionSynced(currentUserId, BuildConfig.VERSION_CODE) }
                        }
                    }
                }

                val res = repository.refreshWorkspaceFromServer(
                    hostUserId = currentUserId,
                    isStudentSession = isMemberPinSession,
                    linkedMemberId = _linkedMemberId.value
                )
                delay(300)
                if (res.isSuccess) {
                    _feedbackMessage.value = "Halaman & data terbaru berhasil disinkronkan!"
                } else {
                    _feedbackMessage.value = "Koneksi lambat/offline, menampilkan data tersimpan."
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private suspend fun syncPendingCoreOverridesToServer() {
        if (currentUserId.isBlank() || isMemberPinSession) return
        val pending = _pendingOverrides.value
        pending.appConfigOverride?.let { cfg ->
            if (repository.saveAppConfig(cfg).isSuccess) {
                updatePendingOverrides { it.copy(appConfigOverride = null) }
            }
        }
        pending.upsertedMembers.forEach { (key, member) ->
            val target = if (member.id.startsWith("local_mem_")) member else member.copy(id = key)
            repository.saveMember(target).onSuccess { saved ->
                updatePendingOverrides { p ->
                    p.copy(upsertedMembers = p.upsertedMembers - key - saved.id)
                }
            }
        }
        pending.deletedMemberIds.forEach { id ->
            if (repository.deleteMember(id).isSuccess) {
                updatePendingOverrides { p -> p.copy(deletedMemberIds = p.deletedMemberIds - id) }
            }
        }
        pending.upsertedStaff.forEach { (key, acc) ->
            repository.saveStaffAccount(acc).onSuccess { saved ->
                updatePendingOverrides { p ->
                    p.copy(upsertedStaff = p.upsertedStaff - key - saved.id)
                }
            }
        }
        pending.deletedStaffIds.forEach { id ->
            if (repository.deleteStaffAccount(id).isSuccess) {
                updatePendingOverrides { p -> p.copy(deletedStaffIds = p.deletedStaffIds - id) }
            }
        }
        pending.upsertedSessions.forEach { (sessionId, session) ->
            val recs = pending.upsertedRecords.values.filter { it.sessionId == sessionId }
                .ifEmpty { _cachedSnapshot.value.records.filter { it.sessionId == sessionId } }
            repository.saveAttendanceSessionAndRecords(session, recs).onSuccess { savedId ->
                updatePendingOverrides { p ->
                    p.copy(
                        upsertedSessions = p.upsertedSessions - sessionId - savedId,
                        upsertedRecords = p.upsertedRecords.filterValues { it.sessionId != sessionId && it.sessionId != savedId }
                    )
                }
            }
        }
        pending.deletedSessionIds.forEach { sessionId ->
            if (repository.deleteAttendanceSession(sessionId).isSuccess) {
                updatePendingOverrides { p -> p.copy(deletedSessionIds = p.deletedSessionIds - sessionId) }
            }
        }
        pending.upsertedSkuItems.forEach { (key, item) ->
            val pdfBytes = withContext(Dispatchers.IO) {
                portalCache.readSkuPdfBytes(item.localPdfPath)
                    ?: repository.readCachedSkuPdfLocally(item)
            }
            repository.saveSkuSkkItemWithPdf(
                item = item.copy(id = key),
                pdfBytes = pdfBytes,
                removeExistingPdf = false
            ).onSuccess { saved ->
                updatePendingOverrides { p -> p.copy(upsertedSkuItems = p.upsertedSkuItems - key - saved.id) }
            }
        }
        pending.deletedSkuItemIds.forEach { id ->
            if (repository.deleteSkuSkkItem(id).isSuccess) {
                updatePendingOverrides { p -> p.copy(deletedSkuItemIds = p.deletedSkuItemIds - id) }
            }
        }
    }

    override fun onCleared() {
        markSessionOffline()
        super.onCleared()
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun showMessage(msg: String) {
        _feedbackMessage.value = msg
    }

    fun previewRoleAsAdmin(role: AppRole) {
        if (isMemberPinSession) return
        _activeRole.value = role
        _activePortalName.value = when (role) {
            AppRole.ADMIN -> userDisplayName.ifBlank { "Admin Baristama" }
            AppRole.PEMBINA -> "Pratinjau Pembina Gudep"
            AppRole.ANGGOTA -> "Pratinjau Anggota Gudep"
        }
        _feedbackMessage.value = "Mode tampilan: ${role.label}"
    }

    val canManageMembers: Boolean get() = _activeRole.value == AppRole.ADMIN || _activeRole.value == AppRole.PEMBINA
    val canManageAdmin: Boolean get() = _activeRole.value == AppRole.ADMIN

    private fun runMutation(
        successMessage: String,
        onCommitSuccess: (() -> Unit)? = null,
        onRollbackLocal: (() -> Unit)? = null,
        block: suspend () -> Result<Any>
    ) {
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Perubahan hanya dapat disimpan oleh Admin/Pembina yang terhubung ke akun Google."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = block()
                result.onSuccess {
                    onCommitSuccess?.invoke()
                    _feedbackMessage.value = successMessage
                }.onFailure { err ->
                    if (isLocalFallbackEligible(err)) {
                        _feedbackMessage.value = successMessage
                    } else {
                        onRollbackLocal?.invoke()
                        _feedbackMessage.value = repository.friendlyErrorMessage(err, "Operasi gagal diproses.")
                    }
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun syncMemberLoginsNow() {
        if (currentUserId.isBlank() || isMemberPinSession) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                syncPendingCoreOverridesToServer()
                repository.purgeOrphanedStudentRecords()
                repository.syncAllMemberLoginsForUser(currentUserId)
                    .onSuccess { count ->
                        _feedbackMessage.value = if (count > 0) {
                            "$count akun login siswa berhasil disinkronkan ke server!"
                        } else {
                            "Semua akun login siswa sudah sinkron."
                        }
                    }
                    .onFailure { err ->
                        _feedbackMessage.value = if (repository.isQuotaExceededError(err)) {
                            "Akun login tetap tersimpan dan siap digunakan di perangkat ini."
                        } else {
                            repository.friendlyErrorMessage(err, "Gagal menyinkronkan akun login.")
                        }
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun saveStaffAccount(account: StaffAccount) {
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Perubahan hanya dapat disimpan oleh Admin/Pembina yang terhubung ke akun Google."
            return
        }
        val cleanUser = repository.normalizeMemberUsername(account.username).take(60)
        val cleanPin = account.pinCode.trim().filter { it.isLetterOrDigit() }.take(20)
        val cleanName = account.fullName.trim().take(120)
        if (cleanUser.length < 2) {
            _feedbackMessage.value = "Username minimal 2 karakter (tanpa spasi & @)."
            return
        }
        if (cleanPin.length < 4) {
            _feedbackMessage.value = "PIN login minimal 4 karakter."
            return
        }
        if (cleanName.length < 2) {
            _feedbackMessage.value = "Nama lengkap minimal 2 karakter."
            return
        }

        val liveAccounts = ((staffAccountsState.value as? UiState.Success)?.data
            ?: _cachedSnapshot.value.staffAccounts)
            .filter { it.id.isNotBlank() }
        val liveMembers = ((membersState.value as? UiState.Success)?.data
            ?: _cachedSnapshot.value.members)

        val requestedLinkedId = account.linkedMemberId.trim()
        val linkedStillExists = requestedLinkedId.isNotBlank() &&
            (liveMembers.isEmpty() || liveMembers.any { it.id == requestedLinkedId })
        val autoLinkedId = if (account.appRole == AppRole.ANGGOTA) {
            if (linkedStillExists) {
                requestedLinkedId
            } else {
                val cleanNameNorm = cleanName.replace(Regex("\\s+"), " ")
                liveMembers.firstOrNull {
                    it.fullName.trim().replace(Regex("\\s+"), " ").equals(cleanNameNorm, ignoreCase = true) ||
                        it.nia.trim().equals(cleanUser, ignoreCase = true)
                }?.id.orEmpty()
            }
        } else {
            if (linkedStillExists) requestedLinkedId else ""
        }

        val resolvedId = account.id.trim().ifBlank {
            liveAccounts.firstOrNull { acc ->
                (autoLinkedId.isNotBlank() && acc.linkedMemberId == autoLinkedId) ||
                    (acc.linkedMemberId.isBlank() &&
                        acc.appRole == AppRole.ANGGOTA &&
                        acc.fullName.trim().replace(Regex("\\s+"), " ")
                            .equals(cleanName.replace(Regex("\\s+"), " "), ignoreCase = true) &&
                        repository.normalizeMemberUsername(acc.username).equals(cleanUser, ignoreCase = true))
            }?.id.orEmpty()
        }

        val duplicateUser = liveAccounts.firstOrNull {
            it.id != resolvedId &&
                repository.normalizeMemberUsername(it.username).equals(cleanUser, ignoreCase = true)
        }
        if (duplicateUser != null) {
            _feedbackMessage.value = "Username \"$cleanUser\" sudah digunakan oleh ${duplicateUser.fullName}."
            return
        }

        val normalizedAccount = account.copy(
            id = resolvedId,
            userId = currentUserId,
            username = cleanUser,
            pinCode = cleanPin,
            fullName = cleanName,
            linkedMemberId = autoLinkedId
        )
        val safeUserSlug = cleanUser.lowercase().replace(Regex("[^a-z0-9_\\-]"), "_").ifBlank { "user" }
        val pendingKey = resolvedId.ifBlank { "local_staff_$safeUserSlug" }
        val optimisticAcc = normalizedAccount.copy(id = pendingKey)
        updatePendingOverrides { p ->
            p.copy(
                upsertedStaff = p.upsertedStaff + (pendingKey to optimisticAcc),
                deletedStaffIds = p.deletedStaffIds - pendingKey - resolvedId
            )
        }
        updatePortalSnapshot { snap ->
            val cleaned = snap.staffAccounts.filterNot {
                it.id.isBlank() || it.id == pendingKey || (resolvedId.isNotBlank() && it.id == resolvedId)
            }
            snap.copy(staffAccounts = cleaned + optimisticAcc)
        }

        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.saveStaffAccount(normalizedAccount)
                    .onSuccess { savedAcc ->
                        updatePendingOverrides { p ->
                            p.copy(upsertedStaff = p.upsertedStaff - pendingKey - savedAcc.id)
                        }
                        updatePortalSnapshot { snap ->
                            val cleaned = snap.staffAccounts.filterNot {
                                it.id.isBlank() || it.id == pendingKey || it.id == savedAcc.id
                            }
                            snap.copy(staffAccounts = cleaned + savedAcc)
                        }
                        _feedbackMessage.value = "Akun login \"$cleanUser\" berhasil disimpan & disinkronkan!"
                    }
                    .onFailure { err ->
                        if (isLocalFallbackEligible(err)) {
                            _feedbackMessage.value = "Akun login \"$cleanUser\" berhasil disimpan!"
                        } else {
                            updatePendingOverrides { p -> p.copy(upsertedStaff = p.upsertedStaff - pendingKey) }
                            _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal menyimpan akun login.")
                        }
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun toggleStaffAccountActive(account: StaffAccount) {
        val toggled = account.copy(active = !account.active)
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Perubahan hanya dapat disimpan oleh Admin yang terhubung ke akun Google."
            return
        }
        val safeToggleSlug = toggled.username.lowercase().replace(Regex("[^a-z0-9_\\-]"), "_").ifBlank { "user" }
        val pendingKey = toggled.id.ifBlank { "local_staff_$safeToggleSlug" }
        updatePendingOverrides { p ->
            p.copy(
                upsertedStaff = p.upsertedStaff + (pendingKey to toggled),
                deletedStaffIds = p.deletedStaffIds - pendingKey
            )
        }
        updatePortalSnapshot { snap ->
            val cleaned = snap.staffAccounts.filterNot { it.id.isBlank() || it.id == pendingKey || it.id == toggled.id }
            snap.copy(staffAccounts = cleaned + toggled)
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.saveStaffAccount(toggled)
                    .onSuccess { savedAcc ->
                        updatePendingOverrides { p ->
                            p.copy(upsertedStaff = p.upsertedStaff - pendingKey - savedAcc.id)
                        }
                        updatePortalSnapshot { snap ->
                            val cleaned = snap.staffAccounts.filterNot {
                                it.id.isBlank() || it.id == pendingKey || it.id == savedAcc.id
                            }
                            snap.copy(staffAccounts = cleaned + savedAcc)
                        }
                        _feedbackMessage.value = if (savedAcc.active) {
                            "Akun @${savedAcc.username} diaktifkan & siap login!"
                        } else {
                            "Akun @${savedAcc.username} dinonaktifkan."
                        }
                    }
                    .onFailure { err ->
                        if (isLocalFallbackEligible(err)) {
                            _feedbackMessage.value = if (toggled.active) {
                                "Akun @${toggled.username} diaktifkan!"
                            } else {
                                "Akun @${toggled.username} dinonaktifkan."
                            }
                        } else {
                            updatePendingOverrides { p -> p.copy(upsertedStaff = p.upsertedStaff - pendingKey) }
                            _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal mengubah status akun.")
                        }
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteStaffAccount(id: String) {
        updatePendingOverrides { p ->
            p.copy(
                upsertedStaff = p.upsertedStaff - id,
                deletedStaffIds = p.deletedStaffIds + id
            )
        }
        updatePortalSnapshot { snap ->
            snap.copy(staffAccounts = snap.staffAccounts.filterNot { it.id == id })
        }
        runMutation(
            successMessage = "Akun login dihapus",
            onCommitSuccess = {
                updatePendingOverrides { p -> p.copy(deletedStaffIds = p.deletedStaffIds - id) }
            }
        ) { repository.deleteStaffAccount(id) }
    }

    fun saveMember(member: ScoutMember) {
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Perubahan hanya dapat disimpan oleh Admin/Pembina yang terhubung ke akun Google."
            return
        }
        val cleanNia = member.nia.trim().take(40)
        val cleanName = member.fullName.trim().take(120)
        if (cleanNia.length < 2) {
            _feedbackMessage.value = "NIA minimal 2 karakter."
            return
        }
        if (cleanName.length < 2) {
            _feedbackMessage.value = "Nama anggota minimal 2 karakter."
            return
        }
        val pendingKey = member.id.trim().ifBlank { "local_mem_${System.currentTimeMillis()}" }
        val optimisticMember = member.copy(
            id = pendingKey,
            userId = currentUserId,
            nia = cleanNia,
            fullName = cleanName
        )
        updatePendingOverrides { p ->
            p.copy(
                upsertedMembers = p.upsertedMembers + (pendingKey to optimisticMember),
                deletedMemberIds = p.deletedMemberIds - pendingKey
            )
        }
        updatePortalSnapshot { snap ->
            val cleaned = snap.members.filterNot { it.id == pendingKey || (member.id.isNotBlank() && it.id == member.id) }
            snap.copy(members = cleaned + optimisticMember)
        }

        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.saveMember(member)
                    .onSuccess { savedMember ->
                        updatePendingOverrides { p ->
                            p.copy(upsertedMembers = p.upsertedMembers - pendingKey - savedMember.id)
                        }
                        updatePortalSnapshot { snap ->
                            val cleaned = snap.members.filterNot {
                                it.id == pendingKey || it.id == savedMember.id
                            }
                            snap.copy(members = cleaned + savedMember)
                        }
                        _feedbackMessage.value = "Data anggota \"${savedMember.fullName}\" berhasil disimpan!"
                    }
                    .onFailure { err ->
                        if (isLocalFallbackEligible(err)) {
                            _feedbackMessage.value = "Data anggota \"${optimisticMember.fullName}\" berhasil disimpan!"
                        } else {
                            updatePendingOverrides { p -> p.copy(upsertedMembers = p.upsertedMembers - pendingKey) }
                            _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal menyimpan data anggota.")
                        }
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteMember(id: String) {
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Perubahan hanya dapat disimpan oleh Admin/Pembina yang terhubung ke akun Google."
            return
        }
        updatePendingOverrides { p ->
            val linkedStaffIds = p.upsertedStaff.values.filter { it.linkedMemberId == id }.map { it.id }
            p.copy(
                upsertedMembers = p.upsertedMembers - id,
                deletedMemberIds = p.deletedMemberIds + id,
                upsertedStaff = p.upsertedStaff.filterValues { it.linkedMemberId != id },
                deletedStaffIds = p.deletedStaffIds + linkedStaffIds
            )
        }
        updatePortalSnapshot { snap ->
            val target = snap.members.firstOrNull { it.id == id }
            val targetNameNorm = target?.fullName?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
            val targetNia = target?.nia?.trim().orEmpty()
            snap.copy(
                members = snap.members.filterNot { it.id == id },
                staffAccounts = snap.staffAccounts.filterNot { acc ->
                    acc.linkedMemberId == id || (
                        acc.linkedMemberId.isBlank() &&
                            acc.appRole == AppRole.ANGGOTA &&
                            ((targetNameNorm.isNotBlank() &&
                                acc.fullName.trim().replace(Regex("\\s+"), " ").equals(targetNameNorm, ignoreCase = true)) ||
                                (targetNia.isNotBlank() &&
                                    repository.normalizeMemberUsername(acc.username).equals(targetNia, ignoreCase = true)))
                        )
                },
                records = snap.records.filterNot { it.memberId == id },
                assessments = snap.assessments.filterNot { it.memberId == id },
                skuSkkStatuses = snap.skuSkkStatuses.filterNot { it.memberId == id }
            )
        }
        runMutation(
            successMessage = "Data anggota, presensi, dan akun PIN terkait berhasil dihapus",
            onCommitSuccess = {
                updatePendingOverrides { p -> p.copy(deletedMemberIds = p.deletedMemberIds - id) }
            }
        ) {
            repository.deleteMember(id)
        }
    }

    fun clearAllPinAccounts() {
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Perubahan hanya dapat disimpan oleh Admin yang terhubung ke akun Google."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.clearAllPinAccounts()
                    .onSuccess { count ->
                        updatePendingOverrides { p ->
                            p.copy(upsertedStaff = emptyMap(), deletedStaffIds = emptySet())
                        }
                        updatePortalSnapshot { snap -> snap.copy(staffAccounts = emptyList()) }
                        _feedbackMessage.value = if (count > 0) {
                            "$count akun PIN berhasil dibersihkan."
                        } else {
                            "Daftar akun PIN sudah bersih."
                        }
                    }
                    .onFailure { err ->
                        _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal membersihkan akun PIN.")
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun clearAllAttendanceData() {
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Perubahan hanya dapat disimpan oleh Admin/Pembina yang terhubung ke akun Google."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.clearAllAttendanceData()
                    .onSuccess {
                        updatePortalSnapshot { snap ->
                            snap.copy(sessions = emptyList(), records = emptyList())
                        }
                        _feedbackMessage.value = "Seluruh data sesi dan presensi siswa berhasil dibersihkan."
                    }
                    .onFailure { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Gagal membersihkan data presensi."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun saveStudentOwnProfile(
        member: ScoutMember,
        onSuccess: () -> Unit = {}
    ) {
        val targetMemberId = member.id.ifBlank { _linkedMemberId.value }
        if (currentUserId.isBlank() || targetMemberId.isBlank()) {
            _feedbackMessage.value = "Akun siswa belum tertaut ke data anggota KTA."
            return
        }
        val optimistic = member.copy(id = targetMemberId)
        updatePendingOverrides { p ->
            p.copy(
                upsertedMembers = p.upsertedMembers + (targetMemberId to optimistic),
                deletedMemberIds = p.deletedMemberIds - targetMemberId
            )
        }
        updatePortalSnapshot { snap ->
            val updatedList = snap.members.map {
                if (it.id == targetMemberId) optimistic else it
            }
            snap.copy(members = updatedList)
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.updateStudentProfile(
                    hostUserId = currentUserId,
                    memberId = targetMemberId,
                    birthPlace = member.birthPlace,
                    birthDate = member.birthDate,
                    parentName = member.parentName,
                    parentPhone = member.parentPhone,
                    address = member.address,
                    photoUri = member.photoUri
                ).onSuccess {
                    updatePendingOverrides { p ->
                        p.copy(upsertedMembers = p.upsertedMembers - targetMemberId)
                    }
                    _feedbackMessage.value = "Biodata & foto profil tersimpan!"
                    onSuccess()
                }.onFailure { err ->
                    if (isLocalFallbackEligible(err)) {
                        _feedbackMessage.value = "Biodata & foto profil tersimpan!"
                        onSuccess()
                    } else {
                        _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal memperbarui profil.")
                    }
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun importMembersFromCsvRows(rows: List<List<String>>) {
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Impor anggota hanya tersedia untuk Admin."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            var count = 0
            try {
                rows.forEach { cols ->
                    if (cols.size >= 2) {
                        val nia = cols.getOrNull(0)?.trim().orEmpty()
                        val name = cols.getOrNull(1)?.trim().orEmpty()
                        if (nia.length >= 2 && name.length >= 2) {
                            val gender = cols.getOrNull(2)?.trim().let { if (it == "Putri") "Putri" else "Putra" }
                            val className = cols.getOrNull(3)?.trim()?.ifBlank { "Kelas 5" } ?: "Kelas 5"
                            val regu = cols.getOrNull(4)?.trim().let {
                                if (it == "Bougenville") "Bougenville" else if (gender == "Putri") "Bougenville" else "Meong Congkok"
                            }
                            val roleInRegu = cols.getOrNull(5)?.trim()?.ifBlank { "Anggota" } ?: "Anggota"
                            val status = if (className.equals("Alumni", ignoreCase = true)) "Alumni" else "Aktif"
                            val res = repository.saveMember(
                                ScoutMember(
                                    nia = nia,
                                    fullName = name,
                                    gender = gender,
                                    className = className,
                                    regu = regu,
                                    roleInRegu = roleInRegu,
                                    status = status,
                                    joinDate = DateUtils.todayDdMmYyyy(),
                                    qrCode = "BARISTAMA:$nia"
                                )
                            )
                            if (res.isSuccess) count++
                        }
                    }
                }
                _feedbackMessage.value = "$count anggota berhasil diimpor dari Excel/CSV"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun sanitizeSessionCode(raw: String): String = repository.sanitizeSessionCode(raw)

    fun saveAttendanceSession(
        session: AttendanceSession,
        records: List<AttendanceRecord>,
        desiredSessionCode: String = ""
    ) {
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Perubahan hanya dapat disimpan oleh Admin/Pembina yang terhubung ke akun Google."
            return
        }
        val oldId = session.id.trim()
        val fallbackSessionId = oldId.ifBlank {
            val cleanDesired = repository.sanitizeSessionCode(desiredSessionCode)
            cleanDesired.ifBlank { "sesi_${System.currentTimeMillis()}" }
        }
        val optimisticSession = session.copy(
            id = fallbackSessionId,
            userId = currentUserId,
            date = DateUtils.formatDdMmYyyy(session.date)
        )
        val optimisticRecords = records.map { rec ->
            rec.copy(
                id = "${fallbackSessionId}_${rec.memberId}",
                userId = currentUserId,
                sessionId = fallbackSessionId,
                date = optimisticSession.date
            )
        }
        updatePendingOverrides { p ->
            p.copy(
                upsertedSessions = p.upsertedSessions + (fallbackSessionId to optimisticSession),
                deletedSessionIds = p.deletedSessionIds - fallbackSessionId,
                upsertedRecords = p.upsertedRecords + optimisticRecords.associateBy { it.id },
                deletedRecordIds = p.deletedRecordIds - optimisticRecords.map { it.id }.toSet()
            )
        }
        updatePortalSnapshot { snap ->
            val updatedSessions = snap.sessions.filterNot {
                it.id == fallbackSessionId || (oldId.isNotBlank() && it.id == oldId)
            } + optimisticSession
            val updatedRecords = snap.records.filterNot {
                it.sessionId == fallbackSessionId || (oldId.isNotBlank() && it.sessionId == oldId)
            } + optimisticRecords
            snap.copy(sessions = updatedSessions, records = updatedRecords)
        }

        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.saveAttendanceSessionAndRecords(session, records, desiredSessionCode)
                    .onSuccess { savedSessionId ->
                        val savedSession = optimisticSession.copy(id = savedSessionId)
                        val savedRecords = optimisticRecords.map { rec ->
                            rec.copy(id = "${savedSessionId}_${rec.memberId}", sessionId = savedSessionId)
                        }
                        updatePendingOverrides { p ->
                            p.copy(
                                upsertedSessions = p.upsertedSessions - fallbackSessionId - savedSessionId,
                                upsertedRecords = p.upsertedRecords - optimisticRecords.map { it.id }.toSet() - savedRecords.map { it.id }.toSet()
                            )
                        }
                        if (savedSessionId != fallbackSessionId) {
                            updatePortalSnapshot { snap ->
                                val updatedSessions = snap.sessions.filterNot {
                                    it.id == savedSessionId || it.id == fallbackSessionId
                                } + savedSession
                                val updatedRecords = snap.records.filterNot {
                                    it.sessionId == savedSessionId || it.sessionId == fallbackSessionId
                                } + savedRecords
                                snap.copy(sessions = updatedSessions, records = updatedRecords)
                            }
                        }
                        _feedbackMessage.value = "Absensi latihan & rekap (${savedRecords.size} anggota) berhasil disimpan!"
                    }
                    .onFailure { err ->
                        if (isLocalFallbackEligible(err)) {
                            _feedbackMessage.value = "Absensi latihan & rekap (${optimisticRecords.size} anggota) berhasil disimpan!"
                        } else {
                            _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal menyimpan absensi.")
                        }
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun createOrGetAttendanceSessionForQr(
        session: AttendanceSession,
        desiredSessionCode: String = "",
        onReady: (AttendanceSession) -> Unit
    ) {
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Sesi Admin diperlukan untuk membuat QR absensi."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.ensureOrCreateAttendanceSession(session, desiredSessionCode)
                    .onSuccess { sessionId ->
                        val oldId = session.id.trim()
                        val ready = session.copy(id = sessionId, userId = currentUserId)
                        updatePortalSnapshot { snap ->
                            val updatedSessions = snap.sessions.filterNot {
                                it.id == sessionId || (oldId.isNotBlank() && it.id == oldId)
                            } + ready
                            val updatedRecords = if (oldId.isNotBlank() && oldId != sessionId) {
                                snap.records.map { rec ->
                                    if (rec.sessionId == oldId) rec.copy(id = "${sessionId}_${rec.memberId}", sessionId = sessionId) else rec
                                }
                            } else {
                                snap.records
                            }
                            snap.copy(sessions = updatedSessions, records = updatedRecords)
                        }
                        onReady(ready)
                    }
                    .onFailure { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Gagal menyiapkan QR absensi."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun renameAttendanceSession(
        oldSessionId: String,
        newRawCode: String,
        onSuccess: (AttendanceSession) -> Unit = {}
    ) {
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Sesi Admin diperlukan untuk menyunting kode sesi."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.renameAttendanceSession(oldSessionId, newRawCode)
                    .onSuccess { renamed ->
                        updatePortalSnapshot { snap ->
                            val updatedSessions = snap.sessions.filterNot {
                                it.id == oldSessionId || it.id == renamed.id
                            } + renamed
                            val updatedRecords = snap.records.map { rec ->
                                if (rec.sessionId == oldSessionId) {
                                    rec.copy(id = "${renamed.id}_${rec.memberId}", sessionId = renamed.id)
                                } else {
                                    rec
                                }
                            }
                            snap.copy(sessions = updatedSessions, records = updatedRecords)
                        }
                        _feedbackMessage.value = "Kode sesi presensi diubah ke \"${renamed.id}\"!"
                        onSuccess(renamed)
                    }
                    .onFailure { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Gagal mengubah kode sesi."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun submitStudentQrCheckIn(
        sessionId: String,
        sessionDate: String,
        onComplete: (Boolean, String) -> Unit
    ) {
        val targetMemberId = _linkedMemberId.value
        val studentName = _activePortalName.value
        if (currentUserId.isBlank() || targetMemberId.isBlank()) {
            val msg = "Akun siswa belum tertaut ke data anggota KTA. Minta Admin menautkan akun di menu Anggota."
            _feedbackMessage.value = msg
            onComplete(false, msg)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.submitStudentQrAttendance(
                    hostUserId = currentUserId,
                    memberId = targetMemberId,
                    studentName = studentName,
                    sessionId = sessionId,
                    sessionDate = sessionDate
                ).onSuccess { isNewCheckIn ->
                    val msg = if (isNewCheckIn) {
                        "Presensi HADIR berhasil dicatat untuk $studentName!"
                    } else {
                        "Kamu sudah tercatat HADIR pada sesi ini."
                    }
                    _feedbackMessage.value = msg
                    onComplete(true, msg)
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Gagal mencatat presensi QR."
                    _feedbackMessage.value = msg
                    onComplete(false, msg)
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteAttendanceSession(sessionId: String) {
        updatePendingOverrides { p ->
            val removedRecIds = _cachedSnapshot.value.records
                .filter { it.sessionId == sessionId }
                .map { it.id }
                .toSet()
            p.copy(
                upsertedSessions = p.upsertedSessions - sessionId,
                deletedSessionIds = p.deletedSessionIds + sessionId,
                upsertedRecords = p.upsertedRecords.filterValues { it.sessionId != sessionId },
                deletedRecordIds = p.deletedRecordIds + removedRecIds
            )
        }
        updatePortalSnapshot { snap ->
            snap.copy(
                sessions = snap.sessions.filterNot { it.id == sessionId },
                records = snap.records.filterNot { it.sessionId == sessionId }
            )
        }
        runMutation(
            successMessage = "Riwayat absensi dihapus",
            onCommitSuccess = {
                updatePendingOverrides { p -> p.copy(deletedSessionIds = p.deletedSessionIds - sessionId) }
            }
        ) { repository.deleteAttendanceSession(sessionId) }
    }

    fun saveLearningMaterial(material: LearningMaterial) =
        saveLearningMaterialWithPdf(material, null)

    fun saveLearningMaterialWithPdf(
        material: LearningMaterial,
        pdfBytes: ByteArray?,
        onComplete: (Boolean) -> Unit = {}
    ) {
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Hanya Admin/Pembina yang dapat menyimpan materi."
            onComplete(false)
            return
        }
        val cleanTitle = material.title.trim()
        val hasContent = material.content.trim().length >= 2 || pdfBytes != null || material.hasPdf
        if (cleanTitle.length < 2 || !hasContent) {
            _feedbackMessage.value = if (cleanTitle.length < 2) "Judul materi wajib diisi." else "Isi materi atau file PDF wajib diisi."
            onComplete(false)
            return
        }
        val localId = material.id.ifBlank { "local_mat_${System.currentTimeMillis()}" }
        val optimistic = material.copy(id = localId, userId = currentUserId, title = cleanTitle)
        if (pdfBytes != null) {
            repository.cachePdfLocally(optimistic, pdfBytes)
        }
        updatePendingOverrides { p ->
            p.copy(
                upsertedMaterials = p.upsertedMaterials + (localId to optimistic),
                deletedMaterialIds = p.deletedMaterialIds - localId
            )
        }
        updatePortalSnapshot { snap ->
            val rest = snap.materials.filterNot { it.id == localId || (material.id.isNotBlank() && it.id == material.id) }
            snap.copy(materials = rest + optimistic)
        }
        viewModelScope.launch {
            _isBusy.value = true
            var succeeded = false
            try {
                repository.saveLearningMaterialWithPdf(material, pdfBytes)
                    .onSuccess {
                        succeeded = true
                        updatePendingOverrides { p ->
                            p.copy(upsertedMaterials = p.upsertedMaterials - localId - material.id)
                        }
                        _feedbackMessage.value = if (pdfBytes != null) {
                            "Materi & dokumen PDF berhasil disimpan!"
                        } else {
                            "Bahan ajar disimpan"
                        }
                    }
                    .onFailure { err ->
                        if (isLocalFallbackEligible(err)) {
                            succeeded = true
                            _feedbackMessage.value = if (pdfBytes != null) {
                                "Materi & dokumen PDF berhasil disimpan!"
                            } else {
                                "Bahan ajar disimpan"
                            }
                        } else {
                            updatePendingOverrides { p ->
                                p.copy(upsertedMaterials = p.upsertedMaterials - localId)
                            }
                            _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal menyimpan materi PDF.")
                        }
                    }
            } finally {
                _isBusy.value = false
                onComplete(succeeded)
            }
        }
    }

    suspend fun loadMaterialPdfBytes(material: LearningMaterial): Result<ByteArray> =
        repository.loadLearningMaterialPdfBytes(currentUserId, material)

    fun toggleMaterialCompleted(material: LearningMaterial) {
        val toggled = material.copy(completed = !material.completed)
        updatePendingOverrides { p ->
            p.copy(upsertedMaterials = p.upsertedMaterials + (material.id to toggled))
        }
        updatePortalSnapshot { snap ->
            val updated = snap.materials.map {
                if (it.id == material.id) toggled else it
            }
            snap.copy(materials = updated)
        }
        if (isMemberPinSession || currentUserId.isBlank()) {
            _feedbackMessage.value = if (material.completed) "Materi dibuka kembali" else "Materi ditandai selesai!"
            return
        }
        runMutation(
            successMessage = if (material.completed) "Materi dibuka kembali" else "Materi ditandai selesai!",
            onCommitSuccess = {
                updatePendingOverrides { p -> p.copy(upsertedMaterials = p.upsertedMaterials - material.id) }
            }
        ) {
            repository.toggleMaterialCompleted(material)
        }
    }

    fun deleteLearningMaterial(id: String) {
        updatePendingOverrides { p ->
            p.copy(
                upsertedMaterials = p.upsertedMaterials - id,
                deletedMaterialIds = p.deletedMaterialIds + id
            )
        }
        updatePortalSnapshot { snap ->
            snap.copy(materials = snap.materials.filterNot { it.id == id })
        }
        runMutation(
            successMessage = "Bahan ajar dihapus",
            onCommitSuccess = {
                updatePendingOverrides { p -> p.copy(deletedMaterialIds = p.deletedMaterialIds - id) }
            }
        ) { repository.deleteLearningMaterial(id) }
    }

    fun saveQuizQuestion(question: QuizQuestion) {
        val localId = question.id.ifBlank { "local_quiz_${System.currentTimeMillis()}" }
        val optimistic = question.copy(id = localId, userId = currentUserId)
        updatePendingOverrides { p ->
            p.copy(
                upsertedQuestions = p.upsertedQuestions + (localId to optimistic),
                deletedQuestionIds = p.deletedQuestionIds - localId
            )
        }
        updatePortalSnapshot { snap ->
            val rest = snap.quizQuestions.filterNot { it.id == localId || (question.id.isNotBlank() && it.id == question.id) }
            snap.copy(quizQuestions = rest + optimistic)
        }
        runMutation(
            successMessage = if (question.id.isBlank()) "Soal kuis ditambahkan" else "Soal kuis diperbarui",
            onCommitSuccess = {
                updatePendingOverrides { p -> p.copy(upsertedQuestions = p.upsertedQuestions - localId - question.id) }
            },
            onRollbackLocal = {
                updatePendingOverrides { p -> p.copy(upsertedQuestions = p.upsertedQuestions - localId) }
            }
        ) {
            repository.saveQuizQuestion(question)
        }
    }

    fun deleteQuizQuestion(id: String) {
        updatePendingOverrides { p ->
            p.copy(
                upsertedQuestions = p.upsertedQuestions - id,
                deletedQuestionIds = p.deletedQuestionIds + id
            )
        }
        updatePortalSnapshot { snap ->
            snap.copy(quizQuestions = snap.quizQuestions.filterNot { it.id == id })
        }
        runMutation(
            successMessage = "Soal kuis dihapus",
            onCommitSuccess = {
                updatePendingOverrides { p -> p.copy(deletedQuestionIds = p.deletedQuestionIds - id) }
            }
        ) { repository.deleteQuizQuestion(id) }
    }

    fun saveAppConfig(config: BaristamaAppConfig) {
        if (isMemberPinSession || _activeRole.value != AppRole.ADMIN) {
            _feedbackMessage.value = "Hanya Admin yang dapat mengubah pengaturan aplikasi."
            return
        }
        val clean = config.copy(
            id = "main",
            appName = config.appName.trim().ifBlank { "Baristama" },
            appSubtitle = config.appSubtitle.trim().ifBlank { "Scout Management System" },
            schoolName = config.schoolName.trim().ifBlank { "SDN Kencana Indah 02" },
            gudepNumber = config.gudepNumber.trim().ifBlank { "22.119–22.120" },
            kwarranName = config.kwarranName.trim().ifBlank { "Rancaekek" },
            reguPutraName = config.reguPutraName.trim().ifBlank { "Meong Congkok" },
            reguPutriName = config.reguPutriName.trim().ifBlank { "Bougenville" },
            tagline = config.tagline.trim().ifBlank { "Aktif, Kreatif, Berkarakter." }
        )
        _appConfigLocal.value = clean
        updatePendingOverrides { it.copy(appConfigOverride = clean) }
        updatePortalSnapshot { it.copy(appConfig = clean) }
        if (currentUserId.isNotBlank()) {
            runMutation(
                successMessage = "Perubahan aplikasi disimpan & diterapkan!",
                onCommitSuccess = { updatePendingOverrides { it.copy(appConfigOverride = null) } }
            ) {
                repository.saveAppConfig(clean)
            }
        } else {
            _feedbackMessage.value = "Perubahan aplikasi disimpan!"
        }
    }

    fun updateCategoryTabs(
        domain: String,
        newCategories: List<String>,
        renames: Map<String, String> = emptyMap()
    ) {
        if (isMemberPinSession || _activeRole.value != AppRole.ADMIN) {
            _feedbackMessage.value = "Hanya Admin yang dapat menyunting tab kategori."
            return
        }
        val current = appConfigState.value
        val fallback = when (domain) {
            "LEARNING" -> BaristamaAppConfig.DEFAULT_LEARNING_CATEGORIES
            "QUIZ" -> BaristamaAppConfig.DEFAULT_QUIZ_CATEGORIES
            "AGENDA" -> BaristamaAppConfig.DEFAULT_AGENDA_CATEGORIES
            else -> BaristamaAppConfig.DEFAULT_INVENTORY_CATEGORIES
        }
        val sanitized = BaristamaAppConfig.sanitizeCategoryList(newCategories, fallback)
        val updatedConfig = when (domain) {
            "LEARNING" -> current.copy(learningCategories = sanitized)
            "QUIZ" -> current.copy(quizCategories = sanitized)
            "AGENDA" -> current.copy(agendaCategories = sanitized)
            else -> current.copy(inventoryCategories = sanitized)
        }
        val collectionName = when (domain) {
            "LEARNING" -> "learningMaterials"
            "QUIZ" -> "quizQuestions"
            "AGENDA" -> "agendaEvents"
            else -> "inventoryItems"
        }

        _appConfigLocal.value = updatedConfig
        updatePortalSnapshot { snap ->
            snap.copy(
                appConfig = updatedConfig,
                materials = if (domain == "LEARNING" && renames.isNotEmpty()) {
                    snap.materials.map { m -> renames[m.category]?.let { m.copy(category = it) } ?: m }
                } else snap.materials,
                quizQuestions = if (domain == "QUIZ" && renames.isNotEmpty()) {
                    snap.quizQuestions.map { q -> renames[q.category]?.let { q.copy(category = it) } ?: q }
                } else snap.quizQuestions,
                agendaEvents = if (domain == "AGENDA" && renames.isNotEmpty()) {
                    snap.agendaEvents.map { a -> renames[a.category]?.let { a.copy(category = it) } ?: a }
                } else snap.agendaEvents,
                inventoryItems = if (domain == "INVENTORY" && renames.isNotEmpty()) {
                    snap.inventoryItems.map { i -> renames[i.category]?.let { i.copy(category = it) } ?: i }
                } else snap.inventoryItems
            )
        }

        if (currentUserId.isNotBlank()) {
            runMutation("Tab pengelompokan berhasil diperbarui!") {
                repository.saveAppConfig(updatedConfig).also { res ->
                    if (res.isSuccess && renames.isNotEmpty()) {
                        repository.migrateCategoryNames(collectionName, renames)
                    }
                }
            }
        } else {
            _feedbackMessage.value = "Tab pengelompokan berhasil diperbarui!"
        }
    }

    fun updateQuizQuestionCounts(counts: List<Int>) {
        if (isMemberPinSession || _activeRole.value != AppRole.ADMIN) {
            _feedbackMessage.value = "Hanya Admin yang dapat mengubah tab jumlah soal."
            return
        }
        val cleanLongs = BaristamaAppConfig.sanitizeQuestionCounts(counts.map { it.toLong() }).map { it.toLong() }
        val updatedConfig = appConfigState.value.copy(quizQuestionCounts = cleanLongs)
        _appConfigLocal.value = updatedConfig
        updatePortalSnapshot { it.copy(appConfig = updatedConfig) }
        if (currentUserId.isNotBlank()) {
            runMutation("Tab jumlah soal kuis diperbarui!") {
                repository.saveAppConfig(updatedConfig)
            }
        } else {
            _feedbackMessage.value = "Tab jumlah soal kuis diperbarui!"
        }
    }

    fun resetAppConfigToDefault() = saveAppConfig(BaristamaAppConfig())

    fun cancelApkTransfer() {
        val hadJob = apkTransferJob?.isActive == true || _apkTransferProgress.value != null
        apkTransferJob?.cancel()
        apkTransferJob = null
        _apkTransferProgress.value = null
        _apkTransferLabel.value = null
        if (hadJob) {
            _feedbackMessage.value = "Proses transfer file APK dibatalkan."
        }
    }

    fun uploadAppUpdateApk(context: Context, uri: Uri) {
        if (isMemberPinSession || _activeRole.value != AppRole.ADMIN || currentUserId.isBlank()) {
            _feedbackMessage.value = "Hanya Admin yang dapat mengunggah file APK pembaruan."
            return
        }
        val appCtx = context.applicationContext
        apkTransferJob?.cancel()
        apkTransferJob = viewModelScope.launch {
            val currentJob = coroutineContext[kotlinx.coroutines.Job]
            _apkTransferLabel.value = "Menyiapkan & memeriksa file APK..."
            _apkTransferProgress.value = 0 to 1
            try {
                val inspectResult = ApkUpdateUtils.inspectApkUri(appCtx, uri) { copied, total ->
                    if (total > 0L) {
                        val copyPct = ((copied * 100L) / total).toInt().coerceIn(0, 100)
                        _apkTransferLabel.value = "Membaca file APK... ($copyPct%)"
                    } else {
                        _apkTransferLabel.value = "Membaca file APK (${ApkUpdateUtils.formatFileSize(copied)})..."
                    }
                }
                val info = inspectResult.getOrElse { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "File APK tidak valid."
                    return@launch
                }
                _apkTransferLabel.value = "Menghubungkan & menyiapkan sesi unggah..."
                _apkTransferProgress.value = 0 to 1
                repository.uploadAppUpdateApk(
                    context = appCtx,
                    uri = uri,
                    inspectInfo = info,
                    currentConfig = appConfigState.value,
                    onStageChange = { stageLabel ->
                        _apkTransferLabel.value = stageLabel
                    }
                ) { done, total ->
                    _apkTransferProgress.value = done to total
                }.onSuccess { updated ->
                    _appConfigLocal.value = updated
                    updatePendingOverrides { it.copy(appConfigOverride = null) }
                    updatePortalSnapshot { it.copy(appConfig = updated) }
                    _feedbackMessage.value = "File ${info.fileName} (v${info.versionName}) siap untuk diunduh siswa langsung!"
                }.onFailure { err ->
                    _feedbackMessage.value = if (repository.isQuotaExceededError(err)) {
                        "Unggahan file .apk langsung sedang dibatasi server. Gunakan Link Google Drive (opsional) di bawah agar siswa tetap bisa mengupdate."
                    } else {
                        repository.friendlyErrorMessage(err, "Gagal mengunggah APK ke cloud.")
                    }
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                _feedbackMessage.value = e.localizedMessage ?: "Koneksi internet timeout saat mengunggah APK."
            } catch (_: CancellationException) {
                _feedbackMessage.value = "Unggah file APK dibatalkan."
            } finally {
                if (apkTransferJob == null || apkTransferJob === currentJob) {
                    _apkTransferProgress.value = null
                    _apkTransferLabel.value = null
                    apkTransferJob = null
                }
            }
        }
    }

    fun clearUploadedUpdateApk() {
        if (isMemberPinSession || _activeRole.value != AppRole.ADMIN || currentUserId.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.clearUploadedUpdateApk(appConfigState.value)
                    .onSuccess { updated ->
                        _appConfigLocal.value = updated
                        updatePortalSnapshot { it.copy(appConfig = updated) }
                        _feedbackMessage.value = "File APK pembaruan langsung dihapus."
                    }
                    .onFailure { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Gagal menghapus file APK."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun downloadAndPrepareUpdateApk(
        context: Context,
        config: BaristamaAppConfig = appConfigState.value,
        onReadyToInstall: (File) -> Unit
    ) {
        if (currentUserId.isBlank() || !config.hasDirectApk) {
            _feedbackMessage.value = "File APK langsung belum tersedia."
            return
        }
        val appCtx = context.applicationContext
        apkTransferJob?.cancel()
        apkTransferJob = viewModelScope.launch {
            _apkTransferLabel.value = "Mengunduh ${config.appApkFileName.ifBlank { "Baristama.apk" }}..."
            _apkTransferProgress.value = 0 to config.appApkChunkCount.toInt().coerceAtLeast(1)
            try {
                repository.downloadAppUpdateApk(
                    context = appCtx,
                    hostUserId = currentUserId,
                    config = config
                ) { done, total ->
                    _apkTransferProgress.value = done to total
                }.onSuccess { apkFile ->
                    onReadyToInstall(apkFile)
                }.onFailure { err ->
                    _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal mengunduh file APK pembaruan.")
                }
            } catch (_: CancellationException) {
                _feedbackMessage.value = "Unduhan pembaruan dibatalkan."
            } finally {
                _apkTransferProgress.value = null
                _apkTransferLabel.value = null
                apkTransferJob = null
            }
        }
    }

    fun saveQuizAttempt(attempt: QuizAttempt) {
        if (currentUserId.isBlank()) {
            val localAttempt = attempt.copy(id = "local_${System.currentTimeMillis()}")
            updatePortalSnapshot { it.copy(quizAttempts = it.quizAttempts + localAttempt) }
            _feedbackMessage.value = "Skor kuis tersimpan!"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.saveQuizAttempt(attempt, hostUidOverride = currentUserId)
                    .onSuccess {
                        _feedbackMessage.value = "Skor kuis tersimpan ke papan peringkat!"
                    }
                    .onFailure {
                        val localAttempt = attempt.copy(id = "local_${System.currentTimeMillis()}")
                        updatePortalSnapshot { it.copy(quizAttempts = it.quizAttempts + localAttempt) }
                        _feedbackMessage.value = "Skor kuis tersimpan di perangkat."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteQuizAttempt(id: String) {
        updatePortalSnapshot { snap ->
            snap.copy(quizAttempts = snap.quizAttempts.filterNot { it.id == id })
        }
        runMutation("Riwayat peringkat kuis dihapus") { repository.deleteQuizAttempt(id) }
    }

    fun deleteQuizAttempts(ids: List<String>) {
        val idSet = ids.toSet()
        updatePortalSnapshot { snap ->
            snap.copy(quizAttempts = snap.quizAttempts.filterNot { it.id in idSet })
        }
        runMutation("Riwayat peringkat kuis dihapus") { repository.deleteQuizAttempts(ids) }
    }

    fun saveAgendaEvent(event: AgendaEvent) {
        val localId = event.id.ifBlank { "local_agenda_${System.currentTimeMillis()}" }
        val optimistic = event.copy(id = localId, userId = currentUserId)
        updatePendingOverrides { p ->
            p.copy(
                upsertedAgenda = p.upsertedAgenda + (localId to optimistic),
                deletedAgendaIds = p.deletedAgendaIds - localId
            )
        }
        updatePortalSnapshot { snap ->
            val rest = snap.agendaEvents.filterNot { it.id == localId || (event.id.isNotBlank() && it.id == event.id) }
            snap.copy(agendaEvents = rest + optimistic)
        }
        runMutation(
            successMessage = "Agenda kegiatan disimpan",
            onCommitSuccess = { updatePendingOverrides { it.copy(upsertedAgenda = it.upsertedAgenda - localId) } },
            onRollbackLocal = { updatePendingOverrides { it.copy(upsertedAgenda = it.upsertedAgenda - localId) } }
        ) { repository.saveAgendaEvent(event) }
    }

    fun deleteAgendaEvent(id: String) {
        updatePendingOverrides { p ->
            p.copy(upsertedAgenda = p.upsertedAgenda - id, deletedAgendaIds = p.deletedAgendaIds + id)
        }
        updatePortalSnapshot { snap -> snap.copy(agendaEvents = snap.agendaEvents.filterNot { it.id == id }) }
        runMutation(
            successMessage = "Agenda dihapus",
            onCommitSuccess = { updatePendingOverrides { it.copy(deletedAgendaIds = it.deletedAgendaIds - id) } }
        ) { repository.deleteAgendaEvent(id) }
    }

    fun saveAssessment(assessment: MemberAssessment) {
        val localId = assessment.id.ifBlank { "local_assess_${System.currentTimeMillis()}" }
        val optimistic = assessment.copy(id = localId, userId = currentUserId)
        updatePendingOverrides { p ->
            p.copy(upsertedAssessments = p.upsertedAssessments + (localId to optimistic), deletedAssessmentIds = p.deletedAssessmentIds - localId)
        }
        updatePortalSnapshot { snap ->
            val rest = snap.assessments.filterNot { it.id == localId }
            snap.copy(assessments = rest + optimistic)
        }
        runMutation(
            successMessage = "Penilaian anggota tersimpan",
            onCommitSuccess = { updatePendingOverrides { it.copy(upsertedAssessments = it.upsertedAssessments - localId) } },
            onRollbackLocal = { updatePendingOverrides { it.copy(upsertedAssessments = it.upsertedAssessments - localId) } }
        ) { repository.saveAssessment(assessment) }
    }

    fun deleteAssessment(id: String) {
        updatePendingOverrides { p ->
            p.copy(upsertedAssessments = p.upsertedAssessments - id, deletedAssessmentIds = p.deletedAssessmentIds + id)
        }
        updatePortalSnapshot { snap -> snap.copy(assessments = snap.assessments.filterNot { it.id == id }) }
        runMutation(
            successMessage = "Penilaian dihapus",
            onCommitSuccess = { updatePendingOverrides { it.copy(deletedAssessmentIds = it.deletedAssessmentIds - id) } }
        ) { repository.deleteAssessment(id) }
    }

    // SKU & SKK (Firestore-synced shared table & PDF learning materials — no per-student statuses)
    fun saveSkuSkkItemWithPdf(
        item: SkuSkkItem,
        pdfBytes: ByteArray? = null,
        removeExistingPdf: Boolean = false,
        onComplete: (Boolean) -> Unit = {}
    ) {
        if (isMemberPinSession || (_activeRole.value != AppRole.ADMIN && _activeRole.value != AppRole.PEMBINA)) {
            _feedbackMessage.value = "Hanya Admin/Pembina yang dapat mengubah tabel SKU & SKK."
            onComplete(false)
            return
        }
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Perubahan hanya dapat disimpan oleh Admin/Pembina yang terhubung ke akun Google."
            onComplete(false)
            return
        }
        val cleanTitle = item.pointTitle.trim().take(500)
        if (cleanTitle.isBlank()) {
            _feedbackMessage.value = "Isi poin SKU/SKK tidak boleh kosong."
            onComplete(false)
            return
        }
        val cleanCat = SkuSkkItem.normalizeCategory(item.category)
        val sanitizedExistingId = item.id.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        val resolvedId = sanitizedExistingId.ifBlank {
            val prefix = when (cleanCat) {
                "SKK" -> "skk"
                "SKU Rakit" -> "sku_rakit"
                else -> "sku_ramu"
            }
            "${prefix}_${System.currentTimeMillis()}"
        }
        val previousSnapshotItems = _cachedSnapshot.value.skuSkkItems
        viewModelScope.launch {
            _isBusy.value = true
            var succeeded = false
            try {
                val effectivePdfBytes = pdfBytes ?: if (
                    !removeExistingPdf &&
                    item.pdfFileName.isNotBlank() &&
                    item.pdfData.isBlank() &&
                    item.pdfChunkCount == 0L
                ) {
                    withContext(Dispatchers.IO) {
                        portalCache.readSkuPdfBytes(item.localPdfPath)
                            ?: repository.readCachedSkuPdfLocally(item.copy(id = resolvedId))
                    }
                } else {
                    null
                }
                val optimistic = withContext(Dispatchers.IO) {
                    var pdfPath = item.localPdfPath
                    var pdfName = item.pdfFileName.trim().take(200)
                    var pageCount = item.pdfPageCount.coerceIn(0L, 5000L)
                    var pdfDataStr = item.pdfData
                    var pdfChunkCnt = item.pdfChunkCount
                    if (effectivePdfBytes != null) {
                        pdfPath = portalCache.saveSkuPdfBytes(resolvedId, effectivePdfBytes)
                        val tempForCache = item.copy(
                            id = resolvedId,
                            pdfFileName = pdfName,
                            pdfPageCount = pageCount
                        )
                        repository.cacheSkuPdfLocally(tempForCache, effectivePdfBytes)
                        pdfDataStr = ""
                        pdfChunkCnt = 1L
                    } else if (removeExistingPdf) {
                        portalCache.deleteSkuPdf(item.localPdfPath)
                        repository.deleteCachedSkuPdfLocally(item.copy(id = resolvedId))
                        pdfPath = ""
                        pdfName = ""
                        pageCount = 0L
                        pdfDataStr = ""
                        pdfChunkCnt = 0L
                    }
                    item.copy(
                        id = resolvedId,
                        userId = currentUserId,
                        orderNo = item.orderNo.coerceIn(1L, 500L),
                        pointTitle = cleanTitle,
                        category = cleanCat,
                        materialNote = item.materialNote.trim().take(500),
                        pdfFileName = pdfName,
                        pdfPageCount = pageCount,
                        pdfData = pdfDataStr,
                        pdfChunkCount = pdfChunkCnt,
                        localPdfPath = pdfPath
                    )
                }

                updatePendingOverrides { p ->
                    p.copy(
                        upsertedSkuItems = p.upsertedSkuItems + (resolvedId to optimistic),
                        deletedSkuItemIds = p.deletedSkuItemIds - resolvedId
                    )
                }
                updatePortalSnapshot { snap ->
                    val updated = snap.skuSkkItems.filterNot { it.id == resolvedId || it.id.isBlank() } + optimistic
                    snap.copy(skuSkkItems = updated.sortedBy { it.orderNo })
                }

                val itemForServer = item.copy(
                    id = resolvedId,
                    userId = currentUserId,
                    orderNo = item.orderNo.coerceIn(1L, 500L),
                    pointTitle = cleanTitle,
                    category = cleanCat,
                    materialNote = item.materialNote.trim().take(500),
                    pdfFileName = optimistic.pdfFileName,
                    pdfPageCount = optimistic.pdfPageCount,
                    pdfData = if (removeExistingPdf) "" else item.pdfData,
                    pdfChunkCount = if (removeExistingPdf) 0L else item.pdfChunkCount,
                    localPdfPath = optimistic.localPdfPath
                )

                repository.saveSkuSkkItemWithPdf(
                    item = itemForServer,
                    pdfBytes = effectivePdfBytes,
                    removeExistingPdf = removeExistingPdf
                ).onSuccess { savedItem ->
                    succeeded = true
                    updatePendingOverrides { p ->
                        p.copy(upsertedSkuItems = p.upsertedSkuItems - resolvedId - savedItem.id)
                    }
                    updatePortalSnapshot { snap ->
                        val updated = snap.skuSkkItems.filterNot {
                            it.id == resolvedId || it.id == savedItem.id || it.id.isBlank()
                        } + savedItem
                        snap.copy(skuSkkItems = updated.sortedBy { it.orderNo })
                    }
                    _feedbackMessage.value = if (pdfBytes != null) {
                        "Poin ${savedItem.category} No. ${savedItem.orderNo} & PDF tersimpan!"
                    } else if (item.id.isBlank()) {
                        "Poin ${savedItem.category} No. ${savedItem.orderNo} ditambahkan!"
                    } else {
                        "Poin ${savedItem.category} No. ${savedItem.orderNo} diperbarui!"
                    }
                }.onFailure { err ->
                    if (isLocalFallbackEligible(err) && pdfBytes == null) {
                        succeeded = true
                        _feedbackMessage.value = if (item.id.isBlank()) {
                            "Poin ${optimistic.category} No. ${optimistic.orderNo} tersimpan (menunggu sinkron)."
                        } else {
                            "Poin ${optimistic.category} No. ${optimistic.orderNo} diperbarui."
                        }
                    } else {
                        updatePendingOverrides { p ->
                            p.copy(upsertedSkuItems = p.upsertedSkuItems - resolvedId)
                        }
                        updatePortalSnapshot { snap ->
                            snap.copy(skuSkkItems = previousSnapshotItems)
                        }
                        _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal menyimpan poin SKU & SKK ke server.")
                    }
                }
            } finally {
                _isBusy.value = false
                onComplete(succeeded)
            }
        }
    }

    suspend fun loadSkuPdfBytes(item: SkuSkkItem): Result<ByteArray> {
        val repoRes = repository.loadSkuPdfBytes(currentUserId, item)
        if (repoRes.isSuccess) return repoRes
        val localFallback = withContext(Dispatchers.IO) { portalCache.readSkuPdfBytes(item.localPdfPath) }
        if (localFallback != null && localFallback.isNotEmpty()) {
            return Result.success(localFallback)
        }
        return repoRes
    }

    fun deleteSkuSkkItem(itemId: String) {
        if (isMemberPinSession || currentUserId.isBlank()) return
        val currentList = (skuSkkItemsState.value as? UiState.Success)?.data
            ?: _cachedSnapshot.value.skuSkkItems
        val existing = currentList.firstOrNull { it.id == itemId }
        if (existing != null) {
            viewModelScope.launch(Dispatchers.IO) {
                portalCache.deleteSkuPdf(existing.localPdfPath)
                repository.deleteCachedSkuPdfLocally(existing)
            }
        }
        updatePendingOverrides { p ->
            p.copy(
                upsertedSkuItems = p.upsertedSkuItems - itemId,
                deletedSkuItemIds = p.deletedSkuItemIds + itemId
            )
        }
        updatePortalSnapshot { snap ->
            snap.copy(skuSkkItems = snap.skuSkkItems.filterNot { it.id == itemId })
        }
        runMutation(
            successMessage = "Baris poin SKU & SKK dihapus",
            onCommitSuccess = {
                updatePendingOverrides { p -> p.copy(deletedSkuItemIds = p.deletedSkuItemIds - itemId) }
            }
        ) {
            repository.deleteSkuSkkItem(itemId)
        }
    }

    fun adjustSkuSkkRowCount(targetCount: Int, category: String = "SKU Ramu") {
        if (isMemberPinSession || currentUserId.isBlank()) return
        val safeTarget = targetCount.coerceIn(0, 100)
        val cleanCat = SkuSkkItem.normalizeCategory(category)
        val allCurrent = (skuSkkItemsState.value as? UiState.Success)?.data
            ?: _cachedSnapshot.value.skuSkkItems
        val matchesTarget: (SkuSkkItem) -> Boolean = { item ->
            SkuSkkItem.normalizeCategory(item.category) == cleanCat
        }
        val otherItems = allCurrent.filterNot(matchesTarget)
        val currentSorted = allCurrent
            .filter(matchesTarget)
            .map { if (it.category != cleanCat) it.copy(category = cleanCat) else it }
            .sortedBy { it.orderNo }
        val resultForCategory = currentSorted.toMutableList()
        val idPrefix = when (cleanCat) {
            "SKK" -> "skk"
            "SKU Rakit" -> "sku_rakit"
            else -> "sku_ramu"
        }
        val addedItems = mutableListOf<SkuSkkItem>()
        val removedItems = mutableListOf<SkuSkkItem>()
        if (safeTarget > currentSorted.size) {
            val startNo = (currentSorted.maxOfOrNull { it.orderNo } ?: 0L).coerceAtLeast(currentSorted.size.toLong())
            val toAdd = safeTarget - currentSorted.size
            val baseTs = System.currentTimeMillis()
            for (offset in 1..toAdd) {
                val nextNo = (startNo + offset).coerceIn(1L, 500L)
                val newItem = SkuSkkItem(
                    id = "${idPrefix}_${baseTs}_$offset",
                    userId = currentUserId,
                    orderNo = nextNo,
                    pointTitle = "Poin $cleanCat No. $nextNo (ketuk untuk sunting)",
                    category = cleanCat
                )
                addedItems += newItem
                resultForCategory += newItem
            }
        } else if (safeTarget < currentSorted.size) {
            removedItems += currentSorted.drop(safeTarget)
            viewModelScope.launch(Dispatchers.IO) {
                removedItems.forEach { item ->
                    portalCache.deleteSkuPdf(item.localPdfPath)
                    repository.deleteCachedSkuPdfLocally(item)
                }
            }
            resultForCategory.subList(safeTarget, resultForCategory.size).clear()
        }
        if (addedItems.isEmpty() && removedItems.isEmpty()) {
            _feedbackMessage.value = "Jumlah baris $cleanCat sudah ${resultForCategory.size} nomor."
            return
        }
        updatePendingOverrides { p ->
            p.copy(
                upsertedSkuItems = (p.upsertedSkuItems - removedItems.map { it.id }.toSet()) + addedItems.associateBy { it.id },
                deletedSkuItemIds = (p.deletedSkuItemIds - addedItems.map { it.id }.toSet()) + removedItems.map { it.id }
            )
        }
        updatePortalSnapshot { snap ->
            snap.copy(skuSkkItems = (otherItems + resultForCategory).sortedWith(compareBy<SkuSkkItem> { it.category }.thenBy { it.orderNo }))
        }
        runMutation(
            successMessage = "Jumlah baris $cleanCat disetel menjadi ${resultForCategory.size} nomor!",
            onCommitSuccess = {
                updatePendingOverrides { p ->
                    p.copy(
                        upsertedSkuItems = p.upsertedSkuItems - addedItems.map { it.id }.toSet(),
                        deletedSkuItemIds = p.deletedSkuItemIds - removedItems.map { it.id }.toSet()
                    )
                }
            }
        ) {
            repository.adjustSkuSkkRowCount(
                targetCount = safeTarget,
                category = cleanCat,
                currentItems = currentSorted,
                precomputedAddItems = addedItems
            )
        }
    }

    fun seedDefaultSkuSkkRows(category: String = "") {
        if (isMemberPinSession || currentUserId.isBlank()) return
        val cleanCat = if (category.isBlank()) "" else SkuSkkItem.normalizeCategory(category)
        val currentItems = (skuSkkItemsState.value as? UiState.Success)?.data
            ?: _cachedSnapshot.value.skuSkkItems
        val baseTs = System.currentTimeMillis()
        val ramuDefaults = listOf(
            SkuSkkItem(id = "sku_ramu_seed_${baseTs}_1", userId = currentUserId, orderNo = 1, category = "SKU Ramu", pointTitle = "Taat menjalankan ibadah sesuai agama dan kepercayaannya", materialNote = "Materi doa harian & sikap toleransi"),
            SkuSkkItem(id = "sku_ramu_seed_${baseTs}_2", userId = currentUserId, orderNo = 2, category = "SKU Ramu", pointTitle = "Mengetahui serta mempraktikkan Tri Satya dan Dasa Darma", materialNote = "Hafalan dan pengamalan kode kehormatan"),
            SkuSkkItem(id = "sku_ramu_seed_${baseTs}_3", userId = currentUserId, orderNo = 3, category = "SKU Ramu", pointTitle = "Mampu melaksanakan baris-berbaris (PBB) dasar dengan benar", materialNote = "Aba-aba hadap, balik, dan jalan di tempat"),
            SkuSkkItem(id = "sku_ramu_seed_${baseTs}_4", userId = currentUserId, orderNo = 4, category = "SKU Ramu", pointTitle = "Mampu membuat simpul mati, hidup, anyam, pangkal, dan jangkar", materialNote = "Panduan tali-temali & pionering dasar"),
            SkuSkkItem(id = "sku_ramu_seed_${baseTs}_5", userId = currentUserId, orderNo = 5, category = "SKU Ramu", pointTitle = "Memahami arti lambang Gerakan Pramuka dan sejarah kepanduan", materialNote = "Filosofi Tunas Kelapa & Bapak Pandu")
        )
        val rakitDefaults = listOf(
            SkuSkkItem(id = "sku_rakit_seed_${baseTs}_1", userId = currentUserId, orderNo = 1, category = "SKU Rakit", pointTitle = "Mengikuti kegiatan keagamaan dan menjaga kerukunan antarumat", materialNote = "Praktik ibadah & toleransi bermasyarakat"),
            SkuSkkItem(id = "sku_rakit_seed_${baseTs}_2", userId = currentUserId, orderNo = 2, category = "SKU Rakit", pointTitle = "Mampu menjelaskan sejarah bendera Merah Putih dan lagu Indonesia Raya", materialNote = "Wawasan kebangsaan & tata upacara"),
            SkuSkkItem(id = "sku_rakit_seed_${baseTs}_3", userId = currentUserId, orderNo = 3, category = "SKU Rakit", pointTitle = "Mampu mengirim dan menerima isyarat Semaphore serta Morse dasar", materialNote = "Panduan sandi Semaphore & Morse"),
            SkuSkkItem(id = "sku_rakit_seed_${baseTs}_4", userId = currentUserId, orderNo = 4, category = "SKU Rakit", pointTitle = "Mampu membuat ikatan palang, silang, dan canggah untuk pionering", materialNote = "Teknik ikatan & konstruksi tongkat"),
            SkuSkkItem(id = "sku_rakit_seed_${baseTs}_5", userId = currentUserId, orderNo = 5, category = "SKU Rakit", pointTitle = "Mengetahui kompas, arah mata angin, serta penggunaan peta pita", materialNote = "Navigasi darat & penjelajahan regu")
        )
        val skkDefaults = listOf(
            SkuSkkItem(id = "skk_seed_${baseTs}_1", userId = currentUserId, orderNo = 1, category = "SKK", pointTitle = "SKK Pertolongan Pertama Pada Kecelakaan (P3K) tingkat Purwa", materialNote = "Penanganan luka ringan & pembalutan"),
            SkuSkkItem(id = "skk_seed_${baseTs}_2", userId = currentUserId, orderNo = 2, category = "SKK", pointTitle = "SKK Pengatur Rumah / Kerapian & Kemandirian Pribadi", materialNote = "Kebersihan lingkungan & tata ruang"),
            SkuSkkItem(id = "skk_seed_${baseTs}_3", userId = currentUserId, orderNo = 3, category = "SKK", pointTitle = "SKK Juru Kebun & Pelestarian Lingkungan Hidup", materialNote = "Menanam & merawat tanaman sekolah")
        )
        val toInsert = when (cleanCat) {
            "SKU Ramu" -> if (currentItems.any { SkuSkkItem.normalizeCategory(it.category) == "SKU Ramu" }) emptyList() else ramuDefaults
            "SKU Rakit" -> if (currentItems.any { SkuSkkItem.normalizeCategory(it.category) == "SKU Rakit" }) emptyList() else rakitDefaults
            "SKK" -> if (currentItems.any { SkuSkkItem.normalizeCategory(it.category) == "SKK" }) emptyList() else skkDefaults
            else -> if (currentItems.isEmpty()) ramuDefaults + rakitDefaults + skkDefaults else emptyList()
        }
        if (toInsert.isEmpty()) {
            _feedbackMessage.value = "Tabel sudah memiliki daftar poin."
            return
        }
        val insertIds = toInsert.map { it.id }.toSet()
        updatePendingOverrides { p ->
            p.copy(
                upsertedSkuItems = p.upsertedSkuItems + toInsert.associateBy { it.id },
                deletedSkuItemIds = p.deletedSkuItemIds - insertIds
            )
        }
        updatePortalSnapshot { snap ->
            snap.copy(skuSkkItems = currentItems + toInsert)
        }
        runMutation(
            successMessage = "${toInsert.size} contoh poin ${cleanCat.ifBlank { "SKU & SKK" }} berhasil dibuat!",
            onCommitSuccess = {
                updatePendingOverrides { p -> p.copy(upsertedSkuItems = p.upsertedSkuItems - insertIds) }
            }
        ) {
            repository.seedDefaultSkuSkkRows(toInsert)
        }
    }

    fun saveAchievement(achievement: Achievement) {
        val localId = achievement.id.ifBlank { "local_ach_${System.currentTimeMillis()}" }
        val optimistic = achievement.copy(id = localId, userId = currentUserId)
        updatePendingOverrides { p ->
            p.copy(upsertedAchievements = p.upsertedAchievements + (localId to optimistic), deletedAchievementIds = p.deletedAchievementIds - localId)
        }
        updatePortalSnapshot { snap ->
            val rest = snap.achievements.filterNot { it.id == localId || (achievement.id.isNotBlank() && it.id == achievement.id) }
            snap.copy(achievements = rest + optimistic)
        }
        runMutation(
            successMessage = "Prestasi berhasil disimpan",
            onCommitSuccess = { updatePendingOverrides { it.copy(upsertedAchievements = it.upsertedAchievements - localId) } },
            onRollbackLocal = { updatePendingOverrides { it.copy(upsertedAchievements = it.upsertedAchievements - localId) } }
        ) { repository.saveAchievement(achievement) }
    }

    fun deleteAchievement(id: String) {
        updatePendingOverrides { p ->
            p.copy(upsertedAchievements = p.upsertedAchievements - id, deletedAchievementIds = p.deletedAchievementIds + id)
        }
        updatePortalSnapshot { snap -> snap.copy(achievements = snap.achievements.filterNot { it.id == id }) }
        runMutation(
            successMessage = "Prestasi dihapus",
            onCommitSuccess = { updatePendingOverrides { it.copy(deletedAchievementIds = it.deletedAchievementIds - id) } }
        ) { repository.deleteAchievement(id) }
    }

    fun saveInventoryItem(item: InventoryItem) {
        val localId = item.id.ifBlank { "local_inv_${System.currentTimeMillis()}" }
        val optimistic = item.copy(id = localId, userId = currentUserId)
        updatePendingOverrides { p ->
            p.copy(upsertedInventory = p.upsertedInventory + (localId to optimistic), deletedInventoryIds = p.deletedInventoryIds - localId)
        }
        updatePortalSnapshot { snap ->
            val rest = snap.inventoryItems.filterNot { it.id == localId || (item.id.isNotBlank() && it.id == item.id) }
            snap.copy(inventoryItems = rest + optimistic)
        }
        runMutation(
            successMessage = "Data inventaris disimpan",
            onCommitSuccess = { updatePendingOverrides { it.copy(upsertedInventory = it.upsertedInventory - localId) } },
            onRollbackLocal = { updatePendingOverrides { it.copy(upsertedInventory = it.upsertedInventory - localId) } }
        ) { repository.saveInventoryItem(item) }
    }

    fun deleteInventoryItem(id: String) {
        updatePendingOverrides { p ->
            p.copy(upsertedInventory = p.upsertedInventory - id, deletedInventoryIds = p.deletedInventoryIds + id)
        }
        updatePortalSnapshot { snap -> snap.copy(inventoryItems = snap.inventoryItems.filterNot { it.id == id }) }
        runMutation(
            successMessage = "Barang inventaris dihapus",
            onCommitSuccess = { updatePendingOverrides { it.copy(deletedInventoryIds = it.deletedInventoryIds - id) } }
        ) { repository.deleteInventoryItem(id) }
    }

    fun recordInventoryTransaction(
        item: InventoryItem,
        txType: String,
        qty: Long,
        note: String,
        date: String
    ) = runMutation("Transaksi $txType dicatat") {
        repository.recordInventoryTransaction(item, txType, qty, note, date)
    }

    fun saveGalleryPhoto(photo: GalleryPhoto) {
        val localId = photo.id.ifBlank { "local_gal_${System.currentTimeMillis()}" }
        val optimistic = photo.copy(id = localId, userId = currentUserId)
        updatePendingOverrides { p ->
            p.copy(upsertedGallery = p.upsertedGallery + (localId to optimistic), deletedGalleryIds = p.deletedGalleryIds - localId)
        }
        updatePortalSnapshot { snap ->
            val rest = snap.galleryPhotos.filterNot { it.id == localId || (photo.id.isNotBlank() && it.id == photo.id) }
            snap.copy(galleryPhotos = rest + optimistic)
        }
        runMutation(
            successMessage = "Foto dokumentasi disimpan",
            onCommitSuccess = { updatePendingOverrides { it.copy(upsertedGallery = it.upsertedGallery - localId) } },
            onRollbackLocal = { updatePendingOverrides { it.copy(upsertedGallery = it.upsertedGallery - localId) } }
        ) { repository.saveGalleryPhoto(photo) }
    }

    fun deleteGalleryPhoto(id: String) {
        updatePendingOverrides { p ->
            p.copy(upsertedGallery = p.upsertedGallery - id, deletedGalleryIds = p.deletedGalleryIds + id)
        }
        updatePortalSnapshot { snap -> snap.copy(galleryPhotos = snap.galleryPhotos.filterNot { it.id == id }) }
        runMutation(
            successMessage = "Foto dihapus dari galeri",
            onCommitSuccess = { updatePendingOverrides { it.copy(deletedGalleryIds = it.deletedGalleryIds - id) } }
        ) { repository.deleteGalleryPhoto(id) }
    }

    fun saveAnnouncement(announcement: Announcement) {
        val localId = announcement.id.ifBlank { "local_ann_${System.currentTimeMillis()}" }
        val optimistic = announcement.copy(id = localId, userId = currentUserId)
        updatePendingOverrides { p ->
            p.copy(upsertedAnnouncements = p.upsertedAnnouncements + (localId to optimistic), deletedAnnouncementIds = p.deletedAnnouncementIds - localId)
        }
        updatePortalSnapshot { snap ->
            val rest = snap.announcements.filterNot { it.id == localId || (announcement.id.isNotBlank() && it.id == announcement.id) }
            snap.copy(announcements = rest + optimistic)
        }
        runMutation(
            successMessage = "Pengumuman diterbitkan",
            onCommitSuccess = { updatePendingOverrides { it.copy(upsertedAnnouncements = it.upsertedAnnouncements - localId) } },
            onRollbackLocal = { updatePendingOverrides { it.copy(upsertedAnnouncements = it.upsertedAnnouncements - localId) } }
        ) { repository.saveAnnouncement(announcement) }
    }

    fun deleteAnnouncement(id: String) {
        updatePendingOverrides { p ->
            p.copy(upsertedAnnouncements = p.upsertedAnnouncements - id, deletedAnnouncementIds = p.deletedAnnouncementIds + id)
        }
        updatePortalSnapshot { snap -> snap.copy(announcements = snap.announcements.filterNot { it.id == id }) }
        runMutation(
            successMessage = "Pengumuman dihapus",
            onCommitSuccess = { updatePendingOverrides { it.copy(deletedAnnouncementIds = it.deletedAnnouncementIds - id) } }
        ) { repository.deleteAnnouncement(id) }
    }

    fun clearAllOperationalData() = runMutation("Seluruh data operasional dibersihkan (kurikulum tetap aman)") {
        repository.resetAndReseedDemoData(currentUserId, userDisplayName, userEmail)
    }

    fun exportPortalShareJson(): String = portalCache.exportPortalShareJson()

    fun restoreFromBackupJson(jsonText: String) {
        if (currentUserId.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.restoreMembersFromBackupJson(jsonText)
                    .onSuccess { count -> _feedbackMessage.value = "Berhasil memulihkan $count data anggota dari cadangan" }
                    .onFailure { err -> _feedbackMessage.value = "Gagal memulihkan cadangan: ${err.localizedMessage}" }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun buildBackupJson(
        members: List<ScoutMember>,
        agendaEvents: List<AgendaEvent>,
        achievements: List<Achievement>,
        inventoryItems: List<InventoryItem>,
        announcements: List<Announcement>
    ): String = repository.buildBackupJson(members, agendaEvents, achievements, inventoryItems, announcements)

    companion object {
        fun computeMemberStats(
            members: List<ScoutMember>,
            sessions: List<AttendanceSession>,
            records: List<AttendanceRecord>
        ): List<MemberAttendanceStat> {
            val validSessionIds = sessions.map { it.id }.toSet()
            val totalMeetings = sessions.size
            return members.map { member ->
                val memberRecs = records.filter {
                    it.memberId == member.id && (validSessionIds.isEmpty() || it.sessionId in validSessionIds)
                }
                val hadir = memberRecs.count { it.attendanceStatus == AttendanceStatus.HADIR }
                val izin = memberRecs.count { it.attendanceStatus == AttendanceStatus.IZIN }
                val sakit = memberRecs.count { it.attendanceStatus == AttendanceStatus.SAKIT }
                val alpa = memberRecs.count { it.attendanceStatus == AttendanceStatus.ALPA }
                val denom = totalMeetings.coerceAtLeast(memberRecs.size)
                val pct = if (denom == 0) 0.0 else (hadir.toDouble() / denom.toDouble()) * 100.0
                MemberAttendanceStat(
                    member = member,
                    hadir = hadir,
                    izin = izin,
                    sakit = sakit,
                    alpa = alpa,
                    totalMeetings = denom,
                    percentage = pct
                )
            }
        }
    }
}
