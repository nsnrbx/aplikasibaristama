package com.example.data.local

import android.content.Context
import com.example.data.firebase.BaristamaSeedData
import com.example.data.model.Achievement
import com.example.data.model.AgendaEvent
import com.example.data.model.Announcement
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class CachedPortalSnapshot(
    val hostUserId: String = "",
    val hostAdminName: String = "",
    val staffAccounts: List<StaffAccount> = emptyList(),
    val members: List<ScoutMember> = emptyList(),
    val sessions: List<AttendanceSession> = emptyList(),
    val records: List<AttendanceRecord> = emptyList(),
    val materials: List<LearningMaterial> = BaristamaSeedData.learningMaterials().map { it.second.copy(id = it.first) },
    val quizQuestions: List<QuizQuestion> = BaristamaSeedData.quizQuestions().map { it.second.copy(id = it.first) },
    val quizAttempts: List<QuizAttempt> = emptyList(),
    val agendaEvents: List<AgendaEvent> = emptyList(),
    val assessments: List<MemberAssessment> = emptyList(),
    val skuSkkItems: List<SkuSkkItem> = emptyList(),
    val skuSkkStatuses: List<SkuSkkStatus> = emptyList(),
    val achievements: List<Achievement> = emptyList(),
    val inventoryItems: List<InventoryItem> = emptyList(),
    val inventoryTransactions: List<InventoryTransaction> = emptyList(),
    val galleryPhotos: List<GalleryPhoto> = emptyList(),
    val announcements: List<Announcement> = emptyList(),
    val appConfig: BaristamaAppConfig = BaristamaAppConfig()
)

data class PendingLocalOverrides(
    val hostUserId: String = "",
    val seededHostUids: Set<String> = emptySet(),
    val syncedVersionByUid: Map<String, Int> = emptyMap(),
    val upsertedMembers: Map<String, ScoutMember> = emptyMap(),
    val deletedMemberIds: Set<String> = emptySet(),
    val upsertedStaff: Map<String, StaffAccount> = emptyMap(),
    val deletedStaffIds: Set<String> = emptySet(),
    val upsertedSkuItems: Map<String, SkuSkkItem> = emptyMap(),
    val deletedSkuItemIds: Set<String> = emptySet(),
    val upsertedSkuStatuses: Map<String, SkuSkkStatus> = emptyMap(),
    val upsertedAgenda: Map<String, AgendaEvent> = emptyMap(),
    val deletedAgendaIds: Set<String> = emptySet(),
    val upsertedAnnouncements: Map<String, Announcement> = emptyMap(),
    val deletedAnnouncementIds: Set<String> = emptySet(),
    val upsertedMaterials: Map<String, LearningMaterial> = emptyMap(),
    val deletedMaterialIds: Set<String> = emptySet(),
    val upsertedQuestions: Map<String, QuizQuestion> = emptyMap(),
    val deletedQuestionIds: Set<String> = emptySet(),
    val upsertedAssessments: Map<String, MemberAssessment> = emptyMap(),
    val deletedAssessmentIds: Set<String> = emptySet(),
    val upsertedAchievements: Map<String, Achievement> = emptyMap(),
    val deletedAchievementIds: Set<String> = emptySet(),
    val upsertedInventory: Map<String, InventoryItem> = emptyMap(),
    val deletedInventoryIds: Set<String> = emptySet(),
    val upsertedGallery: Map<String, GalleryPhoto> = emptyMap(),
    val deletedGalleryIds: Set<String> = emptySet(),
    val upsertedSessions: Map<String, AttendanceSession> = emptyMap(),
    val deletedSessionIds: Set<String> = emptySet(),
    val upsertedRecords: Map<String, AttendanceRecord> = emptyMap(),
    val deletedRecordIds: Set<String> = emptySet(),
    val appConfigOverride: BaristamaAppConfig? = null
)

data class SavedLoginPrefs(
    val rememberLogin: Boolean = true,
    val savedUsername: String = "",
    val savedPinCode: String = "",
    val savedHostUserId: String = "",
    val autoRestorePinSession: Boolean = false
)

class LocalPortalCache(context: Context) {
    private val appContext = context.applicationContext
    private val cacheFile = File(appContext.filesDir, "baristama_portal_cache.json")
    private val savedLoginFile = File(appContext.filesDir, "baristama_saved_login.json")
    private val pendingSyncFile = File(appContext.filesDir, "baristama_pending_sync.json")
    private val skuPdfDir = File(appContext.filesDir, "baristama_sku_pdf_cache")

