package com.tourisain.onenotes.ui.paint

import org.json.JSONArray
import org.json.JSONObject

/**
 * 一支笔。
 *
 * 笔是**一等对象**：颜色、粗细、手感参数全都属于这一支笔，
 * 不再是工具栏上所有笔共用一套颜色。画出来的笔画带着落笔时那支笔的参数。
 */
data class PaintBrush(
    val id: String,
    /** 显示名：9 语言词条 key（见 ui/i18n/Strings.kt）。 */
    val nameKey: String,
    /** 这支笔自己的颜色（RGB；alpha 由浓度决定）。 */
    val color: Int,
    /** 粗细（画布像素）。 */
    val width: Float,
    /** 稳定性 0~1：越高抖动抹得越平。 */
    val stability: Float,
    /** 笔头尖度 0~1：越高起收笔越尖。 */
    val tipSharpness: Float,
    /** 压力灵敏度 0~1：越高粗细越随压感变化。 */
    val pressureSensitivity: Float,
    /** 浓度 0~1：越高墨越浓（alpha 越大）。 */
    val concentration: Float,
)

/** 默认六支笔：颜色各不相同，手感也略有差别。 */
internal fun defaultPaintBrushes(): List<PaintBrush> = listOf(
    PaintBrush(
        id = "graphite",
        nameKey = "colorGraphite",
        color = 0xFF1D1B18.toInt(),
        width = 8f,
        stability = 0.35f,
        tipSharpness = 1f,
        pressureSensitivity = 0.45f,
        concentration = 1f,
    ),
    PaintBrush(
        id = "crimson",
        nameKey = "colorCrimson",
        color = 0xFFB4451F.toInt(),
        width = 8f,
        stability = 0.35f,
        tipSharpness = 0.85f,
        pressureSensitivity = 0.5f,
        concentration = 1f,
    ),
    PaintBrush(
        id = "indigo",
        nameKey = "colorIndigo",
        color = 0xFF2C4A6B.toInt(),
        width = 12f,
        stability = 0.5f,
        tipSharpness = 0.7f,
        pressureSensitivity = 0.4f,
        concentration = 0.9f,
    ),
    PaintBrush(
        id = "amber",
        nameKey = "colorAmber",
        color = 0xFF8A6A3D.toInt(),
        width = 5f,
        stability = 0.3f,
        tipSharpness = 0.9f,
        pressureSensitivity = 0.55f,
        concentration = 1f,
    ),
    PaintBrush(
        id = "forest",
        nameKey = "colorForest",
        color = 0xFF2E6B4F.toInt(),
        width = 10f,
        stability = 0.6f,
        tipSharpness = 0.6f,
        pressureSensitivity = 0.35f,
        concentration = 0.85f,
    ),
    PaintBrush(
        id = "sakura",
        nameKey = "colorSakura",
        color = 0xFFD98BA8.toInt(),
        width = 4f,
        stability = 0.45f,
        tipSharpness = 1f,
        pressureSensitivity = 0.3f,
        concentration = 0.8f,
    ),
)

/**
 * 笔列表的 JSON 编解码。
 *
 * 存进偏好的是明文（笔参数不是敏感数据）。
 * 解码对坏数据一律回退默认笔：偏好文件坏了也不能让用户开不了笔。
 */
object PaintBrushCodec {
    private const val VERSION = 1
    private const val DEFAULT_WIDTH = 8f
    private const val DEFAULT_STABILITY = 0.35f
    private const val DEFAULT_SHARPNESS = 1f
    private const val DEFAULT_SENSITIVITY = 0.45f
    private const val DEFAULT_CONCENTRATION = 1f
    private const val MAX_WIDTH = 64f

    /** 颜色字段缺失时的兜底：石墨色，别给用户一支透明的笔。 */
    private val DEFAULT_COLOR = 0xFF1D1B18.toInt()

    /** 笔列表 → JSON。 */
    fun encode(brushes: List<PaintBrush>): String {
        val array = JSONArray()
        brushes.forEach { brush ->
            array.put(
                JSONObject()
                    .put("id", brush.id)
                    .put("nameKey", brush.nameKey)
                    // 颜色按无符号 32 位存：JSON 里出现负数不好读。
                    .put("color", brush.color.toLong() and 0xFFFFFFFFL)
                    .put("width", brush.width.toDouble())
                    .put("stability", brush.stability.toDouble())
                    .put("tipSharpness", brush.tipSharpness.toDouble())
                    .put("pressureSensitivity", brush.pressureSensitivity.toDouble())
                    .put("concentration", brush.concentration.toDouble()),
            )
        }
        return JSONObject()
            .put("version", VERSION)
            .put("brushes", array)
            .toString()
    }

    /** JSON → 笔列表。空串、坏 JSON、字段缺失都回退默认笔，不崩。 */
    fun decode(json: String): List<PaintBrush> {
        if (json.isBlank()) return defaultPaintBrushes()
        return runCatching {
            val root = JSONObject(json)
            val array = root.optJSONArray("brushes")
                ?: return@runCatching defaultPaintBrushes()
            val brushes = ArrayList<PaintBrush>(array.length())
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id").trim()
                if (id.isEmpty()) continue
                brushes += PaintBrush(
                    id = id,
                    nameKey = item.optString("nameKey").trim().ifBlank { "colorGraphite" },
                    color = if (item.has("color")) item.optLong("color").toInt() else DEFAULT_COLOR,
                    width = item.optDouble("width", DEFAULT_WIDTH.toDouble())
                        .toFloat()
                        .coerceIn(1f, MAX_WIDTH),
                    stability = item.optDouble("stability", DEFAULT_STABILITY.toDouble())
                        .toFloat()
                        .coerceIn(0f, 1f),
                    tipSharpness = item.optDouble("tipSharpness", DEFAULT_SHARPNESS.toDouble())
                        .toFloat()
                        .coerceIn(0f, 1f),
                    pressureSensitivity = item.optDouble(
                        "pressureSensitivity",
                        DEFAULT_SENSITIVITY.toDouble(),
                    ).toFloat().coerceIn(0f, 1f),
                    concentration = item.optDouble("concentration", DEFAULT_CONCENTRATION.toDouble())
                        .toFloat()
                        .coerceIn(0f, 1f),
                )
            }
            if (brushes.isEmpty()) defaultPaintBrushes() else brushes
        }.getOrDefault(defaultPaintBrushes())
    }
}
