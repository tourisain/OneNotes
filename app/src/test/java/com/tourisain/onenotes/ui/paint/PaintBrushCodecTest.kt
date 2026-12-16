package com.tourisain.onenotes.ui.paint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintBrushCodecTest {
    @Test
    fun theDefaultBrushesSurviveARoundTrip() {
        val brushes = defaultPaintBrushes()

        val decoded = PaintBrushCodec.decode(PaintBrushCodec.encode(brushes))

        assertEquals(brushes, decoded)
    }

    @Test
    fun everyBrushHasItsOwnColor() {
        val colors = defaultPaintBrushes().map { it.color }

        assertEquals(colors.size, colors.distinct().size)
    }

    @Test
    fun anEditedBrushKeepsItsParameters() {
        val edited = defaultPaintBrushes().first().copy(
            color = 0xFF123456.toInt(),
            width = 17f,
            stability = 0.9f,
            tipSharpness = 0.2f,
            pressureSensitivity = 0.7f,
            concentration = 0.4f,
        )

        val decoded = PaintBrushCodec.decode(PaintBrushCodec.encode(listOf(edited)))

        assertEquals(listOf(edited), decoded)
    }

    @Test
    fun brokenJsonFallsBackToTheDefaultBrushes() {
        assertEquals(defaultPaintBrushes(), PaintBrushCodec.decode("not json at all"))
        assertEquals(defaultPaintBrushes(), PaintBrushCodec.decode(""))
        assertEquals(defaultPaintBrushes(), PaintBrushCodec.decode("{}"))
        assertEquals(defaultPaintBrushes(), PaintBrushCodec.decode("{\"brushes\":[]}"))
    }

    @Test
    fun missingFieldsFallBackToTheDefaults() {
        val decoded = PaintBrushCodec.decode("{\"brushes\":[{\"id\":\"only-id\"}]}")

        assertEquals(1, decoded.size)
        assertEquals("only-id", decoded.first().id)
        assertEquals(8f, decoded.first().width, 0.001f)
        assertEquals(0xFF1D1B18.toInt(), decoded.first().color)
        assertTrue(decoded.first().stability in 0f..1f)
        assertTrue(decoded.first().concentration in 0f..1f)
    }

    @Test
    fun aBrushWithoutAnIdIsDropped() {
        val decoded = PaintBrushCodec.decode(
            "{\"brushes\":[{\"nameKey\":\"colorCrimson\"},{\"id\":\"good\"}]}",
        )

        assertEquals(1, decoded.size)
        assertEquals("good", decoded.first().id)
    }
}
