package com.tourisain.onenotes.ui.security

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.tourisain.onenotes.data.logging.AppCrashLogger
import com.tourisain.onenotes.security.AppEnvironmentGuard
import com.tourisain.onenotes.security.SecurityEnvironmentReason
import com.tourisain.onenotes.security.SecurityEnvironmentStatus
import com.tourisain.onenotes.security.SecurityScanMode
import com.tourisain.onenotes.ui.i18n.LocalStrings
import com.tourisain.onenotes.ui.i18n.Strings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun SecurityBlockScreen(
    status: SecurityEnvironmentStatus,
    onRetry: () -> Unit,
    onExit: () -> Unit,
) {
    val strings = LocalStrings.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                Text(
                    text = strings.securityBlockTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = strings.securityBlockDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    status.reasons.distinct().forEach { reason ->
                        SecurityBlockReasonRow(reason.securityLabel(strings))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                ) {
                    OutlinedButton(onClick = onExit) {
                        Text(strings.securityBlockExit)
                    }
                    Button(onClick = onRetry) {
                        Text(strings.securityBlockRetry)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SecurityBlockReasonRow(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(8.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.error,
                content = {},
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

internal fun SecurityEnvironmentReason.securityLabel(strings: Strings): String =
    when (this) {
        SecurityEnvironmentReason.HookFramework -> strings.securityBlockHookFramework
    }

internal fun SecurityEnvironmentStatus.requiresDeepClear(): Boolean =
    reasons.any { reason -> reason == SecurityEnvironmentReason.HookFramework }

internal fun SecurityEnvironmentStatus.isHighConfidenceBlock(): Boolean =
    reasons.any { reason -> reason == SecurityEnvironmentReason.HookFramework } ||
        reasons.size >= 2 || details.any { detail ->
        detail.startsWith("hook_pkg:") || detail.startsWith("hook_class:") || detail.startsWith("hook_file:")
    }
/**
 * 环境守卫：持续扫描运行环境，只有状态发生变化时才回调。
 *
 * 回调方据此决定渲染拦截页还是正常进入应用；重试节奏由下面的常量控制，不要改动数值。
 */
@Composable
internal fun SecurityGuardHost(
    retryNonce: Int,
    onStatusChanged: (SecurityEnvironmentStatus?) -> Unit,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(appContext, lifecycleOwner, retryNonce) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastBlockedSignature = ""
            var lastStatus: SecurityEnvironmentStatus? = null
            var lastDeepScanAt = 0L
            var pendingBlockedSignature = ""
            var pendingBlockedHits = 0
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val deepInterval = if (lastStatus?.blocked == true) {
                    SECURITY_BLOCKED_DEEP_RECHECK_MS
                } else {
                    SECURITY_DEEP_RECHECK_MS
                }
                val scanMode = if (lastStatus == null || now - lastDeepScanAt >= deepInterval) {
                    SecurityScanMode.Deep
                } else {
                    SecurityScanMode.Quick
                }
                val result = withContext(Dispatchers.Default) {
                    AppEnvironmentGuard.inspect(appContext, scanMode)
                }
                if (scanMode == SecurityScanMode.Deep) {
                    lastDeepScanAt = now
                }
                val confirmedStatus = if (
                    scanMode == SecurityScanMode.Quick &&
                    !result.blocked &&
                    lastStatus?.requiresDeepClear() == true
                ) {
                    lastStatus ?: SecurityEnvironmentStatus.Safe
                } else {
                    result
                }
                val rawBlockedSignature = (confirmedStatus.reasons.joinToString("|") + ":" + confirmedStatus.details.joinToString("|"))
                    .take(180)
                val blockConfirmed = when {
                    !confirmedStatus.blocked -> {
                        pendingBlockedSignature = ""
                        pendingBlockedHits = 0
                        false
                    }
                    confirmedStatus.isHighConfidenceBlock() -> true
                    pendingBlockedSignature == rawBlockedSignature -> {
                        pendingBlockedHits += 1
                        pendingBlockedHits >= SECURITY_WEAK_SIGNAL_CONFIRMATIONS
                    }
                    else -> {
                        pendingBlockedSignature = rawBlockedSignature
                        pendingBlockedHits = 1
                        false
                    }
                }
                val nextStatus = if (blockConfirmed) confirmedStatus else SecurityEnvironmentStatus.Safe
                val blockedSignature = (nextStatus.reasons.joinToString("|") + ":" + nextStatus.details.joinToString("|"))
                    .take(180)
                if (nextStatus.blocked) {
                    if (blockedSignature != lastBlockedSignature) {
                        AppCrashLogger.recordAction(appContext, "security.blocked:$blockedSignature")
                    }
                    lastBlockedSignature = blockedSignature
                } else {
                    if (lastStatus?.blocked == true) {
                        AppCrashLogger.recordAction(appContext, "security.restored")
                    }
                    lastBlockedSignature = ""
                }
                if (lastStatus != nextStatus) {
                    onStatusChanged(nextStatus)
                    lastStatus = nextStatus
                }
                delay(
                    if (nextStatus.blocked) {
                        SECURITY_BLOCKED_QUICK_RECHECK_MS
                    } else {
                        SECURITY_QUICK_RECHECK_MS
                    },
                )
            }
        }
    }
}

internal const val SECURITY_QUICK_RECHECK_MS = 2_000L
internal const val SECURITY_BLOCKED_QUICK_RECHECK_MS = 1_500L
internal const val SECURITY_DEEP_RECHECK_MS = 60_000L
internal const val SECURITY_BLOCKED_DEEP_RECHECK_MS = 6_000L
internal const val SECURITY_WEAK_SIGNAL_CONFIRMATIONS = 2
