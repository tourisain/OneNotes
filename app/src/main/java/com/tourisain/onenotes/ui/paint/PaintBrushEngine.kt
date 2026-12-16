package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** 轮廓上的一个顶点。 */
data class BrushVertex(val x: Float, val y: Float)

/**
 * 压感笔尖引擎。
 *
 * 三个机制（思路来自 perfect-freehand，代码自己写，不碰它的源码）：
 * 1. **变宽** —— 半径随压感在 [minWidthRatio, maxWidthRatio] 之间插值；
 * 2. **taper** —— 起笔尖入纸、收笔提锋：整笔首尾按沿程比例把半径收到 0；
 * 3. **尖角不跨接** —— 相邻方向向量点积为负（转角超过 90°）就断开，
 *    轮廓不从一个拐角硬连到另一边。
 *
 * 全是纯计算，不碰 Compose，可以在 JVM 单测里直接验数值。
 */
object PaintBrushEngine {
    const val DEFAULT_MIN_WIDTH_RATIO = 0.15f
    const val DEFAULT_MAX_WIDTH_RATIO = 1f
    const val DEFAULT_TAPER_START_RATIO = 0.10f
    const val DEFAULT_TAPER_END_RATIO = 0.16f

    /** 相邻方向向量点积小于它就算尖角。0 = 直角。 */
    const val SHARP_CORNER_COS = 0f

    /** 重采样间距 = baseWidth × 这个比例：输入疏密不均时轮廓才匀。 */
    private const val RESAMPLE_RATIO = 0.08f
    private const val MIN_SAMPLE_DISTANCE = 0.01f
    private const val DOT_VERTEX_COUNT = 16

    /**
     * 一笔的轮廓。**每一项是一段闭合多边形** —— 遇到尖角会切成多段，
     * 渲染时逐段填充，拐角处就不会拉出一条横跨的直线。
     */
    fun outline(
        points: List<PaintPoint>,
        baseWidth: Float,
        minWidthRatio: Float = DEFAULT_MIN_WIDTH_RATIO,
        maxWidthRatio: Float = DEFAULT_MAX_WIDTH_RATIO,
        taperStartRatio: Float = DEFAULT_TAPER_START_RATIO,
        taperEndRatio: Float = DEFAULT_TAPER_END_RATIO,
        sharpCornerCos: Float = SHARP_CORNER_COS,
    ): List<List<BrushVertex>> {
        val clean = cleanSamples(points)
        if (clean.isEmpty()) return emptyList()
        val width = baseWidth.coerceAtLeast(1f)
        if (clean.size == 1) {
            return listOf(dotOutline(clean[0], radiusAt(0f, 0f, clean[0].pressure, width, minWidthRatio, maxWidthRatio, 0f, 0f)))
        }

        val arcs = arcLengths(clean)
        val total = arcs[arcs.size - 1]
        // 尖角必须在**原始点**上判定：重采样会把拐角抹成一个渐变，转角就看不出来了。
        val segments = splitAtSharpCorners(clean, arcs, sharpCornerCos)
        val step = (width * RESAMPLE_RATIO).coerceAtLeast(MIN_SAMPLE_DISTANCE)
        return segments.mapNotNull { segment ->
            val nodes = resampleSegment(segment, step, total, width, minWidthRatio, maxWidthRatio, taperStartRatio, taperEndRatio)
            val outline = buildOutline(nodes)
            if (outline.size >= 3) outline else null
        }
    }

    /**
     * 每个采样点的半径。taper 按**整笔**的沿程比例算，不按分段算 ——
     * 否则一笔被尖角切成三段，每段都各自起笔收笔，看着像三笔。
     */
    internal fun radii(
        points: List<PaintPoint>,
        baseWidth: Float,
        minWidthRatio: Float,
        maxWidthRatio: Float,
        taperStartRatio: Float,
        taperEndRatio: Float,
    ): FloatArray {
        if (points.isEmpty()) return FloatArray(0)
        val arcs = arcLengths(points)
        val total = arcs[arcs.size - 1]
        return FloatArray(points.size) { index ->
            radiusAt(
                arc = arcs[index],
                total = total,
                pressure = points[index].pressure,
                width = baseWidth.coerceAtLeast(1f),
                minWidthRatio = minWidthRatio,
                maxWidthRatio = maxWidthRatio,
                taperStartRatio = taperStartRatio,
                taperEndRatio = taperEndRatio,
            )
        }
    }

