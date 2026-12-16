package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintBlendMode
import com.tourisain.onenotes.domain.model.PaintImage
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintPoint
import com.tourisain.onenotes.domain.model.PaintStroke
import com.tourisain.onenotes.domain.model.PaintText
import com.tourisain.onenotes.domain.model.PaintTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaintLayerPolicyTest {
    private fun layer(
        id: String,
        opacity: Float = 1f,
        visible: Boolean = true,
        kind: PaintLayerKind = PaintLayerKind.Stroke,
        strokes: List<PaintStroke> = emptyList(),
    ) = PaintLayer(
        id = id,
        isVisible = visible,
        opacity = opacity,
        blendMode = PaintBlendMode.Normal,
        kind = kind,
        strokes = strokes,
    )

    private fun stroke(x: Float) = PaintStroke(
        points = listOf(PaintPoint(x, x, 1f, 0L)),
        color = 0xFF1D1B18.toInt(),
        width = 4f,
        tool = PaintTool.Pen,
    )

    private val layers = listOf(layer("bottom"), layer("top"))

    @Test
    fun addingALayerPutsItOnTop() {
        val result = PaintLayerPolicy.add(layers, layer("new"))

        assertEquals(listOf("bottom", "top", "new"), result.map { it.id })
    }

    @Test
    fun removingALayerKeepsTheRest() {
        val result = PaintLayerPolicy.remove(layers, "bottom")

        assertEquals(listOf("top"), result.map { it.id })
    }

    @Test
    fun theLastLayerIsNeverRemoved() {
        val only = listOf(layer("only"))

        assertEquals(only, PaintLayerPolicy.remove(only, "only"))
    }

    @Test
    fun removingAnUnknownLayerChangesNothing() {
        assertEquals(layers, PaintLayerPolicy.remove(layers, "nope"))
    }

    @Test
    fun visibilityTogglesOnlyTheTargetedLayer() {
        val result = PaintLayerPolicy.setVisible(layers, "bottom", false)

        assertEquals(false, result[0].isVisible)
        assertEquals(true, result[1].isVisible)
    }

    @Test
    fun opacityIsClampedToTheValidRange() {
        assertEquals(0f, PaintLayerPolicy.setOpacity(layers, "top", -0.5f)[1].opacity, 0.001f)
        assertEquals(1f, PaintLayerPolicy.setOpacity(layers, "top", 1.5f)[1].opacity, 0.001f)
        assertEquals(0.4f, PaintLayerPolicy.setOpacity(layers, "top", 0.4f)[1].opacity, 0.001f)
    }

    @Test
    fun blendModeCyclesThroughAllThreeModes() {
        var current = layers
        current = PaintLayerPolicy.cycleBlendMode(current, "top")
        assertEquals(PaintBlendMode.Multiply, current[1].blendMode)
        current = PaintLayerPolicy.cycleBlendMode(current, "top")
        assertEquals(PaintBlendMode.Screen, current[1].blendMode)
        current = PaintLayerPolicy.cycleBlendMode(current, "top")
        assertEquals(PaintBlendMode.Normal, current[1].blendMode)
    }

    @Test
    fun activeLayerFallsBackToTheTopOne() {
        // 指定的层还在，就是它
        assertEquals("bottom", PaintLayerPolicy.activeLayer(layers, "bottom")?.id)
        // 指定的层没了，才回退到最上面那层
        assertEquals("top", PaintLayerPolicy.activeLayer(layers, "gone")?.id)
        assertNull(PaintLayerPolicy.activeLayer(emptyList(), "gone"))
    }

    @Test
    fun activeLayerAfterRemovalMovesToTheTop() {
        assertEquals("top", PaintLayerPolicy.activeLayerAfterRemoval(layers, "bottom", "bottom"))
        assertEquals("bottom", PaintLayerPolicy.activeLayerAfterRemoval(layers, "bottom", "top"))
    }

    @Test
    fun textLayersShowTheirTextInsteadOfALayerNumber() {
        val text = PaintLayer(
            id = "text",
            kind = PaintLayerKind.Text,
            text = PaintText(content = "\n\nImparfait et passé composé\nsuite"),
        )

        assertEquals("Imparfait et passé composé", PaintLayerPolicy.displayText(text))
        // 笔画层没有正文，面板上还是「图层 N」
        assertNull(PaintLayerPolicy.displayText(layer("bottom")))
        // 空的文字层也没有可显示的
        assertNull(PaintLayerPolicy.displayText(PaintLayer(id = "empty", kind = PaintLayerKind.Text)))
        // 太长的正文要截断
        val long = PaintLayer(
            id = "long",
            kind = PaintLayerKind.Text,
            text = PaintText(content = "x".repeat(100)),
        )
        assertEquals(PaintLayerPolicy.MAX_DISPLAY_TEXT, PaintLayerPolicy.displayText(long)!!.length)
    }

    @Test
    fun movingALayerChangesTheStackOrder() {
        val three = listOf(layer("bottom"), layer("middle"), layer("top"))

        assertEquals(listOf("bottom", "top", "middle"), PaintLayerPolicy.moveUp(three, "middle").map { it.id })
        assertEquals(listOf("middle", "bottom", "top"), PaintLayerPolicy.moveDown(three, "middle").map { it.id })
        // 已经在顶/底就原地不动
        assertEquals(three, PaintLayerPolicy.moveUp(three, "top"))
        assertEquals(three, PaintLayerPolicy.moveDown(three, "bottom"))
        // 不存在的层也不动
        assertEquals(three, PaintLayerPolicy.moveUp(three, "nope"))
    }

    @Test
    fun duplicatingALayerPutsTheCopyOnTop() {
        val two = listOf(layer("bottom"), layer("top"))
        val result = PaintLayerPolicy.duplicate(two, "bottom", "copy")

        assertEquals(listOf("bottom", "copy", "top"), result.map { it.id })
        // 复制出来的内容一样，只是 id 不同
        assertEquals(two[0].opacity, result[1].opacity)
        assertEquals(two, PaintLayerPolicy.duplicate(two, "nope", "copy"))
    }

    @Test
    fun mergingPutsTheUpperLayerIntoTheLowerOne() {
        val two = listOf(
            layer("bottom", strokes = listOf(stroke(0f))),
            layer("top", strokes = listOf(stroke(1f))),
        )
        val result = PaintLayerPolicy.mergeDown(two, "top")

        assertEquals(listOf("bottom"), result.map { it.id })
        assertEquals(2, result[0].strokes.size)
        // 最底下那层没有下面一层可合并
        assertEquals(two, PaintLayerPolicy.mergeDown(two, "bottom"))
    }

    @Test
    fun mergingIsRefusedBetweenDifferentKinds() {
        val mixed = listOf(
            layer("stroke"),
            layer("text", kind = PaintLayerKind.Text),
        )

        assertEquals(mixed, PaintLayerPolicy.mergeDown(mixed, "text"))
    }

    @Test
    fun imageLayersAreNeverMerged() {
        // 合并会把上面那张图直接丢掉 —— 一律不许合并。
        val two = listOf(
            PaintLayer(
                id = "bottom",
                kind = PaintLayerKind.Image,
                image = PaintImage("a/0.jpg", 0f, 0f, 1080f, 1520f),
            ),
            PaintLayer(
                id = "top",
                kind = PaintLayerKind.Image,
                image = PaintImage("a/1.jpg", 0f, 1544f, 1080f, 1520f),
            ),
        )

        assertEquals(two, PaintLayerPolicy.mergeDown(two, "top"))
    }

    @Test
    fun imageLayersShowALayerNumberInsteadOfText() {
        val image = PaintLayer(
            id = "image",
            kind = PaintLayerKind.Image,
            image = PaintImage("a/0.jpg", 0f, 0f, 10f, 10f),
        )

        assertNull(PaintLayerPolicy.displayText(image))
    }

    @Test
    fun textContentCanBeChangedOnTextLayersOnly() {
        val text = PaintLayer(id = "text", kind = PaintLayerKind.Text, text = PaintText(content = "old"))
        val result = PaintLayerPolicy.setText(listOf(layer("stroke"), text), "text", "new")

        assertEquals("new", result[1].text.content)
        // 笔画层不是文字层，内容不会被改
        val strokes = PaintLayerPolicy.setText(listOf(layer("stroke"), text), "stroke", "new")
        assertEquals("", strokes[0].text.content)
    }
}
