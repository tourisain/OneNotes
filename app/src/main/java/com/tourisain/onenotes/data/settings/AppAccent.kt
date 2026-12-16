package com.tourisain.onenotes.data.settings

/**
 * App 强调色（主题色）。
 *
 * 存枚举名而不是 ARGB：accent → 角色的映射是纯函数、可单测；枚举名持久化稳定
 * （删项或调序都不影响老用户）；零新增第三方依赖。
 * 将来要做自由取色时加一个 [Custom] + 另存一个 ARGB 键即可，不必推翻现在的结构。
 */
enum class AppAccent {
    /** 跟随系统：Android 12+ 用壁纸动态取色，低于 12 回落 [Default]。 */
    System,

    /** OneNotes 自己的品牌青绿，与历史默认方案逐位一致。 */
    Default,

    Indigo,
    Sky,
    Violet,
    Rose,
    Crimson,
    Amber,
    Gold,
    Green,
    Lime,
    Graphite,
}

/** 解析持久化的 accent 名；未知名、空串或缺失一律回落 [AppAccent.Default]。 */
fun String?.toAppAccent(): AppAccent =
    runCatching { AppAccent.valueOf(this ?: AppAccent.Default.name) }
        .getOrDefault(AppAccent.Default)
