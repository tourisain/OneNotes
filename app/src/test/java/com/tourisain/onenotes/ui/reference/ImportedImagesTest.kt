package com.tourisain.onenotes.ui.reference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导入图片的尺寸规则。
 *
 * 关键契约：缩到画布那么宽以内，**不放大**；原图太大时先粗采样再缩，
 * 不然一张 12MP 的照片解码就能吃掉上百兆内存。
 */
class ImportedImagesTest {
    @Test
    fun aSmallImageKeepsItsSize() {
        val (width, height) = ImportedImages.fitSize(800, 600)

        assertEquals(800, width)
        assertEquals(600, height)
    }

    @Test
    fun aHugeImageIsScaledDownToTheCanvasWidth() {
        val (width, height) = ImportedImages.fitSize(4000, 3000)

        assertEquals(1080, width)
        assertEquals(810, height)
    }

    @Test
    fun aTallImageIsLimitedByTheHeight() {
        val (width, height) = ImportedImages.fitSize(1000, 6000)

        assertEquals(1600, height)
        // 宽度按比例缩下来（1000 : 6000 = 1 : 6）
        assertEquals(1000f * 1600f / 6000f, width.toFloat(), 1f)
    }

    @Test
    fun aBrokenSizeDoesNotCrash() {
        val (width, height) = ImportedImages.fitSize(0, 0)

        assertEquals(1, width)
        assertEquals(1, height)
    }

    @Test
    fun bigImagesAreSampledBeforeTheyAreDecoded() {
        // 原图直接解码要吃掉上百兆内存 —— 必须先粗采样。
        assertEquals(1, ImportedImages.sampleSize(1080, 1600))
        assertTrue(ImportedImages.sampleSize(12000, 9000) > 1)
    }

    @Test
    fun thePageCapStaysSmall() {
        // 扫描件真题十几页；再多就撑爆内存了。
        assertEquals(20, ImportedImages.MAX_PAGES)
    }
}
