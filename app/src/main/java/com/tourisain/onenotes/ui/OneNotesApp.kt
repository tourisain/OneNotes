package com.tourisain.onenotes.ui

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tourisain.onenotes.BuildConfig
import com.tourisain.onenotes.GooglePlayUpdatePrompt
import com.tourisain.onenotes.MainActivity
import com.tourisain.onenotes.R
import com.tourisain.onenotes.data.logging.AppCrashLogger
import com.tourisain.onenotes.data.settings.AppTheme
import com.tourisain.onenotes.data.update.AppSelfUpdater
import com.tourisain.onenotes.data.update.GooglePlayUpdatePromptStore
import com.tourisain.onenotes.data.update.RemoteUpdateChecker
import com.tourisain.onenotes.data.update.RemoteUpdateResult
import com.tourisain.onenotes.data.update.RemoteVersionInfo
import com.tourisain.onenotes.data.update.UpdateCheckPolicy
import com.tourisain.onenotes.findActivity
import com.tourisain.onenotes.openGooglePlayStorePage
import com.tourisain.onenotes.security.SecurityEnvironmentStatus
import com.tourisain.onenotes.ui.changelog.CheckUpdateDialog
import com.tourisain.onenotes.ui.changelog.CheckUpdateState
import com.tourisain.onenotes.ui.changelog.DownloadFailure
import com.tourisain.onenotes.ui.changelog.GooglePlayUpdateDialog
import com.tourisain.onenotes.ui.changelog.UpdateAnnouncementDialog
import com.tourisain.onenotes.ui.changelog.UpdateHistory
import com.tourisain.onenotes.ui.changelog.UpdateSeenStore
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog as AlertDialog
import com.tourisain.onenotes.ui.feedback.FeedbackFlow
import com.tourisain.onenotes.ui.i18n.LocalStrings
import com.tourisain.onenotes.ui.i18n.Strings
import com.tourisain.onenotes.ui.i18n.resolveStrings
import com.tourisain.onenotes.ui.onboarding.NewUserActionFeedback
import com.tourisain.onenotes.ui.onboarding.NewUserActionFeedbackOverlay
import com.tourisain.onenotes.ui.onboarding.NewUserActionFeedbackStore
import com.tourisain.onenotes.ui.onboarding.NewUserActionMilestone
import com.tourisain.onenotes.ui.security.SecurityBlockScreen
import com.tourisain.onenotes.ui.security.SecurityGuardHost
import com.tourisain.onenotes.ui.shell.NotesNavHost
import com.tourisain.onenotes.ui.theme.OneNotesTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DEFAULT_ICON_SPLASH_MIN_DURATION_MS = 2_304L
private const val NEW_USER_ACTION_FEEDBACK_QUEUE_LIMIT = 4

