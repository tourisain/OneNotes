package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint

/**
 * 一笔的点：全收着，按节奏推给界面。
 *
 * 触控笔 120~240Hz —— 一次事件推一次界面纯属浪费，一帧最多推一次就够
 * （推得再勤也不会多画一帧）。点还是全收着，抬笔时一起推出去，一个都不丢。
 *
 * 手指还是来一个推一个：手感不能变。
 */
class PaintStrokeBuffer {
    private val points = ArrayList<PaintPoint>()
    private var lastPublishedMs = 0L

    /** 这一笔是不是触控笔画的（推给界面的节奏不一样）。 */
    var stylus: Boolean = false
        private set

    /** 起新的一笔。[stylus] = 触控笔画的。 */
    fun begin(stylus: Boolean) {
        points.clear()
        lastPublishedMs = 0L
        this.stylus = stylus
    }

    /** 收一个点。返回 true = 该把这一笔推给界面了。 */
    fun add(point: PaintPoint, nowMs: Long): Boolean {
        points += point
        if (!stylus) return true
        if (!PaintStylusPolicy.shouldPublish(nowMs, lastPublishedMs)) return false
        lastPublishedMs = nowMs
        return true
    }

    /** 到目前为止收到的全部点 —— 抬笔时推出去的那一份，一个都不少。 */
    fun snapshot(): List<PaintPoint> = points.toList()
}
