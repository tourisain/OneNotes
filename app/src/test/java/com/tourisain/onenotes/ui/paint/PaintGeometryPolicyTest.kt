package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import com.tourisain.onenotes.domain.model.PaintStroke
import com.tourisain.onenotes.domain.model.PaintTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintGeometryPolicyTest {
    private fun stroke(
        points: List<PaintPoint>,
        width: Float = 4f,
    ) = PaintStroke(
        points = points,
        color = 0xFF1D1B18.toInt(),
        width = width,
        tool = PaintTool.Pen,
    )

    private fun point(x: Float, y: Float) = PaintPoint(x = x, y = y, pressure = 1f, timeMs = 0L)

    @Test
    fun pointsOnTheCanvasEdgeCountAsInside() {
        assertTrue(PaintGeometryPolicy.isInsideCanvas(0f, 0f, 100f, 200f))
        assertTrue(PaintGeometryPolicy.isInsideCanvas(100f, 200f, 100f, 200f))
        assertTrue(PaintGeometryPolicy.isInsideCanvas(50f, 100f, 100f, 200f))
    }

    @Test
    fun pointsOutsideTheCanvasAreRejected() {
        assertFalse(PaintGeometryPolicy.isInsideCanvas(-0.5f, 10f, 100f, 200f))
        assertFalse(PaintGeometryPolicy.isInsideCanvas(10f, -0.5f, 100f, 200f))
        assertFalse(PaintGeometryPolicy.isInsideCanvas(100.5f, 10f, 100f, 200f))
        assertFalse(PaintGeometryPolicy.isInsideCanvas(10f, 200.5f, 100f, 200f))
    }

    @Test
    fun undoNeedsAtLeastOneStroke() {
        assertFalse(PaintGeometryPolicy.canUndo(0))
        assertFalse(PaintGeometryPolicy.canUndo(-1))
        assertTrue(PaintGeometryPolicy.canUndo(1))
        assertTrue(PaintGeometryPolicy.canUndo(42))
    }

    @Test
    fun boundsCoverEveryStrokePlusHalfItsWidth() {
        val strokes = listOf(
            stroke(listOf(point(10f, 20f)), width = 4f),
            stroke(listOf(point(100f, 50f)), width = 10f),
        )

        val bounds = PaintGeometryPolicy.bounds(strokes)

        assertEquals(PaintBounds(left = 8f, top = 18f, right = 105f, bottom = 55f), bounds)
    }

    @Test
    fun boundsAreNullWhenNothingWasDrawn() {
        assertNull(PaintGeometryPolicy.bounds(emptyList()))
        assertNull(PaintGeometryPolicy.bounds(listOf(stroke(emptyList()))))
    }

    @Test
    fun boundsIgnorePointsThatCannotBeRendered() {
        val strokes = listOf(
            stroke(listOf(point(Float.NaN, 10f), point(20f, 30f))),
        )

        val bounds = PaintGeometryPolicy.bounds(strokes)

        assertEquals(PaintBounds(left = 18f, top = 28f, right = 22f, bottom = 32f), bounds)
    }
}
