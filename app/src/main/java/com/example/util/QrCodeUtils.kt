package com.example.util

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.AttendanceSession
import com.example.data.model.BaristamaAppConfig
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import java.util.concurrent.Executors

private const val SESSION_QR_PREFIX = "BARISTAMA_SES|"

data class AttendanceSessionQrPayload(
    val hostUserId: String,
    val sessionId: String,
    val date: String
)

fun buildAttendanceSessionQrPayload(hostUserId: String, session: AttendanceSession): String {
    val safeDate = DateUtils.formatDdMmYyyy(session.date)
    return "${SESSION_QR_PREFIX}${hostUserId.trim()}|${session.id.trim()}|$safeDate"
}

fun parseAttendanceSessionQrPayload(raw: String): AttendanceSessionQrPayload? {
    val clean = raw.trim()
    if (clean.isBlank()) return null
    if (clean.startsWith(SESSION_QR_PREFIX, ignoreCase = true)) {
        val parts = clean.split("|")
        val hostUid = parts.getOrNull(1)?.trim().orEmpty()
        val sessionId = parts.getOrNull(2)?.trim().orEmpty()
        val date = parts.getOrNull(3)?.trim().orEmpty()
        if (sessionId.isBlank()) return null
        return AttendanceSessionQrPayload(hostUserId = hostUid, sessionId = sessionId, date = date)
    }
    if (clean.length >= 3 && !clean.contains(" ") && !clean.startsWith("BARISTAMA:")) {
        return AttendanceSessionQrPayload(hostUserId = "", sessionId = clean, date = DateUtils.todayDdMmYyyy())
    }
    return null
}

fun generateQrImageBitmap(content: String, sizePx: Int = 512): ImageBitmap? {
    if (content.isBlank()) return null
    return try {
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val width = bitMatrix.width
        val height = bitMatrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (bitMatrix[x, y]) 0xFF1C1917.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }.asImageBitmap()
    } catch (e: Exception) {
        Log.w("QrCode", "QR generation failed", e)
        null
    }
}

fun generateQrAndroidBitmap(content: String, sizePx: Int = 512): Bitmap? {
    if (content.isBlank()) return null
    return try {
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val width = bitMatrix.width
        val height = bitMatrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (bitMatrix[x, y]) 0xFF1C1917.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    } catch (e: Exception) {
        Log.w("QrCode", "QR Android Bitmap generation failed", e)
        null
    }
}

@Composable
fun QrBitmapImage(
    content: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val qrBitmap = remember(content) { generateQrImageBitmap(content) }
    if (qrBitmap != null) {
        Image(
            bitmap = qrBitmap,
            contentDescription = contentDescription,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = contentDescription)
        }
    }
}

