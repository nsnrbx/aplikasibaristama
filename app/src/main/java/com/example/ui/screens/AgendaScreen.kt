package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
import com.example.ui.components.FadeInBlock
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
import java.util.Locale

private val MONTH_SHORT_ID = listOf(
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
)

private val MONTH_FULL_ID = listOf(
    "Januari", "Februari", "Maret", "April", "Mei", "Juni",
    "Juli", "Agustus", "September", "Oktober", "November", "Desember"
)

private const val AGENDA_MIN_YEAR = 2021
private const val AGENDA_MAX_YEAR = 2030

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaScreen(viewModel: BaristamaViewModel) {
    val appConfig = LocalBaristamaConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val agendaState by viewModel.agendaState.collectAsStateWithLifecycle()
    val events = (agendaState as? UiState.Success)?.data.orEmpty()
        .sortedBy { DateUtils.toSortableKey(it.date) }

    val agendaCategories = appConfig.resolvedAgendaCategories
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Daftar Agenda, 1 = Kalender
    var categoryFilter by remember { mutableStateOf("Semua") }
    var selectedDay by remember { mutableStateOf<Int?>(null) }
    var showMonthYearPicker by remember { mutableStateOf(false) }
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

    val (todayYear, todayMonth, todayDay) = remember {
        val now = Calendar.getInstance()
        Triple(
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH) + 1,
            now.get(Calendar.DAY_OF_MONTH)
        )
    }

    var calYear by remember { mutableIntStateOf(todayYear.coerceIn(AGENDA_MIN_YEAR, AGENDA_MAX_YEAR)) }
    var calMonth by remember { mutableIntStateOf(todayMonth.coerceIn(1, 12)) }

    val (daysInMonthInt, leadingBlanksInt) = remember(calYear, calMonth) {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, calYear)
            set(Calendar.MONTH, calMonth - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val blanks = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceAtLeast(0)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        maxDay to blanks
    }

    val monthShortLabel = "${MONTH_SHORT_ID.getOrElse(calMonth - 1) { "Bln" }} $calYear"
    val monthFullLabel = "${MONTH_FULL_ID.getOrElse(calMonth - 1) { "Bulan" }} $calYear"
    val canGoPrev = calYear > AGENDA_MIN_YEAR || (calYear == AGENDA_MIN_YEAR && calMonth > 1)
    val canGoNext = calYear < AGENDA_MAX_YEAR || (calYear == AGENDA_MAX_YEAR && calMonth < 12)
    val isViewingTodayMonth = calYear == todayYear && calMonth == todayMonth

    val currentMonthDaysWithEvents = remember(events, calYear, calMonth) {
        events.mapNotNull { ev ->
            val p = DateUtils.parseParts(ev.date)
            if (p != null && p.first == calYear && p.second == calMonth) p.third else null
        }.toSet()
    }

    val filtered = remember(events, categoryFilter, selectedDay, selectedTab, calYear, calMonth) {
        events.filter { ev ->
            val matchCat = selectedTab == 1 || categoryFilter == "Semua" || ev.category.equals(categoryFilter, ignoreCase = true)
            val matchPeriod = if (selectedTab == 1) {
                val p = DateUtils.parseParts(ev.date)
                p != null && p.first == calYear && p.second == calMonth && (selectedDay == null || p.third == selectedDay)
            } else {
                selectedDay == null || DateUtils.parseParts(ev.date)?.let {
                    it.first == calYear && it.second == calMonth && it.third == selectedDay
                } == true
            }
            matchCat && matchPeriod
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
                    contentColor = Color.White,
                    modifier = Modifier.testTag("agenda_add_fab")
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
                    PillTabItem("Kalender $monthShortLabel", Icons.Rounded.CalendarMonth, "agenda_calendar_tab")
                ),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(160))
                },
                label = "agenda_tab_transition"
            ) { currentTab ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        FadeInBlock(delayMillis = 0) {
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
                    }

                    if (currentTab == 1) {
                        item {
                            FadeInBlock(delayMillis = 30) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    if (canGoPrev) {
                                                        if (calMonth == 1) {
                                                            calYear -= 1
                                                            calMonth = 12
                                                        } else {
                                                            calMonth -= 1
                                                        }
                                                        selectedDay = null
                                                    }
                                                },
                                                enabled = canGoPrev,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("agenda_calendar_prev_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                                    contentDescription = "Bulan Sebelumnya",
                                                    tint = if (canGoPrev) primaryColor else MaterialTheme.colorScheme.outline
                                                )
                                            }

                                            Surface(
                                                onClick = { showMonthYearPicker = true },
                                                shape = RoundedCornerShape(12.dp),
                                                color = primaryContainer.copy(alpha = 0.45f),
                                                border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.25f)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(horizontal = 6.dp)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("agenda_calendar_month_picker")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center
                                                ) {
                                                    Text(
                                                        text = monthFullLabel,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = primaryColor
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Icon(
                                                        imageVector = Icons.Rounded.ArrowDropDown,
                                                        contentDescription = "Pilih Bulan dan Tahun (2021-2030)",
                                                        tint = primaryColor
                                                    )
                                                }
                                            }

                                            IconButton(
                                                onClick = {
                                                    if (canGoNext) {
                                                        if (calMonth == 12) {
                                                            calYear += 1
                                                            calMonth = 1
                                                        } else {
                                                            calMonth += 1
                                                        }
                                                        selectedDay = null
                                                    }
                                                },
                                                enabled = canGoNext,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("agenda_calendar_next_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                    contentDescription = "Bulan Selanjutnya",
                                                    tint = if (canGoNext) primaryColor else MaterialTheme.colorScheme.outline
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (selectedDay == null) {
                                                    "2021–2030 • Ketuk tanggal untuk menyaring"
                                                } else {
                                                    "Terpilih: $selectedDay $monthFullLabel"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (!isViewingTodayMonth || (selectedDay != null && selectedDay != todayDay)) {
                                                    TextButton(
                                                        onClick = {
                                                            calYear = todayYear.coerceIn(AGENDA_MIN_YEAR, AGENDA_MAX_YEAR)
                                                            calMonth = todayMonth.coerceIn(1, 12)
                                                            selectedDay = if (todayYear in AGENDA_MIN_YEAR..AGENDA_MAX_YEAR) todayDay else null
                                                        },
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .testTag("agenda_calendar_today_button")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Today,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Hari Ini")
                                                    }
                                                }
                                                if (selectedDay != null) {
                                                    TextButton(
                                                        onClick = { selectedDay = null },
                                                        modifier = Modifier.heightIn(min = 48.dp)
                                                    ) {
                                                        Text("Semua")
                                                    }
                                                }
                                            }
                                        }

                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                                            listOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab").forEach { d ->
                                                Text(
                                                    text = d,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.weight(1f),
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }

                                        val cells = List<Int?>(leadingBlanksInt) { null } + (1..daysInMonthInt).toList()
                                        cells.chunked(7).forEach { week ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceAround,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                for (i in 0 until 7) {
                                                    val day = week.getOrNull(i)
                                                    val hasEvent = day != null && day in currentMonthDaysWithEvents
                                                    val isSel = day != null && day == selectedDay
                                                    val isToday = day != null && isViewingTodayMonth && day == todayDay
                                                    val todayFilled = isToday && (selectedDay == null || isSel)
                                                    val todayOutlined = isToday && selectedDay != null && !isSel

                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                            .clip(CircleShape)
                                                            .clickable(enabled = day != null) {
                                                                selectedDay = if (selectedDay == day) null else day
                                                            }
                                                            .let { mod ->
                                                                if (day != null && isToday) {
                                                                    mod.testTag("agenda_calendar_today_cell")
                                                                } else {
                                                                    mod
                                                                }
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        if (day != null) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(38.dp)
                                                                    .clip(CircleShape)
                                                                    .background(
                                                                        when {
                                                                            isSel || todayFilled -> primaryColor
                                                                            todayOutlined -> primaryColor.copy(alpha = 0.16f)
                                                                            hasEvent -> ScoutGoldContainer
                                                                            else -> Color.Transparent
                                                                        }
                                                                    )
                                                                    .then(
                                                                        if (todayOutlined) {
                                                                            Modifier.border(2.dp, primaryColor, CircleShape)
                                                                        } else {
                                                                            Modifier
                                                                        }
                                                                    ),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                                    Text(
                                                                        text = "$day",
                                                                        style = MaterialTheme.typography.labelMedium,
                                                                        fontWeight = if (isToday || isSel) FontWeight.ExtraBold else FontWeight.Medium,
                                                                        color = when {
                                                                            isSel || todayFilled -> Color.White
                                                                            todayOutlined -> primaryColor
                                                                            else -> MaterialTheme.colorScheme.onSurface
                                                                        }
                                                                    )
                                                                    if (hasEvent) {
                                                                        Box(
                                                                            modifier = Modifier
                                                                                .size(4.dp)
                                                                                .clip(CircleShape)
                                                                                .background(
                                                                                    if (isSel || todayFilled) Color.White
                                                                                    else primaryColor
                                                                                )
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (isViewingTodayMonth) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .clip(CircleShape)
                                                            .background(primaryColor)
                                                    )
                                                    Text(
                                                        text = "Hari Ini ($todayDay ${MONTH_SHORT_ID.getOrElse(todayMonth - 1) { "" }} $todayYear)",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = primaryColor,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .clip(CircleShape)
                                                            .background(ScoutGoldContainer)
                                                    )
                                                    Text(
                                                        text = "Ada Agenda",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            FadeInBlock(delayMillis = 30) {
                                EditableCategoryTabSection(
                                    title = "Kelompok Agenda Kegiatan",
                                    categories = agendaCategories,
                                    selectedCategory = categoryFilter,
                                    canEditTabs = canEditTabs,
                                    onSelectCategory = { categoryFilter = it },
                                    onEditTabsClick = { showEditTabsDialog = true }
                                )
                            }
                        }
                        if (selectedDay != null) {
                            item {
                                FadeInBlock(delayMillis = 40) {
                                    SectionHeader(
                                        title = "Agenda Tanggal $selectedDay $monthFullLabel",
                                        trailing = { TextButton(onClick = { selectedDay = null }) { Text("Tampilkan Semua") } }
                                    )
                                }
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            FadeInBlock(delayMillis = 50) {
                                EmptyStatePanel(
                                    icon = Icons.Rounded.Event,
                                    title = "Tidak ada agenda ditemukan",
                                    subtitle = if (canEdit) "Ketuk tombol + untuk menambahkan agenda kegiatan." else "Belum ada agenda pada kategori atau tanggal yang dipilih."
                                )
                            }
                        }
                    } else {
                        itemsIndexed(filtered, key = { _, ev -> ev.id }) { idx, ev ->
                            FadeInBlock(delayMillis = (idx.coerceAtMost(8)) * 25) {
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
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showMonthYearPicker) {
        var tempYear by remember { mutableIntStateOf(calYear) }
        var tempMonth by remember { mutableIntStateOf(calMonth) }
        AlertDialog(
            onDismissRequest = { showMonthYearPicker = false },
            title = { Text("Pilih Bulan & Tahun (2021–2030)") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Tahun",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (AGENDA_MIN_YEAR..AGENDA_MAX_YEAR).forEach { y ->
                            val isSelected = y == tempYear
                            Surface(
                                onClick = { tempYear = y },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) primaryColor else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) primaryColor else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("agenda_year_$y")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$y",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "Bulan",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MONTH_SHORT_ID.forEachIndexed { idx, label ->
                            val m = idx + 1
                            val isSelected = m == tempMonth
                            Surface(
                                onClick = { tempMonth = m },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) primaryColor else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) primaryColor else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("agenda_month_$m")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            calYear = todayYear.coerceIn(AGENDA_MIN_YEAR, AGENDA_MAX_YEAR)
                            calMonth = todayMonth.coerceIn(1, 12)
                            selectedDay = if (todayYear in AGENDA_MIN_YEAR..AGENDA_MAX_YEAR) todayDay else null
                            showMonthYearPicker = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Today, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Lompat ke Hari Ini ($todayDay ${MONTH_SHORT_ID.getOrElse(todayMonth - 1) { "" }} $todayYear)")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        calYear = tempYear
                        calMonth = tempMonth
                        selectedDay = null
                        showMonthYearPicker = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Terapkan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showMonthYearPicker = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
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
        val defaultCalendarDate = remember(selectedTab, selectedDay, calYear, calMonth) {
            if (selectedTab == 1 && selectedDay != null) {
                String.format(Locale.US, "%02d-%02d-%04d", selectedDay, calMonth, calYear)
            } else {
                DateUtils.todayDdMmYyyy()
            }
        }
        var date by remember {
            mutableStateOf(
                editingEvent?.date?.takeIf { it.isNotBlank() }?.let { DateUtils.formatDdMmYyyy(it) } ?: defaultCalendarDate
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

