package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AppRole
import com.example.data.model.QuizAttempt
import com.example.data.model.QuizQuestion
import com.example.ui.components.BaristamaScrollableTabs
import com.example.ui.components.BaristamaSegmentedTabs
import com.example.ui.components.EmptyStatePanel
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

private val QUIZ_CATEGORIES = listOf(
    "Semua Kategori",
    "Pengetahuan kepramukaan",
    "Semaphore",
    "Morse",
    "Tali-temali",
    "PBB",
    "Kesehatan",
    "Wawasan kebangsaan",
    "Pengetahuan umum"
)

@Composable
fun QuizScreen(viewModel: BaristamaViewModel) {
    val appConfig = LocalBaristamaConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val activeName by viewModel.activePortalName.collectAsStateWithLifecycle()
    val questionsState by viewModel.quizQuestionsState.collectAsStateWithLifecycle()
    val attemptsState by viewModel.quizAttemptsState.collectAsStateWithLifecycle()

    val allQuestions = (questionsState as? UiState.Success)?.data.orEmpty()
    val attempts = (attemptsState as? UiState.Success)?.data.orEmpty().sortedByDescending { it.score }
    val canManageQuiz = activeRole != AppRole.ANGGOTA && !viewModel.isMemberPinSession

    var setupTab by remember { mutableIntStateOf(0) } // 0 = Mulai Kuis, 1 = Peringkat, 2 = Bank Soal (Admin/Pembina)
    var selectedCategory by remember { mutableStateOf("Semua Kategori") }
    var bankCategory by remember { mutableStateOf("Semua Kategori") }
    var selectedCount by remember { mutableIntStateOf(5) }
    var durationMinutes by remember { mutableIntStateOf(3) }
    var participantName by remember(activeName) { mutableStateOf(activeName) }

    var activeQuizQuestions by remember { mutableStateOf<List<QuizQuestion>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    val userAnswers = remember { mutableStateMapOf<String, String>() }
    var secondsLeft by remember { mutableIntStateOf(180) }
    var quizState by remember { mutableStateOf("SETUP") } // SETUP, RUNNING, RESULT

    var editingQuestion by remember { mutableStateOf<QuizQuestion?>(null) }
    var showQuestionDialog by remember { mutableStateOf(false) }

    LaunchedEffect(canManageQuiz) {
        if (!canManageQuiz && setupTab == 2) setupTab = 0
    }

    LaunchedEffect(quizState) {
        while (quizState == "RUNNING" && secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
            if (secondsLeft == 0) {
                val correct = activeQuizQuestions.count { q ->
                    userAnswers[q.id].orEmpty().trim().equals(q.correctAnswer.trim(), ignoreCase = true)
                }
                val score = if (activeQuizQuestions.isEmpty()) 0L else ((correct * 100L) / activeQuizQuestions.size)
                viewModel.saveQuizAttempt(
                    QuizAttempt(
                        participantName = participantName.ifBlank { activeName },
                        category = selectedCategory,
                        score = score,
                        totalQuestions = activeQuizQuestions.size.toLong(),
                        durationSeconds = (durationMinutes * 60).toLong()
                    )
                )
                quizState = "RESULT"
            }
        }
    }

    when (quizState) {
        "SETUP" -> {
            Column(modifier = Modifier.fillMaxSize()) {
                val tabs = buildList {
                    add(PillTabItem("Mulai Kuis", Icons.Rounded.Quiz, "quiz_start_tab"))
                    add(PillTabItem("Peringkat", Icons.Rounded.EmojiEvents, "quiz_leaderboard_tab"))
                    if (canManageQuiz) {
                        add(PillTabItem("Bank Soal (${allQuestions.size})", Icons.Rounded.LibraryBooks, "quiz_bank_tab"))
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
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                                        Text("Pilih Kategori:", style = MaterialTheme.typography.labelLarge)
                                        BaristamaScrollableTabs(
                                            tabs = QUIZ_CATEGORIES.map { PillTabItem(it) },
                                            selectedIndex = QUIZ_CATEGORIES.indexOf(selectedCategory).coerceAtLeast(0),
                                            onSelect = { selectedCategory = QUIZ_CATEGORIES[it] }
                                        )
                                        Text("Jumlah Soal & Waktu:", style = MaterialTheme.typography.labelLarge)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(5, 8, 12).forEach { cnt ->
                                                FilterChip(
                                                    selected = selectedCount == cnt,
                                                    onClick = { selectedCount = cnt },
                                                    label = { Text("$cnt Soal") }
                                                )
                                            }
                                            listOf(2, 3, 5).forEach { mins ->
                                                FilterChip(
                                                    selected = durationMinutes == mins,
                                                    onClick = { durationMinutes = mins },
                                                    label = { Text("$mins Menit") }
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                val pool = if (selectedCategory == "Semua Kategori") {
                                                    allQuestions
                                                } else {
                                                    allQuestions.filter { it.category.equals(selectedCategory, ignoreCase = true) }
                                                }
                                                val picked = (pool.ifEmpty { allQuestions }).shuffled().take(selectedCount)
                                                if (picked.isNotEmpty()) {
                                                    activeQuizQuestions = picked
                                                    userAnswers.clear()
                                                    currentIndex = 0
                                                    secondsLeft = durationMinutes * 60
                                                    quizState = "RUNNING"
                                                }
                                            },
                                            enabled = allQuestions.isNotEmpty(),
                                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("start_quiz_button")
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Mulai Kuis Sekarang")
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
                                SectionHeader("Papan Peringkat & Riwayat Nilai", "Skor terbaik anggota ${appConfig.appName}")
                            }
                            if (attempts.isEmpty()) {
                                item {
                                    EmptyStatePanel(
                                        icon = Icons.Rounded.EmojiEvents,
                                        title = "Belum ada riwayat skor kuis",
                                        subtitle = "Selesaikan kuis di tab Mulai Kuis untuk masuk ke papan peringkat."
                                    )
                                }
                            } else {
                                itemsIndexed(attempts, key = { _, a -> a.id }) { idx, att ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Icon(
                                                    Icons.Rounded.EmojiEvents,
                                                    contentDescription = null,
                                                    tint = if (idx == 0) ScoutGold else primaryColor
                                                )
                                                Column {
                                                    Text("${idx + 1}. ${att.participantName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                    Text("${att.category} • ${att.totalQuestions} Soal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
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
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        val bankList = remember(allQuestions, bankCategory) {
                            if (bankCategory == "Semua Kategori") allQuestions
                            else allQuestions.filter { it.category.equals(bankCategory, ignoreCase = true) }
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
                                BaristamaScrollableTabs(
                                    tabs = QUIZ_CATEGORIES.map { PillTabItem(it) },
                                    selectedIndex = QUIZ_CATEGORIES.indexOf(bankCategory).coerceAtLeast(0),
                                    onSelect = { bankCategory = QUIZ_CATEGORIES[it] }
                                )
                            }
                            if (bankList.isEmpty()) {
                                item {
                                    EmptyStatePanel(
                                        icon = Icons.Rounded.LibraryBooks,
                                        title = "Belum ada soal pada kategori ini",
                                        subtitle = "Ketuk Tambah untuk membuat pertanyaan kuis baru."
                                    )
                                }
                            } else {
                                items(bankList, key = { it.id }) { q ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                                                    IconButton(onClick = { viewModel.deleteQuizQuestion(q.id) }) {
                                                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus Soal", tint = MaterialTheme.colorScheme.error)
                                                    }
                                                }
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
            val mins = secondsLeft / 60
            val secs = secondsLeft % 60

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
                            Icon(Icons.Rounded.Timer, contentDescription = null, tint = ScoutOnGoldContainer, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "%02d:%02d".format(mins, secs),
                                style = MaterialTheme.typography.labelLarge,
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
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                                val elapsed = (durationMinutes * 60 - secondsLeft).coerceAtLeast(1)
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
            onDismiss = { showQuestionDialog = false },
            onSave = { q ->
                viewModel.saveQuizQuestion(q)
                showQuestionDialog = false
            }
        )
    }
}

@Composable
private fun QuizQuestionFormDialog(
    initial: QuizQuestion?,
    onDismiss: () -> Unit,
    onSave: (QuizQuestion) -> Unit
) {
    var category by remember { mutableStateOf(initial?.category ?: QUIZ_CATEGORIES[1]) }
    var questionType by remember { mutableStateOf(initial?.questionType ?: "Pilihan Ganda") }
    var prompt by remember { mutableStateOf(initial?.prompt ?: "") }
    var optA by remember { mutableStateOf(initial?.options?.getOrNull(0) ?: "") }
    var optB by remember { mutableStateOf(initial?.options?.getOrNull(1) ?: "") }
    var optC by remember { mutableStateOf(initial?.options?.getOrNull(2) ?: "") }
    var optD by remember { mutableStateOf(initial?.options?.getOrNull(3) ?: "") }
    var correctAnswer by remember { mutableStateOf(initial?.correctAnswer ?: "") }
    var explanation by remember { mutableStateOf(initial?.explanation ?: "") }
    var symbolHint by remember { mutableStateOf(initial?.symbolHint ?: "") }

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
                SimpleDropdownField("Kategori", category, QUIZ_CATEGORIES.drop(1)) { category = it }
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
                    label = { Text("Pembahasan Singkat") },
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
                            explanation = explanation.trim(),
                            symbolHint = symbolHint.trim()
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
}