@Composable
fun AdminPrintableQrDialog(
    appConfig: BaristamaAppConfig,
    session: AttendanceSession,
    qrPayload: String,
    onPrintNow: () -> Unit,
    onExportPdf: () -> Unit,
    onUpdateSessionCode: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    var editingCode by remember(session.id) { mutableStateOf(false) }
    var draftCode by remember(session.id) { mutableStateOf(session.id) }
    val sanitizedDraft = draftCode.trim().filter { it.isLetterOrDigit() || it == '_' || it == '-' }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Poster QR Presensi Latihan") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "${appConfig.appName} • ${appConfig.schoolName}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = primaryColor,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "${session.topic}\nTanggal: ${DateUtils.formatDdMmYyyy(session.date)} • ${session.reguFilter} (${session.classFilter})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    QrBitmapImage(
                        content = qrPayload,
                        contentDescription = "Poster QR Presensi ${session.topic}",
                        modifier = Modifier
                            .size(200.dp)
                            .padding(12.dp)
                    )
                }
                HorizontalDivider()
                Text(
                    text = "Kode Sesi Manual:\n${session.id}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                if (onUpdateSessionCode != null) {
                    if (!editingCode) {
                        OutlinedButton(
                            onClick = {
                                draftCode = session.id
                                editingCode = true
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("edit_qr_session_code_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sunting Kode Sesi Manual")
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = draftCode,
                                onValueChange = { raw ->
                                    draftCode = raw.filter { ch ->
                                        ch.isLetterOrDigit() || ch == '_' || ch == '-'
                                    }.take(40)
                                },
                                label = { Text("Kode Sesi Baru (min. 3 karakter)") },
                                placeholder = { Text("Contoh: LATIHAN-SABTU-1") },
                                supportingText = { Text("Gunakan huruf, angka, '-' atau '_' tanpa spasi.") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("qr_session_code_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextButton(
                                    onClick = { editingCode = false },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Batal")
                                }
                                Button(
                                    onClick = {
                                        onUpdateSessionCode(sanitizedDraft)
                                        editingCode = false
                                    },
                                    enabled = sanitizedDraft.length >= 3 && sanitizedDraft != session.id,
                                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("save_qr_session_code_button")
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Simpan Kode")
                                }
                            }
                        }
                    }
                }
                Text(
                    text = "Tempel poster QR ini agar siswa bisa langsung scan presensi dari HP masing-masing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onExportPdf,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("export_qr_poster_pdf_button")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Simpan PDF")
                }
                Button(
                    onClick = onPrintNow,
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("print_qr_poster_button")
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Cetak")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Tutup")
            }
        }
    )
}

@Composable
fun QrAttendanceScannerDialog(
    onDismiss: () -> Unit,
    onCodeDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var manualCode by remember { mutableStateOf("") }
    var useCamera by remember { mutableStateOf(hasCameraPermission) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        useCamera = granted
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Absensi QR Code Anggota") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (useCamera && hasCameraPermission) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black)
                    ) {
                        CameraQrPreview(
                            onCodeScanned = { code ->
                                onCodeDetected(code)
                            }
                        )
                        Text(
                            text = "Arahkan kamera ke QR Kartu Anggota",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    FilledTonalButton(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Aktifkan Kamera Scanner QR")
                    }
                }

                OutlinedTextField(
                    value = manualCode,
                    onValueChange = { manualCode = it },
                    label = { Text("Atau masukkan NIA / Kode QR") },
                    placeholder = { Text("Contoh: 22119-001 atau BARISTAMA:22119-001") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (manualCode.isNotBlank()) {
                        onCodeDetected(manualCode.trim())
                    }
                },
                enabled = manualCode.isNotBlank()
            ) {
                Text("Tandai Hadir")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )

    DisposableEffect(lifecycleOwner) {
        onDispose { }
    }
}

@Composable
fun CameraQrPreview(
    continuousScan: Boolean = false,
    onCodeScanned: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var alreadyHandled by remember { mutableStateOf(false) }
    var lastScannedCode by remember { mutableStateOf("") }
    var lastScanElapsedMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                try {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val analyzer = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                decodeQrFromImageProxy(imageProxy)?.let { code ->
                                    val now = SystemClock.elapsedRealtime()
                                    if (continuousScan) {
                                        val isDuplicateBurst = code == lastScannedCode && (now - lastScanElapsedMs) < 2500L
                                        if (!isDuplicateBurst) {
                                            lastScannedCode = code
                                            lastScanElapsedMs = now
                                            previewView.post { onCodeScanned(code) }
                                        }
                                    } else if (!alreadyHandled) {
                                        alreadyHandled = true
                                        previewView.post { onCodeScanned(code) }
                                    }
                                }
                                imageProxy.close()
                            }
                        }
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analyzer
                    )
                } catch (e: Exception) {
                    Log.w("QrScanner", "Camera binding failed", e)
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}

private fun decodeQrFromImageProxy(image: ImageProxy): String? {
    val plane = image.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val source = PlanarYUVLuminanceSource(
        bytes,
        image.width,
        image.height,
        0,
        0,
        image.width,
        image.height,
        false
    )
    val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
    return try {
        MultiFormatReader().decode(binaryBitmap).text
    } catch (_: Exception) {
        null
    }
}
