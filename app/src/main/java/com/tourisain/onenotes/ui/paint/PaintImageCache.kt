package com.tourisain.onenotes.ui.paint

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.tourisain.onenotes.domain.model.PaintLayer
import java.io.File

/**
 * 图片层的解码缓存。
 *
 * 位图解码不便宜 —— 解一张 1080×1528 的页图要几十毫秒，
 * 在主线程上解就是**直接把画布卡死**（实测 26 页的 PDF 一帧要 550ms）。
 *
 * 所以这里只做两件事：
 * - [prefetch]：后台线程解码，解好了放进缓存；
 * - [peek]：只查缓存，**不解码**（画布每帧都调它，绝不能在这里同步解）。
 *
 * 图片本身是文件（不进数据库列）：一列塞不下大 blob，
 * 详见 [com.tourisain.onenotes.domain.model.PaintImageStore]。
 */
class PaintImageCache(
    /** 图片目录（app 私有目录下的 [com.tourisain.onenotes.domain.model.PaintImageStore.DIR]）。 */
    private val imagesDir: File,
    /** 缓存里的位图总共占多少字节（按解码后的实际像素算）。 */
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
) {
    /** 图层 id → 已经解好的图。 */
    private val images = LinkedHashMap<String, ImageBitmap>(0, 0.75f, true)

    /** 图层 id → 这张图是从哪个文件解出来的（同一个文件才认缓存）。 */
    private val sources = HashMap<String, String>()

    /** 图层 id → 这张图**实际**解出来多大（长边）。 */
    private val sizes = HashMap<String, Int>()

    /** 图层 id → 这张图已经是原图分辨率（再解也不会更清楚）。 */
    private val natives = HashSet<String>()

    /** 图层 id → 这张图占多少字节。 */
    private val byteSizes = HashMap<String, Long>()

    /**
     * 只查缓存 —— **不解码**。
     *
     * 画布每帧都要问一遍可见的层有没有图；在这里同步解码会把帧时间拖到几百毫秒。
     *
     * @param minDecodeSize 至少要这么大的图才够用（放大后缓存里的旧图就太小了）。
     */
    fun peek(layer: PaintLayer, minDecodeSize: Int = 0): ImageBitmap? {
        val source = layer.image ?: return null
        synchronized(images) {
            if (!isSatisfied(layer.id, source.fileName, minDecodeSize)) return null
            return images[layer.id]
        }
    }

    /**
     * 后台解码一张图，解好了放进缓存。
     *
     * @param maxDecodeSize 最多按多大的尺寸解码 —— 屏幕上一张页图也就几百像素宽，
     *   解 1080×1528 的全尺寸纯属浪费（解码时间与内存都是白花的）。
     *   传 0 表示不限制（导出那种要原图的地方用）。
     *
     * @param onReady 解好了回调（在解码线程上）。
     */
    fun prefetch(
        layer: PaintLayer,
        maxDecodeSize: Int = 0,
        onReady: () -> Unit = {},
    ) {
        val source = layer.image ?: return
        synchronized(images) {
            // 缓存里已有够大的图就不重解；放大了（要更大的图）才重来。
            if (isSatisfied(layer.id, source.fileName, maxDecodeSize)) return
        }
        val file = File(imagesDir, source.fileName)
        if (!file.exists()) return
        val decoded = decode(file, maxDecodeSize) ?: return
        synchronized(images) {
            images[layer.id] = decoded.bitmap.asImageBitmap()
            sources[layer.id] = source.fileName
            // 记**实际解出来多大**，不是「要多大」—— 否则会把一张 1080×1528 的图
            // 记成「600 大」，放大后白白重解一遍（第 31 期修的）。
            sizes[layer.id] = maxOf(decoded.bitmap.width, decoded.bitmap.height)
            if (decoded.isNative) natives.add(layer.id) else natives.remove(layer.id)
            byteSizes[layer.id] = decoded.bitmap.width.toLong() * decoded.bitmap.height * BYTES_PER_PIXEL
            // 超预算就淘汰最久没用的 —— 按**字节**算，不按张数：
            // 一张全分辨率页图 6.6MB，按张数算的话 6 张就是 40MB。
            evictToFit(
                entries = images.keys.map { it to (byteSizes[it] ?: 0L) },
                maxBytes = maxBytes,
            ).forEach { id ->
                images.remove(id)
                sources.remove(id)
                sizes.remove(id)
                natives.remove(id)
                byteSizes.remove(id)
            }
        }
        onReady()
    }

    /**
     * 缓存里这张图够不够用。
     *
     * 够大（实际解码尺寸 ≥ 要的尺寸）就够了；
     * 已经解到**原图分辨率**的，再解也不会更清楚 —— 放大到超过原图时**不再重解**。
     */
    private fun isSatisfied(layerId: String, fileName: String, wantSize: Int): Boolean {
        if (sources[layerId] != fileName) return false
        return isBigEnough(sizes[layerId] ?: -1, natives.contains(layerId), wantSize)
    }

    /**
     * 解码一张图，按需要缩到 [maxDecodeSize] 以内。
     *
     * 降采样用 `inSampleSize`（2 的幂，交给系统解码器缩）—— 比解完再缩快得多，
     * 内存也只是缩小后的那份。
     */
    private fun decode(file: File, maxDecodeSize: Int): Decoded? {
        if (maxDecodeSize <= 0) {
            val full = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            return Decoded(full, isNative = true)
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxDecodeSize && bounds.outHeight / (sample * 2) >= maxDecodeSize) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
        return Decoded(bitmap, isNative = sample == 1)
    }

    /** 解出来的图 + 它是不是已经是原图分辨率。 */
    private data class Decoded(val bitmap: Bitmap, val isNative: Boolean)

    companion object {
        /**
         * 缓存里的位图总共占多少字节。
         *
         * 视口里通常只有一两页，但滚一下就会换页 —— 给 32MB（≈5 张全分辨率页图），
         * 翻几页也不用重解，又不会把内存吃穿。
         */
        const val DEFAULT_MAX_BYTES = 32L * 1024 * 1024

        /** ARGB_8888：每个像素 4 字节。 */
        private const val BYTES_PER_PIXEL = 4L

        /**
         * 超出预算时淘汰谁（返回要淘汰的图层 id，从最久没用的开始）。
         *
         * 按**字节**算，不按张数 —— 一张全分辨率页图 6.6MB，六张就是 40MB。
         * 至少留一张：不然刚解出来的图立刻又被淘汰，来回白解。
         *
         * 纯函数，单测直接验。
         *
         * @param entries 从最久没用到最近用，依次是「图层 id → 占多少字节」。
         */
        fun evictToFit(entries: List<Pair<String, Long>>, maxBytes: Long): List<String> {
            var total = entries.sumOf { it.second }
            val evicted = mutableListOf<String>()
            for ((id, bytes) in entries) {
                if (total <= maxBytes) break
                if (entries.size - evicted.size <= 1) break
                evicted.add(id)
                total -= bytes
            }
            return evicted
        }

        /**
         * 缓存里的图够不够用（纯函数，单测直接验）。
         *
         * @param decodedSize 这张图**实际**解出来多大（长边）。
         * @param isNative 这张图是不是已经是原图分辨率。
         * @param wantSize 现在要多大才够用。
         *
         * 放大到超过原图分辨率时，再解一遍也不会更清楚 —— 那种情况**不许重解**
         * （第 31 期修的：以前记的是「要多大」而不是「解出来多大」，放大后白白重解）。
         */
        fun isBigEnough(decodedSize: Int, isNative: Boolean, wantSize: Int): Boolean =
            isNative || decodedSize >= wantSize
    }
}
