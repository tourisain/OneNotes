package com.tourisain.onenotes.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tourisain.onenotes.data.settings.AppAccent

internal val LightColors = lightColorScheme(
    primary = Color(0xFF235F58),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3EEE8),
    onPrimaryContainer = Color(0xFF08231F),
    secondary = Color(0xFF776032),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF5E4B8),
    onSecondaryContainer = Color(0xFF261A00),
    tertiary = Color(0xFF8A4F45),
    tertiaryContainer = Color(0xFFFFDAD4),
    surface = Color(0xFFFFFCF7),
    surfaceVariant = Color(0xFFEDE7DB),
    background = Color(0xFFFBF7EF),
    onBackground = Color(0xFF1D1B18),
    outline = Color(0xFF817568),
    outlineVariant = Color(0xFFD3C9BA),
    // M3 的 surface 容器角色默认是紫调中性色，不跟 surface 走 ——
    // 抽屉、菜单这些用 surfaceContainer* 的表面会跟应用的暖色调打架。
    // 这里按 surface / surfaceVariant 的同一色系补齐。
    surfaceDim = Color(0xFFE5DFD4),
    surfaceBright = Color(0xFFFFFCF7),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF7EF),
    surfaceContainer = Color(0xFFF6F1E7),
    surfaceContainerHigh = Color(0xFFF0EBE1),
    surfaceContainerHighest = Color(0xFFEAE5DB),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF93D8CE),
    onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF0A514A),
    onPrimaryContainer = Color(0xFFD3EEE8),
    secondary = Color(0xFFD8C78B),
    onSecondary = Color(0xFF393007),
    secondaryContainer = Color(0xFF574718),
    onSecondaryContainer = Color(0xFFF5E4B8),
    tertiary = Color(0xFFFFB4A8),
    tertiaryContainer = Color(0xFF71382F),
    surface = Color(0xFF151A18),
    surfaceVariant = Color(0xFF424A45),
    background = Color(0xFF0F1412),
    onBackground = Color(0xFFE9EFEB),
    outline = Color(0xFF9D9387),
    outlineVariant = Color(0xFF4E463E),
    // 同上：容器角色要跟应用的冷调 surface 一致，不要用 M3 默认的紫调。
    surfaceDim = Color(0xFF0F1412),
    surfaceBright = Color(0xFF3B423E),
    surfaceContainerLowest = Color(0xFF0A0F0D),
    surfaceContainerLow = Color(0xFF171D1B),
    surfaceContainer = Color(0xFF1B2220),
    surfaceContainerHigh = Color(0xFF262D2A),
    surfaceContainerHighest = Color(0xFF313835),
)

internal data class OneNotesSystemBarColors(
    val statusBarColor: Color,
    val navigationBarColor: Color,
    val useDarkStatusBarIcons: Boolean,
    val useDarkNavigationBarIcons: Boolean,
    /**
     * 状态栏是否透明。编辑器模式必须透明：状态栏画不透明色带会盖住画在 y=0 的顶栏，
     * 而顶栏被顶栏自身的 inset 推到状态栏下方之后，色带正好压在它上面。
     */
    val statusBarTransparent: Boolean,
)

internal enum class OneNotesSystemBarMode {
    Default,
    ElevatedTopBar,
    Editor,
    EditorFullscreen,
    DialogOverlay,
}

/** 系统栏显隐决策：状态栏 / 导航栏各自该不该藏。 */
internal data class OneNotesSystemBarVisibility(
    val hideStatusBar: Boolean,
    val hideNavigationBar: Boolean,
)

/** 编辑器两种模式：顶栏与状态栏的关系在这两种模式下不一样。 */
private fun OneNotesSystemBarMode.isEditorMode(): Boolean =
    this == OneNotesSystemBarMode.Editor || this == OneNotesSystemBarMode.EditorFullscreen

