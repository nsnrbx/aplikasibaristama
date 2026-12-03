package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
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
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.example.data.model.LearningMaterial
import com.example.ui.components.BaristamaScrollableTabs
import com.example.ui.components.BaristamaSegmentedTabs
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PillTabItem
import com.example.ui.components.ScoutSymbolIllustration
import com.example.ui.components.SectionHeader
import com.example.ui.components.decodePhotoModel
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.theme.StatusHadir
import com.example.ui.theme.StatusHadirContainer
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private val learningCategories = listOf(
    "Semua",
    "A. Pengetahuan Kepramukaan",
    "B. Keterampilan Kepramukaan",
    "C. Pengetahuan Umum",
    "D. Kesehatan dan Keselamatan",
    "E. Pendidikan Karakter"
)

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

    var statusTab by remember { mutableIntStateOf(0) } // 0 = Semua, 1 = Selesai, 2 = Belum
    var selectedCategory by remember { mutableStateOf("Semua") }
    var viewingMaterial by remember { mutableStateOf<LearningMaterial?>(null) }
    var pdfReaderMaterial by remember { mutableStateOf<LearningMaterial?>(null) }
    var editingMaterial by remember { mutableStateOf<LearningMaterial?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }

    val canEdit = activeRole != AppRole.ANGGOTA && !viewModel.isMemberPinSession
    val completedCount = materials.count { it.completed }
    val pendingCount = (materials.size - completedCount).coerceAtLeast(0)

    val filtered = remember(materials, selectedCategory, statusTab) {
        materials.filter { mat ->
            val matchCat = selectedCategory == "Semua" || mat.category == selectedCategory
            val matchStatus = when (statusTab) {
                1 -> mat.completed
                2 -> !mat.completed
                else -> true
            }
            matchCat && matchStatus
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            BaristamaSegmentedTabs(
                tabs = listOf(
                    PillTabItem("Semua (${materials.size})"),
                    PillTabItem("Selesai ($completedCount)"),
                    PillTabItem("Belum ($pendingCount)")
                ),
                selectedIndex = statusTab,
                onSelect = { statusTab = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                                subtitle = "$completedCount dari ${materials.size} materi selesai dipelajari • Dokumen PDF dibaca langsung di aplikasi"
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

                item {
                    BaristamaScrollableTabs(
                        tabs = learningCategories.map { PillTabItem(it) },
                        selectedIndex = learningCategories.indexOf(selectedCategory).coerceAtLeast(0),
                        onSelect = { selectedCategory = learningCategories[it] }
                    )
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            title = "Belum ada materi di tab ini",
                            subtitle = if (canEdit) "Admin atau Pembina dapat mengunggah materi PDF atau teks melalui tombol +." else "Pilih kategori atau tab lain untuk membaca materi kepramukaan."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { mat ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (mat.hasPdf && mat.content.startsWith("Materi PDF:", ignoreCase = true)) {
                                        pdfReaderMaterial = mat
                                    } else {
                                        viewingMaterial = mat
                                    }
                                },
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
                                            text = mat.category,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ScoutOnGoldContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (mat.hasPdf) {
                                            Surface(color = primaryColor.copy(alpha = 0.12f), shape = RoundedCornerShape(6.dp)) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(12.dp), tint = primaryColor)
                                                    Text(
                                                        text = if (mat.pdfPageCount > 0) "PDF ${mat.pdfPageCount} hlm" else "PDF",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = primaryColor,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                        Surface(
                                            color = if (mat.completed) StatusHadirContainer else MaterialTheme.colorScheme.surfaceContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = if (mat.completed) "Selesai" else "Belum Selesai",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (mat.completed) StatusHadir else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = { viewModel.toggleMaterialCompleted(mat) }) {
                                        Icon(
                                            if (mat.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (mat.completed) StatusHadir else primaryColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (mat.completed) "Selesai" else "Tandai Selesai")
                                    }
                                    if (canEdit) {
                                        Row {
                                            IconButton(onClick = {
                                                editingMaterial = mat
                                                showFormDialog = true
                                            }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Edit Materi")
                                            }
                                            IconButton(onClick = { viewModel.deleteLearningMaterial(mat.id) }) {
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
                Button(
                    onClick = {
                        viewModel.toggleMaterialCompleted(mat)
                        viewingMaterial = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                ) {
                    Text(if (mat.completed) "Buka Kembali" else "Tandai Selesai")
                }
            },
            dismissButton = {
                Row {
                    if (appConfig.studentAllowQuiz || canEdit) {
                        TextButton(onClick = {
                            viewingMaterial = null
                            onOpenQuiz()
                        }) { Text("Latihan Kuis") }
                    }
                    TextButton(onClick = { viewingMaterial = null }) { Text("Tutup") }
                }
            }
        )
    }

    pdfReaderMaterial?.let { mat ->
        SecurePdfViewerDialog(
            material = mat,
            viewModel = viewModel,
            onMarkDone = {
                viewModel.toggleMaterialCompleted(mat)
                pdfReaderMaterial = null
            },
            onDismiss = { pdfReaderMaterial = null }
        )
    }

    if (showFormDialog) {
        val scope = rememberCoroutineScope()
        var title by remember { mutableStateOf(editingMaterial?.title ?: "") }
        var category by remember { mutableStateOf(editingMaterial?.category ?: learningCategories[1]) }
        var description by remember { mutableStateOf(editingMaterial?.description ?: "") }
        var objectives by remember { mutableStateOf(editingMaterial?.objectives ?: "") }
        var content by remember { mutableStateOf(editingMaterial?.content ?: "") }
        var videoUrl by remember { mutableStateOf(editingMaterial?.videoUrl ?: "") }
        var pdfFileName by remember { mutableStateOf(editingMaterial?.pdfFileName ?: "") }
        var pdfPageCount by remember { mutableLongStateOf(editingMaterial?.pdfPageCount ?: 0L) }
        var selectedPdfBytes by remember { mutableStateOf<ByteArray?>(null) }
        var isReadingPdf by remember { mutableStateOf(false) }

        val pdfPickerLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            uri?.let { pickedUri ->
                isReadingPdf = true
                scope.launch {
                    val parsed = withContext(Dispatchers.IO) {
                        runCatching {
                            val displayName = resolveDocumentName(context, pickedUri).ifBlank { "Materi_Pramuka.pdf" }
                            val bytes = context.contentResolver.openInputStream(pickedUri)?.use { it.readBytes() }
                                ?: error("Gagal membaca berkas PDF")
                            require(bytes.size <= 8 * 1024 * 1024) { "Ukuran PDF maksimal 8 MB." }
                            val tempFile = File(context.cacheDir, "inspect_${System.currentTimeMillis()}.pdf")
                            val pages = try {
                                tempFile.writeBytes(bytes)
                                ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                                    PdfRenderer(pfd).use { renderer -> renderer.pageCount.toLong() }
                                }
                            } finally {
                                tempFile.delete()
                            }
                            Triple(displayName, pages, bytes)
                        }
                    }
                    isReadingPdf = false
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
                }
            }
        }

        AlertDialog(
            onDismissRequest = { showFormDialog = false },
            title = { Text(if (editingMaterial == null) "Tambah Bahan Ajar & PDF" else "Edit Bahan Ajar") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul Materi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    SimpleDropdownField("Kategori", category, learningCategories.drop(1)) { category = it }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Lampiran Materi PDF (View-Only untuk Siswa)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Siswa hanya bisa membaca PDF langsung di Baristama dan tidak dapat mengunduhnya.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalButton(
                                    onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                                    enabled = !isReadingPdf,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("pick_learning_pdf_button")
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (pdfFileName.isBlank()) "Pilih File PDF" else "Ganti PDF")
                                }
                                if (pdfFileName.isNotBlank()) {
                                    TextButton(onClick = {
                                        pdfFileName = ""
                                        pdfPageCount = 0L
                                        selectedPdfBytes = null
                                    }) {
                                        Text("Hapus")
                                    }
                                }
                            }
                            if (pdfFileName.isNotBlank()) {
                                Text(
                                    text = "Terlampir: $pdfFileName ($pdfPageCount halaman)",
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
                        viewModel.saveLearningMaterialWithPdf(base, selectedPdfBytes) {
                            showFormDialog = false
                        }
                    },
                    enabled = !isReadingPdf && title.trim().length >= 2 && (content.trim().length >= 2 || hasPdfAttached),
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFormDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun SecurePdfViewerDialog(
    material: LearningMaterial,
    viewModel: BaristamaViewModel,
    onMarkDone: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val primaryColor = MaterialTheme.colorScheme.primary

    var isLoading by remember(material.id) { mutableStateOf(true) }
    var errorMsg by remember(material.id) { mutableStateOf<String?>(null) }
    var pageCount by remember(material.id) { mutableIntStateOf(0) }
    var currentPage by remember(material.id) { mutableIntStateOf(0) }
    var zoom by remember(material.id) { mutableFloatStateOf(1f) }
    var renderedBitmap by remember(material.id) { mutableStateOf<Bitmap?>(null) }

    val tempPdfFile = remember(material.id) {
        File(context.cacheDir, "baristama_reader_${material.id.ifBlank { "doc" }}.pdf")
    }
    var pfdState by remember(material.id) { mutableStateOf<ParcelFileDescriptor?>(null) }
    var rendererState by remember(material.id) { mutableStateOf<PdfRenderer?>(null) }

    DisposableEffect(material.id) {
        onDispose {
            runCatching { rendererState?.close() }
            runCatching { pfdState?.close() }
            runCatching { tempPdfFile.delete() }
            renderedBitmap?.recycle()
        }
    }

    LaunchedEffect(material.id) {
        isLoading = true
        errorMsg = null
        val bytesResult = viewModel.loadMaterialPdfBytes(material)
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

    LaunchedEffect(rendererState, currentPage, zoom) {
        val renderer = rendererState ?: return@LaunchedEffect
        if (currentPage !in 0 until renderer.pageCount) return@LaunchedEffect
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                renderer.openPage(currentPage).use { page ->
                    val targetW = (page.width * 1.8f * zoom).roundToInt().coerceIn(480, 2200)
                    val targetH = (page.height * (targetW.toFloat() / page.width.toFloat())).roundToInt().coerceIn(480, 3200)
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
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top reader bar — strictly view-only, NO download/share/export actions
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 2.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = primaryColor)
                                Column {
                                    Text(material.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text(material.pdfFileName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Rounded.Close, contentDescription = "Tutup Pembaca PDF")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            color = primaryColor.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(13.dp), tint = primaryColor)
                                Text(
                                    text = "Mode Baca Dalam Aplikasi • Dokumen Tidak Dapat Diunduh",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = primaryColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoading -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = primaryColor)
                                Text("Memuat dokumen PDF...", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        errorMsg != null -> {
                            Text(
                                text = errorMsg.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(24.dp)
                            )
                        }

                        renderedBitmap != null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = renderedBitmap!!.asImageBitmap(),
                                    contentDescription = "Halaman ${currentPage + 1} dari $pageCount",
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                )
                            }
                        }
                    }
                }

                // Bottom navigation & zoom bar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (currentPage > 0) currentPage-- },
                                enabled = currentPage > 0
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Halaman Sebelumnya")
                            }
                            Text(
                                text = if (pageCount > 0) "${currentPage + 1} / $pageCount" else "- / -",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { if (currentPage < pageCount - 1) currentPage++ },
                                enabled = currentPage < pageCount - 1
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Halaman Berikutnya")
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { zoom = (zoom - 0.25f).coerceAtLeast(1f) }) {
                                Icon(Icons.Rounded.ZoomOut, contentDescription = "Perkecil")
                            }
                            Text("${(zoom * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                            IconButton(onClick = { zoom = (zoom + 0.25f).coerceAtMost(2.5f) }) {
                                Icon(Icons.Rounded.ZoomIn, contentDescription = "Perbesar")
                            }
                        }

                        Button(
                            onClick = onMarkDone,
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                        ) {
                            Text(if (material.completed) "Selesai ✓" else "Tandai Selesai")
                        }
                    }
                }
            }
        }
    }
}

private fun resolveDocumentName(context: android.content.Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx).orEmpty() else ""
            } else ""
        }.orEmpty()
    }.getOrDefault("")
}
