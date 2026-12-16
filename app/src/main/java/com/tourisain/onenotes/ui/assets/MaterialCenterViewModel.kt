package com.tourisain.onenotes.ui.assets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tourisain.onenotes.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 素材中心的状态：当前选的色卡与字体。
 *
 * 模板不进偏好 —— 模板是**画作自己的属性**（纸张类型 + 背景色），
 * 应用模板是往当前画作上套，不是全局设置。
 */
@HiltViewModel
class MaterialCenterViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    /** 素材中心的当前选择。 */
    data class UiState(
        val paletteId: String = "",
        val templateId: String = "",
        val fontId: String = "",
        val brushGroupId: String = "",
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /**
     * 当前色卡的笔刷颜色。
     *
     * 画布那边直接用这个 —— 色卡一换，画布上的颜色块跟着换。
     *
     * 用 StateFlow 而不是现算：色卡改了之后，订阅着这个流的画布会自动重画。
     */
    val brushColors: StateFlow<List<Pair<Int, String>>> = _uiState
        .map { state -> MaterialCatalog.paletteColors(state.paletteId).map { color -> color to "" } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            settingsRepository.preferences.collect { preferences ->
                _uiState.value = UiState(
                    paletteId = preferences.currentPaletteId,
                    templateId = preferences.currentTemplateId,
                    fontId = preferences.currentFontId,
                    brushGroupId = preferences.currentBrushGroupId,
                )
            }
        }
    }

    /** 选中色卡：它就是笔刷的颜色集合。 */
    fun applyPalette(id: String) {
        viewModelScope.launch {
            settingsRepository.setCurrentPaletteId(id)
        }
    }

    /** 选中手写字体：文字图层用它渲染。 */
    fun applyFont(id: String) {
        viewModelScope.launch {
            settingsRepository.setCurrentFontId(id)
        }
    }

    /**
     * 选中笔组（笔盒里的一组三支）。
     *
     * 这里只**记住选了哪一组** —— 画布上第一次点「笔」时才把这三支用上。
     */
    fun applyBrushGroup(id: String) {
        viewModelScope.launch {
            settingsRepository.setCurrentBrushGroupId(id)
        }
    }

    /**
     * 应用纸张模板。
     *
     * 模板本身是画作的属性（纸型 + 底色），但**画布**是在别处的 ——
     * 这里把选中的模板 id 存下来，画布页读到后自己套用。
     */
    fun applyTemplate(id: String) {
        viewModelScope.launch {
            settingsRepository.setCurrentTemplateId(id)
        }
    }
}