    private fun radiusAt(
        arc: Float,
        total: Float,
        pressure: Float,
        width: Float,
        minWidthRatio: Float,
        maxWidthRatio: Float,
        taperStartRatio: Float,
        taperEndRatio: Float,
    ): Float {
        val half = width.coerceAtLeast(1f) / 2f
        val byPressure = half * (minWidthRatio + (maxWidthRatio - minWidthRatio) * pressure.coerceIn(0f, 1f))
        val progress = if (total > 0f) arc / total else 0f
        val taper = taperFactor(progress, taperStartRatio, taperEndRatio)
        return (byPressure * taper).coerceAtLeast(0f)
    }

    /**
     * 沿程比例处的 taper 系数：起笔尖入纸、收笔提锋。
     *
     * 单独拎出来，是为了让「把笔的手感烘焙进压力」和渲染用同一套公式。
     */
    fun taperFactor(progress: Float, taperStartRatio: Float, taperEndRatio: Float): Float {
        var taper = 1f
        if (taperStartRatio > 0f && progress < taperStartRatio) {
            taper = progress / taperStartRatio
        }
        if (taperEndRatio > 0f && progress > 1f - taperEndRatio) {
            taper = minOf(taper, (1f - progress) / taperEndRatio)
        }
        return taper
    }

    /** 每个点的沿程比例（0~1）：taper 与烘焙都要用。 */
    internal fun progressRatios(points: List<PaintPoint>): FloatArray {
        if (points.isEmpty()) return FloatArray(0)
        val arcs = arcLengths(points)
        val total = arcs[arcs.size - 1]
        return FloatArray(points.size) { index ->
            if (total > 0f) arcs[index] / total else 0f
        }
    }

    internal fun cleanSamples(points: List<PaintPoint>): List<PaintPoint> {
        val out = ArrayList<PaintPoint>(points.size)
        for (point in points) {
            if (!point.x.isFinite() || !point.y.isFinite()) continue
            if (out.isNotEmpty() && distance(out[out.size - 1], point) < MIN_SAMPLE_DISTANCE) continue
            out.add(point)
        }
        return out
    }

    private fun arcLengths(points: List<PaintPoint>): FloatArray {
        val arcs = FloatArray(points.size)
        for (i in 1 until points.size) {
            arcs[i] = arcs[i - 1] + distance(points[i - 1], points[i])
        }
        return arcs
    }

    private data class Segment(val points: List<PaintPoint>, val startArc: Float)

    private data class Node(val point: PaintPoint, val radius: Float)

    /** 尖角处断开：一笔在拐角前后各成一段，轮廓不跨拐角连线。 */
    private fun splitAtSharpCorners(
        points: List<PaintPoint>,
        arcs: FloatArray,
        sharpCornerCos: Float,
    ): List<Segment> {
        val count = points.size
        if (count < 3) return listOf(Segment(points, 0f))
        val corners = ArrayList<Int>()
        for (i in 1 until count - 1) {
            if (directionDot(points[i - 1], points[i], points[i + 1]) < sharpCornerCos) corners.add(i)
        }
        if (corners.isEmpty()) return listOf(Segment(points, 0f))
        val segments = ArrayList<Segment>()
        var start = 0
        for (corner in corners) {
            segments.add(Segment(points.subList(start, corner + 1), arcs[start]))
            start = corner
        }
        segments.add(Segment(points.subList(start, count), arcs[start]))
        return segments
    }

