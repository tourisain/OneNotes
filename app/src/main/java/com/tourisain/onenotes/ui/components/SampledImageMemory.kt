package com.tourisain.onenotes.ui.components

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SampledImageMemory {
    private val cache = object : LruCache<String, ImageBitmap>(SAMPLED_IMAGE_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width * value.height * SAMPLED_IMAGE_BYTES_PER_PIXEL).coerceAtLeast(1)
    }

    suspend fun load(path: String, maxDimension: Int, preserveAlpha: Boolean = false): ImageBitmap? =
        withContext(Dispatchers.IO) {
            get(path, maxDimension, preserveAlpha)
        }

    fun trim(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> clear()
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> cache.trimToSize(SAMPLED_IMAGE_CACHE_BYTES / 4)
            level >= TRIM_MEMORY_RUNNING_CRITICAL_LEVEL -> clear()
            level >= TRIM_MEMORY_RUNNING_LOW_LEVEL -> cache.trimToSize(SAMPLED_IMAGE_CACHE_BYTES / 4)
            level >= TRIM_MEMORY_RUNNING_MODERATE_LEVEL -> cache.trimToSize(SAMPLED_IMAGE_CACHE_BYTES / 2)
        }
    }

    fun clear() {
        cache.evictAll()
    }

    private fun get(path: String, maxDimension: Int, preserveAlpha: Boolean): ImageBitmap? {
        runCatching {
            if (path.isBlank() || maxDimension <= 0) return null
            val file = File(path)
            if (!file.isFile) return null
            if (file.length() > SAMPLED_IMAGE_MAX_SOURCE_BYTES) return null
            val safeMaxDimension = maxDimension.coerceIn(1, SAMPLED_IMAGE_MAX_DIMENSION)
            val key = "${file.absolutePath}:${file.length()}:${file.lastModified()}:$safeMaxDimension:$preserveAlpha"
            cache.get(key)?.let { return it }
            val bitmap = decodeSampledBitmap(file, safeMaxDimension, preserveAlpha) ?: return null
            return bitmap.asImageBitmap().also { image ->
                cache.put(key, image)
            }
        }
        return null
    }

    private fun decodeSampledBitmap(file: File, maxDimension: Int, preserveAlpha: Boolean): Bitmap? {
        return runCatching {
            // Decode bounds only first to avoid loading the full-resolution bitmap into memory.
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
                inSampleSize = 1
            }
            BitmapFactory.decodeFile(file.absolutePath, boundsOptions)
            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null
            val sourcePixels = boundsOptions.outWidth.toLong() * boundsOptions.outHeight.toLong()
            if (sourcePixels > SAMPLED_IMAGE_MAX_SOURCE_PIXELS) return null
            val sampleSize = calculateInSampleSize(
                width = boundsOptions.outWidth,
                height = boundsOptions.outHeight,
                maxDimension = maxDimension,
            )
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = if (preserveAlpha) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
                },
            )
        }.getOrNull()
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sampleSize = 1
        while (width / sampleSize > maxDimension || height / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        return sampleSize
    }
}

private const val SAMPLED_IMAGE_CACHE_BYTES = 5 * 1024 * 1024
private const val SAMPLED_IMAGE_BYTES_PER_PIXEL = 4
private const val SAMPLED_IMAGE_MAX_DIMENSION = 4096
private const val SAMPLED_IMAGE_MAX_SOURCE_BYTES = 64L * 1024L * 1024L
private const val SAMPLED_IMAGE_MAX_SOURCE_PIXELS = 80L * 1000L * 1000L
private const val TRIM_MEMORY_RUNNING_MODERATE_LEVEL = 5
private const val TRIM_MEMORY_RUNNING_LOW_LEVEL = 10
private const val TRIM_MEMORY_RUNNING_CRITICAL_LEVEL = 15
