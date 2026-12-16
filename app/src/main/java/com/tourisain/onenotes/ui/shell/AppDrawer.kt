package com.tourisain.onenotes.ui.shell

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.tourisain.onenotes.BuildConfig
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog as AlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings
import com.tourisain.onenotes.ui.i18n.Strings

/**
 * 应用级抽屉：一级目的地 + 应用入口。
 *
 * 旧书架 / 搜索 / 旧笔记库落地页随旧手写笔记世界退场 —— 抽屉里只剩绘画世界、设置与应用入口。
 */
@Composable
internal fun AppDrawerContent(
    current: AppDestination,
    onDestination: (AppDestination) -> Unit,
    onUpdateHistory: () -> Unit,
    onCheckUpdate: () -> Unit,
    onAbout: () -> Unit,
    onFeedback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Column(modifier = modifier.fillMaxWidth()) {
        AppNavigationPolicy.drawerDestinations.forEach { destination ->
            NavigationDrawerItem(
                label = { Text(destination.label(strings)) },
                selected = destination == current,
                onClick = { onDestination(destination) },
                icon = { Icon(destination.icon, contentDescription = null) },
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
            )
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp))

        AppDrawerSection(strings.navSectionApp) {
            AppDrawerEntry(Icons.Outlined.Refresh, strings.checkUpdate, onCheckUpdate)
            // 更新历史不再摆在明面上：按住「关于」三秒才进去。
            AppDrawerEntry(
                icon = Icons.Outlined.Info,
                label = strings.about,
                onClick = onAbout,
                onHold = onUpdateHistory,
            )
            AppDrawerEntry(Icons.Outlined.Email, strings.feedback, onFeedback)
        }
    }
}

/** 抽屉里的分组小标题。 */
@Composable
private fun AppDrawerSection(title: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.padding(top = 12.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 28.dp, end = 16.dp, bottom = 4.dp),
        )
        content()
    }
}

/**
 * 抽屉里的一行。
 *
 * 给了 [onHold] 就变成「按住三秒才触发」：点得太快还是普通点击，
 * 够久了只触发长按 —— 更新历史就是这么藏起来的。
 */
@Composable
private fun AppDrawerEntry(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    onHold: (() -> Unit)? = null,
) {
    // 长按那一行由手势自己判定点击，行内自带的点击就让它空转。
    val noop: () -> Unit = {}
    NavigationDrawerItem(
        label = { Text(label) },
        selected = false,
        onClick = if (onHold == null) onClick else noop,
        icon = { Icon(icon, contentDescription = null) },
        modifier = Modifier
            .padding(NavigationDrawerItemDefaults.ItemPadding)
            .then(
                if (onHold == null) {
                    Modifier
                } else {
                    Modifier.holdToTrigger(HOLD_TO_TRIGGER_MILLIS, onClick, onHold)
                },
            ),
    )
}

/** 按住这么久才当长按。 */
private const val HOLD_TO_TRIGGER_MILLIS = 3000L

/**
 * 按住 [holdMillis] 毫秒才触发 —— 抽屉里的隐藏入口。
 *
 * 不够久就当普通点击；够久了只触发长按，不再触发点击。
 */
private fun Modifier.holdToTrigger(
    holdMillis: Long,
    onTap: () -> Unit,
    onHold: () -> Unit,
): Modifier = pointerInput(holdMillis) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var held = false
        // 按住不动时没有指针事件，等抬起那一下再算按住多久 —— 用事件自带的时间戳，
        // 不用自己掐表，机器卡一下也不会误判。
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change != null && !change.pressed) {
                held = change.uptimeMillis - down.uptimeMillis >= holdMillis
                break
            }
        }
        if (held) onHold() else onTap()
    }
}

internal fun AppDestination.label(strings: Strings): String = when (this) {
    AppDestination.Paint -> strings.paintWorkspaceTitle
    AppDestination.Settings -> strings.settings
}

internal val AppDestination.icon: ImageVector
    get() = when (this) {
        AppDestination.Paint -> Icons.Outlined.Palette
        AppDestination.Settings -> Icons.Outlined.Settings
    }

/**
 * 关于：版本与作者。
 *
 * 更新日志入口不放这儿 —— 抽屉里按住「关于」三秒才进。
 */
@Composable
internal fun AboutDialog(onDismiss: () -> Unit) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.about) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${strings.appName} ${BuildConfig.VERSION_NAME}")
                Text("${strings.author}: Tourisain")
                Text("${strings.email}: tourisain@163.com")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.done)
            }
        },
    )
}
