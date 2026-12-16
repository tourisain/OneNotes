package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintStroke

/** 笔画连同笔宽占的矩形。 */
data class PaintBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * 绘画模式的判定层。
 *
 * 「能不能画」「可不可以撤销」「占了多大地方」这类问题一律在这里回答，
 * Composable 只负责画和收手势，不在界面上散落判断。
 */
object PaintGeometryPolicy {
    /** 点是否落在画布内（含边界）。 */
    fun isInsideCanvas(x: Float, y: Float, width: Float, height: Float): Boolean =
        x >= 0f && y >= 0f && x <= width && y <= height

    /** 画布上至少要有一笔才谈得上撤销。 */
    fun canUndo(strokeCount: Int): Boolean = strokeCount > 0

    /** 所有笔画的包围盒；一笔都没画时返回 null。 */
    fun bounds(strokes: List<PaintStroke>): PaintBounds? {
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        var found = false
        for (stroke in strokes) {
            val half = stroke.width.coerceAtLeast(0f) / 2f
            for (point in stroke.points) {
                if (!point.x.isFinite() || !point.y.isFinite()) continue
                found = true
                left = minOf(left, point.x - half)
                top = minOf(top, point.y - half)
                right = maxOf(right, point.x + half)
                bottom = maxOf(bottom, point.y + half)
            }
        }
        return if (found) PaintBounds(left, top, right, bottom) else null
    }

    /** 一笔自己的包围盒。点画不出来时返回 null。 */
    fun strokeBounds(stroke: PaintStroke): PaintBounds? = bounds(listOf(stroke))

    /** 拉出来的框：两点的最小外接矩形（可以从右上往左下拉）。 */
    fun rectOf(x1: Float, y1: Float, x2: Float, y2: Float): PaintBounds = PaintBounds(
        left = minOf(x1, x2),
        top = minOf(y1, y2),
        right = maxOf(x1, x2),
        bottom = maxOf(y1, y2),
    )

    /** 两个框有没有碰上（含边界相接）。 */
    fun intersects(a: PaintBounds, b: PaintBounds): Boolean =
        a.left <= b.right && b.left <= a.right && a.top <= b.bottom && b.top <= a.bottom
}
