package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AppRole
import com.example.data.model.AttendanceStatus
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.theme.ScoutCreamContainer
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutInk
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.theme.ScoutRed
import com.example.ui.theme.ScoutRedContainer
import com.example.ui.theme.StatusAlpa
import com.example.ui.theme.StatusAlpaContainer
import com.example.ui.theme.StatusHadir
import com.example.ui.theme.StatusHadirContainer
import com.example.ui.theme.StatusIzin
import com.example.ui.theme.StatusIzinContainer
import com.example.ui.theme.StatusSakit
import com.example.ui.theme.StatusSakitContainer
import java.io.File

import androidx.compose.runtime.remember

class DataUriModel(
    val key: String,
    val base64Payload: String,
    val mimeType: String = "image/jpeg"
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is DataUriModel && other.key == key)

    override fun hashCode(): Int = key.hashCode()
}

fun decodePhotoModel(raw: String): Any? {
    val clean = raw.trim()
    if (clean.isBlank()) return null
    if (clean.startsWith("data:image", ignoreCase = true)) {
        val header = clean.substringBefore("base64,", "")
        val b64 = clean.substringAfter("base64,", "")
        if (b64.isNotBlank()) {
            val mimeType = header
                .removePrefix("data:")
                .substringBefore(';')
                .trim()
                .ifBlank { "image/jpeg" }
            val cacheKey = "b64_${b64.length}_${b64.hashCode()}_${b64.take(12)}_${b64.takeLast(12)}"
            return DataUriModel(key = cacheKey, base64Payload = b64, mimeType = mimeType)
        }
    }
    if (clean.startsWith("http://", ignoreCase = true) ||
        clean.startsWith("https://", ignoreCase = true) ||
        clean.startsWith("content://", ignoreCase = true) ||
        clean.startsWith("file://", ignoreCase = true)
    ) {
        return Uri.parse(clean)
    }
    val localFile = File(clean)
    return if (localFile.exists()) localFile else clean
}

data class PillTabItem(
    val label: String,
    val icon: ImageVector? = null,
    val testTag: String = ""
)

