package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintTool
import kotlin.math.max

/** 指针的种类。不依赖 Compose，纯 JVM 就能测。 */
enum class PaintPointerKind {
    /** 手指 / 模拟器触摸。 */
    FINGER,

    /** 触控笔笔尖。 */
    STYLUS,

    /** 触控笔的橡皮头（笔翻过来那一头）。 */
    ERASER,
}

/**
 * 真实触控笔的规矩。
 *
 * 落笔判定都收在这里：纯函数，不碰 Compose，能在 JVM 单测里盯住数值。
 *
 * 三件事：
 * 1. **防手掌误触** —— 笔在手上时，手指（手掌）落在屏幕上不算数；
 * 2. **笔的橡皮头** —— 笔翻过来那一头就是橡皮；
 * 3. **笔身侧倒** —— 接触面变大，同样的力压出更宽的线。
 */
object PaintStylusPolicy {
    /** 笔身侧倒到这个角度算「完全侧倒」。 */
    const val MAX_TILT_DEGREES = 90f

    /** 侧倒最多把压感顶到这个值。 */
    const val TILT_PRESSURE_GAIN = 0.25f

    /** 触控笔上报 120~240Hz：一帧最多往界面推一次就够，推得再勤也不会多画一帧。 */
    const val PUBLISH_INTERVAL_MS = 16L

    /**
     * 这一笔跟谁：**笔优先**。
     *
     * 笔在手上时，手指（手掌）落在屏幕上不算数 —— 防误触就靠这一条。
     * 返回 null = 这一刻没有该跟的指针。
     */
    fun pickTracked(kinds: List<PaintPointerKind>): PaintPointerKind? {
        kinds.firstOrNull { it != PaintPointerKind.FINGER }?.let { return it }
        return if (kinds.contains(PaintPointerKind.FINGER)) PaintPointerKind.FINGER else null
    }

    /** 侧倒多少度 → 0~1（0 = 垂直握笔，1 = 完全侧倒）。 */
    fun tiltFactor(tiltDegrees: Float): Float =
        (tiltDegrees / MAX_TILT_DEGREES).coerceIn(0f, 1f)

    /** 侧倒并进压感：笔身一倒，接触面变大，同样的力压出更宽的线。 */
    fun tiltPressure(tiltDegrees: Float): Float = tiltFactor(tiltDegrees) * TILT_PRESSURE_GAIN

    /**
     * 落笔真正用的压感。
     *
     * 手指与模拟器报不出压感（0）就按满压 —— 笔画才有正常粗细。
     * 笔用真实压感；笔身侧倒时压感顶不过侧倒（侧倒更大）。
     */
    fun effectivePressure(raw: Float, tiltDegrees: Float): Float {
        val base = if (raw <= 0f) 1f else raw.coerceIn(0f, 1f)
        return max(base, tiltPressure(tiltDegrees))
    }

    /** 笔的橡皮头 → 这一笔就是橡皮；其它情况用当前工具。 */
    fun toolFor(kind: PaintPointerKind, current: PaintTool): PaintTool =
        if (kind == PaintPointerKind.ERASER) PaintTool.Eraser else current

    /**
     * 触控笔模式关着时，什么指针都当手指 ——
     * 防误触、橡皮头、侧倒这三样全部失效，笔就跟普通手指一样画。
     */
    fun kindOf(raw: PaintPointerKind, stylusModeEnabled: Boolean): PaintPointerKind =
        if (stylusModeEnabled) raw else PaintPointerKind.FINGER

    /** 该不该把这一笔推给界面（触控笔路径用）。 */
    fun shouldPublish(nowMs: Long, lastPublishedMs: Long): Boolean =
        nowMs - lastPublishedMs >= PUBLISH_INTERVAL_MS
}
