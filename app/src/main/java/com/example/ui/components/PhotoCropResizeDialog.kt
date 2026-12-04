package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

private val SQUARE_RESIZE_PRESETS = listOf(
    384 to "384 px",
    512 to "512 px HD",
    768 to "768 px FHD"
)

private val WIDE_16_9_RESIZE_PRESETS = listOf(
    960 to "960×540",
    1280 to "1280×720 HD",
    1600 to "1600×900 FHD"
)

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
    val safeRatio = aspectRatio.coerceIn(0.5f, 2.5f)
    val isWideBanner = safeRatio > 1.2f
    val presets = if (isWideBanner) WIDE_16_9_RESIZE_PRESETS else SQUARE_RESIZE_PRESETS

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val primaryColor = MaterialTheme.colorScheme.primary

    var baseBitmap by remember(sourceModel) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(sourceModel) { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    var rotationSteps by remember { mutableIntStateOf(0) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var previewWidthPx by remember { mutableIntStateOf(0) }
    var previewHeightPx by remember { mutableIntStateOf(0) }
    var targetWidthPx by remember(isWideBanner) { mutableIntStateOf(if (isWideBanner) 1280 else 512) }

    LaunchedEffect(sourceModel) {
        loadError = null
        baseBitmap = withContext(Dispatchers.IO) {
            decodeSampledOrientedBitmap(context, sourceModel, maxDim = 2400)
        }
        if (baseBitmap == null) {
            loadError = "Gagal memuat gambar dari perangkat."
        }
    }

    val rotatedBitmap = remember(baseBitmap, rotationSteps) {
        val src = baseBitmap ?: return@remember null
        if (rotationSteps % 4 == 0) {
            src
        } else {
            val matrix = Matrix().apply { postRotate((rotationSteps % 4) * 90f) }
            Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        }
    }

    fun clampOffset(dx: Float, dy: Float, currentZoom: Float): Pair<Float, Float> {
        val bmp = rotatedBitmap ?: return 0f to 0f
        if (previewWidthPx <= 0 || previewHeightPx <= 0) return 0f to 0f
        val baseScale = max(previewWidthPx.toFloat() / bmp.width, previewHeightPx.toFloat() / bmp.height)
        val totalScale = baseScale * currentZoom
        val maxX = ((bmp.width * totalScale - previewWidthPx) / 2f).coerceAtLeast(0f)
        val maxY = ((bmp.height * totalScale - previewHeightPx) / 2f).coerceAtLeast(0f)
        return dx.coerceIn(-maxX, maxX) to dy.coerceIn(-maxY, maxY)
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (isWideBanner) {
                        "Rasio 16:9 (Banner Lebar) • Geser dan atur zoom agar banner terlihat proporsional."
                    } else {
                        "Rasio 1:1 (Persegi) • Geser foto untuk mengatur posisi, atur zoom, dan pilih resolusi."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, primaryColor.copy(alpha = 0.6f)),
                    color = Color.Black,
                    modifier = Modifier
                        .fillMaxWidth(if (isWideBanner) 1f else 0.86f)
                        .aspectRatio(safeRatio)
                        .clip(RoundedCornerShape(14.dp))
                        .onSizeChanged { size ->
                            previewWidthPx = size.width
                            previewHeightPx = size.height
                            val (cx, cy) = clampOffset(offsetX, offsetY, zoom)
                            offsetX = cx
                            offsetY = cy
                        }
                ) {
                    val bmp = rotatedBitmap
                    when {
                        loadError != null -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = loadError.orEmpty(),
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }

                        bmp == null -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color.White)
                            }
                        }

                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(bmp, zoom, previewWidthPx, previewHeightPx) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            val (nx, ny) = clampOffset(
                                                offsetX + dragAmount.x,
                                                offsetY + dragAmount.y,
                                                zoom
                                            )
                                            offsetX = nx
                                            offsetY = ny
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Pratinjau edit foto",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer(
                                            scaleX = zoom,
                                            scaleY = zoom,
                                            translationX = offsetX,
                                            translationY = offsetY
                                        )
                                )
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val thirdW = size.width / 3f
                                    val thirdH = size.height / 3f
                                    val gridColor = Color.White.copy(alpha = 0.28f)
                                    drawLine(gridColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 1f)
                                    drawLine(gridColor, Offset(thirdW * 2, 0f), Offset(thirdW * 2, size.height), strokeWidth = 1f)
                                    drawLine(gridColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 1f)
                                    drawLine(gridColor, Offset(0f, thirdH * 2), Offset(size.width, thirdH * 2), strokeWidth = 1f)
                                    if (!isWideBanner) {
                                        drawCircle(
                                            color = Color.White.copy(alpha = 0.65f),
                                            radius = size.minDimension * 0.46f,
                                            style = Stroke(width = 2f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.ZoomIn, contentDescription = null, modifier = Modifier.size(16.dp), tint = primaryColor)
                            Text("Zoom / Crop", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Text("${(zoom * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = primaryColor, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = zoom,
                        onValueChange = { newZoom ->
                            zoom = newZoom
                            val (cx, cy) = clampOffset(offsetX, offsetY, newZoom)
                            offsetX = cx
                            offsetY = cy
                        },
                        valueRange = 1f..3f
                    )
                }

                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.PhotoSizeSelectLarge, contentDescription = null, modifier = Modifier.size(16.dp), tint = primaryColor)
                        Text("Ukuran Resize Output", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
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
                            offsetX = 0f
                            offsetY = 0f
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Putar 90°")
                    }
                    OutlinedButton(
                        onClick = {
                            rotationSteps = 0
                            zoom = 1f
                            offsetX = 0f
                            offsetY = 0f
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bmp = rotatedBitmap ?: return@Button
                    val vw = previewWidthPx.coerceAtLeast(240)
                    val vh = previewHeightPx.coerceAtLeast((vw / safeRatio).roundToInt())
                    isSaving = true
                    scope.launch {
                        val encodedDataUri = withContext(Dispatchers.IO) {
                            renderCroppedBitmapToBase64Uri(
                                bitmap = bmp,
                                previewWidthPx = vw,
                                previewHeightPx = vh,
                                zoom = zoom,
                                offsetX = offsetX,
                                offsetY = offsetY,
                                targetWidthPx = targetWidthPx,
                                aspectRatio = safeRatio,
                                maxBase64Chars = maxBase64Chars
                            )
                        }
                        isSaving = false
                        if (encodedDataUri != null) {
                            onApply(encodedDataUri)
                        } else {
                            loadError = "Gagal memproses hasil foto."
                        }
                    }
                },
                enabled = rotatedBitmap != null && !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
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
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Batal")
            }
        }
    )
}

