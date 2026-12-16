package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintVideoPolicyTest {
    private val video = PaintVideo(
        fileName = "clip.mp4",
        x = 100f,
        y = 200f,
        width = 320f,
        height = 180f,
    )

    @Test
    fun timeIsShownAsMinutesAndSeconds() {
        assertEquals("0:00", formatVideoTime(0))
        assertEquals("0:07", formatVideoTime(7_000))
        assertEquals("1:05", formatVideoTime(65_000))
    }

    @Test
    fun longVideosAlsoShowHours() {
        assertEquals("1:00:00", formatVideoTime(3_600_000))
        assertEquals("2:03:04", formatVideoTime(7_384_000))
    }

    @Test
    fun negativePositionsDoNotBreakTheFormat() {
        assertEquals("0:00", formatVideoTime(-5_000))
    }

    @Test
    fun aNewVideoLandsInTheMiddleOfTheView() {
        val placed = PaintVideoPolicy.placed(
            fileName = "clip.mp4",
            videoWidth = 1920,
            videoHeight = 1080,
            viewportWidth = 1000f,
            viewportHeight = 2000f,
            canvasLeft = 50f,
            canvasTop = 70f,
        )
        assertEquals("clip.mp4", placed.fileName)
        // 宽度是视野的 42%。
        assertEquals(420f, placed.width, 0.001f)
        // 高度按 16:9 跟。
        assertEquals(236.25f, placed.height, 0.01f)
        // 水平居中、垂直居中（位置是画布坐标）。
        assertEquals(340f, placed.x, 0.001f)
        assertEquals(951.875f, placed.y, 0.001f)
    }

    @Test
    fun resizingKeepsTheVideoRatio() {
        val resized = PaintVideoPolicy.resized(video, 640f)
        assertEquals(640f, resized.width, 0.001f)
        // 320:180 = 16:9 → 640 宽对应 360 高，画面不变形。
        assertEquals(360f, resized.height, 0.001f)
    }

    @Test
    fun resizingIsClampedToSaneSizes() {
        assertEquals(PaintVideoPolicy.MIN_WIDTH, PaintVideoPolicy.resized(video, 1f).width, 0.001f)
        assertEquals(PaintVideoPolicy.MAX_WIDTH, PaintVideoPolicy.resized(video, 99_999f).width, 0.001f)
    }

    @Test
    fun movingShiftsThePosition() {
        val moved = PaintVideoPolicy.moved(video, 30f, -40f)
        assertEquals(130f, moved.x, 0.001f)
        assertEquals(160f, moved.y, 0.001f)
    }

    @Test
    fun switchingModesKeepsTheVideoWhereItIs() {
        val floating = PaintVideoPolicy.toFloating(video, 640f, 360f)
        assertTrue(floating.floating)
        assertEquals(640f, floating.x, 0.001f)
        assertEquals(360f, floating.y, 0.001f)

        val paper = PaintVideoPolicy.toPaper(floating, 120f, 80f)
        assertFalse(paper.floating)
        assertEquals(120f, paper.x, 0.001f)
        assertEquals(80f, paper.y, 0.001f)
    }

    @Test
    fun aFloatingVideoCannotBeDraggedOutOfTheScreen() {
        val floating = video.copy(x = 5000f, y = -900f, floating = true)
        val clamped = PaintVideoPolicy.clampedToScreen(
            video = floating,
            viewportWidth = 1080f,
            viewportHeight = 2000f,
        )
        assertTrue(clamped.x <= 1080f)
        assertTrue(clamped.y > -900f)
    }

    @Test
    fun aPaperVideoIsNotClamped() {
        // 贴纸在纸上，缩小画布就能找回来 —— 不动它的位置。
        val clamped = PaintVideoPolicy.clampedToScreen(
            video = video.copy(x = 5000f),
            viewportWidth = 1080f,
            viewportHeight = 2000f,
        )
        assertEquals(5000f, clamped.x, 0.001f)
    }

    @Test
    fun theVideoLayerIsFoundAmongTheLayers() {
        val layers = listOf(
            PaintLayer(id = "a"),
            PaintLayer(id = "v", kind = PaintLayerKind.Video, video = video),
        )
        assertEquals("v", PaintVideoPolicy.videoLayer(layers)?.id)
        assertEquals(video, PaintVideoPolicy.videoOf(layers))
        assertNull(PaintVideoPolicy.videoOf(listOf(PaintLayer(id = "a"))))
    }
}
