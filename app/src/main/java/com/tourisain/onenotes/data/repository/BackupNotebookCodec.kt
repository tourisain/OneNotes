package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.domain.model.NoteNotebookLink
import com.tourisain.onenotes.domain.model.Notebook
import com.tourisain.onenotes.domain.model.NotebookBackup
import org.json.JSONArray
import org.json.JSONObject

/**
 * 备份 / 同步（WebDAV 走的就是备份 JSON）里「笔记库」那一段的编解码。
 *
 * 纯函数，不碰 Android —— 单测直接跑。
 *
 * **向后兼容**：老备份（v1 / v2）没有这一段，解出来就是空段，导入照旧按 notes 里的
 * folderName 恢复；新备份（v3）带着这一段，导入时把笔记库与笔记归属一起恢复。
 *
 * 注意：解码用普通的私有函数，**不要写成对象里的可空接收者扩展函数** ——
 * lint 31.x 的 Kotlin FIR 分析在那种写法上会崩（findFirCompiledSymbol）。
 */
internal object BackupNotebookCodec {
    fun encode(section: NotebookBackup): JSONObject =
        JSONObject()
            .put("items", JSONArray().apply { section.notebooks.forEach { put(it.toJson()) } })
            .put("links", JSONArray().apply { section.links.forEach { put(it.toJson()) } })

    /** 这一段缺失或坏掉，一律当空段 —— 备份坏了不能把用户的笔记也弄坏。 */
    fun decode(raw: JSONObject?): NotebookBackup {
        if (raw == null) return NotebookBackup()
        return runCatching {
            val items = raw.optJSONArray("items")
            val links = raw.optJSONArray("links")
            NotebookBackup(
                notebooks = items?.let { decodeNotebooks(it) } ?: emptyList(),
                links = links?.let { decodeLinks(it) } ?: emptyList(),
            )
        }.getOrElse { NotebookBackup() }
    }

    private fun Notebook.toJson(): JSONObject =
        JSONObject()
            .put("id", id)
            .put("name", name)
            .put("createdAt", createdAt)
            .put("updatedAt", updatedAt)

    private fun NoteNotebookLink.toJson(): JSONObject =
        JSONObject()
            .put("noteId", noteId)
            .put("notebookId", notebookId)

    private fun decodeNotebooks(array: JSONArray): List<Notebook> {
        val result = mutableListOf<Notebook>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id")
            val name = item.optString("name")
            if (id.isBlank() || name.isBlank()) continue
            result.add(
                Notebook(
                    id = id,
                    name = name,
                    createdAt = item.optLong("createdAt", 0L),
                    updatedAt = item.optLong("updatedAt", 0L),
                ),
            )
        }
        return result
    }

    private fun decodeLinks(array: JSONArray): List<NoteNotebookLink> {
        val result = mutableListOf<NoteNotebookLink>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val noteId = item.optString("noteId")
            val notebookId = item.optString("notebookId")
            if (noteId.isBlank() || notebookId.isBlank()) continue
            result.add(NoteNotebookLink(noteId = noteId, notebookId = notebookId))
        }
        return result
    }
}
