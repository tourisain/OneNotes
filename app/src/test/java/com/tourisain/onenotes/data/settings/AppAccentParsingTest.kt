package com.tourisain.onenotes.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class AppAccentParsingTest {
    @Test
    fun knownNameParses() {
        assertEquals(AppAccent.Violet, "Violet".toAppAccent())
        assertEquals(AppAccent.System, "System".toAppAccent())
        assertEquals(AppAccent.Graphite, "Graphite".toAppAccent())
    }

    @Test
    fun unknownNameFallsBackToDefault() {
        assertEquals(AppAccent.Default, "NotAnAccent".toAppAccent())
        assertEquals(AppAccent.Default, "".toAppAccent())
        // 枚举名大小写敏感：存的是名字，解析也按名字。
        assertEquals(AppAccent.Default, "violet".toAppAccent())
    }

    @Test
    fun nullFallsBackToDefault() {
        assertEquals(AppAccent.Default, (null as String?).toAppAccent())
    }
}