internal object OneNotesSystemBarPolicy {
    /**
     * 取色只认传入的 scheme——也就是应用表面真正在用的那套颜色，
     * 这样动态取色（壁纸派生）时系统栏和窗口表面不会分叉。
     */
    fun colorsFor(
        scheme: ColorScheme,
        mode: OneNotesSystemBarMode = OneNotesSystemBarMode.Default,
    ): OneNotesSystemBarColors =
        if (scheme.background.luminance() < DARK_SCHEME_LUMINANCE_THRESHOLD) {
            val statusBarColor = when (mode) {
                OneNotesSystemBarMode.Default -> scheme.background.liftToMinimumLuminance(MIN_DARK_STATUS_LUMINANCE)
                OneNotesSystemBarMode.ElevatedTopBar -> scheme.surface.liftToMinimumLuminance(MIN_DARK_ELEVATED_LUMINANCE)
                OneNotesSystemBarMode.Editor -> scheme.surface.liftToMinimumLuminance(MIN_DARK_ELEVATED_LUMINANCE)
                OneNotesSystemBarMode.EditorFullscreen -> scheme.surface.liftToMinimumLuminance(MIN_DARK_ELEVATED_LUMINANCE)
                OneNotesSystemBarMode.DialogOverlay -> scheme.surfaceVariant
            }
            val navigationBarColor = when (mode) {
                OneNotesSystemBarMode.Editor,
                OneNotesSystemBarMode.EditorFullscreen,
                -> scheme.background.liftToMinimumLuminance(MIN_DARK_STATUS_LUMINANCE)
                OneNotesSystemBarMode.DialogOverlay -> scheme.surface
                else -> scheme.background.liftToMinimumLuminance(MIN_DARK_STATUS_LUMINANCE)
            }
            OneNotesSystemBarColors(
                statusBarColor = statusBarColor,
                navigationBarColor = navigationBarColor,
                useDarkStatusBarIcons = false,
                useDarkNavigationBarIcons = false,
                statusBarTransparent = mode.isEditorMode(),
            )
        } else {
            val statusBarColor = when (mode) {
                OneNotesSystemBarMode.ElevatedTopBar,
                OneNotesSystemBarMode.Editor,
                OneNotesSystemBarMode.EditorFullscreen,
                OneNotesSystemBarMode.DialogOverlay,
                -> scheme.surface
                OneNotesSystemBarMode.Default -> scheme.background
            }
            OneNotesSystemBarColors(
                statusBarColor = statusBarColor,
                navigationBarColor = scheme.background,
                useDarkStatusBarIcons = true,
                useDarkNavigationBarIcons = true,
                statusBarTransparent = mode.isEditorMode(),
            )
        }

    /**
     * 系统栏显隐的唯一决策点。
     *
     * - 专注模式（focusMode）：两栏都藏，画布占满屏幕。
     * - 编辑器全屏（EditorFullscreen）：只藏状态栏，导航栏留着。
     * - 其余（Editor / 书架等）：两栏都显示。
     *
     * 以前 AppNavigation 与画布页各写一套 hide/show，
     * 退出专注模式时 show(systemBars()) 会把「编辑器全屏」静默破坏掉；
     * 现在两处都读这个函数，行为一致。
     */
    fun visibilityFor(
        mode: OneNotesSystemBarMode,
        focusMode: Boolean,
    ): OneNotesSystemBarVisibility = when {
        focusMode -> OneNotesSystemBarVisibility(hideStatusBar = true, hideNavigationBar = true)
        mode == OneNotesSystemBarMode.EditorFullscreen ->
            OneNotesSystemBarVisibility(hideStatusBar = true, hideNavigationBar = false)
        else -> OneNotesSystemBarVisibility(hideStatusBar = false, hideNavigationBar = false)
    }

    private const val MIN_DARK_STATUS_LUMINANCE = 0.008f
    private const val MIN_DARK_ELEVATED_LUMINANCE = 0.012f
    private const val DARK_SCHEME_LUMINANCE_THRESHOLD = 0.5f
}

private val OneNotesShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val LocalOneNotesColorScheme = staticCompositionLocalOf { LightColors }

