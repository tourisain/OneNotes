package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintBlendMode
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintPaperType
import com.tourisain.onenotes.domain.model.PaintTool

/** 导出时要画到图上的每一笔（闭合轮廓，可能被尖角切成多段）。 */
data class PaintExportStroke(
    val segments: List<List<BrushVertex>>,
    /** ARGB。 */
    val color: Int,
    val alpha: Float,
    val blendMode: PaintBlendMode,
    /** 橡皮在导出图里也要铺纸色，不能用画笔颜色。 */
    val tool: PaintTool = PaintTool.Pen,
)

/**
 * 导出方案：图多大、画什么、往哪儿摆。
 *
 * 是纯计算 —— 渲染那一步（要真 Bitmap）单独放 [PaintExporter]。
 */
data class PaintExportPlan(
    val width: Int,
    val height: Int,
    /** 画布坐标 → 导出图坐标的偏移。 */
    val offsetX: Float,
    val offsetY: Float,
    val strokes: List<PaintExportStroke>,
    /** 纸张类型（背景花样）。 */
    val paperType: PaintPaperType = PaintPaperType.Blank,
    /** 已经解析好的背景色（不是哨兵值）。 */
    val backgroundColor: Int = PaintPaperPolicy.PAPER_WHITE,
    /** 要画在图上的文字（文字层）。 */
    val texts: List<PaintExportText> = emptyList(),
    /** 要画在图上的图片（图片层）。 */
    val images: List<PaintExportImage> = emptyList(),
    /**
     * 整幅画缩到导出图里的比例。
     *
     * 画很高（多页 PDF 导进来就是）时按比例缩小，才不会只剩前面几页。
     */
    val scale: Float = 1f,
)

/** 导出时要画的一张图片。 */
class PaintExportImage(
    /** 图片文件在图片目录下的相对路径。 */
    val fileName: String,
    /** 左上角（画布坐标）。 */
    val x: Float,
    val y: Float,
    /** 显示宽高（画布坐标）。 */
    val width: Float,
    val height: Float,
    /** 图层不透明度。 */
    val alpha: Float,
)

/** 导出时要画的一段文字。 */
data class PaintExportText(
    val content: String,
    /** 文字基线起点（画布坐标）。 */
    val x: Float,
    val y: Float,
    val fontSize: Float,
    /** ARGB。 */
    val color: Int,
    val alpha: Float,
    /** 手写字体 id；空串 = 系统默认字体。 */
    val fontId: String = "",
)

object PaintExportPolicy {
    /** 导出时四周留的白边（像素）。 */
    const val DEFAULT_PADDING: Int = 24

    /** 最大边长，防止画得太大直接把内存撑爆。 */
    const val MAX_DIMENSION: Int = 4096

    /**
     * 算出导出方案。
     *
     * 只画**可见**图层；隐藏的层不进导出图。
     * 没有可导出的内容时返回 null（调用方据此提示「画布是空的」）。
     */
    fun plan(
        layers: List<PaintLayer>,
        paperType: PaintPaperType = PaintPaperType.Blank,
        backgroundColor: Int = PaintPaperPolicy.PAPER_WHITE,
        padding: Int = DEFAULT_PADDING,
    ): PaintExportPlan? {
        val strokes = ArrayList<PaintExportStroke>()
        val texts = ArrayList<PaintExportText>()
        val images = ArrayList<PaintExportImage>()
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE

        for (layer in layers) {
            if (!layer.isVisible) continue
            // 图片层：整张图原样搬进导出图。
            if (layer.kind == PaintLayerKind.Image) {
                val image = layer.image
                if (image != null && image.fileName.isNotBlank()) {
                    images.add(
                        PaintExportImage(
                            fileName = image.fileName,
                            x = image.x,
                            y = image.y,
                            width = image.width,
                            height = image.height,
                            alpha = layer.opacity,
                        ),
                    )
                    left = minOf(left, image.x)
                    top = minOf(top, image.y)
                    right = maxOf(right, image.x + image.width)
                    bottom = maxOf(bottom, image.y + image.height)
                }
                // 图上写的批注也要进导出图（导入的资料上直接圈点批注）。
                for (stroke in layer.strokes) {
                    val segments = PaintBrushEngine.outline(stroke.points, stroke.width)
                    if (segments.isEmpty()) continue
                    strokes.add(
                        PaintExportStroke(
                            segments = segments,
                            color = stroke.color,
                            alpha = layer.opacity,
                            blendMode = layer.blendMode,
                            tool = stroke.tool,
                        ),
                    )
                    for (segment in segments) {
                        for (vertex in segment) {
                            if (!vertex.x.isFinite() || !vertex.y.isFinite()) continue
                            left = minOf(left, vertex.x)
                            top = minOf(top, vertex.y)
                            right = maxOf(right, vertex.x)
                            bottom = maxOf(bottom, vertex.y)
                        }
                    }
                }
                continue
            }
            // 文字层：文字本身也要进导出图。
            if (layer.kind == PaintLayerKind.Text) {
                val text = layer.text
                if (text.content.isBlank()) continue
                texts.add(
                    PaintExportText(
                        content = text.content,
                        x = text.x,
                        y = text.y,
                        fontSize = text.fontSize,
                        color = text.color,
                        alpha = layer.opacity,
                        fontId = text.fontId,
                    ),
                )
                // 文字的占位：左上角 + 字号（宽度按字数粗估，够画进导出图就行）。
                val estimatedWidth = text.content.length * text.fontSize * TEXT_WIDTH_RATIO
                left = minOf(left, text.x)
                top = minOf(top, text.y - text.fontSize)
                right = maxOf(right, text.x + estimatedWidth)
                bottom = maxOf(bottom, text.y)
                continue
            }
            for (stroke in layer.strokes) {
                val segments = PaintBrushEngine.outline(stroke.points, stroke.width)
                if (segments.isEmpty()) continue
                strokes.add(
                    PaintExportStroke(
                        segments = segments,
                        color = stroke.color,
                        alpha = layer.opacity,
                        blendMode = layer.blendMode,
                        tool = stroke.tool,
                    ),
                )
                for (segment in segments) {
                    for (vertex in segment) {
                        if (!vertex.x.isFinite() || !vertex.y.isFinite()) continue
                        left = minOf(left, vertex.x)
                        top = minOf(top, vertex.y)
                        right = maxOf(right, vertex.x)
                        bottom = maxOf(bottom, vertex.y)
                    }
                }
            }
        }
        if ((strokes.isEmpty() && texts.isEmpty() && images.isEmpty()) || left > right) return null

        val contentWidth = (right - left).coerceAtLeast(1f)
        val contentHeight = (bottom - top).coerceAtLeast(1f)
        // 画太高（多页 PDF 导进来）就整体缩小：截断的话导出图只剩前面几页。
        val scale = minOf(
            1f,
            MAX_DIMENSION / (contentWidth + padding * 2f),
            MAX_DIMENSION / (contentHeight + padding * 2f),
        )
        val width = ((contentWidth + padding * 2f) * scale).toInt().coerceIn(1, MAX_DIMENSION)
        val height = ((contentHeight + padding * 2f) * scale).toInt().coerceIn(1, MAX_DIMENSION)

        return PaintExportPlan(
            width = width,
            height = height,
            offsetX = -left + padding,
            offsetY = -top + padding,
            strokes = strokes,
            paperType = paperType,
            backgroundColor = backgroundColor,
            texts = texts,
            images = images,
            scale = scale,
        )
    }

    /** 粗估文字宽度：一个字大约半个字号宽。 */
    private const val TEXT_WIDTH_RATIO = 0.5f
}