@Composable
internal fun OneNotesApp(
    onExit: () -> Unit,
    viewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appContext = remember(context) { context.applicationContext }
    val activity = remember(context) { context.findActivity() as? MainActivity }
    // rememberSaveable：Activity 重建（配置变化）后这两个标记要留着，
    // 否则开屏会被重新挂载、动画从头再播一遍。
    var splashMinimumElapsed by rememberSaveable { mutableStateOf(false) }
    // 开屏只播一次：收起之后即使偏好重载也不再回来（回来一次 = 动画从零重播一遍）。
    var splashDismissed by rememberSaveable { mutableStateOf(false) }
    var securityStatus by remember { mutableStateOf<SecurityEnvironmentStatus?>(null) }
    var securityRetryNonce by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        AppCrashLogger.recordCheckpoint(context, "OneNotesApp first composition")
        delay(DEFAULT_ICON_SPLASH_MIN_DURATION_MS)
        splashMinimumElapsed = true
    }
    SecurityGuardHost(
        retryNonce = securityRetryNonce,
        onStatusChanged = { securityStatus = it },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 开屏在「最小驻留时间到了 且 内容就绪」时收起，只收一次。
    LaunchedEffect(Unit) {
        while (!splashDismissed) {
            val status = securityStatus
            val ready = status != null &&
                (status.blocked || uiState.isPreferencesLoaded)
            if (splashMinimumElapsed && ready) {
                splashDismissed = true
            } else {
                delay(100)
            }
        }
    }
    val strings = runCatching { resolveStrings(uiState.language) }.getOrDefault(LocalStrings.current)
    var showUpdateDialog by remember { mutableStateOf(false) }
    var googlePlayUpdatePrompt by remember { mutableStateOf<GooglePlayUpdatePrompt?>(null) }
    var googlePlayUpdateChecked by rememberSaveable { mutableStateOf(false) }
    var pendingHistoryNavigation by remember { mutableStateOf(false) }
    var showCheckUpdateDialog by remember { mutableStateOf(false) }
    var checkUpdateState by remember { mutableStateOf<CheckUpdateState>(CheckUpdateState.Checking) }
    // 进行中的下载的取消入口；下载结束时置空。
    var updateDownloadCancel by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showExitDialog by remember { mutableStateOf(false) }
    var showRatingPrompt by remember { mutableStateOf(false) }
    var showFeedbackReward by remember { mutableStateOf(false) }
    var actionFeedbackQueue by remember { mutableStateOf<List<NewUserActionFeedback>>(emptyList()) }
    val requestExit = { showExitDialog = true }
    // 检查更新：官网发布清单是唯一的版本来源，它同时提供最新版本号和 CDN 上的直装包。
    // Play 安装的用户也要查 —— 这样才能知道「有新版了」，只是下载动作仍然走 Play。
    // 两种失败原因分开报，别都写成「检查网络」。
    suspend fun runUpdateCheck(): CheckUpdateState {
        return when (val result = RemoteUpdateChecker.check()) {
            is RemoteUpdateResult.Available ->
                if (result.info.versionCode <= BuildConfig.VERSION_CODE) {
                    CheckUpdateState.AlreadyLatest
                } else {
                    CheckUpdateState.UpdateAvailable(
                        remote = result.info,
                        isFromGooglePlay = RemoteUpdateChecker.isFromGooglePlay(context),
                    )
                }
            is RemoteUpdateResult.Unavailable -> when (result.reason) {
                UpdateCheckPolicy.Outcome.NetworkUnreachable -> CheckUpdateState.CheckFailed
                UpdateCheckPolicy.Outcome.NotFound,
                UpdateCheckPolicy.Outcome.ServerContractBroken,
                -> CheckUpdateState.ServerUnavailable
                UpdateCheckPolicy.Outcome.Available -> CheckUpdateState.CheckFailed
            }
        }
    }
    val performCheckUpdate: () -> Unit = {
        showCheckUpdateDialog = true
        checkUpdateState = CheckUpdateState.Checking
        scope.launch {
            checkUpdateState = runUpdateCheck()
        }
    }
    // 应用内直装：下载 → 校验 → 拉起系统安装器。
    // Android 8.0 起普通应用不能静默安装，终点是系统安装界面，用户在那里点确认。
    val downloadAndInstallUpdate: (RemoteVersionInfo) -> Unit = { remote ->
        showCheckUpdateDialog = true
        val updater = AppSelfUpdater(context)
        // 弹窗关掉时要把这次下载掐断，否则包在后台下完了还会自己弹安装器。
        updateDownloadCancel = { updater.cancel() }
        // 先切到「下载中」再开协程：不然这一帧还停在「有新版」，连点两下会下两次。
        checkUpdateState = CheckUpdateState.Downloading(0L, remote.fileSize)
        scope.launch {
            val fileName = remote.fileName.ifBlank { "OneNotes-${remote.versionName}.apk" }
            val result = updater.download(
                url = remote.downloadUrl,
                expectedSha256 = remote.sha256,
                fileName = fileName,
                // 清单给了整包大小：断点续传后按它核对，少一个字节都不装。
                expectedSize = remote.fileSize,
            ) { downloaded, total ->
                checkUpdateState = CheckUpdateState.Downloading(downloaded, total)
            }
            updateDownloadCancel = null
            when (result) {
                is AppSelfUpdater.Result.Ready -> {
                    checkUpdateState = if (!updater.canRequestInstall()) {
                        // 没装权限：先带用户去系统设置开「安装未知应用」。
                        CheckUpdateState.InstallPermissionNeeded
                    } else {
                        runCatching {
                            context.startActivity(updater.installIntent(result.file))
                        }.onFailure {
                            AppCrashLogger.recordNonFatal(context, "update.install", it)
                        }
                        CheckUpdateState.InstallLaunched
                    }
                }
                is AppSelfUpdater.Result.ChecksumMismatch ->
                    checkUpdateState = CheckUpdateState.DownloadFailed(DownloadFailure.ChecksumMismatch, remote)
                is AppSelfUpdater.Result.Failed ->
                    checkUpdateState = CheckUpdateState.DownloadFailed(DownloadFailure.Network, remote)
                // 用户中途取消：不是失败，不该报错，也不该弹安装器。弹窗已经关掉了。
                AppSelfUpdater.Result.Cancelled -> Unit
            }
        }
    }
    fun recordNewUserAction(milestone: NewUserActionMilestone) {
        if (securityStatus?.blocked == true) return
        val feedback = NewUserActionFeedbackStore.buildIfEligible(
            context = appContext,
            onboardingCompletedAt = uiState.onboardingCompletedAt,
            milestone = milestone,
            strings = strings,
        ) ?: return
        actionFeedbackQueue = (actionFeedbackQueue + feedback)
            .distinctBy { it.id }
            .take(NEW_USER_ACTION_FEEDBACK_QUEUE_LIMIT)
    }
    LaunchedEffect(securityStatus?.blocked) {
        if (securityStatus?.blocked == true) {
            showUpdateDialog = false
            googlePlayUpdatePrompt = null
            showCheckUpdateDialog = false
            showRatingPrompt = false
            showFeedbackReward = false
            showExitDialog = false
            actionFeedbackQueue = emptyList()
        }
    }
    LaunchedEffect(
        uiState.isPreferencesLoaded,
        uiState.legalAcceptedAt,
        securityStatus?.blocked,
    ) {
        if (securityStatus?.blocked != false) return@LaunchedEffect
        val readyForApp = AppStartupPolicy.readyForApp(
            isPreferencesLoaded = uiState.isPreferencesLoaded,
            legalAcceptedAt = uiState.legalAcceptedAt,
            onboardingCompletedAt = uiState.onboardingCompletedAt,
        )
        val shouldShowUpdate = runCatching {
            UpdateSeenStore.shouldShow(context, BuildConfig.VERSION_CODE)
        }.getOrDefault(false)
        if (readyForApp && shouldShowUpdate) {
            showUpdateDialog = true
        }
    }
    // 每日首次进入自动检查更新：每天最多一次，查到新版本才提示，
    // 已是最新或检查失败都静默（不打扰）。
    LaunchedEffect(
        uiState.isPreferencesLoaded,
        uiState.legalAcceptedAt,
        securityStatus?.blocked,
    ) {
        if (securityStatus?.blocked != false) return@LaunchedEffect
        val readyForApp = AppStartupPolicy.readyForApp(
            isPreferencesLoaded = uiState.isPreferencesLoaded,
            legalAcceptedAt = uiState.legalAcceptedAt,
            onboardingCompletedAt = uiState.onboardingCompletedAt,
        )
        if (!readyForApp) return@LaunchedEffect
        val today = java.time.LocalDate.now()
        val shouldCheck = runCatching {
            viewModel.runDailyAutoUpdateCheck(today)
        }.getOrDefault(false)
        if (!shouldCheck) return@LaunchedEffect
        val state = runUpdateCheck()
        // 只有真发现有新版才提示；其余（已是最新 / 没网 / 服务不可用）静默跳过。
        if (state is CheckUpdateState.UpdateAvailable) {
            checkUpdateState = state
            showCheckUpdateDialog = true
        }
    }
    LaunchedEffect(
        uiState.isPreferencesLoaded,
        uiState.legalAcceptedAt,
        securityStatus?.blocked,
        googlePlayUpdateChecked,
    ) {
        if (googlePlayUpdateChecked || securityStatus?.blocked != false) return@LaunchedEffect
        val readyForApp = AppStartupPolicy.readyForApp(
            isPreferencesLoaded = uiState.isPreferencesLoaded,
            legalAcceptedAt = uiState.legalAcceptedAt,
            onboardingCompletedAt = uiState.onboardingCompletedAt,
        )
        if (!readyForApp) return@LaunchedEffect
        googlePlayUpdateChecked = true
        activity?.checkGooglePlayUpdate(
            onAvailable = { prompt ->
                if (GooglePlayUpdatePromptStore.shouldPrompt(appContext, prompt.availableVersionCode)) {
                    AppCrashLogger.recordAction(appContext, "google_play_update.available:${prompt.availableVersionCode}")
                    googlePlayUpdatePrompt = prompt
                }
            },
            onFailure = { throwable ->
                AppCrashLogger.recordNonFatal(appContext, "google-play-update-check", throwable)
            }
        )
    }
    val resolvedTheme = uiState.theme
    OneNotesTheme(
        darkTheme = when (resolvedTheme) {
            AppTheme.Dark -> true
            AppTheme.Light -> false
            AppTheme.System -> isSystemInDarkTheme()
        },
        accent = uiState.accent,
    ) {
        CompositionLocalProvider(LocalStrings provides strings) {
            // 开屏只挂一个实例、只播一次：收起后由 splashDismissed 锁住，
            // 偏好重载也不会把它挂回来（挂回来 = 动画从零重播）。
            val showSplash = !splashDismissed
            when {
                showSplash -> {
                    DefaultIconSplashScreen()
                }
                securityStatus?.blocked == true -> {
                    BackHandler { onExit() }
                    SecurityBlockScreen(
                        status = securityStatus ?: SecurityEnvironmentStatus(),
                        onRetry = { securityRetryNonce += 1 },
                        onExit = onExit,
                    )
                }
                uiState.legalAcceptedAt <= 0L -> {
                    BackHandler { requestExit() }
                    LegalConsentDialog(
                        onAgree = viewModel::acceptLegalAgreement,
                        onExit = requestExit,
                    )
                }
                else -> {
                    // 引导页已删除：onboarding_completed_at 的语义从「引导页已完成」变成「首次启动已完成」，
                    // 首次进入主界面时写一次。它是 14 天新用户反馈窗口的总闸
                    // （NewUserActionFeedbackStore），不写整套里程碑反馈就变死代码。
                    LaunchedEffect(uiState.onboardingCompletedAt) {
                        if (uiState.onboardingCompletedAt <= 0L) viewModel.completeOnboarding()
                    }
                    Box(Modifier.fillMaxSize()) {
                        NotesNavHost(
                            onExit = requestExit,
                            openUpdateHistorySignal = pendingHistoryNavigation,
                            onUpdateHistorySignalConsumed = { pendingHistoryNavigation = false },
                            onNewUserActionCompleted = ::recordNewUserAction,
                            onCheckUpdate = performCheckUpdate,
                            onOpenFeedback = { showFeedbackReward = true },
                            onRateApp = { showRatingPrompt = true },
                        )
                        actionFeedbackQueue.firstOrNull()?.let { feedback ->
                            if (!showUpdateDialog && googlePlayUpdatePrompt == null && !showExitDialog && !showRatingPrompt && !showCheckUpdateDialog) {
                                NewUserActionFeedbackOverlay(
                                    feedback = feedback,
                                    onFinished = {
                                        actionFeedbackQueue = actionFeedbackQueue.drop(1)
                                    },
                                )
                            }
                        }
                    }
                }
            }
            if (securityStatus?.blocked != true && showUpdateDialog) {
                UpdateAnnouncementDialog(
                    entry = UpdateHistory.latest,
                    onDismiss = {
                        runCatching { UpdateSeenStore.markSeen(context, BuildConfig.VERSION_CODE) }
                        showUpdateDialog = false
                    },
                    onViewHistory = {
                        runCatching { UpdateSeenStore.markSeen(context, BuildConfig.VERSION_CODE) }
                        showUpdateDialog = false
                        pendingHistoryNavigation = true
                    },
                )
            }
            googlePlayUpdatePrompt?.let { prompt ->
                if (securityStatus?.blocked != true && !showUpdateDialog && !showExitDialog && !showRatingPrompt && !showFeedbackReward && !showCheckUpdateDialog) {
                    GooglePlayUpdateDialog(
                        availableVersionCode = prompt.availableVersionCode,
                        onUpdateNow = {
                            GooglePlayUpdatePromptStore.snooze(appContext, prompt.availableVersionCode)
                            AppCrashLogger.recordAction(appContext, "google_play_update.open:${prompt.availableVersionCode}")
                            googlePlayUpdatePrompt = null
                            val started = activity?.startGooglePlayUpdate(prompt) == true
                            if (!started && !openGooglePlayStorePage(context)) {
                                Toast.makeText(context, strings.googlePlayUpdateOpenFailed, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onLater = {
                            GooglePlayUpdatePromptStore.snooze(appContext, prompt.availableVersionCode)
                            AppCrashLogger.recordAction(appContext, "google_play_update.later:${prompt.availableVersionCode}")
                            googlePlayUpdatePrompt = null
                        },
                    )
                }
            }
            if (securityStatus?.blocked != true && showExitDialog) {
                ExitConfirmDialog(
                    onConfirm = onExit,
                    onDismiss = { showExitDialog = false },
                )
            }
            FeedbackFlow(
                ratingPromptVisible = securityStatus?.blocked != true && showRatingPrompt,
                feedbackRewardVisible = securityStatus?.blocked != true && showFeedbackReward,
                deviceId = uiState.localDeviceId.ifBlank { "N/A" },
                onRatingPromptHandled = { showRatingPrompt = false },
                onFeedbackRewardHandled = { showFeedbackReward = false },
            )
            if (securityStatus?.blocked != true && showCheckUpdateDialog) {
                CheckUpdateDialog(
                    state = checkUpdateState,
                    onDownload = downloadAndInstallUpdate,
                    onDismiss = {
                        // 下载中关掉弹窗 = 中断下载，不然包下完了还会自己弹安装器。
                        updateDownloadCancel?.invoke()
                        updateDownloadCancel = null
                        showCheckUpdateDialog = false
                    },
                    onRetry = {
                        checkUpdateState = CheckUpdateState.Checking
                        scope.launch {
                            checkUpdateState = runUpdateCheck()
                        }
                    },
                )
            }
        }
    }
}
@Composable
internal fun LegalConsentDialog(
    onAgree: () -> Unit,
    onExit: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = {},
        title = { Text(strings.legalConsentTitle) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(strings.legalConsentIntro, style = MaterialTheme.typography.bodyMedium)
                Text(strings.privacyPolicy, style = MaterialTheme.typography.titleSmall)
                Text(strings.privacyPolicyText, style = MaterialTheme.typography.bodySmall)
                Text(strings.userAgreement, style = MaterialTheme.typography.titleSmall)
                Text(strings.userAgreementText, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = onAgree) {
                Text(strings.agreeAndContinue)
            }
        },
        dismissButton = {
            TextButton(onClick = onExit) {
                Text(strings.exitApp)
            }
        },
    )
}
@Composable
internal fun ExitConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.exitConfirmTitle) },
        text = { Text(strings.exitConfirmMessage) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(strings.exitApp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )
}
@Composable
internal fun DefaultIconSplashScreen() {
    // 「图标怎么出来」：奶油纸面铺满全屏（不画图标方框），手写字标从左到右写出来，笔尖跟着走，写完收笔落定。
    // 墨迹在 fg 矢量（108 viewport，group 0.72 缩放后）里的真实范围：主路径 #191610 占 viewport x[22.94..83.71]。
    // 揭开窗口和笔尖位置用同一个算式：窗口右缘 = 正在写的那一点 = 字标末端，起笔落笔两头零空转。
    val inkStart = 22.94f / 108f
    val inkEnd = 83.71f / 108f
    val penY = 0.545f
    val inkReveal = remember { Animatable(0f) }
    val tipAlpha = remember { Animatable(1f) }
    val tipScale = remember { Animatable(1f) }
    val settle = remember { Animatable(0.96f) }
    val land = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        launch {
            settle.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
            )
        }
        delay(200)
        inkReveal.animateTo(1f, tween(1200, easing = FastOutSlowInEasing))
        launch { tipAlpha.animateTo(0f, tween(320)) }
        tipScale.animateTo(0f, tween(320))
        land.animateTo(1.02f, tween(160))
        // 全程确定性 tween：200+1200+320+160+360=2240ms < 开屏最小 2304ms，动画一定完整播完。
        land.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
    }
    Surface(Modifier.fillMaxSize(), color = Color(0xFFF7F1E0)) {
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            // 图标放大一倍（164dp → 328dp）；窄屏放不下时按屏宽收一收，别被裁掉。
            val iconSize = minOf(328.dp, maxWidth * 0.92f)
            Box(
                Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        scaleX = settle.value * land.value
                        scaleY = settle.value * land.value
                    },
            ) {
                // 「写出来」：按墨迹真实宽度裁剪，左缘是起笔，右缘往落笔走；被裁掉的就是还没写到的。
                // 窗口宽度直接由方框像素宽算出来（不再走 fillMaxWidth(fraction) 的约束换算，
                // 那条路算出来的窗口比字标短，后半截字母会被切掉）。
                Box(
                    Modifier.drawWithContent {
                        val start = size.width * inkStart
                        val reveal = size.width * (inkEnd - inkStart) * inkReveal.value
                        clipRect(left = start, right = start + reveal) {
                            this@drawWithContent.drawContent()
                        }
                    },
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_fg),
                        contentDescription = null,
                        // requiredSize：图标必须按方框原尺寸绘制，父约束再宽也不能把它压扁。
                        modifier = Modifier.requiredSize(iconSize),
                    )
                }
                // 笔尖：和窗口右缘同一个算式，永远贴在正在写的那一点上，写完收笔。
                Canvas(Modifier.matchParentSize()) {
                    drawCircle(
                        color = Color(0xFF191610),
                        radius = 4.8.dp.toPx() * tipScale.value,
                        center = Offset(
                            size.width * inkStart + size.width * (inkEnd - inkStart) * inkReveal.value,
                            size.height * penY,
                        ),
                        alpha = tipAlpha.value,
                    )
                }
            }
        }
    }
}
