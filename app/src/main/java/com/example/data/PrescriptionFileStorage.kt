package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Zero-permission local archive for uploaded prescription images & PDFs.
 * Files are grouped by user UID and prescription date (yyyy-MM-dd) so BHYT
 * and bought-out prescriptions on the same visit date can all be viewed together
 * directly inside the app.
 */
object PrescriptionFileStorage {

    private const val MAX_RX_IMAGE_DIM = 1800

    private fun dateDir(context: Context, uid: String, dateIso: String, create: Boolean): File {
        val safeUid = uid.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }
        val safeDate = dateIso.replace(Regex("[^0-9-]"), "").ifBlank { HealthAnalytics.todayIso() }
        val dir = File(File(context.applicationContext.filesDir, "rx_attachments/$safeUid"), safeDate)
        if (create) dir.mkdirs()
        return dir
    }

    private fun tempDir(context: Context): File =
        File(context.applicationContext.cacheDir, "rx_pending").apply { mkdirs() }

    /** Stage a selected image/PDF immediately so URI permission won't expire during AI review. */
    suspend fun stagePending(context: Context, uri: Uri): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val mime = appCtx.contentResolver.getType(uri).orEmpty()
                val rawBytes = appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalArgumentException("Không thể đọc tệp đơn thuốc.")
                val isPdf = mime.contains("pdf", ignoreCase = true) ||
                    (rawBytes.size >= 4 && rawBytes[0] == '%'.code.toByte() && rawBytes[1] == 'P'.code.toByte())
                val ext = if (isPdf) "pdf" else "jpg"
                val out = File(tempDir(appCtx), "pending_${System.currentTimeMillis()}.$ext")
                writeBytesCompressed(rawBytes, isPdf, out)
                out
            }
        }

    /** Commit a staged file into permanent internal storage under [dateIso]. */
    suspend fun commitPending(
        context: Context,
        uid: String,
        dateIso: String,
        pendingFile: File?,
    ): File? = withContext(Dispatchers.IO) {
        if (pendingFile == null || !pendingFile.exists()) return@withContext null
        runCatching {
            val ext = pendingFile.extension.lowercase().ifBlank { "jpg" }
            val dir = dateDir(context, uid, dateIso, create = true)
            val target = File(dir, "rx_${System.currentTimeMillis()}.$ext")
            pendingFile.copyTo(target, overwrite = true)
            pendingFile.delete()
            target
        }.getOrNull()
    }

    fun discardPending(pendingFile: File?) {
        runCatching { if (pendingFile != null && pendingFile.exists()) pendingFile.delete() }
    }

    /** Directly attach an image or PDF to an existing prescription date. */
    suspend fun saveAttachment(
        context: Context,
        uid: String,
        dateIso: String,
        uri: Uri,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            val mime = appCtx.contentResolver.getType(uri).orEmpty()
            val rawBytes = appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalArgumentException("Không thể đọc tệp đơn thuốc.")
            val isPdf = mime.contains("pdf", ignoreCase = true) ||
                (rawBytes.size >= 4 && rawBytes[0] == '%'.code.toByte() && rawBytes[1] == 'P'.code.toByte())
            val ext = if (isPdf) "pdf" else "jpg"
            val dir = dateDir(appCtx, uid, dateIso, create = true)
            val out = File(dir, "rx_${System.currentTimeMillis()}.$ext")
            writeBytesCompressed(rawBytes, isPdf, out)
            out
        }
    }

    fun listAttachments(context: Context, uid: String, dateIso: String): List<File> {
        val dir = dateDir(context, uid, dateIso, create = false)
        if (!dir.exists()) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.length() > 0L && it.extension.lowercase() in setOf("jpg", "jpeg", "png", "pdf") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    }

    fun deleteAttachment(file: File): Boolean = runCatching { file.delete() }.getOrDefault(false)

    fun deleteAttachmentsForDate(context: Context, uid: String, dateIso: String) {
        runCatching {
            val dir = dateDir(context, uid, dateIso, create = false)
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    private fun writeBytesCompressed(rawBytes: ByteArray, isPdf: Boolean, out: File) {
        if (isPdf) {
            FileOutputStream(out).use { it.write(rawBytes) }
            return
        }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
        if (opts.outWidth > 0 && opts.outHeight > 0) {
            var sample = 1
            while (max(opts.outWidth, opts.outHeight) / sample > MAX_RX_IMAGE_DIM) {
                sample *= 2
            }
            val bmp = BitmapFactory.decodeByteArray(
                rawBytes,
                0,
                rawBytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample },
            )
            if (bmp != null) {
                FileOutputStream(out).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                }
                bmp.recycle()
                return
            }
        }
        FileOutputStream(out).use { it.write(rawBytes) }
    }
}