@Composable
fun BaristamaSegmentedTabs(
    tabs: List<PillTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val primaryColor = MaterialTheme.colorScheme.primary
            tabs.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                val bgColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent,
                    animationSpec = tween(180),
                    label = "pill_tab_bg"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (selected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(180),
                    label = "pill_tab_fg"
                )
                Surface(
                    onClick = { onSelect(index) },
                    color = bgColor,
                    shape = RoundedCornerShape(12.dp),
                    shadowElevation = if (selected) 2.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .then(if (tab.testTag.isNotBlank()) Modifier.testTag(tab.testTag) else Modifier)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (tab.icon != null) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint = fgColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = fgColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BaristamaScrollableTabs(
    tabs: List<PillTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val primaryColor = MaterialTheme.colorScheme.primary
        tabs.forEachIndexed { index, tab ->
            val selected = index == selectedIndex
            val chipBg by animateColorAsState(
                targetValue = if (selected) primaryColor else MaterialTheme.colorScheme.surfaceContainerLowest,
                animationSpec = tween(160),
                label = "scroll_pill_bg"
            )
            val chipFg by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                animationSpec = tween(160),
                label = "scroll_pill_fg"
            )
            Surface(
                color = chipBg,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    width = if (selected) 1.dp else 0.75.dp,
                    color = if (selected) primaryColor else MaterialTheme.colorScheme.outlineVariant
                ),
                shadowElevation = if (selected) 3.dp else 0.5.dp,
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onSelect(index) }
                    .then(if (tab.testTag.isNotBlank()) Modifier.testTag(tab.testTag) else Modifier)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (tab.icon != null) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimary else primaryColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = chipFg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BaristamaFlowTabs(
    tabs: List<PillTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hasPlaceholderFirst: Boolean = false
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val primaryColor = MaterialTheme.colorScheme.primary
        tabs.forEachIndexed { index, tab ->
            val selected = index == selectedIndex
            val isPlaceholderSelected = hasPlaceholderFirst && index == 0 && selected
            val chipBg by animateColorAsState(
                targetValue = when {
                    isPlaceholderSelected -> primaryColor.copy(alpha = 0.12f)
                    selected -> primaryColor
                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                },
                animationSpec = tween(160),
                label = "flow_pill_bg"
            )
            val chipFg by animateColorAsState(
                targetValue = when {
                    isPlaceholderSelected -> primaryColor
                    selected -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.onSurface
                },
                animationSpec = tween(160),
                label = "flow_pill_fg"
            )
            Surface(
                color = chipBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = if (selected) 1.25.dp else 0.75.dp,
                    color = if (selected) primaryColor else MaterialTheme.colorScheme.outlineVariant
                ),
                shadowElevation = if (selected && !isPlaceholderSelected) 3.dp else 0.5.dp,
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(index) }
                    .then(if (tab.testTag.isNotBlank()) Modifier.testTag(tab.testTag) else Modifier)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (tab.icon != null) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (selected && !isPlaceholderSelected) MaterialTheme.colorScheme.onPrimary else primaryColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = chipFg,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun BaristamaEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val config = LocalBaristamaConfig.current
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFE9E9E9),
        border = BorderStroke(1.5.dp, ScoutGold)
    ) {
        val logoModel = remember(config.customLogoUri) {
            decodePhotoModel(config.customLogoUri)
        }
        if (logoModel != null) {
            AsyncImage(
                model = logoModel,
                contentDescription = "Logo ${config.appName} ${config.schoolName}",
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.img_app_icon),
                contentDescription = "Logo ${config.appName} ${config.schoolName}",
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
fun BaristamaWordmark(
    modifier: Modifier = Modifier,
    showTagline: Boolean = true,
    lightOnDark: Boolean = false
) {
    val config = LocalBaristamaConfig.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BaristamaEmblem(size = 44.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = config.appName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (lightOnDark) Color.White else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(6.dp))
                Surface(
                    color = ScoutGoldContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = config.gudepNumber,
                        style = MaterialTheme.typography.labelSmall,
                        color = ScoutOnGoldContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (showTagline) {
                Text(
                    text = "${config.appSubtitle} • ${config.tagline}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (lightOnDark) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun RoleBadgePill(role: AppRole, modifier: Modifier = Modifier) {
    val (bg, fg) = when (role) {
        AppRole.ADMIN -> ScoutRedContainer to ScoutRed
        AppRole.PEMBINA -> ScoutGoldContainer to ScoutOnGoldContainer
        AppRole.ANGGOTA -> StatusHadirContainer to StatusHadir
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = role.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun AttendanceStatusPill(status: AttendanceStatus, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        AttendanceStatus.HADIR -> StatusHadirContainer to StatusHadir
        AttendanceStatus.IZIN -> StatusIzinContainer to StatusIzin
        AttendanceStatus.SAKIT -> StatusSakitContainer to StatusSakit
        AttendanceStatus.ALPA -> StatusAlpaContainer to StatusAlpa
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun StatMetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color = ScoutRed,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = ScoutCreamContainer.copy(alpha = 0.55f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(ScoutRedContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = ScoutRed)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = ScoutInk,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun DeleteConfirmDialog(
    title: String = "Hapus data ini?",
    message: String = "Data yang dihapus tidak dapat dikembalikan. Pastikan Anda yakin sebelum melanjutkan.",
    confirmLabel: String = "Hapus",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_delete_button")
            ) {
                Text(confirmLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_delete_button")
            ) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun FadeInBlock(
    modifier: Modifier = Modifier,
    delayMillis: Int = 0,
    durationMillis: Int = 440,
    offsetYDp: Dp = 10.dp,
    content: @Composable () -> Unit
) {
    val progress = remember { Animatable(0f) }
    val offsetPx = with(LocalDensity.current) { offsetYDp.toPx() }
    LaunchedEffect(Unit) {
        if (delayMillis > 0) delay(delayMillis.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = durationMillis,
                easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
            )
        )
    }
    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            this.alpha = p
            this.translationY = offsetPx * (1f - p)
        }
    ) {
        content()
    }
}

fun <S> baristamaSmoothFadeTransition(): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
    (fadeIn(
        animationSpec = tween(
            durationMillis = 360,
            delayMillis = 60,
            easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
        )
    ) togetherWith fadeOut(
        animationSpec = tween(durationMillis = 60)
    )).using(
        SizeTransform(clip = false) { _, _ -> snap() }
    )
}