    fun saveSkuPdfBytes(itemId: String, bytes: ByteArray): String {
        val safeId = itemId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "sku_${System.currentTimeMillis()}" }
        skuPdfDir.mkdirs()
        val file = File(skuPdfDir, "$safeId.pdf")
        file.writeBytes(bytes)
        return file.absolutePath
    }

    fun readSkuPdfBytes(localPdfPath: String): ByteArray? {
        if (localPdfPath.isBlank()) return null
        val file = File(localPdfPath)
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    fun deleteSkuPdf(localPdfPath: String) {
        if (localPdfPath.isBlank()) return
        runCatching { File(localPdfPath).delete() }
    }

    fun load(): CachedPortalSnapshot {
        if (!cacheFile.exists()) return CachedPortalSnapshot()
        return runCatching {
            val root = JSONObject(cacheFile.readText())
            CachedPortalSnapshot(
                hostUserId = root.optString("hostUserId", ""),
                hostAdminName = root.optString("hostAdminName", ""),
                staffAccounts = root.optJSONArray("staffAccounts").toStaffList(),
                members = root.optJSONArray("members").toMemberList(),
                sessions = root.optJSONArray("sessions").toSessionList(),
                records = root.optJSONArray("records").toRecordList(),
                materials = root.optJSONArray("materials").toMaterialList()
                    .ifEmpty { BaristamaSeedData.learningMaterials().map { it.second.copy(id = it.first) } },
                quizQuestions = root.optJSONArray("quizQuestions").toQuestionList()
                    .ifEmpty { BaristamaSeedData.quizQuestions().map { it.second.copy(id = it.first) } },
                quizAttempts = root.optJSONArray("quizAttempts").toAttemptList(),
                agendaEvents = root.optJSONArray("agendaEvents").toAgendaList(),
                assessments = root.optJSONArray("assessments").toAssessmentList(),
                skuSkkItems = root.optJSONArray("skuSkkItems").toSkuSkkItemList(),
                skuSkkStatuses = root.optJSONArray("skuSkkStatuses").toSkuSkkStatusList(),
                achievements = root.optJSONArray("achievements").toAchievementList(),
                inventoryItems = root.optJSONArray("inventoryItems").toInventoryList(),
                inventoryTransactions = root.optJSONArray("inventoryTransactions").toTxList(),
                galleryPhotos = root.optJSONArray("galleryPhotos").toGalleryList(),
                announcements = root.optJSONArray("announcements").toAnnouncementList(),
                appConfig = root.optJSONObject("appConfig").toAppConfig()
            )
        }.getOrElse { CachedPortalSnapshot() }
    }

    fun loadPending(): PendingLocalOverrides {
        if (!pendingSyncFile.exists()) return PendingLocalOverrides()
        return runCatching {
            val o = JSONObject(pendingSyncFile.readText())
            val versionObj = o.optJSONObject("syncedVersionByUid")
            val versionMap = buildMap<String, Int> {
                versionObj?.keys()?.forEach { k -> put(k, versionObj.optInt(k, 0)) }
            }
            PendingLocalOverrides(
                hostUserId = o.optString("hostUserId", ""),
                seededHostUids = o.optJSONArray("seededHostUids").toStringList().toSet(),
                syncedVersionByUid = versionMap,
                upsertedMembers = o.optJSONArray("upsertedMembers").toMemberList().associateBy { it.id },
                deletedMemberIds = o.optJSONArray("deletedMemberIds").toStringList().toSet(),
                upsertedStaff = o.optJSONArray("upsertedStaff").toStaffList().associateBy { it.id },
                deletedStaffIds = o.optJSONArray("deletedStaffIds").toStringList().toSet(),
                upsertedSkuItems = o.optJSONArray("upsertedSkuItems").toSkuSkkItemList().associateBy { it.id },
                deletedSkuItemIds = o.optJSONArray("deletedSkuItemIds").toStringList().toSet(),
                upsertedSkuStatuses = o.optJSONArray("upsertedSkuStatuses").toSkuSkkStatusList().associateBy { it.id },
                upsertedAgenda = o.optJSONArray("upsertedAgenda").toAgendaList().associateBy { it.id },
                deletedAgendaIds = o.optJSONArray("deletedAgendaIds").toStringList().toSet(),
                upsertedAnnouncements = o.optJSONArray("upsertedAnnouncements").toAnnouncementList().associateBy { it.id },
                deletedAnnouncementIds = o.optJSONArray("deletedAnnouncementIds").toStringList().toSet(),
                upsertedMaterials = o.optJSONArray("upsertedMaterials").toMaterialList().associateBy { it.id },
                deletedMaterialIds = o.optJSONArray("deletedMaterialIds").toStringList().toSet(),
                upsertedQuestions = o.optJSONArray("upsertedQuestions").toQuestionList().associateBy { it.id },
                deletedQuestionIds = o.optJSONArray("deletedQuestionIds").toStringList().toSet(),
                upsertedAssessments = o.optJSONArray("upsertedAssessments").toAssessmentList().associateBy { it.id },
                deletedAssessmentIds = o.optJSONArray("deletedAssessmentIds").toStringList().toSet(),
                upsertedAchievements = o.optJSONArray("upsertedAchievements").toAchievementList().associateBy { it.id },
                deletedAchievementIds = o.optJSONArray("deletedAchievementIds").toStringList().toSet(),
                upsertedInventory = o.optJSONArray("upsertedInventory").toInventoryList().associateBy { it.id },
                deletedInventoryIds = o.optJSONArray("deletedInventoryIds").toStringList().toSet(),
                upsertedGallery = o.optJSONArray("upsertedGallery").toGalleryList().associateBy { it.id },
                deletedGalleryIds = o.optJSONArray("deletedGalleryIds").toStringList().toSet(),
                upsertedSessions = o.optJSONArray("upsertedSessions").toSessionList().associateBy { it.id },
                deletedSessionIds = o.optJSONArray("deletedSessionIds").toStringList().toSet(),
                upsertedRecords = o.optJSONArray("upsertedRecords").toRecordList().associateBy { it.id },
                deletedRecordIds = o.optJSONArray("deletedRecordIds").toStringList().toSet(),
                appConfigOverride = o.optJSONObject("appConfigOverride")?.toAppConfig()
            )
        }.getOrElse { PendingLocalOverrides() }
    }

    @Synchronized
    fun savePending(pending: PendingLocalOverrides) {
        runCatching {
            val root = JSONObject().apply {
                put("hostUserId", pending.hostUserId)
                put("seededHostUids", JSONArray(pending.seededHostUids.toList()))
                put("syncedVersionByUid", JSONObject().apply {
                    pending.syncedVersionByUid.forEach { (k, v) -> put(k, v) }
                })
                put("upsertedMembers", JSONArray().apply { pending.upsertedMembers.values.forEach { put(it.toJson()) } })
                put("deletedMemberIds", JSONArray(pending.deletedMemberIds.toList()))
                put("upsertedStaff", JSONArray().apply { pending.upsertedStaff.values.forEach { put(it.toJson()) } })
                put("deletedStaffIds", JSONArray(pending.deletedStaffIds.toList()))
                put("upsertedSkuItems", JSONArray().apply { pending.upsertedSkuItems.values.forEach { put(it.toJson()) } })
                put("deletedSkuItemIds", JSONArray(pending.deletedSkuItemIds.toList()))
                put("upsertedSkuStatuses", JSONArray().apply { pending.upsertedSkuStatuses.values.forEach { put(it.toJson()) } })
                put("upsertedAgenda", JSONArray().apply { pending.upsertedAgenda.values.forEach { put(it.toJson()) } })
                put("deletedAgendaIds", JSONArray(pending.deletedAgendaIds.toList()))
                put("upsertedAnnouncements", JSONArray().apply { pending.upsertedAnnouncements.values.forEach { put(it.toJson()) } })
                put("deletedAnnouncementIds", JSONArray(pending.deletedAnnouncementIds.toList()))
                put("upsertedMaterials", JSONArray().apply { pending.upsertedMaterials.values.forEach { put(it.toJson()) } })
                put("deletedMaterialIds", JSONArray(pending.deletedMaterialIds.toList()))
                put("upsertedQuestions", JSONArray().apply { pending.upsertedQuestions.values.forEach { put(it.toJson()) } })
                put("deletedQuestionIds", JSONArray(pending.deletedQuestionIds.toList()))
                put("upsertedAssessments", JSONArray().apply { pending.upsertedAssessments.values.forEach { put(it.toJson()) } })
                put("deletedAssessmentIds", JSONArray(pending.deletedAssessmentIds.toList()))
                put("upsertedAchievements", JSONArray().apply { pending.upsertedAchievements.values.forEach { put(it.toJson()) } })
                put("deletedAchievementIds", JSONArray(pending.deletedAchievementIds.toList()))
                put("upsertedInventory", JSONArray().apply { pending.upsertedInventory.values.forEach { put(it.toJson()) } })
                put("deletedInventoryIds", JSONArray(pending.deletedInventoryIds.toList()))
                put("upsertedGallery", JSONArray().apply { pending.upsertedGallery.values.forEach { put(it.toJson()) } })
                put("deletedGalleryIds", JSONArray(pending.deletedGalleryIds.toList()))
                put("upsertedSessions", JSONArray().apply { pending.upsertedSessions.values.forEach { put(it.toJson()) } })
                put("deletedSessionIds", JSONArray(pending.deletedSessionIds.toList()))
                put("upsertedRecords", JSONArray().apply { pending.upsertedRecords.values.forEach { put(it.toJson()) } })
                put("deletedRecordIds", JSONArray(pending.deletedRecordIds.toList()))
                pending.appConfigOverride?.let { put("appConfigOverride", it.toJsonObject()) }
            }
            pendingSyncFile.writeText(root.toString())
        }
    }

    fun isWorkspaceSeeded(uid: String): Boolean {
        if (uid.isBlank()) return false
        return uid in loadPending().seededHostUids
    }

    fun markWorkspaceSeeded(uid: String) {
        if (uid.isBlank()) return
        val current = loadPending()
        if (uid in current.seededHostUids) return
        savePending(current.copy(seededHostUids = current.seededHostUids + uid))
    }

    fun getLastSyncedVersionCode(uid: String): Int {
        if (uid.isBlank()) return 0
        return loadPending().syncedVersionByUid[uid] ?: 0
    }

    fun markVersionSynced(uid: String, versionCode: Int) {
        if (uid.isBlank()) return
        val current = loadPending()
        if ((current.syncedVersionByUid[uid] ?: 0) >= versionCode) return
        savePending(
            current.copy(syncedVersionByUid = current.syncedVersionByUid + (uid to versionCode))
        )
    }

    fun save(snapshot: CachedPortalSnapshot) {
        runCatching {
            val root = JSONObject().apply {
                put("hostUserId", snapshot.hostUserId)
                put("hostAdminName", snapshot.hostAdminName)
                put("staffAccounts", JSONArray().apply {
                    snapshot.staffAccounts.forEach { s -> put(s.toJson()) }
                })
                put("members", JSONArray().apply { snapshot.members.forEach { put(it.toJson()) } })
                put("sessions", JSONArray().apply { snapshot.sessions.forEach { put(it.toJson()) } })
                put("records", JSONArray().apply { snapshot.records.forEach { put(it.toJson()) } })
                put("materials", JSONArray().apply { snapshot.materials.forEach { put(it.toJson()) } })
                put("quizQuestions", JSONArray().apply { snapshot.quizQuestions.forEach { put(it.toJson()) } })
                put("quizAttempts", JSONArray().apply { snapshot.quizAttempts.forEach { put(it.toJson()) } })
                put("agendaEvents", JSONArray().apply { snapshot.agendaEvents.forEach { put(it.toJson()) } })
                put("assessments", JSONArray().apply { snapshot.assessments.forEach { put(it.toJson()) } })
                put("skuSkkItems", JSONArray().apply { snapshot.skuSkkItems.forEach { put(it.toJson()) } })
                put("skuSkkStatuses", JSONArray().apply { snapshot.skuSkkStatuses.forEach { put(it.toJson()) } })
                put("achievements", JSONArray().apply { snapshot.achievements.forEach { put(it.toJson()) } })
                put("inventoryItems", JSONArray().apply { snapshot.inventoryItems.forEach { put(it.toJson()) } })
                put("inventoryTransactions", JSONArray().apply { snapshot.inventoryTransactions.forEach { put(it.toJson()) } })
                put("galleryPhotos", JSONArray().apply { snapshot.galleryPhotos.forEach { put(it.toJson()) } })
                put("announcements", JSONArray().apply { snapshot.announcements.forEach { put(it.toJson()) } })
                put("appConfig", snapshot.appConfig.toJsonObject())
            }
            cacheFile.writeText(root.toString())
        }
    }

    fun saveAppConfig(config: BaristamaAppConfig) {
        val current = load()
        save(current.copy(appConfig = config))
    }

    fun authenticateMember(username: String, pin: String): StaffAccount? {
        val cleanUser = username.trim().filterNot { it.isWhitespace() }.removePrefix("@")
        val cleanPin = pin.trim().filter { it.isLetterOrDigit() }
        if (cleanUser.length < 2 || cleanPin.length < 4) return null
        return load().staffAccounts.firstOrNull { acc ->
            val storedUser = acc.username.trim().filterNot { it.isWhitespace() }.removePrefix("@")
            val storedPin = acc.pinCode.trim()
            acc.active &&
                storedUser.equals(cleanUser, ignoreCase = true) &&
                storedPin == cleanPin
        }
    }

    fun importSnapshotJson(jsonText: String): Result<Int> = runCatching {
        val root = JSONObject(jsonText)
        val accounts = root.optJSONArray("staffAccounts").toStaffList()
        require(accounts.isNotEmpty()) { "Berkas tidak memiliki daftar akun anggota." }
        val current = load()
        val importedConfig = root.optJSONObject("appConfig")?.toAppConfig() ?: current.appConfig
        save(
            current.copy(
                hostUserId = root.optString("hostUserId", current.hostUserId),
                hostAdminName = root.optString("hostAdminName", current.hostAdminName),
                staffAccounts = accounts,
                members = root.optJSONArray("members").toMemberList().ifEmpty { current.members },
                agendaEvents = root.optJSONArray("agendaEvents").toAgendaList().ifEmpty { current.agendaEvents },
                announcements = root.optJSONArray("announcements").toAnnouncementList().ifEmpty { current.announcements },
                appConfig = importedConfig
            )
        )
        accounts.size
    }

    fun exportPortalShareJson(): String = if (cacheFile.exists()) cacheFile.readText() else "{}"

    fun cacheAuthenticatedMember(account: StaffAccount, hostUserId: String) {
        val current = load()
        val updatedAccounts = (current.staffAccounts.filterNot {
            it.id == account.id || it.username.equals(account.username, ignoreCase = true)
        } + account)
        save(
            current.copy(
                hostUserId = hostUserId.ifBlank { current.hostUserId },
                staffAccounts = updatedAccounts
            )
        )
    }

    fun loadSavedLogin(): SavedLoginPrefs {
        if (!savedLoginFile.exists()) return SavedLoginPrefs()
        return runCatching {
            val o = JSONObject(savedLoginFile.readText())
            SavedLoginPrefs(
                rememberLogin = o.optBoolean("rememberLogin", true),
                savedUsername = o.optString("savedUsername", ""),
                savedPinCode = o.optString("savedPinCode", ""),
                savedHostUserId = o.optString("savedHostUserId", ""),
                autoRestorePinSession = o.optBoolean("autoRestorePinSession", false)
            )
        }.getOrElse { SavedLoginPrefs() }
    }

    private fun writeSavedLogin(prefs: SavedLoginPrefs) {
        runCatching {
            val o = JSONObject().apply {
                put("rememberLogin", prefs.rememberLogin)
                put("savedUsername", prefs.savedUsername)
                put("savedPinCode", prefs.savedPinCode)
                put("savedHostUserId", prefs.savedHostUserId)
                put("autoRestorePinSession", prefs.autoRestorePinSession)
            }
            savedLoginFile.writeText(o.toString())
        }
    }

    fun saveMemberLogin(
        username: String,
        pin: String,
        hostUserId: String = "",
        remember: Boolean,
        autoRestore: Boolean
    ) {
        if (remember) {
            writeSavedLogin(
                SavedLoginPrefs(
                    rememberLogin = true,
                    savedUsername = username.trim(),
                    savedPinCode = pin.trim(),
                    savedHostUserId = hostUserId.trim(),
                    autoRestorePinSession = autoRestore
                )
            )
        } else {
            writeSavedLogin(
                SavedLoginPrefs(
                    rememberLogin = false,
                    savedUsername = "",
                    savedPinCode = "",
                    savedHostUserId = "",
                    autoRestorePinSession = false
                )
            )
        }
    }

    fun setAutoRestoreSession(enabled: Boolean) {
        val current = loadSavedLogin()
        writeSavedLogin(
            current.copy(autoRestorePinSession = if (current.rememberLogin) enabled else false)
        )
    }

    fun clearSavedLogin() {
        writeSavedLogin(SavedLoginPrefs(rememberLogin = false))
    }

    fun restoreSavedPinSession(): Pair<StaffAccount, String>? {
        val prefs = loadSavedLogin()
        if (!prefs.rememberLogin || !prefs.autoRestorePinSession) return null
        val acc = authenticateMember(prefs.savedUsername, prefs.savedPinCode) ?: return null
        val hostUid = prefs.savedHostUserId.ifBlank { acc.userId.ifBlank { load().hostUserId } }
        return acc to hostUid
    }
}

