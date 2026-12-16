package com.tourisain.onenotes.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 标签真表与关联表。
 *
 * 旧手写笔记退场后这两张表暂时没有写入方，但**表留着**（v19 → v20 的迁移只删 notes）：
 * 它们的行指向旧笔记，删表就等于把用户的分类结构一起抹掉。
 */
@Entity(tableName = "note_tags", indices = [Index(value = ["name"], unique = true)])
data class NoteTagEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "note_tag_links",
    primaryKeys = ["noteId", "tagId"],
    indices = [Index(value = ["tagId"])],
)
data class NoteTagLinkEntity(
    val noteId: String,
    @ColumnInfo(name = "tagId") val tagId: String,
)
