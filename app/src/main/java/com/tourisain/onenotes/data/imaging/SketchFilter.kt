package com.tourisain.onenotes.data.imaging

/**
 * 铅笔素描滤镜。
 *
 * 灰度 → 反相 → 模糊 → color dodge：平的地方被推成白纸，边缘留下深线 ——
 * 就是「拿铅笔描一遍」的效果，铺在画布上当底稿描摹。
 *
 * 判定层全是纯函数（吃像素数组吐像素数组），能直接写纯 JVM 单测。
 */
object SketchFilter {
    /** 模糊遍数：两遍才够柔，线条才不会像描边。 */
    private const val BLUR_PASSES = 2

    /** ARGB 数组**原地**转灰度（0~255），返回的还是同一个数组，省一份内存。 */
    fun toGrayscale(pixels: IntArray): IntArray {
        for (i in pixels.indices) {
            val pixel = pixels[i]
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            pixels[i] = (r * 299 + g * 587 + b * 114) / 1000
        }
        return pixels
    }

    /** 3×3 均值模糊，压掉拍照噪点。边界像素按夹取处理。 */
    fun boxBlur3x3(gray: IntArray, width: Int, height: Int): IntArray {
        if (width <= 0 || height <= 0) return IntArray(0)
        val out = IntArray(gray.size)
        for (y in 0 until height) {
            for (x in 0 until width) {
                var sum = 0
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val ny = (y + dy).coerceIn(0, height - 1)
                        val nx = (x + dx).coerceIn(0, width - 1)
                        sum += gray[ny * width + nx]
                    }
                }
                out[y * width + x] = sum / 9
            }
        }
        return out
    }

    /**
     * 灰度 → 素描的灰度。
     *
     * color dodge：out = gray / (1 - blur(反相))。
     * 平地上反相与模糊一致，除数又回到 gray，结果是白纸；
     * 边缘处模糊跟反相对不上，结果偏暗 —— 线就出来了。
     */
    fun sketch(gray: IntArray, width: Int, height: Int): IntArray {
        if (gray.isEmpty() || width <= 0 || height <= 0) return IntArray(0)
        val inverted = IntArray(gray.size) { 255 - gray[it].coerceIn(0, 255) }
        var blurred = inverted
        repeat(BLUR_PASSES) { blurred = boxBlur3x3(blurred, width, height) }
        val out = IntArray(gray.size)
        for (i in gray.indices) {
            val base = gray[i].coerceIn(0, 255)
            val divisor = (255 - blurred[i]).coerceAtLeast(1)
            out[i] = (base * 255 / divisor).coerceIn(0, 255)
        }
        return out
    }

    /**
     * 一条龙：ARGB 像素 → 素描的 ARGB 像素（白纸深线）。
     *
     * 不改调用方给的数组 —— 里面已经有一份原图了。
     */
    fun apply(pixels: IntArray, width: Int, height: Int): IntArray {
        if (pixels.isEmpty() || width <= 0 || height <= 0) return pixels
        val gray = sketch(toGrayscale(pixels.copyOf()), width, height)
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            val value = gray[i]
            out[i] = (0xFF shl 24) or (value shl 16) or (value shl 8) or value
        }
        return out
    }
}
