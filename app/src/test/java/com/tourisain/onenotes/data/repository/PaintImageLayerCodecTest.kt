package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.domain.model.PaintImage
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintPaperType
import com.tourisain.onenotes.domain.model.PaintPoint
import com.tourisain.onenotes.domain.model.PaintStroke
import com.tourisain.onenotes.domain.model.PaintTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 图片图层的编解码。
 *
 * 关键契约：
 * - 图片**不进这一列**，只记文件在哪 —— 一列塞不下大 blob
 *   （Android 游标窗口 2 MB，一份十几页的 PDF 能把这一行撑到 9 MB，整幅画就读不回来）；
 * - 老画作（没有 image 段）一个都不能丢；
 * - 缺字段时按没有图片处理，不抛异常。
 */
class PaintImageLayerCodecTest {
    private val layer = PaintLayer(
        id = "layer-1",
        kind = PaintLayerKind.Image,
        image = PaintImage(fileName = "doc-id/0.jpg", x = 12f, y = 340f, width = 1080f, height = 1520f),
    )

    @Test
    fun anImageLayerSurvivesTheRoundTrip() {
        val decoded = PaintDocumentCodec
            .decodeLayers(PaintDocumentCodec.encodeLayers(listOf(layer)))
            .single()

        assertEquals(PaintLayerKind.Image, decoded.kind)
        assertEquals("doc-id/0.jpg", decoded.image!!.fileName)
        assertEquals(12f, decoded.image!!.x, 0.001f)
        assertEquals(340f, decoded.image!!.y, 0.001f)
        assertEquals(1080f, decoded.image!!.width, 0.001f)
        assertEquals(1520f, decoded.image!!.height, 0.001f)
    }

    @Test
    fun anOldLayerWithoutImageIsStillAStrokeLayer() {
        // 老画作长这样：没有 kind，也没有 image。
        val old = """
            [{"id":"l1","visible":true,"opacity":1.0,"blendMode":"Normal","strokes":[]}]
        """.trimIndent()

        val decoded = PaintDocumentCodec.decodeLayers(old).single()

        assertEquals(PaintLayerKind.Stroke, decoded.kind)
        assertNull(decoded.image)
    }

    @Test
    fun anImageWithoutAFileDegradesToNoImage() {
        val broken = """
            [{"id":"l1","kind":"Image","strokes":[],"image":{"x":0,"y":0,"width":10,"height":10}}]
        """.trimIndent()

        val decoded = PaintDocumentCodec.decodeLayers(broken).single()

        assertEquals(PaintLayerKind.Image, decoded.kind)
        assertNull(decoded.image)
    }

    @Test
    fun anImageWithoutSizeDegradesToNoImage() {
        val broken = """
            [{"id":"l1","kind":"Image","strokes":[],"image":{"file":"0.jpg","x":0,"y":0}}]
        """.trimIndent()

        assertNull(PaintDocumentCodec.decodeLayers(broken).single().image)
    }

    @Test
    fun theContentColumnKeepsImageLayers() {
        val content = PaintDocumentCodec.decodeContent(
            PaintDocumentCodec.encodeContent(
                layers = listOf(layer),
                paperType = PaintPaperType.Ruled,
                backgroundColor = 0xFFF6EEDC.toInt(),
            ),
        )

        assertEquals(1, content.layers.size)
        assertEquals(PaintLayerKind.Image, content.layers.single().kind)
        assertEquals("doc-id/0.jpg", content.layers.single().image!!.fileName)
    }

    @Test
    fun annotationsOnAnImageLayerSurviveTheRoundTrip() {
        // 导入的资料上直接圈点批注 —— 批注存在图片层里，必须原样存回去。
        // （以前图片层只画图不画笔画，写完一抬手字就没了。）
        val annotated = layer.copy(
            strokes = listOf(
                PaintStroke(
                    points = listOf(PaintPoint(120f, 340f, 1f, 0L)),
                    color = 0xFF1D1B18.toInt(),
                    width = 6f,
                    tool = PaintTool.Pen,
                ),
            ),
        )

        val decoded = PaintDocumentCodec
            .decodeLayers(PaintDocumentCodec.encodeLayers(listOf(annotated)))
            .single()

        assertEquals(PaintLayerKind.Image, decoded.kind)
        assertEquals(1, decoded.strokes.size)
        assertEquals(120f, decoded.strokes.single().points.single().x, 0.001f)
        assertEquals(340f, decoded.strokes.single().points.single().y, 0.001f)
    }
}
