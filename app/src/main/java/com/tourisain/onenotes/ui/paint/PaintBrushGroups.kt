package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import kotlin.math.sin

/**
 * 一组笔：三支一套。
 *
 * 素材中心里的「笔盒」按组给，应用的是**一组**，不是一支。
 */
data class PaintBrushGroup(
    val id: String,
    /** 组名：9 语言词条 key（见 ui/i18n/Strings.kt）。 */
    val nameKey: String,
    val brushes: List<PaintBrush>,
)

/**
 * 笔盒里的笔组：四组，每组三支不同类型的笔。
 *
 * 纯数据 + 纯函数：不吃 android.*，能直接单测。
 */
object PaintBrushGroups {
    /**
     * 笔组。
     *
     * 笔的 id 用 `preset_` 前缀 —— 跟用户自己的笔 id 不会撞。
     */
    val groups: List<PaintBrushGroup> = listOf(
        PaintBrushGroup(
            id = "group_sketch",
            nameKey = "brushGroupSketch",
            brushes = listOf(
                // 铅笔：细、稳、压感弱 —— 画出来是一道有颗粒感的线。
                PaintBrush(
                    id = "preset_pencil",
                    nameKey = "brushPresetPencil",
                    color = 0xFF2B2B2B.toInt(),
                    width = 6f,
                    stability = 0.55f,
                    tipSharpness = 0.85f,
                    pressureSensitivity = 0.35f,
                    concentration = 0.9f,
                ),
                // 炭笔：粗一截、软，压下去就洇。
                PaintBrush(
                    id = "preset_charcoal",
                    nameKey = "brushPresetCharcoal",
                    color = 0xFF3A3A38.toInt(),
                    width = 12f,
                    stability = 0.4f,
                    tipSharpness = 0.6f,
                    pressureSensitivity = 0.25f,
                    concentration = 0.7f,
                ),
                // 蜡笔：钝头、蜡味，画出来是粗粗的实色块。
                PaintBrush(
                    id = "preset_crayon",
                    nameKey = "brushPresetCrayon",
                    color = 0xFFC0743C.toInt(),
                    width = 14f,
                    stability = 0.6f,
                    tipSharpness = 0.2f,
                    pressureSensitivity = 0.2f,
                    concentration = 0.85f,
                ),
            ),
        ),
        PaintBrushGroup(
            id = "group_pen",
            nameKey = "brushGroupPen",
            brushes = listOf(
                // 圆珠笔：极细、几乎不随压感变化、起收笔不收锋。
                PaintBrush(
                    id = "preset_ballpoint",
                    nameKey = "brushPresetBallpoint",
                    color = 0xFF1F2A44.toInt(),
                    width = 4f,
                    stability = 0.75f,
                    tipSharpness = 0.15f,
                    pressureSensitivity = 0.2f,
                    concentration = 1f,
                ),
                // 钢笔：细而尖，压感明显 —— 起笔重按会变粗。
                PaintBrush(
                    id = "preset_fountain",
                    nameKey = "brushPresetFountain",
                    color = 0xFF17233B.toInt(),
                    width = 5f,
                    stability = 0.7f,
                    tipSharpness = 1f,
                    pressureSensitivity = 0.75f,
                    concentration = 1f,
                ),
                // 针管笔：最细最稳，画线、拉直线用。
                PaintBrush(
                    id = "preset_fineliner",
                    nameKey = "brushPresetFineliner",
                    color = 0xFF1A1A1A.toInt(),
                    width = 3f,
                    stability = 0.85f,
                    tipSharpness = 0.1f,
                    pressureSensitivity = 0.15f,
                    concentration = 1f,
                ),
            ),
        ),
        PaintBrushGroup(
            id = "group_brush",
            nameKey = "brushGroupBrush",
            brushes = listOf(
                // 毛笔：粗、压感最强、收笔出锋 —— 写书法那种一按一提。
                PaintBrush(
                    id = "preset_inkbrush",
                    nameKey = "brushPresetInkBrush",
                    color = 0xFF111111.toInt(),
                    width = 18f,
                    stability = 0.2f,
                    tipSharpness = 0.95f,
                    pressureSensitivity = 0.95f,
                    concentration = 1f,
                ),
                // 水彩笔：软、宽、很淡 —— 一笔晕开一片。
                PaintBrush(
                    id = "preset_watercolor",
                    nameKey = "brushPresetWatercolor",
                    color = 0xFF3E6EA8.toInt(),
                    width = 16f,
                    stability = 0.35f,
                    tipSharpness = 0.5f,
                    pressureSensitivity = 0.3f,
                    concentration = 0.4f,
                ),
                // 书法笔：中等宽度，压感重、笔锋明显。
                PaintBrush(
                    id = "preset_calligraphy",
                    nameKey = "brushPresetCalligraphy",
                    color = 0xFF22303F.toInt(),
                    width = 15f,
                    stability = 0.5f,
                    tipSharpness = 0.4f,
                    pressureSensitivity = 0.6f,
                    concentration = 0.9f,
                ),
            ),
        ),
        PaintBrushGroup(
            id = "group_ink",
            nameKey = "brushGroupInk",
            brushes = listOf(
                // 勾线笔：最细最稳，画轮廓、拉线。
                PaintBrush(
                    id = "preset_liner",
                    nameKey = "brushPresetLiner",
                    color = 0xFF1A1A1A.toInt(),
                    width = 3f,
                    stability = 0.9f,
                    tipSharpness = 0.15f,
                    pressureSensitivity = 0.1f,
                    concentration = 1f,
                ),
                // 扁头笔：宽、平头 —— 一笔盖出一条粗边。
                PaintBrush(
                    id = "preset_flat",
                    nameKey = "brushPresetFlatBrush",
                    color = 0xFF2B2B2B.toInt(),
                    width = 14f,
                    stability = 0.8f,
                    tipSharpness = 0.05f,
                    pressureSensitivity = 0.15f,
                    concentration = 0.9f,
                ),
                // 斜锋笔：一半尖一半平，斜着落笔出粗细变化。
                PaintBrush(
                    id = "preset_slant",
                    nameKey = "brushPresetSlantBrush",
                    color = 0xFF22303F.toInt(),
                    width = 10f,
                    stability = 0.6f,
                    tipSharpness = 0.6f,
                    pressureSensitivity = 0.5f,
                    concentration = 0.95f,
                ),
            ),
        ),
        PaintBrushGroup(
            id = "group_watercolor",
            nameKey = "brushGroupWatercolor",
            brushes = listOf(
                // 湿画笔：软、宽、很淡 —— 一笔下去水会化开。
                PaintBrush(
                    id = "preset_wet",
                    nameKey = "brushPresetWetBrush",
                    color = 0xFF3E6EA8.toInt(),
                    width = 16f,
                    stability = 0.3f,
                    tipSharpness = 0.4f,
                    pressureSensitivity = 0.3f,
                    concentration = 0.45f,
                ),
                // 晕染笔：最软最淡，蹭一下就是把两片颜色揉在一起。
                PaintBrush(
                    id = "preset_blend",
                    nameKey = "brushPresetBlendBrush",
                    color = 0xFF5A7FA8.toInt(),
                    width = 20f,
                    stability = 0.25f,
                    tipSharpness = 0.3f,
                    pressureSensitivity = 0.2f,
                    concentration = 0.3f,
                ),
                // 淡水彩笔：细而淡，一层一层叠出深浅。
                PaintBrush(
                    id = "preset_wash",
                    nameKey = "brushPresetWashBrush",
                    color = 0xFF6E93C4.toInt(),
                    width = 8f,
                    stability = 0.45f,
                    tipSharpness = 0.5f,
                    pressureSensitivity = 0.35f,
                    concentration = 0.5f,
                ),
            ),
        ),
        PaintBrushGroup(
            id = "group_marker",
            nameKey = "brushGroupMarker",
            brushes = listOf(
                // 马克笔：粗、平头、半透明 —— 一笔盖住一大片。
                PaintBrush(
                    id = "preset_marker",
                    nameKey = "brushPresetMarker",
                    color = 0xFF2E6B4F.toInt(),
                    width = 20f,
                    stability = 0.85f,
                    tipSharpness = 0.05f,
                    pressureSensitivity = 0.15f,
                    concentration = 0.6f,
                ),
                // 荧光笔：更粗、更淡 —— 压在字下面当底色用。
                PaintBrush(
                    id = "preset_highlighter",
                    nameKey = "brushPresetHighlighter",
                    color = 0xFFFFD54A.toInt(),
                    width = 26f,
                    stability = 0.9f,
                    tipSharpness = 0.05f,
                    pressureSensitivity = 0.1f,
                    concentration = 0.35f,
                ),
                // 软粉笔：很软很宽，蹭一下就是一层色。
                PaintBrush(
                    id = "preset_pastel",
                    nameKey = "brushPresetPastel",
                    color = 0xFF9B8AC4.toInt(),
                    width = 22f,
                    stability = 0.3f,
                    tipSharpness = 0.35f,
                    pressureSensitivity = 0.2f,
                    concentration = 0.3f,
                ),
            ),
        ),
    )

