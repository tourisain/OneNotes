package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.domain.model.PaintBlendMode
import com.tourisain.onenotes.domain.model.PaintDocument
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintPaperType
import com.tourisain.onenotes.domain.model.PaintPoint
import com.tourisain.onenotes.domain.model.PaintStroke
import com.tourisain.onenotes.domain.model.PaintTool
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintDocumentCodecTest {
    private val penStroke = PaintStroke(
        points = listOf(
            PaintPoint(x = 12.5f, y = 40.25f, pressure = 1f, timeMs = 1_000L),
            PaintPoint(x = 80f, y = 90.5f, pressure = 0.75f, timeMs = 1_016L),
        ),
        color = 0xFF1D1B18.toInt(),
        width = 6f,
        tool = PaintTool.Pen,
    )

    private val eraserStroke = PaintStroke(
        points = listOf(PaintPoint(x = 5f, y = 6f, pressure = 1f, timeMs = 2_000L)),
        color = 0xFFFFFFFF.toInt(),
        width = 28f,
        tool = PaintTool.Eraser,
    )

    private val layer = PaintLayer(
        id = "layer-1",
        isVisible = true,
        opacity = 1f,
        blendMode = PaintBlendMode.Normal,
        strokes = listOf(penStroke, eraserStroke),
    )

    private val document = PaintDocument(
        id = "doc-1",
        title = "My painting",
        createdAt = 1_700_000_000_000L,
        updatedAt = 1_700_000_060_000L,
        layers = listOf(layer),
    )

    @Test
    fun documentSurvivesAJsonRoundTrip() {
        val decoded = PaintDocumentCodec.decode(PaintDocumentCodec.encode(document))

        assertEquals(document, decoded)
    }

    @Test
    fun emptyDocumentRoundTripsWithoutLayers() {
        val empty = document.copy(layers = emptyList())

        val decoded = PaintDocumentCodec.decode(PaintDocumentCodec.encode(empty))

        assertEquals(empty, decoded)
        assertEquals("[]", PaintDocumentCodec.encodeLayers(emptyList()))
    }

    @Test
    fun layerPropertiesSurviveTheRoundTrip() {
        val mixed = document.copy(
            layers = listOf(
                layer.copy(id = "bottom", isVisible = false, opacity = 0.4f, blendMode = PaintBlendMode.Multiply),
                layer.copy(id = "top", opacity = 0.75f, blendMode = PaintBlendMode.Screen),
            ),
        )

        val decoded = PaintDocumentCodec.decode(PaintDocumentCodec.encode(mixed))

        assertEquals(mixed, decoded)
    }

    @Test
    fun strokesSurviveAJsonRoundTripOnTheirOwn() {
        val encoded = PaintDocumentCodec.encodeStrokes(layer.strokes)

        assertEquals(layer.strokes, PaintDocumentCodec.decodeStrokes(encoded))
    }

    @Test
    fun malformedJsonDecodesToNullInsteadOfAnEmptyDocument() {
        assertNull(PaintDocumentCodec.decode("not json at all"))
        assertNull(PaintDocumentCodec.decode("[]"))
        assertNull(PaintDocumentCodec.decode("{}"))
    }

    @Test
    fun malformedStrokeJsonDegradesToNoStrokes() {
        assertTrue(PaintDocumentCodec.decodeStrokes("not json at all").isEmpty())
        assertTrue(PaintDocumentCodec.decodeStrokes("").isEmpty())
        assertTrue(PaintDocumentCodec.decodeStrokes("{}").isEmpty())
    }

    @Test
    fun strokesWithoutRenderablePointsAreDropped() {
        val broken = listOf(
            penStroke.copy(points = listOf(PaintPoint(x = Float.NaN, y = 1f, pressure = 1f, timeMs = 1L))),
            eraserStroke,
        )

        val decoded = PaintDocumentCodec.decodeStrokes(PaintDocumentCodec.encodeStrokes(broken))

        assertEquals(listOf(eraserStroke), decoded)
    }

    // ---------------- v1 兼容：老格式存的是笔画数组 ----------------

    @Test
    fun legacyStrokeArrayDecodesAsASingleLayer() {
        val legacy = PaintDocumentCodec.encodeStrokes(layer.strokes)

        val decoded = PaintDocumentCodec.decodeLayers(legacy)

        assertEquals(1, decoded.size)
        assertEquals(layer.strokes, decoded[0].strokes)
        assertEquals(PaintDocumentCodec.LEGACY_LAYER_ID, decoded[0].id)
    }

    @Test
    fun legacyEmptyStrokeArrayDecodesToNoLayers() {
        assertTrue(PaintDocumentCodec.decodeLayers("[]").isEmpty())
    }

    @Test
    fun malformedLayerJsonDegradesToNoLayers() {
        assertTrue(PaintDocumentCodec.decodeLayers("not json at all").isEmpty())
        assertTrue(PaintDocumentCodec.decodeLayers("").isEmpty())
        assertTrue(PaintDocumentCodec.decodeLayers("{}").isEmpty())
    }

    @Test
    fun layerWithBrokenStrokesIsStillKept() {
        val broken = JSONArray()
            .put(JSONObject().put("id", "layer-x").put("strokes", "not an array"))
            .toString()

        val decoded = PaintDocumentCodec.decodeLayers(broken)

        assertEquals(1, decoded.size)
        assertEquals("layer-x", decoded[0].id)
        assertTrue(decoded[0].strokes.isEmpty())
    }

    // ---------------- 纸张设置 ----------------

    @Test
    fun paperSettingsSurviveTheRoundTrip() {
        val painted = document.copy(
            paperType = PaintPaperType.Grid,
            backgroundColor = 0xFFE3EDF7.toInt(),
        )

        val decoded = PaintDocumentCodec.decode(PaintDocumentCodec.encode(painted))

        assertEquals(painted, decoded)
    }

    @Test
    fun theContentRoundTripKeepsThePaperSettings() {
        val content = PaintDocumentCodec.encodeContent(
            layers = listOf(layer),
            paperType = PaintPaperType.Ruled,
            backgroundColor = 0xFFE4EFE2.toInt(),
        )

        val decoded = PaintDocumentCodec.decodeContent(content)

        assertEquals(listOf(layer), decoded.layers)
        assertEquals(PaintPaperType.Ruled, decoded.paperType)
        assertEquals(0xFFE4EFE2.toInt(), decoded.backgroundColor)
    }

    @Test
    fun legacyContentGetsTheDefaultPaper() {
        // 第 12 期之前这一列存的是裸的图层数组。
        val legacy = PaintDocumentCodec.encodeLayers(listOf(layer))

        val decoded = PaintDocumentCodec.decodeContent(legacy)

        assertEquals(listOf(layer), decoded.layers)
        assertEquals(PaintPaperType.Blank, decoded.paperType)
        assertEquals(PaintPaperType.FOLLOW_THEME_BACKGROUND, decoded.backgroundColor)
    }

    @Test
    fun contentWithoutPaperFieldsGetsTheDefaults() {
        val json = JSONObject()
            .put("layers", PaintDocumentCodec.encodeLayers(listOf(layer)))
            .toString()

        val decoded = PaintDocumentCodec.decodeContent(json)

        assertEquals(listOf(layer), decoded.layers)
        assertEquals(PaintPaperType.Blank, decoded.paperType)
        assertEquals(PaintPaperType.FOLLOW_THEME_BACKGROUND, decoded.backgroundColor)
    }
}
