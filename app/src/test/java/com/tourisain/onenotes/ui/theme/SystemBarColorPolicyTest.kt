package com.tourisain.onenotes.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.tourisain.onenotes.data.settings.AppAccent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemBarColorPolicyTest {
    @Test
    fun darkStatusBarKeepsVisualDepthInsteadOfPureBlack() {
        val colors = OneNotesSystemBarPolicy.colorsFor(
            scheme = DarkColors,
            mode = OneNotesSystemBarMode.Default,
        )

        assertNotEquals(Color.Black, colors.statusBarColor)
        assertTrue(colors.statusBarColor.luminance() >= 0.008f)
        assertEquals(false, colors.useDarkStatusBarIcons)
    }

    @Test
    fun lightStatusBarUsesDarkIconsForReadability() {
        val colors = OneNotesSystemBarPolicy.colorsFor(
            scheme = LightColors,
            mode = OneNotesSystemBarMode.Default,
        )

        assertEquals(true, colors.useDarkStatusBarIcons)
    }

    @Test
    fun elevatedTopBarGetsDistinctDarkSurface() {
        val defaultColors = OneNotesSystemBarPolicy.colorsFor(
            scheme = DarkColors,
            mode = OneNotesSystemBarMode.Default,
        )
        val elevatedColors = OneNotesSystemBarPolicy.colorsFor(
            scheme = DarkColors,
            mode = OneNotesSystemBarMode.ElevatedTopBar,
        )

        assertNotEquals(defaultColors.statusBarColor, elevatedColors.statusBarColor)
        assertTrue(elevatedColors.statusBarColor.luminance() > defaultColors.statusBarColor.luminance())
    }

    /**
     * 状态栏改成透明之后，「状态栏亮度 ≥ 导航栏亮度」这条关系已经没有意义
     * （状态栏不再画自己的底色，画的是 App 自己的内容）。
     * 改成断言仍然成立的语义：导航栏底色取自 scheme.background，图标明暗策略不变。
     */
    @Test
    fun editorModeKeepsNavigationBarOnBackgroundTint() {
        val lightColors = OneNotesSystemBarPolicy.colorsFor(
            scheme = LightColors,
            mode = OneNotesSystemBarMode.Editor,
        )
        val darkColors = OneNotesSystemBarPolicy.colorsFor(
            scheme = DarkColors,
            mode = OneNotesSystemBarMode.Editor,
        )

        assertEquals(LightColors.background, lightColors.navigationBarColor)
        assertNotEquals(DarkColors.surface, darkColors.navigationBarColor)
        assertTrue(darkColors.navigationBarColor.luminance() >= DarkColors.background.luminance())
        assertEquals(false, darkColors.useDarkNavigationBarIcons)
    }

    @Test
    fun editorModeUsesTransparentStatusBar() {
        assertEquals(
            true,
            OneNotesSystemBarPolicy.colorsFor(LightColors, OneNotesSystemBarMode.Editor).statusBarTransparent,
        )
        assertEquals(
            true,
            OneNotesSystemBarPolicy.colorsFor(LightColors, OneNotesSystemBarMode.EditorFullscreen).statusBarTransparent,
        )
        assertEquals(
            true,
            OneNotesSystemBarPolicy.colorsFor(DarkColors, OneNotesSystemBarMode.Editor).statusBarTransparent,
        )
    }

    @Test
    fun defaultAndElevatedModesKeepOpaqueStatusBar() {
        // 书架等页面不受影响：它们没有自绘顶栏，不透明状态栏才好看。
        assertEquals(
            false,
            OneNotesSystemBarPolicy.colorsFor(LightColors, OneNotesSystemBarMode.Default).statusBarTransparent,
        )
        assertEquals(
            false,
            OneNotesSystemBarPolicy.colorsFor(LightColors, OneNotesSystemBarMode.ElevatedTopBar).statusBarTransparent,
        )
        assertEquals(
            false,
            OneNotesSystemBarPolicy.colorsFor(LightColors, OneNotesSystemBarMode.DialogOverlay).statusBarTransparent,
        )
    }

    @Test
    fun editorModeKeepsDarkIconsWhenBackgroundIsLight() {
        // 状态栏透明不代表图标可以变浅：浅色背景上仍要深色图标才读得清。
        val colors = OneNotesSystemBarPolicy.colorsFor(
            scheme = LightColors,
            mode = OneNotesSystemBarMode.Editor,
        )

        assertEquals(true, colors.useDarkStatusBarIcons)
        assertEquals(true, colors.statusBarTransparent)
    }

    @Test
    fun fullscreenModeDoesNotForcePureBlackOnReturn() {
        val colors = OneNotesSystemBarPolicy.colorsFor(
            scheme = DarkColors,
            mode = OneNotesSystemBarMode.EditorFullscreen,
        )

        assertNotEquals(Color.Black, colors.statusBarColor)
        assertEquals(false, colors.useDarkStatusBarIcons)
    }

    @Test
    fun systemBarsFollowTheEffectiveSchemeInsteadOfTheStaticPalette() {
        val lightScheme = lightColorScheme(background = Color(0xFFFFFDF7))
        val darkScheme = darkColorScheme(background = Color(0xFF2A1F33))

        val lightColors = OneNotesSystemBarPolicy.colorsFor(
            scheme = lightScheme,
            mode = OneNotesSystemBarMode.Default,
        )
        val darkColors = OneNotesSystemBarPolicy.colorsFor(
            scheme = darkScheme,
            mode = OneNotesSystemBarMode.Default,
        )

        assertEquals(lightScheme.background, lightColors.statusBarColor)
        assertEquals(lightScheme.background, lightColors.navigationBarColor)
        assertEquals(true, lightColors.useDarkStatusBarIcons)
        assertEquals(darkScheme.background, darkColors.statusBarColor)
        assertEquals(darkScheme.background, darkColors.navigationBarColor)
        assertEquals(false, darkColors.useDarkStatusBarIcons)
    }

    /**
     * 换主题色之后系统栏必须跟着**实际生效的**方案走，而不是某套静态调色板。
     * 主题色只改强调色，所以背景不变 —— 系统栏底色也就不该变。
     */
    @Test
    fun systemBarsFollowTheAccentScheme() {
        val accentScheme = OneNotesAccentPolicy.schemeFor(
            accent = AppAccent.Violet,
            darkTheme = false,
            dynamicScheme = null,
            fallback = LightColors,
        )

        val colors = OneNotesSystemBarPolicy.colorsFor(
            scheme = accentScheme,
            mode = OneNotesSystemBarMode.Default,
        )

        assertEquals(accentScheme.background, colors.statusBarColor)
        assertEquals(accentScheme.background, colors.navigationBarColor)
        // 主题色改了强调色，但中性角色不变 ⇒ 系统栏底色与 Default 一致。
        assertEquals(LightColors.background, colors.statusBarColor)
        // 强调色确实变了，否则这条用例就是恒真。
        assertNotEquals(LightColors.primary, accentScheme.primary)
    }
}
