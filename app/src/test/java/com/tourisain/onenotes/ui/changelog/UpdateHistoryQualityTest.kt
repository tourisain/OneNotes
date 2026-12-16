package com.tourisain.onenotes.ui.changelog

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateHistoryQualityTest {
    @Test
    fun latestChineseUpdateEntryIsReadableAndNotMojibake() {
        val latest = UpdateHistory.latest
        val zhText = buildString {
            append(latest.zhTitle)
            latest.zhItems.forEach { append('\n').append(it) }
        }

        assertTrue("latest Chinese update entry should contain Chinese text", zhText.any { it in '\u4e00'..'\u9fff' })
        assertFalse("latest Chinese update entry contains mojibake: $zhText", zhText.hasMojibakeMarker())
    }
}

private fun String.hasMojibakeMarker(): Boolean {
    val markers = listOf("鍏", "鏂", "涓", "绗", "鐢", "閫", "缂", "鐩", "佸", "€")
    return markers.any { marker -> marker in this }
}
