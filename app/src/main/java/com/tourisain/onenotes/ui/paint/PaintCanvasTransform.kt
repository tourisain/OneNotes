package com.tourisain.onenotes.ui.paint

/**
 * 画布的缩放平移变换。
 *
 * **画布坐标原点在视口中心**，屏幕坐标原点在屏幕左上角。
 * 笔画存的是画布坐标 —— 缩放平移只改变「怎么显示」，
 * 不动已经存下来的数据。
 */
data class PaintCanvasTransform(
    val viewportWidth: Float = 0f,
    val viewportHeight: Float = 0f,
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
) {
    /**
     * 视口变了（分屏拖动、折叠屏展开、窗口尺寸变化）。
     *
     * **偏移要补偿**：窗口一变，屏幕中心对应的画布坐标就得跟着挪，
     * 否则已经画好的内容会「跳」到别处去 —— 用户看着像是画的东西没了，
     * 接着画也会跟之前的笔画对不上。
     *
     * 补偿后：同一个屏幕位置仍然对应同一个画布坐标，笔画跨尺寸变化也是连的。
     */
    fun withViewport(width: Float, height: Float): PaintCanvasTransform {
        val shiftX = (viewportWidth - width) / 2f
        val shiftY = (viewportHeight - height) / 2f
        return copy(
            viewportWidth = width,
            viewportHeight = height,
            offsetX = offsetX + shiftX,
            offsetY = offsetY + shiftY,
        )
    }

    fun screenToCanvas(x: Float, y: Float): BrushVertex = BrushVertex(
        x = (x - viewportWidth / 2f - offsetX) / scale,
        y = (y - viewportHeight / 2f - offsetY) / scale,
    )

    fun canvasToScreen(x: Float, y: Float): BrushVertex = BrushVertex(
        x = x * scale + viewportWidth / 2f + offsetX,
        y = y * scale + viewportHeight / 2f + offsetY,
    )

    /** 以屏幕上某点为锚缩放：那个点下面的画布内容保持不动。 */
    fun zoomed(factor: Float, focusX: Float, focusY: Float): PaintCanvasTransform {
        if (factor <= 0f || !factor.isFinite()) return this
        val nextScale = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        val anchor = screenToCanvas(focusX, focusY)
        return copy(
            scale = nextScale,
            offsetX = focusX - viewportWidth / 2f - anchor.x * nextScale,
            offsetY = focusY - viewportHeight / 2f - anchor.y * nextScale,
        )
    }

    fun panned(dx: Float, dy: Float): PaintCanvasTransform =
        copy(offsetX = offsetX + dx, offsetY = offsetY + dy)

    companion object {
        const val MIN_SCALE = 0.1f
        const val MAX_SCALE = 8f
    }
}
