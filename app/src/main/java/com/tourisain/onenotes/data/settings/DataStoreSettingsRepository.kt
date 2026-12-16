package com.tourisain.onenotes.data.settings

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.preferencesDataStore
import com.tourisain.onenotes.data.security.ContentCrypto
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(
    name = "user_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val contentCrypto: ContentCrypto,
) : SettingsRepository {
    override val preferences: Flow<UserPreferences> = context.settingsDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { preferences ->
            runCatching {
                val localAccountName = preferences.encryptedString(Keys.localAccountName)
                val localAccountEmail = preferences.encryptedString(Keys.localAccountEmail)
                val localDeviceId = preferences.encryptedString(Keys.localDeviceId)
                UserPreferences(
                    language = preferences.plainString(Keys.language).toLanguage(),
                    theme = preferences.plainString(Keys.theme).toAppTheme(),
                    accent = preferences.plainString(Keys.accent).toAppAccent(),
                    deletedRetentionDays = preferences.safeInt(Keys.deletedRetentionDays, DEFAULT_RETENTION_DAYS),
                    editorFullscreenEnabled = preferences.encryptedBoolean(Keys.editorFullscreenEnabled, true),
                    stylusModeEnabled = preferences.encryptedBoolean(Keys.stylusModeEnabled, true),
                    localAccountName = localAccountName,                    localAccountEmail = localAccountEmail,
                    localDeviceId = localDeviceId,
                    webDavUrl = preferences.encryptedString(Keys.webDavUrl),
                    webDavUsername = preferences.encryptedString(Keys.webDavUsername),
                    webDavPassword = preferences.encryptedString(Keys.webDavPassword),
                    webDavSyncPassword = preferences.encryptedString(Keys.webDavSyncPassword),
                    webDavLastSyncedAt = preferences.encryptedLong(Keys.webDavLastSyncedAt, 0L),
                    lastAutoUpdateCheckAt = preferences.safeLong(Keys.lastAutoUpdateCheckAt, 0L),                    webDavAutoSyncEnabled = preferences.encryptedBoolean(Keys.webDavAutoSyncEnabled, false),
                    legalAcceptedAt = preferences.safeLong(Keys.legalAcceptedAt, 0L),
                    onboardingCompletedAt = preferences.safeLong(Keys.onboardingCompletedAt, 0L),
                    defaultShareImageStyle = preferences.encryptedString(Keys.defaultShareImageStyle).ifBlank { DEFAULT_SHARE_IMAGE_STYLE },
                    stylusButtonAction = preferences.encryptedString(Keys.stylusButtonAction).ifBlank { "undo" },
                    eraserMode = preferences.encryptedString(Keys.eraserMode).ifBlank { "pixel" },
                    toolbarOrder = preferences.encryptedString(Keys.toolbarOrder),
                    toolbarPinned = preferences.encryptedBoolean(Keys.toolbarPinned, false),
                    toolbarSize = preferences.encryptedString(Keys.toolbarSize).ifBlank { DEFAULT_TOOLBAR_SIZE },
                    shelfView = preferences.encryptedString(Keys.shelfView).ifBlank { DEFAULT_SHELF_VIEW },
                    bookSpread = preferences.encryptedString(Keys.bookSpread).ifBlank { DEFAULT_BOOK_SPREAD },
                    bookPaging = preferences.encryptedString(Keys.bookPaging).ifBlank { DEFAULT_BOOK_PAGING },
                    folderOrder = preferences.encryptedString(Keys.folderOrder),
                    templateLineColor = preferences.encryptedString(Keys.templateLineColor),
                    currentPaletteId = preferences.plainString(Keys.currentPaletteId).orEmpty(),
                    currentTemplateId = preferences.plainString(Keys.currentTemplateId).orEmpty(),
                    currentFontId = preferences.plainString(Keys.currentFontId).orEmpty(),
                    brushesJson = preferences.plainString(Keys.brushesJson).orEmpty(),
                    currentBrushId = preferences.plainString(Keys.currentBrushId).orEmpty(),
                    currentBrushGroupId = preferences.plainString(Keys.currentBrushGroupId).orEmpty(),
                    favoriteNoteIds = preferences.plainString(Keys.favoriteNoteIds).orEmpty(),
                )
            }.getOrDefault(UserPreferences())
        }

    override suspend fun setLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.language] = language.name
        }
    }

    override suspend fun setTheme(theme: AppTheme) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.theme] = theme.name
        }
    }

    override suspend fun setAccent(accent: AppAccent) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.accent] = accent.name
        }
    }

    override suspend fun setDeletedRetentionDays(days: Int) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.deletedRetentionDays] = days.coerceIn(0, 90)
        }
    }

    override suspend fun setEditorFullscreenEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.editorFullscreenEnabled] = encryptPreference(enabled.toString())
        }
    }

    override suspend fun setLocalAccount(name: String, email: String) {
        require(LocalAccountValidator.isValid(name, email)) { "Invalid local account." }
        context.settingsDataStore.edit { preferences ->
            val normalizedName = LocalAccountValidator.normalizeName(name)
            val normalizedEmail = LocalAccountValidator.normalizeEmail(email)
            ensureDeviceId(preferences)
            preferences[Keys.localAccountName] = encryptPreference(normalizedName)
            preferences[Keys.localAccountEmail] = encryptPreference(normalizedEmail)
        }
    }

    override suspend fun setWebDavSettings(url: String, username: String, password: String, syncPassword: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.webDavUrl] = encryptPreference(url.trim().take(MAX_WEBDAV_FIELD_LENGTH))
            preferences[Keys.webDavUsername] = encryptPreference(username.trim().take(MAX_WEBDAV_FIELD_LENGTH))
            preferences[Keys.webDavPassword] = encryptPreference(password.take(MAX_WEBDAV_SECRET_LENGTH))
            preferences[Keys.webDavSyncPassword] = encryptPreference(syncPassword.take(MAX_WEBDAV_SECRET_LENGTH))
        }
    }

    override suspend fun setWebDavLastSyncedAt(timestamp: Long) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.webDavLastSyncedAt] = encryptPreference(timestamp.coerceAtLeast(0L).toString())
        }
    }

    override suspend fun setWebDavAutoSyncEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.webDavAutoSyncEnabled] = encryptPreference(enabled.toString())
        }
    }

    override suspend fun acceptLegalAgreement(timestamp: Long) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.legalAcceptedAt] = timestamp.coerceAtLeast(0L)
        }
    }

    override suspend fun completeOnboarding(timestamp: Long) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.onboardingCompletedAt] = timestamp.coerceAtLeast(0L)
        }
    }

    override suspend fun setDefaultShareImageStyle(style: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.defaultShareImageStyle] = encryptPreference(
                style.trim().take(MAX_SHARE_IMAGE_STYLE_LENGTH).ifBlank { DEFAULT_SHARE_IMAGE_STYLE },
            )
        }
    }

    override suspend fun setStylusButtonAction(action: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.stylusButtonAction] = encryptPreference(
                action.trim().ifBlank { "undo" },
            )
        }
    }

    override suspend fun setStylusModeEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.stylusModeEnabled] = encryptPreference(enabled.toString())
        }
    }

    override suspend fun setEraserMode(mode: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.eraserMode] = encryptPreference(
                mode.trim().ifBlank { "pixel" },
            )
        }
    }

    override suspend fun setToolbarOrder(order: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.toolbarOrder] = encryptPreference(
                order.trim().take(MAX_TOOLBAR_ORDER_LENGTH),
            )
        }
    }

    override suspend fun setToolbarPinned(pinned: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.toolbarPinned] = encryptPreference(pinned.toString())
        }
    }

    override suspend fun setToolbarSize(size: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.toolbarSize] = encryptPreference(
                size.trim().ifBlank { DEFAULT_TOOLBAR_SIZE },
            )
        }
    }

    override suspend fun setShelfView(view: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.shelfView] = encryptPreference(
                view.trim().ifBlank { DEFAULT_SHELF_VIEW },
            )
        }
    }

    override suspend fun setBookSpread(spread: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.bookSpread] = encryptPreference(
                spread.trim().ifBlank { DEFAULT_BOOK_SPREAD },
            )
        }
    }

    override suspend fun setBookPaging(paging: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.bookPaging] = encryptPreference(
                paging.trim().ifBlank { DEFAULT_BOOK_PAGING },
            )
        }
    }

    override suspend fun setFolderOrder(order: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.folderOrder] = encryptPreference(
                order.trim().take(MAX_FOLDER_ORDER_LENGTH),
            )
        }
    }

    override suspend fun setTemplateLineColor(color: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.templateLineColor] = encryptPreference(
                color.trim().take(MAX_TEMPLATE_LINE_COLOR_LENGTH),
            )
        }
    }

    override suspend fun setCurrentPaletteId(id: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.currentPaletteId] = id.trim().take(MAX_MATERIAL_ID_LENGTH)
        }
    }

    override suspend fun setLastAutoUpdateCheckAt(timestamp: Long) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.lastAutoUpdateCheckAt] = timestamp.coerceAtLeast(0L)
        }
    }

    override suspend fun setCurrentTemplateId(id: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.currentTemplateId] = id.trim().take(MAX_MATERIAL_ID_LENGTH)
        }
    }

    override suspend fun setCurrentFontId(id: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.currentFontId] = id.trim().take(MAX_MATERIAL_ID_LENGTH)
        }
    }

    /** 笔列表是明文：笔参数不是敏感数据。 */
    override suspend fun setBrushesJson(json: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.brushesJson] = json.take(MAX_BRUSHES_JSON_LENGTH)
        }
    }

    override suspend fun setCurrentBrushId(id: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.currentBrushId] = id.trim().take(MAX_MATERIAL_ID_LENGTH)
        }
    }

    /** 笔组 id（素材中心选中的那一组三支）：画布那边看到它变了就用这组笔。 */
    override suspend fun setCurrentBrushGroupId(id: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.currentBrushGroupId] = id.trim().take(MAX_MATERIAL_ID_LENGTH)
        }
    }

    override suspend fun setFavoriteNoteIds(raw: String) {
        context.settingsDataStore.edit { preferences ->
            preferences[Keys.favoriteNoteIds] = raw.take(MAX_FAVORITE_IDS_LENGTH)
        }
    }

    private fun ensureDeviceId(preferences: MutablePreferences): String {
        val existing = preferences.encryptedString(Keys.localDeviceId)
        if (existing.isNotBlank()) return existing
        val generated = UUID.randomUUID().toString()
        preferences[Keys.localDeviceId] = encryptPreference(generated)
        return generated
    }

    private fun Preferences.encryptedString(key: Preferences.Key<String>): String =
        when (val value = valueByName(key.name)) {
            is String -> decryptPreference(value)
            else -> ""
        }

    private fun Preferences.plainString(key: Preferences.Key<String>): String? =
        valueByName(key.name) as? String

    private fun Preferences.safeLong(key: Preferences.Key<Long>, fallback: Long): Long =
        readLongValue(valueByName(key.name), fallback)

    private fun Preferences.safeInt(key: Preferences.Key<Int>, fallback: Int): Int =
        when (val value = valueByName(key.name)) {
            is Number -> value.toInt()
            is String -> decryptPreference(value).toIntOrNull() ?: value.toIntOrNull() ?: fallback
            else -> fallback
        }

    private fun Preferences.valueByName(name: String): Any? =
        asMap().entries.firstOrNull { it.key.name == name }?.value

    private fun decryptPreference(value: String?): String =
        runCatching { value?.let(contentCrypto::decrypt).orEmpty() }.getOrDefault("")

    private fun encryptPreference(value: String): String =
        contentCrypto.encrypt(value)

    private fun Preferences.encryptedBoolean(key: Preferences.Key<String>, fallback: Boolean): Boolean =
        when (val value = valueByName(key.name)) {
            is Boolean -> value
            is String -> decryptPreference(value).toBooleanStrictOrNull()
                ?: value.toBooleanStrictOrNull()
                ?: fallback
            is Number -> value.toLong() != 0L
            else -> fallback
        }

    private fun Preferences.encryptedLong(key: Preferences.Key<String>, fallback: Long): Long =
        readLongValue(valueByName(key.name), fallback)

    private fun readLongValue(value: Any?, fallback: Long): Long =
        when (value) {
            is Number -> value.toLong()
            is String -> decryptPreference(value).toLongOrNull() ?: value.toLongOrNull() ?: fallback
            is Boolean -> if (value) 1L else 0L
            else -> fallback
        }

    private object Keys {
        val language: Preferences.Key<String> = stringPreferencesKey("language")
        val theme: Preferences.Key<String> = stringPreferencesKey("theme")
        val accent: Preferences.Key<String> = stringPreferencesKey("accent")
        val deletedRetentionDays: Preferences.Key<Int> = intPreferencesKey("deleted_retention_days")
        val editorFullscreenEnabled: Preferences.Key<String> = stringPreferencesKey("editor_fullscreen_enabled")
        val localAccountName: Preferences.Key<String> = stringPreferencesKey("local_account_name")
        val localAccountEmail: Preferences.Key<String> = stringPreferencesKey("local_account_email")
        val localDeviceId: Preferences.Key<String> = stringPreferencesKey("local_device_id")
        val webDavUrl: Preferences.Key<String> = stringPreferencesKey("webdav_url")
        val webDavUsername: Preferences.Key<String> = stringPreferencesKey("webdav_username")
        val webDavPassword: Preferences.Key<String> = stringPreferencesKey("webdav_password")
        val webDavSyncPassword: Preferences.Key<String> = stringPreferencesKey("webdav_sync_password")
        val webDavLastSyncedAt: Preferences.Key<String> = stringPreferencesKey("webdav_last_synced_at")
        val webDavAutoSyncEnabled: Preferences.Key<String> = stringPreferencesKey("webdav_auto_sync_enabled")
        val legalAcceptedAt: Preferences.Key<Long> = longPreferencesKey("legal_accepted_at")
        val onboardingCompletedAt: Preferences.Key<Long> = longPreferencesKey("onboarding_completed_at")
        val defaultShareImageStyle: Preferences.Key<String> = stringPreferencesKey("default_share_image_style")
        val stylusButtonAction: Preferences.Key<String> = stringPreferencesKey("stylus_button_action")
        val stylusModeEnabled: Preferences.Key<String> = stringPreferencesKey("stylus_mode_enabled")
        val eraserMode: Preferences.Key<String> = stringPreferencesKey("eraser_mode")
        val toolbarOrder: Preferences.Key<String> = stringPreferencesKey("toolbar_order")
        val toolbarPinned: Preferences.Key<String> = stringPreferencesKey("toolbar_pinned")
        val toolbarSize: Preferences.Key<String> = stringPreferencesKey("toolbar_size")
        val shelfView: Preferences.Key<String> = stringPreferencesKey("shelf_view")
        val bookSpread: Preferences.Key<String> = stringPreferencesKey("book_spread")
        val bookPaging: Preferences.Key<String> = stringPreferencesKey("book_paging")
        val folderOrder: Preferences.Key<String> = stringPreferencesKey("folder_order")
        val templateLineColor: Preferences.Key<String> = stringPreferencesKey("template_line_color")
        val currentPaletteId: Preferences.Key<String> = stringPreferencesKey("current_palette_id")
        val currentTemplateId: Preferences.Key<String> = stringPreferencesKey("current_template_id")
        val currentFontId: Preferences.Key<String> = stringPreferencesKey("current_font_id")
        val lastAutoUpdateCheckAt: Preferences.Key<Long> = longPreferencesKey("last_auto_update_check_at")
        val brushesJson: Preferences.Key<String> = stringPreferencesKey("brushes_json")
        val currentBrushId: Preferences.Key<String> = stringPreferencesKey("current_brush_id")
        val currentBrushGroupId: Preferences.Key<String> = stringPreferencesKey("current_brush_group_id")
        val favoriteNoteIds: Preferences.Key<String> = stringPreferencesKey("favorite_note_ids")
    }
}

