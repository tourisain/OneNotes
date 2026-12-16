package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPaperType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintPaperPolicyTest {

    private fun red(color: Int): Int = (color ushr 16) and 0xFF

    private fun green(color: Int): Int = (color ushr 8) and 0xFF

    @Test
    fun blankPaperHasNoMarks() {
        val layout = PaintPaperPolicy.layout(PaintPaperType.Blank, 0f, 0f, 200f, 200f)

        assertTrue(layout.lines.isEmpty())
        assertTrue(layout.dots.isEmpty())
    }

    @Test
    fun ruledPaperOnlyHasHorizontalLines() {
        val layout = PaintPaperPolicy.layout(PaintPaperType.Ruled, 0f, 0f, 200f, 200f)

        assertTrue(layout.lines.isNotEmpty())
        assertTrue(layout.dots.isEmpty())
        layout.lines.forEach { line ->
            assertEquals(line.y1, line.y2, 0.001f)
            assertEquals(0f, line.x1, 0.001f)
            assertEquals(200f, line.x2, 0.001f)
        }
    }

    @Test
    fun gridPaperHasLinesInBothDirections() {
        val layout = PaintPaperPolicy.layout(PaintPaperType.Grid, 0f, 0f, 200f, 200f)

        val horizontal = layout.lines.filter { it.y1 == it.y2 }
        val vertical = layout.lines.filter { it.x1 == it.x2 }
        assertTrue(horizontal.isNotEmpty())
        assertTrue(vertical.isNotEmpty())
    }

    @Test
    fun dotsPaperOnlyHasDots() {
        val layout = PaintPaperPolicy.layout(PaintPaperType.Dots, 0f, 0f, 100f, 100f)

        assertTrue(layout.lines.isEmpty())
        assertTrue(layout.dots.isNotEmpty())
        assertEquals(0f, layout.dots.first().x, 0.001f)
        assertEquals(0f, layout.dots.first().y, 0.001f)
        assertEquals(PaintPaperPolicy.DOT_SPACING, layout.dots[1].x, 0.001f)
    }

    @Test
    fun cornellPaperDrawsPageDividers() {
        val layout = PaintPaperPolicy.layout(
            PaintPaperType.Cornell,
            0f,
            0f,
            PaintPaperPolicy.PAGE_WIDTH,
            PaintPaperPolicy.PAGE_HEIGHT,
        )

        // 提示栏竖线：30% 页宽处；总结横线：80% 页高处。
        val cueX = PaintPaperPolicy.PAGE_WIDTH * 0.3f
        val summaryY = PaintPaperPolicy.PAGE_HEIGHT * 0.8f
        assertTrue(layout.lines.any { it.x1 == cueX && it.x2 == cueX })
        assertTrue(layout.lines.any { it.y1 == summaryY && it.y2 == summaryY })
    }

    @Test
    fun cornellStaysBlankOnAbsurdlyLargeArea() {
        val layout = PaintPaperPolicy.layout(PaintPaperType.Cornell, 0f, 0f, 1e9f, 1e9f)

        assertTrue(layout.lines.isEmpty())
        assertTrue(layout.dots.isEmpty())
    }

    @Test
    fun thePatternIsAnchoredToTheCanvasOrigin() {
        val layout = PaintPaperPolicy.layout(PaintPaperType.Ruled, 10f, 10f, 200f, 200f)

        // 行距 48 且对齐画布原点：第一条线在 48，而不是贴着 10。
        assertEquals(PaintPaperPolicy.RULED_SPACING, layout.lines.first().y1, 0.001f)
    }

    @Test
    fun thePatternOnlyCoversTheRequestedArea() {
        val layout = PaintPaperPolicy.layout(PaintPaperType.Grid, 0f, 0f, 100f, 100f)

        layout.lines.forEach { line ->
            assertTrue(line.y1 <= 100f && line.y2 <= 100f)
            assertTrue(line.x1 <= 100f && line.x2 <= 100f)
        }
    }

    @Test
    fun anEmptyAreaHasNoMarks() {
        val layout = PaintPaperPolicy.layout(PaintPaperType.Grid, 10f, 10f, 10f, 10f)

        assertTrue(layout.lines.isEmpty())
        assertTrue(layout.dots.isEmpty())
    }

    @Test
    fun anAbsurdlyLargeAreaIsLeftBlankInsteadOfEatingMemory() {
        val layout = PaintPaperPolicy.layout(PaintPaperType.Grid, 0f, 0f, 1e9f, 1e9f)

        assertTrue(layout.lines.isEmpty())
        assertTrue(layout.dots.isEmpty())
    }

    @Test
    fun aLightBackgroundGetsDarkLines() {
        val background = 0xFFFFFDF7.toInt()

        val line = PaintPaperPolicy.lineColor(background)

        assertTrue("浅背景的线必须比背景暗", red(line) < red(background))
        assertTrue("浅背景的线必须比背景暗", green(line) < green(background))
    }

    @Test
    fun aDarkBackgroundGetsLightLines() {
        val background = 0xFF1F1B16.toInt()

        val line = PaintPaperPolicy.lineColor(background)

        assertTrue("深背景的线必须比背景亮", red(line) > red(background))
        assertTrue("深背景的线必须比背景亮", green(line) > green(background))
    }

    @Test
    fun theLineKeepsTheBackgroundAlpha() {
        val line = PaintPaperPolicy.lineColor(0x80FFFFFF.toInt())

        assertEquals(0x80, (line ushr 24) and 0xFF)
    }

    @Test
    fun theFollowThemeSentinelResolvesToTheThemePaperColor() {
        val resolved = PaintPaperPolicy.resolveBackgroundColor(
            PaintPaperType.FOLLOW_THEME_BACKGROUND,
            0xFF1F1B16.toInt(),
        )

        assertEquals(0xFF1F1B16.toInt(), resolved)
    }

    @Test
    fun anExplicitBackgroundColorIsKept() {
        val resolved = PaintPaperPolicy.resolveBackgroundColor(0xFFE3EDF7.toInt(), 0xFF1F1B16.toInt())

        assertEquals(0xFFE3EDF7.toInt(), resolved)
    }
}
