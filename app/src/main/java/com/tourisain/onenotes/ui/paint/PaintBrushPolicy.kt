package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import kotlin.math.roundToInt

/**
 * 一支笔的渲染参数：压力 → 宽度的范围 + 起收笔的 taper。
 *
 * 已提交的笔画用 [DEFAULT] 渲染（笔的手感已经烘焙进点列的压力里），
 * 正在画的那一笔用当前笔自己的参数渲染。
 */
data class PaintBrushProfile(
    val minWidthRatio: Float,
    val maxWidthRatio: Float,
    val taperStartRatio: Float,
    val taperEndRatio: Float,
) {
    companion object {
        /** 引擎默认：老笔画（没烘焙过）就按它渲染，样子跟以前一样。 */
        val DEFAULT = PaintBrushProfile(
            minWidthRatio = PaintBrushEngine.DEFAULT_MIN_WIDTH_RATIO,
            maxWidthRatio = PaintBrushEngine.DEFAULT_MAX_WIDTH_RATIO,
            taperStartRatio = PaintBrushEngine.DEFAULT_TAPER_START_RATIO,
            taperEndRatio = PaintBrushEngine.DEFAULT_TAPER_END_RATIO,
        )
    }
}

/** 这支笔的渲染参数。 */
fun PaintBrush.profile(): PaintBrushProfile {
    val width = PaintBrushPolicy.widthRatios(pressureSensitivity)
    val taper = PaintBrushPolicy.taperRatios(tipSharpness)
    return PaintBrushProfile(
        minWidthRatio = width.first,
        maxWidthRatio = width.second,
        taperStartRatio = taper.first,
        taperEndRatio = taper.second,
    )
}

/**
 * 笔的参数 → 渲染参数（纯函数）。
 *
 * 公式都写在这里，界面与 ViewModel 只调它，方便单测盯住数值。
 */
object PaintBrushPolicy {
    /** 压力灵敏度拉满时，压感最小能把笔压到基准粗细的这个比例。 */
    const val MIN_WIDTH_RATIO = 0.15f

    /** 笔头最钝时的起笔 taper 比例（taper 越长 = 越钝）。 */
    const val BLUNT_TAPER_START = 0.30f

    /** 笔头最钝时的收笔 taper 比例。 */
    const val BLUNT_TAPER_END = 0.34f

    /**
     * 压力灵敏度 → (minWidthRatio, maxWidthRatio)。
     *
     * 灵敏度 0 = 固定宽度（min = max = 1，粗细完全不跟压感走）；
     * 灵敏度 1 = 最宽可以到基准宽度，最细压到 [MIN_WIDTH_RATIO]。
     */
    fun widthRatios(pressureSensitivity: Float): Pair<Float, Float> {
        val sensitivity = pressureSensitivity.coerceIn(0f, 1f)
        val min = 1f - (1f - MIN_WIDTH_RATIO) * sensitivity
        return min to 1f
    }

    /**
     * 笔头尖度 → (taperStartRatio, taperEndRatio)。
     *
     * 尖度越高 taper 越短（起收笔越尖）。上限就是引擎默认值：
     * 比默认更尖的笔没法用「烘焙进压力」的方式还原（见 [bakeShape]）。
     */
    fun taperRatios(tipSharpness: Float): Pair<Float, Float> {
        val sharpness = tipSharpness.coerceIn(0f, 1f)
        val start = BLUNT_TAPER_START +
            (PaintBrushEngine.DEFAULT_TAPER_START_RATIO - BLUNT_TAPER_START) * sharpness
        val end = BLUNT_TAPER_END +
            (PaintBrushEngine.DEFAULT_TAPER_END_RATIO - BLUNT_TAPER_END) * sharpness
        return start to end
    }

    /** 浓度 → 颜色 alpha（0~255）。 */
    fun concentrationAlpha(concentration: Float): Int =
        (concentration.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)

    /** 这支笔画出来的颜色：笔的颜色 + 浓度（alpha）。 */
    fun strokeColor(brush: PaintBrush): Int =
        (concentrationAlpha(brush.concentration) shl 24) or (brush.color and 0x00FFFFFF)

    /**
     * 把笔的手感**烘焙**进点列的压力。
     *
     * 为什么要有这一步：PaintStroke 里存不下笔的参数（画作模型是定死的），
     * 可笔画存进库以后还得按落笔时那支笔的手感画回来。于是提前把
     * 「压力 → 宽度」和「起收笔 taper」算进压力值里，渲染时用引擎默认比例
     * 就能还原出这支笔的手感；老笔画（没烘焙过）照旧用默认比例渲染，样子不变。
     *
     * 只有起收笔那一小段会因削顶（压力夹到 0）有零点几个像素的误差。
     */
    fun bakeShape(points: List<PaintPoint>, brush: PaintBrush): List<PaintPoint> {
        val clean = PaintBrushEngine.cleanSamples(points)
        if (clean.size < 2) return clean
        val profile = brush.profile()
        val progress = PaintBrushEngine.progressRatios(clean)
        val floor = PaintBrushEngine.DEFAULT_MIN_WIDTH_RATIO
        val span = PaintBrushEngine.DEFAULT_MAX_WIDTH_RATIO - floor
        return clean.mapIndexed { index, point ->
            val pressure = point.pressure.coerceIn(0f, 1f)
            val byProfile = profile.minWidthRatio +
                (profile.maxWidthRatio - profile.minWidthRatio) * pressure
            val brushTaper = PaintBrushEngine.taperFactor(
                progress[index],
                profile.taperStartRatio,
                profile.taperEndRatio,
            )
            val defaultTaper = PaintBrushEngine.taperFactor(
                progress[index],
                PaintBrushEngine.DEFAULT_TAPER_START_RATIO,
                PaintBrushEngine.DEFAULT_TAPER_END_RATIO,
            )
            // 两边的 taper 都是从 0 线性升到 1，比值就是「这支笔相对默认钝还是尖」。
            val ratio = if (defaultTaper > 0f) brushTaper / defaultTaper else 0f
            val baked = (byProfile * ratio - floor) / span
            point.copy(pressure = baked.coerceIn(0f, 1f))
        }
    }
}
