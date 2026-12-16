package com.tourisain.onenotes.data.imaging

import org.junit.Assert.assertTrue
import org.junit.Test

class SketchFilterTest {
    @Test
    fun flatPaperStaysWhite() {
        val pixels = IntArray(9 * 9) { 0xFFFFFFFF.toInt() }

        val out = SketchFilter.apply(pixels, 9, 9)

        assertTrue(out.all { grayOf(it) > 240 })
    }

    @Test
    fun darkLineStaysDarkWhilePaperTurnsWhite() {
        val width = 9
        val height = 9
        val pixels = IntArray(width * height) { 0xFFFFFFFF.toInt() }
        for (x in 0 until width) pixels[4 * width + x] = 0xFF101010.toInt()

        val out = SketchFilter.apply(pixels, width, height)

        val line = grayOf(out[4 * width + 4])
        val paper = grayOf(out[0])
        assertTrue("line=$line", line < 120)
        assertTrue("paper=$paper", paper > 240)
    }

    @Test
    fun outputKeepsSize() {
        val pixels = IntArray(20 * 10) { 0xFF808080.toInt() }

        val out = SketchFilter.apply(pixels, 20, 10)

        assertTrue(out.size == pixels.size)
    }

    @Test
    fun emptyInputIsHandled() {
        assertTrue(SketchFilter.apply(IntArray(0), 0, 0).isEmpty())
        assertTrue(SketchFilter.sketch(IntArray(0), 0, 0).isEmpty())
    }

    private fun grayOf(pixel: Int): Int = (pixel shr 16) and 0xFF
}
