package com.tourisain.onenotes.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.tourisain.onenotes.data.settings.AppAccent

/** 一个强调色的三元组：primary / secondary / tertiary。 */
internal data class AccentTriplet(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
)

/**
 * 主题色 → ColorScheme 的唯一决策点（纯函数，无 Android 依赖，可直接单测）。
 *
 * 核心规则：**主题色只决定强调色三元组，中性纸面角色恒等于 [LightColors] / [DarkColors]**。
 * OneNotes 的招牌是「暖白纸面 + 一个强调色」，让主题色去染 surface / background
 * 纸面质感就毁了，所以这里刻意不改那批角色。
 *
 * 降级链：
 * - [AppAccent.System] + 有动态色方案（SDK ≥ 31）→ 用壁纸动态取色（保留历史行为）
 * - [AppAccent.System] + 无动态色方案（SDK < 31）→ 回落 [AppAccent.Default]
 * - [AppAccent.Default] → 今天的 [LightColors] / [DarkColors]（逐位一致 ⇒ 老用户零观感变化）
 * - 其余 10 个 accent → 派生方案
 */
internal object OneNotesAccentPolicy {
    /** 深色变体统一按「向白混 55%」派生。 */
    private const val DARK_TOWARD_WHITE = 0.55f

    /** container = 品牌色向 surface 混 80%。 */
    private const val CONTAINER_T = 0.80f

    /** onContainer = 品牌色向 onSurface 混 40%。 */
    private const val ON_CONTAINER_T = 0.40f

    /** inversePrimary = primary 向 surface 混 60%。 */
    private const val INVERSE_PRIMARY_T = 0.60f

    private val DEFAULT_LIGHT = AccentTriplet(
        primary = Color(0xFF235F58),
        secondary = Color(0xFF776032),
        tertiary = Color(0xFF8A4F45),
    )

    private val DEFAULT_DARK = AccentTriplet(
        primary = Color(0xFF93D8CE),
        secondary = Color(0xFFD8C78B),
        tertiary = Color(0xFFFFB4A8),
    )

    /**
     * 10 个命名色的品牌三元组（浅色版）。
     * primary 直接取自现有墨色色板（视觉同源），secondary / tertiary 是同色系手挑的配角。
     */
    private val NAMED_LIGHT_BRANDS: Map<AppAccent, AccentTriplet> = mapOf(
        AppAccent.Indigo to AccentTriplet(Color(0xFF3F51B5), Color(0xFF4B558B), Color(0xFF6D45A1)),
        AppAccent.Sky to AccentTriplet(Color(0xFF2563EB), Color(0xFF495C83), Color(0xFF5E44A7)),
        AppAccent.Violet to AccentTriplet(Color(0xFF7B3FC8), Color(0xFF5D467C), Color(0xFFB143B0)),
        AppAccent.Rose to AccentTriplet(Color(0xFFE11D48), Color(0xFF8D3F50), Color(0xFFA15D36)),
        AppAccent.Crimson to AccentTriplet(Color(0xFFD33F49), Color(0xFF8D3F44), Color(0xFFA16D36)),
        AppAccent.Amber to AccentTriplet(Color(0xFFB45309), Color(0xFF7E5230), Color(0xFF989947)),
        AppAccent.Gold to AccentTriplet(Color(0xFFCA8A04), Color(0xFF816831), Color(0xFF829B3B)),
        AppAccent.Green to AccentTriplet(Color(0xFF1B7F4C), Color(0xFF4C6732), Color(0xFF3A8842)),
        AppAccent.Lime to AccentTriplet(Color(0xFF16A34A), Color(0xFF456732), Color(0xFF3A884B)),
        AppAccent.Graphite to AccentTriplet(Color(0xFF4B5563), Color(0xFF705F48), Color(0xFF7A8547)),
    )

    private val LIGHT_BRANDS: Map<AppAccent, AccentTriplet> =
        NAMED_LIGHT_BRANDS + mapOf(
            AppAccent.System to DEFAULT_LIGHT,
            AppAccent.Default to DEFAULT_LIGHT,
        )

