package com.tourisain.onenotes.ui.paint

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog as AlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings

/**
 * 笔的预览：一小段手绘线。
 *
 * 轮廓是引擎算的（跟画布同一套），所以预览里的粗细与笔锋就是真的。
 */
@Composable
internal fun PaintBrushPreview(
    brush: PaintBrush,
    modifier: Modifier = Modifier,
    width: Dp = 76.dp,
    height: Dp = 46.dp,
) {
    val outline = remember(brush) { PaintBrushGroups.previewOutline(brush) }
    val color = remember(brush) { Color(PaintBrushPolicy.strokeColor(brush)) }
    Canvas(
        modifier = modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        // 轴心放在左上角：以中心缩放会把这一段笔画推出画布（坐标变成负的）。
        scale(
            scaleX = size.width / PaintBrushGroups.PREVIEW_WIDTH,
            scaleY = size.height / PaintBrushGroups.PREVIEW_HEIGHT,
            pivot = Offset.Zero,
        ) {
            outline.forEach { segment ->
                if (segment.size < 3) return@forEach
                val path = Path()
                segment.forEachIndexed { index, vertex ->
                    if (index == 0) path.moveTo(vertex.x, vertex.y) else path.lineTo(vertex.x, vertex.y)
                }
                path.close()
                drawPath(path = path, color = color)
            }
        }
    }
}

/**
 * 组内三支笔的选择框。
 *
 * 画布上第二次点「笔」时弹出来 —— 从**正在用的那一组**里挑一支。
 */
@Composable
internal fun PaintBrushGroupDialog(
    group: PaintBrushGroup,
    currentBrushId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.lookup(group.nameKey)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                group.brushes.forEach { brush ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(brush.id) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PaintBrushPreview(brush)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = strings.lookup(brush.nameKey),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        if (brush.id == currentBrushId) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = strings.materialApplied,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.done)
            }
        },
    )
}
