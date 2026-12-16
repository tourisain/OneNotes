package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintImage
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintStroke

/**
 * 图层的判定层：加层、删层、显隐、不透明度、混合模式、当前层。
 *
 * 全部是纯函数 —— 图层面板和 ViewModel 都只负责画和收手势，
 * 判断一律在这里做，单测可以直接验。
 */
object PaintLayerPolicy {
    /**
     * 批注层 id 的后缀。
     *
     * 批注层是「某一页的专属批注」—— id 由所属图片层派生，
     * 所以不用给图层加字段，编解码与备份格式都不用动。
     */
    const val ANNOTATION_SUFFIX = "-annotation"

    /** 这一层是不是批注层（页的专属批注层）。 */
    fun isAnnotationLayer(layer: PaintLayer): Boolean =
        layer.kind == PaintLayerKind.Stroke && layer.id.endsWith(ANNOTATION_SUFFIX)

    /** 加一层到最上面。 */
    fun add(layers: List<PaintLayer>, layer: PaintLayer): List<PaintLayer> = layers + layer

    /**
     * 删一层。**至少留一层** —— 全删了就没地方画了。
     * 删不存在的层返回原样。
     */
    fun remove(layers: List<PaintLayer>, id: String): List<PaintLayer> {
        if (layers.none { it.id == id }) return layers
        val remaining = layers.filterNot { it.id == id }
        return if (remaining.isEmpty()) layers else remaining
    }

    fun setVisible(layers: List<PaintLayer>, id: String, visible: Boolean): List<PaintLayer> =
        layers.map { if (it.id == id) it.copy(isVisible = visible) else it }

    /** 不透明度夹在 0~1。 */
    fun setOpacity(layers: List<PaintLayer>, id: String, opacity: Float): List<PaintLayer> =
        layers.map {
            if (it.id == id) it.copy(opacity = opacity.coerceIn(0f, 1f)) else it
        }

    /** 混合模式循环切换：正常 → 正片叠底 → 滤色 → 正常。 */
    fun cycleBlendMode(layers: List<PaintLayer>, id: String): List<PaintLayer> =
        layers.map { if (it.id == id) it.copy(blendMode = it.blendMode.next()) else it }

    /**
     * 当前正在落笔的图层。指定的那层不见了就落到最上面那层 ——
     * 绝不让用户无处可画。
     */
    fun activeLayer(layers: List<PaintLayer>, activeLayerId: String): PaintLayer? =
        layers.firstOrNull { it.id == activeLayerId } ?: layers.lastOrNull()

    /** 删掉当前层之后，当前层该换成谁。 */
    fun activeLayerAfterRemoval(layers: List<PaintLayer>, activeLayerId: String, removedId: String): String =
        if (activeLayerId == removedId) layers.lastOrNull()?.id.orEmpty() else activeLayerId

    /**
     * 文字层在图层面板上显示的名字：正文的第一行（截断）。
     *
     * 笔画层没有正文，返回 null —— 面板上还是显示「图层 N」
     * （批注层除外：面板上单独显示「批注」，见 [isAnnotationLayer]）。
     * 导入的资料一层一行，全叫「图层 N」的话根本认不出哪层是哪段话。
     */
    fun displayText(layer: PaintLayer): String? {
        if (layer.kind != PaintLayerKind.Text) return null
        val firstLine = layer.text.content.lineSequence().firstOrNull { it.isNotBlank() } ?: return null
        return firstLine.take(MAX_DISPLAY_TEXT)
    }

    /** 面板上文字预览的长度上限。 */
    const val MAX_DISPLAY_TEXT = 40

    /** 上移一层（往画布更靠上的方向）。已经在顶就原样返回。 */
    fun moveUp(layers: List<PaintLayer>, id: String): List<PaintLayer> = move(layers, id, 1)

    /** 下移一层。已经在底就原样返回。 */
    fun moveDown(layers: List<PaintLayer>, id: String): List<PaintLayer> = move(layers, id, -1)

    private fun move(layers: List<PaintLayer>, id: String, delta: Int): List<PaintLayer> {
        val index = layers.indexOfFirst { it.id == id }
        if (index < 0) return layers
        val target = index + delta
        if (target < 0 || target >= layers.size) return layers
        val result = layers.toMutableList()
        val item = result.removeAt(index)
        result.add(target, item)
        return result
    }