@Composable
fun OneNotesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accent: AppAccent = AppAccent.Default,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // 只有「跟随系统」才取壁纸动态色：用户自己选了颜色之后就不该再被动态取色覆盖。
    val dynamicScheme = if (accent == AppAccent.System) {
        // 版本守卫必须内联：lint 的 NewApi 只认调用点里的 SDK_INT 比较，
        // 看不穿 supportsDynamicColor(sdkInt) 这种带参函数。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            null
        }
    } else {
        null
    }
    val colorScheme = OneNotesAccentPolicy.schemeFor(
        accent = accent,
        darkTheme = darkTheme,
        dynamicScheme = dynamicScheme,
        fallback = if (darkTheme) DarkColors else LightColors,
    )
    CompositionLocalProvider(LocalOneNotesColorScheme provides colorScheme) {
        OneNotesSystemBars(OneNotesSystemBarMode.Default)
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = OneNotesShapes,
            content = content,
        )
    }
}

@Composable
internal fun OneNotesSystemBars(mode: OneNotesSystemBarMode) {
    ApplyOneNotesSystemBars(
        scheme = LocalOneNotesColorScheme.current,
        mode = mode,
    )
}

@Composable
private fun ApplyOneNotesSystemBars(
    scheme: ColorScheme,
    mode: OneNotesSystemBarMode,
) {
    val view = LocalView.current
    val systemBarColors = OneNotesSystemBarPolicy.colorsFor(
        scheme = scheme,
        mode = mode,
    )
    SideEffect {
        val activity = view.context.findComponentActivity() ?: return@SideEffect
        activity.enableEdgeToEdge(
            statusBarStyle = systemBarColors.statusBarStyle(),
            navigationBarStyle = systemBarColors.navigationBarStyle(),
        )
    }
}

private fun Color.liftToMinimumLuminance(minLuminance: Float): Color {
    if (luminance() >= minLuminance) return this
    var amount = 0.02f
    while (amount <= 0.24f) {
        val lifted = blendTowardsWhite(amount)
        if (lifted.luminance() >= minLuminance) return lifted
        amount += 0.02f
    }
    return blendTowardsWhite(0.24f)
}

private fun Color.blendTowardsWhite(amount: Float): Color =
    Color(
        red = red + (1f - red) * amount,
        green = green + (1f - green) * amount,
        blue = blue + (1f - blue) * amount,
        alpha = alpha,
    )

private fun OneNotesSystemBarColors.statusBarStyle(): SystemBarStyle {
    // 编辑器模式状态栏必须透明：不透明色带会被系统画在顶栏上面（API 26-34 直接盖住顶栏，
    // API 35+ 虽然色带透明，但时钟/电量图标照样压在顶栏文字上）。
    // 图标明暗由 light()/dark() 决定，与透明与否无关。
    val scrim = if (statusBarTransparent) Color.Transparent.toArgb() else statusBarColor.toArgb()
    return if (useDarkStatusBarIcons) {
        SystemBarStyle.light(scrim, scrim)
    } else {
        SystemBarStyle.dark(scrim)
    }
}

/**
 * 把 [OneNotesSystemBarPolicy.visibilityFor] 的决策落到窗口上。
 *
 * 颜色由 [ApplyOneNotesSystemBars] 管，显隐由这里管，两者读同一份策略，不会互相打架。
 */
internal fun applySystemBarVisibility(view: View, visibility: OneNotesSystemBarVisibility) {
    val window = view.context.findComponentActivity()?.window ?: return
    val controller = WindowCompat.getInsetsController(window, view)
    if (visibility.hideStatusBar) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
    } else {
        controller.show(WindowInsetsCompat.Type.statusBars())
    }
    if (visibility.hideNavigationBar) {
        controller.hide(WindowInsetsCompat.Type.navigationBars())
    } else {
        controller.show(WindowInsetsCompat.Type.navigationBars())
    }
}

private fun OneNotesSystemBarColors.navigationBarStyle(): SystemBarStyle =
    if (useDarkNavigationBarIcons) {
        SystemBarStyle.light(navigationBarColor.toArgb(), navigationBarColor.toArgb())
    } else {
        SystemBarStyle.dark(navigationBarColor.toArgb())
    }

private tailrec fun Context.findComponentActivity(): ComponentActivity? =
    when (this) {
        is ComponentActivity -> this
        is ContextWrapper -> baseContext.findComponentActivity()
        else -> null
    }