private fun JSONArray?.toStaffList(): List<StaffAccount> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        StaffAccount(
            id = o.optString("id"),
            userId = o.optString("userId"),
            username = o.optString("username"),
            pinCode = o.optString("pinCode"),
            fullName = o.optString("fullName"),
            role = o.optString("role", "ANGGOTA"),
            linkedMemberId = o.optString("linkedMemberId"),
            active = o.optBoolean("active", true)
        )
    }
}

private fun JSONArray?.toMemberList(): List<ScoutMember> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        ScoutMember(
            id = o.optString("id"),
            nia = o.optString("nia"),
            fullName = o.optString("fullName"),
            gender = o.optString("gender", "Putra"),
            birthPlace = o.optString("birthPlace"),
            birthDate = o.optString("birthDate"),
            className = o.optString("className", "Kelas 5"),
            regu = o.optString("regu", "Meong Congkok"),
            roleInRegu = o.optString("roleInRegu", "Anggota"),
            address = o.optString("address"),
            parentName = o.optString("parentName"),
            parentPhone = o.optString("parentPhone"),
            joinDate = o.optString("joinDate"),
            status = o.optString("status", "Aktif"),
            photoUri = o.optString("photoUri"),
            qrCode = o.optString("qrCode")
        )
    }
}

private fun JSONArray?.toSessionList(): List<AttendanceSession> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        AttendanceSession(
            id = o.optString("id"),
            date = o.optString("date"),
            topic = o.optString("topic"),
            reguFilter = o.optString("reguFilter", "Semua"),
            classFilter = o.optString("classFilter", "Semua"),
            notes = o.optString("notes"),
            createdBy = o.optString("createdBy")
        )
    }
}

