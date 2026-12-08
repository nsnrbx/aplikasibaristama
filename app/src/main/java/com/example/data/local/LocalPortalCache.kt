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

data class SavedLoginPrefs(
    val rememberLogin: Boolean = true,
    val savedUsername: String = "",
    val savedPinCode: String = "",
    val savedHostUserId: String = "",
    val autoRestorePinSession: Boolean = false
)

class LocalPortalCache(context: Context) {
    private val cacheFile = File(context.applicationContext.filesDir, "baristama_portal_cache.json")
    private val savedLoginFile = File(context.applicationContext.filesDir, "baristama_saved_login.json")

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

    fun save(snapshot: CachedPortalSnapshot) {
        runCatching {
            val root = JSONObject().apply {
                put("hostUserId", snapshot.hostUserId)
                put("hostAdminName", snapshot.hostAdminName)
                put("staffAccounts", JSONArray().apply {
                    snapshot.staffAccounts.forEach { s ->
                        put(JSONObject().apply {
                            put("id", s.id)
                            put("userId", s.userId)
                            put("username", s.username)
                            put("pinCode", s.pinCode)
                            put("fullName", s.fullName)
                            put("role", s.role)
                            put("linkedMemberId", s.linkedMemberId)
                            put("active", s.active)
                        })
                    }
                })
                put("members", JSONArray().apply {
                    snapshot.members.forEach { m ->
                        put(JSONObject().apply {
                            put("id", m.id)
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
                            put("photoUri", m.photoUri)
                            put("qrCode", m.qrCode)
                        })
                    }
                })
                put("sessions", JSONArray().apply {
                    snapshot.sessions.forEach { s ->
                        put(JSONObject().apply {
                            put("id", s.id)
                            put("date", s.date)
                            put("topic", s.topic)
                            put("reguFilter", s.reguFilter)
                            put("classFilter", s.classFilter)
                            put("notes", s.notes)
                            put("createdBy", s.createdBy)
                        })
                    }
                })
                put("records", JSONArray().apply {
                    snapshot.records.forEach { r ->
                        put(JSONObject().apply {
                            put("id", r.id)
                            put("sessionId", r.sessionId)
                            put("memberId", r.memberId)
                            put("date", r.date)
                            put("status", r.status)
                            put("note", r.note)
                        })
                    }
                })
                put("materials", JSONArray().apply {
                    snapshot.materials.forEach { m ->
                        put(JSONObject().apply {
                            put("id", m.id)
                            put("title", m.title)
                            put("category", m.category)
                            put("description", m.description)
                            put("objectives", m.objectives)
                            put("content", m.content)
                            put("videoUrl", m.videoUrl)
                            put("pdfFileName", m.pdfFileName)
                            put("pdfPageCount", m.pdfPageCount)
                            put("pdfChunkCount", m.pdfChunkCount)
                            if (m.pdfData.length <= 700_000) {
                                put("pdfData", m.pdfData)
                            }
                            put("completed", m.completed)
                            put("createdBy", m.createdBy)
                        })
                    }
                })
                put("quizQuestions", JSONArray().apply {
                    snapshot.quizQuestions.forEach { q ->
                        put(JSONObject().apply {
                            put("id", q.id)
                            put("category", q.category)
                            put("questionType", q.questionType)
                            put("prompt", q.prompt)
                            put("options", JSONArray(q.options))
                            put("correctAnswer", q.correctAnswer)
                            put("explanation", q.explanation)
                            put("symbolHint", q.symbolHint)
                            put("photoUri", q.photoUri)
                        })
                    }
                })
                put("quizAttempts", JSONArray().apply {
                    snapshot.quizAttempts.forEach { a ->
                        put(JSONObject().apply {
                            put("id", a.id)
                            put("participantName", a.participantName)
                            put("category", a.category)
                            put("score", a.score)
                            put("totalQuestions", a.totalQuestions)
                            put("durationSeconds", a.durationSeconds)
                        })
                    }
                })
                put("agendaEvents", JSONArray().apply {
                    snapshot.agendaEvents.forEach { e ->
                        put(JSONObject().apply {
                            put("id", e.id)
                            put("title", e.title)
                            put("category", e.category)
                            put("date", e.date)
                            put("time", e.time)
                            put("location", e.location)
                            put("description", e.description)
                            put("picName", e.picName)
                            put("participants", e.participants)
                            put("equipment", e.equipment)
                            put("status", e.status)
                            put("reminderEnabled", e.reminderEnabled)
                            put("documentationNote", e.documentationNote)
                        })
                    }
                })
                put("assessments", JSONArray().apply {
                    snapshot.assessments.forEach { a ->
                        put(JSONObject().apply {
                            put("id", a.id)
                            put("memberId", a.memberId)
                            put("date", a.date)
                            put("periodLabel", a.periodLabel)
                            put("characterScores", JSONObject(a.characterScores))
                            put("knowledgeScores", JSONObject(a.knowledgeScores))
                            put("skillScores", JSONObject(a.skillScores))
                            put("averageScore", a.averageScore)
                            put("coachNotes", a.coachNotes)
                            put("evaluatorName", a.evaluatorName)
                        })
                    }
                })
                put("skuSkkItems", JSONArray().apply {
                    snapshot.skuSkkItems.forEach { s ->
                        put(JSONObject().apply {
                            put("id", s.id)
                            put("userId", s.userId)
                            put("orderNo", s.orderNo)
                            put("pointTitle", s.pointTitle)
                            put("category", s.category)
                        })
                    }
                })
                put("skuSkkStatuses", JSONArray().apply {
                    snapshot.skuSkkStatuses.forEach { st ->
                        put(JSONObject().apply {
                            put("id", st.id)
                            put("userId", st.userId)
                            put("memberId", st.memberId)
                            put("itemId", st.itemId)
                            put("passed", st.passed)
                            put("evaluatorName", st.evaluatorName)
                        })
                    }
                })
                put("achievements", JSONArray().apply {
                    snapshot.achievements.forEach { a ->
                        put(JSONObject().apply {
                            put("id", a.id)
                            put("title", a.title)
                            put("level", a.level)
                            put("date", a.date)
                            put("participantOrRegu", a.participantOrRegu)
                            put("competitionCategory", a.competitionCategory)
                            put("rank", a.rank)
                            put("trophyCount", a.trophyCount)
                            put("description", a.description)
                            put("photoUri", a.photoUri)
                            put("certificateNote", a.certificateNote)
                        })
                    }
                })
                put("inventoryItems", JSONArray().apply {
                    snapshot.inventoryItems.forEach { i ->
                        put(JSONObject().apply {
                            put("id", i.id)
                            put("name", i.name)
                            put("category", i.category)
                            put("quantity", i.quantity)
                            put("availableQty", i.availableQty)
                            put("condition", i.condition)
                            put("purchaseDate", i.purchaseDate)
                            put("storageLocation", i.storageLocation)
                            put("notes", i.notes)
                        })
                    }
                })
                put("inventoryTransactions", JSONArray().apply {
                    snapshot.inventoryTransactions.forEach { t ->
                        put(JSONObject().apply {
                            put("id", t.id)
                            put("itemId", t.itemId)
                            put("itemName", t.itemName)
                            put("txType", t.txType)
                            put("quantity", t.quantity)
                            put("borrowerOrNote", t.borrowerOrNote)
                            put("date", t.date)
                        })
                    }
                })
                put("galleryPhotos", JSONArray().apply {
                    snapshot.galleryPhotos.forEach { g ->
                        put(JSONObject().apply {
                            put("id", g.id)
                            put("title", g.title)
                            put("date", g.date)
                            put("description", g.description)
                            put("category", g.category)
                            put("photoUri", g.photoUri)
                            put("presetKey", g.presetKey)
                        })
                    }
                })
                put("announcements", JSONArray().apply {
                    snapshot.announcements.forEach { n ->
                        put(JSONObject().apply {
                            put("id", n.id)
                            put("title", n.title)
                            put("body", n.body)
                            put("author", n.author)
                            put("date", n.date)
                            put("pinned", n.pinned)
                        })
                    }
                })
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
            category = o.optString("category", "SKU").ifBlank { "SKU" }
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
