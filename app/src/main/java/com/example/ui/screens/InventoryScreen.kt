package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppRole
import com.example.data.model.BaristamaAppConfig
import com.example.data.model.InventoryItem
import com.example.ui.components.BaristamaSegmentedTabs
import com.example.ui.components.CategoryTabsEditorDialog
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EditableCategoryTabSection
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FadeInBlock
import com.example.ui.components.PillTabItem
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricCard
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.StatusHadir
import com.example.ui.theme.StatusHadirContainer
import com.example.ui.theme.StatusIzin
import com.example.ui.theme.StatusIzinContainer
import com.example.ui.viewmodel.BaristamaViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.DateUtils
import com.example.util.ExportUtils

private val INVENTORY_CONDITIONS = listOf("Baik", "Perlu Perawatan", "Rusak Ringan")

@Composable
fun InventoryScreen(viewModel: BaristamaViewModel) {
    val context = LocalContext.current
    val appConfig = LocalBaristamaConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()

    val canEdit = activeRole != AppRole.ANGGOTA && !viewModel.isMemberPinSession
    if (!canEdit) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            EmptyStatePanel(
                icon = Icons.Rounded.Lock,
                title = "Fitur Khusus Admin & Pembina",
                subtitle = "Pengelolaan inventaris dan peminjaman perlengkapan gudep hanya dapat diakses oleh Admin dan Pembina."
            )
        }
        return
    }

    val inventoryState by viewModel.inventoryState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()

    val items = (inventoryState as? UiState.Success)?.data.orEmpty().sortedBy { it.name }
    val transactions = (transactionsState as? UiState.Success)?.data.orEmpty().sortedByDescending { DateUtils.toSortableKey(it.date) }

    val inventoryCategories = appConfig.resolvedInventoryCategories
    val canEditTabs = activeRole == AppRole.ADMIN && !viewModel.isMemberPinSession
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedCategory by remember { mutableStateOf("Semua") }
    var editingItem by remember { mutableStateOf<InventoryItem?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var showEditTabsDialog by remember { mutableStateOf(false) }
    var txTargetItem by remember { mutableStateOf<InventoryItem?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<InventoryItem?>(null) }

    LaunchedEffect(inventoryCategories) {
        if (selectedCategory != "Semua" && selectedCategory !in inventoryCategories) {
            selectedCategory = "Semua"
        }
    }

    val filteredItems = remember(items, selectedCategory) {
        if (selectedCategory == "Semua") items else items.filter { it.category.equals(selectedCategory, ignoreCase = true) }
    }

    val totalUnits = items.sumOf { it.quantity }
    val availableUnits = items.sumOf { it.availableQty }
    val borrowedUnits = (totalUnits - availableUnits).coerceAtLeast(0L)

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        uri?.let {
            ExportUtils.writePdfReport(
                context = context,
                uri = it,
                title = "Laporan Inventaris Perlengkapan ${appConfig.appName}",
                subtitle = "${appConfig.schoolName} • Gudep ${appConfig.gudepNumber}",
                headers = listOf("Nama Barang", "Kategori", "Total", "Tersedia", "Kondisi", "Lokasi"),
                rows = filteredItems.map { item ->
                    listOf(
                        item.name,
                        item.category,
                        "${item.quantity}",
                        "${item.availableQty}",
                        item.condition,
                        item.storageLocation
                    )
                }
            ).onSuccess { viewModel.showMessage("Laporan Inventaris PDF berhasil diekspor") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor PDF: ${e.localizedMessage}") }
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        uri?.let {
            ExportUtils.writeCsvReport(
                context = context,
                uri = it,
                headers = listOf("Nama Barang", "Kategori", "Total", "Tersedia", "Kondisi", "Tanggal Beli", "Lokasi", "Catatan"),
                rows = filteredItems.map { item ->
                    listOf(
                        item.name,
                        item.category,
                        "${item.quantity}",
                        "${item.availableQty}",
                        item.condition,
                        DateUtils.formatDdMmYyyy(item.purchaseDate),
                        item.storageLocation,
                        item.notes
                    )
                }
            ).onSuccess { viewModel.showMessage("Data Inventaris Excel/CSV berhasil diekspor") }
                .onFailure { e -> viewModel.showMessage("Gagal ekspor CSV: ${e.localizedMessage}") }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = {
                        editingItem = null
                        showFormDialog = true
                    },
                    containerColor = primaryColor,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_inventory_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tambah Barang Inventaris")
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
                    PillTabItem("Barang (${items.size})", Icons.Rounded.Inventory2, "inventory_items_tab"),
                    PillTabItem("Transaksi (${transactions.size})", Icons.Rounded.History, "inventory_history_tab")
                ),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(tween(240)) togetherWith fadeOut(tween(160))
                },
                label = "inventory_tab_fade"
            ) { currentTab ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    FadeInBlock {
                        SectionHeader(
                            title = "Inventaris Perlengkapan Pramuka",
                            subtitle = "Gudang & Logistik ${appConfig.appName} ${appConfig.schoolName}"
                        )
                    }
                }

                item {
                    FadeInBlock(delayMillis = 30) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatMetricCard(
                                title = "Total Unit",
                                value = "$totalUnits",
                                subtitle = "${items.size} jenis barang",
                                icon = Icons.Rounded.Inventory2,
                                accentColor = primaryColor,
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricCard(
                                title = "Tersedia",
                                value = "$availableUnits",
                                subtitle = "Dipinjam: $borrowedUnits unit",
                                icon = Icons.Rounded.SwapHoriz,
                                accentColor = ScoutGold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (currentTab == 0) {
                    item {
                        FadeInBlock(delayMillis = 50) {
                            EditableCategoryTabSection(
                                title = "Kelompok Perlengkapan",
                                categories = inventoryCategories,
                                selectedCategory = selectedCategory,
                                canEditTabs = canEditTabs,
                                onSelectCategory = { selectedCategory = it },
                                onEditTabsClick = { showEditTabsDialog = true }
                            )
                        }
                    }

                    item {
                        FadeInBlock(delayMillis = 70) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { pdfLauncher.launch("Inventaris_${appConfig.appName}.pdf") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Ekspor PDF")
                                }
                                OutlinedButton(
                                    onClick = { csvLauncher.launch("Inventaris_${appConfig.appName}.csv") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Ekspor Excel")
                                }
                            }
                        }
                    }

                    if (filteredItems.isEmpty()) {
                        item {
                            FadeInBlock {
                                EmptyStatePanel(
                                    icon = Icons.Rounded.Inventory2,
                                    title = "Belum ada barang di kategori ini",
                                    subtitle = "Tambahkan perlengkapan perkemahan, latihan, upacara, P3K, atau administrasi."
                                )
                            }
                        }
                    } else {
                        items(filteredItems, key = { it.id }) { item ->
                            val availRatio = if (item.quantity > 0) {
                                (item.availableQty.toFloat() / item.quantity.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            FadeInBlock {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(color = primaryContainer, shape = RoundedCornerShape(8.dp)) {
                                            Text(
                                                text = item.category,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = primaryColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        Surface(
                                            color = if (item.condition == "Baik") StatusHadirContainer else StatusIzinContainer,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = item.condition,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (item.condition == "Baik") StatusHadir else StatusIzin,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Tersedia ${item.availableQty} / ${item.quantity} unit",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = primaryColor
                                        )
                                        Text(
                                            text = item.storageLocation,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    LinearProgressIndicator(
                                        progress = { availRatio },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = primaryColor,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                    )

                                    if (item.notes.isNotBlank() || item.purchaseDate.isNotBlank()) {
                                        Text(
                                            text = listOfNotNull(
                                                item.purchaseDate.takeIf { it.isNotBlank() }?.let { "Pengadaan: ${DateUtils.formatDdMmYyyy(it)}" },
                                                item.notes.takeIf { it.isNotBlank() }
                                            ).joinToString(" • "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = { txTargetItem = item },
                                            modifier = Modifier.testTag("inventory_tx_btn_${item.id}")
                                        ) {
                                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Catat Masuk / Pinjam")
                                        }
                                        Row {
                                            IconButton(onClick = {
                                                editingItem = item
                                                showFormDialog = true
                                            }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Edit Barang")
                                            }
                                            IconButton(onClick = { pendingDeleteItem = item }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Hapus Barang", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                } else {
                    if (transactions.isEmpty()) {
                        item {
                            FadeInBlock {
                                EmptyStatePanel(
                                    icon = Icons.Rounded.History,
                                    title = "Belum ada riwayat transaksi",
                                    subtitle = "Transaksi barang masuk, keluar, peminjaman, dan pengembalian akan muncul di sini."
                                )
                            }
                        }
                    } else {
                        items(transactions, key = { it.id }) { tx ->
                            val (bgColor, fgColor, txLabel) = when (tx.txType) {
                                "MASUK" -> Triple(StatusHadirContainer, StatusHadir, "Barang Masuk")
                                "KEMBALI" -> Triple(StatusHadirContainer, StatusHadir, "Pengembalian")
                                "PINJAM" -> Triple(StatusIzinContainer, StatusIzin, "Peminjaman")
                                else -> Triple(primaryContainer, primaryColor, "Barang Keluar")
                            }
                            FadeInBlock {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(color = bgColor, shape = RoundedCornerShape(8.dp)) {
                                            Text(
                                                text = "$txLabel • ${tx.quantity} unit",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = fgColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        Text(
                                            text = DateUtils.formatDdMmYyyy(tx.date),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(tx.itemName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    if (tx.borrowerOrNote.isNotBlank()) {
                                        Text(
                                            text = tx.borrowerOrNote,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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

    if (showFormDialog) {
        InventoryFormDialog(
            initial = editingItem,
            categories = inventoryCategories,
            onDismiss = { showFormDialog = false },
            onSave = { item ->
                viewModel.saveInventoryItem(item)
                showFormDialog = false
            }
        )
    }

    if (showEditTabsDialog && canEditTabs) {
        CategoryTabsEditorDialog(
            title = "Sunting Pengelompokan Inventaris",
            subtitle = "Ubah nama, tambah, atau hapus sub judul kelompok perlengkapan gudep.",
            currentCategories = inventoryCategories,
            defaultCategories = BaristamaAppConfig.DEFAULT_INVENTORY_CATEGORIES,
            onDismiss = { showEditTabsDialog = false },
            onSave = { newCats, renames ->
                renames[selectedCategory]?.let { selectedCategory = it }
                viewModel.updateCategoryTabs("INVENTORY", newCats, renames)
                showEditTabsDialog = false
            }
        )
    }

    txTargetItem?.let { item ->
        InventoryTransactionDialog(
            item = item,
            onDismiss = { txTargetItem = null },
            onSubmit = { txType, qty, note, date ->
                viewModel.recordInventoryTransaction(item, txType, qty, note, date)
                txTargetItem = null
            }
        )
    }

    pendingDeleteItem?.let { item ->
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Barang inventaris \"${item.name}\" akan dihapus permanen.",
            onDismiss = { pendingDeleteItem = null },
            onConfirm = {
                viewModel.deleteInventoryItem(item.id)
                pendingDeleteItem = null
            }
        )
    }
}

@Composable
private fun InventoryFormDialog(
    initial: InventoryItem?,
    categories: List<String>,
    onDismiss: () -> Unit,
    onSave: (InventoryItem) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var category by remember {
        mutableStateOf(
            initial?.category?.takeIf { it in categories }
                ?: categories.firstOrNull()
                ?: BaristamaAppConfig.DEFAULT_INVENTORY_CATEGORIES.first()
        )
    }
    var quantityText by remember { mutableStateOf((initial?.quantity ?: 1L).toString()) }
    var availableText by remember { mutableStateOf((initial?.availableQty ?: initial?.quantity ?: 1L).toString()) }
    var condition by remember { mutableStateOf(initial?.condition ?: "Baik") }
    var purchaseDate by remember {
        mutableStateOf(
            initial?.purchaseDate?.takeIf { it.isNotBlank() }?.let { DateUtils.formatDdMmYyyy(it) }
                ?: DateUtils.todayDdMmYyyy()
        )
    }
    var storageLocation by remember { mutableStateOf(initial?.storageLocation ?: "Gudang Pramuka Gudep") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    val qty = quantityText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val avail = (availableText.toLongOrNull() ?: qty).coerceIn(0L, qty)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Barang Inventaris" else "Edit Barang Inventaris") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Barang") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                SimpleDropdownField(
                    label = "Kategori",
                    value = category,
                    options = categories,
                    onSelected = { category = it }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { quantityText = it.filter(Char::isDigit) },
                        label = { Text("Total Unit") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = availableText,
                        onValueChange = { availableText = it.filter(Char::isDigit) },
                        label = { Text("Tersedia") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                SimpleDropdownField(
                    label = "Kondisi",
                    value = condition,
                    options = INVENTORY_CONDITIONS,
                    onSelected = { condition = it }
                )
                OutlinedTextField(
                    value = purchaseDate,
                    onValueChange = { purchaseDate = it },
                    label = { Text("Tanggal Pengadaan (DD-MM-YYYY)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = storageLocation,
                    onValueChange = { storageLocation = it },
                    label = { Text("Lokasi Penyimpanan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan Perlengkapan") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        (initial ?: InventoryItem()).copy(
                            name = name.trim(),
                            category = category,
                            quantity = qty,
                            availableQty = avail,
                            condition = condition,
                            purchaseDate = DateUtils.formatDdMmYyyy(purchaseDate.trim()),
                            storageLocation = storageLocation.trim(),
                            notes = notes.trim()
                        )
                    )
                },
                enabled = name.trim().length >= 2 && storageLocation.trim().length >= 2
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun InventoryTransactionDialog(
    item: InventoryItem,
    onDismiss: () -> Unit,
    onSubmit: (txType: String, qty: Long, note: String, date: String) -> Unit
) {
    var txType by remember { mutableStateOf("PINJAM") }
    var qtyText by remember { mutableStateOf("1") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(DateUtils.todayDdMmYyyy()) }

    val txOptions = listOf(
        "MASUK" to "Barang Masuk",
        "KELUAR" to "Barang Keluar",
        "PINJAM" to "Peminjaman",
        "KEMBALI" to "Pengembalian"
    )
    val parsedQty = qtyText.toLongOrNull() ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Transaksi: ${item.name}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Stok saat ini: ${item.availableQty} tersedia dari ${item.quantity} total unit",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    txOptions.take(2).forEach { (code, label) ->
                        FilterChip(
                            selected = txType == code,
                            onClick = { txType = code },
                            label = { Text(label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    txOptions.drop(2).forEach { (code, label) ->
                        FilterChip(
                            selected = txType == code,
                            onClick = { txType = code },
                            label = { Text(label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter(Char::isDigit) },
                    label = { Text("Jumlah Unit") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Tanggal Transaksi (DD-MM-YYYY)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Peminjam / Keterangan") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(txType, parsedQty, note.trim(), DateUtils.formatDdMmYyyy(date.trim())) },
                enabled = parsedQty >= 1L && date.trim().length >= 4
            ) {
                Text("Catat Transaksi")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