private fun JSONArray?.toRecordList(): List<AttendanceRecord> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        AttendanceRecord(
            id = o.optString("id"),
            sessionId = o.optString("sessionId"),
            memberId = o.optString("memberId"),
            date = o.optString("date"),
            status = o.optString("status", "HADIR"),
            note = o.optString("note")
        )
    }
}

private fun JSONArray?.toMaterialList(): List<LearningMaterial> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        LearningMaterial(
            id = o.optString("id"),
            title = o.optString("title"),
            category = o.optString("category"),
            description = o.optString("description"),
            objectives = o.optString("objectives"),
            content = o.optString("content"),
            videoUrl = o.optString("videoUrl"),
            pdfFileName = o.optString("pdfFileName"),
            pdfPageCount = o.optLong("pdfPageCount", 0L),
            pdfData = o.optString("pdfData"),
            pdfChunkCount = o.optLong("pdfChunkCount", 0L),
            completed = o.optBoolean("completed", false),
            createdBy = o.optString("createdBy")
        )
    }
}

private fun JSONArray?.toQuestionList(): List<QuizQuestion> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        val opts = o.optJSONArray("options")
        val optList = if (opts == null) emptyList() else List(opts.length()) { j -> opts.optString(j) }
        QuizQuestion(
            id = o.optString("id"),
            category = o.optString("category"),
            questionType = o.optString("questionType", "Pilihan Ganda"),
            prompt = o.optString("prompt"),
            options = optList,
            correctAnswer = o.optString("correctAnswer"),
            explanation = o.optString("explanation"),
            symbolHint = o.optString("symbolHint"),
            photoUri = o.optString("photoUri")
        )
    }
}

