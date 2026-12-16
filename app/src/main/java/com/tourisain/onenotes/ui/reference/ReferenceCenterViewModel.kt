package com.tourisain.onenotes.ui.reference

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 资料中心的 ViewModel：每条资料的下载状态。
 *
 * 下载器自己管并发与缓存，这里只记「每条现在是什么状态」——
 * 失败时把原因留在这里，用户点「重试」就再调一次下载。
 */
@HiltViewModel
class ReferenceCenterViewModel @Inject constructor(
    private val downloader: ReferenceDownloader,
    private val importer: ReferenceImporter,
) : ViewModel() {
    private val _states = MutableStateFlow<Map<String, ReferenceItemState>>(emptyMap())
    val states: StateFlow<Map<String, ReferenceItemState>> = _states.asStateFlow()

    init {
        // 进页面先把「已经下好的」恢复出来。
        // 不恢复的话，用户下过的东西再进来又显示「未下载」，「导入为笔记」也点不动。
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) {
                (ReferenceCatalog.items + ReferenceCatalog.docItems)
                    .mapNotNull { entry -> downloader.cachedFiles(entry)?.let { entry to it } }
                    .associate { (entry, files) ->
                        entry.id to ReferenceItemState.Downloaded(
                            primaryPath = files.primary.absolutePath,
                            secondaryPath = files.secondary?.absolutePath,
                        )
                    }
            }
            if (restored.isNotEmpty()) {
                _states.update { it + restored }
            }
        }
    }

    /** 下载或重试一条资料。 */
    fun download(entry: ReferenceEntry) {
        _states.update { it + (entry.id to ReferenceItemState.Downloading(progress = null)) }
        viewModelScope.launch {
            val result = downloader.download(entry) { progress ->
                _states.update {
                    it + (entry.id to ReferenceItemState.Downloading(progress = progress))
                }
            }
            _states.update {
                it + (
                    entry.id to when (result) {
                        is ReferenceDownloadResult.Success ->
                            ReferenceItemState.Downloaded(
                                primaryPath = result.primaryFile.absolutePath,
                                secondaryPath = result.secondaryFile?.absolutePath,
                            )

                        is ReferenceDownloadResult.Failure ->
                            ReferenceItemState.Failed(result.reason)
                    }
                    )
            }
        }
    }

    /** 导入成笔记：返回该条当前的状态（调用方自己判断能不能导）。 */
    fun stateOf(entry: ReferenceEntry): ReferenceItemState =
        _states.value[entry.id] ?: ReferenceItemState.NotDownloaded

    /**
     * 把下载好的资料导入成笔记（画作）。
     *
     * 抽取 PDF 正文是慢活儿，放在 IO 线程上跑，别把界面卡住。
     *
     * @return 导入结果；失败时原因会记到卡片上（[ReferenceItemState.Downloaded.importError]）。
     */
    suspend fun importAsPainting(entry: ReferenceEntry): ReferenceImportResult {
        val state = stateOf(entry)
        val result = withContext(Dispatchers.IO) { importer.importAsPainting(entry, state) }
        if (result is ReferenceImportResult.Failure) {
            _states.update { map ->
                val current = map[entry.id]
                if (current is ReferenceItemState.Downloaded) {
                    map + (entry.id to current.copy(importError = result.reason))
                } else {
                    map
                }
            }
        }
        return result
    }
}
