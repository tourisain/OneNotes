package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintPoint
import com.tourisain.onenotes.domain.model.PaintStroke
import com.tourisain.onenotes.domain.model.PaintTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintSelectionPolicyTest {
    private fun stroke(x: Float, y: Float) = PaintStroke(
        points = listOf(PaintPoint(x = x, y = y, pressure = 1f, timeMs = 0L)),
        color = 0xFF1D1B18.toInt(),
        width = 4f,
        tool = PaintTool.Pen,
    )

    private val layers = listOf(
        PaintLayer(id = "l1", strokes = listOf(stroke(10f, 10f), stroke(200f, 200f))),
        PaintLayer(id = "l2", strokes = listOf(stroke(100f, 100f))),
    )

    private fun rect(left: Float, top: Float, right: Float, bottom: Float) =
        PaintBounds(left, top, right, bottom)

    @Test
    fun pickingFindsStrokesInsideTheRect() {
        val picked = PaintSelectionPolicy.pick(rect(0f, 0f, 50f, 50f), layers)

        assertEquals(listOf(PickedStroke(0, 0)), picked)
    }

    @Test
    fun pickingFindsStrokesInEveryLayer() {
        val picked = PaintSelectionPolicy.pick(rect(0f, 0f, 150f, 150f), layers)

        assertEquals(listOf(PickedStroke(0, 0), PickedStroke(1, 0)), picked)
    }

    @Test
    fun pickingIgnoresHiddenLayers() {
        val hidden = listOf(layers[0], layers[1].copy(isVisible = false))

        val picked = PaintSelectionPolicy.pick(rect(0f, 0f, 150f, 150f), hidden)

        assertEquals(listOf(PickedStroke(0, 0)), picked)
    }

    @Test
    fun pickingFindsNothingWhenTheRectMissesEverything() {
        assertTrue(PaintSelectionPolicy.pick(rect(500f, 500f, 600f, 600f), layers).isEmpty())
    }

    @Test
    fun transformMovesOnlyThePickedStrokes() {
        val picked = PaintSelectionPolicy.pick(rect(0f, 0f, 50f, 50f), layers)

        val moved = PaintSelectionPolicy.transform(layers, picked, PaintTransform(translateX = 5f, translateY = -3f))

        assertEquals(15f, moved[0].strokes[0].points[0].x, 0.001f)
        assertEquals(7f, moved[0].strokes[0].points[0].y, 0.001f)
        assertEquals(200f, moved[0].strokes[1].points[0].x, 0.001f)
        assertEquals(100f, moved[1].strokes[0].points[0].x, 0.001f)
    }

    @Test
    fun transformScalesAroundTheAnchorSoTheAnchorStaysPut() {
        val picked = PaintSelectionPolicy.pick(rect(0f, 0f, 50f, 50f), layers)

        val scaled = PaintSelectionPolicy.transform(
            layers,
            picked,
            PaintTransform().around(anchorX = 10f, anchorY = 10f, scaleFactor = 2f),
        )

        assertEquals(10f, scaled[0].strokes[0].points[0].x, 0.001f)
        assertEquals(10f, scaled[0].strokes[0].points[0].y, 0.001f)
    }

    @Test
    fun scalingASelectionThickensTheStrokesToo() {
        val picked = PaintSelectionPolicy.pick(rect(0f, 0f, 50f, 50f), layers)

        val scaled = PaintSelectionPolicy.transform(
            layers,
            picked,
            PaintTransform().around(anchorX = 10f, anchorY = 10f, scaleFactor = 2f),
        )

        assertEquals(8f, scaled[0].strokes[0].width, 0.001f)
    }

    @Test
    fun movingASelectionKeepsTheStrokeWidth() {
        val picked = PaintSelectionPolicy.pick(rect(0f, 0f, 50f, 50f), layers)

        val moved = PaintSelectionPolicy.transform(layers, picked, PaintTransform(translateX = 5f))

        assertEquals(4f, moved[0].strokes[0].width, 0.001f)
    }

    @Test
    fun transformLeavesEverythingAloneWhenNothingIsPicked() {
        assertEquals(layers, PaintSelectionPolicy.transform(layers, emptyList(), PaintTransform(translateX = 9f)))
    }

    @Test
    fun deleteRemovesThePickedStrokes() {
        val picked = PaintSelectionPolicy.pick(rect(0f, 0f, 50f, 50f), layers)

        val after = PaintSelectionPolicy.delete(layers, picked)

        assertEquals(1, after[0].strokes.size)
        assertEquals(1, after[1].strokes.size)
    }

    @Test
    fun theSelectionRectFollowsTheTransform() {
        val rect = PaintSelectionPolicy.transformRect(
            rect(0f, 0f, 100f, 100f),
            PaintTransform(translateX = 10f, translateY = 20f),
        )

        assertEquals(10f, rect.left, 0.001f)
        assertEquals(20f, rect.top, 0.001f)
        assertEquals(110f, rect.right, 0.001f)
        assertEquals(120f, rect.bottom, 0.001f)
    }

    @Test
    fun selectionBoundsCoverThePickedStrokes() {
        val picked = PaintSelectionPolicy.pick(rect(0f, 0f, 150f, 150f), layers)

        val bounds = PaintSelectionPolicy.selectionBounds(layers, picked)

        assertEquals(8f, bounds?.left ?: -1f, 0.001f)
        assertEquals(8f, bounds?.top ?: -1f, 0.001f)
        assertEquals(102f, bounds?.right ?: -1f, 0.001f)
        assertEquals(102f, bounds?.bottom ?: -1f, 0.001f)
    }

    @Test
    fun aRectDraggedUpwardsStillWorks() {
        val rect = PaintGeometryPolicy.rectOf(100f, 100f, 20f, 20f)

        assertEquals(20f, rect.left, 0.001f)
        assertEquals(20f, rect.top, 0.001f)
        assertEquals(100f, rect.right, 0.001f)
        assertEquals(100f, rect.bottom, 0.001f)
    }

    @Test
    fun touchingBoxesCountAsIntersecting() {
        assertTrue(PaintGeometryPolicy.intersects(rect(0f, 0f, 10f, 10f), rect(10f, 10f, 20f, 20f)))
        assertFalse(PaintGeometryPolicy.intersects(rect(0f, 0f, 10f, 10f), rect(11f, 11f, 20f, 20f)))
    }
}
