package com.tourisain.onenotes.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.tourisain.onenotes.data.settings.AppAccent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class OneNotesAccentPolicyTest {
    private val namedAccents = listOf(
        AppAccent.Indigo,
        AppAccent.Sky,
        AppAccent.Violet,
        AppAccent.Rose,
        AppAccent.Crimson,
        AppAccent.Amber,
        AppAccent.Gold,
        AppAccent.Green,
        AppAccent.Lime,
        AppAccent.Graphite,
    )

    private val allAccents = AppAccent.entries

    @Test
    fun defaultAccentMatchesCurrentLightScheme() {
        val brand = OneNotesAccentPolicy.brandFor(AppAccent.Default, darkTheme = false)

        assertEquals(Color(0xFF235F58), brand.primary)
        assertEquals(Color(0xFF776032), brand.secondary)
        assertEquals(Color(0xFF8A4F45), brand.tertiary)
        // Default 必须原样返回今天的手写方案，老用户零观感变化。
        assertSame(
            LightColors,
            OneNotesAccentPolicy.schemeFor(AppAccent.Default, false, null, LightColors),
        )
    }

    @Test
    fun defaultAccentMatchesCurrentDarkScheme() {
        val brand = OneNotesAccentPolicy.brandFor(AppAccent.Default, darkTheme = true)

        assertEquals(Color(0xFF93D8CE), brand.primary)
        assertEquals(Color(0xFFD8C78B), brand.secondary)
        assertEquals(Color(0xFFFFB4A8), brand.tertiary)
        assertSame(
            DarkColors,
            OneNotesAccentPolicy.schemeFor(AppAccent.Default, true, null, DarkColors),
        )
    }

    /** 「主题色不污染纸面」的机器保证：中性角色对任何 accent 都恒等于手写方案。 */
    @Test
    fun neutralRolesNeverChangeWithAccent() {
        for (accent in allAccents) {
            for (darkTheme in listOf(false, true)) {
                val base = if (darkTheme) DarkColors else LightColors
                val scheme = OneNotesAccentPolicy.schemeFor(
                    accent = accent,
                    darkTheme = darkTheme,
                    dynamicScheme = null,
                    fallback = base,
                )

                assertEquals("$accent/$darkTheme surface", base.surface, scheme.surface)
                assertEquals("$accent/$darkTheme background", base.background, scheme.background)
                assertEquals("$accent/$darkTheme onSurface", base.onSurface, scheme.onSurface)
                assertEquals("$accent/$darkTheme outline", base.outline, scheme.outline)
                assertEquals("$accent/$darkTheme outlineVariant", base.outlineVariant, scheme.outlineVariant)
                assertEquals("$accent/$darkTheme surfaceVariant", base.surfaceVariant, scheme.surfaceVariant)
                assertEquals(
                    "$accent/$darkTheme surfaceTint tracks the accent",
                    OneNotesAccentPolicy.brandFor(accent, darkTheme).primary,
                    scheme.surfaceTint,
                )
            }
        }
    }

    @Test
    fun differentAccentsProduceDifferentPrimaries() {
        for (darkTheme in listOf(false, true)) {
            val primaries = namedAccents.map { OneNotesAccentPolicy.brandFor(it, darkTheme).primary }
            assertEquals("darkTheme=$darkTheme must expose 10 named accents", 10, primaries.size)
            assertEquals(
                "darkTheme=$darkTheme primaries must be pairwise different",
                primaries.size,
                primaries.distinct().size,
            )
        }
        // 非恒真：默认青绿不能和任何一个命名色撞色。
        assertNotEquals(
            OneNotesAccentPolicy.brandFor(AppAccent.Default, false).primary,
            OneNotesAccentPolicy.brandFor(AppAccent.Sky, false).primary,
        )
    }

    @Test
    fun onPrimaryHasReadableContrast() {
        for (accent in allAccents) {
            for (darkTheme in listOf(false, true)) {
                val scheme = OneNotesAccentPolicy.schemeFor(
                    accent = accent,
                    darkTheme = darkTheme,
                    dynamicScheme = null,
                    fallback = if (darkTheme) DarkColors else LightColors,
                )
                val ratio = OneNotesAccentPolicy.contrastRatio(scheme.onPrimary, scheme.primary)
                assertTrue("$accent/$darkTheme onPrimary contrast is $ratio", ratio >= 4.5f)
            }
        }
    }

    @Test
    fun onContainerHasReadableContrast() {
        for (accent in allAccents) {
            for (darkTheme in listOf(false, true)) {
                val scheme = OneNotesAccentPolicy.schemeFor(
                    accent = accent,
                    darkTheme = darkTheme,
                    dynamicScheme = null,
                    fallback = if (darkTheme) DarkColors else LightColors,
                )
                val ratio = OneNotesAccentPolicy.contrastRatio(
                    scheme.onPrimaryContainer,
                    scheme.primaryContainer,
                )
                assertTrue("$accent/$darkTheme onPrimaryContainer contrast is $ratio", ratio >= 4.5f)
            }
        }
    }

    @Test
    fun containerIsLighterThanBrandInLightMode() {
        for (accent in namedAccents) {
            val scheme = OneNotesAccentPolicy.schemeFor(
                accent = accent,
                darkTheme = false,
                dynamicScheme = null,
                fallback = LightColors,
            )

            assertTrue(
                "$accent container must be lighter than its brand color",
                scheme.primaryContainer.luminance() > scheme.primary.luminance(),
            )
        }
    }

    @Test
    fun systemAccentFallsBackToDefaultBelowSdk31() {
        val scheme = OneNotesAccentPolicy.schemeFor(
            accent = AppAccent.System,
            darkTheme = false,
            dynamicScheme = null,
            fallback = LightColors,
        )

        assertEquals(LightColors.primary, scheme.primary)
        assertEquals(LightColors.surface, scheme.surface)
    }

    @Test
    fun systemAccentUsesDynamicSchemeWhenAvailable() {
        val dynamic = lightColorScheme(primary = Color(0xFF00A0A0))

        val scheme = OneNotesAccentPolicy.schemeFor(
            accent = AppAccent.System,
            darkTheme = false,
            dynamicScheme = dynamic,
            fallback = LightColors,
        )

        assertEquals(dynamic.primary, scheme.primary)
    }

    /** 反过来也成立：选了具体颜色之后，动态取色不能再覆盖它。 */
    @Test
    fun chosenAccentIsNotOverriddenByDynamicScheme() {
        val dynamic = lightColorScheme(primary = Color(0xFF00A0A0))

        val scheme = OneNotesAccentPolicy.schemeFor(
            accent = AppAccent.Violet,
            darkTheme = false,
            dynamicScheme = dynamic,
            fallback = LightColors,
        )

        assertEquals(OneNotesAccentPolicy.brandFor(AppAccent.Violet, false).primary, scheme.primary)
        assertNotEquals(dynamic.primary, scheme.primary)
    }

    @Test
    fun mixIsSymmetricAtHalfway() {
        val a = Color(0xFF235F58)
        val b = Color(0xFFFFFCF7)

        assertEquals(
            OneNotesAccentPolicy.mix(a, b, 0.5f),
            OneNotesAccentPolicy.mix(b, a, 0.5f),
        )
        assertNotEquals(
            OneNotesAccentPolicy.mix(a, b, 0.2f),
            OneNotesAccentPolicy.mix(a, b, 0.8f),
        )
    }

    @Test
    fun onColorForPicksDarkOnLightBackground() {
        val onWhite = OneNotesAccentPolicy.onColorFor(Color.White)
        val onBlack = OneNotesAccentPolicy.onColorFor(Color.Black)

        assertTrue("on a light background the foreground must be near black", onWhite.luminance() < 0.1f)
        assertTrue("on a dark background the foreground must be near white", onBlack.luminance() > 0.9f)
        assertTrue(
            OneNotesAccentPolicy.contrastRatio(onWhite, Color.White) >= 4.5f,
        )
        assertTrue(
            OneNotesAccentPolicy.contrastRatio(onBlack, Color.Black) >= 4.5f,
        )
    }

    /** 深色变体必须是浅色变体「向白混 55%」的结果，否则 10 个主题的深色观感会跑偏。 */
    @Test
    fun darkVariantIsLightVariantTowardWhite() {
        for (accent in namedAccents) {
            val light = OneNotesAccentPolicy.brandFor(accent, darkTheme = false)
            val dark = OneNotesAccentPolicy.brandFor(accent, darkTheme = true)

            val expected = OneNotesAccentPolicy.mix(light.primary, Color.White, 0.55f)
            assertEquals("$accent dark primary", expected, dark.primary)
            assertTrue("$accent dark primary must be lighter", dark.primary.luminance() > light.primary.luminance())
        }
    }
}
