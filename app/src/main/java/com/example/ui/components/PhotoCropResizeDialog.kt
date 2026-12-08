package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val STANDARD_RESIZE_PRESETS = listOf(
    512 to "512 px",
    768 to "768 px HD",
    1080 to "1080 px FHD"
)

private val WIDE_RESIZE_PRESETS = listOf(
    960 to "960 px",
    1280 to "1280 px HD",
    1600 to "1600 px FHD"
)

private enum class CropRatioPreset(val label: String, val ratio: Float?) {
    ORIGINAL("Asli", null),
    SQUARE("1:1", 1f),
    STANDARD("4:3", 4f / 3f),
    WIDE("16:9", 16f / 9f)
}

private enum class DragHandle {
    NONE, MOVE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
}

@Composable
fun PhotoCropResizeDialog(
    sourceUri: Uri,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit
) {
    PhotoCropResizeDialog(
        sourceModel = sourceUri,
        title = "Edit & Resize Foto",
        maxBase64Chars = 200_000,
        aspectRatio = 1f,
        onDismiss = onDismiss,
        onApply = onApply
    )
}

@Composable
fun PhotoCropResizeDialog(
    sourceModel: Any,
    title: String = "Edit & Resize Foto",
    maxBase64Chars: Int = 200_000,
    aspectRatio: Float = 1f,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit
) {
    val isWideSuggested = aspectRatio > 1.2f
    val presets = if (isWideSuggested) WIDE_RESIZE_PRESETS else STANDARD_RESIZE_PRESETS

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val primaryColor = MaterialTheme.colorScheme.primary

    var baseBitmap by remember(sourceModel) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(sourceModel) { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    var rotationSteps by remember { mutableIntStateOf(0) }
    // Always open showing the full uncropped photo in its original aspect ratio first
    var selectedRatioPreset by remember { mutableStateOf(CropRatioPreset.ORIGINAL) }
    var cropLeft by remember { mutableFloatStateOf(0f) }
    var cropTop by remember { mutableFloatStateOf(0f) }
    var cropRight by remember { mutableFloatStateOf(1f) }
    var cropBottom by remember { mutableFloatStateOf(1f) }
    var targetWidthPx by remember(isWideSuggested) { mutableIntStateOf(if (isWideSuggested) 1280 else 768) }

    LaunchedEffect(sourceModel) {
        loadError = null
        baseBitmap = withContext(Dispatchers.IO) {
            decodeSampledOrientedBitmap(context, sourceModel, maxDim = 2048)
        }
        if (baseBitmap == null) {
            loadError = "Gagal memuat gambar dari perangkat. Pastikan berkas foto valid."
        }
    }

    val rotatedBitmap = remember(baseBitmap, rotationSteps) {
        val src = baseBitmap ?: return@remember null
        val safeSrc = ensureSoftwareArgb8888(src)
        if (rotationSteps % 4 == 0) {
            safeSrc
        } else {
            val matrix = Matrix().apply { postRotate((rotationSteps % 4) * 90f) }
            Bitmap.createBitmap(safeSrc, 0, 0, safeSrc.width, safeSrc.height, matrix, true)
        }
    }

    fun applyCropPreset(preset: CropRatioPreset, bmp: Bitmap?) {
        selectedRatioPreset = preset
        val targetRatio = preset.ratio
        if (targetRatio == null || bmp == null || bmp.width <= 0 || bmp.height <= 0) {
            cropLeft = 0f
            cropTop = 0f
            cropRight = 1f
            cropBottom = 1f
            return
        }
        val imgAspect = bmp.width.toFloat() / bmp.height.toFloat()
        val normW: Float
        val normH: Float
        if (imgAspect > targetRatio) {
            normH = 1f
            normW = (targetRatio / imgAspect).coerceIn(0.2f, 1f)
        } else {
            normW = 1f
            normH = (imgAspect / targetRatio).coerceIn(0.2f, 1f)
        }
        cropLeft = ((1f - normW) / 2f).coerceIn(0f, 1f - normW)
        cropTop = ((1f - normH) / 2f).coerceIn(0f, 1f - normH)
        cropRight = (cropLeft + normW).coerceIn(normW, 1f)
        cropBottom = (cropTop + normH).coerceIn(normH, 1f)
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { if (!isSaving) onDismiss() },
                        enabled = !isSaving
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup editor foto")
                    }
                }

                Text(
                    text = "Foto ditampilkan utuh sesuai rasio aslinya. Seret sudut bingkai untuk memotong atau pilih rasio di bawah.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Full-image stage preserving exact original aspect ratio without pre-cropping
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF14171C),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 210.dp, max = 330.dp)
                ) {
                    val bmp = rotatedBitmap
                    when {
                        loadError != null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 210.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = loadError.orEmpty(),
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }

                        bmp == null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 210.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Color.White)
                            }
                        }

                        else -> {
                            val bmpAspect = (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.25f, 4f)
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 210.dp, max = 320.dp)
                                    .padding(8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val boxMaxW = maxWidth
                                val boxMaxH = maxHeight.coerceAtMost(304.dp)
                                val containerAspect = boxMaxW.value / boxMaxH.value.coerceAtLeast(1f)
                                val imageModifier = if (bmpAspect >= containerAspect) {
                                    Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(bmpAspect)
                                } else {
                                    Modifier
                                        .heightIn(max = boxMaxH)
                                        .fillMaxSize()
                                        .aspectRatio(bmpAspect, matchHeightConstraintsFirst = true)
                                }

                                Box(
                                    modifier = imageModifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .pointerInput(bmp, selectedRatioPreset) {
                                            var activeHandle = DragHandle.NONE
                                            val minSpan = 0.16f
                                            detectDragGestures(
                                                onDragStart = { startOffset ->
                                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                                    val lPx = cropLeft * w
                                                    val tPx = cropTop * h
                                                    val rPx = cropRight * w
                                                    val bPx = cropBottom * h
                                                    val threshold = 48f
                                                    activeHandle = when {
                                                        hypot(startOffset.x - lPx, startOffset.y - tPx) <= threshold -> DragHandle.TOP_LEFT
                                                        hypot(startOffset.x - rPx, startOffset.y - tPx) <= threshold -> DragHandle.TOP_RIGHT
                                                        hypot(startOffset.x - lPx, startOffset.y - bPx) <= threshold -> DragHandle.BOTTOM_LEFT
                                                        hypot(startOffset.x - rPx, startOffset.y - bPx) <= threshold -> DragHandle.BOTTOM_RIGHT
                                                        startOffset.x in lPx..rPx && startOffset.y in tPx..bPx -> DragHandle.MOVE
                                                        else -> DragHandle.NONE
                                                    }
                                                },
                                                onDragEnd = { activeHandle = DragHandle.NONE },
                                                onDragCancel = { activeHandle = DragHandle.NONE },
                                                onDrag = { change, dragAmount ->
                                                    if (activeHandle == DragHandle.NONE) return@detectDragGestures
                                                    change.consume()
                                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                                    val dx = dragAmount.x / w
                                                    val dy = dragAmount.y / h
                                                    val lockedRatio = selectedRatioPreset.ratio
                                                    val imgRatio = bmp.width.toFloat() / bmp.height.toFloat()

                                                    when (activeHandle) {
                                                        DragHandle.MOVE -> {
                                                            val spanW = cropRight - cropLeft
                                                            val spanH = cropBottom - cropTop
                                                            val nextL = (cropLeft + dx).coerceIn(0f, 1f - spanW)
                                                            val nextT = (cropTop + dy).coerceIn(0f, 1f - spanH)
                                                            cropLeft = nextL
                                                            cropTop = nextT
                                                            cropRight = nextL + spanW
                                                            cropBottom = nextT + spanH
                                                        }

                                                        DragHandle.TOP_LEFT -> {
                                                            var nextL = (cropLeft + dx).coerceIn(0f, cropRight - minSpan)
                                                            var nextT = (cropTop + dy).coerceIn(0f, cropBottom - minSpan)
                                                            if (lockedRatio != null) {
                                                                val desiredNormH = ((cropRight - nextL) * imgRatio / lockedRatio)
                                                                if (cropBottom - desiredNormH >= 0f && desiredNormH >= minSpan) {
                                                                    nextT = cropBottom - desiredNormH
                                                                } else {
                                                                    val clampedH = (cropBottom - nextT).coerceAtLeast(minSpan)
                                                                    val desiredNormW = clampedH * lockedRatio / imgRatio
                                                                    if (cropRight - desiredNormW >= 0f && desiredNormW >= minSpan) {
                                                                        nextL = cropRight - desiredNormW
                                                                    } else {
                                                                        return@detectDragGestures
                                                                    }
                                                                }
                                                            }
                                                            cropLeft = nextL
                                                            cropTop = nextT
                                                        }

                                                        DragHandle.TOP_RIGHT -> {
                                                            var nextR = (cropRight + dx).coerceIn(cropLeft + minSpan, 1f)
                                                            var nextT = (cropTop + dy).coerceIn(0f, cropBottom - minSpan)
                                                            if (lockedRatio != null) {
                                                                val desiredNormH = ((nextR - cropLeft) * imgRatio / lockedRatio)
                                                                if (cropBottom - desiredNormH >= 0f && desiredNormH >= minSpan) {
                                                                    nextT = cropBottom - desiredNormH
                                                                } else {
                                                                    val clampedH = (cropBottom - nextT).coerceAtLeast(minSpan)
                                                                    val desiredNormW = clampedH * lockedRatio / imgRatio
                                                                    if (cropLeft + desiredNormW <= 1f && desiredNormW >= minSpan) {
                                                                        nextR = cropLeft + desiredNormW
                                                                    } else {
                                                                        return@detectDragGestures
                                                                    }
                                                                }
                                                            }
                                                            cropRight = nextR
                                                            cropTop = nextT
                                                        }

                                                        DragHandle.BOTTOM_LEFT -> {
                                                            var nextL = (cropLeft + dx).coerceIn(0f, cropRight - minSpan)
                                                            var nextB = (cropBottom + dy).coerceIn(cropTop + minSpan, 1f)
                                                            if (lockedRatio != null) {
                                                                val desiredNormH = ((cropRight - nextL) * imgRatio / lockedRatio)
                                                                if (cropTop + desiredNormH <= 1f && desiredNormH >= minSpan) {
                                                                    nextB = cropTop + desiredNormH
                                                                } else {
                                                                    val clampedH = (nextB - cropTop).coerceAtLeast(minSpan)
                                                                    val desiredNormW = clampedH * lockedRatio / imgRatio
                                                                    if (cropRight - desiredNormW >= 0f && desiredNormW >= minSpan) {
                                                                        nextL = cropRight - desiredNormW
                                                                    } else {
                                                                        return@detectDragGestures
                                                                    }
                                                                }
                                                            }
                                                            cropLeft = nextL
                                                            cropBottom = nextB
                                                        }

                                                        DragHandle.BOTTOM_RIGHT -> {
                                                            var nextR = (cropRight + dx).coerceIn(cropLeft + minSpan, 1f)
                                                            var nextB = (cropBottom + dy).coerceIn(cropTop + minSpan, 1f)
                                                            if (lockedRatio != null) {
                                                                val desiredNormH = ((nextR - cropLeft) * imgRatio / lockedRatio)
                                                                if (cropTop + desiredNormH <= 1f && desiredNormH >= minSpan) {
                                                                    nextB = cropTop + desiredNormH
                                                                } else {
                                                                    val clampedH = (nextB - cropTop).coerceAtLeast(minSpan)
                                                                    val desiredNormW = clampedH * lockedRatio / imgRatio
                                                                    if (cropLeft + desiredNormW <= 1f && desiredNormW >= minSpan) {
                                                                        nextR = cropLeft + desiredNormW
                                                                    } else {
                                                                        return@detectDragGestures
                                                                    }
                                                                }
                                                            }
                                                            cropRight = nextR
                                                            cropBottom = nextB
                                                        }

                                                        DragHandle.NONE -> Unit
                                                    }
                                                }
                                            )
                                        }
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Pratinjau foto utuh",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                        val w = size.width
                                        val h = size.height
                                        val l = cropLeft * w
                                        val t = cropTop * h
                                        val r = cropRight * w
                                        val b = cropBottom * h
                                        val scrim = Color.Black.copy(alpha = 0.56f)

                                        // Dimmed regions strictly outside the active crop rectangle
                                        if (t > 0f) drawRect(scrim, Offset.Zero, Size(w, t))
                                        if (b < h) drawRect(scrim, Offset(0f, b), Size(w, h - b))
                                        if (l > 0f) drawRect(scrim, Offset(0f, t), Size(l, b - t))
                                        if (r < w) drawRect(scrim, Offset(r, t), Size(w - r, b - t))

                                        val cropW = (r - l).coerceAtLeast(1f)
                                        val cropH = (b - t).coerceAtLeast(1f)

                                        // Rule-of-thirds grid inside crop frame
                                        val gridColor = Color.White.copy(alpha = 0.32f)
                                        drawLine(gridColor, Offset(l + cropW / 3f, t), Offset(l + cropW / 3f, b), strokeWidth = 1f)
                                        drawLine(gridColor, Offset(l + cropW * 2f / 3f, t), Offset(l + cropW * 2f / 3f, b), strokeWidth = 1f)
                                        drawLine(gridColor, Offset(l, t + cropH / 3f), Offset(r, t + cropH / 3f), strokeWidth = 1f)
                                        drawLine(gridColor, Offset(l, t + cropH * 2f / 3f), Offset(r, t + cropH * 2f / 3f), strokeWidth = 1f)

                                        // Crisp crop frame border
                                        drawRect(
                                            color = Color.White,
                                            topLeft = Offset(l, t),
                                            size = Size(cropW, cropH),
                                            style = Stroke(width = 3f)
                                        )

                                        // Tactile corner handles
                                        val handleRadius = 11f
                                        listOf(
                                            Offset(l, t),
                                            Offset(r, t),
                                            Offset(l, b),
                                            Offset(r, b)
                                        ).forEach { corner ->
                                            drawCircle(color = primaryColor, radius = handleRadius + 2f, center = corner)
                                            drawCircle(color = Color.White, radius = handleRadius - 2f, center = corner)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Aspect ratio preset chips
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.AspectRatio, contentDescription = null, modifier = Modifier.size(16.dp), tint = primaryColor)
                        Text("Rasio Potong (Crop)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CropRatioPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = selectedRatioPreset == preset,
                                onClick = { applyCropPreset(preset, rotatedBitmap) },
                                label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Resize width presets
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.PhotoSizeSelectLarge, contentDescription = null, modifier = Modifier.size(16.dp), tint = primaryColor)
                        Text("Resolusi Resize Output", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { (px, label) ->
                            FilterChip(
                                selected = targetWidthPx == px,
                                onClick = { targetWidthPx = px },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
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
                            rotationSteps = (rotationSteps + 1) % 4
                            val nextBmp = rotatedBitmap?.let {
                                val m = Matrix().apply { postRotate(90f) }
                                Bitmap.createBitmap(it, 0, 0, it.width, it.height, m, true)
                            }
                            applyCropPreset(selectedRatioPreset, nextBmp)
                        },
                        enabled = rotatedBitmap != null && !isSaving,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Putar 90°")
                    }
                    OutlinedButton(
                        onClick = {
                            rotationSteps = 0
                            applyCropPreset(CropRatioPreset.ORIGINAL, baseBitmap)
                        },
                        enabled = baseBitmap != null && !isSaving,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset Utuh")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            val bmp = rotatedBitmap ?: return@Button
                            isSaving = true
                            scope.launch {
                                val encodedDataUri = withContext(Dispatchers.IO) {
                                    renderNormalizedCropToBase64Uri(
                                        bitmap = bmp,
                                        cropLeft = cropLeft,
                                        cropTop = cropTop,
                                        cropRight = cropRight,
                                        cropBottom = cropBottom,
                                        targetWidthPx = targetWidthPx,
                                        maxBase64Chars = maxBase64Chars
                                    )
                                }
                                isSaving = false
                                if (encodedDataUri != null) {
                                    onApply(encodedDataUri)
                                } else {
                                    loadError = "Gagal memproses hasil foto. Silakan coba gambar lain."
                                }
                            }
                        },
                        enabled = rotatedBitmap != null && !isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("apply_photo_crop_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Menyimpan...")
                        } else {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Terapkan Foto")
                        }
                    }
                }
            }
        }
    }
}

