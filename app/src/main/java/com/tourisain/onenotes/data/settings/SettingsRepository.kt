package com.tourisain.onenotes.data.settings

import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setLanguage(language: AppLanguage)
    suspend fun setTheme(theme: AppTheme)
    suspend fun setAccent(accent: AppAccent)
    suspend fun setDeletedRetentionDays(days: Int)
    suspend fun setEditorFullscreenEnabled(enabled: Boolean)
    suspend fun setStylusModeEnabled(enabled: Boolean)
    suspend fun setLocalAccount(name: String, email: String)
    suspend fun setWebDavSettings(url: String, username: String, password: String, syncPassword: String)
    suspend fun setWebDavLastSyncedAt(timestamp: Long)
    suspend fun setWebDavAutoSyncEnabled(enabled: Boolean)
    suspend fun acceptLegalAgreement(timestamp: Long)
    suspend fun completeOnboarding(timestamp: Long)
    suspend fun setDefaultShareImageStyle(style: String)
    suspend fun setStylusButtonAction(action: String)
    suspend fun setEraserMode(mode: String)
    suspend fun setToolbarOrder(order: String)
    suspend fun setToolbarPinned(pinned: Boolean)
    suspend fun setToolbarSize(size: String)
    suspend fun setShelfView(view: String)
    suspend fun setBookSpread(spread: String)
    suspend fun setBookPaging(paging: String)
    suspend fun setFolderOrder(order: String)
    suspend fun setTemplateLineColor(color: String)
    suspend fun setCurrentPaletteId(id: String)
    suspend fun setCurrentTemplateId(id: String)
    suspend fun setCurrentFontId(id: String)

    /** 记下「今天已经自动检查过更新了」。 */
    suspend fun setLastAutoUpdateCheckAt(timestamp: Long)
    suspend fun setBrushesJson(json: String)
    suspend fun setCurrentBrushId(id: String)
    suspend fun setCurrentBrushGroupId(id: String)
    suspend fun setFavoriteNoteIds(raw: String)
}
