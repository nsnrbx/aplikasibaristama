package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.model.AppRole
import com.example.ui.components.BaristamaEmblem
import com.example.ui.components.FadeInBlock
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.theme.StatusHadir
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.util.ApkInstallLaunchResult
import com.example.util.ApkUpdateUtils
import java.io.File

@Composable
fun AboutAppScreen(viewModel: BaristamaViewModel) {
    val context = LocalContext.current
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val appConfig by viewModel.appConfigState.collectAsStateWithLifecycle()
    val apkTransferProgress by viewModel.apkTransferProgress.collectAsStateWithLifecycle()
    val apkTransferLabel by viewModel.apkTransferLabel.collectAsStateWithLifecycle()
    val fallbackConfig = LocalBaristamaConfig.current
    val resolvedConfig = if (appConfig.appName.isNotBlank()) appConfig else fallbackConfig
    val isAdminOwner = activeRole == AppRole.ADMIN && !viewModel.isMemberPinSession
    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer

    var pendingInstallFile by remember { mutableStateOf<File?>(null) }
    var showUnknownSourcesDialog by remember { mutableStateOf(false) }

    val apkFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            viewModel.uploadAppUpdateApk(context, uri)
        }
    }

    var adminUpdateUrl by remember(resolvedConfig.appUpdateUrl) { mutableStateOf(resolvedConfig.appUpdateUrl) }
    var adminLatestVersionName by remember(resolvedConfig.latestAppVersionName) {
        mutableStateOf(resolvedConfig.latestAppVersionName.ifBlank { BuildConfig.VERSION_NAME })
    }
    var adminNotifyUpdate by remember(
        resolvedConfig.latestAppVersionCode,
        resolvedConfig.latestAppVersionName,
        resolvedConfig.appUpdateUrl,
        resolvedConfig.appApkUpdateId
    ) {
        mutableStateOf(
            resolvedConfig.isNewerThan(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME) ||
                resolvedConfig.hasDirectApk
        )
    }

    val hasUpdateAvailable = resolvedConfig.isNewerThan(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
    val canDirectApkUpdate = resolvedConfig.hasDirectApk
    val canOpenUpdateLink = resolvedConfig.hasValidUpdateUrl
    val hasAnyOption = canDirectApkUpdate || canOpenUpdateLink
    val remoteVersionDiffers = resolvedConfig.latestAppVersionCode > BuildConfig.VERSION_CODE.toLong() ||
        (resolvedConfig.latestAppVersionName.isNotBlank() &&
            resolvedConfig.latestAppVersionName.trim() != BuildConfig.VERSION_NAME.trim())
    val targetVersionText = resolvedConfig.latestAppVersionName.trim()
        .ifBlank { BuildConfig.VERSION_NAME }

    fun triggerDirectInstall() {
        viewModel.downloadAndPrepareUpdateApk(context, resolvedConfig) { apkFile ->
            when (val res = ApkUpdateUtils.installApkFile(context, apkFile)) {
                ApkInstallLaunchResult.Launched -> {
                    viewModel.showMessage("Membuka installer Baristama...")
                }
                ApkInstallLaunchResult.NeedsUnknownSourcesPermission -> {
                    pendingInstallFile = apkFile
                    showUnknownSourcesDialog = true
                }
                is ApkInstallLaunchResult.Failed -> {
                    viewModel.showMessage(res.message)
                }
            }
        }
    }

    fun openOptionalDriveLink() {
        runCatching {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(resolvedConfig.normalizedUpdateUrl)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { err ->
            viewModel.showMessage("Gagal membuka link update: ${err.localizedMessage}")
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .testTag("about_app_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                FadeInBlock(delayMillis = 0) {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            primaryContainer.copy(alpha = 0.45f),
                                            MaterialTheme.colorScheme.surfaceContainerLowest
                                        )
                                    )
                                )
                                .padding(22.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BaristamaEmblem(size = 76.dp)
                                Text(
                                    text = "Baristama",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = resolvedConfig.appSubtitle.ifBlank { "Scout Management System" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = primaryColor.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = "Versi ${BuildConfig.VERSION_NAME}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = primaryColor,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                    Surface(
                                        color = ScoutGoldContainer,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = "Gudep ${resolvedConfig.gudepNumber}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = ScoutOnGoldContainer,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                FadeInBlock(delayMillis = 40) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Info, contentDescription = null, tint = primaryColor)
                                Text(
                                    text = "Informasi Pengembang & Pembinaan",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            HorizontalDivider()

                            AboutPersonRow(
                                icon = Icons.Rounded.Code,
                                roleLabel = "Admin Pengembang",
                                personName = "Insan Rabani",
                                accentColor = primaryColor
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            AboutPersonRow(
                                icon = Icons.Rounded.VerifiedUser,
                                roleLabel = "Pembina Pramuka",
                                personName = "Iwa Wibawa, S.Kom.I., MS",
                                accentColor = primaryColor
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            AboutPersonRow(
                                icon = Icons.Rounded.Groups,
                                roleLabel = "Bindamping",
                                personName = "Insan Rabani",
                                accentColor = primaryColor
                            )
                        }
                    }
                }
            }

            item {
                FadeInBlock(delayMillis = 80) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = ScoutGoldContainer.copy(alpha = 0.48f)),
                        border = BorderStroke(1.dp, ScoutGold.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = ScoutGoldContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.School,
                                        contentDescription = null,
                                        tint = ScoutOnGoldContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Aplikasi ini hanya dibuat untuk kepentingan pendidikan kepramukaan Gerakan Pramuka SDN Kencana Indah 02 ⚜️",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (isAdminOwner) {
                item {
                    FadeInBlock(delayMillis = 100) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("about_admin_apk_manage_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        color = primaryContainer,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.SystemUpdate,
                                                contentDescription = null,
                                                tint = primaryColor,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Kelola Update Aplikasi (Admin)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Sisipkan file .apk langsung di sini agar siswa dapat memperbarui aplikasi tanpa perlu link Google Drive. Jika kuota tulis harian server penuh, gunakan Link Google Drive (opsional).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                HorizontalDivider()

                                Surface(
                                    color = if (resolvedConfig.hasDirectApk) {
                                        primaryContainer.copy(alpha = 0.42f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (resolvedConfig.hasDirectApk) primaryColor.copy(alpha = 0.4f)
                                        else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (resolvedConfig.hasDirectApk) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "APK Tersedia: ${resolvedConfig.appApkFileName.ifBlank { "Baristama.apk" }}",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = primaryColor
                                                    )
                                                    Text(
                                                        text = "Versi v${resolvedConfig.latestAppVersionName.ifBlank { resolvedConfig.latestAppVersionCode.toString() }} • ${ApkUpdateUtils.formatFileSize(resolvedConfig.appApkFileSizeBytes)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Icon(
                                                    Icons.Rounded.CheckCircle,
                                                    contentDescription = "APK siap",
                                                    tint = primaryColor
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = "Belum ada file .apk yang disisipkan. Ketuk tombol di bawah untuk memilih file .apk dari penyimpanan HP.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        if (apkTransferProgress != null) {
                                            val (done, total) = apkTransferProgress!!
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
                                                        onClick = { viewModel.cancelApkTransfer() },
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .testTag("about_admin_cancel_apk_x_button")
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
                                                    onClick = { viewModel.cancelApkTransfer() },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .testTag("about_admin_cancel_apk_button")
                                                ) {
                                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Batalkan Upload APK", fontWeight = FontWeight.Bold)
                                                }
                                            } else {
                                                FilledTonalButton(
                                                    onClick = { apkFilePicker.launch(arrayOf("*/*")) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("about_admin_upload_apk_button")
                                                ) {
                                                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(if (resolvedConfig.hasDirectApk) "Ganti File .apk" else "Sisipkan File .apk")
                                                }
                                                if (resolvedConfig.hasDirectApk) {
                                                    OutlinedButton(
                                                        onClick = { viewModel.clearUploadedUpdateApk() },
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .testTag("about_admin_clear_apk_button")
                                                    ) {
                                                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus APK", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Hapus")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = adminUpdateUrl,
                                    onValueChange = { adminUpdateUrl = it },
                                    label = { Text("Link Google Drive (Opsional)") },
                                    placeholder = { Text("https://drive.google.com/...") },
                                    trailingIcon = {
                                        if (adminUpdateUrl.isNotBlank()) {
                                            IconButton(onClick = { adminUpdateUrl = "" }) {
                                                Icon(Icons.Rounded.Clear, contentDescription = "Hapus link")
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("about_admin_update_url_input")
                                )

                                OutlinedTextField(
                                    value = adminLatestVersionName,
                                    onValueChange = { newVal ->
                                        adminLatestVersionName = newVal
                                        if (newVal.trim().isNotBlank() && newVal.trim() != BuildConfig.VERSION_NAME.trim()) {
                                            adminNotifyUpdate = true
                                        }
                                    },
                                    label = { Text("Versi Terbaru untuk Siswa") },
                                    placeholder = { Text(BuildConfig.VERSION_NAME) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("about_admin_latest_version_input")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Munculkan notifikasi update ke siswa",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = adminNotifyUpdate,
                                        onCheckedChange = { adminNotifyUpdate = it }
                                    )
                                }

                                Button(
                                    onClick = {
                                        val targetVersionCode = if (adminNotifyUpdate) {
                                            maxOf(resolvedConfig.latestAppVersionCode, BuildConfig.VERSION_CODE.toLong() + 1L)
                                        } else {
                                            BuildConfig.VERSION_CODE.toLong().coerceAtLeast(1L)
                                        }
                                        val targetVersionName = adminLatestVersionName.trim()
                                            .ifBlank { BuildConfig.VERSION_NAME }
                                        viewModel.saveAppConfig(
                                            resolvedConfig.copy(
                                                appUpdateUrl = adminUpdateUrl.trim(),
                                                latestAppVersionCode = targetVersionCode,
                                                latestAppVersionName = targetVersionName
                                            )
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("about_admin_save_update_button")
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Simpan Pengaturan Update", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            item {
                FadeInBlock(delayMillis = 120) {
                    val highlightUpdate = hasUpdateAvailable && hasAnyOption
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (highlightUpdate) {
                                primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            }
                        ),
                        border = BorderStroke(
                            width = if (highlightUpdate) 1.5.dp else 1.dp,
                            color = if (highlightUpdate) primaryColor else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("about_update_app_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    color = if (highlightUpdate || canDirectApkUpdate) primaryColor else StatusHadir.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (highlightUpdate || canDirectApkUpdate) Icons.Rounded.SystemUpdate else Icons.Rounded.CheckCircle,
                                            contentDescription = "Update aplikasi",
                                            tint = if (highlightUpdate || canDirectApkUpdate) Color.White else StatusHadir,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "Update aplikasi ke versi terbaru",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = when {
                                            highlightUpdate && canDirectApkUpdate ->
                                                "Tersedia pembaruan v$targetVersionText (${ApkUpdateUtils.formatFileSize(resolvedConfig.appApkFileSizeBytes)}). Ketuk Update Aplikasi untuk pasang langsung."
                                            highlightUpdate && canOpenUpdateLink ->
                                                "Tersedia pembaruan v$targetVersionText (saat ini ${BuildConfig.VERSION_NAME}). Ketuk untuk mengunduh."
                                            canDirectApkUpdate ->
                                                "Versi terpasang ${BuildConfig.VERSION_NAME}. Paket APK (${resolvedConfig.appApkFileName.ifBlank { "Baristama.apk" }}) tersedia untuk dipasang ulang jika perlu."
                                            remoteVersionDiffers && !hasAnyOption ->
                                                "Versi baru tersedia ($targetVersionText), menunggu Admin menyisipkan APK atau tautan."
                                            else ->
                                                "Versi saat ini (${BuildConfig.VERSION_NAME}) sudah sama dengan versi terbaru Admin."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (highlightUpdate) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (apkTransferProgress != null) {
                                val (done, total) = apkTransferProgress!!
                                val frac = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                val pct = (frac * 100f).toInt().coerceIn(0, 100)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${apkTransferLabel ?: "Mengunduh pembaruan"} ($pct%)",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = primaryColor,
                                            modifier = Modifier.weight(1f)
                                        )
                                        androidx.compose.material3.IconButton(
                                            onClick = { viewModel.cancelApkTransfer() },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("about_cancel_download_x_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Batalkan unduhan APK",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { frac },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                }
                            }

                            if (canDirectApkUpdate || canOpenUpdateLink) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (canDirectApkUpdate) {
                                        if (apkTransferProgress != null) {
                                            OutlinedButton(
                                                onClick = { viewModel.cancelApkTransfer() },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("about_cancel_download_button")
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Batalkan", fontWeight = FontWeight.Bold)
                                            }
                                        } else {
                                            Button(
                                                onClick = { triggerDirectInstall() },
                                                colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("about_direct_update_button")
                                            ) {
                                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Update Aplikasi", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    if (canOpenUpdateLink) {
                                        if (canDirectApkUpdate) {
                                            OutlinedButton(
                                                onClick = { openOptionalDriveLink() },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("about_optional_link_button")
                                            ) {
                                                Icon(Icons.Rounded.OpenInNew, contentDescription = "Link opsional", modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Link")
                                            }
                                        } else {
                                            Button(
                                                onClick = { openOptionalDriveLink() },
                                                colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("about_optional_link_button")
                                            ) {
                                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Update via Link", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                FadeInBlock(delayMillis = 150) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Baristama App",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor
                            )
                            Text(
                                text = "© Pramuka SDN Kencana Indah 02 // 2026 Ltd.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showUnknownSourcesDialog) {
        AlertDialog(
            onDismissRequest = { showUnknownSourcesDialog = false },
            title = { Text("Izinkan Pemasangan Aplikasi") },
            text = {
                Text(
                    "Android meminta izin 'Pasang aplikasi tidak dikenal' agar Baristama bisa memperbarui aplikasi langsung. Ketuk Buka Pengaturan, aktifkan izin untuk Baristama, lalu ketuk Lanjutkan Pemasangan."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        ApkUpdateUtils.openUnknownSourcesSettings(context)
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Buka Pengaturan")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = { showUnknownSourcesDialog = false },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Tutup")
                    }
                    pendingInstallFile?.let { file ->
                        TextButton(
                            onClick = {
                                when (val retry = ApkUpdateUtils.installApkFile(context, file)) {
                                    ApkInstallLaunchResult.Launched -> showUnknownSourcesDialog = false
                                    ApkInstallLaunchResult.NeedsUnknownSourcesPermission -> {
                                        viewModel.showMessage("Aktifkan izin pemasangan terlebih dahulu di Pengaturan.")
                                    }
                                    is ApkInstallLaunchResult.Failed -> {
                                        showUnknownSourcesDialog = false
                                        viewModel.showMessage(retry.message)
                                    }
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Pasang Sekarang")
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun AboutPersonRow(
    icon: ImageVector,
    roleLabel: String,
    personName: String,
    accentColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = accentColor.copy(alpha = 0.1f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = roleLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = personName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
