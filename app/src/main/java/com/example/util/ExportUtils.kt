package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.model.AppRole
import com.example.data.model.ScoutMember
import com.example.data.model.StaffAccount
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader

object ExportUtils {

    fun writePdfReport(
        context: Context,
        uri: Uri,
        title: String,
        subtitle: String,
        headers: List<String>,
        rows: List<List<String>>
    ): Result<Unit> = runCatching {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val lineHeight = 20f
        val maxRowsPerPage = 28

        val titlePaint = Paint().apply {
            color = Color.rgb(183, 28, 28)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(87, 83, 78)
            textSize = 10.5f
        }
        val headerBgPaint = Paint().apply {
            color = Color.rgb(183, 28, 28)
        }
        val headerTextPaint = Paint().apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellPaint = Paint().apply {
            color = Color.rgb(28, 25, 23)
            textSize = 9f
        }
        val zebraPaint = Paint().apply {
            color = Color.rgb(251, 246, 238)
        }
        val dividerPaint = Paint().apply {
            color = Color.rgb(214, 204, 190)
            strokeWidth = 1f
        }

        val chunks = if (rows.isEmpty()) listOf(emptyList()) else rows.chunked(maxRowsPerPage)
        val colCount = headers.size.coerceAtLeast(1)
        val usableWidth = pageWidth - margin * 2
        val colWidth = usableWidth / colCount

        chunks.forEachIndexed { pageIndex, pageRows ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas

            canvas.drawText("Baristama • SDN Kencana Indah 02", margin, 40f, subtitlePaint)
            canvas.drawText(title, margin, 62f, titlePaint)
            canvas.drawText(subtitle, margin, 78f, subtitlePaint)
            canvas.drawLine(margin, 88f, pageWidth - margin, 88f, dividerPaint)

            var y = 104f
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, headerBgPaint)
            headers.forEachIndexed { colIdx, header ->
                val text = header.take(18)
                canvas.drawText(text, margin + colIdx * colWidth + 4f, y + 15f, headerTextPaint)
            }
            y += 24f

            pageRows.forEachIndexed { rIdx, row ->
                if (rIdx % 2 == 1) {
                    canvas.drawRect(margin, y, pageWidth - margin, y + lineHeight, zebraPaint)
                }
                row.forEachIndexed { colIdx, value ->
                    val clipped = value.replace("\n", " ").take(22)
                    canvas.drawText(clipped, margin + colIdx * colWidth + 4f, y + 14f, cellPaint)
                }
                canvas.drawLine(margin, y + lineHeight, pageWidth - margin, y + lineHeight, dividerPaint)
                y += lineHeight
            }

            canvas.drawText(
                "Gudep 22.119-22.120 • Kwarran Rancaekek • Halaman ${pageIndex + 1}/${chunks.size}",
                margin,
                pageHeight - 24f,
                subtitlePaint
            )
            pdf.finishPage(page)
        }

