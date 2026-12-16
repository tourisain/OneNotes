package com.tourisain.onenotes.ui.reference

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 导入失败的原因。
 */
enum class ReferenceImportFailure {
    /** 文件不在了（缓存被清掉、或者状态没恢复）。 */
    FileMissing,

    /** 文件里没有可导入的内容（PDF 渲染不出页面、正文是空的）。 */
    NoContent,

    /** 存画作失败。 */
    SaveFailed,
}

/**
 * 导入的结果。
 */
sealed interface ReferenceImportResult {
    /** 导入成功：新建画作的 id。 */
    data class Success(val paintingId: String) : ReferenceImportResult

    /** 导入失败：原因给用户看。 */
    data class Failure(val reason: ReferenceImportFailure) : ReferenceImportResult
}

/**
 * 把下载好的资料导成笔记（= 画作）。
 *
 * 单独一个注入类：导航那边只管点一下，具体的活儿都在这儿。
 *
 * 真题 PDF 逐页渲染成图片层，多语种资料（Markdown / HTML）读成文字层。
 */
@Singleton
class ReferenceImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val paintingFactory: ImportedPaintingFactory,
) {
    /**
     * 导入一条资料（真题或多语种学习资料）。
     *
     * @param state 这条资料当前的下载状态（要已下载才有东西可导）
     * @return 导入结果；失败时带着原因，界面要把它显示出来（不能闷声不响）
     */
    suspend fun importAsPainting(
        entry: ReferenceEntry,
        state: ReferenceItemState,
    ): ReferenceImportResult {
        val downloaded = state as? ReferenceItemState.Downloaded
            ?: return ReferenceImportResult.Failure(ReferenceImportFailure.FileMissing)
        // 存画作出问题（数据库满、文件写不进去）也要变成「导入失败」，别把界面带崩。
        return runCatching {
            when (entry) {
                is ReferenceExamItem -> importExam(entry, downloaded)
                is ReferenceDocItem -> importDoc(entry, downloaded)
            }
        }.getOrElse { ReferenceImportResult.Failure(ReferenceImportFailure.SaveFailed) }
    }

    /** 导入真题：真题与答案解析都按页面图导入。 */
    private suspend fun importExam(
        item: ReferenceExamItem,
        downloaded: ReferenceItemState.Downloaded,
    ): ReferenceImportResult {
        val examFile = File(downloaded.primaryPath)
        val answerFile = downloaded.secondaryPath?.let { File(it) }?.takeIf { it.exists() }
        if (!examFile.exists() && answerFile == null) {
            return ReferenceImportResult.Failure(ReferenceImportFailure.FileMissing)
        }
        // 逐页渲染：答案排在真题后面，一篇文档从上往下读。
        val images = buildList {
            if (examFile.exists()) addAll(ImportedImages.fromPdf(context, examFile))
            answerFile?.let { addAll(ImportedImages.fromPdf(context, it)) }
        }
        if (images.isEmpty()) {
            return ReferenceImportResult.Failure(ReferenceImportFailure.NoContent)
        }
        val id = paintingFactory.createFromImages(title = titleOf(item), images = images)
        return id?.let { ReferenceImportResult.Success(it) }
            ?: ReferenceImportResult.Failure(ReferenceImportFailure.SaveFailed)
    }

    /** 导入多语种学习资料：正文按格式抽出来，没有答案。 */
    private suspend fun importDoc(
        item: ReferenceDocItem,
        downloaded: ReferenceItemState.Downloaded,
    ): ReferenceImportResult {
        val file = File(downloaded.primaryPath)
        if (!file.exists()) {
            return ReferenceImportResult.Failure(ReferenceImportFailure.FileMissing)
        }
        val bodyText = ReferenceDocumentText.extract(file, item.format)
        if (bodyText.isBlank()) {
            return ReferenceImportResult.Failure(ReferenceImportFailure.NoContent)
        }
        val id = paintingFactory.createFromText(title = item.title, bodyText = bodyText)
        return id?.let { ReferenceImportResult.Success(it) }
            ?: ReferenceImportResult.Failure(ReferenceImportFailure.SaveFailed)
    }

    /** 标题：考次 + 级别 + 套号（合并套写成 Sets 2-3）。 */
    private fun titleOf(item: ReferenceExamItem): String {
        val sets = if (item.lastSetNo == item.setNo) {
            "Set ${item.setNo}"
        } else {
            "Sets ${item.setNo}-${item.lastSetNo}"
        }
        return "${item.session} ${item.level.code.uppercase()} $sets"
    }
}
