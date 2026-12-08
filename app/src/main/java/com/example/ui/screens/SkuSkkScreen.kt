package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppRole
import com.example.data.model.ScoutMember
import com.example.data.model.SkuSkkItem
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.theme.StatusAlpa
import com.example.ui.theme.StatusHadir
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun SkuSkkScreen(viewModel: BaristamaViewModel) {
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val activePortalName by viewModel.activePortalName.collectAsStateWithLifecycle()
    val linkedMemberId by viewModel.linkedMemberId.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val itemsState by viewModel.skuSkkItemsState.collectAsStateWithLifecycle()
    val statusesState by viewModel.skuSkkStatusesState.collectAsStateWithLifecycle()

    val isManager = !viewModel.isMemberPinSession &&
        (activeRole == AppRole.ADMIN || activeRole == AppRole.PEMBINA)

    val allMembers = (membersState as? UiState.Success)?.data.orEmpty()
    val activeMembers = remember(allMembers) {
        allMembers.filter { !it.isAlumni }.sortedBy { it.fullName.lowercase() }
    }
    val selectableMembers = if (activeMembers.isNotEmpty()) activeMembers else allMembers.sortedBy { it.fullName.lowercase() }

    val allItems = remember(itemsState) {
        ((itemsState as? UiState.Success)?.data.orEmpty())
            .sortedWith(compareBy<SkuSkkItem> { it.orderNo }.thenBy { it.pointTitle.lowercase() })
    }
    val allStatuses = (statusesState as? UiState.Success)?.data.orEmpty()

    var selectedMemberId by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(selectableMembers, linkedMemberId, isManager) {
        if (!isManager) {
            selectedMemberId = linkedMemberId
        } else if (selectableMembers.isNotEmpty() && selectableMembers.none { it.id == selectedMemberId }) {
            selectedMemberId = selectableMembers.first().id
        }
    }

    val effectiveMemberId = if (isManager) selectedMemberId else linkedMemberId
    val selectedMember = remember(allMembers, effectiveMemberId) {
        allMembers.firstOrNull { it.id == effectiveMemberId }
    }

    var categoryFilter by rememberSaveable { mutableStateOf("Semua") }
    val filteredItems = remember(allItems, categoryFilter) {
        when (categoryFilter) {
            "SKU" -> allItems.filter { it.category.equals("SKU", ignoreCase = true) }
            "SKK" -> allItems.filter { it.category.equals("SKK", ignoreCase = true) }
            else -> allItems
        }
    }

    val statusByItemId = remember(allStatuses, effectiveMemberId) {
        if (effectiveMemberId.isBlank()) emptyMap()
        else allStatuses
            .filter { it.memberId == effectiveMemberId }
            .associateBy { it.itemId }
    }

    val passedCount = remember(filteredItems, statusByItemId) {
        filteredItems.count { statusByItemId[it.id]?.passed == true }
    }
    val totalFiltered = filteredItems.size
    val unpassedCount = (totalFiltered - passedCount).coerceAtLeast(0)
    val passRatio = if (totalFiltered == 0) 0f else passedCount.toFloat() / totalFiltered.toFloat()

    var showStudentPicker by remember { mutableStateOf(false) }
    var showAdjustCountDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<SkuSkkItem?>(null) }
    var showItemFormDialog by remember { mutableStateOf(false) }
    var pendingDeleteItem by remember { mutableStateOf<SkuSkkItem?>(null) }

    val primaryColor = MaterialTheme.colorScheme.primary

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (isManager) {
                FloatingActionButton(
                    onClick = {
                        val nextNo = (allItems.maxOfOrNull { it.orderNo } ?: 0L) + 1L
                        editingItem = SkuSkkItem(
                            orderNo = nextNo.coerceIn(1L, 500L),
                            category = if (categoryFilter == "SKK") "SKK" else "SKU"
                        )
                        showItemFormDialog = true
                    },
                    containerColor = primaryColor,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("sku_skk_fab_add")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tambah Poin SKU & SKK")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FadeInBlock {
                    SectionHeader(
                        title = "Tabel Pengujian SKU & SKK",
                        subtitle = if (isManager) {
                            "Pilih siswa, sesuaikan jumlah nomor tabel, dan validasi kelulusan tiap poin SKU/SKK secara langsung."
                        } else {
                            "Pantau status kelulusan poin SKU & SKK akun Anda yang tersinkronisasi langsung dengan Pembina."
                        }
                    )
                }
            }

            // Student selector (Admin/Pembina) or Synced Student Banner (Anggota)
            item {
                FadeInBlock(delayMillis = 20) {
                    if (isManager) {
                        OutlinedCard(
                            onClick = { if (selectableMembers.isNotEmpty()) showStudentPicker = true },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .testTag("sku_skk_student_selector")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    color = primaryColor.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Badge,
                                            contentDescription = "Siswa Terpilih",
                                            tint = primaryColor
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedMember?.fullName ?: "Belum ada data anggota",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = selectedMember?.let {
                                            "NIA ${it.nia} • ${it.className} • ${it.regu}"
                                        } ?: "Tambahkan anggota di menu Anggota terlebih dahulu",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (selectableMembers.isNotEmpty()) {
                                    FilledTonalButton(
                                        onClick = { showStudentPicker = true },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("sku_skk_pick_student_btn")
                                    ) {
                                        Text("Pilih Siswa", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    } else if (effectiveMemberId.isBlank()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Akun siswa ($activePortalName) belum tertaut ke Data Anggota KTA.",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "Minta Admin menautkan akun login Anda di menu Anggota, lalu ketuk Sinkronkan di bawah.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                OutlinedButton(
                                    onClick = { viewModel.refreshStudentSessionSync() },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("sku_skk_student_sync_btn")
                                ) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sinkronkan Akun Saya")
                                }
                            }
                        }
                    } else {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                            border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.Badge, contentDescription = null, tint = primaryColor)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedMember?.fullName ?: activePortalName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = selectedMember?.let {
                                            "NIA ${it.nia} • ${it.className} • ${it.regu}"
                                        } ?: "Data kelulusan SKU & SKK tersinkronisasi",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    color = StatusHadir.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = "Sinkron",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = StatusHadir,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Progress summary card
            item {
                FadeInBlock(delayMillis = 35) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Capaian Kelulusan ($categoryFilter)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$passedCount Lulus • $unpassedCount Belum (dari $totalFiltered poin)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = primaryColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { passRatio },
                                color = StatusHadir,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }
                }
            }

            // Category Filter & Admin Table Controls
            item {
                FadeInBlock(delayMillis = 50) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("Semua", "SKU", "SKK").forEach { cat ->
                                FilterChip(
                                    selected = categoryFilter == cat,
                                    onClick = { categoryFilter = cat },
                                    label = { Text(cat) },
                                    leadingIcon = if (categoryFilter == cat) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("sku_skk_filter_${cat.lowercase()}")
                                )
                            }
                        }
                        if (isManager) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { showAdjustCountDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("sku_skk_adjust_count_button")
                                ) {
                                    Icon(Icons.Rounded.FormatListNumbered, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Atur Jumlah (${allItems.size})")
                                }
                                Button(
                                    onClick = {
                                        val nextNo = (allItems.maxOfOrNull { it.orderNo } ?: 0L) + 1L
                                        editingItem = SkuSkkItem(
                                            orderNo = nextNo.coerceIn(1L, 500L),
                                            category = if (categoryFilter == "SKK") "SKK" else "SKU"
                                        )
                                        showItemFormDialog = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("sku_skk_add_row_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Tambah Poin")
                                }
                            }
                        }
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                item {
                    FadeInBlock {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            EmptyStatePanel(
                                icon = Icons.Rounded.Checklist,
                                title = "Belum ada poin SKU & SKK",
                                subtitle = if (isManager) {
                                    "Tambahkan baris poin secara manual atau gunakan tombol Atur Jumlah untuk membuat baris tabel otomatis."
                                } else {
                                    "Pembina belum menambahkan daftar poin SKU & SKK."
                                }
                            )
                            if (isManager && allItems.isEmpty()) {
                                OutlinedButton(
                                    onClick = { viewModel.seedDefaultSkuSkkRows() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("sku_skk_seed_defaults_button")
                                ) {
                                    Icon(Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Buat 8 Contoh Poin Awal SKU & SKK")
                                }
                            }
                        }
                    }
                }
            } else {
                // Table Header: No | POIN SKU | SUDAH | BELUM
                item {
                    Surface(
                        color = primaryColor,
                        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sku_skk_table_header")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "No",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(38.dp)
                            )
                            Text(
                                text = "POIN SKU",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            )
                            Text(
                                text = "SUDAH",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(56.dp)
                            )
                            Text(
                                text = "BELUM",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(56.dp)
                            )
                        }
                    }
                }

                // Table Data Rows
                items(
                    items = filteredItems,
                    key = { it.id.ifBlank { "${it.orderNo}_${it.pointTitle}" } }
                ) { item ->
                    val isPassed = statusByItemId[item.id]?.passed == true
                    val canValidate = isManager && effectiveMemberId.isNotBlank()
                    val rowBg = if (isPassed) {
                        StatusHadir.copy(alpha = 0.06f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    }

                    Surface(
                        color = rowBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isPassed) StatusHadir.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sku_skk_row_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // No
                            Text(
                                text = item.orderNo.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                color = primaryColor,
                                modifier = Modifier.width(38.dp)
                            )

                            // POIN SKU + Category Tag + Admin Edit trigger
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .then(
                                        if (isManager) {
                                            Modifier.clickable {
                                                editingItem = item
                                                showItemFormDialog = true
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = item.pointTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = if (item.category.equals("SKK", ignoreCase = true)) {
                                            ScoutGoldContainer
                                        } else {
                                            primaryColor.copy(alpha = 0.12f)
                                        },
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = item.category.ifBlank { "SKU" },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (item.category.equals("SKK", ignoreCase = true)) {
                                                ScoutOnGoldContainer
                                            } else {
                                                primaryColor
                                            },
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (isManager) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Sunting baris ini",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Sunting",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            // SUDAH dot selector
                            ValidationDotCell(
                                isSelected = isPassed,
                                activeColor = StatusHadir,
                                enabled = canValidate,
                                description = "Sudah lulus ${item.pointTitle}",
                                tag = "sku_skk_dot_sudah_${item.id}",
                                onClick = {
                                    viewModel.setStudentSkuSkkStatus(
                                        memberId = effectiveMemberId,
                                        itemId = item.id,
                                        passed = true
                                    )
                                }
                            )

                            // BELUM dot selector
                            ValidationDotCell(
                                isSelected = !isPassed && effectiveMemberId.isNotBlank(),
                                activeColor = StatusAlpa,
                                enabled = canValidate,
                                description = "Belum lulus ${item.pointTitle}",
                                tag = "sku_skk_dot_belum_${item.id}",
                                onClick = {
                                    viewModel.setStudentSkuSkkStatus(
                                        memberId = effectiveMemberId,
                                        itemId = item.id,
                                        passed = false
                                    )
                                }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showStudentPicker && isManager) {
        StudentPickerDialog(
            members = selectableMembers,
            selectedMemberId = effectiveMemberId,
            onDismiss = { showStudentPicker = false },
            onSelect = { member ->
                selectedMemberId = member.id
                showStudentPicker = false
            }
        )
    }

    if (showAdjustCountDialog && isManager) {
        AdjustRowCountDialog(
            currentCount = allItems.size,
            defaultCategory = if (categoryFilter == "SKK") "SKK" else "SKU",
            onDismiss = { showAdjustCountDialog = false },
            onApply = { targetCount, cat ->
                viewModel.adjustSkuSkkRowCount(targetCount = targetCount, category = cat)
                showAdjustCountDialog = false
            }
        )
    }

    val formSeed = editingItem
    if (showItemFormDialog && formSeed != null && isManager) {
        SkuSkkItemFormDialog(
            initial = formSeed,
            onDismiss = { showItemFormDialog = false },
            onSave = { updatedItem ->
                viewModel.saveSkuSkkItem(updatedItem)
                showItemFormDialog = false
            },
            onRequestDelete = if (formSeed.id.isNotBlank()) {
                {
                    showItemFormDialog = false
                    pendingDeleteItem = formSeed
                }
            } else {
                null
            }
        )
    }

    pendingDeleteItem?.let { target ->
        DeleteConfirmDialog(
            title = "Hapus Poin SKU & SKK?",
            message = "Baris No. ${target.orderNo} (\"${target.pointTitle}\") dan data kelulusannya untuk semua siswa akan dihapus.",
            onDismiss = { pendingDeleteItem = null },
            onConfirm = {
                viewModel.deleteSkuSkkItem(target.id)
                pendingDeleteItem = null
            }
        )
    }
}

@Composable
private fun ValidationDotCell(
    isSelected: Boolean,
    activeColor: Color,
    enabled: Boolean,
    description: String,
    tag: String,
    onClick: () -> Unit
) {
    val ringColor = if (isSelected) activeColor else MaterialTheme.colorScheme.outline
    Box(
        modifier = Modifier
            .width(56.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics {
                selected = isSelected
                contentDescription = description
            }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (isSelected) activeColor.copy(alpha = 0.14f) else Color.Transparent)
                .border(2.dp, ringColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(activeColor)
                )
            }
        }
    }
}

@Composable
private fun StudentPickerDialog(
    members: List<ScoutMember>,
    selectedMemberId: String,
    onDismiss: () -> Unit,
    onSelect: (ScoutMember) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(members, query) {
        val q = query.trim()
        if (q.isBlank()) members
        else members.filter {
            it.fullName.contains(q, ignoreCase = true) ||
                it.nia.contains(q, ignoreCase = true) ||
                it.regu.contains(q, ignoreCase = true) ||
                it.className.contains(q, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih Siswa untuk Diuji / Validasi") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Cari nama, NIA, regu, atau kelas...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotBlank()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Bersihkan")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sku_skk_student_search_input")
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { m ->
                        val isSelected = m.id == selectedMemberId
                        Surface(
                            onClick = { onSelect(m) },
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
                                .testTag("sku_skk_student_option_${m.id}")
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
                                        text = m.fullName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "NIA ${m.nia} • ${m.className} • ${m.regu}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = "Terpilih",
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
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Tutup")
            }
        }
    )
}

@Composable
private fun AdjustRowCountDialog(
    currentCount: Int,
    defaultCategory: String,
    onDismiss: () -> Unit,
    onApply: (Int, String) -> Unit
) {
    var countText by remember { mutableStateOf(currentCount.coerceAtLeast(1).toString()) }
    var category by remember { mutableStateOf(defaultCategory) }
    val parsedCount = countText.toIntOrNull()?.coerceIn(0, 100)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sesuaikan Jumlah Nomor Tabel") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Saat ini terdapat $currentCount baris tabel. Jika diperbanyak, baris nomor baru akan dibuat otomatis; jika dikurangi, baris terakhir akan dihapus.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            val next = ((parsedCount ?: currentCount) - 1).coerceAtLeast(0)
                            countText = next.toString()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("sku_skk_count_minus"),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Kurangi jumlah")
                    }
                    OutlinedTextField(
                        value = countText,
                        onValueChange = { raw -> countText = raw.filter { it.isDigit() }.take(3) },
                        label = { Text("Jumlah Nomor (0–100)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sku_skk_count_input")
                    )
                    FilledTonalButton(
                        onClick = {
                            val next = ((parsedCount ?: currentCount) + 1).coerceAtMost(100)
                            countText = next.toString()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("sku_skk_count_plus"),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Tambah jumlah")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SKU", "SKK").forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text("Baris Baru: $cat") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { parsedCount?.let { onApply(it, category) } },
                enabled = parsedCount != null,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("sku_skk_count_apply")
            ) {
                Text("Terapkan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun SkuSkkItemFormDialog(
    initial: SkuSkkItem,
    onDismiss: () -> Unit,
    onSave: (SkuSkkItem) -> Unit,
    onRequestDelete: (() -> Unit)?
) {
    var orderNoText by remember(initial) { mutableStateOf(initial.orderNo.coerceIn(1L, 500L).toString()) }
    var pointTitle by remember(initial) { mutableStateOf(initial.pointTitle) }
    var category by remember(initial) { mutableStateOf(if (initial.category.equals("SKK", ignoreCase = true)) "SKK" else "SKU") }

    val parsedNo = orderNoText.toLongOrNull()?.coerceIn(1L, 500L)
    val canSave = parsedNo != null && pointTitle.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "Tambah Poin SKU & SKK" else "Sunting Poin SKU & SKK") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = orderNoText,
                        onValueChange = { raw -> orderNoText = raw.filter { it.isDigit() }.take(3) },
                        label = { Text("No") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .width(88.dp)
                            .testTag("sku_skk_form_order_input")
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("SKU", "SKK").forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) },
                                leadingIcon = if (category == cat) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("sku_skk_form_cat_${cat.lowercase()}")
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = pointTitle,
                    onValueChange = { pointTitle = it.take(500) },
                    label = { Text("Isi POIN SKU / SKK") },
                    placeholder = { Text("Contoh: Mampu membuat simpul mati dan pangkal") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sku_skk_form_title_input")
                )
                if (onRequestDelete != null) {
                    HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                    OutlinedButton(
                        onClick = onRequestDelete,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("sku_skk_form_delete_button")
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Hapus Baris Ini")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val no = parsedNo ?: return@Button
                    onSave(
                        initial.copy(
                            orderNo = no,
                            pointTitle = pointTitle.trim(),
                            category = category
                        )
                    )
                },
                enabled = canSave,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("sku_skk_form_save_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}
