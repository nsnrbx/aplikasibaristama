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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppRole
import com.example.data.model.MemberAssessment
import com.example.ui.components.BaristamaSegmentedTabs
import com.example.ui.components.ChartSeriesItem
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.HorizontalBarChart
import com.example.ui.components.PillTabItem
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.theme.StatusHadir
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.DateUtils
import com.example.util.ExportUtils

private val characterAspects = listOf(
    "Kedisiplinan", "Tanggung jawab", "Kerja sama",
    "Kepemimpinan", "Kemandirian", "Keaktifan", "Kepedulian"
)
private val knowledgeAspects = listOf(
    "Pengetahuan kepramukaan", "Pengetahuan umum", "Pemahaman materi latihan"
)
private val skillAspects = listOf(
    "Semaphore", "Morse", "Tali-temali", "PBB", "Pioneering"
)

fun rubricLabel(score: Long): String = when (score.toInt()) {
    4 -> "4. Sangat Berkembang"
    3 -> "3. Berkembang Sesuai Harapan"
    2 -> "2. Mulai Berkembang"
    else -> "1. Perlu Bimbingan"
}

@Composable
fun AssessmentScreen(viewModel: BaristamaViewModel) {
    val context = LocalContext.current
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val activePortalName by viewModel.activePortalName.collectAsStateWithLifecycle()
    val linkedMemberId by viewModel.linkedMemberId.collectAsStateWithLifecycle()
    val appConfig by viewModel.appConfigState.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val assessmentsState by viewModel.assessmentsState.collectAsStateWithLifecycle()

    val allMembers = (membersState as? UiState.Success)?.data.orEmpty()
    val activeMembers = remember(allMembers) { allMembers.filter { !it.isAlumni } }
    val memberMap = allMembers.associateBy { it.id }
    val allAssessments = (assessmentsState as? UiState.Success)?.data.orEmpty()
        .sortedByDescending { DateUtils.toSortableKey(it.date) }

    val isPinStudent = viewModel.isMemberPinSession && activeRole == AppRole.ANGGOTA
    val isStudentPreview = !viewModel.isMemberPinSession && activeRole == AppRole.ANGGOTA
    val isStudent = isPinStudent || isStudentPreview
    val canEdit = !isStudent
    val primaryColor = MaterialTheme.colorScheme.primary

    var previewMemberId by remember { mutableStateOf("") }

    // Strict Student Scoping: PIN students ONLY see their own linked member assessments;
    // Admin in Anggota preview can inspect a selected student or all students cleanly without a false unlinked warning.
    val visibleAssessments = remember(allAssessments, isPinStudent, isStudentPreview, linkedMemberId, previewMemberId, memberMap) {
        when {
            isPinStudent -> {
                if (linkedMemberId.isBlank()) emptyList()
                else allAssessments.filter { it.memberId == linkedMemberId }
            }
            isStudentPreview -> {
                val base = allAssessments.filter { it.memberId in memberMap }
                if (previewMemberId.isBlank()) base else base.filter { it.memberId == previewMemberId }
            }
            else -> allAssessments.filter { it.memberId in memberMap }
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Daftar Nilai, 1: Rekap Grafik (Admin/Pembina only)
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDeleteAssessment by remember { mutableStateOf<MemberAssessment?>(null) }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        uri?.let {
            val headers = listOf("Anggota", "Periode", "Karakter", "Pengetahuan", "Keterampilan", "Rata-rata")
            val rows = visibleAssessments.map { a ->
                val name = memberMap[a.memberId]?.fullName ?: "Anggota"
                val k = a.characterScores.values.let { v -> if (v.isEmpty()) 0.0 else v.average() }
                val p = a.knowledgeScores.values.let { v -> if (v.isEmpty()) 0.0 else v.average() }
                val s = a.skillScores.values.let { v -> if (v.isEmpty()) 0.0 else v.average() }
                listOf(name, a.periodLabel, "%.1f".format(k), "%.1f".format(p), "%.1f".format(s), "%.2f".format(a.averageScore))
            }
            ExportUtils.writePdfReport(
                context = context,
                uri = it,
                title = "Laporan Perkembangan Anggota ${appConfig.appName}",
                subtitle = "Skala 1-4 • ${appConfig.schoolName} • Gudep ${appConfig.gudepNumber}",
                headers = headers,
                rows = rows
            )
                .onSuccess { viewModel.showMessage("Laporan perkembangan PDF disimpan") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor PDF: ${e.localizedMessage}") }
        }
    }

    Scaffold(
        floatingActionButton = {
            if (canEdit && activeMembers.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = primaryColor,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tambah Penilaian")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (canEdit) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BaristamaSegmentedTabs(
                        tabs = listOf(
                            PillTabItem("Daftar Nilai (${visibleAssessments.size})", Icons.Rounded.ListAlt, "assessment_tab_list"),
                            PillTabItem("Rekap Grafik", Icons.Rounded.Assessment, "assessment_tab_summary")
                        ),
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            AnimatedContent(
                targetState = if (canEdit) selectedTab else 0,
                transitionSpec = {
                    fadeIn(tween(240)) togetherWith fadeOut(tween(160))
                },
                label = "assessment_tab_fade"
            ) { currentTab ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    FadeInBlock {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader(
                                title = if (isPinStudent) "Penilaian & Perkembangan Saya" else "Penilaian & Perkembangan Anggota",
                                subtitle = "Skala 1: Perlu Bimbingan • 2: Mulai Berkembang • 3: Berkembang Sesuai Harapan • 4: Sangat Berkembang"
                            )
                            if (isStudentPreview && activeMembers.isNotEmpty()) {
                                val previewOptions = listOf("Semua Anggota (Pratinjau)") +
                                    activeMembers.map { "${it.fullName} (${it.regu})" }
                                val currentPreviewLabel = activeMembers.firstOrNull { it.id == previewMemberId }
                                    ?.let { "${it.fullName} (${it.regu})" }
                                    ?: "Semua Anggota (Pratinjau)"
                                SimpleDropdownField(
                                    label = "Pratinjau Penilaian Siswa",
                                    value = currentPreviewLabel,
                                    options = previewOptions
                                ) { chosen ->
                                    previewMemberId = activeMembers.firstOrNull { "${it.fullName} (${it.regu})" == chosen }?.id.orEmpty()
                                }
                            }
                            if (canEdit) {
                                OutlinedButton(
                                    onClick = { exportPdfLauncher.launch("Perkembangan_Anggota_${appConfig.appName}.pdf") },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Unduh Laporan Perkembangan PDF")
                                }
                            }
                        }
                    }
                    }
                }

                if (canEdit && currentTab == 1) {
                    if (visibleAssessments.isEmpty()) {
                        item {
                            FadeInBlock(delayMillis = 40) {
                                EmptyStatePanel(
                                    icon = Icons.Rounded.Assessment,
                                    title = "Belum ada rekap penilaian",
                                    subtitle = "Tambahkan penilaian anggota terlebih dahulu untuk melihat grafik rata-rata."
                                )
                            }
                        }
                    } else {
                        val charAll = visibleAssessments.flatMap { it.characterScores.values }.let { if (it.isEmpty()) 0f else it.average().toFloat() }
                        val knowAll = visibleAssessments.flatMap { it.knowledgeScores.values }.let { if (it.isEmpty()) 0f else it.average().toFloat() }
                        val skillAll = visibleAssessments.flatMap { it.skillScores.values }.let { if (it.isEmpty()) 0f else it.average().toFloat() }
                        item {
                            FadeInBlock(delayMillis = 40) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        SectionHeader("Rata-Rata Seluruh Anggota", "Berdasarkan ${visibleAssessments.size} catatan evaluasi")
                                        HorizontalBarChart(
                                            items = listOf(
                                                ChartSeriesItem("Karakter (${"%.2f".format(charAll)}/4)", charAll * 25f, primaryColor),
                                                ChartSeriesItem("Pengetahuan (${"%.2f".format(knowAll)}/4)", knowAll * 25f, ScoutGold),
                                                ChartSeriesItem("Keterampilan (${"%.2f".format(skillAll)}/4)", skillAll * 25f, StatusHadir)
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (visibleAssessments.isEmpty()) {
                        item {
                            FadeInBlock(delayMillis = 40) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    EmptyStatePanel(
                                        icon = Icons.Rounded.Badge,
                                        title = if (isPinStudent && linkedMemberId.isBlank()) {
                                            "Akun Anda belum terhubung ke data anggota"
                                        } else {
                                            "Belum ada catatan penilaian"
                                        },
                                        subtitle = if (isPinStudent && linkedMemberId.isBlank()) {
                                            "Minta Admin menautkan akun PIN Anda ke data anggota di menu Pengaturan, atau tekan tombol sinkronisasi di bawah."
                                        } else if (isStudent) {
                                            "Nilai karakter, pengetahuan, dan keterampilan dari Pembina akan tampil di halaman ini."
                                        } else {
                                            "Pembina dapat menambahkan penilaian karakter, pengetahuan, dan keterampilan."
                                        }
                                    )
                                    if (isPinStudent && linkedMemberId.isBlank()) {
                                        FilledTonalButton(
                                            onClick = { viewModel.refreshStudentSessionSync() },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("sync_student_assessment_account_button")
                                        ) {
                                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Sinkronkan Akun Saya")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (isStudent) {
                            val overallAvg = visibleAssessments.map { it.averageScore }.average()
                            val charAvgAll = visibleAssessments.flatMap { it.characterScores.values }.let { if (it.isEmpty()) 0f else it.average().toFloat() }
                            val knowAvgAll = visibleAssessments.flatMap { it.knowledgeScores.values }.let { if (it.isEmpty()) 0f else it.average().toFloat() }
                            val skillAvgAll = visibleAssessments.flatMap { it.skillScores.values }.let { if (it.isEmpty()) 0f else it.average().toFloat() }
                            item {
                                FadeInBlock(delayMillis = 40) {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.45f)),
                                        modifier = Modifier.testTag("student_assessment_recap_card")
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = if (isPinStudent) "Rekap Perkembangan Saya" else "Rekap Perkembangan (Pratinjau)",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = "${visibleAssessments.size} evaluasi tercatat",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Surface(color = ScoutGoldContainer, shape = RoundedCornerShape(10.dp)) {
                                                    Text(
                                                        text = "Rata-rata ${"%.2f".format(overallAvg)}/4",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = ScoutOnGoldContainer,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                    )
                                                }
                                            }
                                            HorizontalBarChart(
                                                items = listOf(
                                                    ChartSeriesItem("Karakter (${"%.2f".format(charAvgAll)}/4)", charAvgAll * 25f, primaryColor),
                                                    ChartSeriesItem("Pengetahuan (${"%.2f".format(knowAvgAll)}/4)", knowAvgAll * 25f, ScoutGold),
                                                    ChartSeriesItem("Keterampilan (${"%.2f".format(skillAvgAll)}/4)", skillAvgAll * 25f, StatusHadir)
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        items(visibleAssessments, key = { it.id }) { a ->
                            val member = memberMap[a.memberId]
                            val charAvg = a.characterScores.values.let { if (it.isEmpty()) 0f else it.average().toFloat() }
                            val knowAvg = a.knowledgeScores.values.let { if (it.isEmpty()) 0f else it.average().toFloat() }
                            val skillAvg = a.skillScores.values.let { if (it.isEmpty()) 0f else it.average().toFloat() }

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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = member?.fullName ?: activePortalName.ifBlank { "Anggota" },
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text("${a.periodLabel} • ${DateUtils.formatDdMmYyyy(a.date)} • ${a.evaluatorName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Surface(color = ScoutGoldContainer, shape = RoundedCornerShape(8.dp)) {
                                            Text(
                                                text = "Skor ${"%.2f".format(a.averageScore)}/4",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = ScoutOnGoldContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    HorizontalBarChart(
                                        items = listOf(
                                            ChartSeriesItem("Karakter (${"%.1f".format(charAvg)})", charAvg * 25f, primaryColor),
                                            ChartSeriesItem("Pengetahuan (${"%.1f".format(knowAvg)})", knowAvg * 25f, ScoutGold),
                                            ChartSeriesItem("Keterampilan (${"%.1f".format(skillAvg)})", skillAvg * 25f, StatusHadir)
                                        )
                                    )

                                    if (a.coachNotes.isNotBlank()) {
                                        HorizontalDivider()
                                        Text("Catatan Pembina: ${a.coachNotes}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (canEdit) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            IconButton(onClick = { pendingDeleteAssessment = a }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Hapus Penilaian", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
            }
        }
    }

    if (showCreateDialog && activeMembers.isNotEmpty()) {
        var selectedMember by remember { mutableStateOf(activeMembers.first()) }
        var periodLabel by remember { mutableStateOf("Semester Ganjil 2026") }
        var coachNotes by remember { mutableStateOf("") }
        val charScores = remember { mutableStateMapOf<String, Long>().apply { characterAspects.forEach { put(it, 3L) } } }
        val knowScores = remember { mutableStateMapOf<String, Long>().apply { knowledgeAspects.forEach { put(it, 3L) } } }
        val skillScores = remember { mutableStateMapOf<String, Long>().apply { skillAspects.forEach { put(it, 3L) } } }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Input Penilaian Anggota") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SimpleDropdownField(
                        label = "Pilih Anggota",
                        value = "${selectedMember.fullName} (${selectedMember.regu})",
                        options = activeMembers.map { "${it.fullName} (${it.regu})" }
                    ) { label ->
                        selectedMember = activeMembers.firstOrNull { "${it.fullName} (${it.regu})" == label } ?: activeMembers.first()
                    }
                    OutlinedTextField(value = periodLabel, onValueChange = { periodLabel = it }, label = { Text("Periode Penilaian") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    Text("Aspek Karakter (1-4)", style = MaterialTheme.typography.titleSmall, color = primaryColor)
                    characterAspects.forEach { asp ->
                        ScoreRow(asp, charScores[asp] ?: 3L) { charScores[asp] = it }
                    }
                    Text("Aspek Pengetahuan (1-4)", style = MaterialTheme.typography.titleSmall, color = ScoutGold)
                    knowledgeAspects.forEach { asp ->
                        ScoreRow(asp, knowScores[asp] ?: 3L) { knowScores[asp] = it }
                    }
                    Text("Aspek Keterampilan (1-4)", style = MaterialTheme.typography.titleSmall, color = StatusHadir)
                    skillAspects.forEach { asp ->
                        ScoreRow(asp, skillScores[asp] ?: 3L) { skillScores[asp] = it }
                    }

                    OutlinedTextField(value = coachNotes, onValueChange = { coachNotes = it }, label = { Text("Catatan Pembina") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val allVals = charScores.values + knowScores.values + skillScores.values
                    val avg = if (allVals.isEmpty()) 0.0 else allVals.average()
                    viewModel.saveAssessment(
                        MemberAssessment(
                            memberId = selectedMember.id,
                            date = DateUtils.todayDdMmYyyy(),
                            periodLabel = periodLabel,
                            characterScores = charScores.toMap(),
                            knowledgeScores = knowScores.toMap(),
                            skillScores = skillScores.toMap(),
                            averageScore = avg,
                            coachNotes = coachNotes,
                            evaluatorName = viewModel.activePortalName.value
                        )
                    )
                    showCreateDialog = false
                }) {
                    Text("Simpan Nilai")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Batal") }
            }
        )
    }

    pendingDeleteAssessment?.let { assessment ->
        val memberName = memberMap[assessment.memberId]?.fullName ?: "Anggota"
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Catatan penilaian untuk \"$memberName\" (${assessment.periodLabel}) akan dihapus permanen.",
            onDismiss = { pendingDeleteAssessment = null },
            onConfirm = {
                viewModel.deleteAssessment(assessment.id)
                pendingDeleteAssessment = null
            }
        )
    }
}

@Composable
private fun ScoreRow(label: String, value: Long, onSelect: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("$label (${rubricLabel(value)})", style = MaterialTheme.typography.labelSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1L..4L).forEach { score ->
                FilterChip(
                    selected = value == score,
                    onClick = { onSelect(score) },
                    label = { Text("$score") }
                )
            }
        }
    }
}
