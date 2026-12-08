package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.Announcement
import com.example.data.model.AppRole
import com.example.data.model.AttendanceStatus
import com.example.data.model.NavMenu
import com.example.ui.components.AttendanceTrendLineChart
import com.example.ui.components.BaristamaSegmentedTabs
import com.example.ui.components.BaristamaWordmark
import com.example.ui.components.ChartSeriesItem
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.DonutBreakdownChart
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.HorizontalBarChart
import com.example.ui.components.PillTabItem
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricCard
import com.example.ui.components.decodePhotoModel
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.theme.ScoutRed
import com.example.ui.theme.StatusAlpa
import com.example.ui.theme.StatusHadir
import com.example.ui.theme.StatusIzin
import com.example.ui.theme.StatusSakit
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.DateUtils

@Composable
fun DashboardScreen(
    viewModel: BaristamaViewModel,
    onNavigate: (NavMenu) -> Unit
) {
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val activePortalName by viewModel.activePortalName.collectAsStateWithLifecycle()
    val linkedMemberId by viewModel.linkedMemberId.collectAsStateWithLifecycle()
    val appConfig by viewModel.appConfigState.collectAsStateWithLifecycle()
    val primaryColor = MaterialTheme.colorScheme.primary
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val recordsState by viewModel.recordsState.collectAsStateWithLifecycle()
    val materialsState by viewModel.materialsState.collectAsStateWithLifecycle()
    val agendaState by viewModel.agendaState.collectAsStateWithLifecycle()
    val announcementsState by viewModel.announcementsState.collectAsStateWithLifecycle()
    val quizAttemptsState by viewModel.quizAttemptsState.collectAsStateWithLifecycle()
    val achievementsState by viewModel.achievementsState.collectAsStateWithLifecycle()

    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
    val records = (recordsState as? UiState.Success)?.data.orEmpty()
    val materials = (materialsState as? UiState.Success)?.data.orEmpty()
    val agenda = (agendaState as? UiState.Success)?.data.orEmpty()
    val announcements = (announcementsState as? UiState.Success)?.data.orEmpty()
    val quizAttempts = (quizAttemptsState as? UiState.Success)?.data.orEmpty()
    val achievements = (achievementsState as? UiState.Success)?.data.orEmpty()

    var periodTabIndex by remember { mutableIntStateOf(0) } // 0: Semua, 1: Semester, 2: Bulan Ini
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var pendingDeleteAnnouncement by remember { mutableStateOf<Announcement?>(null) }

    val isStudent = activeRole == AppRole.ANGGOTA
    val activeMembers = remember(members) { members.filter { !it.isAlumni } }
    val alumniCount = remember(members) { members.count { it.isAlumni } }
    val linkedMember = remember(members, linkedMemberId) {
        if (linkedMemberId.isBlank()) null else members.firstOrNull { it.id == linkedMemberId }
    }

    val filteredSessions = remember(sessions, periodTabIndex) {
        val (curY, curM) = DateUtils.currentMonthYearPairs()
        when (periodTabIndex) {
            1 -> sessions.filter { DateUtils.extractMonthInt(it.date) in 7..12 }
            2 -> sessions.filter {
                val p = DateUtils.parseParts(it.date)
                p != null && p.first == curY && p.second == curM
            }
            else -> sessions
        }
    }
    val validSessionIds = remember(filteredSessions) { filteredSessions.map { it.id }.toSet() }
    val filteredRecords = remember(records, validSessionIds) { records.filter { it.sessionId in validSessionIds } }

    val totalMembers = activeMembers.size
    val putraCount = remember(activeMembers) { activeMembers.count { it.gender == "Putra" } }
    val putriCount = remember(activeMembers) { activeMembers.count { it.gender == "Putri" } }
    val meongCount = remember(activeMembers, appConfig.reguPutraName) {
        activeMembers.count {
            it.regu.equals(appConfig.reguPutraName, ignoreCase = true) || it.gender == "Putra"
        }
    }
    val bougenCount = remember(activeMembers, appConfig.reguPutriName) {
        activeMembers.count {
            it.regu.equals(appConfig.reguPutriName, ignoreCase = true) || it.gender == "Putri"
        }
    }
    val classGroups = remember(activeMembers) { activeMembers.groupBy { it.className }.toSortedMap() }

    val latestSession = remember(filteredSessions, sessions) {
        filteredSessions.maxByOrNull { DateUtils.toSortableKey(it.date) }
            ?: sessions.maxByOrNull { DateUtils.toSortableKey(it.date) }
    }
    val latestRecs = remember(latestSession, records) {
        if (latestSession != null) records.filter { it.sessionId == latestSession.id } else emptyList()
    }
    val todayHadir = remember(latestRecs) { latestRecs.count { it.attendanceStatus == AttendanceStatus.HADIR } }
    val todayIzin = remember(latestRecs) { latestRecs.count { it.attendanceStatus == AttendanceStatus.IZIN } }
    val todaySakit = remember(latestRecs) { latestRecs.count { it.attendanceStatus == AttendanceStatus.SAKIT } }
    val todayAlpa = remember(latestRecs) { latestRecs.count { it.attendanceStatus == AttendanceStatus.ALPA } }

    val totalHadirAll = remember(filteredRecords) { filteredRecords.count { it.attendanceStatus == AttendanceStatus.HADIR } }
    val avgPct = if (filteredRecords.isEmpty()) 0.0 else (totalHadirAll * 100.0 / filteredRecords.size)

    val memberStats = remember(activeMembers, filteredSessions, filteredRecords) {
        BaristamaViewModel.computeMemberStats(activeMembers, filteredSessions, filteredRecords)
            .sortedByDescending { it.percentage }
    }
    val topAttendanceMember = memberStats.firstOrNull()
    val topQuizMember = remember(quizAttempts) { quizAttempts.maxByOrNull { it.score } }
    val nextAgenda = remember(agenda) {
        agenda.filter { it.status != "Selesai" }.minByOrNull { DateUtils.toSortableKey(it.date) }
    }
    val totalTrophies = remember(achievements) { achievements.sumOf { it.trophyCount.coerceAtLeast(1L) } }

    val monthlyTrend = remember(filteredSessions, filteredRecords) {
        val grouped = filteredSessions.sortedBy { DateUtils.toSortableKey(it.date) }
            .groupBy { DateUtils.extractMonthLabel(it.date) }
        grouped.entries.map { (monthLabel, sessList) ->
            val ids = sessList.map { it.id }.toSet()
            val recs = filteredRecords.filter { it.sessionId in ids }
            val h = recs.count { it.attendanceStatus == AttendanceStatus.HADIR }
            val pct = if (recs.isEmpty()) 0f else (h * 100f / recs.size)
            monthLabel.take(2) to pct
        }
    }

    val (meongAvg, bougenAvg) = remember(memberStats, appConfig.reguPutraName, appConfig.reguPutriName) {
        val mStats = memberStats.filter {
            it.member.regu.equals(appConfig.reguPutraName, ignoreCase = true) || it.member.gender == "Putra"
        }
        val bStats = memberStats.filter {
            it.member.regu.equals(appConfig.reguPutriName, ignoreCase = true) || it.member.gender == "Putri"
        }
        val mAvg = if (mStats.isEmpty()) 0f else mStats.map { it.percentage }.average().toFloat()
        val bAvg = if (bStats.isEmpty()) 0f else bStats.map { it.percentage }.average().toFloat()
        mAvg to bAvg
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Identity Banner
        item {
            FadeInBlock {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = primaryColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    val heroBannerModel = remember(appConfig.customHeroBannerUri) {
                        decodePhotoModel(appConfig.customHeroBannerUri)
                    }
                    if (heroBannerModel != null) {
                        AsyncImage(
                            model = heroBannerModel,
                            contentDescription = null,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop,
                            alpha = 0.28f
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.img_scout_hero),
                            contentDescription = null,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop,
                            alpha = 0.22f
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 32.dp, y = (-24).dp)
                            .size(136.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.09f))
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-18).dp, y = 34.dp)
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(ScoutGold.copy(alpha = 0.16f))
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        primaryColor.copy(alpha = 0.96f),
                                        primaryColor.copy(alpha = 0.84f),
                                        primaryColor.copy(alpha = 0.72f)
                                    )
                                )
                            )
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BaristamaWordmark(showTagline = true, lightOnDark = true)
                        Text(
                            text = if (isStudent) {
                                "Selamat datang, $activePortalName"
                            } else {
                                "Basis ${appConfig.schoolName} • Kwarran ${appConfig.kwarranName}"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        if (appConfig.heroBannerNote.isNotBlank()) {
                            Text(
                                text = appConfig.heroBannerNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                color = Color.White.copy(alpha = 0.20f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.36f))
                            ) {
                                Text(
                                    text = if (linkedMember != null) {
                                        "Regu ${linkedMember.regu} • ${linkedMember.className}"
                                    } else {
                                        "Putra: ${appConfig.reguPutraName} ($meongCount)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            if (linkedMember == null) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.20f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.36f))
                                ) {
                                    Text(
                                        text = "Putri: ${appConfig.reguPutriName} ($bougenCount)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        if (isStudent) {
            // STUDENT DASHBOARD: Scan Presensi & Profil shortcuts + Student-relevant cards
            item {
                FadeInBlock(delayMillis = 30) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                    StatMetricCard(
                        title = "Scan Presensi",
                        value = "QR",
                        subtitle = "Absen latihan dari HP",
                        icon = Icons.Rounded.QrCodeScanner,
                        accentColor = StatusHadir,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("student_quick_scan_card")
                            .clickable { onNavigate(NavMenu.SCAN_ATTENDANCE) }
                    )
                    StatMetricCard(
                        title = "Profil & Biodata",
                        value = linkedMember?.className ?: "Saya",
                        subtitle = "Foto profil & biodata",
                        icon = Icons.Rounded.AccountCircle,
                        accentColor = primaryColor,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("student_quick_profile_card")
                            .clickable { onNavigate(NavMenu.PROFILE) }
                    )
                }
                }
            }

            item {
                FadeInBlock(delayMillis = 60) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                    val completedMats = materials.count { it.completed }
                    StatMetricCard(
                        title = "Pusat Belajar",
                        value = "$completedMats/${materials.size}",
                        subtitle = "Materi & modul PDF",
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        accentColor = ScoutRed,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigate(NavMenu.LEARNING) }
                    )
                    StatMetricCard(
                        title = "Kuis & Prestasi",
                        value = "$totalTrophies",
                        subtitle = "${achievements.size} lomba • ${quizAttempts.size} kuis",
                        icon = Icons.Rounded.Quiz,
                        accentColor = ScoutGold,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigate(NavMenu.QUIZ) }
                    )
                }
                }
            }

            if (linkedMember != null) {
                val ownStat = memberStats.firstOrNull { it.member.id == linkedMember.id }
                item {
                    FadeInBlock(delayMillis = 90) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                        ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionHeader("Kehadiran Saya", "${linkedMember.nia} • ${linkedMember.roleInRegu}")
                            Text(
                                text = ownStat?.let {
                                    "Hadir ${it.hadir} dari ${it.totalMeetings} latihan (${it.percentage.toInt()}% • ${it.categoryLabel})"
                                } ?: "Belum ada catatan latihan.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = StatusHadir,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    }
                }
            }
        } else {
            // ADMIN / PEMBINA DASHBOARD
            item {
                FadeInBlock(delayMillis = 30) {
                    BaristamaSegmentedTabs(
                        tabs = listOf(
                            PillTabItem("Semua"),
                            PillTabItem("Semester"),
                            PillTabItem("Bulan Ini")
                        ),
                        selectedIndex = periodTabIndex,
                        onSelect = { periodTabIndex = it }
                    )
                }
            }

            item {
                FadeInBlock(delayMillis = 50) {
                    Column {
                        SectionHeader(
                            title = "Statistik Keanggotaan",
                            subtitle = if (classGroups.isEmpty()) {
                                if (alumniCount > 0) "Aktif kosong • $alumniCount alumni tercatat." else "Belum ada anggota terdaftar. Tambah di menu Data Anggota."
                            } else {
                                val alumniSuffix = if (alumniCount > 0) " • Alumni ($alumniCount)" else ""
                                "Per kelas: ${classGroups.entries.joinToString(" • ") { "${it.key} (${it.value.size})" }}$alumniSuffix"
                            }
                        )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatMetricCard(
                        title = "Total Anggota",
                        value = "$totalMembers",
                        subtitle = "$putraCount Putra • $putriCount Putri",
                        icon = Icons.Rounded.Groups,
                        accentColor = ScoutRed,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        title = "Rata-rata Hadir",
                        value = "${avgPct.toInt()}%",
                        subtitle = "${filteredSessions.size} Pertemuan latihan",
                        icon = Icons.Rounded.TrendingUp,
                        accentColor = StatusHadir,
                        modifier = Modifier.weight(1f)
                    )
                }
                    }
                }
            }

            item {
                FadeInBlock {
                    Column {
                        SectionHeader(
                            title = "Rekap Latihan Terakhir",
                            subtitle = latestSession?.let { "${DateUtils.formatDdMmYyyy(it.date)} — ${it.topic}" } ?: "Belum ada sesi absensi latihan",
                            trailing = {
                                TextButton(onClick = { onNavigate(NavMenu.ATTENDANCE) }) {
                                    Text("Isi Absensi")
                                }
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MiniStatusBox("Hadir", todayHadir, StatusHadir, Modifier.weight(1f))
                            MiniStatusBox("Izin", todayIzin, StatusIzin, Modifier.weight(1f))
                            MiniStatusBox("Sakit", todaySakit, StatusSakit, Modifier.weight(1f))
                            MiniStatusBox("Alpa", todayAlpa, StatusAlpa, Modifier.weight(1f))
                        }
                    }
                }
            }

            item {
                FadeInBlock {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Star, contentDescription = null, tint = ScoutGold, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Kehadiran Tertinggi", style = MaterialTheme.typography.labelMedium)
                            }
                            Text(
                                text = topAttendanceMember?.member?.fullName ?: "Belum ada data",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = topAttendanceMember?.let { "${it.percentage.toInt()}% • ${it.member.regu}" } ?: "Catat absensi dulu",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusHadir
                            )
                        }
                    }
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = ScoutRed, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Skor Kuis Tertinggi", style = MaterialTheme.typography.labelMedium)
                            }
                            Text(
                                text = topQuizMember?.participantName ?: "Belum ada peserta",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = topQuizMember?.let { "Skor ${it.score} • ${it.category}" } ?: "Belum ada riwayat kuis",
                                style = MaterialTheme.typography.bodySmall,
                                color = ScoutGold
                            )
                        }
                    }
                    }
                }
            }

            if (monthlyTrend.isNotEmpty() || members.isNotEmpty()) {
                item {
                    FadeInBlock {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                        ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SectionHeader("Komposisi & Perkembangan Kehadiran", "Gudep 22.119 (Putra) & 22.120 (Putri)")
                            if (monthlyTrend.isNotEmpty()) {
                                AttendanceTrendLineChart(points = monthlyTrend)
                            }
                            DonutBreakdownChart(
                                items = listOf(
                                    ChartSeriesItem(appConfig.reguPutraName, meongCount.toFloat(), primaryColor),
                                    ChartSeriesItem(appConfig.reguPutriName, bougenCount.toFloat(), ScoutGold)
                                ),
                                centerLabel = "Anggota",
                                centerValue = "$totalMembers"
                            )
                            HorizontalBarChart(
                                items = listOf(
                                    ChartSeriesItem("Kehadiran ${appConfig.reguPutraName}", meongAvg, primaryColor),
                                    ChartSeriesItem("Kehadiran ${appConfig.reguPutriName}", bougenAvg, ScoutGold)
                                )
                            )
                        }
                    }
                    }
                }
            }
        }

        // Next Training & Agenda (Visible to both Admin & Students)
        item {
            FadeInBlock {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(NavMenu.AGENDA) },
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(ScoutRed.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = ScoutRed)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Jadwal Latihan & Agenda Terdekat", style = MaterialTheme.typography.labelSmall, color = ScoutRed)
                        Text(
                            text = nextAgenda?.title ?: "Belum ada agenda terjadwal",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = nextAgenda?.let { "${DateUtils.formatDdMmYyyy(it.date)} • ${it.time} • ${it.location}" } ?: "Ketuk untuk melihat kalender kegiatan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                }
            }
        }

        // Mini Activity Calendar
        if (agenda.isNotEmpty()) {
            item {
                FadeInBlock {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(
                            title = "Agenda Kegiatan Mendatang",
                            trailing = {
                                TextButton(onClick = { onNavigate(NavMenu.AGENDA) }) {
                                    Text("Lihat Semua")
                                }
                            }
                        )
                        agenda.sortedBy { DateUtils.toSortableKey(it.date) }.take(4).forEach { ev ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    color = ScoutGoldContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = DateUtils.formatDdMmYyyy(ev.date).take(5),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ScoutOnGoldContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ev.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${ev.category} • ${ev.status}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    }
                }
            }
        }

        // Coach Announcements
        item {
            FadeInBlock {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Pengumuman Pembina",
                        trailing = {
                            if (!isStudent) {
                                IconButton(onClick = { showAnnouncementDialog = true }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Tambah Pengumuman", tint = ScoutRed)
                                }
                            }
                        }
                    )
                    if (announcements.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Rounded.Event,
                            title = "Belum ada pengumuman",
                            subtitle = if (isStudent) "Pengumuman dari Pembina akan tampil di sini." else "Ketuk tombol + untuk menerbitkan pengumuman baru."
                        )
                    } else {
                        announcements.forEach { ann ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.Campaign, contentDescription = null, tint = ScoutRed)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ann.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(ann.body, style = MaterialTheme.typography.bodySmall)
                                        Spacer(Modifier.height(4.dp))
                                        Text("${ann.author} • ${DateUtils.formatDdMmYyyy(ann.date)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (!isStudent) {
                                        IconButton(onClick = { pendingDeleteAnnouncement = ann }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Hapus pengumuman", modifier = Modifier.size(18.dp))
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

    if (showAnnouncementDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var pinned by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showAnnouncementDialog = false },
            title = { Text("Buat Pengumuman Pembina") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Judul Pengumuman") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Isi Pengumuman") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = pinned, onCheckedChange = { pinned = it })
                        Text("Sematkan di atas")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveAnnouncement(
                            Announcement(
                                title = title,
                                body = body,
                                author = viewModel.activePortalName.value,
                                date = DateUtils.todayDdMmYyyy(),
                                pinned = pinned
                            )
                        )
                        showAnnouncementDialog = false
                    },
                    enabled = title.trim().length >= 2 && body.trim().length >= 2
                ) {
                    Text("Terbitkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAnnouncementDialog = false }) { Text("Batal") }
            }
        )
    }

    pendingDeleteAnnouncement?.let { ann ->
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Pengumuman \"${ann.title}\" akan dihapus permanen.",
            onDismiss = { pendingDeleteAnnouncement = null },
            onConfirm = {
                viewModel.deleteAnnouncement(ann.id)
                pendingDeleteAnnouncement = null
            }
        )
    }
}

@Composable
private fun MiniStatusBox(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.10f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.75.dp, color.copy(alpha = 0.22f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color
            )
        }
    }
}
