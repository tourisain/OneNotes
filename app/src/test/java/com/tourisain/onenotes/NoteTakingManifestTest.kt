package com.tourisain.onenotes

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteTakingManifestTest {
    @Test
    fun manifestKeepsWakeUpFlagsButDropsRetiredQuickEntryEntries() {
        val manifest = File("src/main/AndroidManifest.xml").readText()

        assertTrue(manifest.contains("android:showWhenLocked=\"true\""))
        assertTrue(manifest.contains("android:turnScreenOn=\"true\""))
        // 旧手写笔记退场：快捷草稿 / 系统「新建笔记」入口与桌面小组件一起下线。
        assertFalse(manifest.contains("android.intent.action.CREATE_NOTE"))
        assertFalse(manifest.contains("ACTION_CREATE_QUICK_DRAFT"))
        assertFalse(manifest.contains(".widget."))
    }
}
