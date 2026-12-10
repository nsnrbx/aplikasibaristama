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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.AppRole
import com.example.data.model.ScoutMember
import com.example.data.model.StaffAccount
import com.example.ui.components.BaristamaEmblem
import com.example.ui.components.BaristamaScrollableTabs
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.PhotoCropResizeDialog
import com.example.ui.components.PillTabItem
import com.example.ui.components.RoleBadgePill
import com.example.ui.components.SectionHeader
import com.example.ui.components.decodePhotoModel
import com.example.ui.theme.ScoutCream
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutInk
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.theme.StatusHadir
import com.example.ui.theme.StatusHadirContainer
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.DateUtils
import com.example.util.ExportUtils
import com.example.util.QrBitmapImage

@Composable
fun MembersScreen(viewModel: BaristamaViewModel) {
    val context = LocalContext.current
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val appConfig by viewModel.appConfigState.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val staffState by viewModel.staffAccountsState.collectAsStateWithLifecycle()

    val allMembers = (membersState as? UiState.Success)?.data.orEmpty()
    val activeMembers = remember(allMembers) { allMembers.filter { !it.isAlumni } }
    val alumniMembers = remember(allMembers) { allMembers.filter { it.isAlumni } }
    val staffAccounts = (staffState as? UiState.Success)?.data.orEmpty()
    val accountByMemberId = remember(staffAccounts) {
        staffAccounts.filter { it.linkedMemberId.isNotBlank() }.associateBy { it.linkedMemberId }
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Anggota Aktif, 1: Telah Lulus (Alumni), 2: Akun PIN, 3: Kartu QR
    var searchQuery by remember { mutableStateOf("") }
    var reguFilter by remember { mutableStateOf("Semua") }
    var classFilter by remember { mutableStateOf("Semua") }
    var editingMember by remember { mutableStateOf<ScoutMember?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var formDefaultAlumni by remember { mutableStateOf(false) }
    var cardMember by remember { mutableStateOf<ScoutMember?>(null) }
    var accountDialogSeed by remember { mutableStateOf<StaffAccount?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var photoEditTargetMember by remember { mutableStateOf<ScoutMember?>(null) }
    var quickPhotoSourceModel by remember { mutableStateOf<Any?>(null) }
    var pendingDeleteMember by remember { mutableStateOf<ScoutMember?>(null) }
    var pendingDeleteStaff by remember { mutableStateOf<StaffAccount?>(null) }
    var showClearAllPinsConfirm by remember { mutableStateOf(false) }

    val quickPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            quickPhotoSourceModel = uri
        } else {
            photoEditTargetMember = null
        }
    }

    val isAdminOwnerSession = viewModel.hasFirebaseHostSession && !viewModel.isMemberPinSession
    val canEdit = isAdminOwnerSession || activeRole != AppRole.ANGGOTA
    val isAdmin = isAdminOwnerSession || activeRole == AppRole.ADMIN
    val primaryColor = MaterialTheme.colorScheme.primary

    val reguOptions = listOf(appConfig.reguPutraName, appConfig.reguPutriName).distinct()

    val filteredMembers = remember(activeMembers, searchQuery, reguFilter, classFilter) {
        activeMembers.filter { m ->
            val matchQuery = searchQuery.isBlank() ||
                m.fullName.contains(searchQuery, ignoreCase = true) ||
                m.nia.contains(searchQuery, ignoreCase = true)
            val matchRegu = reguFilter == "Semua" || m.regu == reguFilter
            val matchClass = classFilter == "Semua" || m.className == classFilter
            matchQuery && matchRegu && matchClass
        }.sortedBy { it.nia }
    }

    val filteredAlumni = remember(alumniMembers, searchQuery, reguFilter) {
        alumniMembers.filter { m ->
            val matchQuery = searchQuery.isBlank() ||
                m.fullName.contains(searchQuery, ignoreCase = true) ||
                m.nia.contains(searchQuery, ignoreCase = true)
            val matchRegu = reguFilter == "Semua" || m.regu == reguFilter
            matchQuery && matchRegu
        }.sortedBy { it.nia }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        uri?.let {
            val headers = listOf("NIA", "Nama Lengkap", "JK", "Kelas", "Regu", "Jabatan", "Status", "Orang Tua", "Telepon")
            val rows = filteredMembers.map { m ->
                listOf(m.nia, m.fullName, m.gender, m.className, m.regu, m.roleInRegu, m.status, m.parentName, m.parentPhone)
            }
            ExportUtils.writeCsvReport(context, it, headers, rows)
                .onSuccess { viewModel.showMessage("Data anggota berhasil diekspor ke Excel/CSV") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor CSV: ${e.localizedMessage}") }
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        uri?.let {
            val headers = listOf("NIA", "Nama", "Kelas", "Regu", "Jabatan", "Status")
            val rows = filteredMembers.map { m ->
                listOf(m.nia, m.fullName, m.className, m.regu, m.roleInRegu, m.status)
            }
            ExportUtils.writePdfReport(
                context = context,
                uri = it,
                title = "Buku Induk Anggota ${appConfig.appName}",
                subtitle = "Total: ${filteredMembers.size} Anggota • ${appConfig.schoolName}",
                headers = headers,
                rows = rows
            )
                .onSuccess { viewModel.showMessage("Laporan PDF anggota berhasil disimpan") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor PDF: ${e.localizedMessage}") }
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            ExportUtils.readCsvMembers(context, it)
                .onSuccess { rows -> viewModel.importMembersFromCsvRows(rows) }
                .onFailure { e -> viewModel.showMessage("Gagal baca CSV: ${e.localizedMessage}") }
        }
    }

    val shareAccountsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let {
            ExportUtils.writeTextFile(context, it, viewModel.exportPortalShareJson())
                .onSuccess { viewModel.showMessage("Berkas akun anggota (.json) disimpan") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor berkas: ${e.localizedMessage}") }
        }
    }

    val exportPinPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        uri?.let {
            ExportUtils.writeStudentPinPdfReport(
                context = context,
                uri = it,
                appName = appConfig.appName,
                schoolName = appConfig.schoolName,
                gudepNumber = appConfig.gudepNumber,
                accounts = staffAccounts,
                members = allMembers
            )
                .onSuccess { viewModel.showMessage("PDF Username & PIN siswa berhasil disimpan!") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor PDF PIN: ${e.localizedMessage}") }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (canEdit && selectedTab != 3) {
                FloatingActionButton(
                    onClick = {
                        if (selectedTab == 2 && isAdmin) {
                            accountDialogSeed = StaffAccount(role = AppRole.ANGGOTA.name)
                            showAccountDialog = true
                        } else {
                            editingMember = null
                            formDefaultAlumni = (selectedTab == 1)
                            showFormDialog = true
                        }
                    },
                    containerColor = primaryColor,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_member_fab")
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = when (selectedTab) {
                            2 -> "Buat Akun PIN"
                            1 -> "Tambah Data Alumni"
                            else -> "Tambah Anggota"
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                BaristamaScrollableTabs(
                    tabs = listOf(
                        PillTabItem("Anggota (${activeMembers.size})", Icons.Rounded.Groups, "members_tab_list"),
                        PillTabItem("Telah Lulus (${alumniMembers.size})", Icons.Rounded.School, "members_tab_alumni"),
                        PillTabItem("Akun PIN (${staffAccounts.size})", Icons.Rounded.Key, "members_tab_accounts"),
                        PillTabItem("Kartu QR", Icons.Rounded.QrCode2, "members_tab_qr")
                    ),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (isAdminOwnerSession && activeRole != AppRole.ADMIN) {
                Surface(
                    color = ScoutGoldContainer,
                    shape = RoundedCornerShape(0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Pratinjau ${activeRole.label} aktif • Hak edit Admin tetap terbuka",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ScoutOnGoldContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { viewModel.previewRoleAsAdmin(AppRole.ADMIN) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Mode Admin", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = com.example.ui.components.baristamaSmoothFadeTransition(),
                label = "members_subtab_fade"
            ) { tabIndex ->
            when (tabIndex) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            FadeInBlock {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    label = { Text("Cari nama atau NIA anggota...") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        item {
                            FadeInBlock(delayMillis = 25) {
                                val reguFilterList = listOf("Semua") + reguOptions
                                BaristamaScrollableTabs(
                                    tabs = reguFilterList.map { PillTabItem(it) },
                                    selectedIndex = reguFilterList.indexOf(reguFilter).coerceAtLeast(0),
                                    onSelect = { reguFilter = reguFilterList[it] }
                                )
                            }
                        }

                        item {
                            FadeInBlock(delayMillis = 45) {
                                val classList = listOf("Semua", "Kelas 4", "Kelas 5", "Kelas 6")
                                BaristamaScrollableTabs(
                                    tabs = classList.map { PillTabItem(if (it == "Semua") "Semua Kelas" else it) },
                                    selectedIndex = classList.indexOf(classFilter).coerceAtLeast(0),
                                    onSelect = { classFilter = classList[it] }
                                )
                            }
                        }

                        item {
                            FadeInBlock(delayMillis = 60) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (canEdit) {
                                        FilledTonalButton(onClick = { importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*")) }) {
                                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Impor Excel/CSV")
                                        }
                                    }
                                    OutlinedButton(onClick = { exportCsvLauncher.launch("${appConfig.appName}_Anggota.csv") }) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Ekspor Excel")
                                    }
                                    OutlinedButton(onClick = { exportPdfLauncher.launch("${appConfig.appName}_Anggota.pdf") }) {
                                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Ekspor PDF")
                                    }
                                }
                            }
                        }

                        if (filteredMembers.isEmpty()) {
                            item {
                                FadeInBlock {
                                    EmptyStatePanel(
                                        icon = Icons.Rounded.Badge,
                                        title = "Belum ada data anggota",
                                        subtitle = "Tambahkan anggota pramuka baru lewat tombol + di kanan bawah atau impor CSV."
                                    )
                                }
                            }
                        } else {
                            items(filteredMembers, key = { it.id }) { member ->
                                val linkedAccount = accountByMemberId[member.id] ?: staffAccounts.firstOrNull { acc ->
                                    acc.linkedMemberId.isBlank() && acc.appRole == AppRole.ANGGOTA && (
                                        acc.fullName.trim().replace(Regex("\\s+"), " ")
                                            .equals(member.fullName.trim().replace(Regex("\\s+"), " "), ignoreCase = true) ||
                                            acc.username.trim().removePrefix("@").equals(member.nia.trim(), ignoreCase = true)
                                        )
                                }?.copy(linkedMemberId = member.id)
                                FadeInBlock {
                                    MemberCardRow(
                                        member = member,
                                        linkedAccount = linkedAccount,
                                        canEdit = canEdit,
                                        isAdmin = isAdmin,
                                        reguPutraName = appConfig.reguPutraName,
                                        onOpenCard = { cardMember = member },
                                        onManagePin = {
                                            val suggestedUser = buildUniqueSuggestedUsername(member, staffAccounts)
                                            accountDialogSeed = linkedAccount ?: StaffAccount(
                                                username = suggestedUser,
                                                pinCode = member.nia.filter { it.isDigit() }.takeLast(4).padStart(4, '1'),
                                                fullName = member.fullName,
                                                role = AppRole.ANGGOTA.name,
                                                linkedMemberId = member.id,
                                                active = true
                                            )
                                            showAccountDialog = true
                                        },
                                        onEdit = {
                                            editingMember = member
                                            formDefaultAlumni = false
                                            showFormDialog = true
                                        },
                                        onGraduateToAlumni = {
                                            viewModel.saveMember(
                                                member.copy(className = "Alumni", status = "Alumni")
                                            )
                                        },
                                        onDelete = { pendingDeleteMember = member }
                                    )
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                1 -> {
                    // ALUMNI ("TELAH LULUS") TAB
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            FadeInBlock {
                                SectionHeader(
                                    title = "Daftar Anggota Telah Lulus (Alumni)",
                                    subtitle = "Arsip siswa kelas 4–6 yang telah lulus dari ${appConfig.schoolName}"
                                )
                            }
                        }
                        item {
                            FadeInBlock(delayMillis = 30) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    label = { Text("Cari nama atau NIA alumni...") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        if (filteredAlumni.isEmpty()) {
                            item {
                                FadeInBlock {
                                    EmptyStatePanel(
                                        icon = Icons.Rounded.School,
                                        title = "Belum ada data alumni",
                                        subtitle = "Pilih 'Alumni' pada kolom Kelas/Status atau ketuk tombol Luluskan pada kartu anggota."
                                    )
                                }
                            }
                        } else {
                            items(filteredAlumni, key = { it.id }) { member ->
                                val linkedAccount = accountByMemberId[member.id] ?: staffAccounts.firstOrNull { acc ->
                                    acc.linkedMemberId.isBlank() && acc.appRole == AppRole.ANGGOTA && (
                                        acc.fullName.trim().replace(Regex("\\s+"), " ")
                                            .equals(member.fullName.trim().replace(Regex("\\s+"), " "), ignoreCase = true) ||
                                            acc.username.trim().removePrefix("@").equals(member.nia.trim(), ignoreCase = true)
                                        )
                                }?.copy(linkedMemberId = member.id)
                                FadeInBlock {
                                    MemberCardRow(
                                        member = member,
                                        linkedAccount = linkedAccount,
                                        canEdit = canEdit,
                                        isAdmin = isAdmin,
                                        reguPutraName = appConfig.reguPutraName,
                                        onOpenCard = { cardMember = member },
                                        onManagePin = {
                                            val suggestedUser = buildUniqueSuggestedUsername(member, staffAccounts)
                                            accountDialogSeed = linkedAccount ?: StaffAccount(
                                                username = suggestedUser,
                                                pinCode = member.nia.filter { it.isDigit() }.takeLast(4).padStart(4, '1'),
                                                fullName = member.fullName,
                                                role = AppRole.ANGGOTA.name,
                                                linkedMemberId = member.id,
                                                active = true
                                            )
                                            showAccountDialog = true
                                        },
                                        onEdit = {
                                            editingMember = member
                                            formDefaultAlumni = true
                                            showFormDialog = true
                                        },
                                        onGraduateToAlumni = null,
                                        onDelete = { pendingDeleteMember = member }
                                    )
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                2 -> {
                    // MEMBER / STAFF USERNAME & PIN ACCOUNTS TAB
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            SectionHeader(
                                title = "Daftar Akun Login (Username & PIN)",
                                subtitle = "Anggota Pramuka masuk aplikasi menggunakan Username & PIN di sini (bukan Akun Google)."
                            )
                        }
                        if (isAdmin) {
                            item {
                                FadeInBlock {
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = {
                                                        accountDialogSeed = StaffAccount(role = AppRole.ANGGOTA.name)
                                                        showAccountDialog = true
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("members_create_pin_button")
                                                ) {
                                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Buat Akun PIN")
                                                }
                                                OutlinedButton(
                                                    onClick = { shareAccountsLauncher.launch("Akun_Anggota_${appConfig.appName}.json") },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("members_export_json_button")
                                                ) {
                                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Ekspor (.json)")
                                                }
                                            }
                                            Surface(
                                                color = ScoutGoldContainer.copy(alpha = 0.45f),
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, ScoutGold.copy(alpha = 0.45f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.PictureAsPdf,
                                                            contentDescription = null,
                                                            tint = primaryColor,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = "Ekspor & Bagikan Username & PIN (PDF)",
                                                                style = MaterialTheme.typography.titleSmall,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                            Text(
                                                                text = "Cetak atau kirim daftar Username & PIN siswa dalam format PDF agar mudah dibagikan.",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        FilledTonalButton(
                                                            onClick = {
                                                                exportPinPdfLauncher.launch("Daftar_PIN_Siswa_${appConfig.appName}.pdf")
                                                            },
                                                            enabled = staffAccounts.isNotEmpty(),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .heightIn(min = 48.dp)
                                                                .testTag("export_pin_pdf_button")
                                                        ) {
                                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                                            Spacer(Modifier.width(6.dp))
                                                            Text("Simpan PDF")
                                                        }
                                                        Button(
                                                            onClick = {
                                                                ExportUtils.shareStudentPinPdf(
                                                                    context = context,
                                                                    appName = appConfig.appName,
                                                                    schoolName = appConfig.schoolName,
                                                                    gudepNumber = appConfig.gudepNumber,
                                                                    accounts = staffAccounts,
                                                                    members = allMembers
                                                                ).onFailure { e ->
                                                                    viewModel.showMessage("Gagal membagikan PDF: ${e.localizedMessage}")
                                                                }
                                                            },
                                                            enabled = staffAccounts.isNotEmpty(),
                                                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .heightIn(min = 48.dp)
                                                                .testTag("share_pin_pdf_button")
                                                        ) {
                                                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                                            Spacer(Modifier.width(6.dp))
                                                            Text("Bagikan PDF")
                                                        }
                                                    }
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { viewModel.syncMemberLoginsNow() },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Sinkronkan Semua Akun Login ke Server")
                                            }
                                            if (staffAccounts.isNotEmpty()) {
                                                OutlinedButton(
                                                    onClick = { showClearAllPinsConfirm = true },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .testTag("clear_all_pin_members_button")
                                                ) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Bersihkan Semua Akun PIN (${staffAccounts.size})")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (staffAccounts.isEmpty()) {
                            item {
                                FadeInBlock {
                                    EmptyStatePanel(
                                        icon = Icons.Rounded.Key,
                                        title = "Belum ada akun Username & PIN",
                                        subtitle = "Admin dapat membuat akun siswa di tab Anggota (ikon kunci) atau lewat tombol Buat Akun PIN."
                                    )
                                }
                            }
                        } else {
                            items(staffAccounts, key = { it.id.ifBlank { "${it.username}_${it.pinCode}" } }) { acc ->
                                val linked = allMembers.firstOrNull { it.id == acc.linkedMemberId }
                                FadeInBlock {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = acc.fullName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Username: ${acc.username}  •  PIN: ${acc.pinCode}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = primaryColor,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val syncLabel = linked?.let {
                                                    "Sinkron Absensi & KTA • NIA ${it.nia} • ${it.regu}"
                                                } ?: if (acc.appRole == AppRole.ANGGOTA) {
                                                    "Belum tertaut ke Anggota (absensi belum sinkron)"
                                                } else {
                                                    "Akses Pembina"
                                                }
                                                Text(
                                                    text = syncLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = when {
                                                        linked != null && acc.active -> StatusHadir
                                                        linked == null && acc.appRole == AppRole.ANGGOTA -> MaterialTheme.colorScheme.error
                                                        acc.active -> StatusHadir
                                                        else -> MaterialTheme.colorScheme.error
                                                    },
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Column(
                                                horizontalAlignment = Alignment.End,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                RoleBadgePill(acc.appRole)
                                                Surface(
                                                    color = if (acc.active) StatusHadir.copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer,
                                                    shape = RoundedCornerShape(999.dp)
                                                ) {
                                                    Text(
                                                        text = if (acc.active) "Aktif" else "Nonaktif",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (acc.active) StatusHadir else MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (isAdmin) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Switch(
                                                        checked = acc.active,
                                                        onCheckedChange = { viewModel.toggleStaffAccountActive(acc) },
                                                        modifier = Modifier.testTag("toggle_staff_active_${acc.id}")
                                                    )
                                                    Text(
                                                        text = if (acc.active) "Aktif" else "Nonaktif",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (acc.active) StatusHadir else MaterialTheme.colorScheme.error,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    TextButton(
                                                        onClick = {
                                                            accountDialogSeed = acc
                                                            showAccountDialog = true
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .testTag("members_edit_staff_${acc.id}")
                                                    ) {
                                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Edit", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                    TextButton(
                                                        onClick = { pendingDeleteStaff = acc },
                                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .testTag("members_delete_staff_${acc.id}")
                                                    ) {
                                                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Hapus", style = MaterialTheme.typography.labelMedium)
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

                else -> {
                    // DIGITAL MEMBER CARDS & QR TAB
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            FadeInBlock {
                                SectionHeader(
                                    title = "Kartu Anggota Digital & QR Code",
                                    subtitle = "Tampilan kartu lengkap dengan foto siswa dan QR absensi"
                                )
                            }
                        }
                        if (filteredMembers.isEmpty()) {
                            item {
                                FadeInBlock {
                                    EmptyStatePanel(
                                        icon = Icons.Rounded.QrCode2,
                                        title = "Belum ada kartu anggota",
                                        subtitle = "Tambahkan anggota di tab Anggota agar kartu QR otomatis tersedia."
                                    )
                                }
                            }
                        } else {
                            items(filteredMembers, key = { it.id }) { member ->
                                val isPutra = member.regu.equals(appConfig.reguPutraName, ignoreCase = true) || member.gender == "Putra"
                                FadeInBlock {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { cardMember = member },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            // Student Photo Portrait
                                            val memberPhotoModel = remember(member.photoUri) { decodePhotoModel(member.photoUri) }
                                            if (memberPhotoModel != null) {
                                                AsyncImage(
                                                    model = memberPhotoModel,
                                                    contentDescription = "Foto ${member.fullName}",
                                                    modifier = Modifier
                                                        .size(64.dp)
                                                        .clip(RoundedCornerShape(14.dp)),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(64.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(if (isPutra) primaryColor.copy(alpha = 0.14f) else ScoutGoldContainer),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = member.fullName.trim().take(2).uppercase(),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isPutra) primaryColor else ScoutOnGoldContainer
                                                    )
                                                }
                                            }

                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = member.fullName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "NIA: ${member.nia} • ${member.className}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = primaryColor,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Regu ${member.regu} (${member.roleInRegu})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            QrBitmapImage(
                                                content = member.qrCode.ifBlank { "${appConfig.appName.uppercase()}:${member.nia}" },
                                                contentDescription = "QR ${member.fullName}",
                                                modifier = Modifier
                                                    .size(58.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color.White)
                                                    .padding(4.dp)
                                            )
                                        }

                                        if (canEdit) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    TextButton(
                                                        onClick = {
                                                            photoEditTargetMember = member
                                                            quickPhotoPicker.launch(
                                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                            )
                                                        },
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .testTag("card_pick_photo_${member.id}")
                                                    ) {
                                                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(5.dp))
                                                        Text(
                                                            text = if (member.photoUri.isBlank()) "Tambah Foto" else "Ganti Foto",
                                                            style = MaterialTheme.typography.labelMedium
                                                        )
                                                    }
                                                    if (member.photoUri.isNotBlank()) {
                                                        TextButton(
                                                            onClick = {
                                                                photoEditTargetMember = member
                                                                quickPhotoSourceModel = decodePhotoModel(member.photoUri) ?: member.photoUri
                                                            },
                                                            modifier = Modifier
                                                                .heightIn(min = 48.dp)
                                                                .testTag("card_resize_photo_${member.id}")
                                                        ) {
                                                            Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(5.dp))
                                                            Text("Edit / Resize", style = MaterialTheme.typography.labelMedium)
                                                        }
                                                    }
                                                }
                                                TextButton(
                                                    onClick = { cardMember = member },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Lihat KTA", style = MaterialTheme.typography.labelMedium)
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
        }
    }

    if (showFormDialog) {
        MemberFormDialog(
            initial = editingMember,
            defaultAlumni = formDefaultAlumni,
            reguPutraName = appConfig.reguPutraName,
            reguPutriName = appConfig.reguPutriName,
            appPrefix = appConfig.appName.uppercase(),
            onDismiss = { showFormDialog = false },
            onSave = { member ->
                viewModel.saveMember(member)
                showFormDialog = false
            }
        )
    }

    if (showAccountDialog) {
        StaffAccountDialog(
            initial = accountDialogSeed,
            members = allMembers,
            existingAccounts = staffAccounts,
            onDismiss = { showAccountDialog = false },
            onSave = { acc ->
                viewModel.saveStaffAccount(acc)
                showAccountDialog = false
            }
        )
    }

    cardMember?.let { member ->
        DigitalMemberCardDialog(
            member = member,
            onDismiss = { cardMember = null }
        )
    }

    val cropTarget = photoEditTargetMember
    val cropSource = quickPhotoSourceModel
    if (cropTarget != null && cropSource != null) {
        PhotoCropResizeDialog(
            sourceModel = cropSource,
            title = "Edit & Resize Foto Anggota",
            maxBase64Chars = 220_000,
            onDismiss = {
                quickPhotoSourceModel = null
                photoEditTargetMember = null
            },
            onApply = { savedUri ->
                viewModel.saveMember(cropTarget.copy(photoUri = savedUri))
                quickPhotoSourceModel = null
                photoEditTargetMember = null
            }
        )
    }

    pendingDeleteMember?.let { member ->
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Data anggota \"${member.fullName}\" (NIA ${member.nia}) akan dihapus permanen.",
            onDismiss = { pendingDeleteMember = null },
            onConfirm = {
                viewModel.deleteMember(member.id)
                pendingDeleteMember = null
            }
        )
    }

    pendingDeleteStaff?.let { acc ->
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Akun login \"${acc.fullName}\" (@${acc.username}) akan dihapus permanen.",
            onDismiss = { pendingDeleteStaff = null },
            onConfirm = {
                viewModel.deleteStaffAccount(acc.id)
                pendingDeleteStaff = null
            }
        )
    }

    if (showClearAllPinsConfirm) {
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Semua akun Username & PIN (${staffAccounts.size} akun) akan dihapus permanen agar daftar akun bersih.",
            onDismiss = { showClearAllPinsConfirm = false },
            onConfirm = {
                viewModel.clearAllPinAccounts()
                showClearAllPinsConfirm = false
            }
        )
    }
}

@Composable
private fun MemberCardRow(
    member: ScoutMember,
    linkedAccount: StaffAccount?,
    canEdit: Boolean,
    isAdmin: Boolean,
    reguPutraName: String,
    onOpenCard: () -> Unit,
    onManagePin: () -> Unit,
    onEdit: () -> Unit,
    onGraduateToAlumni: (() -> Unit)? = null,
    onDelete: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val isPutra = member.regu.equals(reguPutraName, ignoreCase = true) || member.gender == "Putra"
    val statusBg = when {
        member.isAlumni -> ScoutGoldContainer
        member.status == "Aktif" -> StatusHadirContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val statusFg = when {
        member.isAlumni -> ScoutOnGoldContainer
        member.status == "Aktif" -> StatusHadir
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenCard),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 12.dp,
                    end = if (canEdit) 2.dp else 12.dp,
                    top = 12.dp,
                    bottom = 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Top Info Row: Avatar + Student Full Name, NIA, Meta & Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val avatarModel = remember(member.photoUri) { decodePhotoModel(member.photoUri) }
                    if (avatarModel != null) {
                        AsyncImage(
                            model = avatarModel,
                            contentDescription = member.fullName,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (isPutra) primaryColor.copy(alpha = 0.14f) else ScoutGoldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = member.fullName.trim().take(2).uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isPutra) primaryColor else ScoutOnGoldContainer
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = member.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = "NIA ${member.nia}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = "${member.className} • ${member.regu}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(color = statusBg, shape = RoundedCornerShape(999.dp)) {
                                Text(
                                    text = member.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = statusFg,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Surface(color = ScoutGoldContainer, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = member.roleInRegu,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = ScoutOnGoldContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            if (linkedAccount != null) {
                                Surface(color = primaryColor.copy(alpha = 0.12f), shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "@${linkedAccount.username}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryColor,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Quick Buttons (Edit/Buat PIN & Kartu QR)
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isAdmin) {
                        Surface(
                            color = if (linkedAccount != null) StatusHadirContainer else primaryColor.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onManagePin)
                                .testTag("member_pin_button_${member.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = "Edit atau Kelola Akun PIN",
                                    tint = if (linkedAccount != null) StatusHadir else primaryColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (linkedAccount != null) "Edit PIN" else "Buat PIN",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (linkedAccount != null) StatusHadir else primaryColor
                                )
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenCard)
                            .testTag("member_card_button_${member.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = "Kartu Digital & QR",
                                tint = primaryColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Kartu QR",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (canEdit) {
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .height(108.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (onGraduateToAlumni != null && !member.isAlumni) {
                        IconButton(
                            onClick = onGraduateToAlumni,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("member_graduate_${member.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.School,
                                contentDescription = "Luluskan ke Alumni",
                                tint = ScoutOnGoldContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("member_edit_${member.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit Anggota",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("member_delete_${member.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Hapus Anggota",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DigitalMemberCardDialog(
    member: ScoutMember,
    onDismiss: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val config = com.example.ui.theme.LocalBaristamaConfig.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kartu Anggota Digital") },
        text = {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ScoutCream),
                border = BorderStroke(2.dp, primaryColor)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.horizontalGradient(listOf(primaryColor, primaryColor.copy(alpha = 0.78f))))
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BaristamaEmblem(size = 38.dp)
                            Column {
                                Text("KARTU TANDA ANGGOTA", style = MaterialTheme.typography.labelSmall, color = ScoutGoldContainer)
                                Text("${config.appName} • ${config.schoolName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                                Text("Gudep ${config.gudepNumber} • Kwarran ${config.kwarranName}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(2.dp, ScoutGold),
                                color = Color.White,
                                modifier = Modifier.size(84.dp)
                            ) {
                                val cardPhotoModel = remember(member.photoUri) { decodePhotoModel(member.photoUri) }
                                if (cardPhotoModel != null) {
                                    AsyncImage(
                                        model = cardPhotoModel,
                                        contentDescription = "Foto ${member.fullName}",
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
                                            text = member.fullName.trim().take(2).uppercase(),
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = primaryColor
                                        )
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(member.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ScoutInk)
                                Text("NIA: ${member.nia}", style = MaterialTheme.typography.bodyMedium, color = primaryColor, fontWeight = FontWeight.Bold)
                                Text("${member.className} • Regu ${member.regu}", style = MaterialTheme.typography.bodySmall, color = ScoutInk)
                                Surface(color = ScoutGoldContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = member.roleInRegu,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ScoutOnGoldContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider()

                        QrBitmapImage(
                            content = member.qrCode.ifBlank { "${config.appName.uppercase()}:${member.nia}" },
                            contentDescription = "QR Code ${member.fullName}",
                            modifier = Modifier
                                .size(144.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .padding(8.dp)
                        )
                        Text(
                            text = member.qrCode.ifBlank { "${config.appName.uppercase()}:${member.nia}" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider()
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val birthDateDisplay = member.birthDate.takeIf { it.isNotBlank() }?.let { DateUtils.formatDdMmYyyy(it) } ?: "-"
                            val joinDateDisplay = member.joinDate.takeIf { it.isNotBlank() }?.let { DateUtils.formatDdMmYyyy(it) } ?: "-"
                            Text("TTL: ${member.birthPlace.ifBlank { "-" }}, $birthDateDisplay", style = MaterialTheme.typography.bodySmall)
                            Text("Wali: ${member.parentName.ifBlank { "-" }} (${member.parentPhone.ifBlank { "-" }})", style = MaterialTheme.typography.bodySmall)
                            Text("Alamat: ${member.address.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall)
                            Text("Bergabung: $joinDateDisplay • Status: ${member.status}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun MemberFormDialog(
    initial: ScoutMember?,
    defaultAlumni: Boolean = false,
    reguPutraName: String,
    reguPutriName: String,
    appPrefix: String,
    onDismiss: () -> Unit,
    onSave: (ScoutMember) -> Unit
) {
    val formKey = remember(initial?.id, initial?.nia, initial?.fullName, defaultAlumni) {
        "${initial?.id.orEmpty()}|${initial?.nia.orEmpty()}|${initial?.fullName.orEmpty()}|$defaultAlumni"
    }
    var nia by remember(formKey) { mutableStateOf(initial?.nia ?: "22119-") }
    var fullName by remember(formKey) { mutableStateOf(initial?.fullName ?: "") }
    var gender by remember(formKey) { mutableStateOf(initial?.gender ?: "Putra") }
    var birthPlace by remember(formKey) { mutableStateOf(initial?.birthPlace ?: "Bandung") }
    var birthDate by remember(formKey) {
        mutableStateOf(
            initial?.birthDate?.takeIf { it.isNotBlank() }?.let { DateUtils.formatDdMmYyyy(it) } ?: "10-05-2015"
        )
    }
    var className by remember(formKey) {
        mutableStateOf(
            initial?.className ?: if (defaultAlumni) "Alumni" else "Kelas 5"
        )
    }
    var regu by remember(formKey) { mutableStateOf(initial?.regu ?: reguPutraName) }
    var roleInRegu by remember(formKey) { mutableStateOf(initial?.roleInRegu ?: "Anggota") }
    var address by remember(formKey) { mutableStateOf(initial?.address ?: "") }
    var parentName by remember(formKey) { mutableStateOf(initial?.parentName ?: "") }
    var parentPhone by remember(formKey) { mutableStateOf(initial?.parentPhone ?: "") }
    var joinDate by remember(formKey) {
        mutableStateOf(
            initial?.joinDate?.takeIf { it.isNotBlank() }?.let { DateUtils.formatDdMmYyyy(it) } ?: DateUtils.todayDdMmYyyy()
        )
    }
    var status by remember(formKey) {
        mutableStateOf(
            initial?.status ?: if (defaultAlumni) "Alumni" else "Aktif"
        )
    }
    var photoUri by remember(formKey) { mutableStateOf(initial?.photoUri ?: "") }
    var pendingCropSourceModel by remember(formKey) { mutableStateOf<Any?>(null) }
    var confirmRemovePhoto by remember(formKey) { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { pendingCropSourceModel = it }
    }

    val reguList = listOf(reguPutraName, reguPutriName).distinct()
    val primaryColor = MaterialTheme.colorScheme.primary

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Anggota Baru" else "Edit Data Anggota") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val previewPhotoModel = remember(photoUri) { decodePhotoModel(photoUri) }
                        if (previewPhotoModel != null) {
                            AsyncImage(
                                model = previewPhotoModel,
                                contentDescription = "Pratinjau foto anggota",
                                modifier = Modifier
                                    .size(70.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(70.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(primaryColor.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = "Belum ada foto",
                                    tint = primaryColor,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (photoUri.isBlank()) "Pilih & Edit Foto" else "Ganti Foto")
                            }
                            if (photoUri.isNotBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            pendingCropSourceModel = decodePhotoModel(photoUri) ?: photoUri
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Resize", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = { confirmRemovePhoto = true },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus Foto", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(value = nia, onValueChange = { nia = it }, label = { Text("Nomor Induk Anggota (NIA)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Nama Lengkap") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Putra", "Putri").forEach { g ->
                        FilterChip(
                            selected = gender == g,
                            onClick = {
                                gender = g
                                regu = if (g == "Putri") reguPutriName else reguPutraName
                            },
                            label = { Text(g) }
                        )
                    }
                }

                SimpleDropdownField("Kelas", className, listOf("Kelas 4", "Kelas 5", "Kelas 6", "Alumni")) { selected ->
                    className = selected
                    if (selected == "Alumni") {
                        status = "Alumni"
                    } else if (status == "Alumni") {
                        status = "Aktif"
                    }
                }
                SimpleDropdownField("Regu", regu, reguList) { regu = it }
                SimpleDropdownField("Jabatan", roleInRegu, listOf("Pinru", "Wapinru", "Sekretaris", "Bendahara", "Logistik", "P3K", "Anggota")) { roleInRegu = it }
                OutlinedTextField(value = birthPlace, onValueChange = { birthPlace = it }, label = { Text("Tempat Lahir") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = birthDate, onValueChange = { birthDate = it }, label = { Text("Tanggal Lahir (DD-MM-YYYY)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = parentName, onValueChange = { parentName = it }, label = { Text("Nama Orang Tua/Wali") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = parentPhone, onValueChange = { parentPhone = it }, label = { Text("No. Telepon Orang Tua/Wali") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Alamat") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = joinDate, onValueChange = { joinDate = it }, label = { Text("Tanggal Bergabung (DD-MM-YYYY)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SimpleDropdownField("Status", status, listOf("Aktif", "Tidak Aktif", "Alumni")) { selected ->
                    status = selected
                    if (selected == "Alumni") {
                        className = "Alumni"
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanNia = nia.trim()
                    val normalizedBirth = if (birthDate.isNotBlank()) DateUtils.formatDdMmYyyy(birthDate) else ""
                    val normalizedJoin = if (joinDate.isNotBlank()) DateUtils.formatDdMmYyyy(joinDate) else ""
                    onSave(
                        (initial ?: ScoutMember()).copy(
                            nia = cleanNia,
                            fullName = fullName.trim(),
                            gender = gender,
                            birthPlace = birthPlace,
                            birthDate = normalizedBirth,
                            className = className,
                            regu = regu,
                            roleInRegu = roleInRegu,
                            address = address,
                            parentName = parentName,
                            parentPhone = parentPhone,
                            joinDate = normalizedJoin,
                            status = status,
                            photoUri = photoUri,
                            qrCode = "${appPrefix.ifBlank { "BARISTAMA" }}:$cleanNia"
                        )
                    )
                },
                enabled = nia.trim().length >= 2 && fullName.trim().length >= 2
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    pendingCropSourceModel?.let { cropModel ->
        PhotoCropResizeDialog(
            sourceModel = cropModel,
            title = "Edit & Resize Foto Anggota",
            maxBase64Chars = 220_000,
            onDismiss = { pendingCropSourceModel = null },
            onApply = { savedUri ->
                photoUri = savedUri
                pendingCropSourceModel = null
            }
        )
    }

    if (confirmRemovePhoto) {
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Foto profil anggota yang sedang dilampirkan akan dihapus.",
            onDismiss = { confirmRemovePhoto = false },
            onConfirm = {
                photoUri = ""
                confirmRemovePhoto = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleDropdownField(
    label: String,
    value: String,
    options: List<String>,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt) },
                    onClick = {
                        onSelected(opt)
                        expanded = false
                    }
                )
            }
        }
    }
}

private fun buildUniqueSuggestedUsername(
    member: ScoutMember,
    existing: List<StaffAccount>
): String {
    val base = member.fullName.lowercase()
        .filter { it.isLetterOrDigit() }
        .take(12)
        .ifBlank { member.nia.lowercase().filter { it.isLetterOrDigit() } }
        .ifBlank { "anggota" }
    val used = existing.map {
        it.username.trim().filterNot { ch -> ch.isWhitespace() }.removePrefix("@").lowercase()
    }.toSet()
    if (base.lowercase() !in used) return base
    val niaSuffix = member.nia.lowercase().filter { it.isLetterOrDigit() }.takeLast(3)
    if (niaSuffix.isNotBlank()) {
        val withNia = "${base.take(10)}$niaSuffix"
        if (withNia.lowercase() !in used) return withNia
    }
    var idx = 2
    while ("$base$idx".lowercase() in used) idx++
    return "$base$idx"
}
