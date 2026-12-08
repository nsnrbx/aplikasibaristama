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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppRole
import com.example.data.model.AttendanceStatus
import com.example.ui.components.AttendanceTrendLineChart
import com.example.ui.components.BaristamaScrollableTabs
import com.example.ui.components.BaristamaSegmentedTabs
import com.example.ui.components.ChartSeriesItem
import com.example.ui.components.DonutBreakdownChart
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.HorizontalBarChart
import com.example.ui.components.PillTabItem
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricCard
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.StatusAlpa
import com.example.ui.theme.StatusHadir
import com.example.ui.theme.StatusIzin
import com.example.ui.theme.StatusSakit
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.DateUtils
import com.example.util.ExportUtils

private val TIME_SCOPES = listOf("Tahunan", "Semester", "Bulanan", "Mingguan", "Harian")

@Composable
fun AnalyticsScreen(viewModel: BaristamaViewModel) {
    val context = LocalContext.current
    val appConfig = LocalBaristamaConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()

    if (activeRole == AppRole.ANGGOTA || viewModel.isMemberPinSession) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            EmptyStatePanel(
                icon = Icons.Rounded.Lock,
                title = "Fitur Khusus Admin & Pembina",
                subtitle = "Analitik dan rekap kehadiran seluruh regu hanya tersedia untuk Admin dan Pembina."
            )
        }
        return
    }

    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val recordsState by viewModel.recordsState.collectAsStateWithLifecycle()

    val allMembers = (membersState as? UiState.Success)?.data.orEmpty()
    val members = remember(allMembers) { allMembers.filter { !it.isAlumni } }
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
    val records = (recordsState as? UiState.Success)?.data.orEmpty()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Grafik, 1 = Peringkat
    var timeScope by remember { mutableStateOf("Tahunan") }
    var reguFilter by remember { mutableStateOf("Semua") }
    var classFilter by remember { mutableStateOf("Semua") }

    val scopedSessions = remember(sessions, timeScope) {
        val sorted = sessions.sortedByDescending { DateUtils.toSortableKey(it.date) }
        when (timeScope) {
            "Harian" -> sorted.take(1)
            "Mingguan" -> sorted.take(2)
            "Bulanan" -> sorted.filter { DateUtils.isSameOrPrevMonth(it.date) }
            "Semester" -> sorted.filter { DateUtils.extractMonthInt(it.date) >= 7 }
            else -> sorted
        }
    }

    val reguChoices = remember(appConfig.reguPutraName, appConfig.reguPutriName) {
        listOf("Semua", appConfig.reguPutraName, appConfig.reguPutriName).distinct()
    }

    val scopedMembers = remember(members, reguFilter, classFilter, appConfig) {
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

    val validSessionIds = scopedSessions.map { it.id }.toSet()
    val scopedRecords = records.filter { it.sessionId in validSessionIds }

    val stats = remember(scopedMembers, scopedSessions, scopedRecords) {
        BaristamaViewModel.computeMemberStats(scopedMembers, scopedSessions, scopedRecords)
            .sortedByDescending { it.percentage }
    }

    val totalHadir = stats.sumOf { it.hadir }
    val totalIzin = stats.sumOf { it.izin }
    val totalSakit = stats.sumOf { it.sakit }
    val totalAlpa = stats.sumOf { it.alpa }
    val overallPct = if (stats.isEmpty()) 0.0 else stats.map { it.percentage }.average()

    val putraPct = stats.filter {
        it.member.regu.equals(appConfig.reguPutraName, ignoreCase = true) || it.member.gender == "Putra"
    }.map { it.percentage }.let { if (it.isEmpty()) 0f else it.average().toFloat() }

    val putriPct = stats.filter {
        it.member.regu.equals(appConfig.reguPutriName, ignoreCase = true) || it.member.gender == "Putri"
    }.map { it.percentage }.let { if (it.isEmpty()) 0f else it.average().toFloat() }

    val monthlyTrend = remember(scopedSessions, scopedRecords) {
        scopedSessions.sortedBy { DateUtils.toSortableKey(it.date) }
            .groupBy { DateUtils.extractMonthLabel(it.date) }
            .map { (monthLabel, ses) ->
                val ids = ses.map { it.id }.toSet()
                val recs = scopedRecords.filter { it.sessionId in ids }
                val h = recs.count { it.attendanceStatus == AttendanceStatus.HADIR }
                val pct = if (recs.isEmpty()) 0f else (h * 100f / recs.size)
                monthLabel.take(2) to pct
            }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        uri?.let {
            val headers = listOf("Peringkat", "NIA", "Nama", "Regu", "Hadir", "Izin", "Sakit", "Alpa", "Persentase", "Kategori")
            val rows = stats.mapIndexed { idx, s ->
                listOf("${idx + 1}", s.member.nia, s.member.fullName, s.member.regu, "${s.hadir}", "${s.izin}", "${s.sakit}", "${s.alpa}", "${s.percentage.toInt()}%", s.categoryLabel)
            }
            ExportUtils.writeCsvReport(context, it, headers, rows)
                .onSuccess { viewModel.showMessage("Laporan analitik Excel/CSV disimpan") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor: ${e.localizedMessage}") }
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        uri?.let {
            val headers = listOf("Nama", "Regu", "Hadir", "Alpa", "Persen", "Kategori")
            val rows = stats.map { s ->
                listOf(s.member.fullName, s.member.regu, "${s.hadir}/${s.totalMeetings}", "${s.alpa}", "${s.percentage.toInt()}%", s.categoryLabel)
            }
            ExportUtils.writePdfReport(
                context = context,
                uri = it,
                title = "Analitik Kehadiran ${appConfig.appName} ($timeScope)",
                subtitle = "Rata-rata: ${overallPct.toInt()}% • ${scopedSessions.size} Pertemuan",
                headers = headers,
                rows = rows
            )
                .onSuccess { viewModel.showMessage("Laporan analitik PDF disimpan") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor: ${e.localizedMessage}") }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BaristamaSegmentedTabs(
            tabs = listOf(
                PillTabItem("Ringkasan Grafik", Icons.Rounded.BarChart, "analytics_charts_tab"),
                PillTabItem("Peringkat (${stats.size})", Icons.Rounded.Leaderboard, "analytics_ranking_tab")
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
            label = "analytics_tab_fade"
        ) { currentTab ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FadeInBlock {
                    BaristamaScrollableTabs(
                        tabs = TIME_SCOPES.map { PillTabItem(it) },
                        selectedIndex = TIME_SCOPES.indexOf(timeScope).coerceAtLeast(0),
                        onSelect = { timeScope = TIME_SCOPES[it] }
                    )
                }
            }

            item {
                FadeInBlock(delayMillis = 25) {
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
                }
            }

            if (currentTab == 0) {
                item {
                    FadeInBlock(delayMillis = 45) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatMetricCard(
                                title = "Rata-rata Kehadiran",
                                value = "${overallPct.toInt()}%",
                                subtitle = "${scopedSessions.size} Pertemuan • (Hadir/Total)×100%",
                                icon = Icons.Rounded.TrendingUp,
                                accentColor = StatusHadir,
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricCard(
                                title = "Total Hadir",
                                value = "$totalHadir",
                                subtitle = "Izin $totalIzin • Sakit $totalSakit • Alpa $totalAlpa",
                                icon = Icons.Rounded.EmojiEvents,
                                accentColor = primaryColor,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item {
                    FadeInBlock(delayMillis = 65) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { exportPdfLauncher.launch("Analitik_${appConfig.appName}.pdf") }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Unduh PDF")
                            }
                            OutlinedButton(onClick = { exportCsvLauncher.launch("Analitik_${appConfig.appName}.csv") }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Unduh Excel")
                            }
                        }
                    }
                }

                item {
                    FadeInBlock(delayMillis = 85) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                SectionHeader("Distribusi Status & Perbandingan Regu")
                                DonutBreakdownChart(
                                    items = listOf(
                                        ChartSeriesItem("Hadir", totalHadir.toFloat(), StatusHadir),
                                        ChartSeriesItem("Izin", totalIzin.toFloat(), StatusIzin),
                                        ChartSeriesItem("Sakit", totalSakit.toFloat(), StatusSakit),
                                        ChartSeriesItem("Alpa", totalAlpa.toFloat(), StatusAlpa)
                                    ),
                                    centerLabel = "Total Catatan",
                                    centerValue = "${totalHadir + totalIzin + totalSakit + totalAlpa}"
                                )
                                HorizontalBarChart(
                                    items = listOf(
                                        ChartSeriesItem("Regu ${appConfig.reguPutraName}", putraPct, primaryColor),
                                        ChartSeriesItem("Regu ${appConfig.reguPutriName}", putriPct, ScoutGold)
                                    )
                                )
                                if (monthlyTrend.isNotEmpty()) {
                                    AttendanceTrendLineChart(points = monthlyTrend)
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    FadeInBlock(delayMillis = 45) {
                        SectionHeader(
                            title = "Peringkat Kehadiran Anggota",
                            subtitle = "90–100% Sangat Baik • 80–89% Baik • 70–79% Cukup • <70% Perlu Perhatian"
                        )
                    }
                }

                if (stats.isEmpty()) {
                    item {
                        FadeInBlock(delayMillis = 65) {
                            EmptyStatePanel(
                                icon = Icons.Rounded.Leaderboard,
                                title = "Belum ada data kehadiran",
                                subtitle = "Catat absensi latihan terlebih dahulu untuk melihat peringkat kehadiran anggota."
                            )
                        }
                    }
                } else {
                    itemsIndexed(stats, key = { _, s -> s.member.id }) { index, stat ->
                        val catColor = when {
                            stat.percentage >= 90.0 -> StatusHadir
                            stat.percentage >= 80.0 -> StatusIzin
                            stat.percentage >= 70.0 -> StatusSakit
                            else -> StatusAlpa
                        }
                        FadeInBlock {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        color = primaryColor.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "#${index + 1}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = primaryColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stat.member.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "${stat.member.regu} • Hadir ${stat.hadir}/${stat.totalMeetings} • I:${stat.izin} S:${stat.sakit} A:${stat.alpa}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("${stat.percentage.toInt()}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = catColor)
                                        Surface(color = catColor.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = stat.categoryLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = catColor,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
}
