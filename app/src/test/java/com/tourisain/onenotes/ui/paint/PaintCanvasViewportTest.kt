package com.tourisain.onenotes.ui.paint

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 视口变化的补偿行为。
 *
 * 关键契约：**窗口尺寸一变，已经画好的内容不能跳位** ——
 * 同一个屏幕位置仍然对应同一个画布坐标，笔画跨尺寸变化才接得上。
 */
class PaintCanvasViewportTest {
    @Test
    fun theSameScreenPointStillMapsToTheSameCanvasPointAfterTheViewportChanges() {
        val before = PaintCanvasTransform(viewportWidth = 1000f, viewportHeight = 2000f)
        val screenX = 300f
        val screenY = 800f
        val canvasBefore = before.screenToCanvas(screenX, screenY)

        // 窗口被拉窄了一半。
        val after = before.withViewport(500f, 2000f)
        val canvasAfter = after.screenToCanvas(screenX, screenY)

        assertEquals(canvasBefore.x, canvasAfter.x, 0.001f)
        assertEquals(canvasBefore.y, canvasAfter.y, 0.001f)
    }

    @Test
    fun shrinkingTheViewportKeepsTheContentInsideTheScreen() {
        val before = PaintCanvasTransform(viewportWidth = 1000f, viewportHeight = 2000f)

        val after = before.withViewport(500f, 2000f)

        // 原来屏幕中心（500）对应的画布坐标是 0；窗口变窄后中心是 250，
        // 偏移要补偿 250，画布原点才还在原来的屏幕位置上。
        assertEquals(250f, after.offsetX, 0.001f)
        assertEquals(0f, after.screenToCanvas(500f, 1000f).x, 0.001f)
    }

    @Test
    fun theVerticalAxisIsCompensatedToo() {
        val before = PaintCanvasTransform(viewportWidth = 1000f, viewportHeight = 2000f)

        val after = before.withViewport(1000f, 1000f)

        assertEquals(500f, after.offsetY, 0.001f)
        assertEquals(0f, after.screenToCanvas(500f, 1000f).y, 0.001f)
    }

    @Test
    fun zoomAndPanSurviveTheViewportChange() {
        val before = PaintCanvasTransform(viewportWidth = 1000f, viewportHeight = 2000f)
            .zoomed(factor = 2f, focusX = 500f, focusY = 1000f)
            .panned(dx = 120f, dy = -40f)

        val after = before.withViewport(600f, 1800f)

        assertEquals(before.scale, after.scale, 0.001f)
        // 缩放平移本身不变，只是视口与补偿量变了。
        assertEquals(before.offsetX + (1000f - 600f) / 2f, after.offsetX, 0.001f)
        assertEquals(before.offsetY + (2000f - 1800f) / 2f, after.offsetY, 0.001f)
    }

    @Test
    fun anUnchangedViewportLeavesTheMappingAlone() {
        val before = PaintCanvasTransform(viewportWidth = 1000f, viewportHeight = 2000f)

        val after = before.withViewport(1000f, 2000f)

        assertEquals(before, after)
    }
}