private fun ensureSoftwareArgb8888(src: Bitmap): Bitmap {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        (src.config == Bitmap.Config.HARDWARE || src.config != Bitmap.Config.ARGB_8888)
    ) {
        src.copy(Bitmap.Config.ARGB_8888, false) ?: src
    } else if (src.config == null) {
        src.copy(Bitmap.Config.ARGB_8888, false) ?: src
    } else {
        src
    }
}

private fun decodeSampledOrientedBitmap(context: Context, sourceModel: Any, maxDim: Int): Bitmap? {
    return runCatching {
        when (sourceModel) {
            is Bitmap -> ensureSoftwareArgb8888(sourceModel)
            is ByteArray -> decodeBitmapBytes(sourceModel, maxDim)
            is DataUriModel -> {
                val bytes = Base64.decode(sourceModel.base64Payload, Base64.DEFAULT)
                decodeBitmapBytes(bytes, maxDim)
            }
            is Uri -> decodeBitmapFromUri(context, sourceModel, maxDim)
            is File -> decodeBitmapFromUri(context, Uri.fromFile(sourceModel), maxDim)
            is String -> {
                val clean = sourceModel.trim()
                if (clean.startsWith("data:image", ignoreCase = true)) {
                    val b64 = clean.substringAfter("base64,", "")
                    if (b64.isBlank()) return null
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    decodeBitmapBytes(bytes, maxDim)
                } else if (clean.startsWith("content://", ignoreCase = true) || clean.startsWith("file://", ignoreCase = true)) {
                    decodeBitmapFromUri(context, Uri.parse(clean), maxDim)
                } else {
                    val file = File(clean)
                    if (file.exists()) {
                        decodeBitmapFromUri(context, Uri.fromFile(file), maxDim)
                    } else {
                        null
                    }
                }
            }
            else -> null
        }
    }.getOrNull()
}

