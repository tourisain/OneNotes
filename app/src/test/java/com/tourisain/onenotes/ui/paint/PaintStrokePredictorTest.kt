package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintStrokePredictorTest {
    private fun point(x: Float, y: Float, timeMs: Long) =
        PaintPoint(x = x, y = y, pressure = 1f, timeMs = timeMs)

    /** 慢速移动：每 100ms 走 10px。 */
    private val slow = listOf(point(0f, 0f, 0L), point(10f, 0f, 100L), point(20f, 0f, 200L))

    /** 快速移动：每 10ms 走 10px。 */
    private val fast = listOf(point(0f, 0f, 0L), point(10f, 0f, 10L), point(20f, 0f, 20L))

    @Test
    fun slowMovementIsNotPredicted() {
        assertTrue(PaintStrokePredictor.predict(slow).isEmpty())
    }

    @Test
    fun fastMovementIsPredicted() {
        val predicted = PaintStrokePredictor.predict(fast)

        assertEquals(2, predicted.size)
    }

    @Test
    fun thePredictionContinuesInTheSameDirection() {
        val predicted = PaintStrokePredictor.predict(fast)

        assertTrue("预测点应该继续往右", predicted.all { it.x > 20f })
        assertTrue("预测点应该在同一条直线上", predicted.all { it.y == 0f })
    }

    @Test
    fun theNumberOfPredictedPointsIsLimited() {
        assertEquals(1, PaintStrokePredictor.predict(fast, maxPoints = 1).size)
        assertEquals(0, PaintStrokePredictor.predict(fast, maxPoints = 0).size)
    }

    @Test
    fun shortStrokesAreNotPredicted() {
        val pair = listOf(point(0f, 0f, 0L), point(10f, 0f, 10L))

        assertTrue(PaintStrokePredictor.predict(pair).isEmpty())
    }

    @Test
    fun thePredictionStaysCloseToTheStroke() {
        val predicted = PaintStrokePredictor.predict(fast)

        assertTrue("预测不能拖出怪尾巴", predicted.last().x <= 40f)
    }

    @Test
    fun thePredictionKeepsTheLastPressure() {
        val predicted = PaintStrokePredictor.predict(fast)

        assertEquals(1f, predicted.last().pressure, 0.001f)
    }
}
