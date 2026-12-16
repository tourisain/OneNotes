package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPaperType
import kotlin.math.ceil
import kotlin.math.floor

/** 纸面的一条线段（画布坐标）。 */
data class PaintPaperLine(val x1: Float, val y1: Float, val x2: Float, val y2: Float)

/** 纸面上的一个点（画布坐标）。 */
data class PaintPaperDot(val x: Float, val y: Float)

/** 纸面图案：线与点。 */
data class PaintPaperLayout(
    val lines: List<PaintPaperLine> = emptyList(),
    val dots: List<PaintPaperDot> = emptyList(),
)

/**
 * 纸面花纹的纯计算：纸张类型 → 线与点的位置；背景色 → 线的颜色。
 *
 * 屏幕上的画布与导出的 PNG 都用这里的同一套算法，所以两边长得一样。
 *
 * 位置是**画布坐标**（不是屏幕像素）：线位对齐画布原点，
 * 缩放平移时图案跟着走，导出图裁到内容之后相位也和屏幕上一致。
 */
object PaintPaperPolicy {

    /** 纸白（也是浅色主题下的纸面色）。 */
    const val PAPER_WHITE: Int = 0xFFFFFDF7.toInt()

    /** 横线纸的行距（画布单位）。 */
    const val RULED_SPACING: Float = 48f

    /** 方格纸的格距（画布单位）。 */
    const val GRID_SPACING: Float = 48f

    /** 点阵纸的点距（画布单位）。 */
    const val DOT_SPACING: Float = 36f

    /** 纸面线条的粗细（画布单位）。 */
    const val LINE_WIDTH: Float = 1.5f

    /** 纸面圆点的半径（画布单位）。 */
    const val DOT_RADIUS: Float = 2f

    /** 康奈尔「页」的宽（画布单位）；与 48 行距同节奏。 */
    const val PAGE_WIDTH: Float = 576f

    /** 康奈尔「页」的高（画布单位）。 */
    const val PAGE_HEIGHT: Float = 816f

    /** 提示栏竖线距页左的宽度比例。 */
    private const val CUE_FRACTION: Float = 0.3f

    /** 总结横线距页顶的高度比例。 */
    private const val SUMMARY_FRACTION: Float = 0.8f

    /** 线相对背景色的浓淡：浅背景压深线，深背景提亮线。 */
    const val LINE_STRENGTH: Float = 0.18f

    /** 一张纸上最多画多少个记号 —— 防止在异常大的区域里把内存撑爆。 */
    const val MAX_MARKS: Int = 2000

    /**
     * 纸面图案。
     *
     * [left]/[top]/[right]/[bottom] 是纸面覆盖的画布坐标矩形。
     */
    fun layout(
        type: PaintPaperType,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ): PaintPaperLayout {
        if (!left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite()) {
            return PaintPaperLayout()
        }
        if (right <= left || bottom <= top) return PaintPaperLayout()
        return when (type) {
            PaintPaperType.Blank -> PaintPaperLayout()
            PaintPaperType.Ruled -> PaintPaperLayout(
                lines = horizontalLines(left, top, right, bottom, RULED_SPACING),
            )
            PaintPaperType.Grid -> PaintPaperLayout(
                lines = horizontalLines(left, top, right, bottom, GRID_SPACING) +
                    verticalLines(left, top, right, bottom, GRID_SPACING),
            )
            PaintPaperType.Dots -> PaintPaperLayout(
                dots = dots(left, top, right, bottom, DOT_SPACING),
            )
            PaintPaperType.Cornell -> cornell(left, top, right, bottom)
        }
    }

    /**
     * 纸面线条颜色：从背景色推出来 —— 浅背景配深线，深背景配浅线。
     *
     * 不能写死：背景色是用户自己挑的，写死的线在深色纸上会看不见。
     */
    fun lineColor(backgroundColor: Int): Int {
        val alpha = (backgroundColor ushr 24) and 0xFF
        val red = (backgroundColor ushr 16) and 0xFF
        val green = (backgroundColor ushr 8) and 0xFF
        val blue = backgroundColor and 0xFF
        // 感知亮度：越亮越往黑里压，越暗越往白里提。
        val bright = (0.299f * red + 0.587f * green + 0.114f * blue) / 255f > 0.5f
        val target = if (bright) 0f else 255f
        fun mix(channel: Int): Int =
            (channel + (target - channel) * LINE_STRENGTH).toInt().coerceIn(0, 255)
        return (alpha shl 24) or (mix(red) shl 16) or (mix(green) shl 8) or mix(blue)
    }

