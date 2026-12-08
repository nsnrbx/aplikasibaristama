package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.data.model.AppRole
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.BaristamaAppConfig
import com.example.data.model.ScoutMember
import com.example.data.model.StaffAccount
import com.example.ui.components.BaristamaSegmentedTabs
import com.example.ui.components.BaristamaWordmark
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.PhotoCropResizeDialog
import com.example.ui.components.PillTabItem
import com.example.ui.components.RoleBadgePill
import com.example.ui.components.SectionHeader
import com.example.ui.components.decodePhotoModel
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.theme.ScoutRed
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.ApkUpdateUtils
import com.example.util.DateUtils
import com.example.util.ExportUtils
import com.example.util.QrBitmapImage

@Composable
fun SettingsScreen(
    viewModel: BaristamaViewModel,
    onLockForMemberLogin: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val activePortalName by viewModel.activePortalName.collectAsStateWithLifecycle()
    val linkedMemberId by viewModel.linkedMemberId.collectAsStateWithLifecycle()
    val appConfig by viewModel.appConfigState.collectAsStateWithLifecycle()
    val staffState by viewModel.staffAccountsState.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val agendaState by viewModel.agendaState.collectAsStateWithLifecycle()
    val achievementsState by viewModel.achievementsState.collectAsStateWithLifecycle()
    val inventoryState by viewModel.inventoryState.collectAsStateWithLifecycle()
    val announcementsState by viewModel.announcementsState.collectAsStateWithLifecycle()
    val apkTransferProgress by viewModel.apkTransferProgress.collectAsStateWithLifecycle()
    val apkTransferLabel by viewModel.apkTransferLabel.collectAsStateWithLifecycle()

    val staffList = (staffState as? UiState.Success)?.data.orEmpty()
    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val agendas = (agendaState as? UiState.Success)?.data.orEmpty()
    val achievements = (achievementsState as? UiState.Success)?.data.orEmpty()
    val inventory = (inventoryState as? UiState.Success)?.data.orEmpty()
    val announcements = (announcementsState as? UiState.Success)?.data.orEmpty()

    val linkedMember = remember(members, linkedMemberId) {
        if (linkedMemberId.isBlank()) null else members.firstOrNull { it.id == linkedMemberId }
    }

    val isAdminOwner = viewModel.hasFirebaseHostSession && !viewModel.isMemberPinSession
    val isStudent = viewModel.isMemberPinSession || (!viewModel.hasFirebaseHostSession && activeRole == AppRole.ANGGOTA)

    var adminTabIndex by remember { mutableIntStateOf(0) } // 0: Ubah Aplikasi, 1: Akun & PIN, 2: Profil & Data
    var editingAccount by remember { mutableStateOf<StaffAccount?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showClearAllPinsConfirm by remember { mutableStateOf(false) }
    var showResetConfigConfirm by remember { mutableStateOf(false) }
    var pendingDeleteStaffAccount by remember { mutableStateOf<StaffAccount?>(null) }

    val primaryColor = MaterialTheme.colorScheme.primary

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        uri?.let {
            val json = viewModel.buildBackupJson(members, agendas, achievements, inventory, announcements)
            ExportUtils.writeTextFile(context, it, json)
                .onSuccess { viewModel.showMessage("Cadangan data JSON berhasil disimpan") }
                .onFailure { e -> viewModel.showMessage("Gagal menyimpan cadangan: ${e.localizedMessage}") }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            ExportUtils.readTextFile(context, it)
                .onSuccess { json -> viewModel.restoreFromBackupJson(json) }
                .onFailure { e -> viewModel.showMessage("Gagal membaca file cadangan: ${e.localizedMessage}") }
        }
    }

    val shareAccountsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        uri?.let {
            val json = viewModel.exportPortalShareJson()
            ExportUtils.writeTextFile(context, it, json)
                .onSuccess { viewModel.showMessage("Berkas akun & konfigurasi (.json) berhasil diekspor untuk perangkat anggota") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor berkas: ${e.localizedMessage}") }
        }
    }

    val exportPinPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        uri?.let {
            ExportUtils.writeStudentPinPdfReport(
                context = context,
                uri = it,
                appName = appConfig.appName,
                schoolName = appConfig.schoolName,
                gudepNumber = appConfig.gudepNumber,
                accounts = staffList,
                members = members
            )
                .onSuccess { viewModel.showMessage("PDF Username & PIN siswa berhasil disimpan!") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor PDF PIN: ${e.localizedMessage}") }
        }
    }

    val apkFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            viewModel.uploadAppUpdateApk(context, uri)
        }
    }

    if (isStudent) {
        // STRICT STUDENT VIEW: Only profile, own digital QR card (if linked & enabled), Gudep identity, and Sign Out.
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                FadeInBlock {
                    SectionHeader(
                        title = "Profil Anggota",
                        subtitle = "Informasi akun dan kartu tanda anggota Anda"
                    )
                }
            }

            item {
                FadeInBlock(delayMillis = 30) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                                val studentPhotoModel = remember(linkedMember?.photoUri) {
                                    decodePhotoModel(linkedMember?.photoUri.orEmpty())
                                }
                                if (studentPhotoModel != null) {
                                    AsyncImage(
                                        model = studentPhotoModel,
                                        contentDescription = "Foto ${linkedMember?.fullName ?: activePortalName}",
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(primaryColor.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Person, contentDescription = null, tint = primaryColor)
                                    }
                                }
                                Column {
                                    Text(activePortalName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = linkedMember?.let { "NIA ${it.nia} • ${it.className} • Regu ${it.regu}" }
                                            ?: "Masuk melalui Username & PIN",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            RoleBadgePill(activeRole)
                        }
                    }
                }
                }
            }

            if (linkedMember != null && appConfig.studentAllowQrCard) {
                item {
                    FadeInBlock(delayMillis = 60) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.45f))
                        ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = primaryColor)
                                Text("Kartu Anggota Digital & QR Absensi", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.5.dp, ScoutGold),
                                    modifier = Modifier.size(74.dp)
                                ) {
                                    val cardPhotoModel = remember(linkedMember.photoUri) {
                                        decodePhotoModel(linkedMember.photoUri)
                                    }
                                    if (cardPhotoModel != null) {
                                        AsyncImage(
                                            model = cardPhotoModel,
                                            contentDescription = "Foto ${linkedMember.fullName}",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(primaryColor.copy(alpha = 0.12f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = linkedMember.fullName.trim().take(2).uppercase(),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = primaryColor
                                            )
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(linkedMember.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "NIA: ${linkedMember.nia} • ${linkedMember.className}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = primaryColor,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Regu ${linkedMember.regu} (${linkedMember.roleInRegu})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            QrBitmapImage(
                                content = linkedMember.qrCode.ifBlank { "${appConfig.appName.uppercase()}:${linkedMember.nia}" },
                                contentDescription = "QR Code ${linkedMember.fullName}",
                                modifier = Modifier
                                    .size(160.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White)
                                    .padding(10.dp)
                            )
                            Text(
                                text = "Tunjukkan QR ini kepada Pembina saat absensi latihan.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    }
                }
            }

            item {
                FadeInBlock {
                    GudepIdentityCard(appConfig)
                }
            }

            item {
                FadeInBlock {
                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Keluar dari Akun Anggota")
                    }
                }
                Spacer(Modifier.height(48.dp))
            }
        }
        return
    }

    // ADMIN & PEMBINA VIEW
    Column(modifier = Modifier.fillMaxSize()) {
        if (isAdminOwner) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                BaristamaSegmentedTabs(
                    tabs = listOf(
                        PillTabItem("Ubah App", Icons.Rounded.Tune, "settings_tab_customize"),
                        PillTabItem("Akun PIN", Icons.Rounded.Key, "settings_tab_accounts"),
                        PillTabItem("Profil & Data", Icons.Rounded.Security, "settings_tab_data")
                    ),
                    selectedIndex = adminTabIndex,
                    onSelect = { adminTabIndex = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        AnimatedContent(
            targetState = if (isAdminOwner) adminTabIndex else -1,
            transitionSpec = com.example.ui.components.baristamaSmoothFadeTransition(),
            label = "settings_subtab_fade"
        ) { currentTab ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (currentTab == 0) {
                // IN-APP ADMIN APP CUSTOMIZER ("Admin bisa mengubah aplikasi di dalam aplikasi itu sendiri")
                item {
                    FadeInBlock {
                        AppCustomizerPanel(
                            current = appConfig,
                            apkTransferProgress = apkTransferProgress,
                            apkTransferLabel = apkTransferLabel,
                            onPickApkClick = {
                                apkFilePicker.launch(arrayOf("*/*"))
                            },
                            onCancelApkTransfer = { viewModel.cancelApkTransfer() },
                            onClearApk = { viewModel.clearUploadedUpdateApk() },
                            onSave = { updated -> viewModel.saveAppConfig(updated) },
                            onRequestResetDefault = { showResetConfigConfirm = true }
                        )
                    }
                }
            } else if (currentTab == 1) {
                // USERNAME & PIN MEMBER ACCOUNT MANAGEMENT
                item {
                    FadeInBlock {
                        SectionHeader(
                            title = "Akun Login Anggota (Username & PIN)",
                            subtitle = "Buat Username & PIN di sini agar Anggota dapat masuk tanpa Akun Google."
                        )
                    }
                }

                item {
                    FadeInBlock(delayMillis = 30) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        editingAccount = null
                                        showAccountDialog = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("add_staff_account_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Buat Akun PIN")
                                }
                                OutlinedButton(
                                    onClick = { shareAccountsLauncher.launch("Akun_Anggota_${appConfig.appName}.json") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("export_accounts_json_button")
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Ekspor (.json)")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { exportPinPdfLauncher.launch("Daftar_PIN_Siswa_${appConfig.appName}.pdf") },
                                    enabled = staffList.isNotEmpty(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_export_pin_pdf_button")
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Simpan PDF PIN")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        ExportUtils.shareStudentPinPdf(
                                            context = context,
                                            appName = appConfig.appName,
                                            schoolName = appConfig.schoolName,
                                            gudepNumber = appConfig.gudepNumber,
                                            accounts = staffList,
                                            members = members
                                        ).onFailure { e ->
                                            viewModel.showMessage("Gagal membagikan PDF: ${e.localizedMessage}")
                                        }
                                    },
                                    enabled = staffList.isNotEmpty(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_share_pin_pdf_button")
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Bagikan PDF PIN")
                                }
                            }
                            Text(
                                text = "Bagikan PDF daftar Username & PIN ke siswa, atau kirim berkas .json untuk perangkat anggota.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { viewModel.syncMemberLoginsNow() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sync_member_logins_button")
                            ) {
                                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Sinkronkan Semua Akun Login ke Server")
                            }
                            if (staffList.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { showClearAllPinsConfirm = true },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("clear_all_pin_accounts_button")
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Bersihkan Semua Akun PIN (${staffList.size})")
                                }
                            }
                        }
                    }
                    }
                }

                if (staffList.isEmpty()) {
                    item {
                        FadeInBlock(delayMillis = 60) {
                            EmptyStatePanel(
                                icon = Icons.Rounded.Key,
                                title = "Belum ada akun Username & PIN",
                                subtitle = "Tekan 'Buat Akun PIN' di atas atau buka menu Data Anggota untuk membuatkan akun siswa."
                            )
                        }
                    }
                } else {
                    item {
                        FadeInBlock(delayMillis = 60) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                staffList.forEachIndexed { idx, acc ->
                                    if (idx > 0) HorizontalDivider()
                                    val linked = members.firstOrNull { it.id == acc.linkedMemberId }
                                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(acc.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = "@${acc.username} • PIN: ${acc.pinCode}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = if (acc.active) "Status: Aktif (bisa login)" else "Status: Nonaktif (diblokir)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (acc.active) Color(0xFF16A34A) else MaterialTheme.colorScheme.error,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                if (linked != null) {
                                                    Text(
                                                        text = "Sinkron Absensi & KTA • NIA ${linked.nia} (${linked.regu})",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = primaryColor,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                } else if (acc.appRole == AppRole.ANGGOTA) {
                                                    Text(
                                                        text = "Belum tertaut ke data anggota — ketuk Edit untuk sinkron absensi",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.error,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                } else {
                                                    Text(
                                                        text = "Akses Pembina",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            RoleBadgePill(acc.appRole)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Switch(
                                                    checked = acc.active,
                                                    onCheckedChange = { viewModel.toggleStaffAccountActive(acc) },
                                                    modifier = Modifier.testTag("settings_toggle_staff_${acc.id}")
                                                )
                                                Text(
                                                    text = if (acc.active) "Aktif" else "Nonaktif",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        editingAccount = acc
                                                        showAccountDialog = true
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("settings_edit_staff_${acc.id}")
                                                ) {
                                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit Akun")
                                                }
                                                IconButton(
                                                    onClick = { pendingDeleteStaffAccount = acc },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("settings_delete_staff_${acc.id}")
                                                ) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Hapus Akun", tint = MaterialTheme.colorScheme.error)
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
            } else {
                // PROFILE, LOCK TO MEMBER LOGIN, IDENTITY, BACKUP & SIGN OUT
                item {
                    FadeInBlock {
                        SectionHeader(
                            title = "Profil & Keamanan Gugus Depan",
                            subtitle = "Akun Google Admin, kunci perangkat ke login anggota, dan cadangan data"
                        )
                    }
                }

                item {
                    FadeInBlock(delayMillis = 30) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Akun & Peran Aktif", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(activePortalName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    if (viewModel.userEmail.isNotBlank()) {
                                        Text(viewModel.userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                RoleBadgePill(activeRole)
                            }

                            if (viewModel.hasFirebaseHostSession) {
                                FilledTonalButton(
                                    onClick = onLockForMemberLogin,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_lock_member_login_button")
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Kunci ke Layar Login Anggota (Username & PIN)")
                                }
                            }
                        }
                    }
                    }
                }

                item {
                    FadeInBlock(delayMillis = 60) {
                        GudepIdentityCard(appConfig)
                    }
                }

                item {
                    FadeInBlock(delayMillis = 90) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Cadangan, Pulihkan & Bersihkan Data", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { backupLauncher.launch("Cadangan_${appConfig.appName}_${DateUtils.todayDdMmYyyy()}.json") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("backup_json_button")
                                ) {
                                    Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Cadangkan JSON")
                                }
                                OutlinedButton(
                                    onClick = { restoreLauncher.launch(arrayOf("application/json", "text/*")) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("restore_json_button")
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pulihkan JSON")
                                }
                            }

                            if (activeRole == AppRole.ADMIN || activeRole == AppRole.PEMBINA) {
                                OutlinedButton(
                                    onClick = { showClearConfirm = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("clear_operational_data_button")
                                ) {
                                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Bersihkan Semua Data Operasional", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                    }
                }

                item {
                    FadeInBlock {
                        Button(
                            onClick = onSignOut,
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Keluar dari Akun Google")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(48.dp)) }
        }
        }
    }

    if (showAccountDialog) {
        StaffAccountDialog(
            initial = editingAccount,
            members = members,
            existingAccounts = staffList,
            onDismiss = { showAccountDialog = false },
            onSave = { account ->
                viewModel.saveStaffAccount(account)
                showAccountDialog = false
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Bersihkan Data Operasional?") },
            text = {
                Text("Tindakan ini akan menghapus seluruh data anggota, akun login PIN, absensi, agenda, penilaian, prestasi, inventaris, pengumuman, dan galeri. Materi kurikulum dan bank soal resmi tetap dipertahankan.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllOperationalData()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ScoutRed)
                ) { Text("Bersihkan") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Batal") }
            }
        )
    }

    if (showResetConfigConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfigConfirm = false },
            title = { Text("Pulihkan Pengaturan Bawaan?") },
            text = {
                Text("Nama aplikasi, tema warna, logo, banner, dan izin menu anggota akan dikembalikan ke pengaturan awal Baristama SDN Kencana Indah 02.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetAppConfigToDefault()
                        showResetConfigConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                ) { Text("Pulihkan") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfigConfirm = false }) { Text("Batal") }
            }
        )
    }

    pendingDeleteStaffAccount?.let { acc ->
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Akun login \"${acc.fullName}\" (@${acc.username}) akan dihapus permanen.",
            onDismiss = { pendingDeleteStaffAccount = null },
            onConfirm = {
                viewModel.deleteStaffAccount(acc.id)
                pendingDeleteStaffAccount = null
            }
        )
    }

    if (showClearAllPinsConfirm) {
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Semua akun Username & PIN siswa (${staffList.size} akun) akan dihapus permanen agar daftar akun bersih.",
            onDismiss = { showClearAllPinsConfirm = false },
            onConfirm = {
                viewModel.clearAllPinAccounts()
                showClearAllPinsConfirm = false
            }
        )
    }
}

@Composable
private fun GudepIdentityCard(appConfig: BaristamaAppConfig) {
    val primaryColor = MaterialTheme.colorScheme.primary
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BaristamaWordmark(showTagline = true)
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.School, contentDescription = null, tint = primaryColor)
                Text("Identitas Basis & Gugus Depan", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Text("• Nama Aplikasi: ${appConfig.appName} (${appConfig.appSubtitle})", style = MaterialTheme.typography.bodySmall)
            Text("• Instansi / Basis: ${appConfig.schoolName}", style = MaterialTheme.typography.bodySmall)
            Text("• Gugus Depan: ${appConfig.gudepNumber}", style = MaterialTheme.typography.bodySmall)
            Text("• Kwartir Ranting: ${appConfig.kwarranName}", style = MaterialTheme.typography.bodySmall)
            Text("• Regu Putra: ${appConfig.reguPutraName}  |  Regu Putri: ${appConfig.reguPutriName}", style = MaterialTheme.typography.bodySmall)
            Text("• Tagline: ${appConfig.tagline}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = primaryColor)
        }
    }
}

@Composable
private fun AppCustomizerPanel(
    current: BaristamaAppConfig,
    apkTransferProgress: Pair<Int, Int>?,
    apkTransferLabel: String?,
    onPickApkClick: () -> Unit,
    onCancelApkTransfer: () -> Unit,
    onClearApk: () -> Unit,
    onSave: (BaristamaAppConfig) -> Unit,
    onRequestResetDefault: () -> Unit
) {
    var appName by remember(current) { mutableStateOf(current.appName) }
    var appSubtitle by remember(current) { mutableStateOf(current.appSubtitle) }
    var schoolName by remember(current) { mutableStateOf(current.schoolName) }
    var gudepNumber by remember(current) { mutableStateOf(current.gudepNumber) }
    var kwarranName by remember(current) { mutableStateOf(current.kwarranName) }
    var reguPutraName by remember(current) { mutableStateOf(current.reguPutraName) }
    var reguPutriName by remember(current) { mutableStateOf(current.reguPutriName) }
    var tagline by remember(current) { mutableStateOf(current.tagline) }
    var heroBannerNote by remember(current) { mutableStateOf(current.heroBannerNote) }
    var customLogoUri by remember(current) { mutableStateOf(current.customLogoUri) }
    var customHeroBannerUri by remember(current) { mutableStateOf(current.customHeroBannerUri) }
    var customLearningImageUri by remember(current) { mutableStateOf(current.customLearningImageUri) }
    var customQuizImageUri by remember(current) { mutableStateOf(current.customQuizImageUri) }
    var customAgendaImageUri by remember(current) { mutableStateOf(current.customAgendaImageUri) }
    var customAchievementsImageUri by remember(current) { mutableStateOf(current.customAchievementsImageUri) }
    var customGalleryFallbackUri by remember(current) { mutableStateOf(current.customGalleryFallbackUri) }
    var themeColorKey by remember(current) { mutableStateOf(current.themeColorKey) }
    var themeMode by remember(current) { mutableStateOf(current.themeMode) }
    var allowLearning by remember(current) { mutableStateOf(current.studentAllowLearning) }
    var allowQuiz by remember(current) { mutableStateOf(current.studentAllowQuiz) }
    var allowAgenda by remember(current) { mutableStateOf(current.studentAllowAgenda) }
    var allowAssessment by remember(current) { mutableStateOf(current.studentAllowAssessment) }
    var allowSkuSkk by remember(current) { mutableStateOf(current.studentAllowSkuSkk) }
    var allowAchievements by remember(current) { mutableStateOf(current.studentAllowAchievements) }
    var allowGallery by remember(current) { mutableStateOf(current.studentAllowGallery) }
    var allowQrCard by remember(current) { mutableStateOf(current.studentAllowQrCard) }
    var appUpdateUrl by remember(current) { mutableStateOf(current.appUpdateUrl) }
    var latestAppVersionName by remember(current) {
        mutableStateOf(current.latestAppVersionName.ifBlank { BuildConfig.VERSION_NAME })
    }
    var notifyStudentUpdate by remember(current) {
        mutableStateOf(
            current.isNewerThan(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME) ||
                current.latestAppVersionCode > BuildConfig.VERSION_CODE.toLong()
        )
    }

    LaunchedEffect(current) {
        appName = current.appName
        appSubtitle = current.appSubtitle
        schoolName = current.schoolName
        gudepNumber = current.gudepNumber
        kwarranName = current.kwarranName
        reguPutraName = current.reguPutraName
        reguPutriName = current.reguPutriName
        tagline = current.tagline
        heroBannerNote = current.heroBannerNote
        customLogoUri = current.customLogoUri
        customHeroBannerUri = current.customHeroBannerUri
        customLearningImageUri = current.customLearningImageUri
        customQuizImageUri = current.customQuizImageUri
        customAgendaImageUri = current.customAgendaImageUri
        customAchievementsImageUri = current.customAchievementsImageUri
        customGalleryFallbackUri = current.customGalleryFallbackUri
        themeColorKey = current.themeColorKey
        themeMode = current.themeMode
        allowLearning = current.studentAllowLearning
        allowQuiz = current.studentAllowQuiz
        allowAgenda = current.studentAllowAgenda
        allowAssessment = current.studentAllowAssessment
        allowSkuSkk = current.studentAllowSkuSkk
        allowAchievements = current.studentAllowAchievements
        allowGallery = current.studentAllowGallery
        allowQrCard = current.studentAllowQrCard
        appUpdateUrl = current.appUpdateUrl
        latestAppVersionName = current.latestAppVersionName.ifBlank { BuildConfig.VERSION_NAME }
        notifyStudentUpdate = current.isNewerThan(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME) ||
            current.latestAppVersionCode > BuildConfig.VERSION_CODE.toLong()
    }

    var activeImageSlotKey by remember { mutableStateOf<String?>(null) }
    var pendingSlotCrop by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingResetImageSlot by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    val menuImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val slot = activeImageSlotKey
        if (uri != null && slot != null) {
            pendingSlotCrop = slot to uri.toString()
        }
    }

    pendingSlotCrop?.let { (slot, srcModel) ->
        val slotTitle = when (slot) {
            "LOGO" -> "Edit Logo Utama"
            "HERO" -> "Edit Foto Beranda & Login"
            "LEARNING" -> "Edit Gambar Pusat Belajar"
            "QUIZ" -> "Edit Gambar Menu Kuis"
            "AGENDA" -> "Edit Gambar Menu Agenda"
            "ACHIEVEMENTS" -> "Edit Gambar Menu Prestasi"
            else -> "Edit Gambar Default Galeri"
        }
        val isLogo = slot == "LOGO"
        val slotLengths = mapOf(
            "LOGO" to customLogoUri.length,
            "HERO" to customHeroBannerUri.length,
            "LEARNING" to customLearningImageUri.length,
            "QUIZ" to customQuizImageUri.length,
            "AGENDA" to customAgendaImageUri.length,
            "ACHIEVEMENTS" to customAchievementsImageUri.length,
            "GALLERY" to customGalleryFallbackUri.length
        )
        val otherSlotsTotalLen = slotLengths.filterKeys { it != slot }.values.sum()
        val dynamicMaxChars = if (isLogo) {
            (940_000 - otherSlotsTotalLen).coerceIn(100_000, 220_000)
        } else {
            (940_000 - otherSlotsTotalLen).coerceIn(135_000, 320_000)
        }
        PhotoCropResizeDialog(
            sourceModel = srcModel,
            title = slotTitle,
            maxBase64Chars = dynamicMaxChars,
            aspectRatio = if (isLogo) 1f else 16f / 9f,
            onDismiss = { pendingSlotCrop = null },
            onApply = { savedUri ->
                when (slot) {
                    "LOGO" -> customLogoUri = savedUri
                    "HERO" -> customHeroBannerUri = savedUri
                    "LEARNING" -> customLearningImageUri = savedUri
                    "QUIZ" -> customQuizImageUri = savedUri
                    "AGENDA" -> customAgendaImageUri = savedUri
                    "ACHIEVEMENTS" -> customAchievementsImageUri = savedUri
                    "GALLERY" -> customGalleryFallbackUri = savedUri
                }
                pendingSlotCrop = null
            }
        )
    }

    pendingResetImageSlot?.let { (label, resetAction) ->
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Gambar kustom untuk \"$label\" akan dihapus dan dikembalikan ke ilustrasi bawaan.",
            confirmLabel = "Hapus",
            onDismiss = { pendingResetImageSlot = null },
            onConfirm = {
                resetAction()
                pendingResetImageSlot = null
            }
        )
    }

    val primaryColor = MaterialTheme.colorScheme.primary

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionHeader(
            title = "Studio Pengaturan Aplikasi",
            subtitle = "Ubah nama, identitas gudep, warna tema, gambar tiap menu, dan fitur siswa langsung di dalam aplikasi."
        )

        // 1. Theme & Visual Style
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = primaryColor)
                    Text("Warna Tema & Mode Tampilan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val paletteColors = mapOf(
                        AppThemePalette.MERAH.key to Color(0xFFB71C1C),
                        AppThemePalette.COKLAT.key to Color(0xFF7C2D12),
                        AppThemePalette.BIRU.key to Color(0xFF1D4ED8),
                        AppThemePalette.HIJAU.key to Color(0xFF15803D),
                        AppThemePalette.UNGU.key to Color(0xFF6D28D9)
                    )
                    AppThemePalette.entries.forEach { pal ->
                        val swatch = paletteColors[pal.key] ?: primaryColor
                        val selected = themeColorKey == pal.key
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { themeColorKey = pal.key }
                                .padding(vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .then(
                                        if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = pal.label, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                            Text(
                                text = pal.label.substringBefore(" "),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                val modes = AppThemeMode.entries
                BaristamaSegmentedTabs(
                    tabs = modes.map { PillTabItem(it.label) },
                    selectedIndex = modes.indexOfFirst { it.key == themeMode }.coerceAtLeast(0),
                    onSelect = { idx -> themeMode = modes[idx].key }
                )
            }
        }

        // 1B. Per-menu custom images (Admin can replace built-in illustrations)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = primaryColor)
                    Column {
                        Text("Foto & Gambar Setiap Menu Aplikasi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Ganti gambar bawaan di tiap menu dengan foto kegiatan atau logo asli gugus depan Anda.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider()

                val menuSlots = listOf(
                    Triple("LOGO", "Logo Utama & Ikon Header", customLogoUri) to { customLogoUri = "" },
                    Triple("HERO", "Banner Beranda & Halaman Login", customHeroBannerUri) to { customHeroBannerUri = "" },
                    Triple("LEARNING", "Header Menu Pusat Belajar", customLearningImageUri) to { customLearningImageUri = "" },
                    Triple("QUIZ", "Header Menu Kuis & Evaluasi", customQuizImageUri) to { customQuizImageUri = "" },
                    Triple("AGENDA", "Header Menu Agenda Kegiatan", customAgendaImageUri) to { customAgendaImageUri = "" },
                    Triple("ACHIEVEMENTS", "Banner Menu Prestasi & Piala", customAchievementsImageUri) to { customAchievementsImageUri = "" },
                    Triple("GALLERY", "Gambar Default Galeri", customGalleryFallbackUri) to { customGalleryFallbackUri = "" }
                )

                menuSlots.forEach { (slotTriple, onReset) ->
                    val (slotKey, slotLabel, uriValue) = slotTriple
                    val previewModel = remember(uriValue) { decodePhotoModel(uriValue) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isLogoSlot = slotKey == "LOGO"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = if (isLogoSlot) Modifier.size(46.dp) else Modifier.width(72.dp).height(40.5.dp)
                            ) {
                                if (previewModel != null) {
                                    AsyncImage(
                                        model = previewModel,
                                        contentDescription = slotLabel,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            Column {
                                Text(slotLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = (if (uriValue.isBlank()) "Bawaan" else "Kustom cloud") +
                                        if (isLogoSlot) " • 1:1" else " • 16:9",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uriValue.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else primaryColor
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    activeImageSlotKey = slotKey
                                    menuImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(if (uriValue.isBlank()) "Ubah" else "Ganti", style = MaterialTheme.typography.labelSmall)
                            }
                            if (uriValue.isNotBlank()) {
                                TextButton(
                                    onClick = { pendingResetImageSlot = slotLabel to onReset },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Identity & Labels
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Identitas & Teks Aplikasi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("Nama Aplikasi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = appSubtitle, onValueChange = { appSubtitle = it }, label = { Text("Subjudul Sistem") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = schoolName, onValueChange = { schoolName = it }, label = { Text("Nama Sekolah / Basis") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = gudepNumber, onValueChange = { gudepNumber = it }, label = { Text("No. Gudep") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = kwarranName, onValueChange = { kwarranName = it }, label = { Text("Kwarran") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = reguPutraName, onValueChange = { reguPutraName = it }, label = { Text("Regu Putra") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = reguPutriName, onValueChange = { reguPutriName = it }, label = { Text("Regu Putri") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = tagline, onValueChange = { tagline = it }, label = { Text("Tagline / Motto") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = heroBannerNote, onValueChange = { heroBannerNote = it }, label = { Text("Pesan Banner Beranda (Opsional)") }, modifier = Modifier.fillMaxWidth())
            }
        }

        // 3. Student Feature Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Kontrol Fitur Anggota (Siswa)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "Atur menu apa saja yang muncul saat Anggota login dengan Username & PIN. Fitur Admin (Absensi, Input Nilai, Rekap, Inventaris) tetap terkunci untuk Admin/Pembina.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ToggleConfigRow("Pusat Belajar Pramuka", allowLearning) { allowLearning = it }
                ToggleConfigRow("Kuis & Evaluasi", allowQuiz) { allowQuiz = it }
                ToggleConfigRow("Agenda Kegiatan", allowAgenda) { allowAgenda = it }
                ToggleConfigRow("Lihat Penilaian Pribadi", allowAssessment) { allowAssessment = it }
                ToggleConfigRow("Tabel SKU & SKK", allowSkuSkk) { allowSkuSkk = it }
                ToggleConfigRow("Lihat Prestasi Gudep", allowAchievements) { allowAchievements = it }
                ToggleConfigRow("Galeri Dokumentasi", allowGallery) { allowGallery = it }
                ToggleConfigRow("Kartu Anggota Digital & QR", allowQrCard) { allowQrCard = it }
            }
        }

        // 4. App Version Sync, Direct .apk Upload & Optional Google Drive Update Link
        FadeInBlock {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = primaryColor)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pembaruan Aplikasi Langsung (.apk) & Link", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Versi aplikasi Admin saat ini: v${BuildConfig.VERSION_NAME} (Kode ${BuildConfig.VERSION_CODE}). Sisipkan file .apk agar siswa bisa mengunduh dan memperbarui langsung tanpa repot ke Google Drive.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider()

                    // Direct APK upload card
                    Surface(
                        color = if (current.hasDirectApk) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (current.hasDirectApk) primaryColor.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (current.hasDirectApk) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "APK Langsung Tersedia: ${current.appApkFileName.ifBlank { "Baristama.apk" }}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = primaryColor
                                        )
                                        Text(
                                            text = "Versi v${current.latestAppVersionName.ifBlank { current.latestAppVersionCode.toString() }} • ${ApkUpdateUtils.formatFileSize(current.appApkFileSizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "APK aktif",
                                        tint = primaryColor
                                    )
                                }
                            } else {
                                Text(
                                    text = "Belum ada file .apk langsung diunggah. Pilih file .apk dari HP Anda agar siswa dapat menekan 'Update Aplikasi' langsung di menu Tentang Aplikasi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (apkTransferProgress != null) {
                                val (done, total) = apkTransferProgress
                                val isPreparing = total <= 1 && done == 0
                                val frac = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                val pct = (frac * 100f).toInt().coerceIn(0, 100)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = apkTransferLabel ?: "Mengunggah APK...",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = primaryColor
                                            )
                                            if (!isPreparing) {
                                                Text(
                                                    text = "$pct% ($done/$total bagian)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = onCancelApkTransfer,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("admin_cancel_apk_x_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Batalkan unggah APK",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    if (isPreparing) {
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            progress = { frac },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (apkTransferProgress != null) {
                                    OutlinedButton(
                                        onClick = onCancelApkTransfer,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_cancel_apk_button")
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Batalkan Upload APK", fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = onPickApkClick,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_upload_apk_button")
                                    ) {
                                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (current.hasDirectApk) "Ganti File .apk" else "Sisipkan File .apk")
                                    }
                                    if (current.hasDirectApk) {
                                        OutlinedButton(
                                            onClick = onClearApk,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_clear_apk_button")
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Hapus file APK", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Hapus")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = appUpdateUrl,
                        onValueChange = { appUpdateUrl = it },
                        label = { Text("Link Google Drive Update Aplikasi (Opsional)") },
                        placeholder = { Text("https://drive.google.com/...") },
                        trailingIcon = {
                            if (appUpdateUrl.isNotBlank()) {
                                IconButton(onClick = { appUpdateUrl = "" }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Hapus link")
                                }
                            }
                        },
                        supportingText = {
                            Text("Opsional — boleh dikosongkan jika sudah menyisipkan file .apk di atas.")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_update_url_input")
                    )
                    OutlinedTextField(
                        value = latestAppVersionName,
                        onValueChange = { newVal ->
                            latestAppVersionName = newVal
                            if (newVal.trim().isNotBlank() && newVal.trim() != BuildConfig.VERSION_NAME.trim()) {
                                notifyStudentUpdate = true
                            }
                        },
                        label = { Text("Versi Terbaru untuk Siswa") },
                        placeholder = { Text(BuildConfig.VERSION_NAME) },
                        supportingText = {
                            Text("Samakan dengan versi APK terbaru agar sistem membandingkan versi siswa dengan Admin.")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_latest_version_input")
                    )
                    ToggleConfigRow(
                        label = "Munculkan Notifikasi Update di Akun Siswa",
                        checked = notifyStudentUpdate
                    ) { notifyStudentUpdate = it }
                }
            }
        }

        Button(
            onClick = {
                val resolvedVersionCode = if (notifyStudentUpdate) {
                    maxOf(current.latestAppVersionCode, BuildConfig.VERSION_CODE.toLong() + 1L)
                } else {
                    BuildConfig.VERSION_CODE.toLong().coerceAtLeast(1L)
                }
                val resolvedVersionName = latestAppVersionName.trim().ifBlank { BuildConfig.VERSION_NAME }
                onSave(
                    current.copy(
                        appName = appName,
                        appSubtitle = appSubtitle,
                        schoolName = schoolName,
                        gudepNumber = gudepNumber,
                        kwarranName = kwarranName,
                        reguPutraName = reguPutraName,
                        reguPutriName = reguPutriName,
                        tagline = tagline,
                        heroBannerNote = heroBannerNote,
                        customLogoUri = customLogoUri,
                        customHeroBannerUri = customHeroBannerUri,
                        customLearningImageUri = customLearningImageUri,
                        customQuizImageUri = customQuizImageUri,
                        customAgendaImageUri = customAgendaImageUri,
                        customAchievementsImageUri = customAchievementsImageUri,
                        customGalleryFallbackUri = customGalleryFallbackUri,
                        themeColorKey = themeColorKey,
                        themeMode = themeMode,
                        studentAllowLearning = allowLearning,
                        studentAllowQuiz = allowQuiz,
                        studentAllowAgenda = allowAgenda,
                        studentAllowAssessment = allowAssessment,
                        studentAllowSkuSkk = allowSkuSkk,
                        studentAllowAchievements = allowAchievements,
                        studentAllowGallery = allowGallery,
                        studentAllowQrCard = allowQrCard,
                        appUpdateUrl = appUpdateUrl.trim(),
                        latestAppVersionCode = resolvedVersionCode,
                        latestAppVersionName = resolvedVersionName
                    )
                )
            },
            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_app_config_button")
        ) {
            Icon(Icons.Rounded.Save, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Simpan & Terapkan Perubahan", fontWeight = FontWeight.Bold)
        }

        OutlinedButton(
            onClick = onRequestResetDefault,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Pulihkan Pengaturan Bawaan")
        }
    }
}

@Composable
private fun ToggleConfigRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun StaffAccountDialog(
    initial: StaffAccount?,
    members: List<ScoutMember>,
    existingAccounts: List<StaffAccount> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (StaffAccount) -> Unit
) {
    val stateKey = remember(
        initial?.id,
        initial?.username,
        initial?.pinCode,
        initial?.fullName,
        initial?.role,
        initial?.linkedMemberId,
        initial?.active
    ) {
        "${initial?.id.orEmpty()}|${initial?.username.orEmpty()}|${initial?.pinCode.orEmpty()}|${initial?.fullName.orEmpty()}|${initial?.role.orEmpty()}|${initial?.linkedMemberId.orEmpty()}|${initial?.active ?: true}"
    }

    var username by remember(stateKey) {
        mutableStateOf((initial?.username ?: "").trim().filterNot { it.isWhitespace() }.removePrefix("@"))
    }
    var fullName by remember(stateKey) {
        mutableStateOf(initial?.fullName ?: "")
    }
    var pinCode by remember(stateKey) {
        mutableStateOf((initial?.pinCode ?: "").trim().filter { it.isLetterOrDigit() })
    }
    var roleName by remember(stateKey) {
        mutableStateOf(initial?.appRole?.name ?: AppRole.ANGGOTA.name)
    }
    var linkedMemberId by remember(stateKey) {
        val raw = initial?.linkedMemberId.orEmpty().trim()
        val exists = raw.isNotBlank() && (members.isEmpty() || members.any { it.id == raw })
        val autoResolved = if (exists) {
            raw
        } else if (initial != null && initial.appRole == AppRole.ANGGOTA) {
            val initName = initial.fullName.trim().replace(Regex("\\s+"), " ")
            val initUser = initial.username.trim().filterNot { it.isWhitespace() }.removePrefix("@")
            members.firstOrNull {
                it.fullName.trim().replace(Regex("\\s+"), " ").equals(initName, ignoreCase = true) ||
                    it.nia.trim().equals(initUser, ignoreCase = true)
            }?.id.orEmpty()
        } else {
            ""
        }
        mutableStateOf(autoResolved)
    }
    var active by remember(stateKey) {
        mutableStateOf(initial?.active ?: true)
    }
    var showMemberPicker by remember { mutableStateOf(false) }
    var memberSearchQuery by remember { mutableStateOf("") }

    val cleanUsername = username.trim().filterNot { it.isWhitespace() }.removePrefix("@")
    val cleanPin = pinCode.trim().filter { it.isLetterOrDigit() }
    val editingId = initial?.id?.trim().orEmpty()
    val duplicateOwner = if (cleanUsername.length >= 2) {
        existingAccounts.firstOrNull { acc ->
            val accId = acc.id.trim()
            val isSameAccount = (editingId.isNotBlank() && accId == editingId) ||
                (editingId.isBlank() && linkedMemberId.isNotBlank() && acc.linkedMemberId == linkedMemberId)
            accId.isNotBlank() &&
                !isSameAccount &&
                acc.username.trim().filterNot { it.isWhitespace() }.removePrefix("@")
                    .equals(cleanUsername, ignoreCase = true)
        }
    } else {
        null
    }
    val isDuplicateUsername = duplicateOwner != null

    val linkedMember = remember(members, linkedMemberId) {
        if (linkedMemberId.isBlank()) null else members.firstOrNull { it.id == linkedMemberId }
    }

    val validationHint = when {
        fullName.trim().length < 2 -> "Isi nama lengkap minimal 2 huruf."
        cleanUsername.length < 2 -> "Isi username minimal 2 karakter (tanpa spasi)."
        isDuplicateUsername -> "Username sudah dipakai akun lain."
        cleanPin.length < 4 -> "PIN login minimal 4 karakter."
        else -> null
    }
    val canSave = validationHint == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editingId.isBlank()) "Buat Akun Login (Username & PIN)" else "Edit & Sinkronkan Akun PIN") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Nama Lengkap") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_dialog_fullname_input")
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.filter { ch -> !ch.isWhitespace() && ch != '@' } },
                    label = { Text("Username (tanpa spasi & @)") },
                    supportingText = {
                        Text(
                            if (duplicateOwner != null) {
                                "Username \"$cleanUsername\" sudah digunakan oleh ${duplicateOwner.fullName}."
                            } else {
                                "Siswa mengetik username ini tanpa tanda @."
                            },
                            color = if (isDuplicateUsername) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    },
                    isError = isDuplicateUsername,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_dialog_username_input")
                )
                OutlinedTextField(
                    value = pinCode,
                    onValueChange = { pinCode = it.filter { ch -> ch.isLetterOrDigit() } },
                    label = { Text("PIN Login (minimal 4 karakter)") },
                    supportingText = { Text("Boleh angka atau huruf tanpa spasi.") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_dialog_pin_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Peran Hak Akses",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = roleName == AppRole.ANGGOTA.name,
                            onClick = { roleName = AppRole.ANGGOTA.name },
                            label = { Text("Anggota (Siswa)") },
                            leadingIcon = if (roleName == AppRole.ANGGOTA.name) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("staff_dialog_role_anggota")
                        )
                        FilterChip(
                            selected = roleName == AppRole.PEMBINA.name,
                            onClick = { roleName = AppRole.PEMBINA.name },
                            label = { Text("Pembina") },
                            leadingIcon = if (roleName == AppRole.PEMBINA.name) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("staff_dialog_role_pembina")
                        )
                    }
                }

                if (members.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Hubungkan ke Data Anggota (Absensi & KTA)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedCard(
                            onClick = {
                                memberSearchQuery = ""
                                showMemberPicker = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (linkedMember != null) Color(0xFF16A34A)
                                else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("staff_dialog_pick_member")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Badge,
                                    contentDescription = null,
                                    tint = if (linkedMember != null) Color(0xFF16A34A) else MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = linkedMember?.fullName ?: "Tidak Terhubung (Ketuk untuk pilih siswa)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = linkedMember?.let {
                                            "NIA ${it.nia} • ${it.className} • ${it.regu}"
                                        } ?: "Wajib dipilih untuk akun Anggota agar absensi sinkron",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (linkedMember != null) "Ubah" else "Pilih",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (linkedMember != null) {
                            Surface(
                                color = Color(0xFF16A34A).copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF16A34A),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Tersinkron ke Absensi & KTA: ${linkedMember.fullName} (${linkedMember.nia})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF16A34A),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        } else if (roleName == AppRole.ANGGOTA.name) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Belum tertaut ke anggota — pilih siswa di atas agar absensi sinkron",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Akun Aktif (Izinkan Login)", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = active,
                        onCheckedChange = { active = it },
                        modifier = Modifier.testTag("staff_dialog_active_switch")
                    )
                }

                if (validationHint != null) {
                    Text(
                        text = validationHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        (initial ?: StaffAccount()).copy(
                            username = cleanUsername,
                            fullName = fullName.trim(),
                            pinCode = cleanPin,
                            role = roleName,
                            linkedMemberId = linkedMemberId,
                            active = active
                        )
                    )
                },
                enabled = canSave,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("staff_dialog_save_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("staff_dialog_cancel_button")
            ) {
                Text("Batal")
            }
        }
    )

    if (showMemberPicker) {
        val filteredRoster = remember(members, memberSearchQuery) {
            val q = memberSearchQuery.trim()
            val sorted = members.sortedBy { it.fullName.lowercase() }
            if (q.isBlank()) sorted
            else sorted.filter { m ->
                m.fullName.contains(q, ignoreCase = true) ||
                    m.nia.contains(q, ignoreCase = true) ||
                    m.regu.contains(q, ignoreCase = true) ||
                    m.className.contains(q, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { showMemberPicker = false },
            title = { Text("Pilih Siswa (Sinkron Absensi & KTA)") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = memberSearchQuery,
                        onValueChange = { memberSearchQuery = it },
                        label = { Text("Cari nama, NIA, atau kelas...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (memberSearchQuery.isNotBlank()) {
                                IconButton(onClick = { memberSearchQuery = "" }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Bersihkan pencarian")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("staff_dialog_member_search_input")
                    )

                    Surface(
                        onClick = {
                            linkedMemberId = ""
                            showMemberPicker = false
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (linkedMemberId.isBlank()) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (linkedMemberId.isBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("staff_dialog_unlink_member")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Tidak Terhubung",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (linkedMemberId.isBlank()) {
                                Icon(Icons.Rounded.Check, contentDescription = "Dipilih", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredRoster, key = { it.id }) { matched ->
                            val isSelected = matched.id == linkedMemberId
                            Surface(
                                onClick = {
                                    val previousLinkedName = members.firstOrNull { it.id == linkedMemberId }?.fullName
                                    linkedMemberId = matched.id
                                    if (fullName.isBlank() ||
                                        (!previousLinkedName.isNullOrBlank() &&
                                            fullName.trim().equals(previousLinkedName.trim(), ignoreCase = true))
                                    ) {
                                        fullName = matched.fullName
                                    }
                                    if (username.isBlank()) {
                                        val base = matched.fullName.lowercase()
                                            .filter { it.isLetterOrDigit() }
                                            .take(12)
                                        val usedSet = existingAccounts
                                            .filter { it.id != initial?.id }
                                            .map {
                                                it.username.trim().filterNot { ch -> ch.isWhitespace() }
                                                    .removePrefix("@").lowercase()
                                            }
                                            .toSet()
                                        username = if (base !in usedSet) {
                                            base
                                        } else {
                                            val suffix = matched.nia.filter { it.isLetterOrDigit() }.takeLast(3)
                                            "${base.take(9)}$suffix"
                                        }
                                    }
                                    if (pinCode.isBlank()) {
                                        pinCode = matched.nia.filter { it.isDigit() }.takeLast(4).padStart(4, '1')
                                    }
                                    showMemberPicker = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("staff_dialog_member_option_${matched.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = matched.fullName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "NIA ${matched.nia} • ${matched.className} • ${matched.regu}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = "Dipilih",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showMemberPicker = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Tutup")
                }
            }
        )
    }
}
