package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppRole(val label: String, val badgeTitle: String) {
    ADMIN("Admin", "Administrator Sistem"),
    PEMBINA("Pembina", "Pembina Gugus Depan"),
    ANGGOTA("Anggota", "Anggota Pramuka");

    companion object {
        fun fromRaw(raw: String?): AppRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ANGGOTA
    }
}

enum class AttendanceStatus(val label: String) {
    HADIR("Hadir"),
    IZIN("Izin"),
    SAKIT("Sakit"),
    ALPA("Alpa");

    companion object {
        fun fromRaw(raw: String?): AttendanceStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: HADIR
    }
}

enum class NavMenu(val route: String, val title: String, val shortLabel: String) {
    DASHBOARD("dashboard", "Dashboard", "Beranda"),
    MEMBERS("members", "Data Anggota", "Anggota"),
    ATTENDANCE("attendance", "Absensi", "Absensi"),
    SCAN_ATTENDANCE("scan_attendance", "Scan Presensi", "Scan"),
    ANALYTICS("analytics", "Analitik Kehadiran", "Analitik"),
    LEARNING("learning", "Pusat Belajar", "Belajar"),
    QUIZ("quiz", "Kuis dan Evaluasi", "Kuis"),
    AGENDA("agenda", "Agenda Kegiatan", "Agenda"),
    ASSESSMENT("assessment", "Penilaian Anggota", "Penilaian"),
    SKU_SKK("sku_skk", "SKU & SKK", "SKU & SKK"),
    ACHIEVEMENTS("achievements", "Prestasi", "Prestasi"),
    ADMINISTRATION("administration", "Administrasi", "Admin"),
    INVENTORY("inventory", "Inventaris", "Inventaris"),
    GALLERY("gallery", "Galeri", "Galeri"),
    PROFILE("profile", "Profil Saya", "Profil"),
    SETTINGS("settings", "Pengaturan", "Pengaturan"),
    ABOUT("about", "Tentang Aplikasi", "Tentang")
}

