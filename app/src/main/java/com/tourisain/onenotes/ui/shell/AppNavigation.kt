package com.tourisain.onenotes.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import com.tourisain.onenotes.data.logging.AppCrashLogger
import com.tourisain.onenotes.ui.Routes
import com.tourisain.onenotes.ui.assets.MaterialCenterContent
import com.tourisain.onenotes.ui.assets.MaterialCenterScreen
import com.tourisain.onenotes.ui.assets.MaterialCenterViewModel
import com.tourisain.onenotes.ui.changelog.UpdateHistoryScreen
import com.tourisain.onenotes.ui.onboarding.NewUserActionMilestone
import com.tourisain.onenotes.ui.notes.FAVORITES_LIST_ID
import com.tourisain.onenotes.ui.notes.NotebookDetailScreen
import com.tourisain.onenotes.ui.paint.PaintCanvasScreen
import com.tourisain.onenotes.ui.paint.PaintWorkspaceScreen
import com.tourisain.onenotes.ui.reference.ReferenceCenterContent
import com.tourisain.onenotes.ui.reference.ReferenceCenterScreen
import com.tourisain.onenotes.ui.reference.ReferenceCenterViewModel
import com.tourisain.onenotes.ui.reference.ReferenceImportResult
import com.tourisain.onenotes.ui.settings.SettingsScreen
import com.tourisain.onenotes.ui.theme.OneNotesSystemBarMode
import com.tourisain.onenotes.ui.theme.OneNotesSystemBarPolicy
import com.tourisain.onenotes.ui.theme.OneNotesSystemBars
import com.tourisain.onenotes.ui.theme.applySystemBarVisibility
import kotlinx.coroutines.launch

