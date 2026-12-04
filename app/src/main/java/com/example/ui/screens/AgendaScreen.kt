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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AgendaEvent
import com.example.data.model.AppRole
import com.example.data.model.BaristamaAppConfig
import com.example.ui.components.BaristamaSegmentedTabs
import com.example.ui.components.CategoryTabsEditorDialog
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EditableCategoryTabSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PillTabItem
import com.example.ui.components.SectionHeader
import com.example.ui.components.decodePhotoModel
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.theme.StatusHadir
import com.example.ui.theme.StatusHadirContainer
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.DateUtils
import java.util.Calendar

private val MONTH_NAMES_ID = listOf(
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
)

@Composable
fun AgendaScreen(viewModel: BaristamaViewModel) {
    val appConfig = LocalBaristamaConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val agendaState by viewModel.agendaState.collectAsStateWithLifecycle()
    val events = (agendaState as? UiState.Success)?.data.orEmpty()
        .sortedBy { DateUtils.toSortableKey(it.date) }

    val agendaCategories = appConfig.resolvedAgendaCategories
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Daftar Agenda, 1 = Kalender
    var categoryFilter by remember { mutableStateOf("Semua") }
    var selectedDay by remember { mutableStateOf<Int?>(null) }
    var editingEvent by remember { mutableStateOf<AgendaEvent?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var showEditTabsDialog by remember { mutableStateOf(false) }
    var pendingDeleteEvent by remember { mutableStateOf<AgendaEvent?>(null) }

    val canEdit = activeRole != AppRole.ANGGOTA && !viewModel.isMemberPinSession
    val canEditTabs = activeRole == AppRole.ADMIN && !viewModel.isMemberPinSession

    LaunchedEffect(agendaCategories) {
        if (categoryFilter != "Semua" && categoryFilter !in agendaCategories) {
            categoryFilter = "Semua"
        }
    }

    val (calYear, calMonth, calMonthLabel, calDaysInMonth, calLeadingBlanks) = remember {
        val cal = Calendar.getInstance()
        val y = cal.get(Calendar.YEAR)
        val mZero = cal.get(Calendar.MONTH)
        val m = mZero + 1
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val blanks = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceAtLeast(0)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val mName = MONTH_NAMES_ID.getOrElse(mZero) { "Bln" }
        listOf(y, m, "$mName $y", maxDay, blanks)
    }
    val currentYearInt = calYear as Int
    val currentMonthInt = calMonth as Int
    val monthYearLabel = calMonthLabel as String
    val daysInMonthInt = calDaysInMonth as Int
    val leadingBlanksInt = calLeadingBlanks as Int

    val currentMonthDaysWithEvents = remember(events, currentYearInt, currentMonthInt) {
        events.mapNotNull { ev ->
            val p = DateUtils.parseParts(ev.date)
            if (p != null && p.first == currentYearInt && p.second == currentMonthInt) p.third else null
        }.toSet()
    }

    val filtered = remember(events, categoryFilter, selectedDay, selectedTab, currentYearInt, currentMonthInt) {
        events.filter { ev ->
            val matchCat = selectedTab == 1 || categoryFilter == "Semua" || ev.category.equals(categoryFilter, ignoreCase = true)
            val matchDay = selectedDay == null || DateUtils.parseParts(ev.date)?.let {
                it.first == currentYearInt && it.second == currentMonthInt && it.third == selectedDay
            } == true
            matchCat && matchDay
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (canEdit) {
                FloatingActionButton(
                    onClick = {
                        editingEvent = null
                        showFormDialog = true
                    },
                    containerColor = primaryColor,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tambah Agenda")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            BaristamaSegmentedTabs(
                tabs = listOf(
                    PillTabItem("Daftar (${events.size})", Icons.Rounded.EventNote, "agenda_list_tab"),
                    PillTabItem("Kalender $monthYearLabel", Icons.Rounded.CalendarMonth, "agenda_calendar_tab")
                ),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    val agendaBannerModel = remember(appConfig.customAgendaImageUri) {
                        decodePhotoModel(appConfig.customAgendaImageUri)
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        if (agendaBannerModel != null) {
                            AsyncImage(
                                model = agendaBannerModel,
                                contentDescription = "Agenda Kegiatan ${appConfig.appName}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(112.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_scout_activity),
                                contentDescription = "Agenda Kegiatan ${appConfig.appName}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(112.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }

                if (selectedTab == 1) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader(
                                    title = "Kalender Kegiatan • $monthYearLabel",
                                    subtitle = if (selectedDay == null) "Ketuk tanggal bertanda titik untuk menyaring" else "Menampilkan tanggal $selectedDay $monthYearLabel",
                                    trailing = {
                                        if (selectedDay != null) {
                                            TextButton(onClick = { selectedDay = null }) { Text("Semua") }
                                        }
                                    }
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                                    listOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab").forEach { d ->
                                        Text(d, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp), textAlign = TextAlign.Center)
                                    }
                                }
                                val cells = List<Int?>(leadingBlanksInt) { null } + (1..daysInMonthInt).toList()
                                cells.chunked(7).forEach { week ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                                        for (i in 0 until 7) {
                                            val day = week.getOrNull(i)
                                            val hasEvent = day != null && day in currentMonthDaysWithEvents
                                            val isSel = day != null && day == selectedDay
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        when {
                                                            isSel -> primaryColor
                                                            hasEvent -> ScoutGoldContainer
                                                            else -> Color.Transparent
                                                        }
                                                    )
                                                    .clickable(enabled = day != null) {
                                                        selectedDay = if (selectedDay == day) null else day
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (day != null) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Text(
                                                            text = "$day",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface
                                                        )
                                                        if (hasEvent && !isSel) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(4.dp)
                                                                    .clip(CircleShape)
                                                                    .background(primaryColor)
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
                } else {
                    item {
                        EditableCategoryTabSection(
                            title = "Kelompok Agenda Kegiatan",
                            categories = agendaCategories,
                            selectedCategory = categoryFilter,
                            canEditTabs = canEditTabs,
                            onSelectCategory = { categoryFilter = it },
                            onEditTabsClick = { showEditTabsDialog = true }
                        )
                    }
                    if (selectedDay != null) {
                        item {
                            SectionHeader(
                                title = "Agenda Tanggal $selectedDay $monthYearLabel",
                                trailing = { TextButton(onClick = { selectedDay = null }) { Text("Tampilkan Semua") } }
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Rounded.Event,
                            title = "Tidak ada agenda ditemukan",
                            subtitle = if (canEdit) "Ketuk tombol + untuk menambahkan agenda kegiatan." else "Belum ada agenda pada kategori atau tanggal yang dipilih."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { ev ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(color = ScoutGoldContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = ev.category,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ScoutOnGoldContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (ev.reminderEnabled) {
                                            Icon(Icons.Rounded.NotificationsActive, contentDescription = "Pengingat Aktif", tint = ScoutGold, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                        }
                                        Surface(
                                            color = if (ev.status == "Selesai") StatusHadirContainer else primaryColor.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = ev.status,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (ev.status == "Selesai") StatusHadir else primaryColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                                Text(ev.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(4.dp))
                                    Text("${DateUtils.formatDdMmYyyy(ev.date)} • ${ev.time}", style = MaterialTheme.typography.bodySmall)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(4.dp))
                                    Text("${ev.location} • PJ: ${ev.picName}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (ev.description.isNotBlank()) {
                                    Text(ev.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (ev.equipment.isNotBlank()) {
                                    Text("Perlengkapan: ${ev.equipment}", style = MaterialTheme.typography.labelSmall, color = primaryColor)
                                }
                                if (canEdit) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        IconButton(onClick = {
                                            editingEvent = ev
                                            showFormDialog = true
                                        }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit Agenda")
                                        }
                                        IconButton(onClick = { pendingDeleteEvent = ev }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Hapus Agenda", tint = MaterialTheme.colorScheme.error)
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

    if (showFormDialog) {
        var title by remember { mutableStateOf(editingEvent?.title ?: "") }
        var category by remember {
            mutableStateOf(
                editingEvent?.category?.takeIf { it in agendaCategories }
                    ?: agendaCategories.firstOrNull()
                    ?: BaristamaAppConfig.DEFAULT_AGENDA_CATEGORIES.first()
            )
        }
        var date by remember {
            mutableStateOf(
                editingEvent?.date?.takeIf { it.isNotBlank() }?.let { DateUtils.formatDdMmYyyy(it) } ?: DateUtils.todayDdMmYyyy()
            )
        }
        var time by remember { mutableStateOf(editingEvent?.time ?: "14:00 - 16:00") }
        var location by remember { mutableStateOf(editingEvent?.location ?: appConfig.schoolName) }
        var picName by remember { mutableStateOf(editingEvent?.picName ?: viewModel.activePortalName.value) }
        var participants by remember { mutableStateOf(editingEvent?.participants ?: "Seluruh Anggota") }
        var equipment by remember { mutableStateOf(editingEvent?.equipment ?: "") }
        var description by remember { mutableStateOf(editingEvent?.description ?: "") }
        var status by remember { mutableStateOf(editingEvent?.status ?: "Terjadwal") }
        var reminderEnabled by remember { mutableStateOf(editingEvent?.reminderEnabled ?: true) }

        AlertDialog(
            onDismissRequest = { showFormDialog = false },
            title = { Text(if (editingEvent == null) "Tambah Agenda Kegiatan" else "Edit Agenda") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nama Kegiatan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    SimpleDropdownField("Kategori", category, agendaCategories) { category = it }
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Tanggal (DD-MM-YYYY)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Waktu") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Lokasi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = picName, onValueChange = { picName = it }, label = { Text("Penanggung Jawab") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = participants, onValueChange = { participants = it }, label = { Text("Peserta") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = equipment, onValueChange = { equipment = it }, label = { Text("Perlengkapan") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Deskripsi") }, modifier = Modifier.fillMaxWidth())
                    SimpleDropdownField("Status", status, listOf("Terjadwal", "Persiapan", "Berlangsung", "Selesai")) { status = it }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Aktifkan Pengingat")
                        Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveAgendaEvent(
                            (editingEvent ?: AgendaEvent()).copy(
                                title = title,
                                category = category,
                                date = DateUtils.formatDdMmYyyy(date),
                                time = time,
                                location = location,
                                picName = picName,
                                participants = participants,
                                equipment = equipment,
                                description = description,
                                status = status,
                                reminderEnabled = reminderEnabled
                            )
                        )
                        showFormDialog = false
                    },
                    enabled = title.trim().length >= 2 && location.trim().length >= 2
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFormDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showEditTabsDialog && canEditTabs) {
        CategoryTabsEditorDialog(
            title = "Sunting Pengelompokan Agenda",
            subtitle = "Ubah nama, tambah, atau hapus sub judul kelompok kegiatan pramuka.",
            currentCategories = agendaCategories,
            defaultCategories = BaristamaAppConfig.DEFAULT_AGENDA_CATEGORIES,
            onDismiss = { showEditTabsDialog = false },
            onSave = { newCats, renames ->
                renames[categoryFilter]?.let { categoryFilter = it }
                viewModel.updateCategoryTabs("AGENDA", newCats, renames)
                showEditTabsDialog = false
            }
        )
    }

    pendingDeleteEvent?.let { ev ->
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Agenda kegiatan \"${ev.title}\" akan dihapus permanen.",
            onDismiss = { pendingDeleteEvent = null },
            onConfirm = {
                viewModel.deleteAgendaEvent(ev.id)
                pendingDeleteEvent = null
            }
        )
    }
}

