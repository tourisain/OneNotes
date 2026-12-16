package com.tourisain.onenotes.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperPaletteTest {
    @Test
    fun lightPaperIsWarmNotPureWhite() {
        val surface = PaperPalette.paperSurface(darkTheme = false)

        assertTrue("light paper should stay warm (red > blue)", surface.red > surface.blue)
        assertTrue("light paper must not be pure white", surface.luminance() < 1f)
        assertEquals(
            "light paper must stay in sync with the product default template paper color",
            Color(0xFFFFFDF7),
            surface,
        )
    }

    @Test
    fun darkPaperIsWarmGreyNotPureBlack() {
        val surface = PaperPalette.paperSurface(darkTheme = true)

        assertTrue("dark paper must not be pure black", surface.red > 0f)
        assertTrue("dark paper should stay warm (red > blue)", surface.red > surface.blue)
    }

    @Test
    fun paperBackgroundIsDistinctFromAndDarkerThanThePaper() {
        val lightPaper = PaperPalette.paperSurface(darkTheme = false)
        val lightBackground = PaperPalette.paperBackground(darkTheme = false)
        val darkPaper = PaperPalette.paperSurface(darkTheme = true)
        val darkBackground = PaperPalette.paperBackground(darkTheme = true)

        assertNotEquals("light desk must differ from the light paper", lightPaper, lightBackground)
        assertTrue(
            "light desk must be deeper than the light paper",
            lightBackground.luminance() < lightPaper.luminance(),
        )
        assertNotEquals("dark desk must differ from the dark paper", darkPaper, darkBackground)
        assertTrue(
            "dark desk must be deeper than the dark paper",
            darkBackground.luminance() < darkPaper.luminance(),
        )
    }

    @Test
    fun inkContrastsWithPaperInBothThemes() {
        val lightInk = PaperPalette.inkOnPaper(darkTheme = false).luminance()
        val lightPaper = PaperPalette.paperSurface(darkTheme = false).luminance()
        val darkInk = PaperPalette.inkOnPaper(darkTheme = true).luminance()
        val darkPaper = PaperPalette.paperSurface(darkTheme = true).luminance()

        assertTrue("light ink must be darker than light paper", lightInk < lightPaper)
        assertTrue("dark ink must be lighter than dark paper", darkInk > darkPaper)
    }

    @Test
    fun dynamicColorIsOnlyUsedFromAndroid12() {
        assertFalse(PaperPalettePolicy.supportsDynamicColor(30))
        assertTrue(PaperPalettePolicy.supportsDynamicColor(31))
        assertTrue(PaperPalettePolicy.supportsDynamicColor(36))
    }

    @Test
    fun resolveSchemePrefersDynamicSchemeAndFallsBackWhenAbsent() {
        val fallback = lightColorScheme(primary = Color(0xFF235F58))
        val dynamic = lightColorScheme(primary = Color(0xFF00A0A0))

        assertSame(
            dynamic,
            PaperPalettePolicy.resolveScheme(
                dynamicScheme = dynamic,
                fallback = fallback,
            ),
        )
        assertSame(
            fallback,
            PaperPalettePolicy.resolveScheme(
                dynamicScheme = null,
                fallback = fallback,
            ),
        )
    }
}
