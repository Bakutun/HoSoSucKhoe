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

object AvatarStorage {
    private fun avatarFile(context: Context, uid: String): File {
        val dir = File(context.applicationContext.filesDir, "avatars").apply { mkdirs() }
        val safeUid = uid.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(dir, "avatar_$safeUid.jpg")
    }

    fun existingAvatarFile(context: Context, uid: String): File? {
        val file = avatarFile(context, uid)
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    suspend fun saveAvatar(context: Context, uid: String, uri: Uri): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalArgumentException("Không thể đọc ảnh đại diện.")
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                var sample = 1
                while (max(opts.outWidth, opts.outHeight) / sample > 360) {
                    sample *= 2
                }
                val bmp = BitmapFactory.decodeByteArray(
                    bytes,
                    0,
                    bytes.size,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                ) ?: throw IllegalArgumentException("Định dạng ảnh không hợp lệ.")
                val out = avatarFile(context, uid)
                FileOutputStream(out).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                }
                bmp.recycle()
                out
            }
        }
}
