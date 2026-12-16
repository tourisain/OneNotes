package com.tourisain.onenotes.ui.shell

import com.tourisain.onenotes.ui.Routes
import com.tourisain.onenotes.ui.theme.OneNotesSystemBarMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNavigationPolicyTest {
    @Test
    fun topLevelRoutesMapToDestinations() {
        assertEquals(AppDestination.Paint, AppNavigationPolicy.destinationForRoute("paint"))
        assertEquals(AppDestination.Settings, AppNavigationPolicy.destinationForRoute("settings"))
    }

    @Test
    fun secondaryRoutesAreNotTopLevel() {
        // 画布页与更新日志是「盖在上面的页面」，抽屉不该高亮任何一项。
        assertNull(AppNavigationPolicy.destinationForRoute("paint/canvas/abc"))
        assertNull(AppNavigationPolicy.destinationForRoute("updateHistory"))
        assertNull(AppNavigationPolicy.destinationForRoute(null))
    }

    @Test
    fun everyDestinationHasItsOwnRoute() {
        val routes = AppDestination.entries.map { it.route }
        assertEquals(routes.size, routes.toSet().size)
        assertEquals(routes, listOf("paint", "settings"))
    }

    @Test
    fun canvasRouteUsesTheEditorSystemBars() {
        // 画布页的状态栏要透明（画纸铺到状态栏底下），别的页面不行。
        assertEquals(
            OneNotesSystemBarMode.Editor,
            AppNavigationPolicy.systemBarModeForRoute(Routes.PaintCanvas),
        )
        assertEquals(
            OneNotesSystemBarMode.ElevatedTopBar,
            AppNavigationPolicy.systemBarModeForRoute(Routes.Paint),
        )
        assertEquals(
            OneNotesSystemBarMode.Default,
            AppNavigationPolicy.systemBarModeForRoute(null),
        )
    }

    @Test
    fun drawerShowsThePaintHomeAndSettings() {
        val drawer = AppNavigationPolicy.drawerDestinations
        assertTrue(drawer.contains(AppDestination.Paint))
        assertTrue(drawer.contains(AppDestination.Settings))
    }
}