private fun decodeBitmapBytes(bytes: ByteArray, maxDim: Int): Bitmap? {
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
    val origW = boundsOpts.outWidth
    val origH = boundsOpts.outHeight
    if (origW <= 0 || origH <= 0) return null
    var sampleSize = 1
    while (origW / sampleSize > maxDim * 2 || origH / sampleSize > maxDim * 2) {
        sampleSize *= 2
    }
    val decoded = BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
    ) ?: return null
    return ensureSoftwareArgb8888(decoded)
}

private fun decodeBitmapFromUri(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val decodedViaImageDecoder = runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                if (w > 0 && h > 0 && max(w, h) > maxDim) {
                    val scale = maxDim.toFloat() / max(w, h).toFloat()
                    decoder.setTargetSize(
                        (w * scale).roundToInt().coerceAtLeast(1),
                        (h * scale).roundToInt().coerceAtLeast(1)
                    )
                }
            }
        }.getOrNull()
        if (decodedViaImageDecoder != null) {
            return ensureSoftwareArgb8888(decodedViaImageDecoder)
        }
    }

    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, boundsOpts)
    }
    val origW = boundsOpts.outWidth
    val origH = boundsOpts.outHeight
    if (origW <= 0 || origH <= 0) return null

    var sampleSize = 1
    while (origW / sampleSize > maxDim * 2 || origH / sampleSize > maxDim * 2) {
        sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
    } ?: return null

    val orientation = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    val exifMatrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> exifMatrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> exifMatrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> exifMatrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> exifMatrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> exifMatrix.postScale(1f, -1f)
    }
    val oriented = if (exifMatrix.isIdentity) {
        raw
    } else {
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, exifMatrix, true)
    }
    return ensureSoftwareArgb8888(oriented)
}

