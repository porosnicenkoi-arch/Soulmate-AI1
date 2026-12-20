package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class AvatarStorage(private val context: Context) {

    private val avatarsDir: File
        get() = File(context.filesDir, "avatars").apply {
            if (!exists()) mkdirs()
        }

    suspend fun saveFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext null
            persistCompressedImage(bytes)
        }.getOrNull()
    }

    suspend fun saveFromBytes(bytes: ByteArray): String? = withContext(Dispatchers.IO) {
        runCatching {
            persistCompressedImage(bytes)
        }.getOrNull()
    }

    private fun persistCompressedImage(bytes: ByteArray): String? {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOptions)

        val maxDimension = 1024
        var sampleSize = 1
        while (boundsOptions.outWidth / sampleSize > maxDimension ||
            boundsOptions.outHeight / sampleSize > maxDimension
        ) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
            ?: return null

        val targetFile = File(avatarsDir, "avatar_${UUID.randomUUID()}.jpg")
        FileOutputStream(targetFile).use { out ->
            decoded.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        decoded.recycle()
        return targetFile.absolutePath
    }

    suspend fun deleteAvatarFile(path: String?) = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext
        runCatching {
            val file = File(path)
            if (file.exists() && file.canonicalPath.startsWith(avatarsDir.canonicalPath)) {
                file.delete()
            }
        }
    }

    suspend fun clearAllAvatars() = withContext(Dispatchers.IO) {
        runCatching {
            avatarsDir.listFiles()?.forEach { it.delete() }
        }
    }
}
