package com.tourisain.onenotes.ui.feedback

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tourisain.onenotes.BuildConfig
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog as AlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings
import com.tourisain.onenotes.ui.i18n.Strings

internal const val PLAY_STORE_REVIEW_URL = "https://play.google.com/store/apps/details?id=com.tourisain.onenotes"

/**
 * 反馈流：评分提示与反馈奖励弹窗。
 *
 * 评分不再主动弹出，只在设置页手动触发；反馈弹窗从首页移到抽屉。
 */
@Composable
internal fun FeedbackFlow(
    ratingPromptVisible: Boolean,
    feedbackRewardVisible: Boolean,
    deviceId: String,
    onRatingPromptHandled: () -> Unit,
    onFeedbackRewardHandled: () -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    if (ratingPromptVisible) {
        RatingPromptDialog(
            onRate = {
                openStoreReviewPage(context)
                onRatingPromptHandled()
            },
            onLater = onRatingPromptHandled,
            onNever = onRatingPromptHandled,
        )
    }
    if (feedbackRewardVisible) {
        FeedbackRewardDialog(
            message = strings.feedbackRewardMessage.format(deviceId),
            onSend = {
                openFeedbackEmail(context, strings, deviceId)
                onFeedbackRewardHandled()
            },
            onLater = onFeedbackRewardHandled,
            onNever = onFeedbackRewardHandled,
        )
    }
}

@Composable
internal fun FeedbackRewardDialog(
    message: String,
    onSend: () -> Unit,
    onLater: () -> Unit,
    onNever: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onLater,
        icon = {
            Icon(
                Icons.Outlined.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(strings.feedbackRewardTitle) },
        text = { Text(message) },
        confirmButton = {
            Button(onClick = onSend) {
                Text(strings.feedbackRewardPositive)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onNever) {
                    Text(strings.feedbackRewardNever)
                }
                TextButton(onClick = onLater) {
                    Text(strings.feedbackRewardLater)
                }
            }
        },
    )
}
@Composable
internal fun RatingPromptDialog(
    onRate: () -> Unit,
    onLater: () -> Unit,
    onNever: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onLater,
        icon = {
            Icon(
                Icons.Outlined.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(strings.ratingPromptTitle) },
        text = { Text(strings.ratingPromptMessage) },
        confirmButton = {
            Button(onClick = onRate) {
                Text(strings.ratingPromptPositive)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onNever) {
                    Text(strings.ratingPromptNever)
                }
                TextButton(onClick = onLater) {
                    Text(strings.ratingPromptLater)
                }
            }
        },
    )
}
internal fun openStoreReviewPage(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_REVIEW_URL)),
        )
    }
}
internal fun openFeedbackEmail(context: Context, strings: Strings, deviceId: String) {
    val email = "tourisian@163.com"
    val subject = Uri.encode("OneNotes Feedback - Lifetime VIP")
    val body = Uri.encode(
        "Describe your suggestion, issue, or experience here:\n\n" +
        "Device ID: $deviceId\n" +
        "App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
        "Note: If you forgot to include the device ID, the developer will provide a Google Play redemption code."
    )
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("mailto:$email?subject=$subject&body=$body"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