    /** 按弧长等距重采样，并保留**整笔**的沿程位置（taper 要用）。 */
    private fun resampleSegment(
        segment: Segment,
        step: Float,
        total: Float,
        width: Float,
        minWidthRatio: Float,
        maxWidthRatio: Float,
        taperStartRatio: Float,
        taperEndRatio: Float,
    ): List<Node> {
        val source = segment.points
        val nodes = ArrayList<Node>(source.size + 8)
        var arc = segment.startArc
        nodes.add(nodeAt(source[0], arc, total, width, minWidthRatio, maxWidthRatio, taperStartRatio, taperEndRatio))
        if (source.size == 1) return nodes
        var pending = 0f
        for (i in 1 until source.size) {
            val from = source[i - 1]
            val to = source[i]
            val segmentLength = distance(from, to)
            if (segmentLength <= 0f) continue
            var consumed = 0f
            while (pending + (segmentLength - consumed) >= step) {
                val need = step - pending
                consumed += need
                val t = consumed / segmentLength
                arc += need
                nodes.add(
                    nodeAt(
                        PaintPoint(
                            x = from.x + (to.x - from.x) * t,
                            y = from.y + (to.y - from.y) * t,
                            pressure = from.pressure + (to.pressure - from.pressure) * t,
                            timeMs = from.timeMs + ((to.timeMs - from.timeMs) * t).toLong(),
                        ),
                        arc,
                        total,
                        width,
                        minWidthRatio,
                        maxWidthRatio,
                        taperStartRatio,
                        taperEndRatio,
                    ),
                )
                pending = 0f
            }
            pending += segmentLength - consumed
            arc += segmentLength - consumed
        }
        nodes.add(
            nodeAt(
                source[source.size - 1],
                arc,
                total,
                width,
                minWidthRatio,
                maxWidthRatio,
                taperStartRatio,
                taperEndRatio,
            ),
        )
        return nodes
    }

    private fun nodeAt(
        point: PaintPoint,
        arc: Float,
        total: Float,
        width: Float,
        minWidthRatio: Float,
        maxWidthRatio: Float,
        taperStartRatio: Float,
        taperEndRatio: Float,
    ): Node = Node(
        point = point,
        radius = radiusAt(arc, total, point.pressure, width, minWidthRatio, maxWidthRatio, taperStartRatio, taperEndRatio),
    )

    /** 左轮廓 + 右轮廓反转 = 一段闭合多边形。 */
    private fun buildOutline(nodes: List<Node>): List<BrushVertex> {
        val count = nodes.size
        if (count < 2) return emptyList()
        val left = ArrayList<BrushVertex>(count)
        val right = ArrayList<BrushVertex>(count)
        for (i in 0 until count) {
            val node = nodes[i]
            val dx: Float
            val dy: Float
            when (i) {
                0 -> {
                    dx = nodes[1].point.x - node.point.x
                    dy = nodes[1].point.y - node.point.y
                }
                count - 1 -> {
                    dx = node.point.x - nodes[count - 2].point.x
                    dy = node.point.y - nodes[count - 2].point.y
                }
                else -> {
                    dx = nodes[i + 1].point.x - nodes[i - 1].point.x
                    dy = nodes[i + 1].point.y - nodes[i - 1].point.y
                }
            }
            val length = hypot(dx.toDouble(), dy.toDouble()).toFloat()
            val nx = if (length > 0f) -dy / length else 0f
            val ny = if (length > 0f) dx / length else 0f
            val radius = node.radius
            left.add(BrushVertex(node.point.x + nx * radius, node.point.y + ny * radius))
            right.add(BrushVertex(node.point.x - nx * radius, node.point.y - ny * radius))
        }
        val outline = ArrayList<BrushVertex>(count * 2)
        outline.addAll(left)
        for (i in right.indices.reversed()) outline.add(right[i])
        return outline
    }

    /** 只点一下（没拖动）也要看得见：一个圆点。 */
    private fun dotOutline(center: PaintPoint, radius: Float): List<BrushVertex> {
        val r = radius.coerceAtLeast(0.5f)
        return (0 until DOT_VERTEX_COUNT).map { index ->
            val angle = 2.0 * Math.PI * index / DOT_VERTEX_COUNT
            BrushVertex(
                x = center.x + (r * cos(angle)).toFloat(),
                y = center.y + (r * sin(angle)).toFloat(),
            )
        }
    }

    /** 相邻两段方向的夹角余弦；负数 = 转角超过 90°。 */
    private fun directionDot(previous: PaintPoint, here: PaintPoint, next: PaintPoint): Float {
        val dx1 = here.x - previous.x
        val dy1 = here.y - previous.y
        val dx2 = next.x - here.x
        val dy2 = next.y - here.y
        val len1 = hypot(dx1.toDouble(), dy1.toDouble()).toFloat()
        val len2 = hypot(dx2.toDouble(), dy2.toDouble()).toFloat()
        if (len1 <= 0f || len2 <= 0f) return 1f
        return (dx1 * dx2 + dy1 * dy2) / (len1 * len2)
    }

    private fun distance(a: PaintPoint, b: PaintPoint): Float =
        hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
}
