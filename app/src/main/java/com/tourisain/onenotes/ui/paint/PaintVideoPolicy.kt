package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintVideo
import java.util.Locale

/**
 * 播放器进度上的时间：分:秒（超过一小时带小时）。
 *
 * 固定用 [Locale.ROOT]：阿拉伯语等语言下别把数字也本地化了，看着像乱码。
 */
internal fun formatVideoTime(milliseconds: Int): String {
    val totalSeconds = milliseconds.coerceAtLeast(0) / 1000
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}

/**
 * 视频摆位的纯策略：放在哪、多大、两种模式怎么换算。
 *
 * 全是纯函数 —— 界面只负责画和收手势，判断一律在这里，单测直接验。
 */
object PaintVideoPolicy {
    /** 视频框最小宽度（画布像素）。 */
    const val MIN_WIDTH = 160f

    /** 视频框最大宽度（画布像素）。 */
    const val MAX_WIDTH = 1600f

    /** 导入时视频框占视野宽度的比例。 */
    const val DEFAULT_WIDTH_RATIO = 0.42f

    /** 一幅画里的视频层（一幅画只放一个视频）。 */
    fun videoLayer(layers: List<PaintLayer>): PaintLayer? =
        layers.firstOrNull { it.kind == PaintLayerKind.Video }

    /** 这一幅画里的视频摆放；没有视频返回 null。 */
    fun videoOf(layers: List<PaintLayer>): PaintVideo? = videoLayer(layers)?.video

    /**
     * 新导入的视频放在哪儿：当前视野正中。
     *
     * @param videoWidth 视频本身的宽（像素）；取不到时按 16:9 算。
     */
    fun placed(
        fileName: String,
        videoWidth: Int,
        videoHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float,
        canvasLeft: Float,
        canvasTop: Float,
    ): PaintVideo {
        val ratio = ratioOf(videoWidth.toFloat(), videoHeight.toFloat())
        val width = (viewportWidth * DEFAULT_WIDTH_RATIO).coerceIn(MIN_WIDTH, MAX_WIDTH)
        val height = width / ratio
        return PaintVideo(
            fileName = fileName,
            x = canvasLeft + (viewportWidth - width) / 2f,
            y = canvasTop + (viewportHeight - height) / 2f,
            width = width,
            height = height,
        )
    }

    /** 改宽度，高度按原比例跟着 —— 视频不变形。 */
    fun resized(video: PaintVideo, width: Float): PaintVideo {
        val w = width.coerceIn(MIN_WIDTH, MAX_WIDTH)
        return video.copy(width = w, height = w / ratioOf(video.width, video.height))
    }

    /** 拖动：位置加上这个增量。 */
    fun moved(video: PaintVideo, dx: Float, dy: Float): PaintVideo =
        video.copy(x = video.x + dx, y = video.y + dy)

    /** 换到「悬浮」：位置改按屏幕坐标算，换的时候画面别跳。 */
    fun toFloating(video: PaintVideo, screenX: Float, screenY: Float): PaintVideo =
        video.copy(x = screenX, y = screenY, floating = true)

    /** 换到「贴纸」：位置改回画布坐标。 */
    fun toPaper(video: PaintVideo, canvasX: Float, canvasY: Float): PaintVideo =
        video.copy(x = canvasX, y = canvasY, floating = false)

    /**
     * 别让悬浮的视频整个跑出屏幕（跑出去就找不着了）。
     *
     * 贴纸模式不管 —— 它在纸上，缩小画布就能找回来。
     */
    fun clampedToScreen(
        video: PaintVideo,
        viewportWidth: Float,
        viewportHeight: Float,
    ): PaintVideo {
        if (!video.floating) return video
        val margin = 48f
        val maxX = (viewportWidth - margin).coerceAtLeast(0f)
        val maxY = (viewportHeight - margin).coerceAtLeast(0f)
        val minX = (margin - video.width).coerceAtMost(maxX)
        val minY = (margin - video.height).coerceAtMost(maxY)
        return video.copy(
            x = video.x.coerceIn(minX, maxX),
            y = video.y.coerceIn(minY, maxY),
        )
    }

    /** 画面比例（宽 ÷ 高）；取不到按 16:9。 */
    fun ratioOf(width: Float, height: Float): Float =
        if (width > 0f && height > 0f) width / height else 16f / 9f
}
