package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 视频图层的编解码。
 *
 * 关键契约：
 * - 视频**不进这一列**，只记文件在哪与摆在多大；
 * - 老画作（没有 video 段）一个都不能丢；
 * - 缺字段时按没有视频处理，不抛异常。
 */
class PaintVideoLayerCodecTest {
    private val layer = PaintLayer(
        id = "video-1",
        kind = PaintLayerKind.Video,
        video = PaintVideo(
            fileName = "clip.mp4",
            x = 40f,
            y = 90f,
            width = 320f,
            height = 180f,
            floating = true,
            locked = true,
        ),
    )

    @Test
    fun aVideoLayerSurvivesTheRoundTrip() {
        val decoded = PaintDocumentCodec
            .decodeLayers(PaintDocumentCodec.encodeLayers(listOf(layer)))
            .single()

        assertEquals(PaintLayerKind.Video, decoded.kind)
        val video = decoded.video!!
        assertEquals("clip.mp4", video.fileName)
        assertEquals(40f, video.x, 0.001f)
        assertEquals(90f, video.y, 0.001f)
        assertEquals(320f, video.width, 0.001f)
        assertEquals(180f, video.height, 0.001f)
        assertTrue(video.floating)
        assertTrue(video.locked)
    }

    @Test
    fun anOldLayerWithoutVideoIsStillAStrokeLayer() {
        // 老画作长这样：没有 kind，也没有 video。
        val old = """
            [{"id":"l1","visible":true,"opacity":1.0,"blendMode":"Normal","strokes":[]}]
        """.trimIndent()

        val decoded = PaintDocumentCodec.decodeLayers(old).single()

        assertEquals(PaintLayerKind.Stroke, decoded.kind)
        assertNull(decoded.video)
    }

    @Test
    fun aVideoWithoutAFileDegradesToNoVideo() {
        val broken = """
            [{"id":"l1","kind":"Video","strokes":[],"video":{"x":0,"y":0,"width":10,"height":10}}]
        """.trimIndent()

        val decoded = PaintDocumentCodec.decodeLayers(broken).single()

        assertNull(decoded.video)
    }
}
