package com.tourisain.onenotes.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.content.Context
import android.net.Uri
import com.tourisain.onenotes.core.TimeProvider
import com.tourisain.onenotes.data.repository.PaintNotebookPolicy
import com.tourisain.onenotes.data.repository.PaintRepository
import com.tourisain.onenotes.data.settings.FavoriteIdsCodec
import com.tourisain.onenotes.data.settings.SettingsRepository
import com.tourisain.onenotes.domain.model.Notebook
import com.tourisain.onenotes.domain.model.PaintDocument
import com.tourisain.onenotes.domain.model.PaintImageStore
import com.tourisain.onenotes.domain.model.PaintVideoStore
import com.tourisain.onenotes.ui.paint.PaintExportFile
import com.tourisain.onenotes.ui.paint.PaintExporter
import com.tourisain.onenotes.ui.paint.PaintExportPolicy
import com.tourisain.onenotes.ui.paint.PaintFont
import com.tourisain.onenotes.ui.paint.PaintPaperPolicy
import com.tourisain.onenotes.ui.reference.FileImportContent
import com.tourisain.onenotes.ui.reference.FileImportFailure
import com.tourisain.onenotes.ui.reference.FileImportResult
import com.tourisain.onenotes.ui.reference.FileImporter
import com.tourisain.onenotes.ui.reference.ImportedImageMode
import com.tourisain.onenotes.ui.reference.ImportedPaintingFactory
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 收藏中心复用库内页：列表来源换成「收藏的画作」的伪库 id。
 *
 * 库 id 是 UUID，撞不上这个字面量。
 */
internal const val FAVORITES_LIST_ID: String = "favorites"

/**
 * 笔记库内页的 ViewModel：这个库自己的画作。
 *
 * 库里的画作是**画作**（笔记）—— 「笔记」这个词现在指的就是画作。
 */
@HiltViewModel
class NotebookDetailViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val paintRepository: PaintRepository,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider,
    private val fileImporter: FileImporter,
    private val paintingFactory: ImportedPaintingFactory,
) : ViewModel() {

    /** 导入文件的过程状态（导入中 / 空闲）。 */
    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    /** 收藏的画作 id；收藏状态是用户偏好，不进数据库（Room schema 是红线）。 */
    val favoriteIds: StateFlow<Set<String>> = settingsRepository.preferences
        .map { FavoriteIdsCodec.decode(it.favoriteNoteIds) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /**
     * 库里有哪些画。
     *
     * 用 remember 起来的库 id 换流：换页时 id 变了，这里的流跟着换。
     * [FAVORITES_LIST_ID] 是收藏中心的伪库 id，列表换成收藏的画作。
     */
    fun documents(notebookId: String): StateFlow<List<PaintDocument>> =
        if (notebookId == FAVORITES_LIST_ID) favoriteDocuments
        else paintRepository.observeDocumentsInNotebook(notebookId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 收藏中心的列表：全部画作里被收藏的那些（顺序跟全部列表一致）。 */
    val favoriteDocuments: StateFlow<List<PaintDocument>> = combine(
        paintRepository.observeDocuments(),
        favoriteIds,
    ) { documents, ids -> documents.filter { it.id in ids } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 收藏 / 取消收藏。 */
    fun toggleFavorite(id: String) {
        viewModelScope.launch {
            val ids = favoriteIds.value
            settingsRepository.setFavoriteNoteIds(
                FavoriteIdsCodec.encode(if (id in ids) ids - id else ids + id),
            )
        }
    }

    /** 库名：用来给内页的顶栏起标题。 */
    fun notebook(notebookId: String): StateFlow<Notebook?> =
        paintRepository.observeNotebooks()
            .map { notebooks -> notebooks.firstOrNull { it.id == notebookId } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 在库里新建一幅画。 */
    fun createDocument(notebookId: String, title: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                paintRepository.createDocument(
                    title = title,
                    now = timeProvider.now(),
                    notebookId = PaintNotebookPolicy.targetNotebookId(notebookId),
                )
            }.onSuccess { document -> onCreated(document.id) }
        }
    }

    /** 删一幅画。 */
    fun deleteDocument(id: String) {
        viewModelScope.launch {
            runCatching { paintRepository.deleteDocument(id) }
            // 画没了，图片和视频也别留着占地方。
            PaintImageStore.deleteForPainting(context.filesDir, id)
            PaintVideoStore.deleteForPainting(context.filesDir, id)
        }
    }

    /** 改名：只改标题，画布内容原样存回去。 */
    fun renameDocument(id: String, title: String) {
        viewModelScope.launch {
            runCatching {
                val document = paintRepository.getDocument(id) ?: return@runCatching
                paintRepository.saveDocument(document.copy(title = title))
            }
        }
    }

    /**
     * 批量导出：选中的画各渲染成一张 PNG。
     *
     * 空画布（没东西可导出）直接跳过。
     *
     * @param themePaperColor 没挑过背景色的画作跟着它走（跟画布页用的是同一份纸面色）。
     */
    fun exportDocuments(
        ids: List<String>,
        themePaperColor: Int,
        onReady: (List<PaintExportFile>) -> Unit,
    ) {
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) {
                runCatching {
                    ids.mapIndexedNotNull { index, id ->
                        val document = runCatching { paintRepository.getDocument(id) }.getOrNull()
                            ?: return@mapIndexedNotNull null
                        val background = PaintPaperPolicy.resolveBackgroundColor(
                            document.backgroundColor,
                            themePaperColor,
                        )
                        val plan = PaintExportPolicy.plan(document.layers, document.paperType, background)
                            ?: return@mapIndexedNotNull null
                        val bytes = PaintExporter.renderPng(plan, PaintImageStore.dir(context.filesDir)) { fontId ->
                            PaintFont.typeface(context, fontId)
                        } ?: return@mapIndexedNotNull null
                        PaintExportFile(
                            name = "painting-${index + 1}-${System.currentTimeMillis()}.png",
                            bytes = bytes,
                        )
                    }
                }.getOrDefault(emptyList())
            }
            onReady(files)
        }
    }

    /**
     * 导入一个文件成画作。
     *
     * 图片进图片层、PDF 逐页进图片层、文本进文字层 —— 不做文字识别。
     * 过程状态单独暴露出去给界面显示。
     */
    fun importFile(
        notebookId: String,
        uri: Uri,
        mode: ImportedImageMode,
        onCreated: (String) -> Unit,
        onFailed: (FileImportFailure) -> Unit,
    ) {
        viewModelScope.launch {
            _isImporting.value = true
            // 读文件本身也可能抛（SAF 权限没了、文件被删）—— 一律变成「导入失败」。
            val result = runCatching { fileImporter.import(uri, mode) }
                .getOrElse { FileImportResult.Failure(FileImportFailure.Unreadable) }
            _isImporting.value = false
            when (result) {
                is FileImportResult.Failure -> onFailed(result.reason)
                is FileImportResult.Success -> {
                    val id = runCatching {
                        when (val content = result.content) {
                            is FileImportContent.Text -> paintingFactory.createFromText(
                                title = result.title,
                                bodyText = content.text,
                                notebookId = PaintNotebookPolicy.targetNotebookId(notebookId),
                            )

                            is FileImportContent.Images -> paintingFactory.createFromImages(
                                title = result.title,
                                images = content.images,
                                notebookId = PaintNotebookPolicy.targetNotebookId(notebookId),
                            )
                        }
                    }.getOrNull()
                    if (id != null) onCreated(id) else onFailed(FileImportFailure.SaveFailed)
                }
            }
        }
    }
}
