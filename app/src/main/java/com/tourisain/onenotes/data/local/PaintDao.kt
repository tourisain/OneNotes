package com.tourisain.onenotes.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PaintDao {
    @Query("SELECT * FROM paint_documents ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<PaintDocumentEntity>>

    /** 某个笔记库里的画作（库内页用）。 */
    @Query("SELECT * FROM paint_documents WHERE notebookId = :notebookId ORDER BY updatedAt DESC")
    fun observeByNotebook(notebookId: String): Flow<List<PaintDocumentEntity>>

    @Query("SELECT * FROM paint_documents WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PaintDocumentEntity?

    /** 备份导出用：一次把全部画作读出来。 */
    @Query("SELECT * FROM paint_documents ORDER BY updatedAt DESC")
    suspend fun getAll(): List<PaintDocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PaintDocumentEntity)

    /** 改归属的笔记库（空串 = 退回未分类）。 */
    @Query("UPDATE paint_documents SET notebookId = :notebookId WHERE id = :id")
    suspend fun setNotebook(id: String, notebookId: String): Int

    /** 库被删了：里面的画退回未分类，画本身不删。 */
    @Query("UPDATE paint_documents SET notebookId = '' WHERE notebookId = :notebookId")
    suspend fun clearNotebook(notebookId: String): Int

    @Query("DELETE FROM paint_documents WHERE id = :id")
    suspend fun deleteById(id: String)
}
