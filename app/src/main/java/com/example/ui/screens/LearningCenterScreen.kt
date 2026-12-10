package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AppRole
import com.example.data.model.BaristamaAppConfig
import com.example.data.model.LearningMaterial
import com.example.ui.components.CategoryTabsEditorDialog
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EditableCategoryTabSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.ScoutSymbolIllustration
import com.example.ui.components.SectionHeader
import com.example.ui.components.decodePhotoModel
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt

@Composable
fun LearningCenterScreen(
    viewModel: BaristamaViewModel,
    onOpenQuiz: () -> Unit
) {
    val context = LocalContext.current
    val appConfig = LocalBaristamaConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val materialsState by viewModel.materialsState.collectAsStateWithLifecycle()
    val materials = (materialsState as? UiState.Success)?.data.orEmpty()

    val learningCategories = appConfig.resolvedLearningCategories
    var selectedCategory by remember { mutableStateOf("") }
    var viewingMaterial by remember { mutableStateOf<LearningMaterial?>(null) }
    var pdfReaderMaterial by remember { mutableStateOf<LearningMaterial?>(null) }
    var editingMaterial by remember { mutableStateOf<LearningMaterial?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var showEditTabsDialog by remember { mutableStateOf(false) }
    var pendingDeleteMaterial by remember { mutableStateOf<LearningMaterial?>(null) }

    val canEdit = activeRole != AppRole.ANGGOTA && !viewModel.isMemberPinSession
    val canEditTabs = activeRole == AppRole.ADMIN && !viewModel.isMemberPinSession

    LaunchedEffect(learningCategories) {
        if (selectedCategory.isNotBlank() && selectedCategory !in learningCategories) {
            selectedCategory = ""
        }
    }

    val countsByCategory = remember(materials, learningCategories) {
        val map = learningCategories.associateWith { 0 }.toMutableMap()
        materials.forEach { m ->
            map[m.category] = (map[m.category] ?: 0) + 1
        }
        map
    }

    val filtered = remember(materials, selectedCategory) {
        if (selectedCategory.isBlank()) {
            emptyList()
        } else {
            materials.filter { it.category.equals(selectedCategory, ignoreCase = true) }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (canEdit) {
                FloatingActionButton(
                    onClick = {
                        editingMaterial = null
                        showFormDialog = true
                    },
                    containerColor = primaryColor,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_learning_material_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tambah Bahan Ajar")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FadeInBlock {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val learningHeaderModel = remember(appConfig.customLearningImageUri) {
                            decodePhotoModel(appConfig.customLearningImageUri)
                        }
                        if (learningHeaderModel != null) {
                            AsyncImage(
                                model = learningHeaderModel,
                                contentDescription = "Pusat Belajar ${appConfig.appName}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_scout_learning),
                                contentDescription = "Pusat Belajar ${appConfig.appName}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                        SectionHeader(
                            title = "Pusat Belajar ${appConfig.appName}",
                            subtitle = "${materials.size} bahan ajar tersedia • Dokumen PDF dibaca aman di aplikasi"
                        )
                        if (appConfig.studentAllowQuiz || canEdit) {
                            FilledTonalButton(onClick = onOpenQuiz, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Rounded.Quiz, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Buka Kuis & Latihan Soal Kepramukaan")
                            }
                        }
                    }
                    }
                }
            }

            item {
                FadeInBlock(delayMillis = 30) {
                    EditableCategoryTabSection(
                        title = "Kategori Bahan Ajar",
                        categories = learningCategories,
                        selectedCategory = selectedCategory,
                        canEditTabs = canEditTabs,
                        allLabel = null,
                        wrapTabs = true,
                        onSelectCategory = { selectedCategory = it },
                        onEditTabsClick = { showEditTabsDialog = true },
                        countsByCategory = countsByCategory
                    )
                }
            }

            if (selectedCategory.isBlank()) {
                item {
                    FadeInBlock(delayMillis = 60) {
                        EmptyStatePanel(
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            title = "Pilih Kategori Bahan Ajar",
                            subtitle = "Silakan ketuk salah satu kategori tab di atas untuk menampilkan bahan ajar yang tersedia."
                        )
                    }
                }
            } else if (filtered.isEmpty()) {
                item {
                    FadeInBlock(delayMillis = 60) {
                        EmptyStatePanel(
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            title = "Belum ada materi di tab ini",
                            subtitle = if (canEdit) {
                                "Admin atau Pembina dapat mengunggah materi PDF atau teks melalui tombol +."
                            } else {
                                "Pilih kategori lain untuk membaca materi kepramukaan."
                            }
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { mat ->
                    FadeInBlock {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(spring())
                            .clickable {
                                if (mat.hasPdf && mat.content.startsWith("Materi PDF:", ignoreCase = true)) {
                                    pdfReaderMaterial = mat
                                } else {
                                    viewingMaterial = mat
                                }
                            },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(color = ScoutGoldContainer, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = mat.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ScoutOnGoldContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (mat.hasPdf) {
                                    Surface(color = primaryColor.copy(alpha = 0.12f), shape = RoundedCornerShape(8.dp)) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(13.dp), tint = primaryColor)
                                            Text(
                                                text = if (mat.pdfPageCount > 0) "PDF ${mat.pdfPageCount} hlm" else "PDF",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = primaryColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                            Text(mat.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(mat.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (mat.hasPdf) {
                                FilledTonalButton(
                                    onClick = { pdfReaderMaterial = mat },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Baca Materi PDF di Aplikasi (${mat.pdfFileName})")
                                }
                            }
                            if (canEdit) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = {
                                        editingMaterial = mat
                                        showFormDialog = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Materi")
                                    }
                                    IconButton(onClick = { pendingDeleteMaterial = mat }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus Materi", tint = MaterialTheme.colorScheme.error)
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

    viewingMaterial?.let { mat ->
        AlertDialog(
            onDismissRequest = { viewingMaterial = null },
            title = { Text(mat.title) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(mat.category, style = MaterialTheme.typography.labelMedium, color = primaryColor)
                    if (mat.hasPdf) {
                        FilledTonalButton(
                            onClick = {
                                viewingMaterial = null
                                pdfReaderMaterial = mat
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Baca PDF (${mat.pdfFileName})")
                        }
                    }
                    if (mat.title.contains("Semaphore", ignoreCase = true)) {
                        ScoutSymbolIllustration("SEMAPHORE_A")
                    } else if (mat.title.contains("Morse", ignoreCase = true)) {
                        ScoutSymbolIllustration("MORSE:... --- ...")
                    }
                    Text("Tujuan Pembelajaran:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(mat.objectives, style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    Text("Ringkasan / Catatan:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(mat.content, style = MaterialTheme.typography.bodyMedium)
                    if (mat.videoUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(mat.videoUrl))
                                context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.PlayCircle, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Buka Video Pembelajaran")
                        }
                    }
                }
            },
            confirmButton = {
                if (appConfig.studentAllowQuiz || canEdit) {
                    Button(
                        onClick = {
                            viewingMaterial = null
                            onOpenQuiz()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                    ) {
                        Text("Latihan Kuis")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewingMaterial = null }) { Text("Tutup") }
            }
        )
    }

    pdfReaderMaterial?.let { mat ->
        SecurePdfViewerDialog(
            material = mat,
            viewModel = viewModel,
            onDismiss = { pdfReaderMaterial = null }
        )
    }

    if (showFormDialog) {
        val scope = rememberCoroutineScope()
        var title by remember { mutableStateOf(editingMaterial?.title ?: "") }
        var category by remember {
            mutableStateOf(
                editingMaterial?.category?.takeIf { it in learningCategories }
                    ?: learningCategories.firstOrNull()
                    ?: BaristamaAppConfig.DEFAULT_LEARNING_CATEGORIES.first()
            )
        }
        var description by remember { mutableStateOf(editingMaterial?.description ?: "") }
        var objectives by remember { mutableStateOf(editingMaterial?.objectives ?: "") }
        var content by remember { mutableStateOf(editingMaterial?.content ?: "") }
        var videoUrl by remember { mutableStateOf(editingMaterial?.videoUrl ?: "") }
        var pdfFileName by remember { mutableStateOf(editingMaterial?.pdfFileName ?: "") }
        var pdfPageCount by remember { mutableLongStateOf(editingMaterial?.pdfPageCount ?: 0L) }
        var selectedPdfBytes by remember { mutableStateOf<ByteArray?>(null) }
        var isReadingPdf by remember { mutableStateOf(false) }
        var isUploadingPdf by remember { mutableStateOf(false) }
        var confirmRemovePdf by remember { mutableStateOf(false) }

        val pdfPickerLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            uri?.let { pickedUri ->
                isReadingPdf = true
                scope.launch {
                    try {
                        val parsed = withContext(Dispatchers.IO) {
                            try {
                                val displayName = resolveDocumentName(context, pickedUri).ifBlank { "Materi_Pramuka.pdf" }
                                val bytes = context.contentResolver.openInputStream(pickedUri)?.use { input ->
                                    val buffer = ByteArray(32 * 1024)
                                    val out = ByteArrayOutputStream()
                                    var total = 0
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read <= 0) break
                                        total += read
                                        require(total <= 8 * 1024 * 1024) { "Ukuran PDF maksimal 8 MB." }
                                        out.write(buffer, 0, read)
                                    }
                                    out.toByteArray()
                                } ?: error("Gagal membaca berkas PDF")
                                require(bytes.isNotEmpty()) { "Berkas PDF kosong." }
                                val hasPdfSignature = bytes.size >= 4 &&
                                    bytes[0] == '%'.code.toByte() &&
                                    bytes[1] == 'P'.code.toByte() &&
                                    bytes[2] == 'D'.code.toByte() &&
                                    bytes[3] == 'F'.code.toByte()
                                require(hasPdfSignature) { "Berkas yang dipilih bukan dokumen PDF yang valid." }

                                val tempFile = File(context.cacheDir, "inspect_${System.currentTimeMillis()}.pdf")
                                val pages = withTimeoutOrNull(6_000L) {
                                    runCatching {
                                        tempFile.writeBytes(bytes)
                                        ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                                            PdfRenderer(pfd).use { renderer -> renderer.pageCount.toLong() }
                                        }
                                    }.getOrNull()
                                } ?: 0L
                                runCatching { tempFile.delete() }
                                Result.success(Triple(displayName, pages, bytes))
                            } catch (t: Throwable) {
                                Result.failure(Exception(t.localizedMessage ?: "Berkas PDF tidak dapat diproses."))
                            }
                        }
                        parsed.onSuccess { (name, pages, bytes) ->
                            pdfFileName = name
                            pdfPageCount = pages
                            selectedPdfBytes = bytes
                            if (title.isBlank()) {
                                title = name.removeSuffix(".pdf").removeSuffix(".PDF").replace('_', ' ')
                            }
                        }.onFailure { err ->
                            viewModel.showMessage(err.localizedMessage ?: "Berkas bukan PDF yang valid.")
                        }
                    } finally {
                        isReadingPdf = false
                    }
                }
            }
        }

        AlertDialog(
            onDismissRequest = { if (!isUploadingPdf && !isReadingPdf) showFormDialog = false },
            title = { Text(if (editingMaterial == null) "Tambah Bahan Ajar & PDF" else "Edit Bahan Ajar") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul Materi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    SimpleDropdownField("Kategori", category, learningCategories) { category = it }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Lampiran Materi PDF (Dokumen Bahan Ajar)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Unggah berkas PDF materi ajar agar dapat dibaca siswa langsung di dalam aplikasi Baristama.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalButton(
                                    onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                                    enabled = !isReadingPdf && !isUploadingPdf,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("pick_learning_pdf_button")
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (pdfFileName.isBlank()) "Pilih File PDF" else "Ganti PDF")
                                }
                                if (pdfFileName.isNotBlank() && !isUploadingPdf) {
                                    TextButton(onClick = { confirmRemovePdf = true }) {
                                        Text("Hapus")
                                    }
                                }
                            }
                            if (isReadingPdf) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    text = "Memproses berkas PDF...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = primaryColor
                                )
                            }
                            if (pdfFileName.isNotBlank()) {
                                val pageInfo = if (pdfPageCount > 0) " ($pdfPageCount halaman)" else ""
                                Text(
                                    text = "Terlampir: $pdfFileName$pageInfo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = primaryColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Deskripsi Singkat") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = objectives, onValueChange = { objectives = it }, label = { Text("Tujuan Pembelajaran") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text(if (pdfFileName.isNotBlank()) "Catatan Tambahan (Opsional)" else "Materi Teks") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = videoUrl, onValueChange = { videoUrl = it }, label = { Text("Tautan Video (Opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val hasPdfAttached = selectedPdfBytes != null || (editingMaterial?.hasPdf == true && pdfFileName.isNotBlank())
                Button(
                    onClick = {
                        val base = (editingMaterial ?: LearningMaterial()).copy(
                            title = title.trim(),
                            category = category,
                            description = description.ifBlank { title.trim() },
                            objectives = objectives.ifBlank { "Memahami materi ${title.trim()}" },
                            content = content.trim().ifBlank { if (pdfFileName.isNotBlank()) "Materi PDF: $pdfFileName" else "" },
                            videoUrl = videoUrl.trim(),
                            pdfFileName = pdfFileName,
                            pdfPageCount = pdfPageCount,
                            pdfData = if (pdfFileName.isBlank()) "" else editingMaterial?.pdfData.orEmpty(),
                            pdfChunkCount = if (pdfFileName.isBlank()) 0L else editingMaterial?.pdfChunkCount ?: 0L,
                            createdBy = viewModel.activePortalName.value
                        )
                        isUploadingPdf = true
                        viewModel.saveLearningMaterialWithPdf(base, selectedPdfBytes) { ok ->
                            isUploadingPdf = false
                            if (ok) {
                                if (selectedCategory.isBlank()) {
                                    selectedCategory = base.category
                                }
                                showFormDialog = false
                            }
                        }
                    },
                    enabled = !isReadingPdf && !isUploadingPdf && title.trim().length >= 2 && (content.trim().length >= 2 || hasPdfAttached),
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                ) {
                    if (isUploadingPdf) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Menyimpan...")
                    } else {
                        Text("Simpan")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        isUploadingPdf = false
                        showFormDialog = false
                    }
                ) { Text("Batal") }
            }
        )

        if (confirmRemovePdf) {
            DeleteConfirmDialog(
                message = "Hapus lampiran PDF \"$pdfFileName\" dari materi ini?",
                onDismiss = { confirmRemovePdf = false },
                onConfirm = {
                    pdfFileName = ""
                    pdfPageCount = 0L
                    selectedPdfBytes = null
                    confirmRemovePdf = false
                }
            )
        }
    }

    pendingDeleteMaterial?.let { target ->
        DeleteConfirmDialog(
            message = "Hapus materi \"${target.title}\" secara permanen?",
            onDismiss = { pendingDeleteMaterial = null },
            onConfirm = {
                viewModel.deleteLearningMaterial(target.id)
                pendingDeleteMaterial = null
            }
        )
    }

    if (showEditTabsDialog && canEditTabs) {
        CategoryTabsEditorDialog(
            title = "Sunting Tab Pusat Belajar",
            subtitle = "Ubah nama, tambah, atau hapus kategori tab bahan ajar. Materi lama otomatis mengikuti perubahan nama tab.",
            currentCategories = learningCategories,
            defaultCategories = BaristamaAppConfig.DEFAULT_LEARNING_CATEGORIES,
            onDismiss = { showEditTabsDialog = false },
            onSave = { newCats, renames ->
                renames[selectedCategory]?.let { selectedCategory = it }
                viewModel.updateCategoryTabs("LEARNING", newCats, renames)
                showEditTabsDialog = false
            }
        )
    }
}

@Composable
private fun SecurePdfViewerDialog(
    material: LearningMaterial,
    viewModel: BaristamaViewModel,
    onDismiss: () -> Unit
) {
    PdfReaderModalDialog(
        title = material.title,
        fileName = material.pdfFileName,
        cacheKey = "learning_${material.id}",
        onLoadBytes = { viewModel.loadMaterialPdfBytes(material) },
        onDismiss = onDismiss
    )
}

@Composable
internal fun PdfReaderModalDialog(
    title: String,
    fileName: String,
    cacheKey: String,
    onLoadBytes: suspend () -> Result<ByteArray>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val primaryColor = MaterialTheme.colorScheme.primary

    var isLoading by remember(cacheKey) { mutableStateOf(true) }
    var errorMsg by remember(cacheKey) { mutableStateOf<String?>(null) }
    var pageCount by remember(cacheKey) { mutableIntStateOf(0) }
    var currentPage by remember(cacheKey) { mutableIntStateOf(0) }
    var zoom by remember(cacheKey) { mutableFloatStateOf(1f) }
    var viewportWidthPx by remember(cacheKey) { mutableIntStateOf(1080) }
    var renderedBitmap by remember(cacheKey) { mutableStateOf<Bitmap?>(null) }

    val safeKey = remember(cacheKey) {
        cacheKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "doc" }
    }
    val tempPdfFile = remember(safeKey) {
        File(context.cacheDir, "baristama_reader_${safeKey}.pdf")
    }
    var pfdState by remember(cacheKey) { mutableStateOf<ParcelFileDescriptor?>(null) }
    var rendererState by remember(cacheKey) { mutableStateOf<PdfRenderer?>(null) }

    // Block screenshots & screen recording on the host Activity window while PDF reader is open
    DisposableEffect(cacheKey) {
        val hostActivity = context.findHostActivity()
        val hostWindow = hostActivity?.window
        val hadSecureBefore = hostWindow != null &&
            (hostWindow.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        hostWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        onDispose {
            if (!hadSecureBefore) {
                hostWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            runCatching { rendererState?.close() }
            runCatching { pfdState?.close() }
            runCatching { tempPdfFile.delete() }
            renderedBitmap?.recycle()
        }
    }

    LaunchedEffect(cacheKey) {
        isLoading = true
        errorMsg = null
        val bytesResult = onLoadBytes()
        bytesResult.onSuccess { pdfBytes ->
            val openResult = withContext(Dispatchers.IO) {
                runCatching {
                    tempPdfFile.writeBytes(pdfBytes)
                    val pfd = ParcelFileDescriptor.open(tempPdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                    val renderer = PdfRenderer(pfd)
                    pfd to renderer
                }
            }
            openResult.onSuccess { (pfd, renderer) ->
                pfdState = pfd
                rendererState = renderer
                pageCount = renderer.pageCount
                currentPage = 0
                isLoading = false
            }.onFailure { err ->
                errorMsg = "Gagal membuka dokumen PDF: ${err.localizedMessage}"
                isLoading = false
            }
        }.onFailure { err ->
            errorMsg = err.localizedMessage ?: "Dokumen PDF tidak tersedia."
            isLoading = false
        }
    }

    LaunchedEffect(rendererState, currentPage, viewportWidthPx) {
        val renderer = rendererState ?: return@LaunchedEffect
        if (currentPage !in 0 until renderer.pageCount) return@LaunchedEffect
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                renderer.openPage(currentPage).use { page ->
                    val renderScale = (viewportWidthPx.toFloat() * 2.0f)
                        .coerceIn(1400f, 2400f)
                    val targetW = renderScale.roundToInt()
                    val targetH = (page.height * (targetW.toFloat() / page.width.toFloat()))
                        .roundToInt()
                        .coerceIn(600, 3400)
                    Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also { canvasBmp ->
                        canvasBmp.eraseColor(AndroidColor.WHITE)
                        page.render(canvasBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }.getOrNull()
        }
        if (bmp != null) {
            renderedBitmap = bmp
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn
        )
    ) {
        val dialogView = LocalView.current
        SideEffect {
            val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
            dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF12151C)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                // Clean, precise top bar (FLAG_SECURE remains enforced silently)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = primaryColor.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PictureAsPdf,
                                    contentDescription = null,
                                    tint = primaryColor,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val pageSubtitle = if (pageCount > 0) {
                                "Halaman ${currentPage + 1} dari $pageCount • $fileName"
                            } else {
                                fileName
                            }
                            Text(
                                text = pageSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (zoom > 1.05f) {
                            FilledTonalButton(
                                onClick = { zoom = 1f },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 36.dp)
                            ) {
                                Text("Reset", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pdf_close_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Tutup Pembaca PDF")
                        }
                    }
                }

                // Precision centered fit-to-viewport reading canvas with pinch & double-tap zoom
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF12151C)),
                    contentAlignment = Alignment.Center
                ) {
                    val viewportW = maxWidth
                    val viewportH = maxHeight
                    val availW = (viewportW - 24.dp).coerceAtLeast(220.dp)
                    val availH = (viewportH - 24.dp).coerceAtLeast(220.dp)
                    val measuredPx = with(density) { availW.toPx() }.roundToInt().coerceAtLeast(540)
                    LaunchedEffect(measuredPx) {
                        viewportWidthPx = measuredPx
                    }

                    when {
                        isLoading -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = Color.White)
                                Text(
                                    text = "Memuat dokumen PDF...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }

                        errorMsg != null -> {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Text(
                                    text = errorMsg.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }

                        renderedBitmap != null -> {
                            val bmp = renderedBitmap!!
                            val pageAspectRatio = (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.4f, 2.5f)
                            val availRatio = availW.value / availH.value
                            val fitW = if (availRatio > pageAspectRatio) availH * pageAspectRatio else availW
                            val fitH = fitW / pageAspectRatio
                            val hScroll = rememberScrollState()
                            val vScroll = rememberScrollState()

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .horizontalScroll(hScroll, enabled = zoom > 1.02f)
                                    .verticalScroll(vScroll, enabled = zoom > 1.02f)
                                    .pointerInput(cacheKey) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false)
                                            do {
                                                val event = awaitPointerEvent()
                                                if (event.changes.count { it.pressed } >= 2) {
                                                    val zoomChange = event.calculateZoom()
                                                    if (zoomChange != 1f) {
                                                        zoom = (zoom * zoomChange).coerceIn(1f, 2.5f)
                                                        event.changes.forEach { it.consume() }
                                                    }
                                                }
                                            } while (event.changes.any { it.pressed })
                                        }
                                    }
                                    .pointerInput(cacheKey, zoom) {
                                        detectTapGestures(
                                            onDoubleTap = {
                                                zoom = if (zoom > 1.1f) 1f else 1.75f
                                            }
                                        )
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = viewportW, minHeight = viewportH)
                                        .padding(12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        color = Color.White,
                                        shape = RoundedCornerShape(8.dp),
                                        shadowElevation = 10.dp,
                                        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.25f)),
                                        modifier = Modifier.size(width = fitW * zoom, height = fitH * zoom)
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Halaman ${currentPage + 1} dari $pageCount",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Side Left / Right floating page navigation controls overlaid cleanly on the PDF viewport
                    if (!isLoading && errorMsg == null && pageCount > 0) {
                        val canPrev = currentPage > 0
                        Surface(
                            onClick = { if (canPrev) currentPage-- },
                            enabled = canPrev,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(
                                alpha = if (canPrev) 0.92f else 0.35f
                            ),
                            contentColor = if (canPrev) {
                                primaryColor
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            },
                            shadowElevation = if (canPrev) 6.dp else 0.dp,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (canPrev) {
                                    primaryColor.copy(alpha = 0.35f)
                                } else {
                                    Color.White.copy(alpha = 0.16f)
                                }
                            ),
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 6.dp)
                                .size(48.dp)
                                .testTag("pdf_prev_page_side_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.NavigateBefore,
                                    contentDescription = "Halaman Sebelumnya",
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        val canNext = currentPage < pageCount - 1
                        Surface(
                            onClick = { if (canNext) currentPage++ },
                            enabled = canNext,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(
                                alpha = if (canNext) 0.92f else 0.35f
                            ),
                            contentColor = if (canNext) {
                                primaryColor
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            },
                            shadowElevation = if (canNext) 6.dp else 0.dp,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (canNext) {
                                    primaryColor.copy(alpha = 0.35f)
                                } else {
                                    Color.White.copy(alpha = 0.16f)
                                }
                            ),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 6.dp)
                                .size(48.dp)
                                .testTag("pdf_next_page_side_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.NavigateNext,
                                    contentDescription = "Halaman Berikutnya",
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }

                // Raised floating page & zoom dock comfortably above the bottom navigation area
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF12151C))
                        .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 26.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(18.dp),
                        tonalElevation = 4.dp,
                        shadowElevation = 8.dp,
                        border = BorderStroke(
                            width = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilledTonalIconButton(
                                    onClick = { if (currentPage > 0) currentPage-- },
                                    enabled = currentPage > 0,
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = primaryColor.copy(alpha = 0.14f),
                                        contentColor = primaryColor
                                    ),
                                    modifier = Modifier
                                        .size(44.dp)
                                        .testTag("pdf_prev_page_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Halaman Sebelumnya")
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = if (pageCount > 0) "${currentPage + 1}/$pageCount" else "-/-",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = { if (currentPage < pageCount - 1) currentPage++ },
                                    enabled = currentPage < pageCount - 1,
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = primaryColor.copy(alpha = 0.14f),
                                        contentColor = primaryColor
                                    ),
                                    modifier = Modifier
                                        .size(44.dp)
                                        .testTag("pdf_next_page_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Halaman Berikutnya")
                                }
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                                ) {
                                    IconButton(
                                        onClick = { zoom = (zoom - 0.25f).coerceAtLeast(1f) },
                                        enabled = zoom > 1f,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .testTag("pdf_zoom_out_button")
                                    ) {
                                        Icon(Icons.Rounded.ZoomOut, contentDescription = "Perkecil", modifier = Modifier.size(19.dp))
                                    }
                                    Text(
                                        text = "${(zoom * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    IconButton(
                                        onClick = { zoom = (zoom + 0.25f).coerceAtMost(2.5f) },
                                        enabled = zoom < 2.5f,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .testTag("pdf_zoom_in_button")
                                    ) {
                                        Icon(Icons.Rounded.ZoomIn, contentDescription = "Perbesar", modifier = Modifier.size(19.dp))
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

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

private fun resolveDocumentName(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx).orEmpty() else ""
            } else ""
        }.orEmpty()
    }.getOrDefault("")
}