        context.contentResolver.openOutputStream(uri)?.use { out ->
            pdf.writeTo(out)
        } ?: error("Tidak dapat membuka berkas tujuan PDF")
        pdf.close()
    }

    fun writeStudentPinPdfReport(
        context: Context,
        uri: Uri,
        appName: String,
        schoolName: String,
        gudepNumber: String,
        accounts: List<StaffAccount>,
        members: List<ScoutMember>
    ): Result<Unit> = runCatching {
        val pdf = createStudentPinPdfDocument(
            appName = appName,
            schoolName = schoolName,
            gudepNumber = gudepNumber,
            accounts = accounts,
            members = members
        )
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                pdf.writeTo(out)
            } ?: error("Tidak dapat membuka berkas tujuan PDF")
        } finally {
            pdf.close()
        }
    }

    fun shareStudentPinPdf(
        context: Context,
        appName: String,
        schoolName: String,
        gudepNumber: String,
        accounts: List<StaffAccount>,
        members: List<ScoutMember>
    ): Result<Unit> = runCatching {
        val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val safeName = appName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "Baristama" }
        val targetFile = File(sharedDir, "Akun_PIN_Siswa_${safeName}.pdf")
        val pdf = createStudentPinPdfDocument(
            appName = appName,
            schoolName = schoolName,
            gudepNumber = gudepNumber,
            accounts = accounts,
            members = members
        )
        try {
            FileOutputStream(targetFile).use { fos -> pdf.writeTo(fos) }
        } finally {
            pdf.close()
        }

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, "Daftar Akun Login (Username & PIN) - $appName")
            putExtra(
                Intent.EXTRA_TEXT,
                "Berikut daftar Username & PIN login siswa aplikasi $appName ($schoolName • Gudep $gudepNumber)."
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Bagikan Daftar PIN Siswa (PDF)").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun createStudentPinPdfDocument(
        appName: String,
        schoolName: String,
        gudepNumber: String,
        accounts: List<StaffAccount>,
        members: List<ScoutMember>
    ): PdfDocument {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 32f
        val rowHeight = 24f
        val maxRowsPerPage = 23

        val memberById = members.associateBy { it.id }
        val sortedAccounts = accounts.sortedWith(
            compareBy<StaffAccount>(
                { if (it.appRole == AppRole.ANGGOTA) 0 else 1 },
                { it.fullName.lowercase() }
            )
        )

        val bannerPaint = Paint().apply { color = Color.rgb(183, 28, 28) }
        val headerBannerTitlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerBannerSubPaint = Paint().apply {
            color = Color.rgb(255, 240, 220)
            textSize = 10.5f
        }
        val metaPaint = Paint().apply {
            color = Color.rgb(87, 83, 78)
            textSize = 10f
        }
        val tableHeaderBgPaint = Paint().apply { color = Color.rgb(183, 28, 28) }
        val tableHeaderTextPaint = Paint().apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellPaint = Paint().apply {
            color = Color.rgb(28, 25, 23)
            textSize = 9.5f
        }
        val monoBoldPaint = Paint().apply {
            color = Color.rgb(153, 27, 27)
            textSize = 10f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val usernamePaint = Paint().apply {
            color = Color.rgb(30, 58, 138)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val zebraPaint = Paint().apply { color = Color.rgb(251, 246, 238) }
        val dividerPaint = Paint().apply {
            color = Color.rgb(214, 204, 190)
            strokeWidth = 1f
        }
        val notePaint = Paint().apply {
            color = Color.rgb(68, 64, 60)
            textSize = 9f
        }

        // Total usable width = 595 - 64 = 531f
        val colNoX = margin
        val colNameX = colNoX + 26f
        val colUserX = colNameX + 148f
        val colPinX = colUserX + 114f
        val colGroupX = colPinX + 64f
        val colStatusX = colGroupX + 118f

        val chunks = if (sortedAccounts.isEmpty()) listOf(emptyList()) else sortedAccounts.chunked(maxRowsPerPage)
        val printDate = DateUtils.todayDdMmYyyy()

        chunks.forEachIndexed { pageIndex, pageItems ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 84f, bannerPaint)
            canvas.drawText(
                "DAFTAR USERNAME & PIN LOGIN SISWA • ${appName.uppercase()}",
                margin,
                34f,
                headerBannerTitlePaint
            )
            canvas.drawText(
                "$schoolName • Gudep $gudepNumber • Dicetak: $printDate",
                margin,
                56f,
                headerBannerSubPaint
            )
            canvas.drawText(
                "Total Akun: ${sortedAccounts.size} • Halaman ${pageIndex + 1} dari ${chunks.size}",
                margin,
                73f,
                headerBannerSubPaint
            )

            canvas.drawText(
                "Cara Masuk: Buka aplikasi $appName -> Masuk Anggota -> Isi Username (tanpa @) & PIN -> Ketuk Masuk.",
                margin,
                104f,
                metaPaint
            )

            var y = 118f
            canvas.drawRect(margin, y, pageWidth - margin, y + 24f, tableHeaderBgPaint)
            canvas.drawText("No", colNoX + 4f, y + 16f, tableHeaderTextPaint)
            canvas.drawText("Nama Lengkap", colNameX + 4f, y + 16f, tableHeaderTextPaint)
            canvas.drawText("Username", colUserX + 4f, y + 16f, tableHeaderTextPaint)
            canvas.drawText("PIN", colPinX + 4f, y + 16f, tableHeaderTextPaint)
            canvas.drawText("Regu / Kelas", colGroupX + 4f, y + 16f, tableHeaderTextPaint)
            canvas.drawText("Status", colStatusX + 4f, y + 16f, tableHeaderTextPaint)
            y += 24f

            if (pageItems.isEmpty()) {
                canvas.drawText(
                    "Belum ada data akun Username & PIN siswa.",
                    margin + 8f,
                    y + 22f,
                    metaPaint
                )
            } else {
                val baseIndex = pageIndex * maxRowsPerPage
                pageItems.forEachIndexed { idx, acc ->
                    if (idx % 2 == 1) {
                        canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, zebraPaint)
                    }
                    val linkedMember = memberById[acc.linkedMemberId]
                    val groupLabel = when {
                        linkedMember != null -> "${linkedMember.regu} (${linkedMember.className})"
                        acc.appRole == AppRole.PEMBINA -> "Pembina Gudep"
                        acc.appRole == AppRole.ADMIN -> "Admin Gudep"
                        else -> "Anggota"
                    }
                    val statusLabel = if (acc.active) "Aktif" else "Nonaktif"
                    val cleanUsername = acc.username.trim().removePrefix("@")

                    canvas.drawText("${baseIndex + idx + 1}", colNoX + 4f, y + 16f, cellPaint)
                    canvas.drawText(acc.fullName.take(24), colNameX + 4f, y + 16f, cellPaint)
                    canvas.drawText(cleanUsername.take(16), colUserX + 4f, y + 16f, usernamePaint)
                    canvas.drawText(acc.pinCode.take(10), colPinX + 4f, y + 16f, monoBoldPaint)
                    canvas.drawText(groupLabel.take(20), colGroupX + 4f, y + 16f, cellPaint)
                    canvas.drawText(statusLabel, colStatusX + 4f, y + 16f, cellPaint)

                    canvas.drawLine(margin, y + rowHeight, pageWidth - margin, y + rowHeight, dividerPaint)
                    y += rowHeight
                }
            }

            canvas.drawText(
                "Simpan rahasia PIN masing-masing • $appName ($schoolName)",
                margin,
                pageHeight - 24f,
                notePaint
            )
            pdf.finishPage(page)
        }
        return pdf
    }

    fun writeAttendanceQrPosterPdf(
        context: Context,
        uri: Uri,
        appName: String,
        schoolName: String,
        gudepNumber: String,
        kwarranName: String,
        sessionTitle: String,
        sessionDate: String,
        sessionFilterLabel: String,
        sessionCode: String,
        qrContent: String
    ): Result<Unit> = runCatching {
        val pdf = createAttendanceQrPosterPdfDocument(
            appName = appName,
            schoolName = schoolName,
            gudepNumber = gudepNumber,
            kwarranName = kwarranName,
            sessionTitle = sessionTitle,
            sessionDate = sessionDate,
            sessionFilterLabel = sessionFilterLabel,
            sessionCode = sessionCode,
            qrContent = qrContent
        )
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                pdf.writeTo(out)
            } ?: error("Tidak dapat membuka berkas tujuan PDF")
        } finally {
            pdf.close()
        }
    }

    fun printAttendanceQrPoster(
        context: Context,
        appName: String,
        schoolName: String,
        gudepNumber: String,
        kwarranName: String,
        sessionTitle: String,
        sessionDate: String,
        sessionFilterLabel: String,
        sessionCode: String,
        qrContent: String
    ): Result<Unit> = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("Layanan cetak Android tidak tersedia di perangkat ini.")
        val tempPdf = File(context.cacheDir, "qr_presensi_print_${System.currentTimeMillis()}.pdf")
        val pdf = createAttendanceQrPosterPdfDocument(
            appName = appName,
            schoolName = schoolName,
            gudepNumber = gudepNumber,
            kwarranName = kwarranName,
            sessionTitle = sessionTitle,
            sessionDate = sessionDate,
            sessionFilterLabel = sessionFilterLabel,
            sessionCode = sessionCode,
            qrContent = qrContent
        )
        try {
            FileOutputStream(tempPdf).use { fos -> pdf.writeTo(fos) }
        } finally {
            pdf.close()
        }

        val jobName = "QR Presensi - $sessionTitle"
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("qr_presensi_$sessionCode.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onWriteCancelled()
                    return
                }
                try {
                    FileInputStream(tempPdf).use { input ->
                        FileOutputStream(destination?.fileDescriptor ?: error("Output printer kosong")).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.localizedMessage)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    private fun createAttendanceQrPosterPdfDocument(
        appName: String,
        schoolName: String,
        gudepNumber: String,
        kwarranName: String,
        sessionTitle: String,
        sessionDate: String,
        sessionFilterLabel: String,
        sessionCode: String,
        qrContent: String
    ): PdfDocument {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        val centerX = pageWidth / 2f
        val bannerPaint = Paint().apply { color = Color.rgb(183, 28, 28) }
        val cardBorderPaint = Paint().apply {
            color = Color.rgb(214, 204, 190)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val headerTitlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerSubPaint = Paint().apply {
            color = Color.rgb(255, 240, 220)
            textSize = 13f
            textAlign = Paint.Align.CENTER
        }
        val topicPaint = Paint().apply {
            color = Color.rgb(28, 25, 23)
            textSize = 20f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = Paint().apply {
            color = Color.rgb(87, 83, 78)
            textSize = 14f
            textAlign = Paint.Align.CENTER
        }
        val codePaint = Paint().apply {
            color = Color.rgb(183, 28, 28)
            textSize = 15f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val instructionPaint = Paint().apply {
            color = Color.rgb(41, 37, 36)
            textSize = 12.5f
            textAlign = Paint.Align.CENTER
        }

        canvas.drawColor(Color.WHITE)
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 126f, bannerPaint)
        canvas.drawText(appName.uppercase(), centerX, 54f, headerTitlePaint)
        canvas.drawText("$schoolName • Gudep $gudepNumber • Kwarran $kwarranName", centerX, 82f, headerSubPaint)
        canvas.drawText("POSTER QR PRESENSI KEHADIRAN ANGGOTA", centerX, 108f, headerSubPaint)

        canvas.drawText(sessionTitle, centerX, 184f, topicPaint)
        canvas.drawText("Tanggal: $sessionDate  •  Peserta: $sessionFilterLabel", centerX, 212f, metaPaint)

        val qrSize = 320
        val qrLeft = (pageWidth - qrSize) / 2f
        val qrTop = 250f
        canvas.drawRect(qrLeft - 18f, qrTop - 18f, qrLeft + qrSize + 18f, qrTop + qrSize + 18f, cardBorderPaint)

        val qrBitmap = generateQrAndroidBitmap(qrContent, qrSize)
        if (qrBitmap != null) {
            canvas.drawBitmap(qrBitmap, qrLeft, qrTop, null)
            qrBitmap.recycle()
        }

        canvas.drawText("Kode Sesi: $sessionCode", centerX, qrTop + qrSize + 56f, codePaint)
        canvas.drawText("1. Buka aplikasi $appName dan masuk ke akun siswa Anda.", centerX, qrTop + qrSize + 104f, instructionPaint)
        canvas.drawText("2. Pilih menu Scan Presensi lalu arahkan kamera ke QR di atas.", centerX, qrTop + qrSize + 126f, instructionPaint)
        canvas.drawText("3. Kehadiran akan otomatis tercatat ke daftar hadir Pembina.", centerX, qrTop + qrSize + 148f, instructionPaint)

        pdf.finishPage(page)
        return pdf
    }

    fun writeCsvReport(
        context: Context,
        uri: Uri,
        headers: List<String>,
        rows: List<List<String>>
    ): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
            writer.write("\uFEFF")
            writer.write(headers.joinToString(",") { escapeCsv(it) })
            writer.newLine()
            rows.forEach { row ->
                writer.write(row.joinToString(",") { escapeCsv(it) })
                writer.newLine()
            }
        } ?: error("Tidak dapat menulis berkas CSV/Excel")
    }

    fun readCsvMembers(context: Context, uri: Uri): Result<List<List<String>>> = runCatching {
        val result = mutableListOf<List<String>>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            BufferedReader(InputStreamReader(input)).useLines { lines ->
                lines.drop(1).forEach { rawLine ->
                    val line = rawLine.trim()
                    if (line.isNotEmpty()) {
                        result += parseCsvLine(line)
                    }
                }
            }
        } ?: error("Tidak dapat membaca berkas CSV/Excel")
        result
    }

    fun writeTextFile(context: Context, uri: Uri, content: String): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
            writer.write(content)
        } ?: error("Tidak dapat menulis berkas cadangan")
    }

    fun readTextFile(context: Context, uri: Uri): Result<String> = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
            reader.readText()
        } ?: error("Tidak dapat membaca berkas cadangan")
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return "\"$clean\""
    }

    private fun parseCsvLine(line: String): List<String> {
        val cells = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    cells += sb.toString().trim()
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        cells += sb.toString().trim()
        return cells
    }
}
