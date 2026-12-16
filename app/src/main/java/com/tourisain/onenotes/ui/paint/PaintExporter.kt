package com.tourisain.onenotes.ui.paint

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.os.Build
import com.tourisain.onenotes.domain.model.PaintBlendMode
import com.tourisain.onenotes.domain.model.PaintTool
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * 把导出方案渲染成 PNG 字节。
 *
 * 跟笔记那边的导出走同一套（android.graphics 的 Bitmap + Canvas + Paint），
 * 所以导出图和屏幕上的观感一致 —— 纸面花样与背景色也照屏幕那样画。
 */
object PaintExporter {
    /**
     * 渲染成 PNG。
     *
     * @param imagesDir 图片层图片所在目录（app 私有目录下的图片目录）。
     * @param fontResolver 文字层的手写字体怎么找（按 id 给出 Typeface）。传 null 就用系统默认字体。
     */
    fun renderPng(
        plan: PaintExportPlan,
        imagesDir: File,
        fontResolver: ((String) -> android.graphics.Typeface?)? = null,
    ): ByteArray? = runCatching {
        val bitmap = Bitmap.createBitmap(plan.width, plan.height, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bitmap)
        canvas.drawColor(plan.backgroundColor)
        // 缩放与平移都交给画布：下面画的坐标一律是画布坐标，不用再手动加偏移。
        canvas.save()
        canvas.scale(plan.scale, plan.scale)
        canvas.translate(plan.offsetX, plan.offsetY)
        drawPaper(canvas, plan)
        // 图片层先画 —— 图上的批注要压在图**上面**（画在后面会被整张图盖掉）。
        for (image in plan.images) {
            val file = File(imagesDir, image.fileName)
            if (!file.exists()) continue
            val source = BitmapFactory.decodeFile(file.absolutePath) ?: continue
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                alpha = (image.alpha.coerceIn(0f, 1f) * 255f).toInt()
                isFilterBitmap = true
            }
            canvas.drawBitmap(
                source,
                null,
                RectF(
                    image.x,
                    image.y,
                    image.x + image.width,
                    image.y + image.height,
                ),
                paint,
            )
            source.recycle()
        }
        for (stroke in plan.strokes) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                // 橡皮铺的是纸色，不是画笔颜色 —— 与屏幕上的画法一致。
                color = if (stroke.tool == PaintTool.Eraser) plan.backgroundColor else stroke.color
                alpha = (stroke.alpha.coerceIn(0f, 1f) * 255f).toInt()
                style = Paint.Style.FILL
                applyBlendMode(stroke.blendMode)
            }
            for (segment in stroke.segments) {
                val path = AndroidPath()
                segment.forEachIndexed { index, vertex ->
                    if (index == 0) path.moveTo(vertex.x, vertex.y) else path.lineTo(vertex.x, vertex.y)
                }
                path.close()
                canvas.drawPath(path, paint)
            }
        }
        // 文字层：也必须出现在导出图里。
        for (text in plan.texts) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = text.color
                alpha = (text.alpha.coerceIn(0f, 1f) * 255f).toInt()
                textSize = text.fontSize
                typeface = fontResolver?.invoke(text.fontId)
            }
            canvas.drawText(text.content, text.x, text.y, paint)
        }
        canvas.restore()
        val out = ByteArrayOutputStream()
        if (bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) out.toByteArray() else null
    }.getOrNull()

    /**
     * 纸面花样：横线 / 方格 / 点阵。
     *
     * 位置在画布坐标里算 —— 线位因此与屏幕上的相位一致。
     */
    private fun drawPaper(canvas: AndroidCanvas, plan: PaintExportPlan) {
        val layout = PaintPaperPolicy.layout(
            type = plan.paperType,
            left = -plan.offsetX / plan.scale,
            top = -plan.offsetY / plan.scale,
            right = plan.width / plan.scale - plan.offsetX,
            bottom = plan.height / plan.scale - plan.offsetY,
        )
        if (layout.lines.isEmpty() && layout.dots.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PaintPaperPolicy.lineColor(plan.backgroundColor)
            style = Paint.Style.STROKE
            strokeWidth = PaintPaperPolicy.LINE_WIDTH
        }
        for (line in layout.lines) {
            canvas.drawLine(line.x1, line.y1, line.x2, line.y2, paint)
        }
        if (layout.dots.isNotEmpty()) {
            paint.style = Paint.Style.FILL
            for (dot in layout.dots) {
                canvas.drawCircle(dot.x, dot.y, PaintPaperPolicy.DOT_RADIUS, paint)
            }
        }
    }

    /**
     * 混合模式。`android.graphics.BlendMode` 是 API 29 才有的，
     * 老系统（minSdk 26）上退化成普通叠加 —— 导出图会略有差别，但不会崩。
     */
    private fun Paint.applyBlendMode(mode: PaintBlendMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        when (mode) {
            PaintBlendMode.Normal -> Unit
            PaintBlendMode.Multiply -> blendMode = android.graphics.BlendMode.MULTIPLY
            PaintBlendMode.Screen -> blendMode = android.graphics.BlendMode.SCREEN
        }
    }
}
