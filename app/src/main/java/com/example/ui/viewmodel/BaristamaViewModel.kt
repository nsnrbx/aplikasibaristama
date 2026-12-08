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
    private var heartbeatJob: Job? = null
    private var lastPresenceSentAtMs = 0L
    private var lastPresenceOnlineState: Boolean? = null
    private var startupMaintenanceDone = false

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _apkTransferProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val apkTransferProgress: StateFlow<Pair<Int, Int>?> = _apkTransferProgress.asStateFlow()

    private val _apkTransferLabel = MutableStateFlow<String?>(null)
    val apkTransferLabel: StateFlow<String?> = _apkTransferLabel.asStateFlow()

    private var apkTransferJob: Job? = null

    private val pendingLocalMembers = MutableStateFlow<Map<String, ScoutMember>>(emptyMap())
    private val pendingLocalStaffAccounts = MutableStateFlow<Map<String, StaffAccount>>(emptyMap())

    private val cacheLock = Any()
    private val _cachedSnapshot = MutableStateFlow(portalCache.load())
    private val _cacheDirtyCounter = MutableStateFlow(0L)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _cacheDirtyCounter.collectLatest { count ->
                if (count <= 0L) return@collectLatest
                delay(450L)
                val latest = synchronized(cacheLock) { _cachedSnapshot.value }
                portalCache.save(latest)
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
        pendingLocalStaffAccounts
    ) { state, pending ->
        if (pending.isEmpty() || state !is UiState.Success) state
        else {
            val base = state.data.filterNot { acc ->
                acc.id in pending || pending.values.any { p ->
                    p.linkedMemberId.isNotBlank() && p.linkedMemberId == acc.linkedMemberId
                }
            }
            UiState.Success(base + pending.values)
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
        pendingLocalMembers
    ) { state, pending ->
        if (pending.isEmpty() || state !is UiState.Success) state
        else {
            val base = state.data.filterNot { it.id in pending }
            UiState.Success(base + pending.values)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = rawMembersState.value
    )
    val sessionsState = repository.observeAttendanceSessions(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "sesi absensi",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.sessions },
        onSync = { snap, list -> snap.copy(sessions = list) }
    )
    val recordsState = repository.observeAttendanceRecords(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "catatan absensi",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.records },
        onSync = { snap, list -> snap.copy(records = list) }
    )
    val materialsState = repository.observeLearningMaterials(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "bahan ajar",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.materials },
        onSync = { snap, list -> snap.copy(materials = list) }
    )
    val quizQuestionsState = repository.observeQuizQuestions(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "soal kuis",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.quizQuestions },
        onSync = { snap, list -> snap.copy(quizQuestions = list) }
    )
    val quizAttemptsState = repository.observeQuizAttempts(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "riwayat kuis",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.quizAttempts },
        onSync = { snap, list -> snap.copy(quizAttempts = list) }
    )
    val agendaState = repository.observeAgendaEvents(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "agenda",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.agendaEvents },
        onSync = { snap, list -> snap.copy(agendaEvents = list) }
    )
    val assessmentsState = repository.observeAssessments(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "penilaian",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.assessments },
        onSync = { snap, list -> snap.copy(assessments = list) }
    )
    val skuSkkItemsState = repository.observeSkuSkkItems(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "daftar poin SKU & SKK",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.skuSkkItems },
        onSync = { snap, list -> snap.copy(skuSkkItems = list) }
    )
    val skuSkkStatusesState = repository.observeSkuSkkStatuses(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "status kelulusan SKU & SKK",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.skuSkkStatuses },
        onSync = { snap, list -> snap.copy(skuSkkStatuses = list) }
    )
    val achievementsState = repository.observeAchievements(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "prestasi",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.achievements },
        onSync = { snap, list -> snap.copy(achievements = list) }
    )
    val inventoryState = repository.observeInventoryItems(currentUserId).toSafeStateFlow(
        tag = "inventaris",
        allowOnlineRead = currentUserId.isNotBlank() && !isMemberPinSession,
        cacheSelector = { it.inventoryItems },
        onSync = { snap, list -> snap.copy(inventoryItems = list) }
    )
    val transactionsState = repository.observeInventoryTransactions(currentUserId).toSafeStateFlow(
        tag = "transaksi inventaris",
        allowOnlineRead = currentUserId.isNotBlank() && !isMemberPinSession,
        cacheSelector = { it.inventoryTransactions },
        onSync = { snap, list -> snap.copy(inventoryTransactions = list) }
    )
    val galleryState = repository.observeGalleryPhotos(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "galeri",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.galleryPhotos },
        onSync = { snap, list -> snap.copy(galleryPhotos = list) }
    )
    val announcementsState = repository.observeAnnouncements(currentUserId, allowStudentRead = isMemberPinSession).toSafeStateFlow(
        tag = "pengumuman",
        allowOnlineRead = currentUserId.isNotBlank(),
        cacheSelector = { it.announcements },
        onSync = { snap, list -> snap.copy(announcements = list) }
    )

    private val _appConfigLocal = MutableStateFlow(_cachedSnapshot.value.appConfig)
    val appConfigState: StateFlow<BaristamaAppConfig> = if (currentUserId.isNotBlank()) {
        repository.observeAppConfig(currentUserId, allowStudentRead = isMemberPinSession)
            .map { list ->
                val cfg = list.firstOrNull { it.id == "main" } ?: list.firstOrNull() ?: _appConfigLocal.value
                _appConfigLocal.value = cfg
                updatePortalSnapshot { it.copy(appConfig = cfg) }
                cfg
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
            viewModelScope.launch {
                repository.ensureWorkspaceSeeded(currentUserId, userDisplayName, userEmail)
                    .onFailure { err ->
                        if (!repository.isQuotaExceededError(err)) {
                            _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal menyiapkan ruang kerja.")
                        }
                    }
                repository.syncAdminInstalledVersion(
                    uid = currentUserId,
                    installedVersionCode = BuildConfig.VERSION_CODE,
                    installedVersionName = BuildConfig.VERSION_NAME
                )
            }
            viewModelScope.launch(Dispatchers.IO) {
                delay(1_200L)
                if (!startupMaintenanceDone) {
                    startupMaintenanceDone = true
                    repository.purgeOrphanedStudentRecords()
                    repository.syncAllMemberLoginsForUser(currentUserId)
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
        if (!isMemberPinSession || currentUserId.isBlank()) return
        val now = System.currentTimeMillis()
        if (!force && lastPresenceOnlineState == online && (now - lastPresenceSentAtMs) < 120_000L) {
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
        if (active == isSessionForeground && (!active || heartbeatJob?.isActive == true)) return
        isSessionForeground = active
        if (!isMemberPinSession || currentUserId.isBlank()) return
        heartbeatJob?.cancel()
        if (active) {
            heartbeatJob = viewModelScope.launch {
                while (isActive) {
                    sendPresenceUpdate(online = true)
                    delay(180_000L)
                }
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
        heartbeatJob?.cancel()
        if (!isMemberPinSession || currentUserId.isBlank()) return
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
                } else if (!startupMaintenanceDone) {
                    startupMaintenanceDone = true
                    repository.syncAdminInstalledVersion(
                        uid = currentUserId,
                        installedVersionCode = BuildConfig.VERSION_CODE,
                        installedVersionName = BuildConfig.VERSION_NAME
                    )
                    repository.purgeOrphanedStudentRecords()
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

    private fun runMutation(successMessage: String, block: suspend () -> Result<Any>) {
        if (currentUserId.isBlank()) {
            _feedbackMessage.value = "Perubahan hanya dapat disimpan oleh Admin/Pembina yang terhubung ke akun Google."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = block()
                result.onSuccess {
                    _feedbackMessage.value = successMessage
                }.onFailure { err ->
                    _feedbackMessage.value = repository.friendlyErrorMessage(err, "Operasi gagal diproses.")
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
                repository.purgeOrphanedStudentRecords()
                repository.syncAllMemberLoginsForUser(currentUserId)
                    .onSuccess { count ->
                        _feedbackMessage.value = if (count > 0) {
                            "$count akun login siswa berhasil disinkronkan ke server!"
                        } else {
                            "Semua akun login siswa sudah sinkron dengan server."
                        }
                    }
                    .onFailure { err ->
                        _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal menyinkronkan akun login.")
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
        val pendingKey = resolvedId.ifBlank { "local_staff_${cleanUser.lowercase()}" }
        val optimisticAcc = normalizedAccount.copy(id = pendingKey)
        pendingLocalStaffAccounts.value = pendingLocalStaffAccounts.value + (pendingKey to optimisticAcc)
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
                        pendingLocalStaffAccounts.value = pendingLocalStaffAccounts.value - pendingKey - savedAcc.id
                        updatePortalSnapshot { snap ->
                            val cleaned = snap.staffAccounts.filterNot {
                                it.id.isBlank() || it.id == pendingKey || it.id == savedAcc.id
                            }
                            snap.copy(staffAccounts = cleaned + savedAcc)
                        }
                        _feedbackMessage.value = "Akun login \"$cleanUser\" berhasil disimpan & disinkronkan!"
                    }
                    .onFailure { err ->
                        if (!repository.isQuotaExceededError(err)) {
                            pendingLocalStaffAccounts.value = pendingLocalStaffAccounts.value - pendingKey
                        }
                        _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal menyimpan akun login.")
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
        val pendingKey = toggled.id.ifBlank { "local_staff_${toggled.username.lowercase()}" }
        pendingLocalStaffAccounts.value = pendingLocalStaffAccounts.value + (pendingKey to toggled)
        updatePortalSnapshot { snap ->
            val cleaned = snap.staffAccounts.filterNot { it.id.isBlank() || it.id == pendingKey || it.id == toggled.id }
            snap.copy(staffAccounts = cleaned + toggled)
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.saveStaffAccount(toggled)
                    .onSuccess { savedAcc ->
                        pendingLocalStaffAccounts.value = pendingLocalStaffAccounts.value - pendingKey - savedAcc.id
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
                        if (!repository.isQuotaExceededError(err)) {
                            pendingLocalStaffAccounts.value = pendingLocalStaffAccounts.value - pendingKey
                        }
                        _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal mengubah status akun.")
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteStaffAccount(id: String) {
        pendingLocalStaffAccounts.value = pendingLocalStaffAccounts.value - id
        updatePortalSnapshot { snap ->
            snap.copy(staffAccounts = snap.staffAccounts.filterNot { it.id == id })
        }
        runMutation("Akun login dihapus") { repository.deleteStaffAccount(id) }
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
        pendingLocalMembers.value = pendingLocalMembers.value + (pendingKey to optimisticMember)
        updatePortalSnapshot { snap ->
            val cleaned = snap.members.filterNot { it.id == pendingKey || (member.id.isNotBlank() && it.id == member.id) }
            snap.copy(members = cleaned + optimisticMember)
        }

        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.saveMember(member)
                    .onSuccess { savedMember ->
                        pendingLocalMembers.value = pendingLocalMembers.value - pendingKey - savedMember.id
                        updatePortalSnapshot { snap ->
                            val cleaned = snap.members.filterNot {
                                it.id == pendingKey || it.id == savedMember.id
                            }
                            snap.copy(members = cleaned + savedMember)
                        }
                        _feedbackMessage.value = "Data anggota \"${savedMember.fullName}\" berhasil disimpan!"
                    }
                    .onFailure { err ->
                        if (!repository.isQuotaExceededError(err)) {
                            pendingLocalMembers.value = pendingLocalMembers.value - pendingKey
                        }
                        _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal menyimpan data anggota.")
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
        pendingLocalMembers.value = pendingLocalMembers.value - id
        pendingLocalStaffAccounts.value = pendingLocalStaffAccounts.value.filterValues { it.linkedMemberId != id }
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
        runMutation("Data anggota, presensi, dan akun PIN terkait berhasil dihapus") {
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
                        pendingLocalStaffAccounts.value = emptyMap()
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
                    updatePortalSnapshot { snap ->
                        val updatedList = snap.members.map {
                            if (it.id == targetMemberId) member.copy(id = targetMemberId) else it
                        }
                        snap.copy(members = updatedList)
                    }
                    _feedbackMessage.value = "Biodata & foto profil tersimpan permanen ke cloud!"
                    onSuccess()
                }.onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Gagal memperbarui profil."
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
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.saveAttendanceSessionAndRecords(session, records, desiredSessionCode)
                    .onSuccess { savedSessionId ->
                        val oldId = session.id.trim()
                        val savedSession = session.copy(
                            id = savedSessionId,
                            userId = currentUserId,
                            date = DateUtils.formatDdMmYyyy(session.date)
                        )
                        val savedRecords = records.map { rec ->
                            rec.copy(
                                id = "${savedSessionId}_${rec.memberId}",
                                userId = currentUserId,
                                sessionId = savedSessionId,
                                date = savedSession.date
                            )
                        }
                        updatePortalSnapshot { snap ->
                            val updatedSessions = snap.sessions.filterNot {
                                it.id == savedSessionId || (oldId.isNotBlank() && it.id == oldId)
                            } + savedSession
                            val updatedRecords = snap.records.filterNot {
                                it.sessionId == savedSessionId || (oldId.isNotBlank() && it.sessionId == oldId)
                            } + savedRecords
                            snap.copy(sessions = updatedSessions, records = updatedRecords)
                        }
                        _feedbackMessage.value = "Absensi latihan & rekap (${savedRecords.size} anggota) berhasil disimpan!"
                    }
                    .onFailure { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Gagal menyimpan absensi."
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

    fun deleteAttendanceSession(sessionId: String) =
        runMutation("Riwayat absensi dihapus") { repository.deleteAttendanceSession(sessionId) }

    fun saveLearningMaterial(material: LearningMaterial) =
        runMutation("Bahan ajar disimpan") { repository.saveLearningMaterial(material) }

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
        viewModelScope.launch {
            _isBusy.value = true
            var succeeded = false
            try {
                repository.saveLearningMaterialWithPdf(material, pdfBytes)
                    .onSuccess {
                        succeeded = true
                        _feedbackMessage.value = if (pdfBytes != null) {
                            "Materi & dokumen PDF berhasil disimpan!"
                        } else {
                            "Bahan ajar disimpan"
                        }
                    }
                    .onFailure { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Gagal menyimpan materi PDF."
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
        if (isMemberPinSession || currentUserId.isBlank()) {
            updatePortalSnapshot { snap ->
                val updated = snap.materials.map {
                    if (it.id == material.id) it.copy(completed = !it.completed) else it
                }
                snap.copy(materials = updated)
            }
            _feedbackMessage.value = if (material.completed) "Materi dibuka kembali" else "Materi ditandai selesai!"
            return
        }
        runMutation(if (material.completed) "Materi dibuka kembali" else "Materi ditandai selesai!") {
            repository.toggleMaterialCompleted(material)
        }
    }

    fun deleteLearningMaterial(id: String) =
        runMutation("Bahan ajar dihapus") { repository.deleteLearningMaterial(id) }

    fun saveQuizQuestion(question: QuizQuestion) =
        runMutation(if (question.id.isBlank()) "Soal kuis ditambahkan" else "Soal kuis diperbarui") {
            repository.saveQuizQuestion(question)
        }

    fun deleteQuizQuestion(id: String) =
        runMutation("Soal kuis dihapus") { repository.deleteQuizQuestion(id) }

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
        updatePortalSnapshot { it.copy(appConfig = clean) }
        if (currentUserId.isNotBlank()) {
            runMutation("Perubahan aplikasi disimpan & diterapkan!") {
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
                    updatePortalSnapshot { it.copy(appConfig = updated) }
                    _feedbackMessage.value = "File ${info.fileName} (v${info.versionName}) siap untuk diunduh siswa langsung!"
                }.onFailure { err ->
                    _feedbackMessage.value = if (repository.isQuotaExceededError(err)) {
                        "Kuota tulis harian server Firestore penuh sementara. Gunakan Link Google Drive (opsional) atau coba unggah .apk lagi setelah kuota reset harian (15:00 WIB)."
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

    fun saveAgendaEvent(event: AgendaEvent) =
        runMutation("Agenda kegiatan disimpan") { repository.saveAgendaEvent(event) }

    fun deleteAgendaEvent(id: String) =
        runMutation("Agenda dihapus") { repository.deleteAgendaEvent(id) }

    fun saveAssessment(assessment: MemberAssessment) =
        runMutation("Penilaian anggota tersimpan") { repository.saveAssessment(assessment) }

    fun deleteAssessment(id: String) =
        runMutation("Penilaian dihapus") { repository.deleteAssessment(id) }

    fun saveSkuSkkItem(item: SkuSkkItem) {
        if (currentUserId.isBlank() || isMemberPinSession) {
            _feedbackMessage.value = "Hanya Admin/Pembina yang dapat mengubah tabel SKU & SKK."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.saveSkuSkkItem(item)
                    .onSuccess { saved ->
                        updatePortalSnapshot { snap ->
                            val updated = snap.skuSkkItems.filterNot { it.id == saved.id || it.id.isBlank() } + saved
                            snap.copy(skuSkkItems = updated.sortedBy { it.orderNo })
                        }
                        _feedbackMessage.value = if (item.id.isBlank()) {
                            "Poin ${saved.category} No. ${saved.orderNo} ditambahkan!"
                        } else {
                            "Poin ${saved.category} No. ${saved.orderNo} diperbarui!"
                        }
                    }
                    .onFailure { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Gagal menyimpan poin SKU & SKK."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteSkuSkkItem(itemId: String) {
        if (currentUserId.isBlank() || isMemberPinSession) return
        updatePortalSnapshot { snap ->
            snap.copy(
                skuSkkItems = snap.skuSkkItems.filterNot { it.id == itemId },
                skuSkkStatuses = snap.skuSkkStatuses.filterNot { it.itemId == itemId }
            )
        }
        runMutation("Baris poin SKU & SKK dihapus") {
            repository.deleteSkuSkkItem(itemId)
        }
    }

    fun adjustSkuSkkRowCount(targetCount: Int, category: String = "SKU") {
        if (currentUserId.isBlank() || isMemberPinSession) {
            _feedbackMessage.value = "Hanya Admin/Pembina yang dapat mengatur jumlah baris tabel."
            return
        }
        val currentItems = (skuSkkItemsState.value as? UiState.Success)?.data
            ?: _cachedSnapshot.value.skuSkkItems
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.adjustSkuSkkRowCount(
                    targetCount = targetCount,
                    category = category,
                    currentItems = currentItems
                ).onSuccess { newList ->
                    val newIds = newList.map { it.id }.toSet()
                    updatePortalSnapshot { snap ->
                        snap.copy(
                            skuSkkItems = newList.sortedBy { it.orderNo },
                            skuSkkStatuses = snap.skuSkkStatuses.filter { it.itemId in newIds }
                        )
                    }
                    _feedbackMessage.value = "Jumlah baris tabel disetel menjadi ${newList.size} nomor!"
                }.onFailure { err ->
                    _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal menyesuaikan jumlah nomor tabel.")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun setStudentSkuSkkStatus(memberId: String, itemId: String, passed: Boolean) {
        if (currentUserId.isBlank() || isMemberPinSession) {
            _feedbackMessage.value = "Hanya Admin/Pembina yang dapat memvalidasi kelulusan SKU & SKK."
            return
        }
        val cleanMemberId = memberId.trim()
        val cleanItemId = itemId.trim()
        if (cleanMemberId.isBlank() || cleanItemId.isBlank()) return
        val statusId = "${cleanMemberId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}_${cleanItemId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}".take(128)
        val evaluator = _activePortalName.value.ifBlank { userDisplayName.ifBlank { "Admin" } }

        // Optimistic update so dot selection responds smoothly at 120Hz
        val optimistic = SkuSkkStatus(
            id = statusId,
            userId = currentUserId,
            memberId = cleanMemberId,
            itemId = cleanItemId,
            passed = passed,
            evaluatorName = evaluator
        )
        updatePortalSnapshot { snap ->
            val rest = snap.skuSkkStatuses.filterNot {
                it.id == statusId || (it.memberId == cleanMemberId && it.itemId == cleanItemId)
            }
            snap.copy(skuSkkStatuses = rest + optimistic)
        }

        viewModelScope.launch {
            repository.setStudentSkuSkkStatus(
                memberId = cleanMemberId,
                itemId = cleanItemId,
                passed = passed,
                evaluatorName = evaluator
            ).onSuccess { saved ->
                updatePortalSnapshot { snap ->
                    val rest = snap.skuSkkStatuses.filterNot {
                        it.id == saved.id || (it.memberId == saved.memberId && it.itemId == saved.itemId)
                    }
                    snap.copy(skuSkkStatuses = rest + saved)
                }
            }.onFailure { err ->
                _feedbackMessage.value = repository.friendlyErrorMessage(err, "Gagal menyimpan validasi SKU & SKK.")
            }
        }
    }

    fun seedDefaultSkuSkkRows() {
        if (currentUserId.isBlank() || isMemberPinSession) return
        val currentItems = (skuSkkItemsState.value as? UiState.Success)?.data
            ?: _cachedSnapshot.value.skuSkkItems
        if (currentItems.isNotEmpty()) {
            _feedbackMessage.value = "Tabel sudah memiliki ${currentItems.size} poin."
            return
        }
        val defaults = listOf(
            SkuSkkItem(orderNo = 1, category = "SKU", pointTitle = "Taat menjalankan ibadah sesuai agama dan kepercayaannya"),
            SkuSkkItem(orderNo = 2, category = "SKU", pointTitle = "Mengetahui serta mempraktikkan Tri Satya dan Dasa Darma"),
            SkuSkkItem(orderNo = 3, category = "SKU", pointTitle = "Mampu melaksanakan baris-berbaris (PBB) dasar dengan benar"),
            SkuSkkItem(orderNo = 4, category = "SKU", pointTitle = "Mampu membuat simpul mati, hidup, anyam, pangkal, dan jangkar"),
            SkuSkkItem(orderNo = 5, category = "SKU", pointTitle = "Memahami arti lambang Gerakan Pramuka dan sejarah kepanduan"),
            SkuSkkItem(orderNo = 6, category = "SKK", pointTitle = "SKK Pertolongan Pertama Pada Kecelakaan (P3K) tingkat Purwa"),
            SkuSkkItem(orderNo = 7, category = "SKK", pointTitle = "SKK Pengatur Rumah / Kerapian & Kemandirian Pribadi"),
            SkuSkkItem(orderNo = 8, category = "SKK", pointTitle = "SKK Juru Kebun & Pelestarian Lingkungan Hidup")
        )
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val createdList = mutableListOf<SkuSkkItem>()
                defaults.forEach { sample ->
                    repository.saveSkuSkkItem(sample).onSuccess { createdList += it }
                }
                if (createdList.isNotEmpty()) {
                    updatePortalSnapshot { snap ->
                        snap.copy(skuSkkItems = createdList.sortedBy { it.orderNo })
                    }
                    _feedbackMessage.value = "${createdList.size} contoh poin SKU & SKK berhasil dibuat!"
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun saveAchievement(achievement: Achievement) =
        runMutation("Prestasi berhasil disimpan") { repository.saveAchievement(achievement) }

    fun deleteAchievement(id: String) =
        runMutation("Prestasi dihapus") { repository.deleteAchievement(id) }

    fun saveInventoryItem(item: InventoryItem) =
        runMutation("Data inventaris disimpan") { repository.saveInventoryItem(item) }

    fun deleteInventoryItem(id: String) =
        runMutation("Barang inventaris dihapus") { repository.deleteInventoryItem(id) }

    fun recordInventoryTransaction(
        item: InventoryItem,
        txType: String,
        qty: Long,
        note: String,
        date: String
    ) = runMutation("Transaksi $txType dicatat") {
        repository.recordInventoryTransaction(item, txType, qty, note, date)
    }

    fun saveGalleryPhoto(photo: GalleryPhoto) =
        runMutation("Foto dokumentasi disimpan") { repository.saveGalleryPhoto(photo) }

    fun deleteGalleryPhoto(id: String) =
        runMutation("Foto dihapus dari galeri") { repository.deleteGalleryPhoto(id) }

    fun saveAnnouncement(announcement: Announcement) =
        runMutation("Pengumuman diterbitkan") { repository.saveAnnouncement(announcement) }

    fun deleteAnnouncement(id: String) =
        runMutation("Pengumuman dihapus") { repository.deleteAnnouncement(id) }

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
