package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AppRole
import com.example.data.model.GalleryPhoto
import com.example.ui.components.BaristamaScrollableTabs
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.PhotoCropResizeDialog
import com.example.ui.components.PillTabItem
import com.example.ui.components.SectionHeader
import com.example.ui.components.decodePhotoModel
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.DateUtils

private val GALLERY_CATEGORIES = listOf(
    "Semua",
    "Latihan rutin",
    "Perkemahan",
    "Perlombaan",
    "Kegiatan sosial",
    "Pelantikan",
    "Prestasi",
    "Kegiatan basis"
)

private val PRESET_ART_OPTIONS = listOf(
    "activity" to "Kegiatan & Pioneering",
    "hero" to "Perkemahan Persami",
    "trophy" to "Piala & Prestasi",
    "learning" to "Pusat Belajar Pramuka"
)

@Composable
fun GalleryScreen(viewModel: BaristamaViewModel) {
    val appConfig = LocalBaristamaConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val galleryState by viewModel.galleryState.collectAsStateWithLifecycle()
    val photos = (galleryState as? UiState.Success)?.data.orEmpty()
        .sortedByDescending { DateUtils.toSortableKey(it.date) }

    var selectedCategory by remember { mutableStateOf("Semua") }
    var selectedPhoto by remember { mutableStateOf<GalleryPhoto?>(null) }
    var editingPhoto by remember { mutableStateOf<GalleryPhoto?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var pendingDeletePhoto by remember { mutableStateOf<GalleryPhoto?>(null) }

    val canEdit = activeRole != AppRole.ANGGOTA && !viewModel.isMemberPinSession
    val filteredPhotos = remember(photos, selectedCategory) {
        if (selectedCategory == "Semua") photos else photos.filter { it.category == selectedCategory }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (canEdit) {
                FloatingActionButton(
                    onClick = {
                        editingPhoto = null
                        showFormDialog = true
                    },
                    containerColor = primaryColor,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_gallery_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tambah Foto Galeri")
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
                        title = "Galeri Dokumentasi ${appConfig.appName}",
                        subtitle = "Album foto kegiatan Gudep ${appConfig.gudepNumber} ${appConfig.schoolName}"
                    )
                }
            }

            item {
                FadeInBlock(delayMillis = 30) {
                    BaristamaScrollableTabs(
                        tabs = GALLERY_CATEGORIES.map { PillTabItem(it) },
                        selectedIndex = GALLERY_CATEGORIES.indexOf(selectedCategory).coerceAtLeast(0),
                        onSelect = { selectedCategory = GALLERY_CATEGORIES[it] }
                    )
                }
            }

            if (filteredPhotos.isEmpty()) {
                item {
                    FadeInBlock(delayMillis = 60) {
                        EmptyStatePanel(
                            icon = Icons.Rounded.PhotoLibrary,
                            title = "Belum ada dokumentasi foto",
                            subtitle = if (canEdit) "Unggah foto kegiatan latihan, perkemahan, lomba, atau pelantikan." else "Foto dokumentasi kegiatan akan tampil di sini."
                        )
                    }
                }
            } else {
                val rows = filteredPhotos.chunked(2)
                items(rows) { pair ->
                    FadeInBlock {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { photo ->
                                GalleryPhotoCard(
                                    photo = photo,
                                    canEdit = canEdit,
                                    onClick = { selectedPhoto = photo },
                                    onEdit = {
                                        editingPhoto = photo
                                        showFormDialog = true
                                    },
                                    onDelete = { pendingDeletePhoto = photo },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    selectedPhoto?.let { photo ->
        AlertDialog(
            onDismissRequest = { selectedPhoto = null },
            title = { Text(photo.title) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GalleryPhotoImage(
                        photo = photo,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(color = ScoutGoldContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = photo.category,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ScoutOnGoldContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = DateUtils.formatDdMmYyyy(photo.date),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (photo.description.isNotBlank()) {
                        Text(photo.description, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { selectedPhoto = null }) { Text("Tutup") }
            }
        )
    }

    if (showFormDialog) {
        GalleryFormDialog(
            initial = editingPhoto,
            onDismiss = { showFormDialog = false },
            onSave = { photo ->
                viewModel.saveGalleryPhoto(photo)
                showFormDialog = false
            }
        )
    }

    pendingDeletePhoto?.let { photo ->
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Foto dokumentasi \"${photo.title}\" akan dihapus dari galeri.",
            onDismiss = { pendingDeletePhoto = null },
            onConfirm = {
                viewModel.deleteGalleryPhoto(photo.id)
                pendingDeletePhoto = null
            }
        )
    }
}

@Composable
private fun GalleryPhotoCard(
    photo: GalleryPhoto,
    canEdit: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GalleryPhotoImage(
                photo = photo,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Surface(color = ScoutGoldContainer, shape = RoundedCornerShape(6.dp)) {
                Text(
                    text = photo.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = ScoutOnGoldContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Text(
                text = photo.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = DateUtils.formatDdMmYyyy(photo.date),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (canEdit) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Foto")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus Foto", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryPhotoImage(photo: GalleryPhoto, modifier: Modifier = Modifier) {
    val appConfig = LocalBaristamaConfig.current
    val customFallbackModel = remember(appConfig.customGalleryFallbackUri) {
        decodePhotoModel(appConfig.customGalleryFallbackUri)
    }
    val itemModel = remember(photo.photoUri) { decodePhotoModel(photo.photoUri) }
    when {
        itemModel != null -> {
            AsyncImage(
                model = itemModel,
                contentDescription = photo.title,
                modifier = modifier,
                contentScale = ContentScale.Crop
            )
        }
        customFallbackModel != null -> {
            AsyncImage(
                model = customFallbackModel,
                contentDescription = photo.title,
                modifier = modifier,
                contentScale = ContentScale.Crop
            )
        }
        else -> {
            val drawableRes = when (photo.presetKey) {
                "hero" -> R.drawable.img_scout_hero
                "trophy" -> R.drawable.img_scout_trophy
                "learning" -> R.drawable.img_scout_learning
                else -> R.drawable.img_scout_activity
            }
            Image(
                painter = painterResource(id = drawableRes),
                contentDescription = photo.title,
                modifier = modifier,
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun GalleryFormDialog(
    initial: GalleryPhoto?,
    onDismiss: () -> Unit,
    onSave: (GalleryPhoto) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var date by remember {
        mutableStateOf(
            initial?.date?.takeIf { it.isNotBlank() }?.let { DateUtils.formatDdMmYyyy(it) } ?: DateUtils.todayDdMmYyyy()
        )
    }
    var category by remember { mutableStateOf(initial?.category ?: "Latihan rutin") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var photoUri by remember { mutableStateOf(initial?.photoUri ?: "") }
    var presetKey by remember { mutableStateOf(initial?.presetKey ?: "activity") }
    var pendingCropModel by remember { mutableStateOf<Any?>(null) }
    var confirmRemovePhoto by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { pendingCropModel = it }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Dokumentasi Foto" else "Edit Dokumentasi Foto") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val previewModel = remember(photoUri) { decodePhotoModel(photoUri) }
                if (previewModel != null) {
                    AsyncImage(
                        model = previewModel,
                        contentDescription = "Pratinjau foto galeri",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (photoUri.isBlank()) "Pilih Foto" else "Ganti Foto")
                    }
                    if (photoUri.isNotBlank()) {
                        OutlinedButton(
                            onClick = { pendingCropModel = decodePhotoModel(photoUri) ?: photoUri }
                        ) {
                            Icon(Icons.Rounded.Crop, contentDescription = "Resize Foto", modifier = Modifier.size(16.dp))
                        }
                        OutlinedButton(
                            onClick = { confirmRemovePhoto = true }
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Hapus Foto", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul Kegiatan / Foto") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                SimpleDropdownField(
                    label = "Kategori",
                    value = category,
                    options = GALLERY_CATEGORIES.drop(1),
                    onSelected = { category = it }
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Tanggal (DD-MM-YYYY)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                SimpleDropdownField(
                    label = "Ilustrasi Bawaan (jika tanpa foto galeri)",
                    value = PRESET_ART_OPTIONS.firstOrNull { it.first == presetKey }?.second ?: "Kegiatan & Pioneering",
                    options = PRESET_ART_OPTIONS.map { it.second },
                    onSelected = { label ->
                        presetKey = PRESET_ART_OPTIONS.firstOrNull { it.second == label }?.first ?: "activity"
                    }
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Deskripsi Dokumentasi") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        (initial ?: GalleryPhoto()).copy(
                            title = title.trim(),
                            date = DateUtils.formatDdMmYyyy(date),
                            category = category,
                            description = description.trim(),
                            photoUri = photoUri,
                            presetKey = presetKey
                        )
                    )
                },
                enabled = title.trim().length >= 2 && date.trim().length >= 4
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    pendingCropModel?.let { srcModel ->
        PhotoCropResizeDialog(
            sourceModel = srcModel,
            title = "Edit Foto Dokumentasi Galeri",
            maxBase64Chars = 300_000,
            aspectRatio = 16f / 9f,
            onDismiss = { pendingCropModel = null },
            onApply = { encoded ->
                photoUri = encoded
                pendingCropModel = null
            }
        )
    }

    if (confirmRemovePhoto) {
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Foto dokumentasi yang dipilih akan dihapus dari formulir galeri ini.",
            onDismiss = { confirmRemovePhoto = false },
            onConfirm = {
                photoUri = ""
                confirmRemovePhoto = false
            }
        )
    }
}

