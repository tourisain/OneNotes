package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.domain.model.PaintBlendMode
import com.tourisain.onenotes.domain.model.PaintDocument
import com.tourisain.onenotes.domain.model.PaintImage
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintPaperType
import com.tourisain.onenotes.domain.model.PaintPoint
import com.tourisain.onenotes.domain.model.PaintStroke
import com.tourisain.onenotes.domain.model.PaintStrokeKind
import com.tourisain.onenotes.domain.model.PaintText
import com.tourisain.onenotes.domain.model.PaintTool
import com.tourisain.onenotes.domain.model.PaintVideo
import org.json.JSONArray
import org.json.JSONObject

/**
 * 一列里存的东西：图层 + 纸张设置。
 *
 * 绘画内容全在 `paint_documents.strokesJson` 这一列 JSON 里（Room schema 不许动），
 * 纸张类型与背景色也塞在同一列里。
 */
data class PaintContent(
    val layers: List<PaintLayer> = emptyList(),
    val paperType: PaintPaperType = PaintPaperType.Blank,
    val backgroundColor: Int = PaintPaperType.FOLLOW_THEME_BACKGROUND,
)

/**
 * PaintDocument 与 JSON 的互转（纯函数，不碰 Android API，单测可直接跑）。
 *
 * 这里只管结构，不管保密：真正入库前整个 JSON 会被 ContentCrypto 加密。
 *
 * **格式有三代**：
 * - v1（1.0.349 / 1.0.350）：数组里每个元素是一笔（有 points）；
 * - v2（第 3 期起）：数组里每个元素是一层（有 strokes）；
 * - v3（第 12 期起）：对象，层在 layers 里，另带 paperType 与 backgroundColor。
 *
 * 靠元素形状嗅探版本，所以**不用改 Room schema** —— 老画作升级后直接读成「一层」。
 */
object PaintDocumentCodec {
    const val EMPTY_STROKES: String = "[]"

    /** 整幅画（含标题与时间）转 JSON。 */
    fun encode(document: PaintDocument): String =
        JSONObject()
            .put("id", document.id)
            .put("title", document.title)
            .put("createdAt", document.createdAt)
            .put("updatedAt", document.updatedAt)
            .put("paperType", document.paperType.name)
            .put("backgroundColor", document.backgroundColor)
            .put("layers", encodeLayers(document.layers))
            .toString()

    /**
     * 解析整幅画。
     *
     * JSON 读不出来、或者画没有 id，都返回 null —— 调用方要能区分
     * 「读不出来」和「空画布」，不能把坏数据当成空画布盖回去。
     */
    fun decode(json: String): PaintDocument? = runCatching {
        val source = JSONObject(json)
        val id = source.optString("id")
        if (id.isBlank()) return@runCatching null
        PaintDocument(
            id = id,
            title = source.optString("title"),
            createdAt = source.optLong("createdAt"),
            updatedAt = source.optLong("updatedAt"),
            layers = decodeLayers(source.optString("layers", EMPTY_STROKES)),
            paperType = source.optString("paperType").toPaintPaperType(),
            backgroundColor = source.optInt(
                "backgroundColor",
                PaintPaperType.FOLLOW_THEME_BACKGROUND,
            ),
        )
    }.getOrNull()

    /**
     * 列内容（图层 + 纸张设置）转 JSON —— 数据库那一列存的就是这个（入库前会整体加密）。
     */
    fun encodeContent(
        layers: List<PaintLayer>,
        paperType: PaintPaperType,
        backgroundColor: Int,
    ): String =
        JSONObject()
            .put("paperType", paperType.name)
            .put("backgroundColor", backgroundColor)
            .put("layers", encodeLayers(layers))
            .toString()

    /**
     * 读列内容。
     *
     * 老数据（v1/v2）是裸数组，读出来给默认纸张 —— 老画作照旧打开。
     */
    fun decodeContent(json: String): PaintContent {
        val text = json.trim()
        if (!text.startsWith("{")) return PaintContent(layers = decodeLayers(text))
        return runCatching {
            val source = JSONObject(text)
            PaintContent(
                layers = decodeLayers(source.opt("layers")?.toString() ?: EMPTY_STROKES),
                paperType = source.optString("paperType").toPaintPaperType(),
                backgroundColor = source.optInt(
                    "backgroundColor",
                    PaintPaperType.FOLLOW_THEME_BACKGROUND,
                ),
            )
        }.getOrDefault(PaintContent())
    }

