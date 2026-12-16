package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintBrushEngineTest {
    private fun point(x: Float, y: Float, pressure: Float = 1f) =
        PaintPoint(x = x, y = y, pressure = pressure, timeMs = 0L)

    private fun boundsOf(vertices: List<BrushVertex>): Pair<Float, Float> {
        val xs = vertices.map { it.x }
        val ys = vertices.map { it.y }
        return (xs.max() - xs.min()) to (ys.max() - ys.min())
    }

    @Test
    fun emptyStrokeProducesNoOutline() {
        assertTrue(PaintBrushEngine.outline(emptyList(), baseWidth = 20f).isEmpty())
    }

    @Test
    fun unrenderablePointsAreDropped() {
        val outline = PaintBrushEngine.outline(
            listOf(point(Float.NaN, 10f), point(20f, 30f), point(Float.POSITIVE_INFINITY, 40f)),
            baseWidth = 20f,
        )

        assertEquals(1, outline.size)
    }

    @Test
    fun singleTapProducesARoundDot() {
        val outline = PaintBrushEngine.outline(listOf(point(50f, 60f)), baseWidth = 20f)

        assertEquals(1, outline.size)
        val (width, height) = boundsOf(outline[0])
        assertEquals(20f, width, 1f)
        assertEquals(20f, height, 1f)
    }

    @Test
    fun heavierPressureMakesTheStrokeWider() {
        val points = listOf(
            point(0f, 0f, pressure = 0f),
            point(50f, 0f, pressure = 1f),
            point(100f, 0f, pressure = 1f),
            point(150f, 0f, pressure = 0f),
        )

        val radii = PaintBrushEngine.radii(
            points = points,
            baseWidth = 20f,
            minWidthRatio = 0.15f,
            maxWidthRatio = 1f,
            taperStartRatio = 0f,
            taperEndRatio = 0f,
        )

        assertEquals(1.5f, radii[0], 0.01f)
        assertEquals(10f, radii[1], 0.01f)
        assertEquals(10f, radii[2], 0.01f)
        assertEquals(1.5f, radii[3], 0.01f)
    }

    @Test
    fun taperThinsBothEndsOfTheStroke() {
        val points = (0..10).map { point(it * 20f, 0f) }

        val radii = PaintBrushEngine.radii(
            points = points,
            baseWidth = 20f,
            minWidthRatio = 0.15f,
            maxWidthRatio = 1f,
            taperStartRatio = 0.2f,
            taperEndRatio = 0.2f,
        )

        assertEquals(0f, radii.first(), 0.001f)
        assertEquals(0f, radii.last(), 0.001f)
        assertTrue("中段应该最粗", radii.max() > 5f)
    }

    @Test
    fun straightStrokeIsOneSegment() {
        val points = (0..10).map { point(it * 20f, 0f) }

        val outline = PaintBrushEngine.outline(points, baseWidth = 20f)

        assertEquals(1, outline.size)
    }

    @Test
    fun sharpCornerBreaksTheStrokeInsteadOfCrossingIt() {
        // 转角超过 90 度：轮廓不该从拐角这头硬连到那头
        val points = listOf(point(0f, 0f), point(120f, 0f), point(60f, 50f))

        val outline = PaintBrushEngine.outline(points, baseWidth = 24f)

        assertEquals(2, outline.size)
    }

    @Test
    fun gentleTurnStaysOneSegment() {
        val points = listOf(point(0f, 0f), point(60f, 0f), point(120f, 40f))

        val outline = PaintBrushEngine.outline(points, baseWidth = 24f)

        assertEquals(1, outline.size)
    }

    @Test
    fun strokeNeverGetsWiderThanItsBaseWidth() {
        val points = (0..10).map { point(it * 20f, 0f, pressure = 1f) }

        val outline = PaintBrushEngine.outline(
            points = points,
            baseWidth = 20f,
            taperStartRatio = 0f,
            taperEndRatio = 0f,
        )

        val (_, height) = boundsOf(outline[0])
        assertEquals(20f, height, 1.5f)
    }
}
