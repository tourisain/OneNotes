package com.tourisain.onenotes.data.repository

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 备份里一幅画的解码（纯函数，不碰 Android）。
 *
 * 关键契约：
 * - 一幅画的内容（contentJson）是**明文**进备份的，整个备份再由 BackupCrypto 加密；
 * - 归属库（notebookId）跟着画走；
 * - 图片**不在**这个对象里 —— 读取器一张一张写进图片目录了。
 */
class BackupPaintingCodecTest {
    @Test
    fun everyFieldOfAPaintingSurvives() {
        val item = JSONObject()
            .put("id", "p1")
            .put("title", "标题")
            .put("contentJson", """{"layers":[]}""")
            .put("strokeCount", 7)
            .put("createdAt", 100L)
            .put("updatedAt", 200L)
            .put("notebookId", "nb1")

        val painting = BackupPaintingCodec.decodeOne(item)!!

        assertEquals("p1", painting.id)
        assertEquals("标题", painting.title)
        assertEquals("""{"layers":[]}""", painting.contentJson)
        assertEquals(7, painting.strokeCount)
        assertEquals(100L, painting.createdAt)
        assertEquals(200L, painting.updatedAt)
        assertEquals("nb1", painting.notebookId)
    }

    @Test
    fun anEntryWithoutIdIsSkipped() {
        // 没有 id 的画没法落库 —— 跳过，不报错。
        assertNull(BackupPaintingCodec.decodeOne(JSONObject().put("title", "no id")))
    }

    @Test
    fun missingOptionalFieldsFallBackToSafeDefaults() {
        val painting = BackupPaintingCodec.decodeOne(JSONObject().put("id", "p1"))!!

        assertEquals("p1", painting.id)
        assertEquals("", painting.title)
        assertEquals("", painting.contentJson)
        assertEquals(0, painting.strokeCount)
        assertEquals(0L, painting.createdAt)
        assertEquals(0L, painting.updatedAt)
        assertEquals("", painting.notebookId)
    }
}
