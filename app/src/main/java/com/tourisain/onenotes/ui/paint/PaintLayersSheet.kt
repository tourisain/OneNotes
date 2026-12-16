package com.tourisain.onenotes.ui.paint

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tourisain.onenotes.domain.model.PaintBlendMode
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings
import com.tourisain.onenotes.ui.i18n.Strings

/**
 * 图层面板。
 *
 * 列表从上往下 = 画布上从顶层到底层（跟别的画图软件一个习惯）。
 * 每行：显隐 / 层名 / 不透明度 / 混合模式 / 更多（移动、复制、合并、改文字）/ 删除。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaintLayersSheet(
    layers: List<PaintLayer>,
    activeLayerId: String,
    onSelectLayer: (String) -> Unit,
    onToggleVisible: (String, Boolean) -> Unit,
    onOpacityChange: (String, Float) -> Unit,
    onCycleBlendMode: (String) -> Unit,
    onAddLayer: () -> Unit,
    onDeleteLayer: (String) -> Unit,
    onMoveLayerUp: (String) -> Unit,
    onMoveLayerDown: (String) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onMergeLayerDown: (String) -> Unit,
    onSetLayerText: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    // 正在改文字的层（null = 没在改）。
    var editingLayer by remember { mutableStateOf<PaintLayer?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(strings.layers, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            // 顶层在上：列表倒着显示，序号也跟着倒。
            // 图层可能有几百个（导入的资料一层一行）—— 列表必须能滚，
            // 否则面板直接溢出，最后几层根本点不到。
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
            ) {
                items(layers.reversed(), key = { it.id }) { layer ->
                    val index = layers.indexOfLast { it.id == layer.id }
                    PaintLayerRow(
                        layer = layer,
                        index = index,
                        isActive = layer.id == activeLayerId,
                        canMoveUp = index < layers.lastIndex,
                        canMoveDown = index > 0,
                        // 只能跟同类型的层合并：文字层和笔画层塞不进同一层。
                        // 图片层不合并 —— 合并会把上面那张图丢掉。
                        canMergeDown = index > 0 &&
                            layers[index - 1].kind == layer.kind &&
                            layer.kind != PaintLayerKind.Image,
                        onSelect = { onSelectLayer(layer.id) },
                        onToggleVisible = { id, visible -> onToggleVisible(id, visible) },
                        onOpacityChange = { opacity -> onOpacityChange(layer.id, opacity) },
                        onCycleBlendMode = { onCycleBlendMode(layer.id) },
                        onMoveUp = { onMoveLayerUp(layer.id) },
                        onMoveDown = { onMoveLayerDown(layer.id) },
                        onDuplicate = { onDuplicateLayer(layer.id) },
                        onMergeDown = { onMergeLayerDown(layer.id) },
                        onEditText = { editingLayer = layer },
                        onDelete = { onDeleteLayer(layer.id) },
                    )
                }
            }
            TextButton(onClick = onAddLayer) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text(strings.addLayer)
            }
        }
    }
    editingLayer?.let { layer ->
        PaintTextLayerDialog(
            initialText = layer.text.content,
            onConfirm = { content ->
                onSetLayerText(layer.id, content)
                editingLayer = null
            },
            onDismiss = { editingLayer = null },
        )
    }
}

/** 改文字层内容的对话框。 */
@Composable
private fun PaintTextLayerDialog(
    initialText: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    var text by remember(initialText) { mutableStateOf(initialText) }
    OneNotesAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.editText) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(strings.canvasTextBox) },
                minLines = 3,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank(),
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
private fun PaintLayerRow(
    layer: PaintLayer,
    index: Int,
    isActive: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canMergeDown: Boolean,
    onSelect: () -> Unit,
    onToggleVisible: (String, Boolean) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onCycleBlendMode: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onMergeDown: () -> Unit,
    onEditText: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalStrings.current
    // 拖动时不写库，松手才写 —— 否则一次拖动会塞几十条撤销记录。
    var opacity by remember(layer.id) { mutableFloatStateOf(layer.opacity) }
    var menuOpen by remember(layer.id) { mutableStateOf(false) }
    val titleColor = if (isActive) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    // 文字层显示正文首行：导入的资料一层一行，全叫「图层 N」认不出谁是谁。
    // 批注层显示「批注」—— 一眼认得出哪层是批注，也能单独把它藏掉。
    val preview = PaintLayerPolicy.displayText(layer)
        ?: if (PaintLayerPolicy.isAnnotationLayer(layer)) strings.paintAnnotationLayer else null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onToggleVisible(layer.id, !layer.isVisible) }) {
            Icon(
                imageVector = if (layer.isVisible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                contentDescription = strings.layerVisibility,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = preview ?: "${strings.paintLayerDefaultName} ${index + 1}",
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Slider(
                value = opacity,
                onValueChange = { opacity = it },
                onValueChangeFinished = { onOpacityChange(opacity) },
            )
        }
        TextButton(onClick = onCycleBlendMode) {
            Text(layer.blendMode.label(strings))
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Outlined.MoreVert, contentDescription = strings.more)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(strings.moveLayerUp) },
                    leadingIcon = { Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = null) },
                    enabled = canMoveUp,
                    onClick = {
                        menuOpen = false
                        onMoveUp()
                    },
                )
                DropdownMenuItem(
                    text = { Text(strings.moveLayerDown) },
                    leadingIcon = { Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null) },
                    enabled = canMoveDown,
                    onClick = {
                        menuOpen = false
                        onMoveDown()
                    },
                )
                DropdownMenuItem(
                    text = { Text(strings.duplicateLayer) },
                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onDuplicate()
                    },
                )
                DropdownMenuItem(
                    text = { Text(strings.mergeLayerDown) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.MergeType, contentDescription = null) },
                    enabled = canMergeDown,
                    onClick = {
                        menuOpen = false
                        onMergeDown()
                    },
                )
                if (layer.kind == PaintLayerKind.Text) {
                    DropdownMenuItem(
                        text = { Text(strings.editText) },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onEditText()
                        },
                    )
                }
            }
        }
        IconButton(onClick = onDelete, enabled = true) {
            Icon(Icons.Outlined.Delete, contentDescription = strings.deleteLayer)
        }
    }
}

private fun PaintBlendMode.label(strings: Strings): String = when (this) {
    PaintBlendMode.Normal -> strings.paintBlendNormal
    PaintBlendMode.Multiply -> strings.paintBlendMultiply
    PaintBlendMode.Screen -> strings.paintBlendScreen
}