    /** 数据库那一列存的就是这个（入库前会整体加密）。 */
    fun encodeLayers(layers: List<PaintLayer>): String {
        val array = JSONArray()
        for (layer in layers) {
            array.put(
                JSONObject()
                    .put("id", layer.id)
                    .put("visible", layer.isVisible)
                    .put("opacity", layer.opacity.toDouble())
                    .put("blendMode", layer.blendMode.name)
                    .put("kind", layer.kind.name)
                    .put("strokes", encodeStrokes(layer.strokes))
                    .put("text", encodeText(layer.text))
                    .put("image", encodeImage(layer.image) ?: JSONObject.NULL)
                    .put("video", encodeVideo(layer.video) ?: JSONObject.NULL),
            )
        }
        return array.toString()
    }

    /**
     * 图片层的内容。图片本身是文件，这里只记它在哪。
     *
     * 早期版本把图片字节 base64 塞进这一列 —— 一份十几页的 PDF 能把这一行撑到 9 MB，
     * 超过 Android 游标窗口的 2 MB 上限，整幅画会读不出来（而且画布会拿空白盖掉原件）。
     */
    private fun encodeImage(image: PaintImage?): JSONObject? {
        if (image == null) return null
        return JSONObject()
            .put("file", image.fileName)
            .put("x", image.x.toDouble())
            .put("y", image.y.toDouble())
            .put("width", image.width.toDouble())
            .put("height", image.height.toDouble())
    }

    /** 读图片层内容；缺字段或尺寸不对时按没有图片处理。 */
    private fun decodeImage(source: JSONObject?): PaintImage? {
        if (source == null) return null
        val fileName = source.optString("file")
        if (fileName.isBlank()) return null
        val width = source.optDouble("width", 0.0).toFloat()
        val height = source.optDouble("height", 0.0).toFloat()
        if (width <= 0f || height <= 0f) return null
        return PaintImage(
            fileName = fileName,
            x = source.optDouble("x", 0.0).toFloat(),
            y = source.optDouble("y", 0.0).toFloat(),
            width = width,
            height = height,
        )
    }

    /** 视频层的内容。视频本身是文件，这里只记它在哪、摆在多大。 */
    private fun encodeVideo(video: PaintVideo?): JSONObject? {
        if (video == null) return null
        return JSONObject()
            .put("file", video.fileName)
            .put("x", video.x.toDouble())
            .put("y", video.y.toDouble())
            .put("width", video.width.toDouble())
            .put("height", video.height.toDouble())
            .put("floating", video.floating)
            .put("locked", video.locked)
    }

    /** 读视频层内容；缺字段或尺寸不对时按没有视频处理。 */
    private fun decodeVideo(source: JSONObject?): PaintVideo? {
        if (source == null) return null
        val fileName = source.optString("file")
        if (fileName.isBlank()) return null
        val width = source.optDouble("width", 0.0).toFloat()
        val height = source.optDouble("height", 0.0).toFloat()
        if (width <= 0f || height <= 0f) return null
        return PaintVideo(
            fileName = fileName,
            x = source.optDouble("x", 0.0).toFloat(),
            y = source.optDouble("y", 0.0).toFloat(),
            width = width,
            height = height,
            floating = source.optBoolean("floating", false),
            locked = source.optBoolean("locked", false),
        )
    }

    /** 文字层的内容。老数据没有这一段，按空文字处理。 */
    private fun encodeText(text: PaintText): JSONObject =
        JSONObject()
            .put("content", text.content)
            .put("x", text.x.toDouble())
            .put("y", text.y.toDouble())
            .put("fontSize", text.fontSize.toDouble())
            .put("color", text.color)
            .put("fontId", text.fontId)

    /** 读文字层内容；缺字段一律给安全默认值。 */
    private fun decodeText(source: JSONObject?): PaintText {
        if (source == null) return PaintText()
        val fontSize = source.optDouble("fontSize", DEFAULT_TEXT_FONT_SIZE.toDouble()).toFloat()
        return PaintText(
            content = source.optString("content"),
            x = source.optDouble("x", 0.0).toFloat(),
            y = source.optDouble("y", 0.0).toFloat(),
            fontSize = if (fontSize.isFinite()) fontSize.coerceAtLeast(1f) else DEFAULT_TEXT_FONT_SIZE,
            color = source.optInt("color", DEFAULT_COLOR),
            fontId = source.optString("fontId"),
        )
    }

    /**
     * 读图层。v1（笔画数组）会被当成「只有一层」读进来，老画作不丢。
     * 非法 JSON 一律降级成空列表，不抛异常。
     */
    fun decodeLayers(json: String): List<PaintLayer> = runCatching {
        val array = JSONArray(json.ifBlank { EMPTY_STROKES })
        if (array.length() == 0) return@runCatching emptyList()
        if (array.optJSONObject(0)?.has("strokes") == true) {
            buildList {
                for (index in 0 until array.length()) {
                    decodeLayer(array.optJSONObject(index))?.let(::add)
                }
            }
        } else {
            // v1：整幅画只有一层
            val strokes = decodeStrokes(json)
            if (strokes.isEmpty()) emptyList() else listOf(PaintLayer(id = LEGACY_LAYER_ID, strokes = strokes))
        }
    }.getOrDefault(emptyList())

