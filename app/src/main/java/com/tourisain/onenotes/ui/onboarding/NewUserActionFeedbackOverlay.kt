package com.tourisain.onenotes.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

internal const val NEW_USER_ACTION_FEEDBACK_VISIBLE_MS = 2_650L
internal const val NEW_USER_ACTION_FEEDBACK_EXIT_MS = 220L

@Composable
internal fun NewUserActionFeedbackOverlay(
    feedback: NewUserActionFeedback,
    onFinished: () -> Unit,
) {
    var visible by remember(feedback.id) { mutableStateOf(false) }
    LaunchedEffect(feedback.id) {
        visible = true
        delay(NEW_USER_ACTION_FEEDBACK_VISIBLE_MS)
        visible = false
        delay(NEW_USER_ACTION_FEEDBACK_EXIT_MS)
        onFinished()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(18.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = tween(220)),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(180)),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .padding(bottom = 18.dp)
                    .graphicsLayer { alpha = 0.98f },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier.size(54.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        NewUserActionSparkCanvas(feedback.milestone)
                        Surface(
                            modifier = Modifier.size(38.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = feedback.milestone.feedbackIcon(),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = feedback.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = feedback.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun NewUserActionSparkCanvas(milestone: NewUserActionMilestone) {
    val transition = rememberInfiniteTransition(label = "new-user-feedback")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spark-progress",
    )
    val accent = when (milestone) {
        NewUserActionMilestone.QuickDraftCreated -> MaterialTheme.colorScheme.tertiary
        NewUserActionMilestone.NoteCreated -> MaterialTheme.colorScheme.primary
        NewUserActionMilestone.FirstInkStroke -> MaterialTheme.colorScheme.secondary
        NewUserActionMilestone.TextConverted -> MaterialTheme.colorScheme.primary
        NewUserActionMilestone.ShareImageCreated -> MaterialTheme.colorScheme.tertiary
    }
    Canvas(Modifier.fillMaxSize()) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            color = accent.copy(alpha = 0.18f),
            radius = radius * (0.68f + progress * 0.18f),
            center = center,
            style = Stroke(width = 2.2.dp.toPx()),
        )
        repeat(10) { index ->
            val angle = (index / 10f) * (Math.PI * 2.0) + progress * Math.PI * 2.0
            val distance = radius * (0.48f + 0.2f * sin(progress * Math.PI + index).toFloat())
            val dotCenter = Offset(
                x = center.x + cos(angle).toFloat() * distance,
                y = center.y + sin(angle).toFloat() * distance,
            )
            drawCircle(
                color = accent.copy(alpha = 0.26f + (1f - progress) * 0.2f),
                radius = radius * (0.045f + (index % 3) * 0.01f),
                center = dotCenter,
            )
        }
    }
}

internal fun NewUserActionMilestone.feedbackIcon(): ImageVector =
    when (this) {
        NewUserActionMilestone.QuickDraftCreated,
        NewUserActionMilestone.NoteCreated,
        -> Icons.Outlined.Add
        NewUserActionMilestone.FirstInkStroke -> Icons.Outlined.Brush
        NewUserActionMilestone.TextConverted,
        NewUserActionMilestone.ShareImageCreated,
        -> Icons.Outlined.Star
    }
