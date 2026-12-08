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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import com.example.ui.components.FadeInBlock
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
import com.example.ui.theme.StatusHadirContainer
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay

private data class RankedQuizEntry(
    val entryKey: String,
    val participantName: String,
    val displayScore: Long,
    val subtitleText: String,
    val detailBreakdown: String,
    val materialsCount: Int,
    val totalQuestionsCount: Long,
    val totalDurationSeconds: Long,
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
        val bestComparator = compareBy<QuizAttempt>(
            { it.score },
            { it.totalQuestions },
            { -it.durationSeconds }
        )
        if (leaderboardCategory == "Semua") {
            allAttempts
                .groupBy { it.participantName.trim().lowercase().ifBlank { it.id } }
                .entries
                .mapNotNull { (studentKey, group) ->
                    val bestPerMaterial = group
                        .groupBy { it.category.trim().lowercase().ifBlank { "umum" } }
                        .values
                        .mapNotNull { matGroup -> matGroup.maxWithOrNull(bestComparator) }
                    if (bestPerMaterial.isEmpty()) return@mapNotNull null

                    val displayName = group.firstOrNull { it.participantName.isNotBlank() }?.participantName?.trim()
                        ?: "Peserta"
                    val totalScoreAll = bestPerMaterial.sumOf { it.score }
                    val totalQuestionsAll = bestPerMaterial.sumOf { it.totalQuestions }
                    val totalDurationAll = bestPerMaterial.sumOf { it.durationSeconds }
                    val breakdown = bestPerMaterial
                        .sortedByDescending { it.score }
                        .joinToString(" • ") { "${it.category} (${it.score})" }

                    RankedQuizEntry(
                        entryKey = "all_$studentKey",
                        participantName = displayName,
                        displayScore = totalScoreAll,
                        subtitleText = "${bestPerMaterial.size} Materi • ${group.size}x kuis • $totalQuestionsAll Soal",
                        detailBreakdown = breakdown,
                        materialsCount = bestPerMaterial.size,
                        totalQuestionsCount = totalQuestionsAll,
                        totalDurationSeconds = totalDurationAll,
                        submitCount = group.size,
                        attemptIds = group.map { it.id }.filter { it.isNotBlank() }
                    )
                }
                .sortedWith(
                    compareByDescending<RankedQuizEntry> { it.displayScore }
                        .thenByDescending { it.materialsCount }
                        .thenByDescending { it.totalQuestionsCount }
                        .thenBy { it.totalDurationSeconds }
                        .thenBy { it.participantName.lowercase() }
                )
        } else {
            allAttempts
                .filter { it.category.equals(leaderboardCategory, ignoreCase = true) }
                .groupBy { it.participantName.trim().lowercase().ifBlank { it.id } }
                .entries
                .mapNotNull { (studentKey, group) ->
                    val best = group.maxWithOrNull(bestComparator) ?: return@mapNotNull null
                    val attemptSuffix = if (group.size > 1) " • ${group.size}x percobaan (skor terbaik)" else ""
                    RankedQuizEntry(
                        entryKey = "cat_${leaderboardCategory}_$studentKey",
                        participantName = best.participantName.trim().ifBlank { "Peserta" },
                        displayScore = best.score,
                        subtitleText = "${best.category} • ${best.totalQuestions} Soal$attemptSuffix",
                        detailBreakdown = "",
                        materialsCount = 1,
                        totalQuestionsCount = best.totalQuestions,
                        totalDurationSeconds = best.durationSeconds,
                        submitCount = group.size,
                        attemptIds = group.map { it.id }.filter { it.isNotBlank() }
                    )
                }
                .sortedWith(
                    compareByDescending<RankedQuizEntry> { it.displayScore }
                        .thenByDescending { it.totalQuestionsCount }
                        .thenBy { it.totalDurationSeconds }
                        .thenBy { it.participantName.lowercase() }
                )
        }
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

                AnimatedContent(
                    targetState = setupTab,
                    transitionSpec = {
                        fadeIn(tween(480)) togetherWith fadeOut(tween(220))
                    },
                    label = "quiz_setup_tab_fade"
                ) { currentTab ->
                when (currentTab) {
                    0 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item {
                                FadeInBlock {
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
                    }

                    1 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                FadeInBlock {
                                    SectionHeader(
                                        title = "Papan Peringkat & Riwayat Nilai",
                                        subtitle = if (leaderboardCategory == "Semua") {
                                            "Akumulasi total skor seluruh materi yang dikerjakan tiap siswa"
                                        } else {
                                            "Menampilkan skor terbaik tiap peserta pada materi $leaderboardCategory"
                                        },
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
                            }
                            item {
                                FadeInBlock(delayMillis = 30) {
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
                            }
                            if (rankedLeaderboard.isEmpty()) {
                                item {
                                    FadeInBlock(delayMillis = 60) {
                                        EmptyStatePanel(
                                            icon = Icons.Rounded.EmojiEvents,
                                            title = if (leaderboardCategory == "Semua") "Belum ada riwayat skor kuis" else "Belum ada skor di tab $leaderboardCategory",
                                            subtitle = "Selesaikan kuis di tab Mulai Kuis untuk masuk ke papan peringkat."
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    rankedLeaderboard,
                                    key = { _, item -> item.entryKey }
                                ) { idx, entry ->
                                    FadeInBlock {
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
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    "${idx + 1}. ${entry.participantName}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    entry.subtitleText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (entry.detailBreakdown.isNotBlank()) {
                                                    Text(
                                                        entry.detailBreakdown,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = primaryColor
                                                    )
                                                }
                                            }
                                            Surface(color = ScoutGoldContainer, shape = RoundedCornerShape(10.dp)) {
                                                Text(
                                                    text = "${entry.displayScore} Poin",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ScoutOnGoldContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                            if (canManageQuiz) {
                                                IconButton(
                                                    onClick = { pendingDeleteRankEntry = entry },
                                                    modifier = Modifier.testTag("delete_rank_entry_${entry.entryKey}")
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Delete,
                                                        contentDescription = "Hapus riwayat ${entry.participantName}",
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
                                FadeInBlock {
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
                            }
                            item {
                                FadeInBlock(delayMillis = 30) {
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
                            }
                            if (bankList.isEmpty()) {
                                item {
                                    FadeInBlock(delayMillis = 60) {
                                        EmptyStatePanel(
                                            icon = Icons.AutoMirrored.Rounded.LibraryBooks,
                                            title = "Belum ada soal pada kategori ini",
                                            subtitle = "Ketuk Tambah untuk membuat pertanyaan kuis baru."
                                        )
                                    }
                                }
                            } else {
                                items(bankList, key = { it.id }) { q ->
                                    FadeInBlock {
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
            defaultCategory = bankCategory,
            categories = quizCategories,
            onDismiss = { showQuestionDialog = false },
            onSaveQuestion = { q, keepOpenForNext ->
                viewModel.saveQuizQuestion(q)
                if (!keepOpenForNext) {
                    showQuestionDialog = false
                }
            },
            onSaveBulk = { list ->
                list.forEach { q -> viewModel.saveQuizQuestion(q) }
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
            message = "Hapus seluruh riwayat nilai kuis milik \"${entry.participantName}\" (${entry.submitCount} percobaan) dari papan peringkat?",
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuizQuestionFormDialog(
    initial: QuizQuestion?,
    defaultCategory: String,
    categories: List<String>,
    onDismiss: () -> Unit,
    onSaveQuestion: (QuizQuestion, Boolean) -> Unit,
    onSaveBulk: (List<QuizQuestion>) -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val initialCat = initial?.category?.takeIf { it in categories }
        ?: defaultCategory.takeIf { it in categories }
        ?: categories.firstOrNull()
        ?: BaristamaAppConfig.DEFAULT_QUIZ_CATEGORIES.first()

    var category by remember { mutableStateOf(initialCat) }
    var entryMode by remember { mutableIntStateOf(0) } // 0 = Formulir Google Form, 1 = Impor Banyak Soal
    var addedCount by remember { mutableIntStateOf(0) }

    // Single-entry Google-Forms-style state
    val initialType = when {
        initial == null -> "Pilihan Ganda"
        initial.questionType == "Benar / Salah" ||
            (initial.options.size == 2 &&
                initial.options.any { it.equals("Benar", ignoreCase = true) } &&
                initial.options.any { it.equals("Salah", ignoreCase = true) }) -> "Benar / Salah"
        initial.questionType == "Isian Singkat" -> "Isian Singkat"
        else -> "Pilihan Ganda"
    }
    var questionType by remember { mutableStateOf(initialType) }
    var prompt by remember { mutableStateOf(initial?.prompt ?: "") }

    val optionItems = remember {
        mutableStateListOf<String>().apply {
            val loaded = initial?.options?.take(6).orEmpty()
            if (loaded.size >= 2 && initialType == "Pilihan Ganda") {
                addAll(loaded)
            } else {
                addAll(listOf("", "", "", ""))
            }
        }
    }
    var correctOptionIndex by remember {
        mutableIntStateOf(
            if (initial != null && initialType == "Pilihan Ganda") {
                val found = optionItems.indexOfFirst { it.trim().equals(initial.correctAnswer.trim(), ignoreCase = true) }
                if (found >= 0) found else 0
            } else 0
        )
    }
    var trueFalseAnswer by remember {
        mutableStateOf(
            if (initial?.correctAnswer?.equals("Salah", ignoreCase = true) == true) "Salah" else "Benar"
        )
    }
    var shortAnswer by remember {
        mutableStateOf(if (initialType == "Isian Singkat") initial?.correctAnswer.orEmpty() else "")
    }
    var showExtras by remember {
        mutableStateOf(!initial?.explanation.isNullOrBlank() || !initial?.symbolHint.isNullOrBlank())
    }
    var explanation by remember { mutableStateOf(initial?.explanation ?: "") }
    var symbolHint by remember { mutableStateOf(initial?.symbolHint ?: "") }
    var showPhotoSection by remember { mutableStateOf(!initial?.photoUri.isNullOrBlank()) }
    var photoUri by remember { mutableStateOf(initial?.photoUri ?: "") }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var confirmDeletePhoto by remember { mutableStateOf(false) }

    // Bulk paste state
    var bulkRawText by remember { mutableStateOf("") }
    val parsedBulkQuestions = remember(bulkRawText, category) {
        parseBulkQuizQuestions(bulkRawText, category)
    }

    val stimulusPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingCropUri = uri
            showPhotoSection = true
        }
    }

    fun resetForNextQuestion() {
        prompt = ""
        optionItems.clear()
        optionItems.addAll(listOf("", "", "", ""))
        correctOptionIndex = 0
        trueFalseAnswer = "Benar"
        shortAnswer = ""
        explanation = ""
        symbolHint = ""
        photoUri = ""
        showPhotoSection = false
    }

    fun buildCurrentQuestionOrNull(): QuizQuestion? {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.length < 3) return null
        return when (questionType) {
            "Pilihan Ganda" -> {
                val nonBlankPairs = optionItems.mapIndexedNotNull { index, text ->
                    val trimmed = text.trim()
                    if (trimmed.isNotBlank()) index to trimmed else null
                }
                if (nonBlankPairs.size < 2) return null
                val chosenAnswer = nonBlankPairs.firstOrNull { it.first == correctOptionIndex }?.second
                    ?: nonBlankPairs.first().second
                val finalOptions = nonBlankPairs.map { it.second }.take(6)
                (initial ?: QuizQuestion()).copy(
                    category = category,
                    questionType = "Pilihan Ganda",
                    prompt = cleanPrompt.take(800),
                    options = finalOptions,
                    correctAnswer = chosenAnswer.take(200),
                    explanation = explanation.trim().ifBlank { "Jawaban benar: $chosenAnswer" }.take(1000),
                    symbolHint = symbolHint.trim().take(200),
                    photoUri = photoUri
                )
            }

            "Benar / Salah" -> {
                val chosen = if (trueFalseAnswer == "Salah") "Salah" else "Benar"
                (initial ?: QuizQuestion()).copy(
                    category = category,
                    questionType = "Benar / Salah",
                    prompt = cleanPrompt.take(800),
                    options = listOf("Benar", "Salah"),
                    correctAnswer = chosen,
                    explanation = explanation.trim().ifBlank { "Jawaban benar: $chosen" }.take(1000),
                    symbolHint = symbolHint.trim().take(200),
                    photoUri = photoUri
                )
            }

            else -> {
                val cleanShort = shortAnswer.trim()
                if (cleanShort.isBlank()) return null
                (initial ?: QuizQuestion()).copy(
                    category = category,
                    questionType = "Isian Singkat",
                    prompt = cleanPrompt.take(800),
                    options = emptyList(),
                    correctAnswer = cleanShort.take(200),
                    explanation = explanation.trim().ifBlank { "Jawaban benar: $cleanShort" }.take(1000),
                    symbolHint = symbolHint.trim().take(200),
                    photoUri = photoUri
                )
            }
        }
    }

    val currentReadyQuestion = buildCurrentQuestionOrNull()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 18.dp)
                .widthIn(max = 580.dp)
                .fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Google-Forms-style colored top accent bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(primaryColor)
                )

                // Sticky Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (initial == null) "Buat Soal Kuis Cepat" else "Edit Soal Kuis",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Format ringkas ala formulir untuk menambah banyak soal dengan cepat",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (addedCount > 0) {
                        Surface(
                            color = StatusHadirContainer,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "+$addedCount tersimpan",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = StatusHadir,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup form soal")
                    }
                }

                if (initial == null) {
                    BaristamaSegmentedTabs(
                        tabs = listOf(
                            PillTabItem("Formulir Soal", Icons.Rounded.Quiz, "quiz_mode_single"),
                            PillTabItem("Impor Banyak Soal", Icons.Rounded.ContentPaste, "quiz_mode_bulk")
                        ),
                        selectedIndex = entryMode,
                        onSelect = { entryMode = it },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SimpleDropdownField("Materi / Kategori Kuis", category, categories) { category = it }

                    if (entryMode == 0 || initial != null) {
                        // Question type pill selector
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Jenis Pertanyaan",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("Pilihan Ganda", "Benar / Salah", "Isian Singkat").forEach { typeLabel ->
                                    FilterChip(
                                        selected = questionType == typeLabel,
                                        onClick = { questionType = typeLabel },
                                        label = { Text(typeLabel) }
                                    )
                                }
                            }
                        }

                        // Google Forms Question Card
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.2.dp, primaryColor.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = prompt,
                                    onValueChange = { prompt = it },
                                    label = { Text("Pertanyaan") },
                                    placeholder = { Text("Tulis pertanyaan kuis di sini...") },
                                    minLines = 2,
                                    maxLines = 5,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quiz_question_prompt_input")
                                )

                                // Compact optional attachments row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TextButton(
                                        onClick = { showPhotoSection = !showPhotoSection },
                                        modifier = Modifier.testTag("toggle_quiz_photo_button")
                                    ) {
                                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (photoUri.isNotBlank()) "Foto Terpasang" else "Tambah Gambar")
                                    }
                                    TextButton(
                                        onClick = { showExtras = !showExtras },
                                        modifier = Modifier.testTag("toggle_quiz_extras_button")
                                    ) {
                                        Icon(
                                            if (showExtras) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Pembahasan / Simbol")
                                    }
                                }

                                if (showPhotoSection || photoUri.isNotBlank()) {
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
                                            Text(if (photoUri.isBlank()) "Pilih Gambar Soal" else "Ganti Gambar")
                                        }
                                        if (photoUri.isNotBlank()) {
                                            TextButton(onClick = { confirmDeletePhoto = true }) {
                                                Text("Hapus", color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                when (questionType) {
                                    "Pilihan Ganda" -> {
                                        Text(
                                            text = "Opsi Jawaban (ketuk ikon bulat di kiri untuk menandai Kunci Jawaban)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        optionItems.forEachIndexed { idx, optionText ->
                                            val isCorrect = idx == correctOptionIndex
                                            Surface(
                                                color = if (isCorrect) StatusHadirContainer.copy(alpha = 0.55f) else Color.Transparent,
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(
                                                    width = if (isCorrect) 1.5.dp else 0.dp,
                                                    color = if (isCorrect) StatusHadir else Color.Transparent
                                                ),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    IconButton(
                                                        onClick = { correctOptionIndex = idx },
                                                        modifier = Modifier.testTag("select_correct_option_$idx")
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isCorrect) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                            contentDescription = "Tandai Opsi ${'A' + idx} sebagai jawaban benar",
                                                            tint = if (isCorrect) StatusHadir else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    OutlinedTextField(
                                                        value = optionText,
                                                        onValueChange = { optionItems[idx] = it },
                                                        label = {
                                                            Text(
                                                                if (isCorrect) "Opsi ${'A' + idx} (Kunci Benar)"
                                                                else "Opsi ${'A' + idx}"
                                                            )
                                                        },
                                                        singleLine = true,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .testTag("quiz_option_input_$idx")
                                                    )
                                                    if (optionItems.size > 2) {
                                                        IconButton(
                                                            onClick = {
                                                                optionItems.removeAt(idx)
                                                                if (correctOptionIndex >= optionItems.size) {
                                                                    correctOptionIndex = optionItems.lastIndex.coerceAtLeast(0)
                                                                } else if (idx < correctOptionIndex) {
                                                                    correctOptionIndex--
                                                                }
                                                            }
                                                        ) {
                                                            Icon(
                                                                Icons.Rounded.Close,
                                                                contentDescription = "Hapus opsi ${'A' + idx}",
                                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (optionItems.size < 6) {
                                            TextButton(
                                                onClick = { optionItems.add("") },
                                                modifier = Modifier.testTag("add_quiz_option_button")
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Tambah Opsi ${'A' + optionItems.size}")
                                            }
                                        }
                                    }

                                    "Benar / Salah" -> {
                                        Text(
                                            text = "Pilih Kunci Jawaban Benar atau Salah:",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            listOf("Benar", "Salah").forEach { choice ->
                                                val picked = trueFalseAnswer == choice
                                                Card(
                                                    onClick = { trueFalseAnswer = choice },
                                                    colors = CardDefaults.cardColors(
                                                        containerColor = if (picked) StatusHadirContainer else MaterialTheme.colorScheme.surfaceContainerLow
                                                    ),
                                                    border = BorderStroke(
                                                        1.5.dp,
                                                        if (picked) StatusHadir else MaterialTheme.colorScheme.outlineVariant
                                                    ),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 12.dp, vertical = 14.dp),
                                                        horizontalArrangement = Arrangement.Center,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = if (picked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                            contentDescription = null,
                                                            tint = if (picked) StatusHadir else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                        Text(
                                                            text = choice,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (picked) StatusHadir else MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    else -> {
                                        OutlinedTextField(
                                            value = shortAnswer,
                                            onValueChange = { shortAnswer = it },
                                            label = { Text("Kunci Jawaban Singkat") },
                                            placeholder = { Text("Contoh: Baden Powell") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                if (showExtras) {
                                    OutlinedTextField(
                                        value = explanation,
                                        onValueChange = { explanation = it },
                                        label = { Text("Pembahasan Singkat (Opsional)") },
                                        placeholder = { Text("Otomatis terisi jika dikosongkan") },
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
                            }
                        }
                    } else {
                        // BULK IMPORT MODE (Paste many questions at once)
                        Surface(
                            color = ScoutGoldContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ScoutGold.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ScoutOnGoldContainer, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "Format Tempel Cepat",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = ScoutOnGoldContainer
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            bulkRawText = """
                                                1. Siapakah Bapak Pandu Sedunia?
                                                *A. Lord Baden-Powell
                                                B. Ki Hajar Dewantara
                                                C. Ir. Soekarno
                                                D. Mohammad Hatta

                                                2. Dasa Darma Pramuka terdiri dari berapa poin?
                                                A. 8 poin
                                                B. 10 poin
                                                C. 12 poin
                                                D. 14 poin
                                                Jawaban: B
                                            """.trimIndent()
                                        }
                                    ) {
                                        Text("Isi Contoh")
                                    }
                                }
                                Text(
                                    text = "Tempel soal dari Word/WhatsApp/Docs. Tandai jawaban benar dengan tanda * di depan opsi (contoh *A. ...) atau tulis baris \"Jawaban: A\" di bawah opsi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ScoutOnGoldContainer
                                )
                            }
                        }

                        OutlinedTextField(
                            value = bulkRawText,
                            onValueChange = { bulkRawText = it },
                            label = { Text("Tempel Daftar Soal di Sini") },
                            placeholder = { Text("1. Pertanyaan...\n*A. Opsi benar\nB. Opsi lain\nC. Opsi lain\nD. Opsi lain") },
                            minLines = 7,
                            maxLines = 14,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quiz_bulk_input")
                        )

                        if (bulkRawText.isNotBlank()) {
                            Surface(
                                color = if (parsedBulkQuestions.isNotEmpty()) StatusHadirContainer else MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (parsedBulkQuestions.isNotEmpty()) {
                                            "${parsedBulkQuestions.size} soal terdeteksi & siap disimpan ke kategori \"$category\""
                                        } else {
                                            "Belum ada soal valid terdeteksi. Pastikan setiap soal memiliki pertanyaan, minimal 2 opsi (A/B...), dan kunci jawaban (* atau Jawaban: A)."
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (parsedBulkQuestions.isNotEmpty()) StatusHadir else MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    parsedBulkQuestions.take(5).forEachIndexed { idx, pq ->
                                        Text(
                                            text = "${idx + 1}. ${pq.prompt.take(70)} -> Kunci: ${pq.correctAnswer}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (parsedBulkQuestions.size > 5) {
                                        Text(
                                            text = "...dan ${parsedBulkQuestions.size - 5} soal lainnya.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Footer Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (entryMode == 0 || initial != null) {
                        if (initial == null) {
                            OutlinedButton(
                                onClick = {
                                    currentReadyQuestion?.let { q ->
                                        onSaveQuestion(q, false)
                                    }
                                },
                                enabled = currentReadyQuestion != null,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("save_quiz_and_close_button")
                            ) {
                                Text("Simpan & Tutup")
                            }
                            Button(
                                onClick = {
                                    currentReadyQuestion?.let { q ->
                                        onSaveQuestion(q, true)
                                        addedCount++
                                        resetForNextQuestion()
                                    }
                                },
                                enabled = currentReadyQuestion != null,
                                colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("save_quiz_and_next_button")
                            ) {
                                Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Simpan & Lanjut")
                            }
                        } else {
                            TextButton(onClick = onDismiss) { Text("Batal") }
                            Button(
                                onClick = {
                                    currentReadyQuestion?.let { q -> onSaveQuestion(q, false) }
                                },
                                enabled = currentReadyQuestion != null,
                                colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Simpan Perubahan")
                            }
                        }
                    } else {
                        TextButton(onClick = onDismiss) { Text("Batal") }
                        Button(
                            onClick = {
                                if (parsedBulkQuestions.isNotEmpty()) {
                                    onSaveBulk(parsedBulkQuestions)
                                }
                            },
                            enabled = parsedBulkQuestions.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("save_bulk_quiz_button")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Simpan Semua (${parsedBulkQuestions.size} Soal)")
                        }
                    }
                }
            }
        }
    }

    pendingCropUri?.let { uri ->
        PhotoCropResizeDialog(
            sourceModel = uri,
            title = "Atur Foto Stimulus Soal",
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

private fun parseBulkQuizQuestions(rawText: String, category: String): List<QuizQuestion> {
    val cleanRaw = rawText.replace("\r\n", "\n").trim()
    if (cleanRaw.isBlank()) return emptyList()

    // Split on numbered question starts (e.g. "1. ", "2) ", "Soal 3:") or double blank lines
    val numberedStartRegex = Regex("""(?m)^(?:\d{1,3}[.)]\s+|Soal\s+\d{1,3}\s*[:.)]?\s+)""")
    val blocks = if (numberedStartRegex.containsMatchIn(cleanRaw)) {
        val matches = numberedStartRegex.findAll(cleanRaw).toList()
        matches.mapIndexed { idx, match ->
            val start = match.range.first
            val end = matches.getOrNull(idx + 1)?.range?.first ?: cleanRaw.length
            cleanRaw.substring(start, end).trim()
        }
    } else {
        cleanRaw.split(Regex("""\n\s*\n+""")).map { it.trim() }.filter { it.isNotBlank() }
    }

    val optionRegex = Regex("""^\s*(\*)?\s*([A-Fa-f])\s*[.):\-]\s*(.+)$""")
    val answerRegex = Regex("""^\s*(?:Jawaban|Kunci(?:\s+Jawaban)?|Answer|Ans)\s*[:=]\s*(.+)$""", RegexOption.IGNORE_CASE)
    val explanationRegex = Regex("""^\s*(?:Pembahasan|Penjelasan)\s*[:=]\s*(.+)$""", RegexOption.IGNORE_CASE)

    return blocks.mapNotNull { block ->
        val lines = block.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return@mapNotNull null

        val promptParts = mutableListOf<String>()
        val parsedOptions = mutableListOf<Pair<String, String>>() // letter -> option text
        var starredAnswerText: String? = null
        var explicitAnswerRaw: String? = null
        var explanationText = ""

        lines.forEachIndexed { idx, line ->
            val optMatch = optionRegex.matchEntire(line)
            val ansMatch = answerRegex.matchEntire(line)
            val expMatch = explanationRegex.matchEntire(line)
            when {
                ansMatch != null -> explicitAnswerRaw = ansMatch.groupValues[1].trim()
                expMatch != null -> explanationText = expMatch.groupValues[1].trim()
                optMatch != null -> {
                    val hasPrefixStar = optMatch.groupValues[1] == "*"
                    val letter = optMatch.groupValues[2].uppercase()
                    var optVal = optMatch.groupValues[3].trim()
                    val hasSuffixStar = optVal.endsWith("*")
                    if (hasSuffixStar) optVal = optVal.removeSuffix("*").trim()
                    if (optVal.isNotBlank()) {
                        parsedOptions.add(letter to optVal)
                        if (hasPrefixStar || hasSuffixStar) {
                            starredAnswerText = optVal
                        }
                    }
                }
                parsedOptions.isEmpty() -> {
                    val cleanedPromptLine = if (idx == 0) {
                        line.replace(Regex("""^(?:\d{1,3}[.)]\s+|Soal\s+\d{1,3}\s*[:.)]?\s+)""", RegexOption.IGNORE_CASE), "").trim()
                    } else line
                    if (cleanedPromptLine.isNotBlank()) promptParts.add(cleanedPromptLine)
                }
            }
        }

        val finalPrompt = promptParts.joinToString(" ").trim()
        if (finalPrompt.length < 3) return@mapNotNull null

        val cleanOptions = parsedOptions.map { it.second }.take(6)
        if (cleanOptions.size >= 2) {
            val resolvedAnswer = when {
                !starredAnswerText.isNullOrBlank() -> starredAnswerText!!
                !explicitAnswerRaw.isNullOrBlank() -> {
                    val rawAns = explicitAnswerRaw!!.trim()
                    val letterToken = Regex("""^([A-Fa-f])(?:[.)\s]|$)""").find(rawAns)?.groupValues?.get(1)?.uppercase()
                    val byLetter = letterToken?.let { ltr ->
                        parsedOptions.firstOrNull { it.first == ltr }?.second
                    }
                    byLetter ?: cleanOptions.firstOrNull { it.equals(rawAns, ignoreCase = true) } ?: cleanOptions.first()
                }
                else -> return@mapNotNull null
            }
            val isTrueFalse = cleanOptions.size == 2 &&
                cleanOptions.any { it.equals("Benar", ignoreCase = true) } &&
                cleanOptions.any { it.equals("Salah", ignoreCase = true) }
            QuizQuestion(
                category = category,
                questionType = if (isTrueFalse) "Benar / Salah" else "Pilihan Ganda",
                prompt = finalPrompt.take(800),
                options = cleanOptions,
                correctAnswer = resolvedAnswer.take(200),
                explanation = explanationText.ifBlank { "Jawaban benar: $resolvedAnswer" }.take(1000)
            )
        } else if (!explicitAnswerRaw.isNullOrBlank()) {
            val cleanAns = explicitAnswerRaw!!.trim()
            val isTf = cleanAns.equals("Benar", ignoreCase = true) || cleanAns.equals("Salah", ignoreCase = true)
            QuizQuestion(
                category = category,
                questionType = if (isTf) "Benar / Salah" else "Isian Singkat",
                prompt = finalPrompt.take(800),
                options = if (isTf) listOf("Benar", "Salah") else emptyList(),
                correctAnswer = if (isTf) {
                    if (cleanAns.equals("Salah", ignoreCase = true)) "Salah" else "Benar"
                } else {
                    cleanAns.take(200)
                },
                explanation = explanationText.ifBlank { "Jawaban benar: $cleanAns" }.take(1000)
            )
        } else {
            null
        }
    }
}
