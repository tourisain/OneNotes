package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintBrushPolicyTest {
    private fun brush(
        sharpness: Float = 0.6f,
        sensitivity: Float = 0.5f,
        concentration: Float = 1f,
    ) = PaintBrush(
        id = "test",
        nameKey = "colorGraphite",
        color = 0xFF1D1B18.toInt(),
        width = 20f,
        stability = 0.3f,
        tipSharpness = sharpness,
        pressureSensitivity = sensitivity,
        concentration = concentration,
    )

    @Test
    fun zeroSensitivityKeepsTheWidthFixed() {
        val (min, max) = PaintBrushPolicy.widthRatios(0f)

        assertEquals(1f, min, 0.001f)
        assertEquals(1f, max, 0.001f)
    }

    @Test
    fun fullSensitivityUsesTheEngineFloor() {
        val (min, max) = PaintBrushPolicy.widthRatios(1f)

        assertEquals(PaintBrushEngine.DEFAULT_MIN_WIDTH_RATIO, min, 0.001f)
        assertEquals(1f, max, 0.001f)
    }

    @Test
    fun higherSensitivityWidensThePressureRange() {
        val low = PaintBrushPolicy.widthRatios(0.2f).first
        val high = PaintBrushPolicy.widthRatios(0.8f).first

        assertTrue("灵敏度越高，压感影响的范围越大", high < low)
    }

    @Test
    fun sharperTipShortensTheTaper() {
        val blunt = PaintBrushPolicy.taperRatios(0f)
        val sharp = PaintBrushPolicy.taperRatios(1f)

        assertTrue("尖度越高，起笔 taper 越短", sharp.first < blunt.first)
        assertTrue("尖度越高，收笔 taper 越短", sharp.second < blunt.second)
    }

    @Test
    fun theSharpestTipMatchesTheEngineDefault() {
        val (start, end) = PaintBrushPolicy.taperRatios(1f)

        assertEquals(PaintBrushEngine.DEFAULT_TAPER_START_RATIO, start, 0.001f)
        assertEquals(PaintBrushEngine.DEFAULT_TAPER_END_RATIO, end, 0.001f)
    }

    @Test
    fun concentrationBecomesTheColorAlpha() {
        val opaque = PaintBrushPolicy.strokeColor(brush(concentration = 1f))
        val half = PaintBrushPolicy.strokeColor(brush(concentration = 0.5f))

        assertEquals(255, (opaque ushr 24) and 0xFF)
        assertEquals(128, (half ushr 24) and 0xFF)
        assertEquals(0x1D1B18, half and 0x00FFFFFF)
    }

    @Test
    fun bakedStrokeRendersWithTheSameShapeAsTheBrushProfile() {
        val brush = brush(sharpness = 0.6f, sensitivity = 0.5f)
        val points = (0..20).map {
            PaintPoint(x = it * 10f, y = 0f, pressure = 1f, timeMs = it * 10L)
        }
        val profile = brush.profile()

        val baked = PaintBrushPolicy.bakeShape(points, brush)
        val expected = PaintBrushEngine.radii(
            points = points,
            baseWidth = brush.width,
            minWidthRatio = profile.minWidthRatio,
            maxWidthRatio = profile.maxWidthRatio,
            taperStartRatio = profile.taperStartRatio,
            taperEndRatio = profile.taperEndRatio,
        )
        val actual = PaintBrushEngine.radii(
            points = baked,
            baseWidth = brush.width,
            minWidthRatio = PaintBrushProfile.DEFAULT.minWidthRatio,
            maxWidthRatio = PaintBrushProfile.DEFAULT.maxWidthRatio,
            taperStartRatio = PaintBrushProfile.DEFAULT.taperStartRatio,
            taperEndRatio = PaintBrushProfile.DEFAULT.taperEndRatio,
        )

        assertEquals(points.size, baked.size)
        for (index in points.indices) {
            assertEquals("第 $index 个点的半径对不上", expected[index], actual[index], 0.05f)
        }
    }

    @Test
    fun bakingKeepsTheGeometryAndStaysInRange() {
        val brush = brush()
        val points = (0..10).map {
            PaintPoint(x = it * 10f, y = it * 3f, pressure = 0.5f, timeMs = it * 10L)
        }

        val baked = PaintBrushPolicy.bakeShape(points, brush)

        assertEquals(points.size, baked.size)
        baked.forEachIndexed { index, point ->
            assertEquals(points[index].x, point.x, 0.001f)
            assertEquals(points[index].y, point.y, 0.001f)
            assertTrue("压力必须落在 0~1", point.pressure in 0f..1f)
        }
    }

    @Test
    fun anEmptyStrokeStaysEmpty() {
        assertTrue(PaintBrushPolicy.bakeShape(emptyList(), brush()).isEmpty())
    }
}