@Keep
@IgnoreExtraProperties
data class UserWorkspace(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val workspaceInitialized: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StaffAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val pinCode: String = "",
    val fullName: String = "",
    val role: String = AppRole.ANGGOTA.name,
    val linkedMemberId: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val appRole: AppRole get() = AppRole.fromRaw(role)

    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("username", username.trim().filterNot { it.isWhitespace() }.removePrefix("@").take(60))
        put("pinCode", pinCode.trim().filter { it.isLetterOrDigit() }.take(20))
        put("fullName", fullName.trim().take(120))
        put("role", appRole.name)
        val cleanLinked = linkedMemberId.trim().take(128)
        if (cleanLinked.isNotBlank()) put("linkedMemberId", cleanLinked)
        put("active", active)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("username", username.trim().filterNot { it.isWhitespace() }.removePrefix("@").take(60))
        put("pinCode", pinCode.trim().filter { it.isLetterOrDigit() }.take(20))
        put("fullName", fullName.trim().take(120))
        put("role", appRole.name)
        put("linkedMemberId", linkedMemberId.trim().take(128))
        put("active", active)
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class ScoutMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val nia: String = "",
    val fullName: String = "",
    val gender: String = "Putra",
    val birthPlace: String = "",
    val birthDate: String = "",
    val className: String = "Kelas 5",
    val regu: String = "Meong Congkok",
    val roleInRegu: String = "Anggota",
    val address: String = "",
    val parentName: String = "",
    val parentPhone: String = "",
    val joinDate: String = "",
    val status: String = "Aktif",
    val photoUri: String = "",
    val qrCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isAlumni: Boolean
        get() = status.contains("Alumni", ignoreCase = true) || className.contains("Alumni", ignoreCase = true)

    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        val cleanGender = if (gender == "Putri") "Putri" else "Putra"
        val cleanNia = nia.trim().take(40)
        put("userId", uid)
        put("nia", cleanNia)
        put("fullName", fullName.trim().take(120))
        put("gender", cleanGender)
        put("birthPlace", birthPlace.trim().take(80))
        put("birthDate", birthDate.trim().take(40))
        put("className", className.trim().ifBlank { "Kelas 5" }.take(30))
        put("regu", regu.trim().ifBlank { if (cleanGender == "Putri") "Bougenville" else "Meong Congkok" }.take(80))
        put("roleInRegu", roleInRegu.trim().ifBlank { "Anggota" }.take(60))
        put("address", address.trim().take(300))
        put("parentName", parentName.trim().take(120))
        put("parentPhone", parentPhone.trim().take(30))
        put("joinDate", joinDate.trim().take(40))
        put("status", if (status in listOf("Aktif", "Tidak Aktif", "Alumni")) status else "Aktif")
        put("photoUri", photoUri.trim().let { if (it.length > 350_000) "" else it })
        put("qrCode", qrCode.trim().ifBlank { "BARISTAMA:$cleanNia" }.take(120))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        val cleanGender = if (gender == "Putri") "Putri" else "Putra"
        val cleanNia = nia.trim().take(40)
        put("nia", cleanNia)
        put("fullName", fullName.trim().take(120))
        put("gender", cleanGender)
        put("birthPlace", birthPlace.trim().take(80))
        put("birthDate", birthDate.trim().take(40))
        put("className", className.trim().ifBlank { "Kelas 5" }.take(30))
        put("regu", regu.trim().ifBlank { if (cleanGender == "Putri") "Bougenville" else "Meong Congkok" }.take(80))
        put("roleInRegu", roleInRegu.trim().ifBlank { "Anggota" }.take(60))
        put("address", address.trim().take(300))
        put("parentName", parentName.trim().take(120))
        put("parentPhone", parentPhone.trim().take(30))
        put("joinDate", joinDate.trim().take(40))
        put("status", if (status in listOf("Aktif", "Tidak Aktif", "Alumni")) status else "Aktif")
        put("photoUri", photoUri.trim().let { if (it.length > 350_000) "" else it })
        put("qrCode", qrCode.trim().ifBlank { "BARISTAMA:$cleanNia" }.take(120))
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toStudentBiodataUpdateMap(): Map<String, Any> = mapOf(
        "birthPlace" to birthPlace.trim().take(80),
        "birthDate" to birthDate.trim().take(40),
        "parentName" to parentName.trim().take(120),
        "parentPhone" to parentPhone.trim().take(30),
        "address" to address.trim().take(300),
        "photoUri" to photoUri.trim().let { if (it.length > 350_000) "" else it },
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class AttendanceSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val date: String = "",
    val topic: String = "",
    val reguFilter: String = "Semua",
    val classFilter: String = "Semua",
    val notes: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("date", date.trim().take(30))
        put("topic", topic.trim().ifBlank { "Latihan Rutin" }.take(160))
        put("reguFilter", reguFilter.trim().ifBlank { "Semua" }.take(60))
        put("classFilter", classFilter.trim().ifBlank { "Semua" }.take(40))
        put("notes", notes.trim().take(500))
        put("createdBy", createdBy.trim().ifBlank { "Pembina" }.take(120))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("date", date.trim().take(30))
        put("topic", topic.trim().ifBlank { "Latihan Rutin" }.take(160))
        put("reguFilter", reguFilter.trim().ifBlank { "Semua" }.take(60))
        put("classFilter", classFilter.trim().ifBlank { "Semua" }.take(40))
        put("notes", notes.trim().take(500))
        put("createdBy", createdBy.trim().ifBlank { "Pembina" }.take(120))
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val memberId: String = "",
    val date: String = "",
    val status: String = AttendanceStatus.HADIR.name,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val attendanceStatus: AttendanceStatus get() = AttendanceStatus.fromRaw(status)

    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("sessionId", sessionId.trim().take(128))
        put("memberId", memberId.trim().take(128))
        put("date", date.trim().take(30))
        put("status", attendanceStatus.name)
        put("note", note.trim().take(300))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("sessionId", sessionId.trim().take(128))
        put("memberId", memberId.trim().take(128))
        put("date", date.trim().take(30))
        put("status", attendanceStatus.name)
        put("note", note.trim().take(300))
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class LearningMaterial(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = "",
    val description: String = "",
    val objectives: String = "",
    val content: String = "",
    val videoUrl: String = "",
    val pdfFileName: String = "",
    val pdfPageCount: Long = 0L,
    val pdfData: String = "",
    val pdfChunkCount: Long = 0L,
    val completed: Boolean = false,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val hasPdf: Boolean
        get() = pdfFileName.isNotBlank() && (pdfData.isNotBlank() || pdfChunkCount > 0L)

    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("title", title.trim())
        put("category", category.trim())
        put("description", description.trim())
        put("objectives", objectives.trim())
        put("content", content.trim())
        if (videoUrl.isNotBlank()) put("videoUrl", videoUrl.trim())
        put("pdfFileName", pdfFileName.trim())
        put("pdfPageCount", pdfPageCount.coerceAtLeast(0L))
        put("pdfData", pdfData)
        put("pdfChunkCount", pdfChunkCount.coerceAtLeast(0L))
        put("completed", completed)
        put("createdBy", createdBy.trim().ifBlank { "Pembina" })
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("title", title.trim())
        put("category", category.trim())
        put("description", description.trim())
        put("objectives", objectives.trim())
        put("content", content.trim())
        put("videoUrl", videoUrl.trim())
        put("pdfFileName", pdfFileName.trim())
        put("pdfPageCount", pdfPageCount.coerceAtLeast(0L))
        put("pdfData", pdfData)
        put("pdfChunkCount", pdfChunkCount.coerceAtLeast(0L))
        put("completed", completed)
        put("createdBy", createdBy.trim().ifBlank { "Pembina" })
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class QuizQuestion(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "",
    val questionType: String = "Pilihan Ganda",
    val prompt: String = "",
    val options: List<String> = emptyList(),
    val correctAnswer: String = "",
    val explanation: String = "",
    val symbolHint: String = "",
    val photoUri: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("category", category.trim())
        put("questionType", questionType.trim())
        put("prompt", prompt.trim())
        put("options", options.take(6))
        put("correctAnswer", correctAnswer.trim())
        put("explanation", explanation.trim().ifBlank { "Jawaban benar: ${correctAnswer.trim()}" })
        if (symbolHint.isNotBlank()) put("symbolHint", symbolHint.trim())
        if (photoUri.isNotBlank()) put("photoUri", photoUri.trim())
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("category", category.trim())
        put("questionType", questionType.trim())
        put("prompt", prompt.trim())
        put("options", options.take(6))
        put("correctAnswer", correctAnswer.trim())
        put("explanation", explanation.trim().ifBlank { "Jawaban benar: ${correctAnswer.trim()}" })
        if (symbolHint.isNotBlank()) put("symbolHint", symbolHint.trim())
        put("photoUri", photoUri.trim())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class QuizAttempt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val participantName: String = "",
    val category: String = "",
    val score: Long = 0L,
    val totalQuestions: Long = 1L,
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "participantName" to participantName.trim(),
        "category" to category.trim(),
        "score" to score,
        "totalQuestions" to totalQuestions,
        "durationSeconds" to durationSeconds,
        "createdAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class AgendaEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = "Latihan rutin",
    val date: String = "",
    val time: String = "",
    val location: String = "",
    val description: String = "",
    val picName: String = "",
    val participants: String = "",
    val equipment: String = "",
    val status: String = "Terjadwal",
    val reminderEnabled: Boolean = true,
    val documentationNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("title", title.trim())
        put("category", category.trim())
        put("date", date.trim())
        put("time", time.trim())
        put("location", location.trim())
        put("description", description.trim())
        put("picName", picName.trim())
        put("participants", participants.trim())
        put("equipment", equipment.trim())
        put("status", status.trim())
        put("reminderEnabled", reminderEnabled)
        put("documentationNote", documentationNote.trim())
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("title", title.trim())
        put("category", category.trim())
        put("date", date.trim())
        put("time", time.trim())
        put("location", location.trim())
        put("description", description.trim())
        put("picName", picName.trim())
        put("participants", participants.trim())
        put("equipment", equipment.trim())
        put("status", status.trim())
        put("reminderEnabled", reminderEnabled)
        put("documentationNote", documentationNote.trim())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class MemberAssessment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val memberId: String = "",
    val date: String = "",
    val periodLabel: String = "",
    val characterScores: Map<String, Long> = emptyMap(),
    val knowledgeScores: Map<String, Long> = emptyMap(),
    val skillScores: Map<String, Long> = emptyMap(),
    val averageScore: Double = 0.0,
    val coachNotes: String = "",
    val evaluatorName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "memberId" to memberId.trim(),
        "date" to date.trim(),
        "periodLabel" to periodLabel.trim(),
        "characterScores" to characterScores,
        "knowledgeScores" to knowledgeScores,
        "skillScores" to skillScores,
        "averageScore" to averageScore,
        "coachNotes" to coachNotes.trim(),
        "evaluatorName" to evaluatorName.trim(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class Achievement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val level: String = "",
    val date: String = "",
    val participantOrRegu: String = "",
    val competitionCategory: String = "",
    val rank: String = "",
    val trophyCount: Long = 1L,
    val description: String = "",
    val photoUri: String = "",
    val certificateNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("title", title.trim())
        put("level", level.trim())
        put("date", date.trim())
        put("participantOrRegu", participantOrRegu.trim())
        put("competitionCategory", competitionCategory.trim())
        put("rank", rank.trim())
        put("trophyCount", trophyCount.coerceIn(1L, 50L))
        put("description", description.trim())
        put("photoUri", photoUri.trim())
        put("certificateNote", certificateNote.trim())
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("title", title.trim())
        put("level", level.trim())
        put("date", date.trim())
        put("participantOrRegu", participantOrRegu.trim())
        put("competitionCategory", competitionCategory.trim())
        put("rank", rank.trim())
        put("trophyCount", trophyCount.coerceIn(1L, 50L))
        put("description", description.trim())
        put("photoUri", photoUri.trim())
        put("certificateNote", certificateNote.trim())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "",
    val quantity: Long = 0L,
    val availableQty: Long = 0L,
    val condition: String = "Baik",
    val purchaseDate: String = "",
    val storageLocation: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to name.trim(),
        "category" to category.trim(),
        "quantity" to quantity,
        "availableQty" to availableQty.coerceIn(0L, quantity),
        "condition" to condition.trim(),
        "purchaseDate" to purchaseDate.trim(),
        "storageLocation" to storageLocation.trim(),
        "notes" to notes.trim(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.trim(),
        "category" to category.trim(),
        "quantity" to quantity,
        "availableQty" to availableQty.coerceIn(0L, quantity),
        "condition" to condition.trim(),
        "purchaseDate" to purchaseDate.trim(),
        "storageLocation" to storageLocation.trim(),
        "notes" to notes.trim(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class InventoryTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val txType: String = "MASUK",
    val quantity: Long = 1L,
    val borrowerOrNote: String = "",
    val date: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "itemId" to itemId.trim(),
        "itemName" to itemName.trim(),
        "txType" to txType,
        "quantity" to quantity.coerceAtLeast(1L),
        "borrowerOrNote" to borrowerOrNote.trim(),
        "date" to date.trim(),
        "createdAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class GalleryPhoto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val date: String = "",
    val description: String = "",
    val category: String = "",
    val photoUri: String = "",
    val presetKey: String = "activity",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("title", title.trim())
        put("date", date.trim())
        put("description", description.trim())
        put("category", category.trim())
        if (photoUri.isNotBlank()) put("photoUri", photoUri.trim())
        put("presetKey", presetKey.trim())
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("title", title.trim())
        put("date", date.trim())
        put("description", description.trim())
        put("category", category.trim())
        if (photoUri.isNotBlank()) put("photoUri", photoUri.trim())
        put("presetKey", presetKey.trim())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val author: String = "",
    val date: String = "",
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "title" to title.trim(),
        "body" to body.trim(),
        "author" to author.trim(),
        "date" to date.trim(),
        "pinned" to pinned,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "title" to title.trim(),
        "body" to body.trim(),
        "author" to author.trim(),
        "date" to date.trim(),
        "pinned" to pinned,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class SkuSkkItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderNo: Long = 1L,
    val pointTitle: String = "",
    val category: String = "SKU Ramu",
    val materialNote: String = "",
    val pdfFileName: String = "",
    val pdfPageCount: Long = 0L,
    val pdfData: String = "",
    val pdfChunkCount: Long = 0L,
    val localPdfPath: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val hasPdf: Boolean
        get() = pdfFileName.isNotBlank() &&
            (pdfData.isNotBlank() || pdfChunkCount > 0L || localPdfPath.isNotBlank())

    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("orderNo", orderNo.coerceIn(1L, 500L))
        put("pointTitle", pointTitle.trim().take(500))
        put("category", normalizeCategory(category))
        put("materialNote", materialNote.trim().take(500))
        put("pdfFileName", pdfFileName.trim().take(200))
        put("pdfPageCount", pdfPageCount.coerceIn(0L, 5000L))
        put("pdfData", pdfData)
        put("pdfChunkCount", pdfChunkCount.coerceIn(0L, 50L))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("orderNo", orderNo.coerceIn(1L, 500L))
        put("pointTitle", pointTitle.trim().take(500))
        put("category", normalizeCategory(category))
        put("materialNote", materialNote.trim().take(500))
        put("pdfFileName", pdfFileName.trim().take(200))
        put("pdfPageCount", pdfPageCount.coerceIn(0L, 5000L))
        put("pdfData", pdfData)
        put("pdfChunkCount", pdfChunkCount.coerceIn(0L, 50L))
        put("updatedAt", FieldValue.serverTimestamp())
    }

    companion object {
        val CATEGORY_TABS = listOf("SKU Ramu", "SKU Rakit", "SKK")

        fun normalizeCategory(raw: String): String = when {
            raw.equals("SKK", ignoreCase = true) -> "SKK"
            raw.equals("SKU Rakit", ignoreCase = true) || raw.equals("Rakit", ignoreCase = true) -> "SKU Rakit"
            else -> "SKU Ramu"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class SkuSkkStatus(
    @DocumentId val id: String = "",
    val userId: String = "",
    val memberId: String = "",
    val itemId: String = "",
    val passed: Boolean = false,
    val evaluatorName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("memberId", memberId.trim().take(128))
        put("itemId", itemId.trim().take(128))
        put("passed", passed)
        if (evaluatorName.isNotBlank()) put("evaluatorName", evaluatorName.trim().take(120))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("memberId", memberId.trim().take(128))
        put("itemId", itemId.trim().take(128))
        put("passed", passed)
        if (evaluatorName.isNotBlank()) put("evaluatorName", evaluatorName.trim().take(120))
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class UserPresence(
    @DocumentId val id: String = "",
    val userId: String = "",
    val memberId: String = "",
    val staffId: String = "",
    val fullName: String = "",
    val online: Boolean = false,
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isEffectivelyOnline(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!online) return false
        val tsMs = lastActiveAt?.toDate()?.time ?: updatedAt?.toDate()?.time ?: return false
        return (nowMs - tsMs) <= 75_000L
    }

    fun toWriteMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        if (memberId.isNotBlank()) put("memberId", memberId.trim().take(128))
        if (staffId.isNotBlank()) put("staffId", staffId.trim().take(128))
        put("fullName", fullName.trim().ifBlank { "Anggota" }.take(120))
        put("online", online)
        put("lastActiveAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        if (memberId.isNotBlank()) put("memberId", memberId.trim().take(128))
        if (staffId.isNotBlank()) put("staffId", staffId.trim().take(128))
        put("fullName", fullName.trim().ifBlank { "Anggota" }.take(120))
        put("online", online)
        put("lastActiveAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

enum class AppThemePalette(val key: String, val label: String) {
    MERAH("MERAH", "Merah Pramuka"),
    COKLAT("COKLAT", "Coklat Kwartir"),
    BIRU("BIRU", "Biru Samudra"),
    HIJAU("HIJAU", "Hijau Rimba"),
    UNGU("UNGU", "Ungu Kreatif");

    companion object {
        fun fromKey(key: String?): AppThemePalette =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: MERAH
    }
}

enum class AppThemeMode(val key: String, val label: String) {
    SYSTEM("SYSTEM", "Ikuti Sistem"),
    LIGHT("LIGHT", "Terang"),
    DARK("DARK", "Gelap");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: SYSTEM
    }
}

@Keep
@IgnoreExtraProperties
data class BaristamaAppConfig(
    @DocumentId val id: String = "main",
    val userId: String = "",
    val appName: String = "Baristama",
    val appSubtitle: String = "Scout Management System",
    val schoolName: String = "SDN Kencana Indah 02",
    val gudepNumber: String = "22.119–22.120",
    val kwarranName: String = "Rancaekek",
    val reguPutraName: String = "Meong Congkok",
    val reguPutriName: String = "Bougenville",
    val tagline: String = "Aktif, Kreatif, Berkarakter.",
    val heroBannerNote: String = "",
    val customLogoUri: String = "",
    val customHeroBannerUri: String = "",
    val customLearningImageUri: String = "",
    val customQuizImageUri: String = "",
    val customAgendaImageUri: String = "",
    val customAchievementsImageUri: String = "",
    val customGalleryFallbackUri: String = "",
    val themeColorKey: String = AppThemePalette.MERAH.key,
    val themeMode: String = AppThemeMode.SYSTEM.key,
    val studentAllowLearning: Boolean = true,
    val studentAllowQuiz: Boolean = true,
    val studentAllowAgenda: Boolean = true,
    val studentAllowAssessment: Boolean = true,
    val studentAllowSkuSkk: Boolean = true,
    val studentAllowAchievements: Boolean = true,
    val studentAllowGallery: Boolean = true,
    val studentAllowQrCard: Boolean = true,
    val learningCategories: List<String> = emptyList(),
    val quizCategories: List<String> = emptyList(),
    val agendaCategories: List<String> = emptyList(),
    val inventoryCategories: List<String> = emptyList(),
    val quizQuestionCounts: List<Long> = emptyList(),
    val appUpdateUrl: String = "",
    val latestAppVersionCode: Long = 1L,
    val latestAppVersionName: String = "",
    val appApkFileName: String = "",
    val appApkFileSizeBytes: Long = 0L,
    val appApkChunkCount: Long = 0L,
    val appApkUpdateId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedLearningCategories: List<String>
        get() = sanitizeCategoryList(learningCategories, DEFAULT_LEARNING_CATEGORIES)

    val resolvedQuizCategories: List<String>
        get() = sanitizeCategoryList(quizCategories, DEFAULT_QUIZ_CATEGORIES)

    val resolvedAgendaCategories: List<String>
        get() = sanitizeCategoryList(agendaCategories, DEFAULT_AGENDA_CATEGORIES)

    val resolvedInventoryCategories: List<String>
        get() = sanitizeCategoryList(inventoryCategories, DEFAULT_INVENTORY_CATEGORIES)

    val resolvedQuizQuestionCounts: List<Int>
        get() = sanitizeQuestionCounts(quizQuestionCounts)

    val normalizedUpdateUrl: String
        get() = appUpdateUrl.trim()

    val hasValidUpdateUrl: Boolean
        get() = normalizedUpdateUrl.startsWith("http://", ignoreCase = true) ||
            normalizedUpdateUrl.startsWith("https://", ignoreCase = true)

    val hasDirectApk: Boolean
        get() = appApkUpdateId.isNotBlank() && appApkChunkCount > 0L && appApkFileSizeBytes > 0L

    val hasAnyUpdateSource: Boolean
        get() = hasDirectApk || hasValidUpdateUrl

    fun isNewerThan(installedVersionCode: Int, installedVersionName: String): Boolean {
        if (!hasAnyUpdateSource) return false
        val installedCodeLong = installedVersionCode.toLong()
        if (latestAppVersionCode < installedCodeLong) return false
        if (latestAppVersionCode > installedCodeLong) return true
        val remoteName = latestAppVersionName.trim()
        return remoteName.isNotBlank() && remoteName != installedVersionName.trim()
    }

    fun toSaveMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("appName", appName.trim().ifBlank { "Baristama" })
        put("appSubtitle", appSubtitle.trim().ifBlank { "Scout Management System" })
        put("schoolName", schoolName.trim().ifBlank { "SDN Kencana Indah 02" })
        put("gudepNumber", gudepNumber.trim().ifBlank { "22.119–22.120" })
        put("kwarranName", kwarranName.trim().ifBlank { "Rancaekek" })
        put("reguPutraName", reguPutraName.trim().ifBlank { "Meong Congkok" })
        put("reguPutriName", reguPutriName.trim().ifBlank { "Bougenville" })
        put("tagline", tagline.trim().ifBlank { "Aktif, Kreatif, Berkarakter." })
        put("heroBannerNote", heroBannerNote.trim())
        put("customLogoUri", customLogoUri.trim())
        put("customHeroBannerUri", customHeroBannerUri.trim())
        put("customLearningImageUri", customLearningImageUri.trim())
        put("customQuizImageUri", customQuizImageUri.trim())
        put("customAgendaImageUri", customAgendaImageUri.trim())
        put("customAchievementsImageUri", customAchievementsImageUri.trim())
        put("customGalleryFallbackUri", customGalleryFallbackUri.trim())
        put("themeColorKey", AppThemePalette.fromKey(themeColorKey).key)
        put("themeMode", AppThemeMode.fromKey(themeMode).key)
        put("studentAllowLearning", studentAllowLearning)
        put("studentAllowQuiz", studentAllowQuiz)
        put("studentAllowAgenda", studentAllowAgenda)
        put("studentAllowAssessment", studentAllowAssessment)
        put("studentAllowSkuSkk", studentAllowSkuSkk)
        put("studentAllowAchievements", studentAllowAchievements)
        put("studentAllowGallery", studentAllowGallery)
        put("studentAllowQrCard", studentAllowQrCard)
        put("learningCategories", resolvedLearningCategories)
        put("quizCategories", resolvedQuizCategories)
        put("agendaCategories", resolvedAgendaCategories)
        put("inventoryCategories", resolvedInventoryCategories)
        put("quizQuestionCounts", resolvedQuizQuestionCounts.map { it.toLong() })
        put("appUpdateUrl", appUpdateUrl.trim().take(500))
        put("latestAppVersionCode", latestAppVersionCode.coerceIn(1L, 2_147_483_647L))
        put("latestAppVersionName", latestAppVersionName.trim().take(40))
        put("appApkFileName", appApkFileName.trim().take(120))
        put("appApkFileSizeBytes", appApkFileSizeBytes.coerceIn(0L, 540_000_000L))
        put("appApkChunkCount", appApkChunkCount.coerceIn(0L, 1200L))
        put("appApkUpdateId", appApkUpdateId.trim().take(80))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("appName", appName.trim().ifBlank { "Baristama" })
        put("appSubtitle", appSubtitle.trim().ifBlank { "Scout Management System" })
        put("schoolName", schoolName.trim().ifBlank { "SDN Kencana Indah 02" })
        put("gudepNumber", gudepNumber.trim().ifBlank { "22.119–22.120" })
        put("kwarranName", kwarranName.trim().ifBlank { "Rancaekek" })
        put("reguPutraName", reguPutraName.trim().ifBlank { "Meong Congkok" })
        put("reguPutriName", reguPutriName.trim().ifBlank { "Bougenville" })
        put("tagline", tagline.trim().ifBlank { "Aktif, Kreatif, Berkarakter." })
        put("heroBannerNote", heroBannerNote.trim())
        put("customLogoUri", customLogoUri.trim())
        put("customHeroBannerUri", customHeroBannerUri.trim())
        put("customLearningImageUri", customLearningImageUri.trim())
        put("customQuizImageUri", customQuizImageUri.trim())
        put("customAgendaImageUri", customAgendaImageUri.trim())
        put("customAchievementsImageUri", customAchievementsImageUri.trim())
        put("customGalleryFallbackUri", customGalleryFallbackUri.trim())
        put("themeColorKey", AppThemePalette.fromKey(themeColorKey).key)
        put("themeMode", AppThemeMode.fromKey(themeMode).key)
        put("studentAllowLearning", studentAllowLearning)
        put("studentAllowQuiz", studentAllowQuiz)
        put("studentAllowAgenda", studentAllowAgenda)
        put("studentAllowAssessment", studentAllowAssessment)
        put("studentAllowSkuSkk", studentAllowSkuSkk)
        put("studentAllowAchievements", studentAllowAchievements)
        put("studentAllowGallery", studentAllowGallery)
        put("studentAllowQrCard", studentAllowQrCard)
        put("learningCategories", resolvedLearningCategories)
        put("quizCategories", resolvedQuizCategories)
        put("agendaCategories", resolvedAgendaCategories)
        put("inventoryCategories", resolvedInventoryCategories)
        put("quizQuestionCounts", resolvedQuizQuestionCounts.map { it.toLong() })
        put("appUpdateUrl", appUpdateUrl.trim().take(500))
        put("latestAppVersionCode", latestAppVersionCode.coerceIn(1L, 2_147_483_647L))
        put("latestAppVersionName", latestAppVersionName.trim().take(40))
        put("appApkFileName", appApkFileName.trim().take(120))
        put("appApkFileSizeBytes", appApkFileSizeBytes.coerceIn(0L, 540_000_000L))
        put("appApkChunkCount", appApkChunkCount.coerceIn(0L, 1200L))
        put("appApkUpdateId", appApkUpdateId.trim().take(80))
        put("updatedAt", FieldValue.serverTimestamp())
    }

    companion object {
        val DEFAULT_LEARNING_CATEGORIES = listOf(
            "A. Pengetahuan Kepramukaan",
            "B. Keterampilan Kepramukaan",
            "C. Pengetahuan Umum",
            "D. Kesehatan dan Keselamatan",
            "E. Pendidikan Karakter"
        )

        val DEFAULT_QUIZ_CATEGORIES = listOf(
            "Pengetahuan kepramukaan",
            "Semaphore",
            "Morse",
            "Tali-temali",
            "PBB",
            "Kesehatan",
            "Wawasan kebangsaan",
            "Pengetahuan umum"
        )

        val DEFAULT_AGENDA_CATEGORIES = listOf(
            "Latihan rutin",
            "Perkemahan",
            "Jambore",
            "Lomba tingkat",
            "Kegiatan sosial",
            "Seleksi regu",
            "Pelantikan",
            "Kegiatan kwartir",
            "Kegiatan basis"
        )

        val DEFAULT_INVENTORY_CATEGORIES = listOf(
            "Perlengkapan perkemahan",
            "Perlengkapan latihan",
            "Perlengkapan upacara",
            "Peralatan P3K",
            "Perlengkapan administrasi"
        )

        val DEFAULT_QUIZ_QUESTION_COUNTS = listOf(5, 8, 12)

        fun sanitizeCategoryList(raw: List<String>, fallback: List<String>): List<String> {
            val cleaned = raw.map { it.trim() }
                .filter { it.length >= 2 }
                .distinctBy { it.lowercase() }
                .take(20)
            return cleaned.ifEmpty { fallback }
        }

        fun sanitizeQuestionCounts(raw: List<Long>): List<Int> {
            val cleaned = raw.map { it.toInt() }
                .filter { it in 1..100 }
                .distinct()
                .sorted()
                .take(10)
            return cleaned.ifEmpty { DEFAULT_QUIZ_QUESTION_COUNTS }
        }
    }
}
