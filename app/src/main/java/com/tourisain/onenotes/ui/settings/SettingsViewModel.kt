package com.tourisain.onenotes.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tourisain.onenotes.data.repository.BackupExport
import com.tourisain.onenotes.data.repository.PaintRepository
import com.tourisain.onenotes.data.settings.AppAccent
import com.tourisain.onenotes.data.settings.AppLanguage
import com.tourisain.onenotes.data.settings.AppTheme
import com.tourisain.onenotes.data.settings.SettingsRepository
import com.tourisain.onenotes.data.sync.WebDavSyncRepository
import com.tourisain.onenotes.data.sync.WebDavSyncScheduler
import com.tourisain.onenotes.data.sync.WebDavProbeResult
import com.tourisain.onenotes.data.sync.WebDavSyncFailure
import com.tourisain.onenotes.data.sync.classifyWebDavFailure
import com.tourisain.onenotes.data.sync.classifyWebDavProbe
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val language: AppLanguage = AppLanguage.System,
    val theme: AppTheme = AppTheme.System,
    val accent: AppAccent = AppAccent.Default,
    val deletedRetentionDays: Int = 30,
    val editorFullscreenEnabled: Boolean = true,
    val stylusModeEnabled: Boolean = true,
    val localAccountName: String = "",
    val localAccountEmail: String = "",
    val localDeviceId: String = "",
    val webDavUrl: String = "",
    val webDavUsername: String = "",
    val webDavPassword: String = "",
    val webDavSyncPassword: String = "",
    val webDavLastSyncedAt: Long = 0L,
    val webDavAutoSyncEnabled: Boolean = false,
    val defaultShareImageStyle: String = "Elegant",
    val stylusButtonAction: String = "undo",
    val toolbarOrder: String = "",
    val toolbarSize: String = "normal",
    val bookSpread: String = "single",
    val bookPaging: String = "swipe",
    val templateLineColor: String = "",
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val paintRepository: PaintRepository,
    private val webDavSyncRepository: WebDavSyncRepository,
    private val webDavSyncScheduler: WebDavSyncScheduler,
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> = settingsRepository.preferences
        .map {
            SettingsUiState(
                language = it.language,
                theme = it.theme,
                accent = it.accent,
                deletedRetentionDays = it.deletedRetentionDays,
                editorFullscreenEnabled = it.editorFullscreenEnabled,
                stylusModeEnabled = it.stylusModeEnabled,
                localAccountName = it.localAccountName,
                localAccountEmail = it.localAccountEmail,
                localDeviceId = it.localDeviceId,
                webDavUrl = it.webDavUrl,
                webDavUsername = it.webDavUsername,
                webDavPassword = it.webDavPassword,
                webDavSyncPassword = it.webDavSyncPassword,
                webDavLastSyncedAt = it.webDavLastSyncedAt,
                webDavAutoSyncEnabled = it.webDavAutoSyncEnabled,
                defaultShareImageStyle = it.defaultShareImageStyle,
                stylusButtonAction = it.stylusButtonAction,
                toolbarOrder = it.toolbarOrder,
                toolbarSize = it.toolbarSize,
                bookSpread = it.bookSpread,
                bookPaging = it.bookPaging,
                templateLineColor = it.templateLineColor,
            )
        }
        .catch { emit(SettingsUiState()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
        }
    }

    fun setTheme(theme: AppTheme) {
        viewModelScope.launch {
            settingsRepository.setTheme(theme)
        }
    }

    fun setAccent(accent: AppAccent) {
        viewModelScope.launch {
            settingsRepository.setAccent(accent)
        }
    }

    fun setDeletedRetentionDays(days: Int) {
        viewModelScope.launch {
            settingsRepository.setDeletedRetentionDays(days)
        }
    }

    fun setEditorFullscreenEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setEditorFullscreenEnabled(enabled)
        }
    }

    fun setStylusModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setStylusModeEnabled(enabled)
        }
    }

    fun setStylusButtonAction(action: String) {
        viewModelScope.launch {
            settingsRepository.setStylusButtonAction(action)
        }
    }

    fun setToolbarOrder(order: String) {
        viewModelScope.launch {
            settingsRepository.setToolbarOrder(order)
        }
    }


    fun setToolbarSize(size: String) {
        viewModelScope.launch {
            settingsRepository.setToolbarSize(size)
        }
    }

    fun setBookSpread(spread: String) {
        viewModelScope.launch {
            settingsRepository.setBookSpread(spread)
        }
    }

    fun setBookPaging(paging: String) {
        viewModelScope.launch {
            settingsRepository.setBookPaging(paging)
        }
    }

    fun setTemplateLineColor(color: String) {
        viewModelScope.launch {
            settingsRepository.setTemplateLineColor(color)
        }
    }

    fun setLocalAccount(name: String, email: String) {
        viewModelScope.launch {
            settingsRepository.setLocalAccount(name, email)
        }
    }

    fun setWebDavSettings(url: String, username: String, password: String, syncPassword: String) {
        viewModelScope.launch {
            settingsRepository.setWebDavSettings(url, username, password, syncPassword)
        }
    }

    fun syncWebDav(onResult: (success: Boolean, detail: String, failure: WebDavSyncFailure?) -> Unit) {
        viewModelScope.launch {
            runCatching {
                webDavSyncRepository.syncNow()
            }.onSuccess { result ->
                onResult(true, result.importedPaintings.toString(), null)
            }.onFailure { error ->
                // 只把「失败原因分类」交出去，原始异常不进 UI（它可能带地址，地址里可能带密码）。
                onResult(false, "", classifyWebDavFailure(error))
            }
        }
    }

    /**
     * 连接测试：只发一次请求，不改任何设置。
     *
     * 传的是弹窗里**正在填**的值（没保存也能测），密码用 WebDAV 密码。
     */
    fun probeWebDav(
        url: String,
        username: String,
        password: String,
        onResult: (WebDavProbeResult) -> Unit,
    ) {
        viewModelScope.launch {
            val result = runCatching {
                webDavSyncRepository.probeConnection(url, username, password)
            }.getOrElse { error -> classifyWebDavProbe(null, error) }
            onResult(result)
        }
    }

    fun setWebDavAutoSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setWebDavAutoSyncEnabled(enabled)
            if (enabled) {
                webDavSyncScheduler.enableAutoSync()
            } else {
                webDavSyncScheduler.disableAutoSync()
            }
        }
    }

    /** 导出备份到目标流 —— 备份多大都不占内存。 */
    suspend fun exportBackupTo(password: String, output: OutputStream): BackupExport =
        paintRepository.exportBackupTo(password, output)

    /** 从输入流导入备份，返回恢复了几幅画。 */
    suspend fun importBackupFrom(input: InputStream, password: String): Int =
        paintRepository.importBackupFrom(input, password)

}