private fun JSONArray?.toAttemptList(): List<QuizAttempt> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        QuizAttempt(
            id = o.optString("id"),
            participantName = o.optString("participantName"),
            category = o.optString("category"),
            score = o.optLong("score"),
            totalQuestions = o.optLong("totalQuestions", 1L),
            durationSeconds = o.optLong("durationSeconds")
        )
    }
}

private fun JSONArray?.toAgendaList(): List<AgendaEvent> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        AgendaEvent(
            id = o.optString("id"),
            title = o.optString("title"),
            category = o.optString("category", "Latihan rutin"),
            date = o.optString("date"),
            time = o.optString("time"),
            location = o.optString("location"),
            description = o.optString("description"),
            picName = o.optString("picName"),
            participants = o.optString("participants"),
            equipment = o.optString("equipment"),
            status = o.optString("status", "Terjadwal"),
            reminderEnabled = o.optBoolean("reminderEnabled", true),
            documentationNote = o.optString("documentationNote")
        )
    }
}

private fun JSONObject?.toScoreMap(): Map<String, Long> {
    if (this == null) return emptyMap()
    val map = mutableMapOf<String, Long>()
    keys().forEach { k -> map[k] = optLong(k) }
    return map
}

private fun JSONArray?.toAssessmentList(): List<MemberAssessment> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        MemberAssessment(
            id = o.optString("id"),
            memberId = o.optString("memberId"),
            date = o.optString("date"),
            periodLabel = o.optString("periodLabel"),
            characterScores = o.optJSONObject("characterScores").toScoreMap(),
            knowledgeScores = o.optJSONObject("knowledgeScores").toScoreMap(),
            skillScores = o.optJSONObject("skillScores").toScoreMap(),
            averageScore = o.optDouble("averageScore"),
            coachNotes = o.optString("coachNotes"),
            evaluatorName = o.optString("evaluatorName")
        )
    }
}

