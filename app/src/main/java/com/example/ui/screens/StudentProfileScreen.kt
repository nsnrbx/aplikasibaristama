package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.AppRole
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.PhotoCropResizeDialog
import com.example.ui.components.RoleBadgePill
import com.example.ui.components.SectionHeader
import com.example.ui.components.decodePhotoModel
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.theme.StatusHadir
import com.example.ui.theme.StatusHadirContainer
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.DateUtils
import com.example.util.NetworkQuality
import com.example.util.QrBitmapImage
import com.example.util.rememberNetworkStatus

@Composable
fun StudentProfileScreen(
    viewModel: BaristamaViewModel,
    onSignOut: () -> Unit
) {
    val appConfig = LocalBaristamaConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val portalName by viewModel.activePortalName.collectAsStateWithLifecycle()
    val linkedMemberId by viewModel.linkedMemberId.collectAsStateWithLifecycle()
    val members = ((viewModel.membersState.collectAsStateWithLifecycle().value as? UiState.Success)?.data).orEmpty()
    val (networkStatus, refreshNetwork) = rememberNetworkStatus()

    val myMember = remember(members, linkedMemberId) {
        members.firstOrNull { it.id == linkedMemberId } ?: members.firstOrNull()
    }

    var photoUri by remember(myMember?.id) { mutableStateOf(myMember?.photoUri.orEmpty()) }
    var birthPlace by remember(myMember?.id) { mutableStateOf(myMember?.birthPlace.orEmpty()) }
    var birthDate by remember(myMember?.id) {
        mutableStateOf(
            myMember?.birthDate?.takeIf { it.isNotBlank() }?.let { DateUtils.formatDdMmYyyy(it) }.orEmpty()
        )
    }
    var parentName by remember(myMember?.id) { mutableStateOf(myMember?.parentName.orEmpty()) }
    var parentPhone by remember(myMember?.id) { mutableStateOf(myMember?.parentPhone.orEmpty()) }
    var address by remember(myMember?.id) { mutableStateOf(myMember?.address.orEmpty()) }

    var pendingCropModel by remember { mutableStateOf<String?>(null) }
    var confirmDeletePhoto by remember { mutableStateOf(false) }

    LaunchedEffect(myMember) {
        if (myMember != null) {
            if (myMember.photoUri.isNotBlank() && photoUri.isBlank()) photoUri = myMember.photoUri
            if (myMember.birthPlace.isNotBlank() && birthPlace.isBlank()) birthPlace = myMember.birthPlace
            if (myMember.birthDate.isNotBlank() && birthDate.isBlank()) birthDate = DateUtils.formatDdMmYyyy(myMember.birthDate)
            if (myMember.parentName.isNotBlank() && parentName.isBlank()) parentName = myMember.parentName
            if (myMember.parentPhone.isNotBlank() && parentPhone.isBlank()) parentPhone = myMember.parentPhone
            if (myMember.address.isNotBlank() && address.isBlank()) address = myMember.address
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingCropModel = uri.toString()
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
                    title = "Profil Saya",
                    subtitle = "Perbarui foto profil & biodata diri secara mandiri di cloud Baristama"
                )
            }
        }

        if (myMember == null) {
            item {
                FadeInBlock(delayMillis = 40) {
                    val isPreview = !viewModel.isMemberPinSession && activeRole == AppRole.ANGGOTA
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EmptyStatePanel(
                        icon = Icons.Rounded.Person,
                        title = portalName,
                        subtitle = if (isPreview) {
                            "Mode Pratinjau Anggota. Tambahkan anggota di menu Data Anggota untuk melihat tampilan KTA siswa."
                        } else {
                            "Akun siswa Anda belum tertaut ke data anggota KTA. Minta Admin menautkan akun di menu Pengaturan, atau tekan tombol sinkronisasi di bawah."
                        }
                    )
                    if (viewModel.isMemberPinSession && linkedMemberId.isBlank()) {
                        FilledTonalButton(
                            onClick = { viewModel.refreshStudentSessionSync() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync_student_profile_account_button")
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
            item {
                FadeInBlock(delayMillis = 40) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val avatarModel = remember(photoUri) { decodePhotoModel(photoUri) }
                            if (avatarModel != null) {
                                AsyncImage(
                                    model = avatarModel,
                                    contentDescription = "Foto Profil ${myMember.fullName}",
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(CircleShape)
                                        .background(primaryColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = myMember.fullName.take(1).uppercase(),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = primaryColor
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(myMember.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "NIA ${myMember.nia} • ${myMember.className}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "${myMember.regu} (${myMember.roleInRegu})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = primaryColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RoleBadgePill(activeRole)
                                    Surface(color = StatusHadirContainer, shape = RoundedCornerShape(999.dp)) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(12.dp), tint = StatusHadir)
                                            Text("Sinkron Cloud", style = MaterialTheme.typography.labelSmall, color = StatusHadir)
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("student_change_photo_button")
                            ) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (photoUri.isBlank()) "Unggah Foto" else "Ganti Foto")
                            }
                            if (photoUri.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { pendingCropModel = photoUri }
                                ) {
                                    Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Resize")
                                }
                                OutlinedButton(
                                    onClick = { confirmDeletePhoto = true },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Hapus Foto Profil", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                }
            }

            if (appConfig.studentAllowQrCard) {
                item {
                    FadeInBlock(delayMillis = 70) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                QrBitmapImage(
                                    content = myMember.qrCode.ifBlank { "BARISTAMA:${myMember.nia}" },
                                    contentDescription = "QR KTA ${myMember.fullName}",
                                    modifier = Modifier
                                        .size(86.dp)
                                        .padding(6.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.Badge, contentDescription = null, tint = primaryColor, modifier = Modifier.size(16.dp))
                                    Text("Kartu Tanda Anggota Digital", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    "${appConfig.schoolName} • Gudep ${appConfig.gudepNumber}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(14.dp), tint = primaryColor)
                                    Text(
                                        myMember.qrCode.ifBlank { "BARISTAMA:${myMember.nia}" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = primaryColor
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }

            item {
                FadeInBlock {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Biodata Peserta Didik", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Isian di bawah ini dapat dilengkapi sendiri oleh siswa dan otomatis tersimpan ke akun Anda.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider()
                        OutlinedTextField(
                            value = birthPlace,
                            onValueChange = { birthPlace = it },
                            label = { Text("Tempat Lahir") },
                            placeholder = { Text("Contoh: Bandung") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = birthDate,
                            onValueChange = { birthDate = it },
                            label = { Text("Tanggal Lahir (DD-MM-YYYY)") },
                            placeholder = { Text("Contoh: 15-04-2015") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = parentName,
                            onValueChange = { parentName = it },
                            label = { Text("Nama Orang Tua / Wali") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = parentPhone,
                            onValueChange = { parentPhone = it },
                            label = { Text("No. HP Orang Tua / Wali") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("Alamat Lengkap") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (networkStatus.quality == NetworkQuality.OFFLINE) {
                                    refreshNetwork()
                                    viewModel.showMessage("HP Anda sedang offline. Hubungkan internet (Wi-Fi/Data) agar biodata & foto profil tersimpan permanen di cloud.")
                                    return@Button
                                }
                                val normalizedBirth = if (birthDate.isNotBlank()) DateUtils.formatDdMmYyyy(birthDate) else ""
                                birthDate = normalizedBirth
                                viewModel.saveStudentOwnProfile(
                                    myMember.copy(
                                        birthPlace = birthPlace.trim(),
                                        birthDate = normalizedBirth,
                                        parentName = parentName.trim(),
                                        parentPhone = parentPhone.trim(),
                                        address = address.trim(),
                                        photoUri = photoUri.trim()
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_student_profile_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Simpan Biodata & Foto ke Cloud")
                        }
                    }
                }
                }
            }
        }

        item {
            FadeInBlock {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_profile_logout_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Keluar / Ganti Akun")
                }
            }
        }
    }

    pendingCropModel?.let { srcModel ->
        PhotoCropResizeDialog(
            sourceModel = srcModel,
            title = "Edit & Resize Foto Profil",
            maxBase64Chars = 220_000,
            onDismiss = { pendingCropModel = null },
            onApply = { encodedDataUri ->
                photoUri = encodedDataUri
                pendingCropModel = null
                if (myMember != null) {
                    if (networkStatus.quality == NetworkQuality.OFFLINE) {
                        refreshNetwork()
                        viewModel.showMessage("Foto dipilih. Hubungkan internet lalu tekan Simpan agar foto profil tersimpan di cloud.")
                    } else {
                        viewModel.saveStudentOwnProfile(
                            myMember.copy(
                                birthPlace = birthPlace.trim(),
                                birthDate = if (birthDate.isNotBlank()) DateUtils.formatDdMmYyyy(birthDate) else "",
                                parentName = parentName.trim(),
                                parentPhone = parentPhone.trim(),
                                address = address.trim(),
                                photoUri = encodedDataUri
                            )
                        )
                    }
                }
            }
        )
    }

    if (confirmDeletePhoto) {
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Foto profil Anda akan dihapus.",
            onDismiss = { confirmDeletePhoto = false },
            onConfirm = {
                photoUri = ""
                confirmDeletePhoto = false
                if (myMember != null && networkStatus.quality != NetworkQuality.OFFLINE) {
                    viewModel.saveStudentOwnProfile(
                        myMember.copy(
                            birthPlace = birthPlace.trim(),
                            birthDate = if (birthDate.isNotBlank()) DateUtils.formatDdMmYyyy(birthDate) else "",
                            parentName = parentName.trim(),
                            parentPhone = parentPhone.trim(),
                            address = address.trim(),
                            photoUri = ""
                        )
                    )
                }
            }
        )
    }
}
