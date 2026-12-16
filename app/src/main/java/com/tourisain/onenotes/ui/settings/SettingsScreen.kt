package com.tourisain.onenotes.ui.settings

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tourisain.onenotes.data.logging.AppCrashLogger
import com.tourisain.onenotes.data.logging.DiagnosticSummary
import com.tourisain.onenotes.data.security.BackupPasswordPolicy
import com.tourisain.onenotes.data.settings.LocalAccountValidator
import com.tourisain.onenotes.data.settings.AppAccent
import com.tourisain.onenotes.data.settings.AppLanguage
import com.tourisain.onenotes.data.settings.AppTheme
import com.tourisain.onenotes.data.sync.WebDavProvider
import com.tourisain.onenotes.data.sync.WebDavSyncFailure
import com.tourisain.onenotes.data.sync.providerForUrl
import com.tourisain.onenotes.data.sync.suggestedUrl
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog as AlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings
import com.tourisain.onenotes.ui.i18n.Strings
import com.tourisain.onenotes.ui.theme.OneNotesAccentPolicy
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onRateApp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showBackupPasswordDialog by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
    var showUserAgreementDialog by remember { mutableStateOf(false) }
    var showWidgetSizeDialog by remember { mutableStateOf(false) }
    var showWebDavDialog by remember { mutableStateOf(false) }
    var showAllLanguages by remember { mutableStateOf(false) }
    var pendingBackupPassword by remember { mutableStateOf("") }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var restoringBackup by remember { mutableStateOf(false) }
    var localAccountName by remember { mutableStateOf(uiState.localAccountName) }
    var localAccountEmail by remember { mutableStateOf(uiState.localAccountEmail) }
    var webDavUrl by remember { mutableStateOf(uiState.webDavUrl) }
    var webDavUsername by remember { mutableStateOf(uiState.webDavUsername) }
    var webDavPassword by remember { mutableStateOf(uiState.webDavPassword) }
    var webDavSyncPassword by remember { mutableStateOf(uiState.webDavSyncPassword) }
    var webDavProvider by remember { mutableStateOf(WebDavProvider.Custom) }
    var webDavUrlTouched by remember { mutableStateOf(false) }
    var nextcloudHost by remember { mutableStateOf("") }
    var nextcloudUser by remember { mutableStateOf("") }
    var webDavTesting by remember { mutableStateOf(false) }
    var diagnosticSummary by remember { mutableStateOf<DiagnosticSummary?>(null) }
    val isEditingAccountName = localAccountName.isNotBlank()
    val isEditingAccountEmail = localAccountEmail.isNotBlank()
    val isLocalAccountNameValid = LocalAccountValidator.isValidName(localAccountName)
    val isLocalAccountEmailValid = LocalAccountValidator.isValidEmail(localAccountEmail)
    val isEditedLocalAccountValid = isLocalAccountNameValid && isLocalAccountEmailValid
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val useTabletLayout = configuration.screenWidthDp >= SETTINGS_TABLET_MIN_WIDTH_DP ||
        (isLandscape && configuration.screenWidthDp >= SETTINGS_LANDSCAPE_MIN_WIDTH_DP)
    val settingsContentMaxWidth = adaptiveSettingsContentMaxWidth(configuration.screenWidthDp, useTabletLayout)
    LaunchedEffect(uiState.webDavUrl, uiState.webDavUsername, uiState.webDavPassword, uiState.webDavSyncPassword) {
        webDavUrl = uiState.webDavUrl
        webDavUsername = uiState.webDavUsername
        webDavPassword = uiState.webDavPassword
        webDavSyncPassword = uiState.webDavSyncPassword
    }
    LaunchedEffect(uiState.localAccountName, uiState.localAccountEmail) {
        localAccountName = uiState.localAccountName
        localAccountEmail = uiState.localAccountEmail
    }
    LaunchedEffect(Unit) {
        diagnosticSummary = withContext(Dispatchers.IO) {
            AppCrashLogger.readDiagnosticSummary(context)
        }
    }
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) {
            pendingBackupPassword = ""
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            runCatching {
                // 备份**没有大小上限** —— 直接往目标流里流式写，别在内存里拼一整份。
                val output = context.contentResolver.openOutputStream(uri)
                    ?: error("Unable to open backup destination.")
                output.use { viewModel.exportBackupTo(pendingBackupPassword, it) }
            }.onSuccess { backup ->
                // 备份放不下的图片有几张 —— 得告诉用户，不能悄悄少几张图。
                snackbarHostState.showSnackbar(
                    if (backup.skippedImages > 0) {
                        "${strings.backupCreated} · ${backup.skippedImages} ${strings.backupImagesLeftOut}"
                    } else {
                        strings.backupCreated
                    },
                )
            }.onFailure {
                snackbarHostState.showSnackbar(strings.backupFailed)
            }.also {
                pendingBackupPassword = ""
            }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // 只记住文件在哪 —— **别在这里读**：备份可能很大，密码确认之后再开流。
        pendingRestoreUri = uri
    }
    val diagnosticLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.writeText(uri, AppCrashLogger.exportDiagnosticText(context))
                }
            }.onSuccess {
                snackbarHostState.showSnackbar(strings.diagnosticLogExported)
            }.onFailure {
                snackbarHostState.showSnackbar(strings.diagnosticLogExportFailed)
            }
        }
    }
    fun saveWebDavSettings() {
        viewModel.setWebDavSettings(webDavUrl, webDavUsername, webDavPassword, webDavSyncPassword)
        scope.launch { snackbarHostState.showSnackbar(strings.webDavSaved) }
    }
    // 服务商预设**只预填地址**：不碰密码，也不覆盖用户自己手填的地址（手填优先）。
    fun applySuggestedWebDavUrl() {
        if (webDavUrlTouched) return
        val suggested = suggestedUrl(webDavProvider, nextcloudHost, nextcloudUser)
        if (suggested.isNotBlank()) webDavUrl = suggested
    }
    fun selectWebDavProvider(provider: WebDavProvider) {
        webDavProvider = provider
        if (provider == WebDavProvider.Nextcloud && nextcloudUser.isBlank()) {
            nextcloudUser = webDavUsername
        }
        applySuggestedWebDavUrl()
    }
    fun syncWebDavNow() {
        viewModel.syncWebDav { success, detail, failure ->
            scope.launch {
                snackbarHostState.showSnackbar(
                    if (success) {
                        strings.webDavSynced.formatSafely(detail)
                    } else {
                        // 只显示分类后的原因，不显示原始异常（它可能带地址，地址里可能带密码）。
                        "${strings.webDavSyncFailed}: " +
                            webDavFailureMessage(strings, failure ?: WebDavSyncFailure.Unknown)
                    },
                )
            }
        }
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                title = { Text(strings.settings) },
                // 侧边栏按钮只在首页有（浮在左下角）。设置页靠系统返回键回首页。
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = settingsContentMaxWidth)
                    .verticalScroll(rememberScrollState())
                    .padding(if (useTabletLayout) 24.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = strings.language,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LanguageChip(
                        label = strings.followSystem,
                        selected = uiState.language == AppLanguage.System,
                        onClick = { viewModel.setLanguage(AppLanguage.System) },
                    )
                    LanguageChip(
                        label = strings.chinese,
                        selected = uiState.language == AppLanguage.Chinese,
                        onClick = { viewModel.setLanguage(AppLanguage.Chinese) },
                    )
                    LanguageChip(
                        label = strings.english,
                        selected = uiState.language == AppLanguage.English,
                        onClick = { viewModel.setLanguage(AppLanguage.English) },
                    )
                    if (showAllLanguages) {
                        LanguageChip(
                            label = strings.french,
                            selected = uiState.language == AppLanguage.French,
                            onClick = { viewModel.setLanguage(AppLanguage.French) },
                        )
                        LanguageChip(
                            label = strings.german,
                            selected = uiState.language == AppLanguage.German,
                            onClick = { viewModel.setLanguage(AppLanguage.German) },
                        )
                        LanguageChip(
                            label = strings.spanish,
                            selected = uiState.language == AppLanguage.Spanish,
                            onClick = { viewModel.setLanguage(AppLanguage.Spanish) },
                        )
                        LanguageChip(
                            label = strings.hindi,
                            selected = uiState.language == AppLanguage.Hindi,
                            onClick = { viewModel.setLanguage(AppLanguage.Hindi) },
                        )
                        LanguageChip(
                            label = strings.arabic,
                            selected = uiState.language == AppLanguage.Arabic,
                            onClick = { viewModel.setLanguage(AppLanguage.Arabic) },
                        )
                        LanguageChip(
                            label = strings.portuguese,
                            selected = uiState.language == AppLanguage.Portuguese,
                            onClick = { viewModel.setLanguage(AppLanguage.Portuguese) },
                        )
                        LanguageChip(
                            label = strings.japanese,
                            selected = uiState.language == AppLanguage.Japanese,
                            onClick = { viewModel.setLanguage(AppLanguage.Japanese) },
                        )
                    }
                    TextButton(onClick = { showAllLanguages = !showAllLanguages }) {
                        Text(if (showAllLanguages) strings.collapseLanguages else strings.expandLanguages)
                    }
                }

                Text(
                    text = strings.theme,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LanguageChip(
                        label = strings.themeSystem,
                        selected = uiState.theme == AppTheme.System,
                        onClick = { viewModel.setTheme(AppTheme.System) },
                    )
                    LanguageChip(
                        label = strings.themeLight,
                        selected = uiState.theme == AppTheme.Light,
                        onClick = { viewModel.setTheme(AppTheme.Light) },
                    )
                    LanguageChip(
                        label = strings.themeDark,
                        selected = uiState.theme == AppTheme.Dark,
                        onClick = { viewModel.setTheme(AppTheme.Dark) },
                    )
                }

                Text(
                    text = strings.appColor,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                AppAccentPalette(
                    selected = uiState.accent,
                    darkTheme = when (uiState.theme) {
                        AppTheme.Dark -> true
                        AppTheme.Light -> false
                        AppTheme.System -> isSystemInDarkTheme()
                    },
                    onSelect = viewModel::setAccent,
                )

                Text(
                    text = strings.handwriting,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                SettingsSwitchRow(
                    title = strings.stylusMode,
                    description = strings.stylusModeDescription,
                    checked = uiState.stylusModeEnabled,
                    onCheckedChange = viewModel::setStylusModeEnabled,
                )

            Text(
                text = strings.localAccount,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (uiState.localAccountName.isNotBlank() || uiState.localAccountEmail.isNotBlank()) {
                Text(
                    text = listOf(uiState.localAccountName, uiState.localAccountEmail)
                        .filter { it.isNotBlank() }
                        .joinToString(" / "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = localAccountName,
                onValueChange = { localAccountName = it.take(96) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = isEditingAccountName && !isLocalAccountNameValid,
                label = { Text(strings.accountName) },
                supportingText = {
                    if (isEditingAccountName && !isLocalAccountNameValid) {
                        Text(strings.invalidAccountName)
                    }
                },
            )
            OutlinedTextField(
                value = localAccountEmail,
                onValueChange = { localAccountEmail = it.take(96) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = isEditingAccountEmail && !isLocalAccountEmailValid,
                label = { Text(strings.email) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                supportingText = {
                    if (isEditingAccountEmail && !isLocalAccountEmailValid) {
                        Text(strings.invalidAccountEmail)
                    }
                },
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        viewModel.setLocalAccount(localAccountName, localAccountEmail)
                        scope.launch { snackbarHostState.showSnackbar(strings.localAccountSaved) }
                    },
                    enabled = isEditedLocalAccountValid,
                ) {
                    Text(strings.saveAccount)
                }
                Text(
                    text = if (uiState.localDeviceId.isBlank()) {
                        strings.deviceIdPending
                    } else {
                        "${strings.deviceId}: ${uiState.localDeviceId}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            Text(
                text = strings.backupAndRestore,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { showBackupPasswordDialog = true },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(strings.backup)
                }
                Button(
                    onClick = {
                        restoreLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(strings.restoreBackup)
                }
                Button(
                    onClick = {
                        webDavProvider = providerForUrl(webDavUrl)
                        webDavUrlTouched = false
                        nextcloudHost = ""
                        nextcloudUser = ""
                        showWebDavDialog = true
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(strings.webDavSync)
                }
            }

            Text(
                text = strings.diagnosticLogs,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = strings.diagnosticLogsDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            diagnosticSummary?.let { summary ->
                val severity = DiagnosticSummaryPolicy.severity(summary.crashCount)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = strings.diagnosticCrashCount,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (summary.crashCount == 0) {
                                strings.diagnosticNoCrash
                            } else {
                                summary.crashCount.toString()
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = when (severity) {
                                DiagnosticSeverity.Ok -> MaterialTheme.colorScheme.onSurface
                                DiagnosticSeverity.Warning -> MaterialTheme.colorScheme.onSurfaceVariant
                                DiagnosticSeverity.Alert -> MaterialTheme.colorScheme.error
                            },
                        )
                        if (DiagnosticSummaryPolicy.hadRecentCrash(
                                summary.crashCount,
                                summary.lastCrashAt,
                                System.currentTimeMillis(),
                            )
                        ) {
                            Text(
                                text = strings.diagnosticRecentCrashWindow,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (summary.lastCrashAt > 0L) {
                            Text(
                                text = "${strings.diagnosticLastCrash}: ${summary.lastCrashAt.asDate()}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = summary.lastCrashExcerpt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (summary.recentActions.isNotEmpty()) {
                            Text(
                                text = strings.diagnosticRecentActions,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            summary.recentActions.forEach { action ->
                                Text(
                                    text = action,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            Button(
                onClick = {
                    AppCrashLogger.recordAction(context, "settings.export_diagnostic_log.request")
                    diagnosticLauncher.launch("OneNotesLog-diagnostic-${System.currentTimeMillis()}.txt")
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(strings.exportDiagnosticLog)
            }

            Text(
                text = strings.about,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "${strings.author}: Tourisain",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${strings.email}: tourisain@163.com",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // 评分不再主动弹窗，只在这里手动触发。
            Button(onClick = onRateApp) {
                Text(strings.rateApp)
            }
            Text(
                text = strings.legalDocuments,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { showPrivacyPolicyDialog = true }) {
                    Text(strings.privacyPolicy)
                }
                Button(onClick = { showUserAgreementDialog = true }) {
                    Text(strings.userAgreement)
                }
            }
            }
        }
    }

    if (showBackupPasswordDialog) {
        BackupPasswordDialog(
            title = "${strings.backup} ${strings.password}",
            confirmPassword = true,
            requireStrongPassword = true,
            confirmText = strings.backup,
            onDismiss = {
                showBackupPasswordDialog = false
                pendingBackupPassword = ""
            },
            onConfirm = { password ->
                pendingBackupPassword = password
                showBackupPasswordDialog = false
                backupLauncher.launch("onenotes-secure-${System.currentTimeMillis()}.json")
            },
        )
    }

    pendingRestoreUri?.let { uri ->
        BackupPasswordDialog(
            title = "${strings.restoreBackup} ${strings.password}",
            confirmPassword = false,
            requireStrongPassword = true,
            confirmText = strings.restoreBackup,
            onDismiss = { pendingRestoreUri = null },
            onConfirm = { password ->
                if (!restoringBackup) {
                    restoringBackup = true
                    scope.launch {
                        val result = runCatching {
                            val input = context.contentResolver.openInputStream(uri)
                                ?: error("Unable to open backup file.")
                            input.use { viewModel.importBackupFrom(it, password) }
                        }
                        restoringBackup = false
                        // 先收对话框再报结果 —— 密码框是模态的，提示会被它整个挡住。
                        pendingRestoreUri = null
                        result.onSuccess { count ->
                            snackbarHostState.showSnackbar("${strings.backupRestored}: $count")
                        }.onFailure {
                            snackbarHostState.showSnackbar(strings.backupFailed)
                        }
                    }
                }
            },
        )
    }

    if (showPrivacyPolicyDialog) {
        LegalTextDialog(
            title = strings.privacyPolicy,
            content = strings.privacyPolicyText,
            onDismiss = { showPrivacyPolicyDialog = false },
        )
    }

    if (showUserAgreementDialog) {
        LegalTextDialog(
            title = strings.userAgreement,
            content = strings.userAgreementText,
            onDismiss = { showUserAgreementDialog = false },
        )
    }

    if (showWebDavDialog) {
        AlertDialog(
            onDismissRequest = { showWebDavDialog = false },
            title = { Text(strings.webDavSync) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = strings.webDavHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // 服务商预设：只预填地址，密码一律不碰。
                    Text(
                        text = strings.webDavProvider,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        WebDavProvider.entries.forEach { provider ->
                            FilterChip(
                                selected = webDavProvider == provider,
                                onClick = { selectWebDavProvider(provider) },
                                label = { Text(webDavProviderLabel(strings, provider)) },
                            )
                        }
                    }
                    // Nextcloud 的地址要自己拼，所以多两个输入框。
                    if (webDavProvider == WebDavProvider.Nextcloud) {
                        OutlinedTextField(
                            value = nextcloudHost,
                            onValueChange = {
                                nextcloudHost = it.take(240)
                                applySuggestedWebDavUrl()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(strings.webDavNextcloudHost) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        )
                        OutlinedTextField(
                            value = nextcloudUser,
                            onValueChange = {
                                nextcloudUser = it.take(240)
                                applySuggestedWebDavUrl()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(strings.webDavNextcloudUser) },
                        )
                    }
                    Text(
                        text = webDavProviderHint(strings, webDavProvider),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = webDavUrl,
                        onValueChange = {
                            webDavUrl = it.take(240)
                            webDavUrlTouched = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(strings.webDavUrl) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    OutlinedTextField(
                        value = webDavUsername,
                        onValueChange = { webDavUsername = it.take(240) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(strings.webDavUsername) },
                    )
                    OutlinedTextField(
                        value = webDavPassword,
                        onValueChange = { webDavPassword = it.take(240) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(strings.webDavPassword) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    OutlinedTextField(
                        value = webDavSyncPassword,
                        onValueChange = { webDavSyncPassword = it.take(240) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(strings.webDavSyncPassword) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    if (webDavSyncPassword.isNotBlank() && !BackupPasswordPolicy.isStrong(webDavSyncPassword)) {
                        Text(
                            text = strings.backupPasswordStrongHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = ::saveWebDavSettings,
                            enabled = webDavUrl.trim().startsWith("https://", ignoreCase = true) &&
                                BackupPasswordPolicy.isStrong(webDavSyncPassword),
                        ) {
                            Text(strings.saveWebDav)
                        }
                        Button(
                            onClick = ::syncWebDavNow,
                            enabled = uiState.webDavUrl.trim().startsWith("https://", ignoreCase = true) &&
                                BackupPasswordPolicy.isStrong(uiState.webDavSyncPassword),
                        ) {
                            Text(strings.syncNow)
                        }
                        // 连接测试：用弹窗里**正在填**的值（没保存也能测），只读，不改任何设置。
                        OutlinedButton(
                            onClick = {
                                webDavTesting = true
                                viewModel.probeWebDav(
                                    webDavUrl.trim(),
                                    webDavUsername,
                                    webDavPassword,
                                ) { result ->
                                    webDavTesting = false
                                    scope.launch {
                                        snackbarHostState.showSnackbar(webDavProbeMessage(strings, result))
                                    }
                                }
                            },
                            enabled = !webDavTesting &&
                                webDavUrl.trim().startsWith("https://", ignoreCase = true),
                        ) {
                            Text(if (webDavTesting) strings.webDavTesting else strings.webDavTestConnection)
                        }
                    }
                    if (uiState.webDavLastSyncedAt > 0L) {
                        Text(
                            text = "${strings.lastSync}: ${uiState.webDavLastSyncedAt.asDate()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SettingsSwitchRow(
                        title = strings.autoSync,
                        description = strings.autoSyncDescription,
                        checked = uiState.webDavAutoSyncEnabled,
                        onCheckedChange = viewModel::setWebDavAutoSyncEnabled,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showWebDavDialog = false }) {
                    Text(strings.done)
                }
            },
        )
    }
}

@Composable
private fun LegalTextDialog(
    title: String,
    content: String,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Text(
                text = content,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.done)
            }
        },
    )
}

@Composable
private fun BackupPasswordDialog(
    title: String,
    confirmPassword: Boolean,
    requireStrongPassword: Boolean = false,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val strings = LocalStrings.current
    var password by remember { mutableStateOf("") }
    var repeatedPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var repeatedPasswordVisible by remember { mutableStateOf(false) }
    val error = when {
        password.isNotBlank() && requireStrongPassword && !BackupPasswordPolicy.isStrong(password) -> strings.backupPasswordStrongHint
        password.isNotBlank() && password.length < 6 -> strings.passwordTooShort
        confirmPassword && repeatedPassword.isNotBlank() && repeatedPassword != password -> strings.passwordsDoNotMatch
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    label = { Text(strings.password) },
                    isError = error != null,
                    supportingText = {
                        if (error != null) {
                            Text(error)
                        } else if (password.isNotBlank()) {
                            Text(passwordStrengthText(password))
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (passwordVisible) strings.hidePassword else strings.showPassword,
                            )
                        }
                    },
                )
                if (requireStrongPassword) {
                    Text(
                        text = strings.backupPasswordStrongHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (confirmPassword) {
                    OutlinedTextField(
                        value = repeatedPassword,
                        onValueChange = { repeatedPassword = it },
                        singleLine = true,
                        label = { Text(strings.confirmPassword) },
                        isError = error != null,
                        visualTransformation = if (repeatedPasswordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { repeatedPasswordVisible = !repeatedPasswordVisible }) {
                                Icon(
                                    imageVector = if (repeatedPasswordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (repeatedPasswordVisible) strings.hidePassword else strings.showPassword,
                                )
                            }
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(password) },
                enabled = password.length >= 6 &&
                    (!requireStrongPassword || BackupPasswordPolicy.isStrong(password)) &&
                    error == null &&
                    (!confirmPassword || repeatedPassword == password),
            ) {
                Text(confirmText)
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
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f)),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        }
    }
}

@Composable
private fun LanguageChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
    )
}

/**
 * 软件颜色（主题色）色板：12 个色块（跟随系统 + OneNotes 默认 + 10 个原生色）。
 *
 * 主题色只改 App 的强调色，纸面与笔刷色板完全不受影响 —— 见 OneNotesAccentPolicy。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppAccentPalette(
    selected: AppAccent,
    darkTheme: Boolean,
    onSelect: (AppAccent) -> Unit,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    // 「跟随系统」色块要显示壁纸取色的真实颜色，而不是当前生效的强调色。
    // 版本守卫必须内联：lint 的 NewApi 只认调用点里的 SDK_INT 比较。
    val systemColor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) {
            dynamicDarkColorScheme(context).primary
        } else {
            dynamicLightColorScheme(context).primary
        }
    } else {
        OneNotesAccentPolicy.brandFor(AppAccent.Default, darkTheme).primary
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 6,
    ) {
        AppAccent.entries.forEach { accent ->
            AccentSwatch(
                color = if (accent == AppAccent.System) {
                    systemColor
                } else {
                    OneNotesAccentPolicy.brandFor(accent, darkTheme).primary
                },
                selected = accent == selected,
                label = accent.label(strings),
                onClick = { onSelect(accent) },
            )
        }
    }
}

/** 一个色块：48dp 触控目标（40dp 圆 + 外扩），带 contentDescription；选中态加勾选图标 + 2dp 描边。 */
@Composable
private fun AccentSwatch(
    color: Color,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = CircleShape,
            color = color,
            border = if (selected) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)
            } else {
                null
            },
        ) {
            // material3 1.3.1 的 Surface 没有 contentAlignment 参数，勾选图标自己居中。
            Box(contentAlignment = Alignment.Center) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = label,
                        tint = OneNotesAccentPolicy.onColorFor(color),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }    }
}

private fun AppAccent.label(strings: Strings): String = when (this) {
    AppAccent.System -> strings.appColorSystem
    AppAccent.Default -> strings.appColorDefault
    AppAccent.Indigo -> strings.colorIndigo
    AppAccent.Sky -> strings.colorSky
    AppAccent.Violet -> strings.colorViolet
    AppAccent.Rose -> strings.colorRose
    AppAccent.Crimson -> strings.colorCrimson
    AppAccent.Amber -> strings.colorAmber
    AppAccent.Gold -> strings.colorGold
    AppAccent.Green -> strings.colorGreen
    AppAccent.Lime -> strings.colorLime
    AppAccent.Graphite -> strings.colorGraphite
}

private fun Context.writeText(uri: Uri, content: String) {
    contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
        writer.write(content)
    } ?: error("Unable to open backup destination.")
}

private fun passwordStrengthText(password: String): String {
    val variety = listOf(
        password.any(Char::isLowerCase),
        password.any(Char::isUpperCase),
        password.any(Char::isDigit),
        password.any { !it.isLetterOrDigit() },
    ).count { it }
    val label = when {
        password.length >= 14 && variety >= 3 -> "Strong"
        password.length >= 10 && variety >= 2 -> "Good"
        else -> "Basic"
    }
    return "Backup password strength: $label"
}

private fun String.formatSafely(vararg args: Any?): String =
    runCatching {
        String.format(java.util.Locale.getDefault(), this, *args)
    }.getOrElse {
        listOf(this, args.joinToString(" ").takeIf { value -> value.isNotBlank() })
            .filterNotNull()
            .joinToString(" ")
    }

private fun Long.asDate(): String =
    if (this <= 0L) {
        "-"
    } else {
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(this))
    }

private const val SETTINGS_TABLET_MIN_WIDTH_DP = 720
private const val SETTINGS_LANDSCAPE_MIN_WIDTH_DP = 600
private const val SETTINGS_EXPANDED_TABLET_MIN_WIDTH_DP = 1100
private val SETTINGS_PHONE_CONTENT_MAX_WIDTH = 640.dp
private val SETTINGS_TABLET_CONTENT_MAX_WIDTH = 860.dp
private val SETTINGS_EXPANDED_TABLET_CONTENT_MAX_WIDTH = 1040.dp

private fun adaptiveSettingsContentMaxWidth(screenWidthDp: Int, useTabletLayout: Boolean): Dp =
    when {
        screenWidthDp >= SETTINGS_EXPANDED_TABLET_MIN_WIDTH_DP -> SETTINGS_EXPANDED_TABLET_CONTENT_MAX_WIDTH
        useTabletLayout -> SETTINGS_TABLET_CONTENT_MAX_WIDTH
        else -> SETTINGS_PHONE_CONTENT_MAX_WIDTH
    }
