package com.tourisain.onenotes.ui.shell

import com.tourisain.onenotes.ui.Routes
import com.tourisain.onenotes.ui.theme.OneNotesSystemBarMode

/**
 * 应用的一级目的地。
 *
 * 这几个是「一级页面」，统一从侧边导航抽屉进入（底栏方案已撤掉）。
 *
 * 旧书架 / 搜索 / 笔记库落地页随旧手写笔记世界一起退场 —— 笔记库（库列表）现在是首页的一块。
 */
internal enum class AppDestination(val route: String) {
    /** 绘画世界：应用首页（画作列表 + 笔记库入口）。 */
    Paint(Routes.Paint),
    Settings("settings"),
}

internal object AppNavigationPolicy {
    /** 这些路由是一级目的地，抽屉要高亮它们。 */
    fun destinationForRoute(route: String?): AppDestination? =
        AppDestination.entries.firstOrNull { it.route == route }

    /** 抽屉里显示的一级目的地。 */
    val drawerDestinations: List<AppDestination> = AppDestination.entries

    /**
     * 路由 → 系统栏模式。
     *
     * 画布页（编辑页）用 [OneNotesSystemBarMode.Editor]：**状态栏透明**，画纸铺到状态栏底下，
     * 状态栏图标直接压在纸上（横屏时状态栏在左边，一样）。
     * 其它页面用顶栏模式（不透明底色），没有路由时用默认。
     */
    fun systemBarModeForRoute(route: String?): OneNotesSystemBarMode = when (route) {
        Routes.PaintCanvas -> OneNotesSystemBarMode.Editor
        null -> OneNotesSystemBarMode.Default
        else -> OneNotesSystemBarMode.ElevatedTopBar
    }
}