    /** 背景色：哨兵值换成主题纸面色，其余原样返回。 */
    fun resolveBackgroundColor(backgroundColor: Int, themePaperColor: Int): Int =
        if (backgroundColor == PaintPaperType.FOLLOW_THEME_BACKGROUND) themePaperColor else backgroundColor

    private fun horizontalLines(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        spacing: Float,
    ): List<PaintPaperLine> {
        val count = lineCount(top, bottom, spacing)
        if (count <= 0) return emptyList()
        val first = ceil(top / spacing).toLong()
        return List(count) { index ->
            val y = (first + index) * spacing
            PaintPaperLine(left, y, right, y)
        }
    }

    private fun verticalLines(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        spacing: Float,
    ): List<PaintPaperLine> {
        val count = lineCount(left, right, spacing)
        if (count <= 0) return emptyList()
        val first = ceil(left / spacing).toLong()
        return List(count) { index ->
            val x = (first + index) * spacing
            PaintPaperLine(x, top, x, bottom)
        }
    }

    private fun dots(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        spacing: Float,
    ): List<PaintPaperDot> {
        val columns = lineCount(left, right, spacing)
        val rows = lineCount(top, bottom, spacing)
        if (columns <= 0 || rows <= 0) return emptyList()
        if (columns.toLong() * rows.toLong() > MAX_MARKS) return emptyList()
        val firstX = ceil(left / spacing).toLong()
        val firstY = ceil(top / spacing).toLong()
        return buildList {
            for (row in 0 until rows) {
                val y = (firstY + row) * spacing
                for (column in 0 until columns) {
                    val x = (firstX + column) * spacing
                    add(PaintPaperDot(x, y))
                }
            }
        }
    }

    /**
     * 康奈尔：按「页」平铺 —— 每页一条提示栏竖线（到总结线为止）、一条整宽总结横线，
     * 笔记区带横线。页框固定 576×816，横线与横线纸共用 48 行距。
     */
    private fun cornell(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ): PaintPaperLayout {
        val firstCol = floor(left / PAGE_WIDTH).toLong()
        val lastCol = ceil(right / PAGE_WIDTH).toLong()
        val firstRow = floor(top / PAGE_HEIGHT).toLong()
        val lastRow = ceil(bottom / PAGE_HEIGHT).toLong()
        val tiles = (lastCol - firstCol + 1) * (lastRow - firstRow + 1)
        // 每页十几个记号；页数太多就一个都不画（同 lineCount 的取舍）。
        if (tiles <= 0 || tiles > MAX_MARKS / 16) return PaintPaperLayout()
        return PaintPaperLayout(
            lines = buildList {
                for (row in firstRow..lastRow) {
                    val pageTop = row * PAGE_HEIGHT
                    val summaryY = pageTop + PAGE_HEIGHT * SUMMARY_FRACTION
                    for (col in firstCol..lastCol) {
                        val pageLeft = col * PAGE_WIDTH
                        val pageRight = pageLeft + PAGE_WIDTH
                        val cueX = pageLeft + PAGE_WIDTH * CUE_FRACTION
                        addAll(horizontalLines(cueX, pageTop, pageRight, summaryY, RULED_SPACING))
                        add(PaintPaperLine(cueX, pageTop, cueX, summaryY))
                        add(PaintPaperLine(pageLeft, summaryY, pageRight, summaryY))
                    }
                }
            },
        )
    }

    /** 这一段里能放多少条线；太多就一个都不画（宁可没花纹也别把内存撑爆）。 */
    private fun lineCount(from: Float, to: Float, spacing: Float): Int {
        if (spacing <= 0f || !spacing.isFinite()) return 0
        val count = ((to - from) / spacing).toInt() + 1
        return if (count > MAX_MARKS) 0 else count
    }
}