    /** 复制一层：内容一样，id 新，插在原层上面。 */
    fun duplicate(layers: List<PaintLayer>, sourceId: String, newId: String): List<PaintLayer> {
        val index = layers.indexOfFirst { it.id == sourceId }
        if (index < 0) return layers
        // 视频层不复制 —— 一幅画只放一个视频，复制出来那个没有文件可放。
        if (layers[index].kind == PaintLayerKind.Video) return layers
        val result = layers.toMutableList()
        result.add(index + 1, layers[index].copy(id = newId))
        return result
    }

    /**
     * 合并到下面一层：上层的内容并进下层，上层删掉。
     *
     * 只能合并同类型的层 —— 文字层和笔画层塞不进同一层。
     * 图片层**一律不合并** —— 合并会把上面那张图直接丢掉。
     * 底下没有层、或是底下是另一种类型，就原样返回。
     */
    fun mergeDown(layers: List<PaintLayer>, id: String): List<PaintLayer> {
        val index = layers.indexOfFirst { it.id == id }
        if (index <= 0) return layers
        val upper = layers[index]
        val lower = layers[index - 1]
        if (upper.kind == PaintLayerKind.Image) return layers
        // 视频层同样不合并 —— 合并会把上面那段视频直接丢掉。
        if (upper.kind == PaintLayerKind.Video) return layers
        if (upper.kind != lower.kind) return layers
        val merged = if (upper.kind == PaintLayerKind.Text) {
            lower.copy(
                text = lower.text.copy(
                    content = listOf(lower.text.content, upper.text.content)
                        .filter { it.isNotBlank() }
                        .joinToString("\n"),
                ),
            )
        } else {
            lower.copy(strokes = lower.strokes + upper.strokes)
        }
        val result = layers.toMutableList()
        result.removeAt(index)
        result[index - 1] = merged
        return result
    }

    /** 改文字层的内容。笔画层不是文字层，原样返回。 */
    fun setText(layers: List<PaintLayer>, id: String, content: String): List<PaintLayer> =
        layers.map {
            if (it.id == id && it.kind == PaintLayerKind.Text) {
                it.copy(text = it.text.copy(content = content))
            } else {
                it
            }
        }

    /**
     * 落笔该写进哪一层 —— **批注单独成层**。
     *
     * 写在图片上的批注不进图片层，而是进**那一页自己的批注层**（图片层正上方）：
     * - 批注能**单独隐藏** —— 藏掉批注不会把页面图一起藏了；
     * - 面板上一眼认得出哪层是批注（不用全叫「图层 N」）；
     * - 批注层的包围盒只覆盖那一页，视口裁剪照样只画看得见的那几层。
     *
     * 批注层的 id 由所属图片层派生（`<图片层id>-annotation`）——
     * 不用给图层加字段，编解码与备份格式一行都不用动。
     *
     * 落笔点不在任何图片上时退回当前层（普通画作全是笔画层，行为不变）。
     *
     * @param strokeX 落笔点的画布横坐标
     * @param strokeY 落笔点的画布纵坐标
     */
    fun strokeTarget(
        layers: List<PaintLayer>,
        activeLayerId: String,
        strokeX: Float,
        strokeY: Float,
    ): StrokeTarget {
        // 落笔点落在哪个图片上，就是哪一页的批注。
        val page = layers.lastOrNull { it.holdsPoint(strokeX, strokeY) }
        if (page == null) {
            val fallback = layers.firstOrNull { it.id == activeLayerId } ?: layers.lastOrNull()
            return StrokeTarget(layerId = fallback?.id.orEmpty(), layers = layers)
        }
        // 这一页的批注层：有就复用，没有就新建一个插在图片层正上方。
        val annotationId = page.id + ANNOTATION_SUFFIX
        layers.firstOrNull { it.id == annotationId }?.let { existing ->
            return StrokeTarget(layerId = existing.id, layers = layers)
        }
        val insertIndex = layers.indexOfFirst { it.id == page.id } + 1
        val updated = layers.toMutableList().apply {
            add(insertIndex, PaintLayer(id = annotationId))
        }
        return StrokeTarget(layerId = annotationId, layers = updated)
    }