    private fun decodeLayer(source: JSONObject?): PaintLayer? {
        if (source == null) return null
        return PaintLayer(
            id = source.optString("id").ifBlank { LEGACY_LAYER_ID },
            isVisible = source.optBoolean("visible", true),
            opacity = source.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f),
            blendMode = runCatching { PaintBlendMode.valueOf(source.optString("blendMode")) }
                .getOrDefault(PaintBlendMode.Normal),
            strokes = decodeStrokes(source.optString("strokes", EMPTY_STROKES)),
            // 老画作没有 kind 字段 —— 一律当笔画层。
            kind = runCatching { PaintLayerKind.valueOf(source.optString("kind")) }
                .getOrDefault(PaintLayerKind.Stroke),
            text = decodeText(source.optJSONObject("text")),
            image = decodeImage(source.optJSONObject("image")),
            video = decodeVideo(source.optJSONObject("video")),
        )
    }

    /** 笔画数组（v1 的元素格式，v2 里嵌在层里）。 */
    fun encodeStrokes(strokes: List<PaintStroke>): String {
        val array = JSONArray()
        for (stroke in strokes) {
            val points = JSONArray()
            for (point in stroke.points) {
                // NaN / Infinity 在 org.json 里是非法值，写进去会抛异常；这类点本来就画不出来。
                if (!point.x.isFinite() || !point.y.isFinite()) continue
                points.put(
                    JSONObject()
                        .put("x", point.x.toDouble())
                        .put("y", point.y.toDouble())
                        .put("pressure", point.pressure.toDouble())
                        .put("time", point.timeMs),
                )
            }
            array.put(
                JSONObject()
                    .put("color", stroke.color)
                    .put("width", stroke.width.toDouble())
                    .put("tool", stroke.tool.name)
                    .put("kind", stroke.kind.name)
                    .put("points", points),
            )
        }
        return array.toString()
    }

    /** 非法 JSON 或坏笔画一律降级成空列表，不抛异常。 */
    fun decodeStrokes(json: String): List<PaintStroke> = runCatching {
        val array = JSONArray(json.ifBlank { EMPTY_STROKES })
        buildList {
            for (index in 0 until array.length()) {
                decodeStroke(array.optJSONObject(index))?.let(::add)
            }
        }
    }.getOrDefault(emptyList())

    private fun decodeStroke(source: JSONObject?): PaintStroke? {
        if (source == null) return null
        val points = source.optJSONArray("points") ?: return null
        val decoded = buildList {
            for (index in 0 until points.length()) {
                decodePoint(points.optJSONObject(index))?.let(::add)
            }
        }
        if (decoded.isEmpty()) return null
        return PaintStroke(
            points = decoded,
            color = source.optInt("color", DEFAULT_COLOR),
            width = source.optDouble("width", DEFAULT_WIDTH.toDouble()).toFloat().coerceAtLeast(0f),
            tool = source.optString("tool", PaintTool.Pen.name).toPaintTool(),
            kind = source.optString("kind", PaintStrokeKind.Freehand.name).toPaintStrokeKind(),
        )
    }

    private fun decodePoint(source: JSONObject?): PaintPoint? {
        if (source == null) return null
        val x = source.optDouble("x", Double.NaN).toFloat()
        val y = source.optDouble("y", Double.NaN).toFloat()
        if (!x.isFinite() || !y.isFinite()) return null
        return PaintPoint(
            x = x,
            y = y,
            pressure = source.optDouble("pressure", 1.0).toFloat().takeIf { it.isFinite() } ?: 1f,
            timeMs = source.optLong("time", 0L),
        )
    }

    private fun String.toPaintTool(): PaintTool =
        runCatching { PaintTool.valueOf(this) }.getOrDefault(PaintTool.Pen)

    /** 老笔画没有 kind 字段，一律当自由手绘。 */
    private fun String.toPaintStrokeKind(): PaintStrokeKind =
        runCatching { PaintStrokeKind.valueOf(this) }.getOrDefault(PaintStrokeKind.Freehand)

    /** 老画作没有 paperType 字段（或认不出来），一律当素纸。 */
    private fun String.toPaintPaperType(): PaintPaperType =
        runCatching { PaintPaperType.valueOf(this) }.getOrDefault(PaintPaperType.Blank)

    /** v1 老画作读进来时用的图层 id（老格式里没有图层 id）。 */
    const val LEGACY_LAYER_ID: String = "legacy-layer"

    private val DEFAULT_COLOR: Int = 0xFF1D1B18.toInt()
    private const val DEFAULT_WIDTH: Float = 6f

    /** 文字层没写字号时的兜底。 */
    private const val DEFAULT_TEXT_FONT_SIZE: Float = 32f
}