private fun decodeSampledOrientedBitmap(context: Context, sourceModel: Any, maxDim: Int): Bitmap? {
    return runCatching {
        when (sourceModel) {
            is Bitmap -> sourceModel
            is ByteArray -> decodeBitmapBytes(sourceModel, maxDim)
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
    return BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sampleSize }
    )
}

private fun decodeBitmapFromUri(context: Context, uri: Uri, maxDim: Int): Bitmap? {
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

    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
    } ?: return null

    val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
        ExifInterface(stream).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    } ?: ExifInterface.ORIENTATION_NORMAL

    val exifMatrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> exifMatrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> exifMatrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> exifMatrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> exifMatrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> exifMatrix.postScale(1f, -1f)
    }
    return if (exifMatrix.isIdentity) {
        raw
    } else {
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, exifMatrix, true)
    }
}

private fun renderCroppedBitmapToBase64Uri(
    bitmap: Bitmap,
    previewWidthPx: Int,
    previewHeightPx: Int,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    targetWidthPx: Int,
    aspectRatio: Float,
    maxBase64Chars: Int
): String? {
    return runCatching {
        var currentWidth = targetWidthPx
        var encodedUri: String? = null

        while (currentWidth >= 128 && encodedUri == null) {
            val outW = currentWidth
            val outH = (currentWidth / aspectRatio).roundToInt().coerceAtLeast(100)
            val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(outBitmap)
            val baseScale = max(previewWidthPx.toFloat() / bitmap.width, previewHeightPx.toFloat() / bitmap.height)
            val totalScale = baseScale * zoom
            val ratio = outW.toFloat() / previewWidthPx.toFloat()

            val matrix = Matrix().apply {
                postTranslate(-bitmap.width / 2f, -bitmap.height / 2f)
                postScale(totalScale * ratio, totalScale * ratio)
                postTranslate((outW / 2f) + offsetX * ratio, (outH / 2f) + offsetY * ratio)
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            canvas.drawBitmap(bitmap, matrix, paint)

            val compressFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }

            for (quality in listOf(92, 86, 80, 72, 64)) {
                val baos = ByteArrayOutputStream()
                outBitmap.compress(compressFormat, quality, baos)
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                val candidate = "data:image/webp;base64,$b64"
                if (candidate.length <= maxBase64Chars) {
                    encodedUri = candidate
                    break
                }
            }
            outBitmap.recycle()
            if (encodedUri == null) {
                currentWidth = (currentWidth * 0.85f).roundToInt()
            }
        }
        encodedUri
    }.getOrNull()
}