    /** 这一层是不是图片层，并且 (x, y) 落在它的图上。 */
    private fun PaintLayer.holdsPoint(x: Float, y: Float): Boolean {
        val image = this.image
        if (kind != PaintLayerKind.Image || !isVisible || image == null) return false
        return x >= image.x && x <= image.x + image.width &&
            y >= image.y && y <= image.y + image.height
    }

    /**
     * 这一层跟视口有没有交集。
     *
     * 一份二十多页的 PDF 导进来就是二十多层图片，**每帧全画一遍会把画布卡死**
     * （解码一张要几十毫秒，26 层就是一秒多）。
     * 视口外的层直接跳过 —— 只画看得见的那一两层。
     *
     * 图片层按「图片矩形 **或** 这层笔画的包围盒」算 ——
     * 批注写在第 1 页上时，它落在最上面那个图片层里，
     * 只看图片矩形会把这一层的批注一起跳过（字就又「消失」了）。
     *
     * 算不出包围盒（空层）时按「在视口里」处理 —— 宁可多画，不可漏画。
     */
    fun isVisibleInViewport(
        layer: PaintLayer,
        viewportLeft: Float,
        viewportTop: Float,
        viewportRight: Float,
        viewportBottom: Float,
    ): Boolean {
        val image = layer.image
        if (image != null) {
            // 图片层：图在视口里，或者这层身上带的批注在视口里。
            if (intersects(imageBounds(image), viewportLeft, viewportTop, viewportRight, viewportBottom)) {
                return true
            }
            val strokes = strokeBounds(layer.strokes)
            return strokes != null && intersects(strokes, viewportLeft, viewportTop, viewportRight, viewportBottom)
        }
        val bounds = layerBounds(layer) ?: return true
        return intersects(bounds, viewportLeft, viewportTop, viewportRight, viewportBottom)
    }

    /** 矩形与视口有没有交集。 */
    private fun intersects(
        bounds: PaintBounds,
        viewportLeft: Float,
        viewportTop: Float,
        viewportRight: Float,
        viewportBottom: Float,
    ): Boolean = bounds.left <= viewportRight &&
        bounds.right >= viewportLeft &&
        bounds.top <= viewportBottom &&
        bounds.bottom >= viewportTop

    /** 图片在画布坐标里的矩形。 */
    private fun imageBounds(image: PaintImage): PaintBounds = PaintBounds(
        left = image.x,
        top = image.y,
        right = image.x + image.width,
        bottom = image.y + image.height,
    )

    /** 一层在画布坐标里的包围盒；算不出来返回 null。 */
    private fun layerBounds(layer: PaintLayer): PaintBounds? {
        if (layer.kind == PaintLayerKind.Text) {
            val text = layer.text
            if (text.content.isBlank()) return null
            // 文字的宽度按字数粗估（跟导出那边一个口径）。
            val width = text.content.length * text.fontSize * TEXT_WIDTH_RATIO
            return PaintBounds(
                left = text.x,
                top = text.y - text.fontSize,
                right = text.x + width,
                bottom = text.y,
            )
        }
        return strokeBounds(layer.strokes)
    }

    /** 一批笔画的包围盒；没有笔画返回 null。 */
    private fun strokeBounds(strokes: List<PaintStroke>): PaintBounds? {
        if (strokes.isEmpty()) return null
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        for (stroke in strokes) {
            for (point in stroke.points) {
                if (!point.x.isFinite() || !point.y.isFinite()) continue
                left = minOf(left, point.x)
                top = minOf(top, point.y)
                right = maxOf(right, point.x)
                bottom = maxOf(bottom, point.y)
            }
        }
        if (left > right) return null
        return PaintBounds(left = left, top = top, right = right, bottom = bottom)
    }

    /** 粗估文字宽度：一个字大约半个字号宽。 */
    private const val TEXT_WIDTH_RATIO = 0.5f
}

/**
 * 落笔的落点：写进哪一层、图层列表变成什么样。
 *
 * 新建批注层时图层列表会多一层，所以两层一起返回 ——
 * 调用方不用自己再拼一遍列表。
 */
data class StrokeTarget(
    /** 落笔写进这一层。 */
    val layerId: String,
    /** 落笔时的图层列表（从底到顶）。 */
    val layers: List<PaintLayer>,
)