private fun String?.toLanguage(): AppLanguage =
    runCatching { AppLanguage.valueOf(this ?: AppLanguage.System.name) }
        .getOrDefault(AppLanguage.System)

private fun String?.toAppTheme(): AppTheme =
    runCatching { AppTheme.valueOf(this ?: AppTheme.System.name) }
        .getOrDefault(AppTheme.System)

private const val DEFAULT_SHARE_IMAGE_STYLE: String = "Elegant"
private const val DEFAULT_RETENTION_DAYS: Int = 30
private const val DEFAULT_TOOLBAR_SIZE: String = "normal"
private const val DEFAULT_SHELF_VIEW: String = "grid"
private const val DEFAULT_BOOK_SPREAD: String = "single"
private const val DEFAULT_BOOK_PAGING: String = "swipe"
private const val MAX_TOOLBAR_ORDER_LENGTH: Int = 240
private const val MAX_FOLDER_ORDER_LENGTH: Int = 2000
private const val MAX_TEMPLATE_LINE_COLOR_LENGTH: Int = 24
private const val MAX_MATERIAL_ID_LENGTH: Int = 64
private const val MAX_BRUSHES_JSON_LENGTH: Int = 8192
private const val MAX_FAVORITE_IDS_LENGTH: Int = 16384
private const val MAX_ACCOUNT_FIELD_LENGTH: Int = 96
private const val MAX_WEBDAV_FIELD_LENGTH: Int = 240
private const val MAX_WEBDAV_SECRET_LENGTH: Int = 240
private const val MAX_SHARE_IMAGE_STYLE_LENGTH: Int = 40
