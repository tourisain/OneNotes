package com.tourisain.onenotes.ui.reference

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tourisain.onenotes.data.imaging.SketchFilter
import com.tom_roush.pdfbox.rendering.PDFRenderer
import java.io.ByteArrayOutputStream
import java.io.File

/** 导入进来的图片长什么样：原样进画布，还是先过一遍铅笔素描滤镜。 */
enum class ImportedImageMode {
    /** 原图。 */
    Original,

    /** 铅笔素描：滤镜出来的白纸深线位图。 */
    Sketch,
}

/**
 * 导入进来的一张图片。
 *
 * 字节已经是缩放压缩过的 JPEG —— 直接存进画作。
 */
class ImportedImage(
    /** 图片字节（JPEG）。 */
    val bytes: ByteArray,
    /** 在画布坐标系里的显示宽高。 */
    val width: Float,
    val height: Float,
)

/**
 * 把图片文件与 PDF 变成图片。
 *
 * 导入**不认字**，只把画面原样搬进画作：
 * 图片文件进「图片层」，PDF 逐页渲染后每页进「图片层」。
 */
object ImportedImages {
    /** 导入图片的最大宽度（跟画布一样宽）。 */
    const val MAX_WIDTH = 1080f

    /** 导入图片的最大高度。 */
    const val MAX_HEIGHT = 1600f

    /**
     * 一次最多导多少页。
     *
     * shortcut: 20 页。扫描件真题十几页，再多就撑爆内存了；
     * 真要整本导进来该改成「按需渲染」，不是把上限往上抬。
     */
    const val MAX_PAGES = 20

    /** JPEG 质量。 */
    private const val QUALITY = 90

    /** 渲染 PDF 页面时的缩放下限（太小会把字糊掉）。 */
    private const val MIN_PAGE_SCALE = 0.2f

    /** 渲染 PDF 页面时的缩放上限（太大一张页就上百兆）。 */
    private const val MAX_PAGE_SCALE = 2.5f

    /** 从 Uri 读一张图。读不出来返回 null。 */
    fun fromUri(context: Context, uri: Uri, mode: ImportedImageMode): ImportedImage? {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return null
        return fromBytes(bytes, mode)
    }

    /** 从字节读一张图。字节不是图片时返回 null。 */
    fun fromBytes(bytes: ByteArray, mode: ImportedImageMode): ImportedImage? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val oriented = rotateByExif(bytes, decoded)
        return encode(if (mode == ImportedImageMode.Sketch) sketch(oriented) else oriented)
    }

    /** 位图 → 铅笔素描位图（白纸深线）。 */
    private fun sketch(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        out.setPixels(SketchFilter.apply(pixels, width, height), 0, width, 0, 0, width, height)
        if (bitmap !== out) bitmap.recycle()
        return out
    }

    /** 把 PDF 逐页渲染成图片。渲染不出来返回空列表。 */
    fun fromPdf(context: Context, file: File): List<ImportedImage> = runCatching {
        PDFBoxResourceLoader.init(context)
        PDDocument.load(file).use { document ->
            val renderer = PDFRenderer(document)
            val count = minOf(document.getNumberOfPages(), MAX_PAGES)
            (0 until count).mapNotNull { index ->
                runCatching { renderer.renderImage(index, pageScale(document, index)) }
                    .getOrNull()
                    ?.let { encode(it) }
            }
        }
    }.getOrDefault(emptyList())

    /**
     * 页面渲染成多大。
     *
     * 按页面尺寸算缩放：不管原页是 A4 还是 A0，渲出来都差不多一张画布宽。
     */
    private fun pageScale(document: PDDocument, index: Int): Float {
        val box = document.getPage(index).mediaBox
        val width = (box.upperRightX - box.lowerLeftX).coerceAtLeast(1f)
        val height = (box.upperRightY - box.lowerLeftY).coerceAtLeast(1f)
        return minOf(MAX_WIDTH / width, MAX_HEIGHT / height).coerceIn(MIN_PAGE_SCALE, MAX_PAGE_SCALE)
    }

    /**
     * 位图 → 缩放 → 压成 JPEG。
     *
     * JPEG 没有透明通道，所以先铺一层白底再画 —— 透明 PNG 不然会变成黑块。
     */
    private fun encode(bitmap: Bitmap): ImportedImage? {
        val (width, height) = fitSize(bitmap.width, bitmap.height)
        val scaled = if (width == bitmap.width && height == bitmap.height) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, width, height, true)
        }
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(scaled, 0f, 0f, null)
        val out = ByteArrayOutputStream()
        val ok = output.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
        if (scaled !== output) scaled.recycle()
        output.recycle()
        if (!ok) return null
        return ImportedImage(out.toByteArray(), width.toFloat(), height.toFloat())
    }

    /**
     * 按上限算缩放后的尺寸（只缩不放）。
     *
     * 纯函数，能单测。
     */
    fun fitSize(width: Int, height: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 1 to 1
        val scale = minOf(1f, MAX_WIDTH / width, MAX_HEIGHT / height)
        return (width * scale).toInt().coerceAtLeast(1) to (height * scale).toInt().coerceAtLeast(1)
    }

    /**
     * 解码前的粗采样倍数。
     *
     * 原图直接解码会吃掉上百兆内存，先采样到差不多够用再缩。
     * 纯函数，能单测。
     */
    fun sampleSize(width: Int, height: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= MAX_WIDTH || height / (sample * 2) >= MAX_HEIGHT) {
            sample *= 2
        }
        return sample
    }

    /** 按 EXIF 方向摆正 —— 手机拍的照片不转过来是躺着的。 */
    @Suppress("DEPRECATION")
    private fun rotateByExif(bytes: ByteArray, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(bytes.inputStream()).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }
}
