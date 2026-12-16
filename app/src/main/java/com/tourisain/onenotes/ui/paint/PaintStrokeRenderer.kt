package com.tourisain.onenotes.ui.paint

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import com.tourisain.onenotes.domain.model.PaintBlendMode
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintStroke
import com.tourisain.onenotes.domain.model.PaintStrokeKind
import com.tourisain.onenotes.domain.model.PaintTool

/** 一笔算好的轮廓。已提交的笔画不会再变，可以缓存住，不必每帧重算。 */
class PaintedStroke(
    val segments: List<List<BrushVertex>>,
    /** ARGB。 */
    val color: Int,
    val tool: PaintTool,
)

/**
 * 把一笔算成轮廓。
 *
 * @param profile 渲染参数：正在画的那一笔用当前笔自己的参数；
 *   已提交的笔画用默认参数（落笔时那支笔的手感已经烘焙进点列的压力里了）。
 */
fun PaintStroke.toPaintedStroke(profile: PaintBrushProfile = PaintBrushProfile.DEFAULT): PaintedStroke {
    val segments = when (kind) {
        // 直线跟手绘一样走笔刷：两个点出一条两头带锋的线
        PaintStrokeKind.Freehand, PaintStrokeKind.Line -> PaintBrushEngine.outline(
            points = points,
            baseWidth = width,
            minWidthRatio = profile.minWidthRatio,
            maxWidthRatio = profile.maxWidthRatio,
            taperStartRatio = profile.taperStartRatio,
            taperEndRatio = profile.taperEndRatio,
        )
        // 矩形/椭圆是实心的：点列首尾相接就是闭合多边形
        PaintStrokeKind.Rectangle, PaintStrokeKind.Ellipse ->
            listOf(points.map { BrushVertex(it.x, it.y) })
    }
    return PaintedStroke(
        segments = segments,
        color = color,
        tool = tool,
    )
}

/**
 * 画一笔。
 *
 * 橡皮用纸面色覆盖，而且**永远用 SrcOver** —— 叠底模式下铺纸色会把画面弄脏。
 */
fun DrawScope.drawPaintStroke(
    stroke: PaintedStroke,
    layerOpacity: Float,
    layerBlendMode: PaintBlendMode,
    paperColor: Color,
) {
    val isEraser = stroke.tool == PaintTool.Eraser
    // 浓度在颜色自己的 alpha 里，而 Paint.alpha 是**覆盖**而不是相乘 —— 得自己乘上层不透明度。
    val strokeAlpha = if (isEraser) 1f else ((stroke.color ushr 24) and 0xFF) / 255f
    val paint = Paint().apply {
        color = if (isEraser) paperColor else Color(stroke.color)
        alpha = layerOpacity.coerceIn(0f, 1f) * strokeAlpha
        blendMode = if (isEraser) BlendMode.SrcOver else layerBlendMode.toComposeBlendMode()
    }
    for (segment in stroke.segments) {
        if (segment.size < 3) continue
        val path = Path()
        segment.forEachIndexed { index, vertex ->
            if (index == 0) path.moveTo(vertex.x, vertex.y) else path.lineTo(vertex.x, vertex.y)
        }
        path.close()
        drawIntoCanvas { it.drawPath(path, paint) }
    }
}

fun PaintBlendMode.toComposeBlendMode(): BlendMode = when (this) {
    PaintBlendMode.Normal -> BlendMode.SrcOver
    PaintBlendMode.Multiply -> BlendMode.Multiply
    PaintBlendMode.Screen -> BlendMode.Screen
}

/**
 * 画一层的所有笔画。
 *
 * 图片层上的批注也走这里 —— 导入的资料要能直接在上面写字。
 * 正在被拖动的笔画用位移后的版本，其余用缓存好的轮廓。
 */
fun DrawScope.drawLayerStrokes(
    layer: PaintLayer,
    outlines: List<PaintedStroke>,
    paperColor: Color,
    pickedStrokes: Set<Int> = emptySet(),
    move: PaintMove? = null,
) {
    outlines.forEachIndexed { strokeIndex, cached ->
        val stroke = layer.strokes.getOrNull(strokeIndex) ?: return@forEachIndexed
        val outline = if (move != null && strokeIndex in pickedStrokes) {
            val shifted = stroke.copy(
                points = stroke.points.map { point ->
                    val moved = PaintTransform(translateX = move.dx, translateY = move.dy)
                        .apply(point.x, point.y)
                    point.copy(x = moved.x, y = moved.y)
                },
            )
            shifted.toPaintedStroke()
        } else {
            cached
        }
        drawPaintStroke(
            stroke = outline,
            layerOpacity = layer.opacity,
            layerBlendMode = layer.blendMode,
            paperColor = paperColor,
        )
    }
}
