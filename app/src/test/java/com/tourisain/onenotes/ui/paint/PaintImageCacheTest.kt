package com.tourisain.onenotes.ui.paint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图片缓存「够不够用」的判定。
 *
 * 第 31 期修的坑：缓存里记的是**要多大**，不是**实际解出来多大** ——
 * 一张 1080×1528 的图明明已经解到原图分辨率，却因为「记的是 600」
 * 被判定成「不够大」，放大后白白重解一遍。
 */
class PaintImageCacheTest {
    @Test
    fun aDecodedImageIsBigEnoughForTheSizeItActuallyHas() {
        assertTrue(PaintImageCache.isBigEnough(decodedSize = 1528, isNative = false, wantSize = 1528))
        assertTrue(PaintImageCache.isBigEnough(decodedSize = 1528, isNative = false, wantSize = 764))
        assertFalse(PaintImageCache.isBigEnough(decodedSize = 1080, isNative = false, wantSize = 1528))
    }

    @Test
    fun aFullResolutionImageIsNeverDecodedAgain() {
        // 放大到超过原图分辨率：再解一遍也不会更清楚 —— 不能白白重解。
        assertTrue(PaintImageCache.isBigEnough(decodedSize = 1528, isNative = true, wantSize = 3056))
        assertTrue(PaintImageCache.isBigEnough(decodedSize = 1528, isNative = true, wantSize = 99999))
    }

    @Test
    fun aMissingCacheEntryIsNeverBigEnough() {
        assertFalse(PaintImageCache.isBigEnough(decodedSize = -1, isNative = false, wantSize = 0))
    }

    @Test
    fun theCacheIsEvictedByBytesNotByCount() {
        // 一张全分辨率页图 6.6MB —— 按张数算的话六张就是 40MB。
        val page = 6_600_000L
        val entries = listOf("a" to page, "b" to page, "c" to page)

        val evicted = PaintImageCache.evictToFit(entries, maxBytes = 2 * page)

        assertEquals(listOf("a"), evicted)
    }

    @Test
    fun theLeastRecentlyUsedImageGoesFirst() {
        val entries = listOf("old" to 100L, "mid" to 100L, "new" to 100L)

        val evicted = PaintImageCache.evictToFit(entries, maxBytes = 250L)

        assertEquals(listOf("old"), evicted)
    }

    @Test
    fun theLastImageIsKeptEvenWhenItIsOverTheBudget() {
        // 不然刚解出来的图立刻又被淘汰，来回白解。
        assertTrue(PaintImageCache.evictToFit(listOf("only" to 100L), maxBytes = 10L).isEmpty())
    }

    @Test
    fun nothingIsEvictedWhenTheCacheFitsInTheBudget() {
        assertTrue(PaintImageCache.evictToFit(listOf("a" to 100L, "b" to 100L), maxBytes = 1000L).isEmpty())
    }
}
