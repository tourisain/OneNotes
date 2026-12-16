package com.tourisain.onenotes.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tourisain.onenotes.data.settings.AppAccent
import com.tourisain.onenotes.data.settings.AppLanguage
import com.tourisain.onenotes.data.settings.AppTheme
import com.tourisain.onenotes.data.settings.SettingsRepository
import com.tourisain.onenotes.ui.changelog.AutoUpdateCheckPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppUiState(
    val language: AppLanguage = AppLanguage.System,
    val theme: AppTheme = AppTheme.System,
    val accent: AppAccent = AppAccent.Default,
    val legalAcceptedAt: Long = 0L,
    val onboardingCompletedAt: Long = 0L,
    val editorFullscreenEnabled: Boolean = true,
    val toolbarOrder: String = "",
    val toolbarSize: String = "normal",
    val isPreferencesLoaded: Boolean = false,
    val localDeviceId: String = "",
)

@HiltViewModel
class AppViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    val uiState: StateFlow<AppUiState> = settingsRepository.preferences
        .map { preferences ->
            AppUiState(
                language = preferences.language,
                theme = preferences.theme,
                accent = preferences.accent,
                legalAcceptedAt = preferences.legalAcceptedAt,
                onboardingCompletedAt = preferences.onboardingCompletedAt,
                editorFullscreenEnabled = preferences.editorFullscreenEnabled,
                toolbarOrder = preferences.toolbarOrder,
                toolbarSize = preferences.toolbarSize,
                isPreferencesLoaded = true,
                localDeviceId = preferences.localDeviceId,
            )
        }
        .distinctUntilChanged()
        .catch { emit(AppUiState(isPreferencesLoaded = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppUiState())

    fun setAccent(accent: AppAccent) {
        viewModelScope.launch {
            settingsRepository.setAccent(accent)
        }
    }

    fun acceptLegalAgreement() {
        viewModelScope.launch {
            settingsRepository.acceptLegalAgreement(System.currentTimeMillis())
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsRepository.completeOnboarding(System.currentTimeMillis())
        }
    }

    /**
     * 每日首次进入时自动检查更新。
     *
     * **每天最多一次**：上次检查是今天就不再查。检查完（不论成败）都记下日期，
     * 否则没网的时候每天第一次进入都要重试一次。
     *
     * @param today 今天（传进来是为了能单测）
     * @return true = 这次真的去查了；false = 今天已经查过，跳过
     */
    suspend fun runDailyAutoUpdateCheck(today: java.time.LocalDate): Boolean {
        val last = viewModelScope.async {
            settingsRepository.preferences.first().lastAutoUpdateCheckAt
        }.await()
        val lastDate = if (last > 0L) {
            runCatching {
                java.time.Instant.ofEpochMilli(last).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            }.getOrNull()
        } else {
            null
        }
        if (!AutoUpdateCheckPolicy.shouldCheck(lastDate, today)) return false
        settingsRepository.setLastAutoUpdateCheckAt(today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
        return true
    }
}
