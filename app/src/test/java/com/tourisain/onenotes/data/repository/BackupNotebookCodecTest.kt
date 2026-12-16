package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.domain.model.NoteNotebookLink
import com.tourisain.onenotes.domain.model.Notebook
import com.tourisain.onenotes.domain.model.NotebookBackup
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupNotebookCodecTest {
    private val section = NotebookBackup(
        notebooks = listOf(
            Notebook(id = "nb1", name = "Work", createdAt = 100L, updatedAt = 200L),
            Notebook(id = "nb2", name = "Study", createdAt = 300L, updatedAt = 400L),
        ),
        links = listOf(
            NoteNotebookLink(noteId = "n1", notebookId = "nb1"),
            NoteNotebookLink(noteId = "n2", notebookId = "nb2"),
        ),
    )

    @Test
    fun encodeThenDecodeKeepsEverything() {
        val decoded = BackupNotebookCodec.decode(BackupNotebookCodec.encode(section))

        assertEquals(section.notebooks, decoded.notebooks)
        assertEquals(section.links, decoded.links)
    }

    @Test
    fun timestampsSurviveTheRoundTrip() {
        val decoded = BackupNotebookCodec.decode(BackupNotebookCodec.encode(section))

        assertEquals(100L, decoded.notebooks.first { it.id == "nb1" }.createdAt)
        assertEquals(200L, decoded.notebooks.first { it.id == "nb1" }.updatedAt)
    }

    @Test
    fun missingSectionMeansAnEmptySegment() {
        // 老备份（v1 / v2）没有这一段 —— 导入时当空段，笔记一条都不少。
        val decoded = BackupNotebookCodec.decode(null)

        assertTrue(decoded.isEmpty)
    }

    @Test
    fun brokenSectionMeansAnEmptySegment() {
        val broken = JSONObject().put("items", "not-an-array").put("links", 7)

        val decoded = BackupNotebookCodec.decode(broken)

        assertTrue(decoded.notebooks.isEmpty())
        assertTrue(decoded.links.isEmpty())
    }

    @Test
    fun rowsWithoutIdOrNameAreSkipped() {
        val raw = JSONObject()
            .put(
                "items",
                JSONArray()
                    .put(JSONObject().put("name", "Work"))
                    .put(JSONObject().put("id", "nb2")),
            )
            .put("links", JSONArray().put(JSONObject().put("noteId", "n1")))

        val decoded = BackupNotebookCodec.decode(raw)

        assertTrue("没有 id 或名字的库要丢掉", decoded.notebooks.isEmpty())
        assertTrue("缺 notebookId 的关联要丢掉", decoded.links.isEmpty())
    }

    @Test
    fun anEmptySegmentStillEncodesToAReadableSection() {
        val encoded = BackupNotebookCodec.encode(NotebookBackup())

        val decoded = BackupNotebookCodec.decode(encoded)

        assertTrue(decoded.isEmpty)
    }
}
