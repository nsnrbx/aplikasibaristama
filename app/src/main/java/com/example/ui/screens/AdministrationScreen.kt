package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppRole
import com.example.data.model.BaristamaAppConfig
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.DateUtils
import com.example.util.ExportUtils

@Composable
fun AdministrationScreen(viewModel: BaristamaViewModel) {
    val context = LocalContext.current
    val appConfig = LocalBaristamaConfig.current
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
                subtitle = "Buku induk, arsip administrasi, dan ekspor laporan PDF/Excel hanya dapat diakses oleh Admin dan Pembina."
            )
        }
        return
    }

    val members = ((viewModel.membersState.collectAsStateWithLifecycle().value as? UiState.Success)?.data).orEmpty()
    val sessions = ((viewModel.sessionsState.collectAsStateWithLifecycle().value as? UiState.Success)?.data).orEmpty()
    val records = ((viewModel.recordsState.collectAsStateWithLifecycle().value as? UiState.Success)?.data).orEmpty()
    val inventory = ((viewModel.inventoryState.collectAsStateWithLifecycle().value as? UiState.Success)?.data).orEmpty()
    val staff = ((viewModel.staffAccountsState.collectAsStateWithLifecycle().value as? UiState.Success)?.data).orEmpty()
    val achievements = ((viewModel.achievementsState.collectAsStateWithLifecycle().value as? UiState.Success)?.data).orEmpty()

    var pendingReportType by remember { mutableStateOf("INDUK") }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        uri?.let {
            val (title, headers, rows) = buildAdminReportData(pendingReportType, appConfig, members, sessions, records, inventory, staff, achievements)
            ExportUtils.writePdfReport(context, it, title, "Arsip Digital ${appConfig.appName} • Gudep ${appConfig.gudepNumber}", headers, rows)
                .onSuccess { viewModel.showMessage("$title (PDF) berhasil diekspor") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor PDF: ${e.localizedMessage}") }
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        uri?.let {
            val (title, headers, rows) = buildAdminReportData(pendingReportType, appConfig, members, sessions, records, inventory, staff, achievements)
            ExportUtils.writeCsvReport(context, it, headers, rows)
                .onSuccess { viewModel.showMessage("$title (Excel/CSV) berhasil diekspor") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor CSV: ${e.localizedMessage}") }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FadeInBlock {
                SectionHeader(
                    title = "Administrasi Digital Gugus Depan",
                    subtitle = "Ekspor Buku Induk, Daftar Hadir, Kegiatan, Inventaris & Laporan PDF/Excel"
                )
            }
        }

        item {
            FadeInBlock(delayMillis = 30) {
                val activeMembers = members.filter { !it.isAlumni }
                val alumniCount = members.count { it.isAlumni }
                AdminBookCard(
                    icon = Icons.Rounded.Book,
                    title = "Buku Induk Anggota",
                    summary = "${activeMembers.size} aktif (Putra: ${activeMembers.count { it.gender == "Putra" }}, Putri: ${activeMembers.count { it.gender == "Putri" }})${if (alumniCount > 0) " • $alumniCount alumni" else ""}",
                    onExportPdf = {
                        pendingReportType = "INDUK"
                        pdfLauncher.launch("Buku_Induk_Anggota_${appConfig.appName}.pdf")
                    },
                    onExportCsv = {
                        pendingReportType = "INDUK"
                        csvLauncher.launch("Buku_Induk_Anggota_${appConfig.appName}.csv")
                    }
                )
            }
        }

        item {
            FadeInBlock(delayMillis = 60) {
                AdminBookCard(
                    icon = Icons.Rounded.FactCheck,
                    title = "Buku Daftar Hadir & Kegiatan Latihan",
                    summary = "${sessions.size} pertemuan latihan • ${records.size} catatan kehadiran",
                    onExportPdf = {
                        pendingReportType = "HADIR"
                        pdfLauncher.launch("Buku_Daftar_Hadir_${appConfig.appName}.pdf")
                    },
                    onExportCsv = {
                        pendingReportType = "HADIR"
                        csvLauncher.launch("Buku_Daftar_Hadir_${appConfig.appName}.csv")
                    }
                )
            }
        }

        item {
            FadeInBlock(delayMillis = 90) {
                AdminBookCard(
                    icon = Icons.Rounded.Inventory2,
                    title = "Buku Inventaris Perlengkapan",
                    summary = "${inventory.size} jenis barang • ${inventory.sumOf { it.quantity }} total unit",
                    onExportPdf = {
                        pendingReportType = "INVENTARIS"
                        pdfLauncher.launch("Buku_Inventaris_${appConfig.appName}.pdf")
                    },
                    onExportCsv = {
                        pendingReportType = "INVENTARIS"
                        csvLauncher.launch("Buku_Inventaris_${appConfig.appName}.csv")
                    }
                )
            }
        }

        item {
            FadeInBlock {
                val pembinaList = staff.filter { it.appRole.name != "ANGGOTA" }
                AdminBookCard(
                    icon = Icons.Rounded.SupervisorAccount,
                    title = "Data Pembina & Data Regu",
                    summary = "${pembinaList.size} Pembina/Admin • 2 Regu (${appConfig.reguPutraName} & ${appConfig.reguPutriName})",
                    onExportPdf = {
                        pendingReportType = "PEMBINA"
                        pdfLauncher.launch("Data_Pembina_Regu_${appConfig.appName}.pdf")
                    },
                    onExportCsv = {
                        pendingReportType = "PEMBINA"
                        csvLauncher.launch("Data_Pembina_Regu_${appConfig.appName}.csv")
                    }
                )
            }
        }

        item {
            FadeInBlock {
                val totalTrophies = achievements.sumOf { it.trophyCount.coerceAtLeast(1L) }
                val currentYear = DateUtils.currentMonthYearPairs().first
                AdminBookCard(
                    icon = Icons.Rounded.Groups,
                    title = "Laporan Bulanan, Semester & Tahunan",
                    summary = "Ringkasan terpadu keanggotaan, kehadiran, latihan, dan prestasi ($totalTrophies piala dari ${achievements.size} lomba)",
                    onExportPdf = {
                        pendingReportType = "TAHUNAN"
                        pdfLauncher.launch("Laporan_Terpadu_${appConfig.appName}_$currentYear.pdf")
                    },
                    onExportCsv = {
                        pendingReportType = "TAHUNAN"
                        csvLauncher.launch("Laporan_Terpadu_${appConfig.appName}_$currentYear.csv")
                    }
                )
            }
        }
    }
}

