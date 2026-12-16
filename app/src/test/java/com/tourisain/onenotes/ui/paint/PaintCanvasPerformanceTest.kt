package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintImage
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintPoint
import com.tourisain.onenotes.domain.model.PaintStroke
import com.tourisain.onenotes.domain.model.PaintTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导入的资料（二十多页 PDF）用起来要跟手，笔迹也要留住。
 *
 * 三条根因，各盯一条：
 * - **卡顿**：每帧全画二十多层 → 每帧解二十多张图（实测一帧 550ms）。
 *   修法是只画视口内的层。
 * - **字迹消失**：落笔写进了图片层，而图片层在画布上**只画图不画笔画**
 *   → 写完一抬手就没了（库里其实存着）。
 * - **批注与图片同层**：批注跟页面图挤在一层里，面板上认不出哪层有批注，
 *   也没法只把批注藏掉。第 31 期起批注单独成层（该页的专属批注层）。
 */
class PaintCanvasPerformanceTest {
    private fun imageLayer(id: String, y: Float) = PaintLayer(
        id = id,
        kind = PaintLayerKind.Image,
        // 真导入的页图是 1080×1528（实测值）。
        image = PaintImage(fileName = "doc/$id.jpg", x = 0f, y = y, width = 1080f, height = 1528f),
    )

    private fun strokeLayer(id: String, x: Float, y: Float) = PaintLayer(
        id = id,
        strokes = listOf(
            PaintStroke(
                points = listOf(PaintPoint(x, y, 1f, 0L)),
                color = 0xFF1D1B18.toInt(),
                width = 4f,
                tool = PaintTool.Pen,
            ),
        ),
    )

    /** 二十六页的 PDF —— 就是导入真题后画布上的样子。 */
    private val manyPages = (0 until 26).map { imageLayer("page-$it", it * 1552f) }

    @Test
    fun onlyThePagesInsideTheViewportAreDrawn() {
        // 视口只有 1600 高，二十六页从上往下排 —— 只有开头那几页碰得到视口。
        val visible = manyPages.filter {
            PaintLayerPolicy.isVisibleInViewport(
                layer = it,
                viewportLeft = 0f,
                viewportTop = 0f,
                viewportRight = 1080f,
                viewportBottom = 1600f,
            )
        }

        // 一帧只画视口里那几页，而不是二十六页 —— 这就是卡顿的解药。
        assertEquals(2, visible.size)
        assertEquals(listOf("page-0", "page-1"), visible.map { it.id })
    }

    @Test
    fun thePagesFarDownAreNotDrawn() {
        // 最后几页离视口十万八千里 —— 一帧里绝不能去解它们的图。
        val visible = manyPages.filter {
            PaintLayerPolicy.isVisibleInViewport(
                layer = it,
                viewportLeft = 0f,
                viewportTop = 0f,
                viewportRight = 1080f,
                viewportBottom = 1600f,
            )
        }

        assertFalse(visible.any { it.id == "page-25" })
    }

    @Test
    fun aPageThatIsPartlyVisibleIsStillDrawn() {
        val page = imageLayer("page-1", y = 1552f)

        // 视口底部刚好碰到这一页的上边。
        val visible = PaintLayerPolicy.isVisibleInViewport(
            layer = page,
            viewportLeft = 0f,
            viewportTop = 0f,
            viewportRight = 1080f,
            viewportBottom = 1552f,
        )

        assertTrue(visible)
    }

    @Test
    fun scrolledDownTheNextPageIsTheVisibleOne() {
        val visible = manyPages.filter {
            PaintLayerPolicy.isVisibleInViewport(
                layer = it,
                viewportLeft = 0f,
                viewportTop = 6000f,
                viewportRight = 1080f,
                viewportBottom = 7600f,
            )
        }

        // 第 3 页在 4656，第 4 页在 6208 —— 视口里是这两页。
        assertEquals(listOf("page-3", "page-4"), visible.map { it.id })
    }

    @Test
    fun aStrokeLayerOutsideTheViewportIsSkipped() {
        val far = strokeLayer("far", x = 5000f, y = 5000f)

        val visible = PaintLayerPolicy.isVisibleInViewport(
            layer = far,
            viewportLeft = 0f,
            viewportTop = 0f,
            viewportRight = 1080f,
            viewportBottom = 1600f,
        )

        assertFalse(visible)
    }

    @Test
    fun aStrokeLayerInsideTheViewportIsDrawn() {
        val near = strokeLayer("near", x = 100f, y = 100f)

        val visible = PaintLayerPolicy.isVisibleInViewport(
            layer = near,
            viewportLeft = 0f,
            viewportTop = 0f,
            viewportRight = 1080f,
            viewportBottom = 1600f,
        )

        assertTrue(visible)
    }

    @Test
    fun anEmptyLayerIsAlwaysConsideredVisible() {
        // 算不出包围盒（空层）时宁可多画，不可漏画。
        val empty = PaintLayer(id = "empty")

        assertTrue(
            PaintLayerPolicy.isVisibleInViewport(
                layer = empty,
                viewportLeft = 0f,
                viewportTop = 0f,
                viewportRight = 1080f,
                viewportBottom = 1600f,
            ),
        )
    }

