package com.example.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupRecord(
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val createdAtMillis: Long
)

class DatabaseBackupManager(
    private val context: Context,
    private val database: RoyalMoneyDatabase
) {
    private val backupDir: File
        get() = File(context.filesDir, "backups").apply { if (!exists()) mkdirs() }

    private val receiptsDir: File
        get() = File(context.filesDir, "receipts").apply { if (!exists()) mkdirs() }

    private val avatarsDir: File
        get() = File(context.filesDir, "avatars").apply { if (!exists()) mkdirs() }

    companion object {
        private const val MAX_RECEIPT_BYTES = 10L * 1024L * 1024L // 10 MB limit
        private val ALLOWED_MIME_TYPES = setOf(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "application/pdf"
        )
        private val ALLOWED_AVATAR_MIME_TYPES = setOf(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp"
        )
    }

    suspend fun createSnapshotBackup(): BackupRecord = withContext(Dispatchers.IO) {
        val sqliteDb = database.openHelper.writableDatabase
        sqliteDb.query("PRAGMA wal_checkpoint(FULL);").use { cursor ->
            if (cursor.moveToFirst()) {
                // WAL flushed to main database file
            }
        }

        val dbFile = context.getDatabasePath(RoyalMoneyDatabase.DB_NAME)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(backupDir, "royalmoney_backup_$stamp.db")

        if (dbFile.exists()) {
            dbFile.copyTo(outFile, overwrite = true)
        } else {
            outFile.writeBytes(ByteArray(0))
        }

        val sorted = backupDir.listFiles { f -> f.isFile && f.name.endsWith(".db") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        sorted.drop(10).forEach { it.delete() }

        BackupRecord(
            fileName = outFile.name,
            filePath = outFile.absolutePath,
            sizeBytes = outFile.length(),
            createdAtMillis = outFile.lastModified()
        )
    }

    suspend fun verifyBackupIntegrity(backupPath: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(backupPath)
        if (!file.exists() || file.length() < 100) return@withContext false
        val header = ByteArray(16)
        file.inputStream().use { it.read(header) }
        if (!String(header, Charsets.UTF_8).startsWith("SQLite format 3")) return@withContext false
        try {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("PRAGMA integrity_check;", null).use { cursor ->
                    cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
                }
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun restoreFromBackup(backupPath: String): Boolean = withContext(Dispatchers.IO) {
        if (!verifyBackupIntegrity(backupPath)) return@withContext false
        val src = File(backupPath)
        val dbFile = context.getDatabasePath(RoyalMoneyDatabase.DB_NAME)
        val walFile = File("${dbFile.absolutePath}-wal")
        val shmFile = File("${dbFile.absolutePath}-shm")

        database.close()
        if (walFile.exists()) walFile.delete()
        if (shmFile.exists()) shmFile.delete()
        src.copyTo(dbFile, overwrite = true)
        true
    }

    suspend fun listBackups(): List<BackupRecord> = withContext(Dispatchers.IO) {
        backupDir.listFiles { f -> f.isFile && f.name.endsWith(".db") }
            ?.sortedByDescending { it.lastModified() }
            ?.map {
                BackupRecord(
                    fileName = it.name,
                    filePath = it.absolutePath,
                    sizeBytes = it.length(),
                    createdAtMillis = it.lastModified()
                )
            }
            .orEmpty()
    }

    /**
     * Validates MIME type (JPG, JPEG, PNG, PDF) and 10MB file size limit before persisting
     * into private app storage.
     */
    suspend fun persistReceiptDocument(uri: Uri): String = withContext(Dispatchers.IO) {
        val mime = context.contentResolver.getType(uri)?.lowercase()
        if (mime != null && mime !in ALLOWED_MIME_TYPES) {
            throw IllegalArgumentException("Unsupported receipt format ($mime). Allowed: JPG, PNG, PDF.")
        }

        var sizeBytes = -1L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0) sizeBytes = c.getLong(idx)
            }
        }
        if (sizeBytes > MAX_RECEIPT_BYTES) {
            throw IllegalArgumentException("Receipt exceeds maximum 10 MB size limit.")
        }

        val ext = when (mime) {
            "application/pdf" -> "pdf"
            "image/png" -> "png"
            else -> "jpg"
        }
        val destFile = File(receiptsDir, "receipt_${System.currentTimeMillis()}.$ext")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                var copied = 0L
                destFile.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        copied += read
                        if (copied > MAX_RECEIPT_BYTES) {
                            throw IllegalArgumentException("Receipt exceeds maximum 10 MB size limit.")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw IllegalStateException("Unable to read selected receipt file.")
        } catch (t: Throwable) {
            destFile.delete()
            throw t
        }
        destFile.absolutePath
    }

    suspend fun persistAvatarImage(uri: Uri): String = withContext(Dispatchers.IO) {
        val mime = context.contentResolver.getType(uri)?.lowercase()
        if (mime != null && mime !in ALLOWED_AVATAR_MIME_TYPES) {
            throw IllegalArgumentException("Unsupported image format ($mime). Allowed: JPG, PNG, WEBP.")
        }
        var sizeBytes = -1L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0) sizeBytes = c.getLong(idx)
            }
        }
        if (sizeBytes > MAX_RECEIPT_BYTES) {
            throw IllegalArgumentException("Profile picture exceeds maximum 10 MB size limit.")
        }
        val ext = when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val destFile = File(avatarsDir, "avatar_${System.currentTimeMillis()}.$ext")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                var copied = 0L
                destFile.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        copied += read
                        if (copied > MAX_RECEIPT_BYTES) {
                            throw IllegalArgumentException("Profile picture exceeds maximum 10 MB size limit.")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw IllegalStateException("Unable to read selected profile picture.")
        } catch (t: Throwable) {
            destFile.delete()
            throw t
        }
        destFile.absolutePath
    }

    suspend fun exportBackupToUri(targetUri: Uri, backupFilePath: String) = withContext(Dispatchers.IO) {
        val src = File(backupFilePath)
        require(src.exists()) { "Backup snapshot not found." }
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            src.inputStream().use { input -> input.copyTo(out) }
        } ?: throw IllegalStateException("Unable to open destination for backup export.")
    }

    suspend fun exportCsvToUri(targetUri: Uri, csvContent: String) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            out.write(csvContent.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("Unable to open destination for CSV export.")
    }

    suspend fun exportPdfReportToUri(
        targetUri: Uri,
        rows: List<FinancialReportRow>,
        totalReceivedKobo: Long,
        totalPendingKobo: Long
    ) = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            var page = doc.startPage(pageInfo)
            var canvas = page.canvas

            val titlePaint = Paint().apply {
                textSize = 18f
                isFakeBoldText = true
                color = android.graphics.Color.rgb(18, 59, 120)
            }
            val headerPaint = Paint().apply {
                textSize = 11f
                isFakeBoldText = true
                color = android.graphics.Color.rgb(16, 29, 53)
            }
            val bodyPaint = Paint().apply {
                textSize = 9.5f
                color = android.graphics.Color.DKGRAY
            }

            var y = 44f
            canvas.drawText("PRECIOUSMONEY — Financial Governance Report", 36f, y, titlePaint)
            y += 20f
            canvas.drawText(
                "Generated: ${Formatters.formatTimestamp(System.currentTimeMillis())} | Verified Inflow: ${Formatters.formatKobo(totalReceivedKobo)} | Pending: ${Formatters.formatKobo(totalPendingKobo)}",
                36f,
                y,
                bodyPaint
            )
            y += 24f
            canvas.drawText("Ref              Member                 Programme              Amount         Status       Date", 36f, y, headerPaint)
            y += 14f

            for (row in rows) {
                if (y > 800f) {
                    doc.finishPage(page)
                    page = doc.startPage(pageInfo)
                    canvas = page.canvas
                    y = 44f
                }
                val line = String.format(
                    Locale.US,
                    "%-15s %-22s %-22s %-14s %-10s %s",
                    row.reference.take(14),
                    row.memberName.take(20),
                    row.programmeName.take(20),
                    Formatters.formatKobo(row.amountKobo),
                    row.status,
                    row.contributionDate
                )
                canvas.drawText(line, 36f, y, bodyPaint)
                y += 14f
            }

            doc.finishPage(page)
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                doc.writeTo(out)
            } ?: throw IllegalStateException("Unable to open destination for PDF export.")
        } finally {
            doc.close()
        }
    }
}
