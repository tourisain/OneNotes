package com.tourisain.onenotes.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tourisain.onenotes.data.repository.PaintRepository
import com.tourisain.onenotes.domain.model.Notebook
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 笔记库的 ViewModel：管「库」（笔记本）本身。
 *
 * 旧手写笔记退场后，库里装的是**画作** —— 「笔记」这个词现在指的就是画作。
 * 库的新建 / 改名 / 删除在这里，具体怎么落库由仓库管。
 */
@HiltViewModel
class NoteLibraryViewModel @Inject constructor(
    private val paintRepository: PaintRepository,
) : ViewModel() {
    /** 笔记库列表：库里装着一批画作。 */
    val notebooks: StateFlow<List<Notebook>> = paintRepository.observeNotebooks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedNotebookId = MutableStateFlow<String?>(null)
    val selectedNotebookId: StateFlow<String?> = _selectedNotebookId.asStateFlow()

    /** 新建笔记库；回调里给新库。 */
    fun createNotebook(name: String, onCreated: (Notebook) -> Unit = {}) {
        viewModelScope.launch {
            runCatching { paintRepository.createNotebook(name) }
                .onSuccess { notebook ->
                    _selectedNotebookId.value = notebook.id
                    onCreated(notebook)
                }
        }
    }

    /** 按 id 改名。 */
    fun renameNotebookById(id: String, newName: String) {
        viewModelScope.launch {
            runCatching { paintRepository.renameNotebookById(id, newName) }
        }
    }

    /** 删库：库里的画退回「未分类」，不会被删。 */
    fun deleteNotebook(id: String) {
        viewModelScope.launch {
            runCatching { paintRepository.deleteNotebook(id) }
            if (_selectedNotebookId.value == id) {
                _selectedNotebookId.value = null
            }
        }
    }
}