    private val DARK_BRANDS: Map<AppAccent, AccentTriplet> =
        NAMED_LIGHT_BRANDS.mapValues { (_, brand) ->
            AccentTriplet(
                primary = brand.primary.towardWhite(),
                secondary = brand.secondary.towardWhite(),
                tertiary = brand.tertiary.towardWhite(),
            )
        } + mapOf(
            AppAccent.System to DEFAULT_DARK,
            AppAccent.Default to DEFAULT_DARK,
        )

    /** accent + 明暗 → 强调色三元组；[AppAccent.Default] 与现有 Light/Dark 方案逐位一致。 */
    fun brandFor(accent: AppAccent, darkTheme: Boolean): AccentTriplet =
        (if (darkTheme) DARK_BRANDS else LIGHT_BRANDS).getValue(accent)

    /**
     * accent + 明暗 + 动态色方案 → 最终 ColorScheme。
     *
     * 只有 [AppAccent.System] 会用动态色方案，所以「用户选了颜色」就不会再被
     * Android 12+ 的壁纸取色覆盖。
     */
    fun schemeFor(
        accent: AppAccent,
        darkTheme: Boolean,
        dynamicScheme: ColorScheme?,
        fallback: ColorScheme,
    ): ColorScheme = when (accent) {
        AppAccent.System -> PaperPalettePolicy.resolveScheme(dynamicScheme, fallback)
        AppAccent.Default -> fallback
        else -> {
            val brand = brandFor(accent, darkTheme)
            fallback.copy(
                primary = brand.primary,
                onPrimary = onColorFor(brand.primary),
                primaryContainer = containerFor(brand.primary, fallback.surface),
                onPrimaryContainer = onContainerFor(brand.primary, fallback.onSurface),
                inversePrimary = mix(brand.primary, fallback.surface, INVERSE_PRIMARY_T),
                secondary = brand.secondary,
                onSecondary = onColorFor(brand.secondary),
                secondaryContainer = containerFor(brand.secondary, fallback.surface),
                onSecondaryContainer = onContainerFor(brand.secondary, fallback.onSurface),
                tertiary = brand.tertiary,
                onTertiary = onColorFor(brand.tertiary),
                tertiaryContainer = containerFor(brand.tertiary, fallback.surface),
                onTertiaryContainer = onContainerFor(brand.tertiary, fallback.onSurface),
                surfaceTint = brand.primary,
            )
        }
    }

    /** 背景色上的前景色：在近黑与白之间取对比度更高的那个，保证 on* 一定读得清。 */
    fun onColorFor(background: Color): Color =
        if (contrastRatio(Color.Black, background) >= contrastRatio(Color.White, background)) {
            Color.Black
        } else {
            Color.White
        }

    /** container 色 = 品牌色向 surface 混 80%。 */
    fun containerFor(base: Color, surface: Color): Color = mix(base, surface, CONTAINER_T)

    /** onContainer 色 = 品牌色向 onSurface 混 40%。 */
    fun onContainerFor(base: Color, onSurface: Color): Color = mix(base, onSurface, ON_CONTAINER_T)

    /** 线性混色：t=0 取 a，t=1 取 b。纯 Kotlin，无依赖。 */
    fun mix(a: Color, b: Color, t: Float): Color {
        val f = t.coerceIn(0f, 1f)
        return Color(
            red = a.red + (b.red - a.red) * f,
            green = a.green + (b.green - a.green) * f,
            blue = a.blue + (b.blue - a.blue) * f,
            alpha = a.alpha + (b.alpha - a.alpha) * f,
        )
    }

    /** WCAG 相对亮度对比度，用于自检 on* 与 * 的可读性。 */
    fun contrastRatio(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        val lighter = maxOf(la, lb)
        val darker = minOf(la, lb)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun Color.towardWhite(): Color = mix(this, Color.White, DARK_TOWARD_WHITE)
}