private fun JSONArray?.toAchievementList(): List<Achievement> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        Achievement(
            id = o.optString("id"),
            title = o.optString("title"),
            level = o.optString("level"),
            date = o.optString("date"),
            participantOrRegu = o.optString("participantOrRegu"),
            competitionCategory = o.optString("competitionCategory"),
            rank = o.optString("rank"),
            trophyCount = o.optLong("trophyCount", 1L).coerceAtLeast(1L),
            description = o.optString("description"),
            photoUri = o.optString("photoUri"),
            certificateNote = o.optString("certificateNote")
        )
    }
}

private fun JSONArray?.toInventoryList(): List<InventoryItem> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        InventoryItem(
            id = o.optString("id"),
            name = o.optString("name"),
            category = o.optString("category"),
            quantity = o.optLong("quantity"),
            availableQty = o.optLong("availableQty"),
            condition = o.optString("condition", "Baik"),
            purchaseDate = o.optString("purchaseDate"),
            storageLocation = o.optString("storageLocation"),
            notes = o.optString("notes")
        )
    }
}

private fun JSONArray?.toTxList(): List<InventoryTransaction> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        InventoryTransaction(
            id = o.optString("id"),
            itemId = o.optString("itemId"),
            itemName = o.optString("itemName"),
            txType = o.optString("txType", "MASUK"),
            quantity = o.optLong("quantity", 1L),
            borrowerOrNote = o.optString("borrowerOrNote"),
            date = o.optString("date")
        )
    }
}

private fun JSONArray?.toGalleryList(): List<GalleryPhoto> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        GalleryPhoto(
            id = o.optString("id"),
            title = o.optString("title"),
            date = o.optString("date"),
            description = o.optString("description"),
            category = o.optString("category"),
            photoUri = o.optString("photoUri"),
            presetKey = o.optString("presetKey", "activity")
        )
    }
}

private fun JSONArray?.toAnnouncementList(): List<Announcement> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        Announcement(
            id = o.optString("id"),
            title = o.optString("title"),
            body = o.optString("body"),
            author = o.optString("author"),
            date = o.optString("date"),
            pinned = o.optBoolean("pinned", false)
        )
    }
}

private fun BaristamaAppConfig.toJsonObject(): JSONObject = JSONObject().apply {
    put("appName", appName)
    put("appSubtitle", appSubtitle)
    put("schoolName", schoolName)
    put("gudepNumber", gudepNumber)
    put("kwarranName", kwarranName)
    put("reguPutraName", reguPutraName)
    put("reguPutriName", reguPutriName)
    put("tagline", tagline)
    put("heroBannerNote", heroBannerNote)
    put("customLogoUri", customLogoUri)
    put("customHeroBannerUri", customHeroBannerUri)
    put("customLearningImageUri", customLearningImageUri)
    put("customQuizImageUri", customQuizImageUri)
    put("customAgendaImageUri", customAgendaImageUri)
    put("customAchievementsImageUri", customAchievementsImageUri)
    put("customGalleryFallbackUri", customGalleryFallbackUri)
    put("themeColorKey", themeColorKey)
    put("themeMode", themeMode)
    put("studentAllowLearning", studentAllowLearning)
    put("studentAllowQuiz", studentAllowQuiz)
    put("studentAllowAgenda", studentAllowAgenda)
    put("studentAllowAssessment", studentAllowAssessment)
    put("studentAllowSkuSkk", studentAllowSkuSkk)
    put("studentAllowAchievements", studentAllowAchievements)
    put("studentAllowGallery", studentAllowGallery)
    put("studentAllowQrCard", studentAllowQrCard)
    put("learningCategories", JSONArray(resolvedLearningCategories))
    put("quizCategories", JSONArray(resolvedQuizCategories))
    put("agendaCategories", JSONArray(resolvedAgendaCategories))
    put("inventoryCategories", JSONArray(resolvedInventoryCategories))
    put("quizQuestionCounts", JSONArray(resolvedQuizQuestionCounts))
    put("appUpdateUrl", appUpdateUrl)
    put("latestAppVersionCode", latestAppVersionCode)
    put("latestAppVersionName", latestAppVersionName)
    put("appApkFileName", appApkFileName)
    put("appApkFileSizeBytes", appApkFileSizeBytes)
    put("appApkChunkCount", appApkChunkCount)
    put("appApkUpdateId", appApkUpdateId)
}

