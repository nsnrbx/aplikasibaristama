package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppRole
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.AttendanceStatus
import com.example.data.model.UserPresence
import com.example.ui.components.AttendanceStatusPill
import com.example.ui.components.BaristamaSegmentedTabs
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.PillTabItem
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.theme.StatusAlpa
import com.example.ui.theme.StatusHadir
import com.example.ui.theme.StatusHadirContainer
import com.example.ui.theme.StatusIzin
import com.example.ui.theme.StatusSakit
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.AdminPrintableQrDialog
import com.example.util.DateUtils
import com.example.util.ExportUtils
import com.example.util.buildAttendanceSessionQrPayload
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceScreen(viewModel: BaristamaViewModel) {
    val context = LocalContext.current
    val appConfig = LocalBaristamaConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val recordsState by viewModel.recordsState.collectAsStateWithLifecycle()
    val presenceState by viewModel.presenceState.collectAsStateWithLifecycle()
    val staffAccountsState by viewModel.staffAccountsState.collectAsStateWithLifecycle()

    val isAdminOnly = activeRole == AppRole.ADMIN && !viewModel.isMemberPinSession
    val canEdit = activeRole != AppRole.ANGGOTA && !viewModel.isMemberPinSession
    if (!canEdit) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            EmptyStatePanel(
                icon = Icons.Rounded.Lock,
                title = "Fitur Khusus Admin & Pembina",
                subtitle = "Pemantauan dan pengelolaan absensi hanya dapat diakses oleh Admin atau Pembina."
            )
        }
        return
    }

    var presenceNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isAdminOnly) {
        if (!isAdminOnly) return@LaunchedEffect
        while (true) {
            presenceNowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val allRoster = (membersState as? UiState.Success)?.data.orEmpty()
    val allMembersById = remember(allRoster) { allRoster.associateBy { it.id } }
    val members = remember(allRoster) {
        allRoster
            .filter { !it.isAlumni && it.status == "Aktif" }
            .sortedBy { it.nia }
    }
    val presenceRecords = (presenceState as? UiState.Success)?.data.orEmpty()
    val staffAccounts = (staffAccountsState as? UiState.Success)?.data.orEmpty()
    val staffIdsByMemberId = remember(staffAccounts) {
        staffAccounts
            .filter { it.linkedMemberId.isNotBlank() && it.id.isNotBlank() }
            .groupBy { it.linkedMemberId }
            .mapValues { (_, list) -> list.map { it.id }.toSet() }
    }
    val memberOnlineMap = remember(members, presenceRecords, staffIdsByMemberId, presenceNowMs, isAdminOnly) {
        if (!isAdminOnly) {
            emptyMap()
        } else {
            members.associate { m ->
                val linkedStaffIds = staffIdsByMemberId[m.id].orEmpty()
                val matching = presenceRecords.filter { p ->
                    p.memberId == m.id ||
                        p.id == m.id ||
                        (p.staffId.isNotBlank() && p.staffId in linkedStaffIds)
                }
                val latest = matching.maxByOrNull { p ->
                    p.lastActiveAt?.toDate()?.time ?: p.updatedAt?.toDate()?.time ?: 0L
                }
                m.id to (latest?.isEffectivelyOnline(presenceNowMs) == true)
            }
        }
    }
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
        .sortedByDescending { DateUtils.toSortableKey(it.date) }
    val allRecords = (recordsState as? UiState.Success)?.data.orEmpty()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Absensi & QR Live, 1 = Riwayat Sesi
    var editingSessionId by remember { mutableStateOf("") }
    var customSessionCode by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(DateUtils.todayDdMmYyyy()) }
    var topic by remember(appConfig.appName) { mutableStateOf("Latihan Rutin ${appConfig.appName}") }
    var reguFilter by remember { mutableStateOf("Semua") }
    var classFilter by remember { mutableStateOf("Semua") }
    var memberSearchQuery by remember { mutableStateOf("") }
    var showQuickManualDialog by remember { mutableStateOf(false) }
    var qrSessionForDialog by remember { mutableStateOf<AttendanceSession?>(null) }
    var pendingDeleteSession by remember { mutableStateOf<AttendanceSession?>(null) }
    var showClearAllAttendanceConfirm by remember { mutableStateOf(false) }

    val draftStatuses = remember { mutableStateMapOf<String, AttendanceStatus>() }
    val draftNotes = remember { mutableStateMapOf<String, String>() }

    // Default seluruh anggota dimulai dari status HADIR
    LaunchedEffect(members) {
        members.forEach { m ->
            if (!draftStatuses.containsKey(m.id)) {
                draftStatuses[m.id] = AttendanceStatus.HADIR
            }
        }
    }

    // Sinkronisasi otomatis presensi masuk (QR atau sesi yang sedang diedit) ke draft
    LaunchedEffect(allRecords, editingSessionId, date, topic, sessions) {
        val targetDate = DateUtils.formatDdMmYyyy(date)
        val cleanTopic = topic.trim()
        val matchedSessionId = editingSessionId.ifBlank {
            sessions.firstOrNull {
                DateUtils.formatDdMmYyyy(it.date) == targetDate &&
                    it.topic.equals(cleanTopic, ignoreCase = true)
            }?.id.orEmpty()
        }
        val matchingRecords = if (matchedSessionId.isNotBlank()) {
            allRecords.filter { it.sessionId == matchedSessionId }
        } else {
            allRecords.filter {
                DateUtils.formatDdMmYyyy(it.date) == targetDate &&
                    it.note.contains("Scan QR", ignoreCase = true)
            }
        }
        matchingRecords.forEach { rec ->
            draftStatuses[rec.memberId] = rec.attendanceStatus
            if (rec.note.isNotBlank()) {
                draftNotes[rec.memberId] = rec.note
            }
        }
    }

    val reguChoices = remember(appConfig.reguPutraName, appConfig.reguPutriName) {
        listOf("Semua", appConfig.reguPutraName, appConfig.reguPutriName).distinct()
    }

    val filteredMembers = remember(members, reguFilter, classFilter, appConfig) {
        members.filter { m ->
            val matchRegu = when (reguFilter) {
                "Semua" -> true
                appConfig.reguPutraName -> m.regu.equals(appConfig.reguPutraName, ignoreCase = true) || m.gender == "Putra"
                appConfig.reguPutriName -> m.regu.equals(appConfig.reguPutriName, ignoreCase = true) || m.gender == "Putri"
                else -> m.regu.equals(reguFilter, ignoreCase = true)
            }
            matchRegu && (classFilter == "Semua" || m.className == classFilter)
        }
    }

    val visibleMembers = remember(filteredMembers, memberSearchQuery) {
        val q = memberSearchQuery.trim()
        if (q.isBlank()) {
            filteredMembers
        } else {
            filteredMembers.filter { m ->
                m.fullName.contains(q, ignoreCase = true) ||
                    m.nia.contains(q, ignoreCase = true) ||
                    m.regu.contains(q, ignoreCase = true)
            }
        }
    }

    val liveQrRecords = remember(allRecords, editingSessionId, date, sessions, allMembersById) {
        val targetDate = DateUtils.formatDdMmYyyy(date)
        val matchedSessionId = editingSessionId.ifBlank {
            sessions.firstOrNull { DateUtils.formatDdMmYyyy(it.date) == targetDate }?.id.orEmpty()
        }
        allRecords.filter { rec ->
            val matchSession = if (matchedSessionId.isNotBlank()) {
                rec.sessionId == matchedSessionId
            } else {
                DateUtils.formatDdMmYyyy(rec.date) == targetDate
            }
            matchSession &&
                rec.attendanceStatus == AttendanceStatus.HADIR &&
                rec.memberId in allMembersById
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        uri?.let {
            val formattedDate = DateUtils.formatDdMmYyyy(date)
            val headers = listOf("Tanggal", "NIA", "Nama", "Regu", "Kelas", "Status", "Catatan")
            val rows = filteredMembers.map { m ->
                val st = draftStatuses[m.id] ?: AttendanceStatus.HADIR
                val note = draftNotes[m.id].orEmpty()
                listOf(formattedDate, m.nia, m.fullName, m.regu, m.className, st.label, note)
            }
            ExportUtils.writeCsvReport(context, it, headers, rows)
                .onSuccess { viewModel.showMessage("Rekap absensi CSV berhasil disimpan") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor CSV: ${e.localizedMessage}") }
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        uri?.let {
            val formattedDate = DateUtils.formatDdMmYyyy(date)
            val headers = listOf("NIA", "Nama", "Regu", "Status", "Catatan")
            val rows = filteredMembers.map { m ->
                val st = draftStatuses[m.id] ?: AttendanceStatus.HADIR
                listOf(m.nia, m.fullName, m.regu, st.label, draftNotes[m.id].orEmpty())
            }
            ExportUtils.writePdfReport(
                context = context,
                uri = it,
                title = "Laporan Absensi Latihan ${appConfig.appName}",
                subtitle = "$formattedDate • $topic • ${appConfig.schoolName}",
                headers = headers,
                rows = rows
            )
                .onSuccess { viewModel.showMessage("Laporan PDF absensi berhasil disimpan") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor PDF: ${e.localizedMessage}") }
        }
    }

    val exportQrPosterPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        val ses = qrSessionForDialog ?: return@rememberLauncherForActivityResult
        uri?.let {
            val payload = buildAttendanceSessionQrPayload(viewModel.currentUserId, ses)
            ExportUtils.writeAttendanceQrPosterPdf(
                context = context,
                uri = it,
                appName = appConfig.appName,
                schoolName = appConfig.schoolName,
                gudepNumber = appConfig.gudepNumber,
                kwarranName = appConfig.kwarranName,
                sessionTitle = ses.topic,
                sessionDate = DateUtils.formatDdMmYyyy(ses.date),
                sessionFilterLabel = "${ses.reguFilter} • ${ses.classFilter}",
                sessionCode = ses.id,
                qrContent = payload
            )
                .onSuccess { viewModel.showMessage("Poster QR Absensi PDF siap dicetak!") }
                .onFailure { e -> viewModel.showMessage("Gagal menyimpan poster QR: ${e.localizedMessage}") }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BaristamaSegmentedTabs(
            tabs = listOf(
                PillTabItem(
                    label = if (editingSessionId.isBlank()) "Catat Absensi" else "Edit Sesi",
                    icon = Icons.Rounded.FactCheck,
                    testTag = "attendance_entry_tab"
                ),
                PillTabItem(
                    label = "Riwayat (${sessions.size})",
                    icon = Icons.Rounded.History,
                    testTag = "attendance_history_tab"
                )
            ),
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                fadeIn(tween(240)) togetherWith fadeOut(tween(160))
            },
            label = "attendance_tab_fade"
        ) { currentTab ->
        if (currentTab == 0) {
            val hadirCount = filteredMembers.count { (draftStatuses[it.id] ?: AttendanceStatus.HADIR) == AttendanceStatus.HADIR }
            val izinCount = filteredMembers.count { (draftStatuses[it.id] ?: AttendanceStatus.HADIR) == AttendanceStatus.IZIN }
            val sakitCount = filteredMembers.count { (draftStatuses[it.id] ?: AttendanceStatus.HADIR) == AttendanceStatus.SAKIT }
            val alpaCount = filteredMembers.count { (draftStatuses[it.id] ?: AttendanceStatus.HADIR) == AttendanceStatus.ALPA }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    FadeInBlock {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (editingSessionId.isBlank()) "Form Absensi Latihan" else "Mengedit Sesi Tersimpan",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (editingSessionId.isBlank()) MaterialTheme.colorScheme.onSurface else primaryColor
                                )
                                TextButton(
                                    onClick = {
                                        editingSessionId = ""
                                        customSessionCode = ""
                                        filteredMembers.forEach { m ->
                                            draftStatuses[m.id] = AttendanceStatus.HADIR
                                            draftNotes[m.id] = ""
                                        }
                                        viewModel.showMessage("Form absensi direset ke Hadir")
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reset", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            OutlinedTextField(
                                value = date,
                                onValueChange = { date = it },
                                label = { Text("Tanggal Latihan (DD-MM-YYYY)") },
                                placeholder = { Text("Contoh: ${DateUtils.todayDdMmYyyy()}") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = topic,
                                onValueChange = { topic = it },
                                label = { Text("Materi Latihan") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = customSessionCode,
                                onValueChange = { customSessionCode = viewModel.sanitizeSessionCode(it) },
                                label = { Text("Kode Sesi Manual (Opsional / Bisa Disunting)") },
                                placeholder = { Text("Contoh: LATIHAN-SABTU-1") },
                                supportingText = {
                                    val tooShort = customSessionCode.isNotBlank() && customSessionCode.length < 3
                                    Text(
                                        text = if (tooShort) {
                                            "Minimal 3 karakter agar kode sesi valid."
                                        } else {
                                            "Tentukan kode sendiri (min. 3 huruf/angka, '-' atau '_') atau kosongkan agar dibuat otomatis."
                                        },
                                        color = if (tooShort) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                },
                                isError = customSessionCode.isNotBlank() && customSessionCode.length < 3,
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("attendance_custom_session_code_input")
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                reguChoices.forEach { r ->
                                    FilterChip(selected = reguFilter == r, onClick = { reguFilter = r }, label = { Text(r) })
                                }
                                listOf("Kelas 4", "Kelas 5", "Kelas 6").forEach { c ->
                                    FilterChip(
                                        selected = classFilter == c,
                                        onClick = { classFilter = if (classFilter == c) "Semua" else c },
                                        label = { Text(c) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        filteredMembers.forEach { m -> draftStatuses[m.id] = AttendanceStatus.HADIR }
                                        viewModel.showMessage("Semua anggota ditandai Hadir")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("mark_all_present_button")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Semua Hadir", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        filteredMembers.forEach { m -> draftStatuses[m.id] = AttendanceStatus.ALPA }
                                        viewModel.showMessage("Semua anggota diatur ALPA")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("mark_all_alpa_button")
                                ) {
                                    Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Semua Alpa", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        val formattedDate = DateUtils.formatDdMmYyyy(date.ifBlank { DateUtils.todayDdMmYyyy() })
                                        val cleanTopic = topic.trim().ifBlank { "Latihan Rutin ${appConfig.appName}" }
                                        date = formattedDate
                                        topic = cleanTopic
                                        val effectiveSessionId = editingSessionId.ifBlank {
                                            sessions.firstOrNull {
                                                DateUtils.formatDdMmYyyy(it.date) == formattedDate &&
                                                    it.topic.equals(cleanTopic, ignoreCase = true)
                                            }?.id.orEmpty()
                                        }
                                        val session = AttendanceSession(
                                            id = effectiveSessionId,
                                            date = formattedDate,
                                            topic = cleanTopic,
                                            reguFilter = reguFilter,
                                            classFilter = classFilter,
                                            createdBy = viewModel.activePortalName.value
                                        )
                                        val records = filteredMembers.map { m ->
                                            val existingId = if (effectiveSessionId.isNotBlank()) "${effectiveSessionId}_${m.id}" else ""
                                            AttendanceRecord(
                                                id = existingId,
                                                sessionId = effectiveSessionId,
                                                memberId = m.id,
                                                date = formattedDate,
                                                status = (draftStatuses[m.id] ?: AttendanceStatus.HADIR).name,
                                                note = draftNotes[m.id].orEmpty()
                                            )
                                        }
                                        viewModel.saveAttendanceSession(session, records, customSessionCode)
                                        editingSessionId = ""
                                        customSessionCode = ""
                                    },
                                    enabled = filteredMembers.isNotEmpty() &&
                                        topic.trim().length >= 2 &&
                                        (customSessionCode.isBlank() || customSessionCode.length >= 3),
                                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("save_attendance_button")
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Simpan Absensi", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { exportPdfLauncher.launch("Rekap_Absensi_${DateUtils.formatDdMmYyyy(date)}.pdf") },
                                    enabled = filteredMembers.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Unduh Rekap PDF")
                                }
                                OutlinedButton(
                                    onClick = { exportCsvLauncher.launch("Rekap_Absensi_${DateUtils.formatDdMmYyyy(date)}.csv") },
                                    enabled = filteredMembers.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Unduh Rekap Excel")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showQuickManualDialog = true },
                                    enabled = members.isNotEmpty() && topic.trim().length >= 2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("open_manual_attendance_dialog_button")
                                ) {
                                    Icon(Icons.Rounded.HowToReg, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Input Cepat", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val normalizedDate = DateUtils.formatDdMmYyyy(date.ifBlank { DateUtils.todayDdMmYyyy() })
                                        date = normalizedDate
                                        val sesDraft = AttendanceSession(
                                            id = editingSessionId,
                                            date = normalizedDate,
                                            topic = topic.trim().ifBlank { "Latihan Rutin ${appConfig.appName}" },
                                            reguFilter = reguFilter,
                                            classFilter = classFilter,
                                            createdBy = viewModel.activePortalName.value
                                        )
                                        viewModel.createOrGetAttendanceSessionForQr(sesDraft, customSessionCode) { readySession ->
                                            editingSessionId = readySession.id
                                            customSessionCode = readySession.id
                                            qrSessionForDialog = readySession
                                        }
                                    },
                                    enabled = topic.trim().length >= 2 &&
                                        (customSessionCode.isBlank() || customSessionCode.length >= 3),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("generate_printable_qr_button")
                                ) {
                                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("QR Absensi", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    }
                }

                // Ringkasan Kehadiran & Pantau Scan QR Masuk
                item {
                    FadeInBlock(delayMillis = 40) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = StatusHadirContainer.copy(alpha = 0.42f)),
                            border = BorderStroke(1.dp, StatusHadir.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = StatusHadir.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Sensors, contentDescription = null, tint = StatusHadir, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Ringkasan Presensi Aktif",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Hadir $hadirCount • Izin $izinCount • Sakit $sakitCount • Alpa $alpaCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isAdminOnly && filteredMembers.isNotEmpty()) {
                                        val onlineCount = filteredMembers.count { memberOnlineMap[it.id] == true }
                                        val offlineCount = filteredMembers.size - onlineCount
                                        Text(
                                            text = "Status Pengguna: $onlineCount Online • $offlineCount Offline",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (onlineCount > 0) StatusHadir else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Surface(color = StatusHadir, shape = RoundedCornerShape(999.dp)) {
                                    Text(
                                        text = "$hadirCount/${filteredMembers.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (liveQrRecords.isNotEmpty()) {
                                val memberLookup = members.associateBy { it.id }
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    liveQrRecords.forEach { rec ->
                                        val studentName = memberLookup[rec.memberId]?.fullName
                                            ?: rec.note.removePrefix("Hadir via Scan QR").trim(' ', '(', ')').ifBlank { "Anggota" }
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(1.dp, StatusHadir.copy(alpha = 0.4f))
                                        ) {
                                            Text(
                                                text = "✓ $studentName",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = StatusHadir,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }

                if (filteredMembers.isNotEmpty()) {
                    item {
                        FadeInBlock(delayMillis = 60) {
                            OutlinedTextField(
                                value = memberSearchQuery,
                                onValueChange = { memberSearchQuery = it },
                                label = { Text("Cari Anggota untuk Presensi Manual") },
                                placeholder = { Text("Ketik nama, NIA, atau regu...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (memberSearchQuery.isNotBlank()) {
                                        IconButton(onClick = { memberSearchQuery = "" }) {
                                            Icon(Icons.Rounded.Clear, contentDescription = "Hapus pencarian")
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("attendance_member_search_input")
                            )
                        }
                    }
                }

                if (visibleMembers.isEmpty()) {
                    item {
                        FadeInBlock {
                            EmptyStatePanel(
                                icon = Icons.Rounded.FactCheck,
                                title = if (filteredMembers.isEmpty()) "Belum ada anggota aktif" else "Anggota tidak ditemukan",
                                subtitle = if (filteredMembers.isEmpty()) {
                                    "Tambahkan anggota di menu Data Anggota terlebih dahulu untuk mulai mencatat absensi."
                                } else {
                                    "Ubah kata kunci pencarian atau filter regu/kelas."
                                }
                            )
                        }
                    }
                } else {
                    items(visibleMembers, key = { it.id }) { member ->
                        val status = draftStatuses[member.id] ?: AttendanceStatus.HADIR
                        val note = draftNotes[member.id].orEmpty()
                        FadeInBlock {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(member.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${member.nia} • ${member.className} • ${member.regu}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isAdminOnly) {
                                        UserPresencePill(
                                            isOnline = memberOnlineMap[member.id] == true,
                                            modifier = Modifier.testTag("attendance_presence_badge_${member.id}")
                                        )
                                    } else {
                                        AttendanceStatusPill(status)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AttendanceStatus.entries.forEach { st ->
                                        val stColor = when (st) {
                                            AttendanceStatus.HADIR -> StatusHadir
                                            AttendanceStatus.IZIN -> StatusIzin
                                            AttendanceStatus.SAKIT -> StatusSakit
                                            AttendanceStatus.ALPA -> StatusAlpa
                                        }
                                        val selected = status == st
                                        Surface(
                                            onClick = { draftStatuses[member.id] = st },
                                            color = if (selected) stColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(
                                                width = if (selected) 1.25.dp else 0.75.dp,
                                                color = if (selected) stColor else MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 42.dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = st.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selected) stColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                                if (status != AttendanceStatus.HADIR || note.isNotBlank()) {
                                    OutlinedTextField(
                                        value = note,
                                        onValueChange = { draftNotes[member.id] = it },
                                        label = { Text(if (status == AttendanceStatus.HADIR) "Keterangan Presensi" else "Catatan ketidakhadiran") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        }
                    }
                }
            }
        } else {
            val memberLookup = allMembersById
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (sessions.isNotEmpty() || allRecords.isNotEmpty()) {
                    item {
                        FadeInBlock {
                            OutlinedButton(
                                onClick = { showClearAllAttendanceConfirm = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("clear_all_attendance_button")
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Bersihkan Semua Data Presensi")
                            }
                        }
                    }
                }
                if (sessions.isEmpty()) {
                    item {
                        FadeInBlock {
                            EmptyStatePanel(
                                icon = Icons.Rounded.History,
                                title = "Belum ada riwayat absensi",
                                subtitle = "Sesi absensi yang Anda simpan akan muncul di tab ini."
                            )
                        }
                    }
                } else {
                    items(sessions, key = { it.id }) { session ->
                        val sessionDate = DateUtils.formatDdMmYyyy(session.date)
                        val sesRecs = allRecords.filter {
                            (it.sessionId == session.id ||
                                (it.sessionId.isBlank() && DateUtils.formatDdMmYyyy(it.date) == sessionDate)) &&
                                it.memberId in memberLookup
                        }
                        val h = sesRecs.count { it.attendanceStatus == AttendanceStatus.HADIR }
                        val iz = sesRecs.count { it.attendanceStatus == AttendanceStatus.IZIN }
                        val sk = sesRecs.count { it.attendanceStatus == AttendanceStatus.SAKIT }
                        val al = sesRecs.count { it.attendanceStatus == AttendanceStatus.ALPA }
                        val hadirRecs = sesRecs.filter { it.attendanceStatus == AttendanceStatus.HADIR }
                        val absentRecs = sesRecs.filter { it.attendanceStatus != AttendanceStatus.HADIR }

                        FadeInBlock {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(session.topic, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            "$sessionDate • Kode: ${session.id} • Pembina: ${session.createdBy}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { qrSessionForDialog = session }) {
                                        Icon(Icons.Rounded.QrCode2, contentDescription = "Cetak QR Sesi", tint = primaryColor)
                                    }
                                    IconButton(onClick = {
                                        editingSessionId = session.id
                                        customSessionCode = session.id
                                        date = sessionDate
                                        topic = session.topic
                                        reguFilter = session.reguFilter
                                        classFilter = session.classFilter
                                        members.forEach { m -> draftStatuses[m.id] = AttendanceStatus.HADIR }
                                        sesRecs.forEach { rec ->
                                            draftStatuses[rec.memberId] = rec.attendanceStatus
                                            draftNotes[rec.memberId] = rec.note
                                        }
                                        selectedTab = 0
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Riwayat")
                                    }
                                    IconButton(onClick = { pendingDeleteSession = session }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus Riwayat", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                                HorizontalDivider()
                                Text(
                                    text = "Hadir: $h  •  Izin: $iz  •  Sakit: $sk  •  Alpa: $al  (Total: ${sesRecs.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = primaryColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (sesRecs.isEmpty()) {
                                    Text(
                                        text = "Belum ada rekap siswa tersimpan untuk sesi ini. Ketuk ikon Edit (pensil) lalu tekan Simpan Absensi.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    if (hadirRecs.isNotEmpty()) {
                                        Text(
                                            text = "Hadir (${hadirRecs.size}): ${hadirRecs.joinToString(", ") { memberLookup[it.memberId]?.fullName ?: "Anggota" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (absentRecs.isNotEmpty()) {
                                        Text(
                                            text = "Tidak Hadir (${absentRecs.size}): ${absentRecs.joinToString(", ") { "${memberLookup[it.memberId]?.fullName ?: "Anggota"} (${it.attendanceStatus.label})" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = StatusAlpa
                                        )
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
        }
    }

    qrSessionForDialog?.let { ses ->
        val qrPayload = remember(ses.id, viewModel.currentUserId) {
            buildAttendanceSessionQrPayload(viewModel.currentUserId, ses)
        }
        AdminPrintableQrDialog(
            appConfig = appConfig,
            session = ses.copy(date = DateUtils.formatDdMmYyyy(ses.date)),
            qrPayload = qrPayload,
            onPrintNow = {
                ExportUtils.printAttendanceQrPoster(
                    context = context,
                    appName = appConfig.appName,
                    schoolName = appConfig.schoolName,
                    gudepNumber = appConfig.gudepNumber,
                    kwarranName = appConfig.kwarranName,
                    sessionTitle = ses.topic,
                    sessionDate = DateUtils.formatDdMmYyyy(ses.date),
                    sessionFilterLabel = "${ses.reguFilter} • ${ses.classFilter}",
                    sessionCode = ses.id,
                    qrContent = qrPayload
                ).onFailure { err ->
                    viewModel.showMessage("Gagal mencetak: ${err.localizedMessage}")
                }
            },
            onExportPdf = {
                exportQrPosterPdfLauncher.launch("QR_Presensi_${DateUtils.formatDdMmYyyy(ses.date)}.pdf")
            },
            onUpdateSessionCode = { newCode ->
                viewModel.renameAttendanceSession(ses.id, newCode) { renamed ->
                    qrSessionForDialog = renamed
                    if (editingSessionId == ses.id) {
                        editingSessionId = renamed.id
                    }
                    customSessionCode = renamed.id
                }
            },
            onDismiss = { qrSessionForDialog = null }
        )
    }

    if (showQuickManualDialog) {
        var quickQuery by remember { mutableStateOf("") }
        var selectedMemberId by remember { mutableStateOf(visibleMembers.firstOrNull()?.id ?: members.firstOrNull()?.id.orEmpty()) }
        var selectedStatus by remember(selectedMemberId) {
            mutableStateOf(draftStatuses[selectedMemberId] ?: AttendanceStatus.HADIR)
        }
        var quickNote by remember(selectedMemberId) {
            mutableStateOf(draftNotes[selectedMemberId].orEmpty())
        }
        val quickCandidates = remember(members, quickQuery) {
            val q = quickQuery.trim()
            if (q.isBlank()) members
            else members.filter {
                it.fullName.contains(q, ignoreCase = true) || it.nia.contains(q, ignoreCase = true)
            }
        }

        AlertDialog(
            onDismissRequest = { showQuickManualDialog = false },
            title = { Text("Input Presensi Manual (By System)") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Catat kehadiran siswa secara langsung tanpa perlu scan QR. Hasil presensi langsung tersimpan ke sistem & laporan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = quickQuery,
                        onValueChange = { quickQuery = it },
                        label = { Text("Cari Nama / NIA Siswa") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        quickCandidates.take(6).forEach { candidate ->
                            val isSelected = candidate.id == selectedMemberId
                            Card(
                                onClick = {
                                    selectedMemberId = candidate.id
                                    selectedStatus = draftStatuses[candidate.id] ?: AttendanceStatus.HADIR
                                    quickNote = draftNotes[candidate.id].orEmpty()
                                },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) primaryColor.copy(alpha = 0.12f)
                                    else MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 0.75.dp,
                                    color = if (isSelected) primaryColor else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = candidate.fullName,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${candidate.nia} • ${candidate.className} • ${candidate.regu}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isAdminOnly) {
                                        UserPresencePill(isOnline = memberOnlineMap[candidate.id] == true)
                                    } else {
                                        AttendanceStatusPill(draftStatuses[candidate.id] ?: AttendanceStatus.HADIR)
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("Pilih Status Kehadiran:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AttendanceStatus.entries.forEach { st ->
                            val stColor = when (st) {
                                AttendanceStatus.HADIR -> StatusHadir
                                AttendanceStatus.IZIN -> StatusIzin
                                AttendanceStatus.SAKIT -> StatusSakit
                                AttendanceStatus.ALPA -> StatusAlpa
                            }
                            FilterChip(
                                selected = selectedStatus == st,
                                onClick = { selectedStatus = st },
                                label = { Text(st.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = stColor.copy(alpha = 0.18f),
                                    selectedLabelColor = stColor
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = quickNote,
                        onValueChange = { quickNote = it },
                        label = { Text("Keterangan Manual (Opsional)") },
                        placeholder = { Text("Contoh: Hadir dicatat manual oleh Pembina") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetMember = members.firstOrNull { it.id == selectedMemberId } ?: return@Button
                        val formattedDate = DateUtils.formatDdMmYyyy(date.ifBlank { DateUtils.todayDdMmYyyy() })
                        date = formattedDate
                        val resolvedNote = quickNote.trim().ifBlank {
                            if (selectedStatus == AttendanceStatus.HADIR) "Input Manual Admin (${viewModel.activePortalName.value})"
                            else ""
                        }
                        draftStatuses[targetMember.id] = selectedStatus
                        draftNotes[targetMember.id] = resolvedNote

                        val effectiveSessionId = editingSessionId.ifBlank {
                            sessions.firstOrNull { DateUtils.formatDdMmYyyy(it.date) == formattedDate }?.id
                                ?: liveQrRecords.firstOrNull()?.sessionId.orEmpty()
                        }
                        val session = AttendanceSession(
                            id = effectiveSessionId,
                            date = formattedDate,
                            topic = topic.trim().ifBlank { "Latihan Rutin ${appConfig.appName}" },
                            reguFilter = reguFilter,
                            classFilter = classFilter,
                            createdBy = viewModel.activePortalName.value
                        )
                        val memberListToSave = filteredMembers.ifEmpty { listOf(targetMember) }
                        val records = memberListToSave.map { m ->
                            val st = if (m.id == targetMember.id) selectedStatus else (draftStatuses[m.id] ?: AttendanceStatus.HADIR)
                            val nt = if (m.id == targetMember.id) resolvedNote else draftNotes[m.id].orEmpty()
                            val existingId = if (effectiveSessionId.isNotBlank()) "${effectiveSessionId}_${m.id}" else ""
                            AttendanceRecord(
                                id = existingId,
                                sessionId = effectiveSessionId,
                                memberId = m.id,
                                date = formattedDate,
                                status = st.name,
                                note = nt
                            )
                        }
                        viewModel.saveAttendanceSession(session, records, customSessionCode)
                        showQuickManualDialog = false
                    },
                    enabled = selectedMemberId.isNotBlank() &&
                        topic.trim().length >= 2 &&
                        (customSessionCode.isBlank() || customSessionCode.length >= 3),
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Simpan ke Sistem")
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickManualDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    pendingDeleteSession?.let { ses ->
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Hapus riwayat absensi \"${ses.topic}\" (${DateUtils.formatDdMmYyyy(ses.date)})?",
            onDismiss = { pendingDeleteSession = null },
            onConfirm = {
                viewModel.deleteAttendanceSession(ses.id)
                pendingDeleteSession = null
            }
        )
    }

    if (showClearAllAttendanceConfirm) {
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Semua data sesi dan rekap kehadiran siswa pada menu presensi akan dihapus permanen agar bersih.",
            onDismiss = { showClearAllAttendanceConfirm = false },
            onConfirm = {
                viewModel.clearAllAttendanceData()
                editingSessionId = ""
                customSessionCode = ""
                draftStatuses.clear()
                draftNotes.clear()
                showClearAllAttendanceConfirm = false
            }
        )
    }
}

@Composable
private fun UserPresencePill(
    isOnline: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isOnline) StatusHadirContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val borderColor = if (isOnline) StatusHadir.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
    val dotColor = if (isOnline) StatusHadir else MaterialTheme.colorScheme.outline
    val labelColor = if (isOnline) StatusHadir else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = if (isOnline) "Online" else "Offline",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = labelColor
            )
        }
    }
}
