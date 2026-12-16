package com.tourisain.onenotes.ui.paint

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 写回库的闸门。
 *
 * 关键契约：**画读不出来时一律不写回**。
 *
 * 背景：早期版本把页面图 base64 塞进内容列，一份二十多页的 PDF 把那一行撑到 9 MB，
 * 超过 Android 游标窗口的 2 MB 上限 —— 画读不出来，画布以为画是空的，
 * 又把空白存回库，把原件盖掉（实测标题都丢了）。
 *
 * 这里守住第二道防线：读不出来就明说不写，绝不拿空白盖原件。
 */
class PaintCanvasWriteBackTest {
    @Test
    fun aNormalPaintingCanBeWrittenBack() {
        assertTrue(PaintCanvasState(documentId = "doc-1").canWriteBack)
    }

    @Test
    fun aPaintingThatFailedToLoadIsNeverWrittenBack() {
        // 读不出来 → 空白画布 → 一写回就把原件盖成空白。
        val broken = PaintCanvasState(documentId = "doc-1", loadFailed = true)

        assertFalse(broken.canWriteBack)
    }

    @Test
    fun aPaintingWithoutAnIdIsNeverWrittenBack() {
        assertFalse(PaintCanvasState().canWriteBack)
    }
}
