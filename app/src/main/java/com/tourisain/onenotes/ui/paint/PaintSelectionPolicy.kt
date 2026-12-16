package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintStroke

/** 画布上的仿射变换：等比缩放 + 平移。 */
data class PaintTransform(
    val scale: Float = 1f,
    val translateX: Float = 0f,
    val translateY: Float = 0f,
) {
    fun apply(x: Float, y: Float): BrushVertex =
        BrushVertex(x = x * scale + translateX, y = y * scale + translateY)

    /**
     * 以某个点为锚做缩放，再整体平移。
     * 锚点下面的内容保持不动 —— 缩放手感才对。
     */
    fun around(
        anchorX: Float,
        anchorY: Float,
        scaleFactor: Float,
        translateX: Float = 0f,
        translateY: Float = 0f,
    ): PaintTransform {
        if (scaleFactor <= 0f || !scaleFactor.isFinite()) return this
        val nextScale = scale * scaleFactor
        return PaintTransform(
            scale = nextScale,
            translateX = translateX + anchorX - anchorX * nextScale,
            translateY = translateY + anchorY - anchorY * nextScale,
        )
    }
}

/** 被选中的一笔：它在哪一层、是该层的第几笔。 */
data class PickedStroke(
    val layerIndex: Int,
    val strokeIndex: Int,
)

/** 正在拖动的位移（画布坐标）。 */
data class PaintMove(
    val dx: Float,
    val dy: Float,
)

/** 选区：框住了哪些笔画。 */
data class PaintSelection(
    val rect: PaintBounds,
    val picked: List<PickedStroke>,
) {
    val isEmpty: Boolean get() = picked.isEmpty()
}

/**
 * 选区的判定层：框选、搬动、缩放、删除。
 *
 * 全是纯函数 —— 判定逻辑不散在界面代码里，单测可以直接验。
 */
object PaintSelectionPolicy {
    /**
     * 框选：框碰到哪些笔画就算选中（按包围盒相交判定，不逐点算，笔画多时也快）。
     * 隐藏的层不参与。
     */
    fun pick(rect: PaintBounds, layers: List<PaintLayer>): List<PickedStroke> {
        val picked = ArrayList<PickedStroke>()
        layers.forEachIndexed { layerIndex, layer ->
            if (!layer.isVisible) return@forEachIndexed
            layer.strokes.forEachIndexed { strokeIndex, stroke ->
                val bounds = PaintGeometryPolicy.strokeBounds(stroke) ?: return@forEachIndexed
                if (PaintGeometryPolicy.intersects(rect, bounds)) {
                    picked.add(PickedStroke(layerIndex, strokeIndex))
                }
            }
        }
        return picked
    }

    /** 选区 = 框 + 框里的笔画。 */
    fun select(rect: PaintBounds, layers: List<PaintLayer>): PaintSelection =
        PaintSelection(rect = rect, picked = pick(rect, layers))

    /**
     * 把选中的笔画整体搬动 / 缩放，其余笔画一点不动。
     */
    fun transform(
        layers: List<PaintLayer>,
        picked: List<PickedStroke>,
        transform: PaintTransform,
    ): List<PaintLayer> {
        if (picked.isEmpty()) return layers
        val targets = picked.toHashSet()
        return layers.mapIndexed { layerIndex, layer ->
            if (layer.strokes.withIndex().none { (strokeIndex, _) ->
                    targets.contains(PickedStroke(layerIndex, strokeIndex))
                }
            ) {
                layer
            } else {
                layer.copy(
                    strokes = layer.strokes.mapIndexed { strokeIndex, stroke ->
                        if (!targets.contains(PickedStroke(layerIndex, strokeIndex))) {
                            stroke
                        } else {
                            stroke.copy(
                                // 粗细也跟着缩放，不然放大两倍的选区还是一根细线
                                width = stroke.width * transform.scale,
                                points = stroke.points.map { point ->
                                    val moved = transform.apply(point.x, point.y)
                                    point.copy(x = moved.x, y = moved.y)
                                },
                            )
                        }
                    },
                )
            }
        }
    }

    /** 删掉选中的笔画。 */
    fun delete(layers: List<PaintLayer>, picked: List<PickedStroke>): List<PaintLayer> {
        if (picked.isEmpty()) return layers
        val targets = picked.toHashSet()
        return layers.mapIndexed { layerIndex, layer ->
            if (layer.strokes.withIndex().none { (strokeIndex, _) ->
                    targets.contains(PickedStroke(layerIndex, strokeIndex))
                }
            ) {
                layer
            } else {
                layer.copy(
                    strokes = layer.strokes.filterIndexed { strokeIndex, _ ->
                        !targets.contains(PickedStroke(layerIndex, strokeIndex))
                    },
                )
            }
        }
    }

    /** 选区搬动缩放之后，框本身也该跟着变 —— 这样连续操作不会跳。 */
    fun transformRect(rect: PaintBounds, transform: PaintTransform): PaintBounds {
        val topLeft = transform.apply(rect.left, rect.top)
        val bottomRight = transform.apply(rect.right, rect.bottom)
        return PaintBounds(topLeft.x, topLeft.y, bottomRight.x, bottomRight.y)
    }

    /** 选中的笔画合起来占多大地方（用来放控制柄）。 */
    fun selectionBounds(layers: List<PaintLayer>, picked: List<PickedStroke>): PaintBounds? {
        val strokes = picked.mapNotNull { pick ->
            layers.getOrNull(pick.layerIndex)?.strokes?.getOrNull(pick.strokeIndex)
        }
        return PaintGeometryPolicy.bounds(strokes)
    }

    /** 一层里被选中的笔画（给渲染时画高亮用）。 */
    fun strokesIn(layers: List<PaintLayer>, picked: List<PickedStroke>): List<PaintStroke> =
        picked.mapNotNull { pick ->
            layers.getOrNull(pick.layerIndex)?.strokes?.getOrNull(pick.strokeIndex)
        }
}