private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return List(length()) { i -> optString(i).trim() }.filter { it.isNotBlank() }
}

private fun JSONArray?.toLongList(): List<Long> {
    if (this == null) return emptyList()
    return List(length()) { i -> optLong(i, -1L) }.filter { it > 0L }
}

private fun JSONObject?.toAppConfig(): BaristamaAppConfig {
    if (this == null) return BaristamaAppConfig()
    return BaristamaAppConfig(
        appName = optString("appName", "Baristama").ifBlank { "Baristama" },
        appSubtitle = optString("appSubtitle", "Scout Management System").ifBlank { "Scout Management System" },
        schoolName = optString("schoolName", "SDN Kencana Indah 02").ifBlank { "SDN Kencana Indah 02" },
        gudepNumber = optString("gudepNumber", "22.119–22.120").ifBlank { "22.119–22.120" },
        kwarranName = optString("kwarranName", "Rancaekek").ifBlank { "Rancaekek" },
        reguPutraName = optString("reguPutraName", "Meong Congkok").ifBlank { "Meong Congkok" },
        reguPutriName = optString("reguPutriName", "Bougenville").ifBlank { "Bougenville" },
        tagline = optString("tagline", "Aktif, Kreatif, Berkarakter.").ifBlank { "Aktif, Kreatif, Berkarakter." },
        heroBannerNote = optString("heroBannerNote", ""),
        customLogoUri = optString("customLogoUri", ""),
        customHeroBannerUri = optString("customHeroBannerUri", ""),
        customLearningImageUri = optString("customLearningImageUri", ""),
        customQuizImageUri = optString("customQuizImageUri", ""),
        customAgendaImageUri = optString("customAgendaImageUri", ""),
        customAchievementsImageUri = optString("customAchievementsImageUri", ""),
        customGalleryFallbackUri = optString("customGalleryFallbackUri", ""),
        themeColorKey = optString("themeColorKey", "MERAH").ifBlank { "MERAH" },
        themeMode = optString("themeMode", "SYSTEM").ifBlank { "SYSTEM" },
        studentAllowLearning = optBoolean("studentAllowLearning", true),
        studentAllowQuiz = optBoolean("studentAllowQuiz", true),
        studentAllowAgenda = optBoolean("studentAllowAgenda", true),
        studentAllowAssessment = optBoolean("studentAllowAssessment", true),
        studentAllowSkuSkk = optBoolean("studentAllowSkuSkk", true),
        studentAllowAchievements = optBoolean("studentAllowAchievements", true),
        studentAllowGallery = optBoolean("studentAllowGallery", true),
        studentAllowQrCard = optBoolean("studentAllowQrCard", true),
        learningCategories = optJSONArray("learningCategories").toStringList(),
        quizCategories = optJSONArray("quizCategories").toStringList(),
        agendaCategories = optJSONArray("agendaCategories").toStringList(),
        inventoryCategories = optJSONArray("inventoryCategories").toStringList(),
        quizQuestionCounts = optJSONArray("quizQuestionCounts").toLongList(),
        appUpdateUrl = optString("appUpdateUrl", ""),
        latestAppVersionCode = optLong("latestAppVersionCode", 1L).coerceAtLeast(1L),
        latestAppVersionName = optString("latestAppVersionName", ""),
        appApkFileName = optString("appApkFileName", ""),
        appApkFileSizeBytes = optLong("appApkFileSizeBytes", 0L).coerceAtLeast(0L),
        appApkChunkCount = optLong("appApkChunkCount", 0L).coerceAtLeast(0L),
        appApkUpdateId = optString("appApkUpdateId", "")
    )
}

private fun JSONArray?.toSkuSkkItemList(): List<SkuSkkItem> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        SkuSkkItem(
            id = o.optString("id"),
            userId = o.optString("userId"),
            orderNo = o.optLong("orderNo", (i + 1).toLong()).coerceAtLeast(1L),
            pointTitle = o.optString("pointTitle"),
            category = SkuSkkItem.normalizeCategory(o.optString("category", "SKU Ramu")),
            materialNote = o.optString("materialNote"),
            pdfFileName = o.optString("pdfFileName"),
            pdfPageCount = o.optLong("pdfPageCount", 0L).coerceAtLeast(0L),
            pdfData = o.optString("pdfData"),
            pdfChunkCount = o.optLong("pdfChunkCount", 0L).coerceAtLeast(0L),
            localPdfPath = o.optString("localPdfPath")
        )
    }
}