@Composable
internal fun NotesNavHost(
    onExit: () -> Unit,
    openUpdateHistorySignal: Boolean,
    onUpdateHistorySignalConsumed: () -> Unit,
    onNewUserActionCompleted: (NewUserActionMilestone) -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenFeedback: () -> Unit,
    onRateApp: () -> Unit,
    navController: NavHostController = rememberNavController(),
) {
    val context = LocalContext.current
    val view = LocalView.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentDestination = AppNavigationPolicy.destinationForRoute(currentRoute)
    val isTopLevel = currentDestination != null

    val systemBarMode = AppNavigationPolicy.systemBarModeForRoute(currentRoute)
    OneNotesSystemBars(systemBarMode)
    LaunchedEffect(currentRoute) {
        currentRoute?.let { route -> AppCrashLogger.recordPage(context, route) }
    }
    DisposableEffect(currentRoute, view) {
        // 显隐决策统一走 OneNotesSystemBarPolicy。
        applySystemBarVisibility(
            view,
            OneNotesSystemBarPolicy.visibilityFor(systemBarMode, focusMode = false),
        )
        onDispose {
            // 离开当前页面时把系统栏放回来，别把上一屏的隐藏状态带到下一屏。
            applySystemBarVisibility(
                view,
                OneNotesSystemBarPolicy.visibilityFor(
                    OneNotesSystemBarMode.Default,
                    focusMode = false,
                ),
            )
        }
    }

    // 一级目的地之间是「标签」关系：切走再切回要保留各自的滚动位置与输入。
    fun selectDestination(destination: AppDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // 起点固定在绘画世界：它是应用首页（画作列表 + 笔记库入口）。
    val startDestination = Routes.Paint

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showAbout by remember { mutableStateOf(false) }

    BackHandler(enabled = isTopLevel) {
        when {
            // 抽屉开着时返回键先关抽屉。material3 1.3.1 的抽屉自己用 PredictiveBackHandler
            // 接管返回键，但 API 33 以下那条路径不一定生效，这里再兜一层，
            // 保证返回键永远不会变成「退出应用」。
            // 用 targetValue（用户请求的逻辑状态）而不是 isOpen（动画当前值）。
            drawerState.targetValue == DrawerValue.Open -> scope.launch { drawerState.close() }
            // 首页（绘画世界）是「根」：再按一次返回就是退出应用。
            currentDestination == AppDestination.Paint -> {
                AppCrashLogger.recordAction(context, "home.back_exit_requested")
                onExit()
            }
            else -> selectDestination(AppDestination.Paint)
        }
    }

    LaunchedEffect(openUpdateHistorySignal) {
        if (openUpdateHistorySignal) {
            AppCrashLogger.recordAction(context, "update_dialog.view_history")
            navController.navigate(Routes.UpdateHistory) {
                launchSingleTop = true
            }
            onUpdateHistorySignalConsumed()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = isTopLevel,
        drawerContent = {
            ModalDrawerSheet {
                AppDrawerContent(
                    current = currentDestination ?: AppDestination.Paint,
                    onDestination = { destination ->
                        scope.launch { drawerState.close() }
                        selectDestination(destination)
                    },
                    onUpdateHistory = {
                        scope.launch { drawerState.close() }
                        navController.navigate(Routes.UpdateHistory)
                    },
                    onCheckUpdate = {
                        scope.launch { drawerState.close() }
                        onCheckUpdate()
                    },
                    onAbout = {
                        scope.launch { drawerState.close() }
                        showAbout = true
                    },
                    onFeedback = {
                        scope.launch { drawerState.close() }
                        onOpenFeedback()
                    },
                )
            }
        },
    ) {
        NavHost(navController = navController, startDestination = startDestination) {
            // 绘画世界是独立世界：没有笔记世界的顶栏，抽屉按钮浮在页面左下角。
            composable(Routes.Paint) {
                // 当前色卡（素材中心选的）—— 画布上的颜色块跟着它换。
                val materialViewModel: MaterialCenterViewModel = hiltViewModel()
                val materialState by materialViewModel.uiState.collectAsStateWithLifecycle()
                val brushColors by materialViewModel.brushColors.collectAsStateWithLifecycle()
                PaintWorkspaceScreen(
                    viewModel = hiltViewModel(),
                    // 首页上的「笔记库」零件用笔记库自己的 ViewModel（新建 / 改名 / 删除都在里面）。
                    libraryViewModel = hiltViewModel(),
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onOpenCanvas = { paintId ->
                        AppCrashLogger.recordAction(context, "paint.open_canvas:${paintId.take(8)}")
                        navController.navigate(Routes.paintCanvas(paintId)) {
                            launchSingleTop = false
                        }
                    },
                    // 点一个笔记库 = 进这个库的内页。
                    onOpenNotebook = { notebookId ->
                        AppCrashLogger.recordAction(context, "paint.open_notebook:${notebookId.take(8)}")
                        navController.navigate(Routes.paintNotebook(notebookId)) {
                            launchSingleTop = false
                        }
                    },
                    // 未归类的画作也进它自己一处（空库 id = 没进任何库）。
                    onOpenUnfiled = {
                        AppCrashLogger.recordAction(context, "paint.open_unfiled")
                        navController.navigate(Routes.PaintUnfiled) {
                            launchSingleTop = false
                        }
                    },
                    // 三个中心：素材中心、资料中心、收藏中心各有一个页面。
                    onOpenMaterialCenter = {
                        AppCrashLogger.recordAction(context, "paint.open_material_center")
                        navController.navigate(Routes.MaterialCenter) {
                            launchSingleTop = false
                        }
                    },
                    onOpenReferenceCenter = {
                        AppCrashLogger.recordAction(context, "paint.open_reference_center")
                        navController.navigate(Routes.ReferenceCenter) {
                            launchSingleTop = false
                        }
                    },
                    onOpenFavorites = {
                        AppCrashLogger.recordAction(context, "paint.open_favorites")
                        navController.navigate(Routes.PaintFavorites) {
                            launchSingleTop = false
                        }
                    },
                    // 宽屏：右栏直接把画布嵌进来（不用再跳路由）。
                    // 每幅画一个 ViewModel —— 换画时画布状态不串（PaintCanvasViewModel 一份实例只认一幅画）。
                    canvasPane = { paintId, canvasBack ->
                        PaintCanvasScreen(
                            paintId = paintId,
                            viewModel = hiltViewModel(key = "paint-canvas-$paintId"),
                            onBack = canvasBack,
                            brushColors = brushColors,
                            templateId = materialState.templateId,
                        )
                    },
                )
            }
            composable(
                route = Routes.PaintCanvas,
                arguments = listOf(navArgument("paintId") { type = NavType.StringType }),
            ) { entry ->
                // 当前色卡（素材中心选的）—— 画布上的颜色块跟着它换。
                val materialViewModel: MaterialCenterViewModel = hiltViewModel()
                val materialState by materialViewModel.uiState.collectAsStateWithLifecycle()
                val brushColors by materialViewModel.brushColors.collectAsStateWithLifecycle()
                PaintCanvasScreen(
                    paintId = entry.arguments?.getString("paintId").orEmpty(),
                    viewModel = hiltViewModel(),
                    onBack = {
                        AppCrashLogger.recordAction(context, "paint.canvas_back")
                        navController.popBackStack()
                    },
                    brushColors = brushColors,
                    templateId = materialState.templateId,
                )
            }
            composable(Routes.PaintUnfiled) {
                NotebookDetailScreen(
                    // 空库 id = 未归类：画作还没进任何笔记本。
                    notebookId = "",
                    viewModel = hiltViewModel(),
                    onBack = {
                        AppCrashLogger.recordAction(context, "paint.unfiled_back")
                        navController.popBackStack()
                    },
                    onOpenCanvas = { paintId ->
                        AppCrashLogger.recordAction(context, "paint.unfiled_open_canvas:${paintId.take(8)}")
                        navController.navigate(Routes.paintCanvas(paintId)) {
                            launchSingleTop = false
                        }
                    },
                )
            }
            composable(Routes.PaintFavorites) {
                NotebookDetailScreen(
                    // 收藏中心复用库内页：伪库 id，列表换成收藏的画作。
                    notebookId = FAVORITES_LIST_ID,
                    viewModel = hiltViewModel(),
                    onBack = {
                        AppCrashLogger.recordAction(context, "paint.favorites_back")
                        navController.popBackStack()
                    },
                    onOpenCanvas = { paintId ->
                        AppCrashLogger.recordAction(context, "paint.favorites_open_canvas:${paintId.take(8)}")
                        navController.navigate(Routes.paintCanvas(paintId)) {
                            launchSingleTop = false
                        }
                    },
                )
            }
            composable(
                route = Routes.PaintNotebook,
                arguments = listOf(navArgument("notebookId") { type = NavType.StringType }),
            ) { entry ->
                NotebookDetailScreen(
                    notebookId = entry.arguments?.getString("notebookId").orEmpty(),
                    viewModel = hiltViewModel(),
                    onBack = {
                        AppCrashLogger.recordAction(context, "paint.notebook_back")
                        navController.popBackStack()
                    },
                    onOpenCanvas = { paintId ->
                        AppCrashLogger.recordAction(context, "paint.notebook_open_canvas:${paintId.take(8)}")
                        navController.navigate(Routes.paintCanvas(paintId)) {
                            launchSingleTop = false
                        }
                    },
                )
            }
            composable(Routes.UpdateHistory) {
                UpdateHistoryScreen(
                    onBack = {
                        AppCrashLogger.recordAction(context, "update_history.back")
                        navController.popBackStack()
                    },
                )
            }
            composable(Routes.MaterialCenter) {
                val materialViewModel: MaterialCenterViewModel = hiltViewModel()
                val materialState by materialViewModel.uiState.collectAsStateWithLifecycle()
                MaterialCenterScreen(
                    onBack = {
                        AppCrashLogger.recordAction(context, "paint.material_center_back")
                        navController.popBackStack()
                    },
                    // 笔盒：选中一组三支的笔，画布上第一次点「笔」就用它。
                    selectedBrushGroupId = materialState.brushGroupId,
                    onApplyBrushGroup = { id -> materialViewModel.applyBrushGroup(id) },
                ) {
                    MaterialCenterContent(
                        selectedTemplateId = materialState.templateId,
                        selectedPaletteId = materialState.paletteId,
                        selectedFontId = materialState.fontId,
                        selectedBrushGroupId = materialState.brushGroupId,
                        onApplyTemplate = { id -> materialViewModel.applyTemplate(id) },
                        onApplyPalette = { id -> materialViewModel.applyPalette(id) },
                        onApplyFont = { id -> materialViewModel.applyFont(id) },
                        onApplyBrushGroup = { id -> materialViewModel.applyBrushGroup(id) },
                    )
                }
            }
            composable(Routes.ReferenceCenter) {
                val referenceViewModel: ReferenceCenterViewModel = hiltViewModel()
                val referenceStates by referenceViewModel.states.collectAsStateWithLifecycle()
                ReferenceCenterScreen(
                    onBack = {
                        AppCrashLogger.recordAction(context, "paint.reference_center_back")
                        navController.popBackStack()
                    },
                ) {
                    ReferenceCenterContent(
                        states = referenceStates,
                        onDownload = { item -> referenceViewModel.download(item) },
                        onImport = { item ->
                            // 导入成笔记：先得有下载好的真题。
                            AppCrashLogger.recordAction(context, "paint.reference_import:${item.id}")
                            scope.launch {
                                // 失败的原因由 ViewModel 记到卡片上（用户看得见），这里只管成功时跳过去。
                                val result = referenceViewModel.importAsPainting(item)
                                if (result is ReferenceImportResult.Success) {
                                    navController.navigate(Routes.paintCanvas(result.paintingId)) {
                                        launchSingleTop = false
                                    }
                                }
                            }
                        },                    )
                }
            }
            composable(Routes.Settings) {
                SettingsScreen(
                    viewModel = hiltViewModel(),
                    onRateApp = onRateApp,
                )
            }
        }

        if (showAbout) {
            AboutDialog(onDismiss = { showAbout = false })
        }
    }
}
