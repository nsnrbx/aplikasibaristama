package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun EditableCategoryTabSection(
    title: String,
    categories: List<String>,
    selectedCategory: String,
    canEditTabs: Boolean,
    onSelectCategory: (String) -> Unit,
    onEditTabsClick: () -> Unit,
    modifier: Modifier = Modifier,
    allLabel: String? = "Semua",
    placeholderLabel: String? = null,
    wrapTabs: Boolean = false,
    countsByCategory: Map<String, Int>? = null
) {
    val allOptions = remember(categories, allLabel, placeholderLabel) {
        buildList {
            if (!placeholderLabel.isNullOrBlank()) add(placeholderLabel)
            if (!allLabel.isNullOrBlank()) add(allLabel)
            addAll(categories)
        }
    }
    val pillTabs = remember(allOptions, countsByCategory, allLabel, placeholderLabel) {
        allOptions.map { label ->
            val countSuffix = if (label == placeholderLabel) {
                ""
            } else {
                countsByCategory?.let { map ->
                    val count = if (label == allLabel) map.values.sum() else (map[label] ?: 0)
                    " ($count)"
                }.orEmpty()
            }
            PillTabItem(label = "$label$countSuffix")
        }
    }
    val effectiveSelected = if (selectedCategory.isBlank() && !placeholderLabel.isNullOrBlank()) {
        placeholderLabel
    } else {
        selectedCategory
    }
    val selectedIdx = allOptions.indexOf(effectiveSelected)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(spring()),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (canEditTabs) {
                    FilledTonalButton(
                        onClick = onEditTabsClick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .testTag("edit_category_tabs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Sunting Tab",
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Edit Tab",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (wrapTabs) {
                BaristamaFlowTabs(
                    tabs = pillTabs,
                    selectedIndex = selectedIdx,
                    hasPlaceholderFirst = !placeholderLabel.isNullOrBlank(),
                    onSelect = { idx ->
                        val picked = allOptions.getOrNull(idx).orEmpty()
                        onSelectCategory(if (picked == placeholderLabel) "" else picked)
                    }
                )
            } else {
                BaristamaScrollableTabs(
                    tabs = pillTabs,
                    selectedIndex = selectedIdx.coerceAtLeast(0),
                    onSelect = { idx ->
                        val picked = allOptions.getOrNull(idx) ?: allLabel.orEmpty()
                        onSelectCategory(if (picked == placeholderLabel) "" else picked)
                    }
                )
            }
        }
    }
}

private data class EditableTabEntry(
    val originalName: String?,
    val text: String
)

@Composable
fun CategoryTabsEditorDialog(
    title: String,
    subtitle: String,
    currentCategories: List<String>,
    defaultCategories: List<String>,
    onDismiss: () -> Unit,
    onSave: (newCategories: List<String>, renames: Map<String, String>) -> Unit
) {
    val entries = remember(currentCategories) {
        mutableStateListOf<EditableTabEntry>().apply {
            currentCategories.forEach { add(EditableTabEntry(originalName = it, text = it)) }
        }
    }
    var pendingDeleteTabIndex by remember { mutableStateOf<Int?>(null) }
    val primaryColor = MaterialTheme.colorScheme.primary

    val cleanedCategories = entries.map { it.text.trim() }
        .filter { it.length >= 2 }
        .distinctBy { it.lowercase() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                entries.forEachIndexed { index, entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = entry.text,
                            onValueChange = { updated ->
                                entries[index] = entry.copy(text = updated.take(80))
                            },
                            label = { Text("Tab ${index + 1}") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { if (entries.size > 1) pendingDeleteTabIndex = index },
                            enabled = entries.size > 1,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Hapus Tab",
                                tint = if (entries.size > 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (entries.size < 20) {
                                entries.add(EditableTabEntry(originalName = null, text = ""))
                            }
                        },
                        enabled = entries.size < 20,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tambah Tab")
                    }
                    TextButton(
                        onClick = {
                            entries.clear()
                            defaultCategories.forEach {
                                entries.add(EditableTabEntry(originalName = null, text = it))
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Default")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val renames = buildMap {
                        entries.forEach { entry ->
                            val old = entry.originalName?.trim()
                            val next = entry.text.trim()
                            if (!old.isNullOrBlank() && next.length >= 2 && old != next) {
                                put(old, next)
                            }
                        }
                    }
                    onSave(cleanedCategories, renames)
                },
                enabled = cleanedCategories.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
            ) {
                Text("Simpan Tab")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    pendingDeleteTabIndex?.let { idx ->
        val tabName = entries.getOrNull(idx)?.text?.ifBlank { "Tab ${idx + 1}" }.orEmpty()
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Tab \"$tabName\" akan dihapus dari daftar kategori.",
            onDismiss = { pendingDeleteTabIndex = null },
            onConfirm = {
                if (idx in entries.indices && entries.size > 1) {
                    entries.removeAt(idx)
                }
                pendingDeleteTabIndex = null
            }
        )
    }
}
