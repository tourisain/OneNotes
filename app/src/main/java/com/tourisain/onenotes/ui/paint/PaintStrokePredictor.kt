package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import kotlin.math.hypot

/**
 * 笔画预测（纯函数）。
 *
 * 手指还没跟上时，先按最近几点的方向与速度把笔画「画出去」一两点，
 * 屏幕上看起来就更跟手。下一帧的真实点到了就把预测点顶掉。
 *
 * 宁可慢一点也不画怪尾巴：速度不够快、方向不可靠时一律不预测。
 */
object PaintStrokePredictor {
    /** 低于这个速度（画布像素/毫秒）不预测。 */
    const val MIN_SPEED = 0.25f

    /** 最近两段加起来至少要这么长，方向才靠谱。 */
    const val MIN_DIRECTION_LENGTH = 2f

    /** 最多预测几个点。 */
    const val MAX_PREDICTED_POINTS = 2

    /**
     * 沿趋势延伸出来的预测点。没有把握就返回空列表。
     *
     * @param maxPoints 最多预测几个点（1~2 个就够，再多会拖出一条怪尾巴）。
     */
    fun predict(points: List<PaintPoint>, maxPoints: Int = MAX_PREDICTED_POINTS): List<PaintPoint> {
        if (points.size < 3 || maxPoints <= 0) return emptyList()
        val last = points[points.size - 1]
        val previous = points[points.size - 2]
        val beforePrevious = points[points.size - 3]
        val directionX = last.x - beforePrevious.x
        val directionY = last.y - beforePrevious.y
        val directionLength = hypot(directionX.toDouble(), directionY.toDouble()).toFloat()
        if (directionLength < MIN_DIRECTION_LENGTH) return emptyList()
        val unitX = directionX / directionLength
        val unitY = directionY / directionLength
        val stepX = last.x - previous.x
        val stepY = last.y - previous.y
        val stepLength = hypot(stepX.toDouble(), stepY.toDouble()).toFloat()
        if (stepLength <= 0f) return emptyList()
        val elapsed = (last.timeMs - previous.timeMs).toFloat()
        if (elapsed <= 0f) return emptyList()
        if (stepLength / elapsed < MIN_SPEED) return emptyList()
        val predicted = ArrayList<PaintPoint>(maxPoints)
        var x = last.x
        var y = last.y
        var timeMs = last.timeMs
        repeat(maxPoints) {
            x += unitX * stepLength
            y += unitY * stepLength
            timeMs += elapsed.toLong()
            predicted += PaintPoint(x = x, y = y, pressure = last.pressure, timeMs = timeMs)
        }
        return predicted
    }
}
