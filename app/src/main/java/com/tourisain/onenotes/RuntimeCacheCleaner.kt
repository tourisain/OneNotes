package com.tourisain.onenotes

import android.content.Context
import java.io.File

object RuntimeCacheCleaner {
    fun trimRegenerableDiskCaches(context: Context, aggressive: Boolean = false) {
        val cacheRoot = context.cacheDir ?: return
        val retainCount = if (aggressive) 2 else 6
        val maxAgeMs = if (aggressive) LOW_MEMORY_CACHE_MAX_AGE_MS else NORMAL_CACHE_MAX_AGE_MS
        REGENERABLE_CACHE_DIRECTORIES.forEach { directoryName ->
            runCatching {
                trimDirectory(
                    directory = File(cacheRoot, directoryName),
                    retainCount = retainCount,
                    maxAgeMs = maxAgeMs,
                )
            }
        }
    }

    private fun trimDirectory(directory: File, retainCount: Int, maxAgeMs: Long) {
        if (!directory.isDirectory) return
        val now = System.currentTimeMillis()
        val files = runCatching {
            directory.listFiles()
                ?.asSequence()
                ?.filter { file -> runCatching { file.isFile }.getOrDefault(false) }
                ?.take(MAX_CACHE_FILES_TO_SCAN)
                ?.sortedByDescending { file -> runCatching { file.lastModified() }.getOrDefault(0L) }
                ?.toList()
                .orEmpty()
        }.getOrDefault(emptyList())
        files.forEachIndexed { index, file ->
            runCatching {
                val modified = file.lastModified()
                val expired = modified <= 0L || now - modified > maxAgeMs
                if (index >= retainCount || expired) {
                    file.delete()
                }
            }
        }
    }

    private val REGENERABLE_CACHE_DIRECTORIES = listOf(
        "shared_images",
        "shared-drafts",
        "quick_captures",
        "floating-quick-captures",
        "floating_ink",
    )
    private const val NORMAL_CACHE_MAX_AGE_MS = 24L * 60L * 60L * 1_000L
    private const val LOW_MEMORY_CACHE_MAX_AGE_MS = 3L * 60L * 60L * 1_000L
    private const val MAX_CACHE_FILES_TO_SCAN = 256
}
