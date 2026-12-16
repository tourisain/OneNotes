package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import kotlin.math.hypot

/**
 * 笔画稳定与美化（纯函数）。
 *
 * 稳定 = 相邻点做移动平均，强度随 stability 递增；
 * 美化 = 稳定 + 去尖刺（把明显偏离相邻两点的折角拉回线上）。
 *
 * 两个函数都**保留首尾点** —— 笔画的起落不能被抹掉；
 * 点数少于 3 个时原样返回。
 */
object PaintStrokeStabilizer {
    /** 强度上限：1.0 会把直线也抹圆，留一点余量。 */
    const val MAX_STRENGTH = 0.9f

    /** 去尖刺的判定距离（画布像素）：偏得比它远才算尖刺。 */
    const val SPIKE_THRESHOLD = 3f

    /** 稳定：移动平均。stability = 0 时原样返回。 */
    fun stabilize(points: List<PaintPoint>, stability: Float): List<PaintPoint> {
        if (points.size < 3) return points
        val strength = stability.coerceIn(0f, 1f) * MAX_STRENGTH
        if (strength <= 0f) return points
        val smoothed = ArrayList<PaintPoint>(points.size)
        smoothed += points.first()
        for (index in 1 until points.size - 1) {
            val previous = points[index - 1]
            val next = points[index + 1]
            val midX = (previous.x + next.x) / 2f
            val midY = (previous.y + next.y) / 2f
            smoothed += points[index].copy(
                x = points[index].x + (midX - points[index].x) * strength,
                y = points[index].y + (midY - points[index].y) * strength,
            )
        }
        smoothed += points.last()
        return smoothed
    }

    /** 美化 = 稳定 + 去尖刺。 */
    fun beautify(points: List<PaintPoint>, stability: Float): List<PaintPoint> {
        val smoothed = stabilize(points, stability)
        if (smoothed.size < 3) return smoothed
        val strength = stability.coerceIn(0f, 1f)
        if (strength <= 0f) return smoothed
        val beautified = ArrayList<PaintPoint>(smoothed.size)
        beautified += smoothed.first()
        for (index in 1 until smoothed.size - 1) {
            val previous = smoothed[index - 1]
            val here = smoothed[index]
            val next = smoothed[index + 1]
            val midX = (previous.x + next.x) / 2f
            val midY = (previous.y + next.y) / 2f
            val deviation = hypot((here.x - midX).toDouble(), (here.y - midY).toDouble()).toFloat()
            if (deviation <= SPIKE_THRESHOLD) {
                beautified += here
                continue
            }
            // 偏得越远拉得越多，最多拉到相邻两点的中点。
            val pull = ((deviation - SPIKE_THRESHOLD) / SPIKE_THRESHOLD).coerceIn(0f, 1f) * strength
            beautified += here.copy(
                x = here.x + (midX - here.x) * pull,
                y = here.y + (midY - here.y) * pull,
            )
        }
        beautified += smoothed.last()
        return beautified
    }
}