private fun JSONArray?.toSkuSkkStatusList(): List<SkuSkkStatus> {
    if (this == null) return emptyList()
    return List(length()) { i ->
        val o = getJSONObject(i)
        SkuSkkStatus(
            id = o.optString("id"),
            userId = o.optString("userId"),
            memberId = o.optString("memberId"),
            itemId = o.optString("itemId"),
            passed = o.optBoolean("passed", false),
            evaluatorName = o.optString("evaluatorName")
        )
    }
}

private fun StaffAccount.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("userId", userId)
    put("username", username)
    put("pinCode", pinCode)
    put("fullName", fullName)
    put("role", role)
    put("linkedMemberId", linkedMemberId)
    put("active", active)
}

private fun ScoutMember.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("nia", nia)
    put("fullName", fullName)
    put("gender", gender)
    put("birthPlace", birthPlace)
    put("birthDate", birthDate)
    put("className", className)
    put("regu", regu)
    put("roleInRegu", roleInRegu)
    put("address", address)
    put("parentName", parentName)
    put("parentPhone", parentPhone)
    put("joinDate", joinDate)
    put("status", status)
    put("photoUri", photoUri)
    put("qrCode", qrCode)
}

private fun AttendanceSession.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("date", date)
    put("topic", topic)
    put("reguFilter", reguFilter)
    put("classFilter", classFilter)
    put("notes", notes)
    put("createdBy", createdBy)
}

private fun AttendanceRecord.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("sessionId", sessionId)
    put("memberId", memberId)
    put("date", date)
    put("status", status)
    put("note", note)
}

private fun LearningMaterial.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("title", title)
    put("category", category)
    put("description", description)
    put("objectives", objectives)
    put("content", content)
    put("videoUrl", videoUrl)
    put("pdfFileName", pdfFileName)
    put("pdfPageCount", pdfPageCount)
    put("pdfChunkCount", pdfChunkCount)
    if (pdfData.length <= 700_000) {
        put("pdfData", pdfData)
    }
    put("completed", completed)
    put("createdBy", createdBy)
}

private fun QuizQuestion.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("category", category)
    put("questionType", questionType)
    put("prompt", prompt)
    put("options", JSONArray(options))
    put("correctAnswer", correctAnswer)
    put("explanation", explanation)
    put("symbolHint", symbolHint)
    put("photoUri", photoUri)
}

private fun QuizAttempt.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("participantName", participantName)
    put("category", category)
    put("score", score)
    put("totalQuestions", totalQuestions)
    put("durationSeconds", durationSeconds)
}

private fun AgendaEvent.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("title", title)
    put("category", category)
    put("date", date)
    put("time", time)
    put("location", location)
    put("description", description)
    put("picName", picName)
    put("participants", participants)
    put("equipment", equipment)
    put("status", status)
    put("reminderEnabled", reminderEnabled)
    put("documentationNote", documentationNote)
}

private fun MemberAssessment.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("memberId", memberId)
    put("date", date)
    put("periodLabel", periodLabel)
    put("characterScores", JSONObject(characterScores))
    put("knowledgeScores", JSONObject(knowledgeScores))
    put("skillScores", JSONObject(skillScores))
    put("averageScore", averageScore)
    put("coachNotes", coachNotes)
    put("evaluatorName", evaluatorName)
}

private fun SkuSkkItem.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("userId", userId)
    put("orderNo", orderNo)
    put("pointTitle", pointTitle)
    put("category", category)
    put("materialNote", materialNote)
    put("pdfFileName", pdfFileName)
    put("pdfPageCount", pdfPageCount)
    put("pdfChunkCount", pdfChunkCount)
    if (pdfData.length <= 700_000) {
        put("pdfData", pdfData)
    }
    put("localPdfPath", localPdfPath)
}

private fun SkuSkkStatus.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("userId", userId)
    put("memberId", memberId)
    put("itemId", itemId)
    put("passed", passed)
    put("evaluatorName", evaluatorName)
}

private fun Achievement.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("title", title)
    put("level", level)
    put("date", date)
    put("participantOrRegu", participantOrRegu)
    put("competitionCategory", competitionCategory)
    put("rank", rank)
    put("trophyCount", trophyCount)
    put("description", description)
    put("photoUri", photoUri)
    put("certificateNote", certificateNote)
}

private fun InventoryItem.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("category", category)
    put("quantity", quantity)
    put("availableQty", availableQty)
    put("condition", condition)
    put("purchaseDate", purchaseDate)
    put("storageLocation", storageLocation)
    put("notes", notes)
}

private fun InventoryTransaction.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("itemId", itemId)
    put("itemName", itemName)
    put("txType", txType)
    put("quantity", quantity)
    put("borrowerOrNote", borrowerOrNote)
    put("date", date)
}

private fun GalleryPhoto.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("title", title)
    put("date", date)
    put("description", description)
    put("category", category)
    put("photoUri", photoUri)
    put("presetKey", presetKey)
}

private fun Announcement.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("title", title)
    put("body", body)
    put("author", author)
    put("date", date)
    put("pinned", pinned)
}
