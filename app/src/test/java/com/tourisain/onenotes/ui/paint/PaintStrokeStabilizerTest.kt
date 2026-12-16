package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PaintStrokeStabilizerTest {
    private fun point(x: Float, y: Float) = PaintPoint(x = x, y = y, pressure = 1f, timeMs = 0L)

    /** 一条直线，中间有一个抖动点。 */
    private val jittered = listOf(
        point(0f, 0f),
        point(10f, 4f),
        point(20f, 0f),
        point(30f, 0f),
        point(40f, 0f),
    )

    @Test
    fun stabilityZeroKeepsTheStrokeUntouched() {
        val stabilized = PaintStrokeStabilizer.stabilize(jittered, 0f)

        assertEquals(jittered, stabilized)
    }

    @Test
    fun higherStabilitySmoothsTheJitterMore() {
        val light = PaintStrokeStabilizer.stabilize(jittered, 0.3f)
        val heavy = PaintStrokeStabilizer.stabilize(jittered, 1f)

        assertTrue("稳定性越高，抖动抹得越平", abs(heavy[1].y) < abs(light[1].y))
        assertTrue("抖动应该被抹平", abs(heavy[1].y) < abs(jittered[1].y))
    }

    @Test
    fun theFirstAndLastPointsSurvive() {
        val stabilized = PaintStrokeStabilizer.stabilize(jittered, 1f)

        assertEquals(jittered.first(), stabilized.first())
        assertEquals(jittered.last(), stabilized.last())
    }

    @Test
    fun shortStrokesAreReturnedAsIs() {
        val single = listOf(point(1f, 2f))
        val pair = listOf(point(1f, 2f), point(3f, 4f))

        assertEquals(single, PaintStrokeStabilizer.stabilize(single, 1f))
        assertEquals(pair, PaintStrokeStabilizer.stabilize(pair, 1f))
    }

    @Test
    fun beautifyKeepsAStraightLineStraight() {
        val straight = listOf(point(0f, 0f), point(10f, 0f), point(20f, 0f), point(30f, 0f))

        val beautified = PaintStrokeStabilizer.beautify(straight, 1f)

        beautified.forEachIndexed { index, point ->
            assertEquals("第 $index 个点跑偏了", 0f, point.y, 0.001f)
        }
    }

    @Test
    fun beautifyPullsASpikeBack() {
        val spike = listOf(
            point(0f, 0f),
            point(10f, 20f),
            point(20f, 0f),
            point(30f, 0f),
        )

        val beautified = PaintStrokeStabilizer.beautify(spike, 1f)

        assertTrue("尖刺应该被拉回来", abs(beautified[1].y) < abs(spike[1].y))
    }

    @Test
    fun beautifyKeepsTheEndpoints() {
        val beautified = PaintStrokeStabilizer.beautify(jittered, 1f)

        assertEquals(jittered.first(), beautified.first())
        assertEquals(jittered.last(), beautified.last())
    }

    @Test
    fun beautifyWithZeroStabilityChangesNothing() {
        val beautified = PaintStrokeStabilizer.beautify(jittered, 0f)

        assertEquals(jittered, beautified)
    }
}
