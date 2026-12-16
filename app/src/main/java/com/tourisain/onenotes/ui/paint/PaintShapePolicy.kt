package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import com.tourisain.onenotes.domain.model.PaintStrokeKind
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 形状工具与选区手柄的判定层。
 *
 * 全部纯函数 —— 形状怎么生成、手柄在哪、落点命中哪个手柄、缩放后框变成什么样，
 * 都在这里算，界面只负责画和收手势。
 */
object PaintShapePolicy {
    /** 椭圆用多少段折线近似。 */
    const val ELLIPSE_SEGMENTS = 36

    /** 选区手柄的边长（画布坐标）。 */
    const val HANDLE_SIZE = 22f

    /** 缩放时框的最小/最大比例。 */
    const val MIN_SCALE = 0.05f
    const val MAX_SCALE = 40f

    // ---------------- 形状 ----------------

    /** 矩形的四个角（首尾相接）。往回拖也照样是左上角起头。 */
    fun rectanglePoints(x1: Float, y1: Float, x2: Float, y2: Float): List<PaintPoint> {
        val left = minOf(x1, x2)
        val right = maxOf(x1, x2)
        val top = minOf(y1, y2)
        val bottom = maxOf(y1, y2)
        return listOf(
            point(left, top),
            point(right, top),
            point(right, bottom),
            point(left, bottom),
            point(left, top),
        )
    }

    /** 椭圆：折线近似（纯 Kotlin，不依赖任何图形库）。 */
    fun ellipsePoints(x1: Float, y1: Float, x2: Float, y2: Float): List<PaintPoint> {
        val centerX = (x1 + x2) / 2f
        val centerY = (y1 + y2) / 2f
        val radiusX = abs(x2 - x1) / 2f
        val radiusY = abs(y2 - y1) / 2f
        if (radiusX <= 0f || radiusY <= 0f) return listOf(point(centerX, centerY))
        return (0 until ELLIPSE_SEGMENTS).map { index ->
            val angle = 2.0 * Math.PI * index / ELLIPSE_SEGMENTS
            point(
                x = centerX + (radiusX * cos(angle)).toFloat(),
                y = centerY + (radiusY * sin(angle)).toFloat(),
            )
        }
    }

    fun linePoints(x1: Float, y1: Float, x2: Float, y2: Float): List<PaintPoint> =
        listOf(point(x1, y1), point(x2, y2))

    /** 按形状种类生成点列。 */
    fun pointsFor(kind: PaintStrokeKind, x1: Float, y1: Float, x2: Float, y2: Float): List<PaintPoint> =
        when (kind) {
            PaintStrokeKind.Rectangle -> rectanglePoints(x1, y1, x2, y2)
            PaintStrokeKind.Ellipse -> ellipsePoints(x1, y1, x2, y2)
            PaintStrokeKind.Line -> linePoints(x1, y1, x2, y2)
            PaintStrokeKind.Freehand -> linePoints(x1, y1, x2, y2)
        }

    // ---------------- 选区手柄 ----------------

    /** 选区四个角的手柄（画布坐标），顺序：左上、右上、右下、左下。 */
    fun handles(rect: PaintBounds): List<BrushVertex> = listOf(
        BrushVertex(rect.left, rect.top),
        BrushVertex(rect.right, rect.top),
        BrushVertex(rect.right, rect.bottom),
        BrushVertex(rect.left, rect.bottom),
    )

    /** 落点命中了哪个手柄；没命中返回 -1。 */
    fun hitHandle(rect: PaintBounds, x: Float, y: Float, radius: Float = HANDLE_SIZE): Int {
        handles(rect).forEachIndexed { index, handle ->
            val dx = x - handle.x
            val dy = y - handle.y
            if (dx * dx + dy * dy <= radius * radius) return index
        }
        return -1
    }

    /**
     * 屏幕坐标下命中了哪个手柄。手柄边长按画布坐标固定（HANDLE_SIZE），
     * 屏幕上会随缩放变大变小，所以命中半径要乘上缩放比。
     */
    fun hitHandleScreen(
        rect: PaintBounds,
        transform: PaintCanvasTransform,
        screenX: Float,
        screenY: Float,
    ): Int {
        val radius = HANDLE_SIZE * transform.scale / 2f
        handles(rect).forEachIndexed { index, handle ->
            val onScreen = transform.canvasToScreen(handle.x, handle.y)
            val dx = screenX - onScreen.x
            val dy = screenY - onScreen.y
            if (dx * dx + dy * dy <= radius * radius) return index
        }
        return -1
    }

    /**
     * 拖角缩放：**对角不动**，被拖的那个角跟着手指走。
     * 返回缩放后的框，以及用哪个变换能把它对上。
     */
    fun scaleRect(rect: PaintBounds, cornerIndex: Int, newX: Float, newY: Float): Pair<PaintBounds, PaintTransform> {
        val corners = handles(rect)
        val anchor = corners[(cornerIndex + 2) % 4]
        val corner = corners[cornerIndex]
        val startLength = hypot((corner.x - anchor.x).toDouble(), (corner.y - anchor.y).toDouble()).toFloat()
        if (startLength <= 0f) return rect to PaintTransform()
        val newLength = hypot((newX - anchor.x).toDouble(), (newY - anchor.y).toDouble()).toFloat()
        val factor = (newLength / startLength).coerceIn(MIN_SCALE, MAX_SCALE)
        val scaled = PaintBounds(
            left = anchor.x + (rect.left - anchor.x) * factor,
            top = anchor.y + (rect.top - anchor.y) * factor,
            right = anchor.x + (rect.right - anchor.x) * factor,
            bottom = anchor.y + (rect.bottom - anchor.y) * factor,
        )
        return scaled to PaintTransform().around(anchor.x, anchor.y, factor)
    }

    private fun point(x: Float, y: Float) = PaintPoint(x = x, y = y, pressure = 1f, timeMs = 0L)
}

/**
 * 一次形状拖动：按下那一下是原点，之后每次预览都从原点算。
 *
 * 原点必须自己记着 —— 椭圆的点列第一个点在右端，不是原点。
 * 拿预览的第一个点当下一回的原点，形状拖到第二下就会跳。
 */
data class PaintShapeDrag(
    val origin: PaintPoint,
    val kind: PaintStrokeKind,
) {
    /** 拖到 current 时的预览点列。 */
    fun preview(current: PaintPoint): List<PaintPoint> =
        PaintShapePolicy.pointsFor(kind, origin.x, origin.y, current.x, current.y)
}