private fun renderNormalizedCropToBase64Uri(
    bitmap: Bitmap,
    cropLeft: Float,
    cropTop: Float,
    cropRight: Float,
    cropBottom: Float,
    targetWidthPx: Int,
    maxBase64Chars: Int
): String? {
    return runCatching {
        val safeBmp = ensureSoftwareArgb8888(bitmap)
        val bmpW = safeBmp.width.coerceAtLeast(1)
        val bmpH = safeBmp.height.coerceAtLeast(1)

        val l = min(cropLeft, cropRight - 0.05f).coerceIn(0f, 0.95f)
        val t = min(cropTop, cropBottom - 0.05f).coerceIn(0f, 0.95f)
        val r = max(cropRight, l + 0.05f).coerceIn(0.05f, 1f)
        val b = max(cropBottom, t + 0.05f).coerceIn(0.05f, 1f)

        val srcX = (l * bmpW).roundToInt().coerceIn(0, bmpW - 1)
        val srcY = (t * bmpH).roundToInt().coerceIn(0, bmpH - 1)
        val srcW = ((r - l) * bmpW).roundToInt().coerceIn(1, bmpW - srcX)
        val srcH = ((b - t) * bmpH).roundToInt().coerceIn(1, bmpH - srcY)

        val croppedAspect = srcW.toFloat() / srcH.toFloat()
        var currentLongestOrWidth = targetWidthPx.coerceAtLeast(160)
        var encodedUri: String? = null

        while (currentLongestOrWidth >= 128 && encodedUri == null) {
            val outW: Int
            val outH: Int
            if (croppedAspect >= 1f) {
                outW = currentLongestOrWidth
                outH = (outW / croppedAspect).roundToInt().coerceAtLeast(64)
            } else {
                outH = currentLongestOrWidth
                outW = (outH * croppedAspect).roundToInt().coerceAtLeast(64)
            }

            val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(outBitmap)
            // White base canvas prevents alpha-transparent PNGs from rendering black
            canvas.drawColor(android.graphics.Color.WHITE)

            val srcRect = Rect(srcX, srcY, srcX + srcW, srcY + srcH)
            val dstRect = Rect(0, 0, outW, outH)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            canvas.drawBitmap(safeBmp, srcRect, dstRect, paint)

            for (quality in listOf(92, 86, 80, 72, 64)) {
                val baos = ByteArrayOutputStream()
                outBitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                val candidate = "data:image/jpeg;base64,$b64"
                if (candidate.length <= maxBase64Chars) {
                    encodedUri = candidate
                    break
                }
            }
            outBitmap.recycle()
            if (encodedUri == null) {
                currentLongestOrWidth = (currentLongestOrWidth * 0.84f).roundToInt()
            }
        }
        encodedUri
    }.getOrNull()
}
