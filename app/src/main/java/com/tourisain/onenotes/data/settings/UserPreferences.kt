package com.tourisain.onenotes.data.settings

data class UserPreferences(
    val language: AppLanguage = AppLanguage.System,
    val theme: AppTheme = AppTheme.System,
    val accent: AppAccent = AppAccent.Default,
    val deletedRetentionDays: Int = 30,
    val editorFullscreenEnabled: Boolean = true,
    /** 触控笔模式：关掉以后笔按手指处理（防误触 / 橡皮头 / 侧倒全失效）。 */
    val stylusModeEnabled: Boolean = true,
    val localAccountName: String = "",
    val localAccountEmail: String = "",
    val localDeviceId: String = "",
    val webDavUrl: String = "",
    val webDavUsername: String = "",
    val webDavPassword: String = "",
    val webDavSyncPassword: String = "",
    val webDavLastSyncedAt: Long = 0L,
    /** 上次**自动**检查更新的日期（epoch 毫秒）；0 = 从来没自动检查过。 */
    val lastAutoUpdateCheckAt: Long = 0L,
    val webDavAutoSyncEnabled: Boolean = false,
    val legalAcceptedAt: Long = 0L,
    val onboardingCompletedAt: Long = 0L,
    val defaultShareImageStyle: String = "Elegant",
    val stylusButtonAction: String = "undo",
    val eraserMode: String = "pixel",
    val toolbarOrder: String = "",
    val toolbarPinned: Boolean = false,
    val toolbarSize: String = "normal",
    val shelfView: String = "grid",
    val bookSpread: String = "single",
    val bookPaging: String = "swipe",
    /** 笔记本自定义顺序（逗号分隔的笔记本名），空串 = 默认顺序。 */
    val folderOrder: String = "",
    /** 纸型线条颜色（ARGB 数值），空串 = 跟随纸面自动。 */
    val templateLineColor: String = "",
    /** 当前色卡 id（素材中心），空串 = 未选。 */
    val currentPaletteId: String = "",
    /** 当前纸张模板 id（素材中心），空串 = 未选。 */
    val currentTemplateId: String = "",
    /** 当前手写字体 id（素材中心），空串 = 未选。 */
    val currentFontId: String = "",
    /** 笔列表（JSON），空串 = 用默认那几支笔。 */
    val brushesJson: String = "",
    /** 当前选中的笔 id，空串 = 用第一支。 */
    val currentBrushId: String = "",
    /** 素材中心选中的笔组 id（一组三支），空串 = 没选。 */
    val currentBrushGroupId: String = "",
    /** 收藏的画作 id（逗号分隔，见 [FavoriteIdsCodec]），空串 = 没有收藏。 */
    val favoriteNoteIds: String = "",
)

/**
 * [UserPreferences.favoriteNoteIds]（逗号分隔的 id）与 id 集合互转。
 *
 * id 是 UUID，不会含逗号；解析时把空白段丢掉，坏数据不影响好数据。
 */
internal object FavoriteIdsCodec {
    fun decode(raw: String): Set<String> =
        raw.split(',').filter { it.isNotBlank() }.map { it.trim() }.toSet()

    fun encode(ids: Set<String>): String = ids.sorted().joinToString(",")
}
