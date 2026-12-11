package app.siteproof.data.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.LruCache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Decodes stored photos at the size they are shown, upright, off the main
 * thread, with a small memory cache. Platform only: no image library.
 */
class PhotoLoader(
    private val storage: MediaStorage,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val cache = object : LruCache<String, Bitmap>(cacheBytes()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    /** The photo scaled so its longer side is about [maxSidePx] (never upscaled), or null if unreadable. */
    suspend fun load(relativePath: String, maxSidePx: Int): Bitmap? {
        val key = "$relativePath@$maxSidePx"
        cache.get(key)?.let { return it }
        return withContext(io) {
            decode(relativePath, maxSidePx)?.also { cache.put(key, it) }
        }
    }

    /** Drops cached copies of a deleted photo. */
    fun evict(relativePath: String) {
        cache.snapshot().keys.filter { it.startsWith("$relativePath@") }.forEach { cache.remove(it) }
    }

    private fun decode(relativePath: String, maxSidePx: Int): Bitmap? {
        val file = runCatching { storage.resolve(relativePath) }.getOrNull()?.takeIf { it.isFile } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(maxOf(bounds.outWidth, bounds.outHeight), maxSidePx)
        }
        val bitmap = try {
            BitmapFactory.decodeFile(file.path, options)
        } catch (_: OutOfMemoryError) {
            null
        } ?: return null
        val rotation = MediaStorage.rotationDegrees(file)
        if (rotation == 0) return bitmap
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }

    companion object {
        /** Largest power of two that keeps the decoded long side at or above [target]. */
        fun sampleSize(longSide: Int, target: Int): Int {
            var sample = 1
            while (target > 0 && longSide / (sample * 2) >= target) sample *= 2
            return sample
        }

        private fun cacheBytes(): Int = (Runtime.getRuntime().maxMemory() / 8).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
}
