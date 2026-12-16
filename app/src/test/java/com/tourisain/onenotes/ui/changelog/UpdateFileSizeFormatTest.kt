package com.tourisain.onenotes.ui.changelog

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class UpdateFileSizeFormatTest {
    @Test
    fun megabytesAreShownWithOneDecimal() {
        assertEquals("14.0 MB", formatBytes(14_690_392))
        assertEquals("1.5 MB", formatBytes(1_572_864))
    }

    @Test
    fun kilobytesAreShownWithoutDecimals() {
        assertEquals("512 KB", formatBytes(524_288))
    }

    @Test
    fun smallSizesFallBackToBytes() {
        assertEquals("512 B", formatBytes(512))
    }

    @Test
    fun zeroAndNegativeAreZeroBytes() {
        assertEquals("0 B", formatBytes(0))
        assertEquals("0 B", formatBytes(-1))
    }

    @Test
    fun theDecimalPointDoesNotFollowTheSystemLocale() {
        // 德语 / 法语环境下小数点是逗号；体积是技术量，必须固定。
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("14.0 MB", formatBytes(14_690_392))
        } finally {
            Locale.setDefault(original)
        }
    }
}