@Composable
private fun AdminBookCard(
    icon: ImageVector,
    title: String,
    summary: String,
    onExportPdf: () -> Unit,
    onExportCsv: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, contentDescription = null, tint = primaryColor)
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExportPdf, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ekspor PDF")
                }
                OutlinedButton(onClick = onExportCsv, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ekspor Excel")
                }
            }
        }
    }
}

private fun buildAdminReportData(
    type: String,
    appConfig: BaristamaAppConfig,
    members: List<com.example.data.model.ScoutMember>,
    sessions: List<com.example.data.model.AttendanceSession>,
    records: List<com.example.data.model.AttendanceRecord>,
    inventory: List<com.example.data.model.InventoryItem>,
    staff: List<com.example.data.model.StaffAccount>,
    achievements: List<com.example.data.model.Achievement>
): Triple<String, List<String>, List<List<String>>> = when (type) {
    "INDUK" -> Triple(
        "Buku Induk Anggota ${appConfig.appName}",
        listOf("NIA", "Nama", "JK", "Kelas", "Regu", "Jabatan", "Status"),
        members.map { listOf(it.nia, it.fullName, it.gender, it.className, it.regu, it.roleInRegu, it.status) }
    )
    "HADIR" -> Triple(
        "Buku Daftar Hadir & Kegiatan Latihan",
        listOf("Tanggal", "Materi Latihan", "Pembina", "Total Hadir"),
        sessions.sortedByDescending { DateUtils.toSortableKey(it.date) }.map { ses ->
            val hadir = records.count { it.sessionId == ses.id && it.status == "HADIR" }
            listOf(DateUtils.formatDdMmYyyy(ses.date), ses.topic, ses.createdBy, "$hadir anggota")
        }
    )
    "INVENTARIS" -> Triple(
        "Buku Inventaris Perlengkapan Pramuka",
        listOf("Nama Barang", "Kategori", "Total", "Tersedia", "Kondisi", "Lokasi"),
        inventory.map { listOf(it.name, it.category, "${it.quantity}", "${it.availableQty}", it.condition, it.storageLocation) }
    )
    "PEMBINA" -> Triple(
        "Data Pembina & Struktur Regu Gudep ${appConfig.gudepNumber}",
        listOf("Nama", "Username", "Peran", "Status"),
        staff.map { listOf(it.fullName, it.username, it.role, if (it.active) "Aktif" else "Nonaktif") }
    )
    else -> {
        val activeCount = members.count { !it.isAlumni }
        val alumniCount = members.count { it.isAlumni }
        val totalTrophies = achievements.sumOf { it.trophyCount.coerceAtLeast(1L) }
        Triple(
            "Laporan Terpadu ${appConfig.appName} ${appConfig.schoolName}",
            listOf("Aspek", "Ringkasan", "Keterangan"),
            listOf(
                listOf("Keanggotaan", "$activeCount Aktif • $alumniCount Alumni", "${appConfig.reguPutraName} & ${appConfig.reguPutriName}"),
                listOf("Latihan", "${sessions.size} Pertemuan", "${records.size} Catatan Absensi"),
                listOf("Prestasi", "$totalTrophies Piala (${achievements.size} Lomba)", "Seluruh tingkatan"),
                listOf("Inventaris", "${inventory.size} Jenis Barang", "${inventory.sumOf { it.quantity }} Unit")
            )
        )
    }
}
