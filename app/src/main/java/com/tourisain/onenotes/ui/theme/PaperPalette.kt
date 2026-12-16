package com.tourisain.onenotes.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

internal object PaperPalette {
    /** 纸面本身。浅色是暖米白，深色是暖灰——都不是纯白/纯黑。 */
    fun paperSurface(darkTheme: Boolean): Color =
        if (darkTheme) Color(0xFF1F1B16) else Color(0xFFFFFDF7)

    /** 纸面外围的桌面底色，只比纸面略深；纸的边界靠描边/阴影区分，不靠这个底色。 */
    fun paperBackground(darkTheme: Boolean): Color =
        if (darkTheme) Color(0xFF141316) else Color(0xFFF6F1E7)

    /** 画在纸上的默认墨色。 */
    fun inkOnPaper(darkTheme: Boolean): Color =
        if (darkTheme) Color(0xFFE9E5DE) else Color(0xFF1D1B18)
}

internal object PaperPalettePolicy {
    /** 动态取色的版本边界。Theme.kt 里必须内联 SDK_INT 判断，lint 才认得出 NewApi。 */
    fun supportsDynamicColor(sdkInt: Int): Boolean = sdkInt >= Build.VERSION_CODES.S

    fun resolveScheme(
        dynamicScheme: ColorScheme?,
        fallback: ColorScheme,
    ): ColorScheme = if (dynamicScheme != null) dynamicScheme else fallback
}
