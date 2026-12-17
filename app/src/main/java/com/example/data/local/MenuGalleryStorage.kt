package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object MenuGalleryStorage {
    const val GALLERY_PREFIX = "gallery:"
    private const val DIR_NAME = "menu_images"
    private const val MAX_DIM_PX = 900

    fun isGalleryKey(photoKey: String): Boolean = photoKey.startsWith(GALLERY_PREFIX)

    fun resolveGalleryFile(context: Context, photoKey: String): File? {
        if (!isGalleryKey(photoKey)) return null
        val rawName = photoKey.removePrefix(GALLERY_PREFIX).trim()
        if (rawName.isBlank() || rawName.contains("/") || rawName.contains("\\") || rawName.contains("..")) {
            return null
        }
        return File(File(context.filesDir, DIR_NAME), rawName)
    }

    suspend fun persistPickedImage(context: Context, sourceUri: Uri): String = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }

        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxSide > 0 && maxSide / sampleSize > MAX_DIM_PX * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: throw IllegalStateException("Gagal membaca gambar dari galeri.")

        val finalBitmap = scaleDownIfNeeded(decoded)
        val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        val fileName = "menu_${UUID.randomUUID().toString().replace("-", "").take(12)}.jpg"
        val outFile = File(dir, fileName)

        try {
            FileOutputStream(outFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
        } finally {
            if (finalBitmap !== decoded) finalBitmap.recycle()
            decoded.recycle()
        }
        "$GALLERY_PREFIX$fileName"
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val maxSide = maxOf(w, h)
        if (maxSide <= MAX_DIM_PX) return bitmap
        val ratio = MAX_DIM_PX.toFloat() / maxSide.toFloat()
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
