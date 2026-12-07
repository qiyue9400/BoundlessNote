package com.boundlessnote.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File

/**
 * Memory-bounded LRU cache for imported image and PDF page bitmaps.
 */
class BitmapAssetCache(private val repository: NoteRepository) {

    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(16 * 1024, 96 * 1024)

    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun getBitmap(noteId: String, assetPath: String): Bitmap? {
        val cacheKey = "$noteId::$assetPath"
        cache.get(cacheKey)?.let { if (!it.isRecycled) return it }

        val file = runCatching { repository.resolveAssetFile(noteId, assetPath) }.getOrNull() ?: return null
        if (!file.exists()) return null

        val decoded = decodeSampled(file, maxDim = 2048) ?: return null
        cache.put(cacheKey, decoded)
        return decoded
    }

    fun evictAll() {
        cache.evictAll()
    }

    private fun decodeSampled(file: File, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        val w = opts.outWidth
        val h = opts.outHeight
        if (w <= 0 || h <= 0) return null

        var sample = 1
        while (w / sample > maxDim || h / sample > maxDim) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }
}
