package com.tourisain.onenotes.ui.paint

import org.junit.Assert.assertEquals
import org.junit.Test

class PaintCanvasTransformTest {
    private val transform = PaintCanvasTransform(viewportWidth = 1000f, viewportHeight = 2000f)

    @Test
    fun viewportCenterIsTheCanvasOrigin() {
        val origin = transform.screenToCanvas(500f, 1000f)

        assertEquals(0f, origin.x, 0.001f)
        assertEquals(0f, origin.y, 0.001f)
    }

    @Test
    fun screenToCanvasAndBackIsIdentity() {
        val canvas = transform.screenToCanvas(320f, 880f)

        val back = transform.canvasToScreen(canvas.x, canvas.y)

        assertEquals(320f, back.x, 0.001f)
        assertEquals(880f, back.y, 0.001f)
    }

    @Test
    fun zoomingKeepsTheAnchorPointWhereItIs() {
        val focusX = 300f
        val focusY = 700f
        val before = transform.screenToCanvas(focusX, focusY)

        val zoomed = transform.zoomed(factor = 2f, focusX = focusX, focusY = focusY)
        val after = zoomed.screenToCanvas(focusX, focusY)

        assertEquals(2f, zoomed.scale, 0.001f)
        assertEquals(before.x, after.x, 0.001f)
        assertEquals(before.y, after.y, 0.001f)
    }

    @Test
    fun zoomIsClampedToTheAllowedRange() {
        val zoomedIn = transform.zoomed(factor = 1000f, focusX = 500f, focusY = 1000f)
        val zoomedOut = transform.zoomed(factor = 0.0001f, focusX = 500f, focusY = 1000f)

        assertEquals(PaintCanvasTransform.MAX_SCALE, zoomedIn.scale, 0.001f)
        assertEquals(PaintCanvasTransform.MIN_SCALE, zoomedOut.scale, 0.001f)
    }

    @Test
    fun invalidZoomFactorIsIgnored() {
        assertEquals(transform, transform.zoomed(factor = 0f, focusX = 500f, focusY = 1000f))
        assertEquals(transform, transform.zoomed(factor = Float.NaN, focusX = 500f, focusY = 1000f))
    }

    @Test
    fun panningShiftsTheMapping() {
        val panned = transform.panned(dx = 50f, dy = -30f)

        val canvas = panned.screenToCanvas(500f, 1000f)

        assertEquals(-50f, canvas.x, 0.001f)
        assertEquals(30f, canvas.y, 0.001f)
    }
}