    /** 笔组 id → 笔组；查不到返回 null。 */
    fun groupOf(id: String): PaintBrushGroup? = groups.firstOrNull { it.id == id }

    /** 笔盒预览的固定空间：100×60。 */
    const val PREVIEW_WIDTH = 100f

    /** 笔盒预览的固定空间：100×60。 */
    const val PREVIEW_HEIGHT = 60f

    /** 预览里的线宽缩放：画布上的像素宽直接搬过来会糊成一片。 */
    const val PREVIEW_WIDTH_SCALE = 0.4f

    /**
     * 笔盒预览用的轮廓：一小段手绘线。
     *
     * 跟画布同一套引擎算出来，所以预览里的粗细与笔锋就是真的。
     */
    fun previewOutline(brush: PaintBrush): List<List<BrushVertex>> {
        val points = (0..24).map { index ->
            val t = index / 24f
            PaintPoint(
                x = t * PREVIEW_WIDTH,
                y = PREVIEW_HEIGHT / 2f + sin(t * 6.2832f) * 12f,
                pressure = 1f,
                timeMs = index * 16L,
            )
        }
        val baked = PaintBrushPolicy.bakeShape(points, brush)
        return PaintBrushEngine.outline(baked, baseWidth = brush.width * PREVIEW_WIDTH_SCALE)
    }

    /** 这个 id 是不是笔组自带的笔（那十二支里的一支）。 */
    fun isGroupBrush(id: String): Boolean =
        groups.any { group -> group.brushes.any { it.id == id } }

    /**
     * 把一组笔并进用户的笔列表。
     *
     * - 组里已有的笔：**保留用户调过的值**（颜色 / 粗细 / 手感）——换组再换回来别丢手感。
     * - 组里没有的笔：按组里的定义加进去。
     * - **别的组的笔：全部清掉** —— 列表里只留这一组的三支 + 用户自己的笔。
     *   （不按「上一组」清：换了组就重开画布时，内存里已经不记得上一组是谁了。）
     */
    fun mergeGroupInto(
        userBrushes: List<PaintBrush>,
        group: PaintBrushGroup,
    ): List<PaintBrush> {
        val groupIds = group.brushes.map { it.id }.toSet()
        val existing = userBrushes.filter { it.id in groupIds }.associateBy { it.id }
        val kept = userBrushes.filter { it.id !in groupIds && !isGroupBrush(it.id) }
        return kept + group.brushes.map { existing[it.id] ?: it }
    }
}
