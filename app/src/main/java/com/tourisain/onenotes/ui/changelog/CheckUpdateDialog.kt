package com.tourisain.onenotes.ui.changelog

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tourisain.onenotes.BuildConfig
import com.tourisain.onenotes.data.update.RemoteVersionInfo
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog as AlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings

sealed class CheckUpdateState {
    data object Checking : CheckUpdateState()
    data object AlreadyLatest : CheckUpdateState()
    data object CheckFailed : CheckUpdateState()

    /** 服务端接口不可用（404 / 返回的不是 JSON）—— 不是网络问题。 */
    data object ServerUnavailable : CheckUpdateState()

    /** 正在下载安装包。 */
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : CheckUpdateState()

    /** 下载或校验失败。 */
    data class DownloadFailed(
        val reason: DownloadFailure,
        val remote: RemoteVersionInfo,
    ) : CheckUpdateState()

    /** 需要用户先授予「安装未知应用」权限。 */
    data object InstallPermissionNeeded : CheckUpdateState()

    /** 系统安装器已打开，等用户在里面点确认。 */
    data object InstallLaunched : CheckUpdateState()

    data class UpdateAvailable(
        val remote: RemoteVersionInfo,
        val isFromGooglePlay: Boolean,
    ) : CheckUpdateState()
}

/** 下载失败的具体原因 —— 网络、校验不符、还是磁盘。 */
enum class DownloadFailure {
    Network,
    ChecksumMismatch,
    Unknown,
}

@Composable
fun CheckUpdateDialog(
    state: CheckUpdateState,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onDownload: (RemoteVersionInfo) -> Unit = {},
) {
    when (state) {
        is CheckUpdateState.Checking -> {
            CheckingDialog(onDismiss = onDismiss)
        }
        is CheckUpdateState.AlreadyLatest -> {
            AlreadyLatestDialog(onDismiss = onDismiss)
        }
        is CheckUpdateState.CheckFailed -> {
            CheckFailedDialog(onDismiss = onDismiss, onRetry = onRetry)
        }
        is CheckUpdateState.ServerUnavailable -> {
            ServerUnavailableDialog(onDismiss = onDismiss, onRetry = onRetry)
        }
        is CheckUpdateState.Downloading -> {
            DownloadingDialog(state = state, onDismiss = onDismiss)
        }
        is CheckUpdateState.DownloadFailed -> {
            DownloadFailedDialog(
                state = state,
                remote = state.remote,
                onDismiss = onDismiss,
                onRetry = onRetry,
            )
        }
        is CheckUpdateState.InstallPermissionNeeded -> {
            InstallPermissionDialog(onDismiss = onDismiss)
        }
        is CheckUpdateState.InstallLaunched -> {
            InstallLaunchedDialog(onDismiss = onDismiss)
        }
        is CheckUpdateState.UpdateAvailable -> {
            UpdateAvailableDialog(
                remote = state.remote,
                isFromGooglePlay = state.isFromGooglePlay,
                onDownload = onDownload,
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
private fun CheckingDialog(onDismiss: () -> Unit) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.checkUpdateTitle) },
        text = { Text(strings.checkUpdateChecking) },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )
}

@Composable
private fun AlreadyLatestDialog(onDismiss: () -> Unit) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.checkUpdateTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${strings.checkUpdateCurrent}: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = strings.checkUpdateAlreadyLatest,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(strings.gotIt)
            }
        },
        dismissButton = {},
    )
}

@Composable
private fun CheckFailedDialog(
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.checkUpdateTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${strings.checkUpdateCurrent}: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = strings.checkUpdateFailed,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onRetry) {
                Text(strings.checkUpdateRetry)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )
}

/** 服务端接口不可用：说清楚是服务端的问题，别让用户去查网络。 */
@Composable
private fun ServerUnavailableDialog(
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.checkUpdateTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${strings.checkUpdateCurrent}: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = strings.checkUpdateServerUnavailable,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onRetry) {
                Text(strings.checkUpdateRetry)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )
}

