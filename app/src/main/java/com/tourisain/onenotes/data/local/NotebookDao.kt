package com.tourisain.onenotes.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * 笔记库真表读写。
 *
 * 名字有唯一索引：重名时插入会被 IGNORE 掉，所以建库前先按名字查一次。
 */
@Dao
interface NotebookDao {
    @Query("SELECT * FROM notebooks ORDER BY sortOrder ASC, name ASC")
    fun observeNotebooks(): Flow<List<NotebookEntity>>

    @Query("SELECT * FROM notebooks ORDER BY sortOrder ASC, name ASC")
    suspend fun getNotebooks(): List<NotebookEntity>

    @Query("SELECT * FROM notebooks WHERE id = :notebookId LIMIT 1")
    suspend fun getNotebook(notebookId: String): NotebookEntity?

    @Query("SELECT * FROM notebooks WHERE name = :name LIMIT 1")
    suspend fun getNotebookByName(name: String): NotebookEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun upsertNotebook(notebook: NotebookEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun upsertNotebooks(notebooks: List<NotebookEntity>)

    @Query("UPDATE notebooks SET name = :newName, updatedAt = :updatedAt WHERE id = :notebookId")
    suspend fun renameNotebook(notebookId: String, newName: String, updatedAt: Long): Int

    @Query("DELETE FROM notebooks WHERE id = :notebookId")
    suspend fun deleteNotebook(notebookId: String): Int
}
