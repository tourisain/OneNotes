package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.domain.model.Notebook
import com.tourisain.onenotes.domain.model.PaintDocument
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow

/**
 * 绘画模式的数据入口。实现必须保证落库的是密文。
 *
 * 旧手写笔记退场后，**「笔记」指的就是画作**：备份、笔记库、首页列表装的都是它。
 */
interface PaintRepository {
    fun observeDocuments(): Flow<List<PaintDocument>>

    /** 某个笔记库里的画作（库内页用）。 */
    fun observeDocumentsInNotebook(notebookId: String): Flow<List<PaintDocument>>
    suspend fun getDocument(id: String): PaintDocument?

    /** 新建一幅画；给了 notebookId 就直接归到那个库里。 */
    suspend fun createDocument(title: String, now: Long, notebookId: String = ""): PaintDocument
    suspend fun saveDocument(document: PaintDocument)
    suspend fun deleteDocument(id: String)
    /** 把一幅画归到某个笔记库（空 id = 退回未分类）。 */
    suspend fun setNotebook(id: String, notebookId: String)

    // ---------------- 笔记库（一等对象） ----------------

    /** 笔记库列表：能新建、重命名、删除，库里有自己的画作。 */
    fun observeNotebooks(): Flow<List<Notebook>>

    /** 新建一个笔记库；重名就返回已有的那个。 */
    suspend fun createNotebook(name: String): Notebook

    /** 按 id 改名。库不存在、新名字为空或已被占用，都返回 false。 */
    suspend fun renameNotebookById(id: String, newName: String): Boolean

    /** 删掉库：库里的画退回「未分类」，内容一条都不删。 */
    suspend fun deleteNotebook(id: String)

    // ---------------- 备份（WebDAV 同步走的就是这份备份） ----------------

    /**
     * 导出备份到目标流（v4：装的是画作 + 笔记库 + 图片）。
     *
     * **备份没有大小上限** —— 正文是流着写的，图片一个一个从文件里搬进备份，
     * 内存只跟一幅画成正比。备份多大都不会把它整个塞进内存。
     */
    suspend fun exportBackupTo(password: String, output: OutputStream): BackupExport

    /**
     * 从输入流导入备份，返回恢复了几幅画。
     *
     * 老的密码格式（1.0.392 导出的那种）照样能导回来。
     * 老备份（v1 ~ v3）里只有旧手写笔记的 `notes` 段 —— 跳过即可，不报错。
     */
    suspend fun importBackupFrom(input: InputStream, password: String): Int
}

/**
 * 导出结果：有几张图片没带进备份。
 *
 * 备份本身**一定能导出来** —— 没备份比缺几张图更糟。
 * 所以这里把漏掉的张数报给界面，让用户知道。
 */
data class BackupExport(
    /** 没带进备份的图片张数（文件没了 / 读不出来）。 */
    val skippedImages: Int,
)
