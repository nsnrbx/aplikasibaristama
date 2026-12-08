package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class ApkInspectInfo(
    val fileName: String,
    val fileSizeBytes: Long,
    val versionCode: Long,
    val versionName: String,
    val packageName: String
)

sealed interface ApkInstallLaunchResult {
    data object Launched : ApkInstallLaunchResult
    data object NeedsUnknownSourcesPermission : ApkInstallLaunchResult
    data class Failed(val message: String) : ApkInstallLaunchResult
}

object ApkUpdateUtils {
    private const val APK_UPDATES_DIR = "apk_updates"
    private const val TEMP_INSPECT_FILE = "inspect_upload.apk"
    const val MAX_APK_BYTES = 90L * 1024L * 1024L // 90 MB limit (~200 chunks of 450 KB)

    fun getUpdatesCacheDir(context: Context): File =
        File(context.cacheDir, APK_UPDATES_DIR).apply { mkdirs() }

    fun getCachedApkFile(context: Context, updateId: String): File {
        val safeId = updateId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "latest" }
        return File(getUpdatesCacheDir(context), "$safeId.apk")
    }

    fun clearOldCachedApks(context: Context, keepUpdateId: String? = null) {
        val dir = getUpdatesCacheDir(context)
        val keepName = keepUpdateId?.trim()?.replace(Regex("[^a-zA-Z0-9_-]"), "_")?.let { "$it.apk" }
        dir.listFiles()?.forEach { f ->
            if (f.name != TEMP_INSPECT_FILE && f.name != keepName) {
                runCatching { f.delete() }
            }
        }
    }

    suspend fun inspectApkUri(context: Context, uri: Uri): Result<ApkInspectInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var resolvedName = "Baristama-update.apk"
            var resolvedSize = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        val n = c.getString(nameIdx)
                        if (!n.isNullOrBlank()) resolvedName = n.trim()
                    }
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                        resolvedSize = c.getLong(sizeIdx)
                    }
                }
            }

            require(resolvedName.lowercase(Locale.US).endsWith(".apk")) {
                "File yang dipilih harus berekstensi .apk"
            }

            val tempFile = File(getUpdatesCacheDir(context), TEMP_INSPECT_FILE)
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        require(total <= MAX_APK_BYTES) {
                            "Ukuran file APK melebihi batas maksimal 90 MB."
                        }
                        output.write(buffer, 0, read)
                    }
                    if (resolvedSize <= 0L) resolvedSize = total
                }
            } ?: error("Tidak dapat membaca file APK dari perangkat.")

            require(resolvedSize > 1024L) { "File APK tidak valid atau terlalu kecil." }

            val pm = context.packageManager
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    tempFile.absolutePath,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(tempFile.absolutePath, 0)
            }

            runCatching { tempFile.delete() }

            val pkgName = pkgInfo?.packageName.orEmpty()
            require(pkgInfo != null && pkgName.isNotBlank()) {
                "File tidak dikenali sebagai paket installer Android (.apk) yang valid."
            }

            val vCode = PackageInfoCompat.getLongVersionCode(pkgInfo).coerceAtLeast(1L)
            val vName = pkgInfo.versionName?.trim().orEmpty().ifBlank { "v$vCode" }

            ApkInspectInfo(
                fileName = resolvedName.take(120),
                fileSizeBytes = resolvedSize,
                versionCode = vCode,
                versionName = vName.take(40),
                packageName = pkgName
            )
        }
    }

    fun installApkFile(context: Context, apkFile: File): ApkInstallLaunchResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return ApkInstallLaunchResult.Failed("File APK belum tersedia di penyimpanan sementara.")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            return ApkInstallLaunchResult.NeedsUnknownSourcesPermission
        }
        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            ApkInstallLaunchResult.Launched
        }.getOrElse { err ->
            ApkInstallLaunchResult.Failed("Gagal membuka installer APK: ${err.localizedMessage ?: "error"}")
        }
    }

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
        }
    }
}
