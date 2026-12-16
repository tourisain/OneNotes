package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import com.tourisain.onenotes.domain.model.PaintStrokeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintShapePolicyTest {
    @Test
    fun rectangleHasFourCornersAndClosesItself() {
        val points = PaintShapePolicy.rectanglePoints(0f, 0f, 100f, 50f)

        assertEquals(5, points.size)
        assertEquals(0f, points[0].x, 0.001f)
        assertEquals(0f, points[0].y, 0.001f)
        assertEquals(100f, points[1].x, 0.001f)
        assertEquals(50f, points[2].y, 0.001f)
        assertEquals(points[0].x, points[4].x, 0.001f)
        assertEquals(points[0].y, points[4].y, 0.001f)
    }

    @Test
    fun rectangleWorksWhenDraggedUpwards() {
        val points = PaintShapePolicy.rectanglePoints(100f, 50f, 0f, 0f)

        assertEquals(0f, points[0].x, 0.001f)
        assertEquals(0f, points[1].y, 0.001f)
        assertEquals(100f, points[2].x, 0.001f)
    }

    @Test
    fun ellipseIsCenteredOnTheDraggedBox() {
        val points = PaintShapePolicy.ellipsePoints(0f, 0f, 100f, 60f)

        assertEquals(PaintShapePolicy.ELLIPSE_SEGMENTS, points.size)
        val xs = points.map { it.x }
        val ys = points.map { it.y }
        assertEquals(0f, xs.min(), 0.5f)
        assertEquals(100f, xs.max(), 0.5f)
        assertEquals(0f, ys.min(), 0.5f)
        assertEquals(60f, ys.max(), 0.5f)
    }

    @Test
    fun aDegenerateEllipseCollapsesToItsCentre() {
        val points = PaintShapePolicy.ellipsePoints(10f, 20f, 10f, 20f)

        assertEquals(1, points.size)
        assertEquals(10f, points[0].x, 0.001f)
        assertEquals(20f, points[0].y, 0.001f)
    }

    @Test
    fun aLineIsJustTwoPoints() {
        assertEquals(2, PaintShapePolicy.linePoints(0f, 0f, 10f, 10f).size)
        assertEquals(2, PaintShapePolicy.pointsFor(PaintStrokeKind.Line, 0f, 0f, 10f, 10f).size)
    }

    @Test
    fun pointsForDispatchesToTheRightShape() {
        assertEquals(5, PaintShapePolicy.pointsFor(PaintStrokeKind.Rectangle, 0f, 0f, 10f, 10f).size)
        assertEquals(PaintShapePolicy.ELLIPSE_SEGMENTS, PaintShapePolicy.pointsFor(PaintStrokeKind.Ellipse, 0f, 0f, 10f, 10f).size)
    }

    @Test
    fun thereAreFourCornerHandles() {
        val handles = PaintShapePolicy.handles(PaintBounds(0f, 0f, 100f, 50f))

        assertEquals(4, handles.size)
        assertEquals(0f, handles[0].x, 0.001f)
        assertEquals(0f, handles[0].y, 0.001f)
        assertEquals(100f, handles[1].x, 0.001f)
        assertEquals(50f, handles[2].y, 0.001f)
        assertEquals(0f, handles[3].x, 0.001f)
        assertEquals(50f, handles[3].y, 0.001f)
    }

    @Test
    fun hittingAHandleFindsIt() {
        val rect = PaintBounds(0f, 0f, 100f, 50f)

        assertEquals(0, PaintShapePolicy.hitHandle(rect, 2f, 2f))
        assertEquals(2, PaintShapePolicy.hitHandle(rect, 98f, 48f))
        assertEquals(-1, PaintShapePolicy.hitHandle(rect, 50f, 25f))
    }

    @Test
    fun hittingAHandleOnScreenAccountsForZoom() {
        val transform = PaintCanvasTransform(viewportWidth = 1000f, viewportHeight = 1000f, scale = 2f)
        val rect = PaintBounds(0f, 0f, 100f, 100f)
        // 画布 (0,0) 在屏幕上是 (500,500)
        val onScreen = transform.canvasToScreen(0f, 0f)

        assertEquals(0, PaintShapePolicy.hitHandleScreen(rect, transform, onScreen.x, onScreen.y))
        assertEquals(-1, PaintShapePolicy.hitHandleScreen(rect, transform, onScreen.x + 150f, onScreen.y))
    }

    @Test
    fun theHandleHitRadiusGrowsWithZoom() {
        val rect = PaintBounds(0f, 0f, 100f, 100f)
        val atOneX = PaintCanvasTransform(viewportWidth = 1000f, viewportHeight = 1000f, scale = 1f)
        val atTwoX = PaintCanvasTransform(viewportWidth = 1000f, viewportHeight = 1000f, scale = 2f)
        val probe = 15f

        val nearOneX = atOneX.canvasToScreen(0f, 0f)
        val nearTwoX = atTwoX.canvasToScreen(0f, 0f)

        // 1× 时手柄在屏幕上小，15px 外点不到
        assertEquals(-1, PaintShapePolicy.hitHandleScreen(rect, atOneX, nearOneX.x + probe, nearOneX.y))
        // 2× 时手柄跟着变大，同样 15px 就点得到了
        assertEquals(0, PaintShapePolicy.hitHandleScreen(rect, atTwoX, nearTwoX.x + probe, nearTwoX.y))
    }

    @Test
    fun scalingKeepsTheOppositeCornerFixed() {
        val rect = PaintBounds(0f, 0f, 100f, 100f)

        val (scaled, transform) = PaintShapePolicy.scaleRect(rect, cornerIndex = 0, newX = -50f, newY = -50f)

        // 对角 (100,100) 不动
        assertEquals(100f, scaled.right, 0.001f)
        assertEquals(100f, scaled.bottom, 0.001f)
        // 被拖的角跟着手指走
        assertEquals(-50f, scaled.left, 0.001f)
        assertEquals(-50f, scaled.top, 0.001f)
        // 变换把原来的角送到新位置
        val moved = transform.apply(0f, 0f)
        assertEquals(-50f, moved.x, 0.001f)
        assertEquals(-50f, moved.y, 0.001f)
    }

    @Test
    fun scalingIsClampedSoItCannotCollapseToNothing() {
        val rect = PaintBounds(0f, 0f, 100f, 100f)

        val (scaled, _) = PaintShapePolicy.scaleRect(rect, cornerIndex = 0, newX = 100f, newY = 100f)

        assertTrue("缩到零会让选区消失，得有下限", scaled.width >= 1f)
    }

    @Test
    fun theDragKeepsTheOriginItStartedFrom() {
        val drag = PaintShapeDrag(
            origin = PaintPoint(x = 0f, y = 0f, pressure = 1f, timeMs = 0L),
            kind = PaintStrokeKind.Ellipse,
        )

        val first = drag.preview(PaintPoint(x = 100f, y = 60f, pressure = 1f, timeMs = 0L))
        // 椭圆的点列第一个点在右端，不是原点 —— 所以原点得另外记着
        assertEquals(100f, first.first().x, 0.5f)

        // 再拖一下，预览仍然以最初按下的那个点为准
        val second = drag.preview(PaintPoint(x = 200f, y = 120f, pressure = 1f, timeMs = 0L))
        assertEquals(0f, second.minOf { it.x }, 0.5f)
        assertEquals(0f, second.minOf { it.y }, 0.5f)
        assertEquals(200f, second.maxOf { it.x }, 0.5f)
    }

    @Test
    fun aDraggedRectangleStartsAtTheCornerItWasPressedAt() {
        val drag = PaintShapeDrag(
            origin = PaintPoint(x = 10f, y = 20f, pressure = 1f, timeMs = 0L),
            kind = PaintStrokeKind.Rectangle,
        )

        val preview = drag.preview(PaintPoint(x = 110f, y = 70f, pressure = 1f, timeMs = 0L))

        assertEquals(10f, preview.first().x, 0.001f)
        assertEquals(20f, preview.first().y, 0.001f)
        assertEquals(110f, preview[1].x, 0.001f)
    }
}
