package com.example.ui.screens

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppRole
import com.example.data.model.SkuSkkItem
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

@Composable
fun SkuSkkScreen(viewModel: BaristamaViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val itemsState by viewModel.skuSkkItemsState.collectAsStateWithLifecycle()

    val isManager = !viewModel.isMemberPinSession &&
        (activeRole == AppRole.ADMIN || activeRole == AppRole.PEMBINA)

    val allItems = remember(itemsState) {
        ((itemsState as? UiState.Success)?.data.orEmpty())
            .sortedWith(compareBy<SkuSkkItem> { it.orderNo }.thenBy { it.pointTitle.lowercase() })
    }

    var selectedMainTab by rememberSaveable { mutableStateOf("") } // "" | "SKU" | "SKK"
    var selectedSkuSubTab by rememberSaveable { mutableStateOf("") } // "" | "SKU Ramu" | "SKU Rakit"
    val selectedCategory = when (selectedMainTab) {
        "SKK" -> "SKK"
        "SKU" -> selectedSkuSubTab
        else -> ""
    }
    val filteredItems = remember(allItems, selectedCategory) {
        if (selectedCategory.isBlank()) {
            emptyList()
        } else {
            allItems.filter { SkuSkkItem.normalizeCategory(it.category) == selectedCategory }
        }
    }

    var showAdjustCountDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<SkuSkkItem?>(null) }
    var showItemFormDialog by remember { mutableStateOf(false) }
    var pendingDeleteItem by remember { mutableStateOf<SkuSkkItem?>(null) }
    var detailViewItem by remember { mutableStateOf<SkuSkkItem?>(null) }
    var viewingPdfItem by remember { mutableStateOf<SkuSkkItem?>(null) }
    var pendingPdfTargetItem by remember { mutableStateOf<SkuSkkItem?>(null) }
    var uploadingRowId by remember { mutableStateOf<String?>(null) }

    val rowPdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val target = pendingPdfTargetItem
        pendingPdfTargetItem = null
        if (uri != null && target != null) {
            uploadingRowId = target.id
            scope.launch {
                try {
                    val parsed = inspectSelectedPdf(context, uri)
                    parsed.onSuccess { (name, pages, bytes) ->
                        viewModel.saveSkuSkkItemWithPdf(
                            item = target.copy(
                                pdfFileName = name,
                                pdfPageCount = pages
                            ),
                            pdfBytes = bytes
                        )
                    }.onFailure { err ->
                        viewModel.showMessage(err.localizedMessage ?: "Berkas bukan PDF yang valid.")
                    }
                } finally {
                    uploadingRowId = null
                }
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (isManager && selectedCategory.isNotBlank()) {
                FloatingActionButton(
                    onClick = {
                        val nextNo = (filteredItems.maxOfOrNull { it.orderNo } ?: 0L) + 1L
                        editingItem = SkuSkkItem(
                            orderNo = nextNo.coerceIn(1L, 500L),
                            category = selectedCategory
                        )
                        showItemFormDialog = true
                    },
                    containerColor = primaryColor,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("sku_skk_fab_add")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tambah Poin $selectedCategory")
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
                        title = "Tabel Materi SKU & SKK",
                        subtitle = if (isManager) {
                            "Pilih bilah SKU (SKU Ramu / SKU Rakit) atau SKK untuk mengelola tabel poin, jumlah nomor, dan unggah PDF bahan ajar."
                        } else {
                            "Pilih bilah SKU (SKU Ramu / SKU Rakit) atau SKK terlebih dahulu untuk mempelajari poin dan membaca bahan ajar PDF."
                        }
                    )
                }
            }

            // Primary 2-Tab Selector: SKU | SKK (Default empty)
            item {
                FadeInBlock(delayMillis = 30) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("SKU", "SKK").forEach { mainTab ->
                                val isSelected = selectedMainTab == mainTab
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedMainTab = mainTab },
                                    label = {
                                        Text(
                                            text = mainTab,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    },
                                    leadingIcon = if (isSelected) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("sku_skk_main_filter_${mainTab.lowercase()}")
                                )
                            }
                        }

                        // Sub-tabs under SKU: SKU Ramu | SKU Rakit
                        if (selectedMainTab == "SKU") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf("SKU Ramu", "SKU Rakit").forEach { subTab ->
                                    val isSelected = selectedSkuSubTab == subTab
                                    Surface(
                                        onClick = { selectedSkuSubTab = subTab },
                                        color = if (isSelected) primaryColor else MaterialTheme.colorScheme.surfaceContainerLow,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) primaryColor else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("sku_skk_filter_${subTab.lowercase().replace(' ', '_')}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                            }
                                            Text(
                                                text = subTab,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isManager && selectedCategory.isNotBlank()) {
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
                                    Text("Atur Jumlah (${filteredItems.size})")
                                }
                                Button(
                                    onClick = {
                                        val nextNo = (filteredItems.maxOfOrNull { it.orderNo } ?: 0L) + 1L
                                        editingItem = SkuSkkItem(
                                            orderNo = nextNo.coerceIn(1L, 500L),
                                            category = selectedCategory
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

            if (selectedMainTab.isBlank()) {
                item {
                    FadeInBlock {
                        EmptyStatePanel(
                            icon = Icons.Rounded.Checklist,
                            title = "Pilih Kategori SKU atau SKK",
                            subtitle = "Silakan pilih salah satu bilah (SKU atau SKK) di atas terlebih dahulu untuk membuka tabel materi dan bahan ajar PDF."
                        )
                    }
                }
            } else if (selectedMainTab == "SKU" && selectedSkuSubTab.isBlank()) {
                item {
                    FadeInBlock {
                        EmptyStatePanel(
                            icon = Icons.Rounded.Checklist,
                            title = "Pilih SKU Ramu atau SKU Rakit",
                            subtitle = "Silakan pilih bilah SKU Ramu atau SKU Rakit di atas untuk membuka tabel poin SKU dan bahan ajar PDF."
                        )
                    }
                }
            } else if (filteredItems.isEmpty()) {
                item {
                    FadeInBlock {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            EmptyStatePanel(
                                icon = Icons.Rounded.Checklist,
                                title = "Belum ada poin $selectedCategory",
                                subtitle = if (isManager) {
                                    "Tambahkan baris poin $selectedCategory secara manual atau gunakan tombol Atur Jumlah untuk membuat baris tabel otomatis."
                                } else {
                                    "Pembina belum menambahkan daftar poin & bahan ajar $selectedCategory."
                                }
                            )
                            if (isManager) {
                                OutlinedButton(
                                    onClick = { viewModel.seedDefaultSkuSkkRows(selectedCategory) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("sku_skk_seed_defaults_button")
                                ) {
                                    Icon(Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Buat Contoh Poin Awal $selectedCategory")
                                }
                            }
                        }
                    }
                }
            } else {
                // Table Header: No | POIN SKU/SKK | BAHAN AJAR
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
                                text = "POIN ${selectedCategory.uppercase()}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            )
                            Text(
                                text = "BAHAN AJAR",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(126.dp)
                            )
                        }
                    }
                }

                // Table Data Rows
                items(
                    items = filteredItems,
                    key = { it.id.ifBlank { "${it.orderNo}_${it.pointTitle}" } }
                ) { item ->
                    val isUploadingThis = uploadingRowId == item.id

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (item.hasPdf) primaryColor.copy(alpha = 0.28f)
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
                            // Column 1: No
                            Text(
                                text = item.orderNo.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                color = primaryColor,
                                modifier = Modifier.width(38.dp)
                            )

                            // Column 2: POIN SKU + Note + Category + Edit/Detail trigger
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (isManager) {
                                            editingItem = item
                                            showItemFormDialog = true
                                        } else {
                                            detailViewItem = item
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = item.pointTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (item.materialNote.isNotBlank()) {
                                    Text(
                                        text = item.materialNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val displayCategory = SkuSkkItem.normalizeCategory(item.category)
                                    Surface(
                                        color = when (displayCategory) {
                                            "SKK" -> ScoutGoldContainer
                                            "SKU Rakit" -> MaterialTheme.colorScheme.secondaryContainer
                                            else -> primaryColor.copy(alpha = 0.12f)
                                        },
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = displayCategory,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = when (displayCategory) {
                                                "SKK" -> ScoutOnGoldContainer
                                                "SKU Rakit" -> MaterialTheme.colorScheme.onSecondaryContainer
                                                else -> primaryColor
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

                            // Column 3: BAHAN AJAR (Read PDF + Admin Upload/Replace PDF)
                            Column(
                                modifier = Modifier
                                    .width(126.dp)
                                    .padding(start = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isUploadingThis) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Text(
                                        text = "Memproses PDF...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = primaryColor
                                    )
                                } else {
                                    if (item.hasPdf) {
                                        Surface(
                                            onClick = { viewingPdfItem = item },
                                            color = primaryColor.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.35f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("sku_skk_open_pdf_${item.id}")
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.PictureAsPdf,
                                                        contentDescription = "Baca PDF ${item.pdfFileName}",
                                                        tint = primaryColor,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text(
                                                        text = "Baca PDF",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = primaryColor
                                                    )
                                                }
                                                val pdfMeta = buildString {
                                                    append(item.pdfFileName.ifBlank { "materi.pdf" })
                                                    if (item.pdfPageCount > 0L) {
                                                        append(" • ${item.pdfPageCount} hal")
                                                    }
                                                }
                                                Text(
                                                    text = pdfMeta,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    if (isManager) {
                                        Surface(
                                            onClick = {
                                                pendingPdfTargetItem = item
                                                rowPdfPickerLauncher.launch(arrayOf("application/pdf"))
                                            },
                                            color = if (item.hasPdf) {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            } else {
                                                primaryColor.copy(alpha = 0.1f)
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(
                                                1.dp,
                                                if (item.hasPdf) MaterialTheme.colorScheme.outlineVariant
                                                else primaryColor.copy(alpha = 0.35f)
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("sku_skk_upload_pdf_${item.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.UploadFile,
                                                    contentDescription = if (item.hasPdf) "Ganti PDF Bahan Ajar" else "Upload PDF Bahan Ajar",
                                                    tint = primaryColor,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = if (item.hasPdf) "Ganti PDF" else "Upload PDF",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = primaryColor
                                                )
                                            }
                                        }
                                    } else if (!item.hasPdf) {
                                        if (item.materialNote.isNotBlank()) {
                                            Surface(
                                                onClick = { detailViewItem = item },
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("sku_skk_note_btn_${item.id}")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Description,
                                                        contentDescription = "Lihat Ringkasan",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = "Ringkasan",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        } else {
                                            Text(
                                                text = "Belum ada PDF",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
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

    if (showAdjustCountDialog && isManager && selectedCategory.isNotBlank()) {
        AdjustRowCountDialog(
            currentCount = filteredItems.size,
            defaultCategory = selectedCategory,
            onDismiss = { showAdjustCountDialog = false },
            onApply = { targetCount, cat ->
                viewModel.adjustSkuSkkRowCount(targetCount = targetCount, category = cat)
                val normalized = SkuSkkItem.normalizeCategory(cat)
                if (normalized == "SKK") {
                    selectedMainTab = "SKK"
                } else {
                    selectedMainTab = "SKU"
                    selectedSkuSubTab = normalized
                }
                showAdjustCountDialog = false
            }
        )
    }

    val formSeed = editingItem
    if (showItemFormDialog && formSeed != null && isManager) {
        SkuSkkItemFormDialog(
            initial = formSeed,
            onError = { msg -> viewModel.showMessage(msg) },
            onDismiss = { showItemFormDialog = false },
            onSave = { updatedItem, pdfBytes, removeExistingPdf ->
                viewModel.saveSkuSkkItemWithPdf(
                    item = updatedItem,
                    pdfBytes = pdfBytes,
                    removeExistingPdf = removeExistingPdf
                ) { ok ->
                    if (ok) showItemFormDialog = false
                }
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

    detailViewItem?.let { item ->
        AlertDialog(
            onDismissRequest = { detailViewItem = null },
            title = { Text("${SkuSkkItem.normalizeCategory(item.category)} • No. ${item.orderNo}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = item.pointTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (item.materialNote.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = item.materialNote,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    if (item.hasPdf) {
                        Button(
                            onClick = {
                                detailViewItem = null
                                viewingPdfItem = item
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Buka PDF Bahan Ajar")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { detailViewItem = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Tutup")
                }
            }
        )
    }

    viewingPdfItem?.let { pdfItem ->
        PdfReaderModalDialog(
            title = "${SkuSkkItem.normalizeCategory(pdfItem.category)} No. ${pdfItem.orderNo} — ${pdfItem.pointTitle}",
            fileName = pdfItem.pdfFileName.ifBlank { "bahan_ajar_sku.pdf" },
            cacheKey = "sku_${pdfItem.id}_${pdfItem.pdfFileName}",
            onLoadBytes = { viewModel.loadSkuPdfBytes(pdfItem) },
            onDismiss = { viewingPdfItem = null }
        )
    }

    pendingDeleteItem?.let { target ->
        DeleteConfirmDialog(
            title = "Hapus Poin SKU & SKK?",
            message = "Baris No. ${target.orderNo} (\"${target.pointTitle}\") beserta bahan ajar PDF-nya akan dihapus.",
            onDismiss = { pendingDeleteItem = null },
            onConfirm = {
                viewModel.deleteSkuSkkItem(target.id)
                pendingDeleteItem = null
            }
        )
    }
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
                Text(
                    text = "Jenis default untuk baris tambahan baru:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SkuSkkItem.CATEGORY_TABS.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) },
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
    onError: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (SkuSkkItem, ByteArray?, Boolean) -> Unit,
    onRequestDelete: (() -> Unit)?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val primaryColor = MaterialTheme.colorScheme.primary

    var orderText by remember(initial.id, initial.orderNo) { mutableStateOf(initial.orderNo.coerceAtLeast(1L).toString()) }
    var category by remember(initial.id, initial.category) {
        mutableStateOf(SkuSkkItem.normalizeCategory(initial.category))
    }
    var titleText by remember(initial.id, initial.pointTitle) { mutableStateOf(initial.pointTitle) }
    var materialNote by remember(initial.id, initial.materialNote) { mutableStateOf(initial.materialNote) }
    var pdfFileName by remember(initial.id, initial.pdfFileName) { mutableStateOf(initial.pdfFileName) }
    var pdfPageCount by remember(initial.id, initial.pdfPageCount) { mutableLongStateOf(initial.pdfPageCount) }
    var selectedPdfBytes by remember(initial.id) { mutableStateOf<ByteArray?>(null) }
    var removeExistingPdf by remember(initial.id) { mutableStateOf(false) }
    var isReadingPdf by remember { mutableStateOf(false) }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isReadingPdf = true
                try {
                    val parsed = inspectSelectedPdf(context, uri)
                    parsed.onSuccess { (name, pages, bytes) ->
                        pdfFileName = name
                        pdfPageCount = pages
                        selectedPdfBytes = bytes
                        removeExistingPdf = false
                    }.onFailure { err ->
                        onError(err.localizedMessage ?: "Berkas bukan PDF yang valid.")
                    }
                } finally {
                    isReadingPdf = false
                }
            }
        }
    }

    val orderNo = orderText.toLongOrNull()?.coerceIn(1L, 500L)
    val canSave = orderNo != null && titleText.trim().isNotEmpty() && !isReadingPdf

    AlertDialog(
        onDismissRequest = { if (!isReadingPdf) onDismiss() },
        title = {
            Text(if (initial.id.isBlank()) "Tambah Poin SKU & SKK" else "Sunting Poin No. ${initial.orderNo}")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = orderText,
                    onValueChange = { raw -> orderText = raw.filter { it.isDigit() }.take(3) },
                    label = { Text("Nomor Urut") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sku_skk_form_order_input")
                )
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SkuSkkItem.CATEGORY_TABS.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sku_skk_form_cat_${cat.lowercase().replace(' ', '_')}")
                        )
                    }
                }
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    label = { Text("Isi POIN SKU / SKK") },
                    placeholder = { Text("Contoh: Mampu membuat simpul mati, pangkal, dan jangkar") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sku_skk_form_title_input")
                )
                OutlinedTextField(
                    value = materialNote,
                    onValueChange = { materialNote = it },
                    label = { Text("Ringkasan Bahan Ajar (Opsional)") },
                    placeholder = { Text("Contoh: Pelajari langkah simpul dasar halaman 1–4") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sku_skk_form_note_input")
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Lampiran PDF Bahan Ajar",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Unggah file PDF bahan ajar agar siswa dapat membaca materinya langsung dari tabel SKU & SKK.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                                enabled = !isReadingPdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("sku_skk_form_pick_pdf")
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (pdfFileName.isBlank()) "Pilih File PDF" else "Ganti PDF")
                            }
                            if (pdfFileName.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        pdfFileName = ""
                                        pdfPageCount = 0L
                                        selectedPdfBytes = null
                                        removeExistingPdf = true
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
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
                            val pageInfo = if (pdfPageCount > 0L) " ($pdfPageCount halaman)" else ""
                            Text(
                                text = "Terlampir: $pdfFileName$pageInfo",
                                style = MaterialTheme.typography.labelSmall,
                                color = primaryColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (onRequestDelete != null) {
                    TextButton(
                        onClick = onRequestDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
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
                    val cleanNo = orderNo ?: return@Button
                    val updated = initial.copy(
                        orderNo = cleanNo,
                        category = category,
                        pointTitle = titleText.trim(),
                        materialNote = materialNote.trim(),
                        pdfFileName = if (removeExistingPdf && selectedPdfBytes == null) "" else pdfFileName,
                        pdfPageCount = if (removeExistingPdf && selectedPdfBytes == null) 0L else pdfPageCount
                    )
                    onSave(updated, selectedPdfBytes, removeExistingPdf && selectedPdfBytes == null)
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
                enabled = !isReadingPdf,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}

private suspend fun inspectSelectedPdf(
    context: Context,
    uri: Uri
): Result<Triple<String, Long, ByteArray>> = withContext(Dispatchers.IO) {
    try {
        val displayName = resolveSkuPdfName(context, uri)
            .ifBlank { "bahan_ajar_sku.pdf" }
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Gagal membaca berkas PDF yang dipilih.")
        require(bytes.size <= 16 * 1024 * 1024) {
            "Ukuran PDF maksimal 16 MB."
        }
        val hasPdfSignature = bytes.size >= 5 &&
            bytes[0] == '%'.code.toByte() &&
            bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'D'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        require(hasPdfSignature) {
            "Berkas yang dipilih bukan dokumen PDF yang valid."
        }
        val tempFile = File(context.cacheDir, "inspect_sku_${System.currentTimeMillis()}.pdf")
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

private fun resolveSkuPdfName(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx).orEmpty() else ""
            } else ""
        }.orEmpty()
    }.getOrDefault("")
}
