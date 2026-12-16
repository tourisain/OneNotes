package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintBlendMode
import com.tourisain.onenotes.domain.model.PaintImage
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintPaperType
import com.tourisain.onenotes.domain.model.PaintPoint
import com.tourisain.onenotes.domain.model.PaintStroke
import com.tourisain.onenotes.domain.model.PaintTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintExportPolicyTest {
    private fun stroke(x: Float, y: Float, width: Float = 6f) = PaintStroke(
        points = listOf(PaintPoint(x = x, y = y, pressure = 1f, timeMs = 0L)),
        color = 0xFF1D1B18.toInt(),
        width = width,
        tool = PaintTool.Pen,
    )

    @Test
    fun anEmptyCanvasHasNothingToExport() {
        assertNull(PaintExportPolicy.plan(emptyList()))
        assertNull(PaintExportPolicy.plan(listOf(PaintLayer(id = "l1"))))
    }

    @Test
    fun hiddenLayersAreNotExported() {
        val layers = listOf(PaintLayer(id = "l1", isVisible = false, strokes = listOf(stroke(10f, 10f))))

        assertNull(PaintExportPolicy.plan(layers))
    }

    @Test
    fun thePlanCoversTheArtworkPlusPadding() {
        val layers = listOf(PaintLayer(id = "l1", strokes = listOf(stroke(10f, 10f), stroke(110f, 60f))))

        val plan = PaintExportPolicy.plan(layers, padding = 20)

        assertNotNull(plan)
        // 笔画宽 6 → 轮廓从 x=7 到 x=113
        assertTrue(plan!!.width >= 106 + 40)
        assertTrue(plan.height >= 53 + 40)
    }

    @Test
    fun theOffsetMovesTheArtworkToTheTopLeft() {
        val layers = listOf(PaintLayer(id = "l1", strokes = listOf(stroke(50f, 60f, width = 10f))))

        val plan = PaintExportPolicy.plan(layers, padding = 5)

        assertNotNull(plan)
        // 笔宽 10 → 轮廓左边界 x=45，偏移后正好落在 padding 上
        assertEquals(5f, plan!!.offsetX + 45f, 0.001f)
        assertEquals(5f, plan.offsetY + 55f, 0.001f)
    }

    @Test
    fun everyLayerKeepsItsOwnOpacityAndBlendMode() {
        val layers = listOf(
            PaintLayer(id = "l1", strokes = listOf(stroke(10f, 10f))),
            PaintLayer(
                id = "l2",
                opacity = 0.4f,
                blendMode = PaintBlendMode.Multiply,
                strokes = listOf(stroke(20f, 20f)),
            ),
        )

        val plan = PaintExportPolicy.plan(layers)

        assertNotNull(plan)
        assertEquals(2, plan!!.strokes.size)
        assertEquals(1f, plan.strokes[0].alpha, 0.001f)
        assertEquals(PaintBlendMode.Normal, plan.strokes[0].blendMode)
        assertEquals(0.4f, plan.strokes[1].alpha, 0.001f)
        assertEquals(PaintBlendMode.Multiply, plan.strokes[1].blendMode)
    }

    @Test
    fun thePlanNeverGetsHuge() {
        val layers = listOf(PaintLayer(id = "l1", strokes = listOf(stroke(0f, 0f), stroke(99999f, 99999f))))

        val plan = PaintExportPolicy.plan(layers)

        assertNotNull(plan)
        assertTrue(plan!!.width <= PaintExportPolicy.MAX_DIMENSION)
        assertTrue(plan.height <= PaintExportPolicy.MAX_DIMENSION)
    }

    @Test
    fun thePlanCarriesThePaperSettings() {
        val layers = listOf(PaintLayer(id = "l1", strokes = listOf(stroke(10f, 10f))))

        val plan = PaintExportPolicy.plan(
            layers = layers,
            paperType = PaintPaperType.Dots,
            backgroundColor = 0xFFE3EDF7.toInt(),
        )

        assertNotNull(plan)
        assertEquals(PaintPaperType.Dots, plan!!.paperType)
        assertEquals(0xFFE3EDF7.toInt(), plan.backgroundColor)
    }

    @Test
    fun imageLayersAreExportedToo() {
        val layers = listOf(
            PaintLayer(
                id = "img",
                kind = PaintLayerKind.Image,
                opacity = 0.6f,
                image = PaintImage("doc/0.jpg", 0f, 0f, 1080f, 1520f),
            ),
        )

        val plan = PaintExportPolicy.plan(layers)

        assertNotNull(plan)
        assertEquals(1, plan!!.images.size)
        assertEquals("doc/0.jpg", plan.images[0].fileName)
        assertEquals(1080f, plan.images[0].width, 0.001f)
        assertEquals(1520f, plan.images[0].height, 0.001f)
        assertEquals(0.6f, plan.images[0].alpha, 0.001f)
    }

    @Test
    fun annotationsOnAnImageLayerAreExportedToo() {
        // 导入的资料上直接圈点批注 —— 批注必须跟着进导出图，不能被整张图盖掉。
        val layers = listOf(
            PaintLayer(
                id = "img",
                kind = PaintLayerKind.Image,
                image = PaintImage("doc/0.jpg", 0f, 0f, 1080f, 1520f),
                strokes = listOf(stroke(100f, 200f)),
            ),
        )

        val plan = PaintExportPolicy.plan(layers)

        assertNotNull(plan)
        assertEquals(1, plan!!.images.size)
        assertEquals(1, plan.strokes.size)
    }

    @Test
    fun anAnnotationOutsideTheImageStillWidensTheExportedArea() {
        // 批注落在图外面时，导出范围要把它包进去 —— 否则批注会被裁掉。
        val layers = listOf(
            PaintLayer(
                id = "img",
                kind = PaintLayerKind.Image,
                image = PaintImage("doc/0.jpg", 0f, 0f, 1080f, 1520f),
                strokes = listOf(stroke(2000f, 2000f)),
            ),
        )

        val plan = PaintExportPolicy.plan(layers)

        assertNotNull(plan)
        assertTrue(plan!!.width >= 2000)
        assertTrue(plan.height >= 2000)
    }

    @Test
    fun aTallPaintingIsScaledDownInsteadOfCutOff() {
        // 多页 PDF 导进来就是又高又长的一张 —— 截断的话导出图只剩前面几页。
        val layers = listOf(
            PaintLayer(
                id = "doc",
                kind = PaintLayerKind.Image,
                image = PaintImage("doc/0.jpg", 0f, 0f, 1080f, 20000f),
            ),
        )

        val plan = PaintExportPolicy.plan(layers)

        assertNotNull(plan)
        assertTrue(plan!!.scale < 1f)
        assertTrue(plan.height <= PaintExportPolicy.MAX_DIMENSION)
    }
}