    @Test
    fun anAnnotationKeepsItsPageVisibleEvenWhenThePictureIsFarAway() {
        // 批注写在第 1 页上，却记在最上面那个图片层里 ——
        // 只看图片矩形的话，这一层会被当成「不在视口里」跳过，字就又消失了。
        val layer = imageLayer("page-25", y = 25 * 1552f).copy(
            strokes = listOf(
                PaintStroke(
                    points = listOf(PaintPoint(200f, 300f, 1f, 0L)),
                    color = 0xFF1D1B18.toInt(),
                    width = 4f,
                    tool = PaintTool.Pen,
                ),
            ),
        )

        val visible = PaintLayerPolicy.isVisibleInViewport(
            layer = layer,
            viewportLeft = 0f,
            viewportTop = 0f,
            viewportRight = 1080f,
            viewportBottom = 1600f,
        )

        assertTrue(visible)
    }

    @Test
    fun aStrokeGoesToTheAnnotationLayerOfThePageUnderTheFinger() {
        // 手指按在第 1 页上（第 0 页占画布 y 0..1528）→ 批注进「第 1 页的批注层」。
        val target = PaintLayerPolicy.strokeTarget(
            layers = manyPages,
            activeLayerId = "page-25",
            strokeX = 200f,
            strokeY = 300f,
        )

        assertEquals("page-0" + PaintLayerPolicy.ANNOTATION_SUFFIX, target.layerId)
        // 批注层插在那一页的正上方。
        assertEquals(
            listOf("page-0", "page-0" + PaintLayerPolicy.ANNOTATION_SUFFIX, "page-1"),
            target.layers.take(3).map { it.id },
        )
    }

    @Test
    fun aStrokeOnTheSecondPageGoesToTheSecondPage() {
        val target = PaintLayerPolicy.strokeTarget(
            layers = manyPages,
            activeLayerId = "page-25",
            strokeX = 200f,
            strokeY = 2000f,
        )

        assertEquals("page-1" + PaintLayerPolicy.ANNOTATION_SUFFIX, target.layerId)
    }

    @Test
    fun aStrokeOnAPlainPaintingKeepsTheActiveLayer() {
        // 普通画作全是笔画层 —— 行为不能变。
        val plain = listOf(
            PaintLayer(id = "l1"),
            PaintLayer(id = "l2"),
        )

        val target = PaintLayerPolicy.strokeTarget(
            layers = plain,
            activeLayerId = "l1",
            strokeX = 100f,
            strokeY = 100f,
        )

        assertEquals("l1", target.layerId)
        // 没有图片就没有批注层要新建。
        assertEquals(plain, target.layers)
    }

    @Test
    fun aStrokeOutsideEveryPageFallsBackToTheActiveLayer() {
        // 落在所有页之外（两页之间的空隙）→ 退回当前层，别把字丢掉。
        val target = PaintLayerPolicy.strokeTarget(
            layers = manyPages,
            activeLayerId = "page-25",
            strokeX = 200f,
            strokeY = 1540f,
        )

        assertEquals("page-25", target.layerId)
        assertEquals(manyPages, target.layers)
    }

    @Test
    fun theSecondStrokeOnTheSamePageReusesTheSameAnnotationLayer() {
        // 同一页写第二笔 —— 复用同一个批注层，别每写一笔就多一层。
        val first = PaintLayerPolicy.strokeTarget(
            layers = manyPages,
            activeLayerId = "page-25",
            strokeX = 200f,
            strokeY = 300f,
        )
        val second = PaintLayerPolicy.strokeTarget(
            layers = first.layers,
            activeLayerId = first.layerId,
            strokeX = 260f,
            strokeY = 320f,
        )

        assertEquals(first.layerId, second.layerId)
        assertEquals(first.layers.size, second.layers.size)
    }

    @Test
    fun eachPageGetsItsOwnAnnotationLayer() {
        // 第 1 页和第 3 页各写一笔 —— 两页各有各的批注层。
        val first = PaintLayerPolicy.strokeTarget(
            layers = manyPages,
            activeLayerId = "page-25",
            strokeX = 200f,
            strokeY = 300f,
        )
        val second = PaintLayerPolicy.strokeTarget(
            layers = first.layers,
            activeLayerId = first.layerId,
            strokeX = 200f,
            strokeY = 3200f,
        )

        assertEquals("page-0" + PaintLayerPolicy.ANNOTATION_SUFFIX, first.layerId)
        assertEquals("page-2" + PaintLayerPolicy.ANNOTATION_SUFFIX, second.layerId)
        // 批注层能单独隐藏 —— 藏掉它不会把页面图一起藏了。
        val hidden = PaintLayerPolicy.setVisible(second.layers, first.layerId, false)
        assertEquals(false, hidden.first { it.id == first.layerId }.isVisible)
        assertEquals(true, hidden.first { it.id == "page-0" }.isVisible)
    }

    @Test
    fun anAnnotationLayerIsRecognizedAsSuch() {
        val annotation = PaintLayer(id = "page-0" + PaintLayerPolicy.ANNOTATION_SUFFIX)

        assertTrue(PaintLayerPolicy.isAnnotationLayer(annotation))
        assertFalse(PaintLayerPolicy.isAnnotationLayer(PaintLayer(id = "page-0")))
    }
}
