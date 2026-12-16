package com.tourisain.onenotes.domain.model

/**
 * 一等公民的「笔记库」：能新建、重命名、删除，库里有自己的画作。
 *
 * id 建库时定下来就不变 —— 改名只改 name，挂在库里的记录靠 notebookId 指回来。
 */
data class Notebook(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/** 一条记录挂在哪个笔记库里。 */
data class NoteNotebookLink(
    val noteId: String,
    val notebookId: String,
)

/** 备份里的「笔记库」那一段：一等笔记库。 */
data class NotebookBackup(
    val notebooks: List<Notebook> = emptyList(),
    val links: List<NoteNotebookLink> = emptyList(),
) {
    val isEmpty: Boolean get() = notebooks.isEmpty() && links.isEmpty()
}
