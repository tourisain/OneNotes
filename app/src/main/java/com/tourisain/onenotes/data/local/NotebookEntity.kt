package com.tourisain.onenotes.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tourisain.onenotes.domain.model.Notebook

/**
 * 笔记库真表：库里装着一批笔记与画作。
 *
 * 名字有唯一索引 —— 同一个名字只会有一个库，所以「重名」的插入会被 IGNORE 掉。
 * updatedAt 是改名时更新的，老行由迁移补 0。
 */
@Entity(tableName = "notebooks", indices = [Index(value = ["name"], unique = true)])
data class NotebookEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0,
)

fun NotebookEntity.asDomain(): Notebook = Notebook(
    id = id,
    name = name,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