/** 下载进度：显示已下载 / 总量。 */
@Composable
private fun DownloadingDialog(
    state: CheckUpdateState.Downloading,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val total = state.totalBytes
    val progress = if (total > 0) {
        (state.downloadedBytes.toFloat() / total).coerceIn(0f, 1f)
    } else {
        // 服务端没给长度（分块传输），进度条走不确定态。
        null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.checkUpdateDownloading) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(
                    text = if (total > 0) {
                        formatDownloaded(state.downloadedBytes, total)
                    } else {
                        formatBytes(state.downloadedBytes)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )
}

/** 下载失败：网络、校验不符、磁盘 —— 分开说，别都报成网络问题。 */
@Composable
private fun DownloadFailedDialog(
    state: CheckUpdateState.DownloadFailed,
    remote: RemoteVersionInfo,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val message = when (state.reason) {
        DownloadFailure.Network -> strings.checkUpdateDownloadFailedNetwork
        DownloadFailure.ChecksumMismatch -> strings.checkUpdateDownloadFailedChecksum
        DownloadFailure.Unknown -> strings.checkUpdateDownloadFailed
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.checkUpdateDownload) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onRetry) {
                Text(strings.checkUpdateRetry)
            }
        },
        dismissButton = {
            TextButton(onClick = {
                // 应用内下载失败时的兜底：让用户自己去官网下载页拿包。
                openDownloadUrl(context, remote.downloadUrl)
                onDismiss()
            }) {
                Text(strings.checkUpdateOfficialSite)
            }
        },
    )
}

/** 系统安装器已打开。 */
@Composable
private fun InstallLaunchedDialog(onDismiss: () -> Unit) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.checkUpdateInstallLaunchedTitle) },
        text = {
            Text(
                text = strings.checkUpdateInstallLaunchedMessage,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(strings.gotIt)
            }
        },
    )
}

/** 需要用户去系统设置里授予「安装未知应用」。 */
@Composable
private fun InstallPermissionDialog(onDismiss: () -> Unit) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.checkUpdateInstallPermissionTitle) },
        text = {
            Text(
                text = strings.checkUpdateInstallPermissionMessage,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(onClick = {
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}"),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                onDismiss()
            }) {
                Text(strings.checkUpdateOpenSettings)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )
}

/** 进度文本：12.3 MB / 14.0 MB */
private fun formatDownloaded(downloaded: Long, total: Long): String =
    "${formatBytes(downloaded)} / ${formatBytes(total)}"

/** 字节数转可读体积。固定用 Locale.US —— 体积是技术量，小数点不该随系统语言变。 */
internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1 -> String.format(java.util.Locale.US, "%.1f MB", mb)
        kb >= 1 -> String.format(java.util.Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

@Composable
private fun UpdateAvailableDialog(
    remote: RemoteVersionInfo,
    isFromGooglePlay: Boolean,
    onDownload: (RemoteVersionInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.checkUpdateAvailable) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${strings.checkUpdateCurrent}: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${strings.checkUpdateLatest}: ${remote.versionName} (${remote.versionCode})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (remote.fileName.isNotBlank()) {
                    // 安装包名和体积照官网清单原样显示，用户核对下载页时不会对不上。
                    Text(
                        text = if (remote.fileSize > 0) {
                            "${remote.fileName} · ${formatBytes(remote.fileSize)}"
                        } else {
                            remote.fileName
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Start,
                    )
                }
                Spacer(Modifier.height(4.dp))
                if (isFromGooglePlay) {
                    Text(
                        text = strings.checkUpdateGooglePlayHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Start,
                    )
                } else {
                    Text(
                        text = strings.checkUpdateDirectHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Start,
                    )
                    Text(
                        text = strings.checkUpdateOfficialSite,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Start,
                    )
                }
            }
        },
        confirmButton = {
            if (isFromGooglePlay) {
                Button(onClick = {
                    openGooglePlay(context)
                    onDismiss()
                }) {
                    Text(strings.checkUpdateOpenGooglePlay)
                }
            } else {
                Button(onClick = {
                    // 这里不能关弹窗：进度条和「去开权限 / 安装器已打开」全靠这个弹窗显示，
                    // 一关掉整个下载过程就一点反馈都没有 —— 状态一变弹窗内容自己会切。
                    onDownload(remote)
                }) {
                    Text(strings.checkUpdateDownloadAndInstall)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.checkUpdateLater)
            }
        },
    )
}

private fun openGooglePlay(context: Context) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("https://play.google.com/store/apps/details?id=com.tourisain.onenotes")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private fun openDownloadUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse(url)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}