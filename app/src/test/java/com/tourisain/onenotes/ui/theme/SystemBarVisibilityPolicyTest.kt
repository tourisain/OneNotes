package com.tourisain.onenotes.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 系统栏显隐策略的纯函数用例。
 *
 * 以前 AppNavigation 与画布页各写一套 hide/show，
 * 退出专注模式时 show(systemBars()) 会把「编辑器全屏」静默破坏掉；
 * 现在两处都读 [OneNotesSystemBarPolicy.visibilityFor]，这里钉住它的行为。
 */
class SystemBarVisibilityPolicyTest {
    @Test
    fun visibilityForEditorFullscreenHidesStatusBarOnly() {
        val visibility = OneNotesSystemBarPolicy.visibilityFor(
            mode = OneNotesSystemBarMode.EditorFullscreen,
            focusMode = false,
        )

        assertEquals(true, visibility.hideStatusBar)
        assertEquals(false, visibility.hideNavigationBar)
    }

    @Test
    fun visibilityForEditorShowsStatusBarWhenNotFullscreen() {
        val visibility = OneNotesSystemBarPolicy.visibilityFor(
            mode = OneNotesSystemBarMode.Editor,
            focusMode = false,
        )

        assertEquals(false, visibility.hideStatusBar)
        assertEquals(false, visibility.hideNavigationBar)
    }

    @Test
    fun visibilityForFocusModeHidesBothBars() {
        val visibility = OneNotesSystemBarPolicy.visibilityFor(
            mode = OneNotesSystemBarMode.Editor,
            focusMode = true,
        )

        assertEquals(true, visibility.hideStatusBar)
        assertEquals(true, visibility.hideNavigationBar)
    }

    @Test
    fun visibilityForFocusModeExitRestoresEditorPolicy() {
        // 退出专注模式后回到「编辑器全屏」的策略：只藏状态栏，导航栏放出来。
        val exited = OneNotesSystemBarPolicy.visibilityFor(
            mode = OneNotesSystemBarMode.EditorFullscreen,
            focusMode = false,
        )
        val inFocus = OneNotesSystemBarPolicy.visibilityFor(
            mode = OneNotesSystemBarMode.EditorFullscreen,
            focusMode = true,
        )

        assertEquals(true, exited.hideStatusBar)
        assertEquals(false, exited.hideNavigationBar)
        assertNotEquals(inFocus.hideNavigationBar, exited.hideNavigationBar)
    }

    @Test
    fun editorAndEditorFullscreenDifferWithoutFocusMode() {
        // 非恒真：同样不是专注模式，Editor 与 EditorFullscreen 的结果必须不同。
        val editor = OneNotesSystemBarPolicy.visibilityFor(
            mode = OneNotesSystemBarMode.Editor,
            focusMode = false,
        )
        val fullscreen = OneNotesSystemBarPolicy.visibilityFor(
            mode = OneNotesSystemBarMode.EditorFullscreen,
            focusMode = false,
        )

        assertEquals(false, editor.hideStatusBar)
        assertEquals(true, fullscreen.hideStatusBar)
        assertNotEquals(editor.hideStatusBar, fullscreen.hideStatusBar)
    }

    @Test
    fun nonEditorRoutesAlwaysShowSystemBars() {
        listOf(
            OneNotesSystemBarMode.Default,
            OneNotesSystemBarMode.ElevatedTopBar,
            OneNotesSystemBarMode.DialogOverlay,
        ).forEach { mode ->
            val visibility = OneNotesSystemBarPolicy.visibilityFor(mode, focusMode = false)
            assertEquals(false, visibility.hideStatusBar)
            assertEquals(false, visibility.hideNavigationBar)
        }
    }
}
