package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AppRole
import com.example.data.model.BaristamaAppConfig
import com.example.data.model.QuizAttempt
import com.example.data.model.QuizQuestion
import com.example.ui.components.BaristamaSegmentedTabs
import com.example.ui.components.CategoryTabsEditorDialog
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EditableCategoryTabSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PhotoCropResizeDialog
import com.example.ui.components.PillTabItem
import com.example.ui.components.ScoutSymbolIllustration
import com.example.ui.components.SectionHeader
import com.example.ui.components.decodePhotoModel
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.theme.StatusAlpa
import com.example.ui.theme.StatusHadir
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay

private data class RankedQuizEntry(
    val bestAttempt: QuizAttempt,
    val submitCount: Int,
    val attemptIds: List<String>
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuizScreen(viewModel: BaristamaViewModel) {
    val appConfig = LocalBaristamaConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val activeName by viewModel.activePortalName.collectAsStateWithLifecycle()
    val questionsState by viewModel.quizQuestionsState.collectAsStateWithLifecycle()
    val attemptsState by viewModel.quizAttemptsState.collectAsStateWithLifecycle()

    val allQuestions = (questionsState as? UiState.Success)?.data.orEmpty()
    val allAttempts = (attemptsState as? UiState.Success)?.data.orEmpty()
    val canManageQuiz = activeRole != AppRole.ANGGOTA && !viewModel.isMemberPinSession
    val canEditTabs = activeRole == AppRole.ADMIN && !viewModel.isMemberPinSession
    val quizCategories = appConfig.resolvedQuizCategories
    val questionCountOptions = appConfig.resolvedQuizQuestionCounts

    var setupTab by remember { mutableIntStateOf(0) } // 0 = Mulai Kuis, 1 = Peringkat, 2 = Bank Soal (Admin/Pembina)
    var selectedCategory by remember { mutableStateOf("") }
    var leaderboardCategory by remember { mutableStateOf("Semua") }
    var bankCategory by remember(quizCategories) { mutableStateOf(quizCategories.firstOrNull().orEmpty()) }
    var selectedCount by remember { mutableIntStateOf(questionCountOptions.first()) }
    var participantName by remember(activeName) { mutableStateOf(activeName) }

    var activeQuizQuestions by remember { mutableStateOf<List<QuizQuestion>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    val userAnswers = remember { mutableStateMapOf<String, String>() }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var quizState by remember { mutableStateOf("SETUP") } // SETUP, RUNNING, RESULT

    var editingQuestion by remember { mutableStateOf<QuizQuestion?>(null) }
    var showQuestionDialog by remember { mutableStateOf(false) }
    var showEditTabsDialog by remember { mutableStateOf(false) }
    var showEditCountsDialog by remember { mutableStateOf(false) }
    var pendingDeleteRankEntry by remember { mutableStateOf<RankedQuizEntry?>(null) }
    var showClearLeaderboardConfirm by remember { mutableStateOf(false) }
    var pendingDeleteQuestion by remember { mutableStateOf<QuizQuestion?>(null) }
    var zoomedStimulusModel by remember { mutableStateOf<Any?>(null) }

    val questionCountsByCategory = remember(allQuestions, quizCategories) {
        quizCategories.associateWith { cat ->
            allQuestions.count { it.category.equals(cat, ignoreCase = true) }
        }
    }

    val attemptCountsByCategory = remember(allAttempts, quizCategories) {
        quizCategories.associateWith { cat ->
            allAttempts
                .filter { it.category.equals(cat, ignoreCase = true) }
                .distinctBy { it.participantName.trim().lowercase().ifBlank { it.id } }
                .size
        }
    }

    val rankedLeaderboard = remember(allAttempts, leaderboardCategory) {
        val filtered = if (leaderboardCategory == "Semua") {
            allAttempts
        } else {
            allAttempts.filter { it.category.equals(leaderboardCategory, ignoreCase = true) }
        }
        val bestComparator = compareBy<QuizAttempt>(
            { it.score },
            { it.totalQuestions },
            { -it.durationSeconds }
        )
        filtered
            .groupBy { it.participantName.trim().lowercase().ifBlank { it.id } }
            .values
            .mapNotNull { group ->
                val best = group.maxWithOrNull(bestComparator) ?: return@mapNotNull null
                RankedQuizEntry(
                    bestAttempt = best,
                    submitCount = group.size,
                    attemptIds = group.map { it.id }.filter { it.isNotBlank() }
                )
            }
            .sortedWith(
                compareByDescending<RankedQuizEntry> { it.bestAttempt.score }
                    .thenByDescending { it.bestAttempt.totalQuestions }
                    .thenBy { it.bestAttempt.durationSeconds }
                    .thenBy { it.bestAttempt.participantName.lowercase() }
            )
    }

    LaunchedEffect(canManageQuiz) {
        if (!canManageQuiz && setupTab == 2) setupTab = 0
    }

    LaunchedEffect(quizCategories) {
        if (selectedCategory.isNotBlank() && selectedCategory !in quizCategories) {
            selectedCategory = ""
        }
        if (leaderboardCategory != "Semua" && leaderboardCategory !in quizCategories) {
            leaderboardCategory = "Semua"
        }
        if (bankCategory !in quizCategories) {
            bankCategory = quizCategories.firstOrNull().orEmpty()
        }
    }

    LaunchedEffect(questionCountOptions) {
        if (selectedCount !in questionCountOptions) {
            selectedCount = questionCountOptions.first()
        }
    }

    LaunchedEffect(quizState) {
        while (quizState == "RUNNING") {
            delay(1000L)
            elapsedSeconds++
        }
    }

    when (quizState) {
        "SETUP" -> {
            Column(modifier = Modifier.fillMaxSize()) {
                val tabs = buildList {
                    add(PillTabItem("Mulai Kuis", Icons.Rounded.Quiz, "quiz_start_tab"))
                    add(PillTabItem("Peringkat", Icons.Rounded.EmojiEvents, "quiz_leaderboard_tab"))
                    if (canManageQuiz) {
                        add(PillTabItem("Bank Soal (${allQuestions.size})", Icons.AutoMirrored.Rounded.LibraryBooks, "quiz_bank_tab"))
                    }
                }
                BaristamaSegmentedTabs(
                    tabs = tabs,
                    selectedIndex = setupTab.coerceIn(0, tabs.lastIndex),
                    onSelect = { setupTab = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )

                when (setupTab) {
                    0 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        val quizBannerModel = remember(appConfig.customQuizImageUri) {
                                            decodePhotoModel(appConfig.customQuizImageUri)
                                        }
                                        if (quizBannerModel != null) {
                                            AsyncImage(
                                                model = quizBannerModel,
                                                contentDescription = "Kuis & Evaluasi ${appConfig.appName}",
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(124.dp)
                                                    .clip(RoundedCornerShape(14.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Image(
                                                painter = painterResource(id = R.drawable.img_scout_learning),
                                                contentDescription = "Kuis & Evaluasi ${appConfig.appName}",
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(124.dp)
                                                    .clip(RoundedCornerShape(14.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                        SectionHeader(
                                            "Kuis & Evaluasi ${appConfig.appName}",
                                            "Uji pengetahuan sandi, semaphore, PBB, dan kepramukaan"
                                        )
                                        OutlinedTextField(
                                            value = participantName,
                                            onValueChange = { if (!viewModel.isMemberPinSession) participantName = it },
                                            readOnly = viewModel.isMemberPinSession,
                                            label = { Text("Nama Peserta Kuis") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        EditableCategoryTabSection(
                                            title = "Bidang Materi Kuis",
                                            categories = quizCategories,
                                            selectedCategory = selectedCategory,
                                            canEditTabs = canEditTabs,
                                            allLabel = null,
                                            wrapTabs = true,
                                            countsByCategory = questionCountsByCategory,
                                            onSelectCategory = { selectedCategory = it },
                                            onEditTabsClick = { showEditTabsDialog = true }
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Jumlah Soal:", style = MaterialTheme.typography.labelLarge)
                                            if (canEditTabs) {
                                                TextButton(
                                                    onClick = { showEditCountsDialog = true },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.testTag("edit_quiz_counts_button")
                                                ) {
                                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Sunting Jumlah", style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            questionCountOptions.forEach { cnt ->
                                                FilterChip(
                                                    selected = selectedCount == cnt,
                                                    onClick = { selectedCount = cnt },
                                                    label = { Text("$cnt Soal") }
                                                )
                                            }
                                        }
                                        Surface(
                                            color = primaryColor.copy(alpha = 0.08f),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(Icons.Rounded.AllInclusive, contentDescription = null, tint = primaryColor, modifier = Modifier.size(18.dp))
                                                Text(
                                                    text = "Tanpa batas waktu • Kerjakan isian & pilihan ganda dengan teliti.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = primaryColor
                                                )
                                            }
                                        }
                                        val selectedPool = remember(allQuestions, selectedCategory) {
                                            if (selectedCategory.isBlank()) {
                                                emptyList()
                                            } else {
                                                allQuestions.filter { it.category.equals(selectedCategory, ignoreCase = true) }
                                            }
                                        }
                                        if (selectedCategory.isBlank()) {
                                            Text(
                                                text = "Silakan pilih salah satu materi di tab Bidang Materi Kuis sebelum memulai.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else if (selectedPool.isEmpty()) {
                                            Text(
                                                text = "Belum ada soal tersedia pada materi \"$selectedCategory\". Pilih materi lainnya.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                val picked = selectedPool.shuffled().take(selectedCount)
                                                if (picked.isNotEmpty()) {
                                                    activeQuizQuestions = picked
                                                    userAnswers.clear()
                                                    currentIndex = 0
                                                    elapsedSeconds = 0
                                                    quizState = "RUNNING"
                                                }
                                            },
                                            enabled = selectedCategory.isNotBlank() && selectedPool.isNotEmpty(),
                                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("start_quiz_button")
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                when {
                                                    selectedCategory.isBlank() -> "Pilih Materi Terlebih Dahulu"
                                                    selectedPool.isEmpty() -> "Belum Ada Soal pada Materi Ini"
                                                    else -> "Mulai Kuis Sekarang"
                                                }
                                            )
                                        }
                                        if (canManageQuiz) {
                                            OutlinedButton(
                                                onClick = { setupTab = 2 },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text("Buat & Sunting Soal di Bank Soal")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                SectionHeader(
                                    title = "Papan Peringkat & Riwayat Nilai",
                                    subtitle = "Hanya menampilkan skor terbaik tiap peserta (tanpa duplikasi)",
                                    trailing = if (canManageQuiz && rankedLeaderboard.isNotEmpty()) {
                                        {
                                            OutlinedButton(
                                                onClick = { showClearLeaderboardConfirm = true },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("clear_quiz_leaderboard_button")
                                            ) {
                                                Icon(
                                                    Icons.Rounded.DeleteSweep,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text("Hapus Riwayat", color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    } else null
                                )
                            }
                            item {
                                EditableCategoryTabSection(
                                    title = "Kelompok Materi Kuis",
                                    categories = quizCategories,
                                    selectedCategory = leaderboardCategory,
                                    canEditTabs = canEditTabs,
                                    allLabel = "Semua",
                                    wrapTabs = true,
                                    onSelectCategory = { leaderboardCategory = it },
                                    onEditTabsClick = { showEditTabsDialog = true },
                                    countsByCategory = attemptCountsByCategory
                                )
                            }
                            if (rankedLeaderboard.isEmpty()) {
                                item {
                                    EmptyStatePanel(
                                        icon = Icons.Rounded.EmojiEvents,
                                        title = if (leaderboardCategory == "Semua") "Belum ada riwayat skor kuis" else "Belum ada skor di tab $leaderboardCategory",
                                        subtitle = "Selesaikan kuis di tab Mulai Kuis untuk masuk ke papan peringkat."
                                    )
                                }
                            } else {
                                itemsIndexed(
                                    rankedLeaderboard,
                                    key = { _, item -> item.bestAttempt.id }
                                ) { idx, entry ->
                                    val att = entry.bestAttempt
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = if (canManageQuiz) 6.dp else 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.EmojiEvents,
                                                contentDescription = null,
                                                tint = if (idx == 0) ScoutGold else primaryColor
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "${idx + 1}. ${att.participantName}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                val attemptSuffix = if (entry.submitCount > 1) " • ${entry.submitCount}x percobaan (skor terbaik)" else ""
                                                Text(
                                                    "${att.category} • ${att.totalQuestions} Soal$attemptSuffix",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Surface(color = ScoutGoldContainer, shape = RoundedCornerShape(10.dp)) {
                                                Text(
                                                    text = "${att.score} Poin",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ScoutOnGoldContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                            if (canManageQuiz) {
                                                IconButton(
                                                    onClick = { pendingDeleteRankEntry = entry },
                                                    modifier = Modifier.testTag("delete_rank_entry_${att.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Delete,
                                                        contentDescription = "Hapus riwayat ${att.participantName}",
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        val bankList = remember(allQuestions, bankCategory) {
                            if (bankCategory.isBlank()) {
                                emptyList()
                            } else {
                                allQuestions.filter { it.category.equals(bankCategory, ignoreCase = true) }
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                SectionHeader(
                                    title = "Kelola Bank Soal Kuis",
                                    subtitle = "Admin & Pembina dapat menambah, mengubah, atau menghapus soal kuis",
                                    trailing = {
                                        FilledTonalButton(
                                            onClick = {
                                                editingQuestion = null
                                                showQuestionDialog = true
                                            },
                                            modifier = Modifier.testTag("add_quiz_question_button")
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Tambah")
                                        }
                                    }
                                )
                            }
                            item {
                                EditableCategoryTabSection(
                                    title = "Tab Pengelompokan Kuis",
                                    categories = quizCategories,
                                    selectedCategory = bankCategory,
                                    canEditTabs = canEditTabs,
                                    allLabel = null,
                                    wrapTabs = true,
                                    countsByCategory = questionCountsByCategory,
                                    onSelectCategory = { bankCategory = it },
                                    onEditTabsClick = { showEditTabsDialog = true }
                                )
                            }
                            if (bankList.isEmpty()) {
                                item {
                                    EmptyStatePanel(
                                        icon = Icons.AutoMirrored.Rounded.LibraryBooks,
                                        title = "Belum ada soal pada kategori ini",
                                        subtitle = "Ketuk Tambah untuk membuat pertanyaan kuis baru."
                                    )
                                }
                            } else {
                                items(bankList, key = { it.id }) { q ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(color = primaryColor.copy(alpha = 0.12f), shape = RoundedCornerShape(6.dp)) {
                                                    Text(
                                                        text = "${q.questionType} • ${q.category}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = primaryColor,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                                Row {
                                                    IconButton(onClick = {
                                                        editingQuestion = q
                                                        showQuestionDialog = true
                                                    }) {
                                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Soal")
                                                    }
                                                    IconButton(onClick = { pendingDeleteQuestion = q }) {
                                                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus Soal", tint = MaterialTheme.colorScheme.error)
                                                    }
                                                }
                                            }
                                            val qPhotoModel = remember(q.photoUri) { decodePhotoModel(q.photoUri) }
                                            if (qPhotoModel != null) {
                                                AsyncImage(
                                                    model = qPhotoModel,
                                                    contentDescription = "Foto stimulus soal",
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(16f / 9f)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable { zoomedStimulusModel = qPhotoModel },
                                                    contentScale = ContentScale.Crop
                                                )
                                            }
                                            Text(q.prompt, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "Jawaban: ${q.correctAnswer}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = StatusHadir,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (q.explanation.isNotBlank()) {
                                                Text(q.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

        "RUNNING" -> {
            val q = activeQuizQuestions.getOrNull(currentIndex)
            if (q == null) {
                quizState = "SETUP"
                return
            }
            val currentAns = userAnswers[q.id].orEmpty()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Soal ${currentIndex + 1} / ${activeQuizQuestions.size}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(color = ScoutGoldContainer, shape = RoundedCornerShape(10.dp)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.AllInclusive, contentDescription = null, tint = ScoutOnGoldContainer, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Tanpa Batas Waktu",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ScoutOnGoldContainer
                            )
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { (currentIndex + 1).toFloat() / activeQuizQuestions.size.toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                    color = primaryColor
                )

                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(color = primaryColor.copy(alpha = 0.12f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "${q.questionType} • ${q.category}",
                                style = MaterialTheme.typography.labelSmall,
                                color = primaryColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        val stimulusPhotoModel = remember(q.id, q.photoUri) { decodePhotoModel(q.photoUri) }
                        if (stimulusPhotoModel != null) {
                            AsyncImage(
                                model = stimulusPhotoModel,
                                contentDescription = "Gambar stimulus soal kuis",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { zoomedStimulusModel = stimulusPhotoModel },
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                text = "Ketuk gambar untuk memperbesar",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (q.symbolHint.isNotBlank()) {
                            ScoutSymbolIllustration(symbolHint = q.symbolHint)
                        }
                        Text(q.prompt, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                        if (q.options.isEmpty()) {
                            OutlinedTextField(
                                value = currentAns,
                                onValueChange = { userAnswers[q.id] = it },
                                label = { Text("Ketik jawaban singkat Anda") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            q.options.forEach { option ->
                                val selected = currentAns == option
                                Card(
                                    onClick = { userAnswers[q.id] = option },
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (selected) primaryColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow
                                    ),
                                    border = BorderStroke(
                                        1.5.dp,
                                        if (selected) primaryColor else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = option,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) primaryColor else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (currentIndex > 0) {
                        OutlinedButton(onClick = { currentIndex-- }, modifier = Modifier.weight(1f)) {
                            Text("Sebelumnya")
                        }
                    }
                    if (currentIndex < activeQuizQuestions.lastIndex) {
                        Button(
                            onClick = { currentIndex++ },
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Berikutnya")
                        }
                    } else {
                        Button(
                            onClick = {
                                val correct = activeQuizQuestions.count { item ->
                                    userAnswers[item.id].orEmpty().trim().equals(item.correctAnswer.trim(), ignoreCase = true)
                                }
                                val score = if (activeQuizQuestions.isEmpty()) 0L else ((correct * 100L) / activeQuizQuestions.size)
                                val elapsed = elapsedSeconds.coerceAtLeast(1)
                                viewModel.saveQuizAttempt(
                                    QuizAttempt(
                                        participantName = participantName.ifBlank { activeName },
                                        category = selectedCategory,
                                        score = score,
                                        totalQuestions = activeQuizQuestions.size.toLong(),
                                        durationSeconds = elapsed.toLong()
                                    )
                                )
                                quizState = "RESULT"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusHadir),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Selesai & Nilai")
                        }
                    }
                }
            }
        }

        "RESULT" -> {
            val correctCount = activeQuizQuestions.count { q ->
                userAnswers[q.id].orEmpty().trim().equals(q.correctAnswer.trim(), ignoreCase = true)
            }
            val scorePct = if (activeQuizQuestions.isEmpty()) 0 else (correctCount * 100 / activeQuizQuestions.size)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = primaryColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = ScoutGoldContainer, modifier = Modifier.size(48.dp))
                            Text("Skor Akhir: $scorePct", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
                            Text("Benar $correctCount dari ${activeQuizQuestions.size} soal", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
                            Button(
                                onClick = { quizState = "SETUP" },
                                colors = ButtonDefaults.buttonColors(containerColor = ScoutGoldContainer, contentColor = ScoutOnGoldContainer)
                            ) {
                                Text("Kembali ke Menu Kuis")
                            }
                        }
                    }
                }

                item {
                    SectionHeader("Pembahasan Jawaban")
                }

                itemsIndexed(activeQuizQuestions) { idx, q ->
                    val ans = userAnswers[q.id].orEmpty()
                    val isRight = ans.trim().equals(q.correctAnswer.trim(), ignoreCase = true)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, if (isRight) StatusHadir else StatusAlpa)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val reviewPhotoModel = remember(q.id, q.photoUri) { decodePhotoModel(q.photoUri) }
                            if (reviewPhotoModel != null) {
                                AsyncImage(
                                    model = reviewPhotoModel,
                                    contentDescription = "Foto stimulus pembahasan soal",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Text("${idx + 1}. ${q.prompt}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Jawaban Anda: ${ans.ifBlank { "(Kosong)" }}", color = if (isRight) StatusHadir else StatusAlpa, style = MaterialTheme.typography.bodySmall)
                            Text("Jawaban Benar: ${q.correctAnswer}", color = StatusHadir, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            if (q.explanation.isNotBlank()) {
                                Text("Pembahasan: ${q.explanation}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQuestionDialog && canManageQuiz) {
        QuizQuestionFormDialog(
            initial = editingQuestion,
            categories = quizCategories,
            onDismiss = { showQuestionDialog = false },
            onSave = { q ->
                viewModel.saveQuizQuestion(q)
                showQuestionDialog = false
            }
        )
    }

    if (showEditTabsDialog && canEditTabs) {
        CategoryTabsEditorDialog(
            title = "Sunting Tab Judul Kuis",
            subtitle = "Sesuaikan pengelompokan jenis kuis sesuai bidang materi pramuka. Soal dan riwayat lama ikut diperbarui otomatis.",
            currentCategories = quizCategories,
            defaultCategories = BaristamaAppConfig.DEFAULT_QUIZ_CATEGORIES,
            onDismiss = { showEditTabsDialog = false },
            onSave = { newCats, renames ->
                renames[selectedCategory]?.let { selectedCategory = it }
                renames[leaderboardCategory]?.let { leaderboardCategory = it }
                renames[bankCategory]?.let { bankCategory = it }
                viewModel.updateCategoryTabs("QUIZ", newCats, renames)
                showEditTabsDialog = false
            }
        )
    }

    if (showEditCountsDialog && canEditTabs) {
        QuizQuestionCountsEditorDialog(
            currentCounts = questionCountOptions,
            onDismiss = { showEditCountsDialog = false },
            onSave = { updatedCounts ->
                viewModel.updateQuizQuestionCounts(updatedCounts)
                showEditCountsDialog = false
            }
        )
    }

    pendingDeleteRankEntry?.let { entry ->
        DeleteConfirmDialog(
            message = "Hapus seluruh riwayat nilai kuis milik \"${entry.bestAttempt.participantName}\" (${entry.submitCount} percobaan) dari papan peringkat?",
            onDismiss = { pendingDeleteRankEntry = null },
            onConfirm = {
                viewModel.deleteQuizAttempts(entry.attemptIds)
                pendingDeleteRankEntry = null
            }
        )
    }

    if (showClearLeaderboardConfirm) {
        val targetAttempts = if (leaderboardCategory == "Semua") {
            allAttempts
        } else {
            allAttempts.filter { it.category.equals(leaderboardCategory, ignoreCase = true) }
        }
        val scopeLabel = if (leaderboardCategory == "Semua") "semua kategori" else "kategori \"$leaderboardCategory\""
        DeleteConfirmDialog(
            message = "Hapus ${targetAttempts.size} riwayat nilai kuis pada $scopeLabel? Tindakan ini tidak dapat dibatalkan.",
            onDismiss = { showClearLeaderboardConfirm = false },
            onConfirm = {
                viewModel.deleteQuizAttempts(targetAttempts.map { it.id })
                showClearLeaderboardConfirm = false
            }
        )
    }

    pendingDeleteQuestion?.let { q ->
        DeleteConfirmDialog(
            message = "Hapus soal kuis \"${q.prompt.take(60)}\"?",
            onDismiss = { pendingDeleteQuestion = null },
            onConfirm = {
                viewModel.deleteQuizQuestion(q.id)
                pendingDeleteQuestion = null
            }
        )
    }

    zoomedStimulusModel?.let { model ->
        Dialog(
            onDismissRequest = { zoomedStimulusModel = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.92f),
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { zoomedStimulusModel = null }
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = model,
                        contentDescription = "Perbesar gambar stimulus soal",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentScale = ContentScale.Fit
                    )
                    IconButton(
                        onClick = { zoomedStimulusModel = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup pratinjau", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuizQuestionCountsEditorDialog(
    currentCounts: List<Int>,
    onDismiss: () -> Unit,
    onSave: (List<Int>) -> Unit
) {
    val editableCounts = remember(currentCounts) {
        mutableStateListOf<String>().apply { addAll(currentCounts.map { it.toString() }) }
    }
    var newCountText by remember { mutableStateOf("") }
    var pendingDeleteCountIdx by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Atur Tab Jumlah Soal Kuis") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Sesuaikan pilihan jumlah soal yang tampil bagi siswa (angka 1–100).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                editableCounts.forEachIndexed { idx, value ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = value,
                            onValueChange = { raw ->
                                editableCounts[idx] = raw.filter { it.isDigit() }.take(3)
                            },
                            label = { Text("Opsi ${idx + 1} (Soal)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        if (editableCounts.size > 1) {
                            IconButton(onClick = { pendingDeleteCountIdx = idx }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Hapus opsi jumlah", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = newCountText,
                        onValueChange = { raw -> newCountText = raw.filter { it.isDigit() }.take(3) },
                        label = { Text("Tambah jumlah baru") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            val parsed = newCountText.toIntOrNull()
                            if (parsed != null && parsed in 1..100 && editableCounts.size < 10) {
                                editableCounts.add(parsed.toString())
                                newCountText = ""
                            }
                        },
                        enabled = (newCountText.toIntOrNull() ?: 0) in 1..100 && editableCounts.size < 10
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tambah")
                    }
                }
                OutlinedButton(
                    onClick = {
                        editableCounts.clear()
                        editableCounts.addAll(BaristamaAppConfig.DEFAULT_QUIZ_QUESTION_COUNTS.map { it.toString() })
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Kembalikan ke Default (5, 8, 12)")
                }
            }
        },
        confirmButton = {
            val parsed = editableCounts.mapNotNull { it.toIntOrNull() }.filter { it in 1..100 }.distinct().sorted()
            Button(
                onClick = { onSave(parsed) },
                enabled = parsed.isNotEmpty()
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    pendingDeleteCountIdx?.let { idx ->
        val labelValue = editableCounts.getOrNull(idx).orEmpty()
        DeleteConfirmDialog(
            message = "Hapus pilihan jumlah $labelValue soal?",
            onDismiss = { pendingDeleteCountIdx = null },
            onConfirm = {
                if (idx in editableCounts.indices && editableCounts.size > 1) {
                    editableCounts.removeAt(idx)
                }
                pendingDeleteCountIdx = null
            }
        )
    }
}

@Composable
private fun QuizQuestionFormDialog(
    initial: QuizQuestion?,
    categories: List<String>,
    onDismiss: () -> Unit,
    onSave: (QuizQuestion) -> Unit
) {
    var category by remember {
        mutableStateOf(
            initial?.category?.takeIf { it in categories }
                ?: categories.firstOrNull()
                ?: BaristamaAppConfig.DEFAULT_QUIZ_CATEGORIES.first()
        )
    }
    var questionType by remember { mutableStateOf(initial?.questionType ?: "Pilihan Ganda") }
    var prompt by remember { mutableStateOf(initial?.prompt ?: "") }
    var optA by remember { mutableStateOf(initial?.options?.getOrNull(0) ?: "") }
    var optB by remember { mutableStateOf(initial?.options?.getOrNull(1) ?: "") }
    var optC by remember { mutableStateOf(initial?.options?.getOrNull(2) ?: "") }
    var optD by remember { mutableStateOf(initial?.options?.getOrNull(3) ?: "") }
    var correctAnswer by remember { mutableStateOf(initial?.correctAnswer ?: "") }
    var explanation by remember { mutableStateOf(initial?.explanation ?: "") }
    var symbolHint by remember { mutableStateOf(initial?.symbolHint ?: "") }
    var photoUri by remember { mutableStateOf(initial?.photoUri ?: "") }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var confirmDeletePhoto by remember { mutableStateOf(false) }

    val stimulusPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingCropUri = uri
        }
    }

    val cleanOptions = listOf(optA, optB, optC, optD).map { it.trim() }.filter { it.isNotBlank() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Soal Kuis" else "Edit Soal Kuis") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SimpleDropdownField("Kategori", category, categories) { category = it }
                SimpleDropdownField("Tipe Soal", questionType, listOf("Pilihan Ganda", "Isian Singkat")) {
                    questionType = it
                }
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Pertanyaan") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Foto Stimulus Soal (Opsional)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        val previewModel = remember(photoUri) { decodePhotoModel(photoUri) }
                        if (previewModel != null) {
                            AsyncImage(
                                model = previewModel,
                                contentDescription = "Pratinjau foto stimulus soal",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    stimulusPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pick_quiz_photo_button")
                            ) {
                                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (photoUri.isBlank()) "Tambah Foto" else "Ganti Foto")
                            }
                            if (photoUri.isNotBlank()) {
                                TextButton(onClick = { confirmDeletePhoto = true }) {
                                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
                if (questionType == "Pilihan Ganda") {
                    OutlinedTextField(value = optA, onValueChange = { optA = it }, label = { Text("Pilihan A") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optB, onValueChange = { optB = it }, label = { Text("Pilihan B") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optC, onValueChange = { optC = it }, label = { Text("Pilihan C (Opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optD, onValueChange = { optD = it }, label = { Text("Pilihan D (Opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (cleanOptions.isNotEmpty()) {
                        SimpleDropdownField(
                            label = "Jawaban Benar",
                            value = if (correctAnswer in cleanOptions) correctAnswer else cleanOptions.first(),
                            options = cleanOptions,
                            onSelected = { correctAnswer = it }
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = correctAnswer,
                        onValueChange = { correctAnswer = it },
                        label = { Text("Jawaban Benar") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = explanation,
                    onValueChange = { explanation = it },
                    label = { Text("Pembahasan Singkat (Opsional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = symbolHint,
                    onValueChange = { symbolHint = it },
                    label = { Text("Kode Ilustrasi (Opsional, misal SEMAPHORE_A)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val finalOptions = if (questionType == "Pilihan Ganda") cleanOptions else emptyList()
            val finalAnswer = if (questionType == "Pilihan Ganda" && correctAnswer !in finalOptions) {
                finalOptions.firstOrNull().orEmpty()
            } else {
                correctAnswer.trim()
            }
            Button(
                onClick = {
                    onSave(
                        (initial ?: QuizQuestion()).copy(
                            category = category,
                            questionType = questionType,
                            prompt = prompt.trim(),
                            options = finalOptions,
                            correctAnswer = finalAnswer,
                            explanation = explanation.trim().ifBlank { "Jawaban benar: $finalAnswer" },
                            symbolHint = symbolHint.trim(),
                            photoUri = photoUri
                        )
                    )
                },
                enabled = prompt.trim().length >= 3 && finalAnswer.isNotBlank() && (questionType != "Pilihan Ganda" || finalOptions.size >= 2)
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    pendingCropUri?.let { uri ->
        PhotoCropResizeDialog(
            sourceModel = uri,
            title = "Atur Foto Stimulus Soal (16:9)",
            maxBase64Chars = 220_000,
            aspectRatio = 16f / 9f,
            onDismiss = { pendingCropUri = null },
            onApply = { croppedUri ->
                photoUri = croppedUri
                pendingCropUri = null
            }
        )
    }

    if (confirmDeletePhoto) {
        DeleteConfirmDialog(
            message = "Hapus foto stimulus pada soal ini?",
            onDismiss = { confirmDeletePhoto = false },
            onConfirm = {
                photoUri = ""
                confirmDeletePhoto = false
            }
        )
    }
}
