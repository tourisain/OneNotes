package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintPaperType
import com.tourisain.onenotes.domain.model.PaintText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文字图层的编解码。
 *
 * 关键契约：
 * - **老画作（裸数组 / 没有 kind 字段）一个都不能丢** —— 仍读成笔画层；
 * - 文字层 encode → decode 全字段相等。
 */
class PaintTextLayerCodecTest {
    @Test
    fun aTextLayerSurvivesTheRoundTrip() {
        val layer = PaintLayer(
            id = "layer-1",
            kind = PaintLayerKind.Text,
            text = PaintText(
                content = "2025 年 6 月大学英语四级真题",
                x = 120f,
                y = 240f,
                fontSize = 36f,
                color = 0xFF1D1B18.toInt(),
                fontId = "PatrickHand-Regular",
            ),
        )

        val json = PaintDocumentCodec.encodeLayers(listOf(layer))
        val decoded = PaintDocumentCodec.decodeLayers(json).single()

        assertEquals(PaintLayerKind.Text, decoded.kind)
        assertEquals(layer.text, decoded.text)
        assertTrue(decoded.strokes.isEmpty())
    }

    @Test
    fun anOldLayerWithoutKindIsStillAStrokeLayer() {
        // 老画作长这样：没有 kind，也没有 text。
        val old = """
            [{"id":"l1","visible":true,"opacity":1.0,"blendMode":"Normal","strokes":[]}]
        """.trimIndent()

        val decoded = PaintDocumentCodec.decodeLayers(old).single()

        assertEquals(PaintLayerKind.Stroke, decoded.kind)
        assertEquals("", decoded.text.content)
    }

    @Test
    fun theLegacyBareArrayFormatStillDecodes() {
        // v1：整幅画是一个笔画数组。
        val legacy = """
            [{"color":-16777216,"width":6.0,"tool":"Pen","kind":"Freehand",
              "points":[{"x":1.0,"y":2.0,"pressure":1.0,"time":10}]}]
        """.trimIndent()

        val decoded = PaintDocumentCodec.decodeLayers(legacy)

        assertEquals(1, decoded.size)
        assertEquals(PaintLayerKind.Stroke, decoded.single().kind)
        assertEquals(1, decoded.single().strokes.size)
    }

    @Test
    fun aMissingTextSectionFallsBackToEmptyText() {
        val json = """
            [{"id":"l1","kind":"Text","strokes":[]}]
        """.trimIndent()

        val decoded = PaintDocumentCodec.decodeLayers(json).single()

        assertEquals(PaintLayerKind.Text, decoded.kind)
        assertEquals("", decoded.text.content)
        assertEquals(0f, decoded.text.x, 0.001f)
    }

    @Test
    fun contentWithNewlinesSurvivesEncoding() {
        val layer = PaintLayer(
            id = "l2",
            kind = PaintLayerKind.Text,
            text = PaintText(content = "第一行\n第二行\n第三行"),
        )

        val decoded = PaintDocumentCodec
            .decodeLayers(PaintDocumentCodec.encodeLayers(listOf(layer)))
            .single()

        assertEquals("第一行\n第二行\n第三行", decoded.text.content)
    }

    @Test
    fun theContentColumnKeepsTextLayers() {
        val layer = PaintLayer(
            id = "l3",
            kind = PaintLayerKind.Text,
            text = PaintText(content = "hello", fontSize = 20f),
        )

        val content = PaintDocumentCodec.decodeContent(
            PaintDocumentCodec.encodeContent(
                layers = listOf(layer),
                paperType = PaintPaperType.Ruled,
                backgroundColor = 0xFFF6EEDC.toInt(),
            ),
        )

        assertEquals(1, content.layers.size)
        assertEquals(PaintLayerKind.Text, content.layers.single().kind)
        assertEquals("hello", content.layers.single().text.content)
        assertEquals(PaintPaperType.Ruled, content.paperType)
    }
}
