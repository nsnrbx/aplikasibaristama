package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AttendanceStatus
import com.example.ui.components.AttendanceStatusPill
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.theme.StatusHadir
import com.example.ui.theme.StatusHadirContainer
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.CameraQrPreview
import com.example.util.DateUtils
import com.example.util.NetworkQuality
import com.example.util.parseAttendanceSessionQrPayload
import com.example.util.rememberNetworkStatus

@Composable
fun StudentScanAttendanceScreen(viewModel: BaristamaViewModel) {
    val context = LocalContext.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val members = ((viewModel.membersState.collectAsStateWithLifecycle().value as? UiState.Success)?.data).orEmpty()
    val sessions = ((viewModel.sessionsState.collectAsStateWithLifecycle().value as? UiState.Success)?.data).orEmpty()
        .sortedByDescending { DateUtils.toSortableKey(it.date) }
    val records = ((viewModel.recordsState.collectAsStateWithLifecycle().value as? UiState.Success)?.data).orEmpty()
    val linkedMemberId by viewModel.linkedMemberId.collectAsStateWithLifecycle()
    val studentName by viewModel.activePortalName.collectAsStateWithLifecycle()

    val myMember = members.firstOrNull { it.id == linkedMemberId } ?: members.firstOrNull()
    val resolvedMemberId = myMember?.id ?: linkedMemberId
    val (networkStatus, refreshNetwork) = rememberNetworkStatus()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraEnabled by remember { mutableStateOf(hasCameraPermission) }
    var manualSessionInput by remember { mutableStateOf("") }
    var lastCheckInResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        cameraEnabled = granted
        if (!granted) {
            viewModel.showMessage("Izin kamera ditolak. Gunakan kode sesi manual atau aktifkan izin kamera di pengaturan HP.")
        }
    }

    fun handleQrPayload(raw: String) {
        if (networkStatus.quality == NetworkQuality.OFFLINE) {
            refreshNetwork()
            val msg = "HP Anda sedang offline (tidak terhubung internet). Aktifkan Wi-Fi atau Data Seluler agar presensi tercatat online."
            lastCheckInResult = false to msg
            viewModel.showMessage(msg)
            return
        }
        val parsed = parseAttendanceSessionQrPayload(raw)
        if (parsed == null) {
            lastCheckInResult = false to "QR tidak dikenali sebagai QR Presensi Baristama."
            return
        }
        if (parsed.hostUserId.isNotBlank() && viewModel.currentUserId.isNotBlank() && parsed.hostUserId != viewModel.currentUserId) {
            lastCheckInResult = false to "QR presensi ini berasal dari gugus depan yang berbeda."
            return
        }
        viewModel.submitStudentQrCheckIn(
            sessionId = parsed.sessionId,
            sessionDate = parsed.date.ifBlank { DateUtils.todayDdMmYyyy() }
        ) { ok, msg ->
            lastCheckInResult = ok to msg
            if (ok) manualSessionInput = ""
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            FadeInBlock {
                SectionHeader(
                    title = "Scan Presensi Kehadiran",
                    subtitle = "Arahkan kamera ke poster QR yang dicetak Pembina untuk mengisi presensi otomatis"
                )
            }
        }

        item {
            FadeInBlock(delayMillis = 30) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = myMember?.fullName ?: studentName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (myMember != null) {
                                "NIA ${myMember.nia} • ${myMember.regu} • ${myMember.className}"
                            } else {
                                "Minta Admin menautkan akun ke data anggota KTA agar scan tercatat."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = if (resolvedMemberId.isNotBlank()) StatusHadirContainer else ScoutGoldContainer,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = if (resolvedMemberId.isNotBlank()) "Siap Scan" else "Belum Tertaut",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (resolvedMemberId.isNotBlank()) StatusHadir else ScoutOnGoldContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
            }
        }

        lastCheckInResult?.let { (ok, msg) ->
            item {
                FadeInBlock {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (ok) StatusHadirContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.errorContainer
                        ),
                        border = BorderStroke(1.dp, if (ok) StatusHadir else MaterialTheme.colorScheme.error)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (ok) StatusHadir else MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item {
            FadeInBlock(delayMillis = 60) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (cameraEnabled && hasCameraPermission) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.Black)
                        ) {
                            CameraQrPreview(
                                continuousScan = true,
                                onCodeScanned = { raw ->
                                    handleQrPayload(raw)
                                }
                            )
                            Surface(
                                color = Color.Black.copy(alpha = 0.62f),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 10.dp)
                            ) {
                                Text(
                                    text = "Arahkan kamera ke QR Presensi Pembina",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(36.dp), tint = primaryColor)
                                Text(
                                    text = "Aktifkan kamera untuk memindai QR absensi dari Pembina",
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("activate_student_qr_camera_button")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Aktifkan Kamera Scan Presensi")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = manualSessionInput,
                            onValueChange = { manualSessionInput = viewModel.sanitizeSessionCode(it) },
                            label = { Text("Atau Kode Sesi Presensi") },
                            placeholder = { Text("Kode di bawah QR") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("student_manual_session_code_input")
                        )
                        Button(
                            onClick = { handleQrPayload(manualSessionInput) },
                            enabled = viewModel.sanitizeSessionCode(manualSessionInput).length >= 3 && resolvedMemberId.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                            modifier = Modifier.testTag("submit_manual_attendance_code_button")
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = "Kirim Kode Presensi", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            }
        }

        item {
            FadeInBlock {
                SectionHeader(
                    title = "Riwayat & Status Presensimu",
                    subtitle = "Daftar sesi latihan dan status kehadiran Anda"
                )
            }
        }

        if (sessions.isEmpty()) {
            item {
                FadeInBlock {
                    EmptyStatePanel(
                        icon = Icons.Rounded.History,
                        title = "Belum ada sesi presensi",
                        subtitle = "Sesi latihan dari Admin akan tampil otomatis di sini."
                    )
                }
            }
        } else {
            items(sessions, key = { it.id }) { session ->
                val myRecord = records.firstOrNull {
                    it.sessionId == session.id && it.memberId == resolvedMemberId
                }
                val status = myRecord?.attendanceStatus ?: AttendanceStatus.ALPA
                FadeInBlock {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(session.topic, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${DateUtils.formatDdMmYyyy(session.date)} • Pembina: ${session.createdBy}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!myRecord?.note.isNullOrBlank()) {
                                    Text(
                                        text = myRecord?.note.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = primaryColor
                                    )
                                }
                            }
                            AttendanceStatusPill(status)
                        }
                    }
                }
            }
        }
    }
}
