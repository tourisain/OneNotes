package com.tourisain.onenotes.ui.paint

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LineWeight
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tourisain.onenotes.domain.model.PaintPaperType
import com.tourisain.onenotes.domain.model.PaintStrokeKind
import com.tourisain.onenotes.domain.model.PaintTool
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog as AlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings
import com.tourisain.onenotes.ui.i18n.Strings
import kotlin.math.roundToInt

/** 工具按钮的命中区。 */
/**
 * 工具按钮的**视觉**尺寸。
 *
 * 视觉上压到原来的一半（48dp → 24dp），但**命中区仍是 48dp**（见 [PAINT_TOOL_TOUCH_SIZE]）——
 * 触控目标不能因为「看起来小」就变小，那是无障碍底线。
 */
private val PAINT_TOOL_BUTTON_SIZE = 24.dp

/** 工具图标的视觉尺寸：原来是 8dp，现在**增大一倍**到 16dp。 */
private val PAINT_TOOL_ICON_SIZE = 16.dp

/**
 * 工具按钮与色块的**命中区**：48dp。
 *
 * 视觉尺寸与命中区是分开的两层 —— 看起来小，但手指好按。
 */
private val PAINT_TOOL_TOUCH_SIZE = 48.dp

/**
 * 颜色色块的直径。
 *
 * 与工具图标同尺寸（[PAINT_TOOL_ICON_SIZE]）—— 调色板条在工具行上面，
 * 两层用同一种视觉大小，看起来才像一套；命中区仍是 48dp。
 */
private val PAINT_COLOR_SWATCH_SIZE = PAINT_TOOL_ICON_SIZE

/** 粗细滑杆的宽度：要能拖着调，72dp 太短了。 */
private val PAINT_WIDTH_SLIDER_WIDTH = 168.dp

/** 笔面板的宽度（居中的小对话框）。 */
private val PAINT_BRUSH_PANEL_WIDTH = 320.dp

/** 画笔颜色：石墨 / 绯红 / 靛蓝 / 琥珀。名字直接复用现成的 9 语言颜色词条。 */
internal fun paintBrushColorOptions(strings: Strings): List<Pair<Int, String>> = listOf(
    0xFF1D1B18.toInt() to strings.colorGraphite,
    0xFFB4451F.toInt() to strings.colorCrimson,
    0xFF2C4A6B.toInt() to strings.colorIndigo,
    0xFF8A6A3D.toInt() to strings.colorAmber,
)

/** 纸张类型：素纸 / 横线 / 方格 / 点阵。名字复用现成的 9 语言词条。 */
internal fun paintPaperTypeOptions(strings: Strings): List<Pair<PaintPaperType, String>> = listOf(
    PaintPaperType.Blank to strings.blank,
    PaintPaperType.Ruled to strings.lined,
    PaintPaperType.Grid to strings.grid,
    PaintPaperType.Dots to strings.dots,
    PaintPaperType.Cornell to strings.paperCornell,
)

/** 背景色预设：纸白 / 米黄 / 浅灰 / 淡蓝 / 淡绿。 */
internal fun paintBackgroundColorOptions(strings: Strings): List<Pair<Int, String>> = listOf(
    PaintPaperPolicy.PAPER_WHITE to strings.paintPaperWhite,
    0xFFF6EEDC.toInt() to strings.paintPaperCream,
    0xFFECEEEF.toInt() to strings.paintPaperGrey,
    0xFFE3EDF7.toInt() to strings.colorSky,
    0xFFE4EFE2.toInt() to strings.colorGreen,
    0xFFF6E3E8.toInt() to strings.colorSakura,
    0xFFECE7F6.toInt() to strings.colorViolet,
    0xFFF1E4C9.toInt() to strings.colorGold,
    0xFF2F2C28.toInt() to strings.colorGraphite,
)

/** 工具栏上的一个动作。 */
internal class PaintToolAction(
    val icon: ImageVector,
    val contentDescription: String,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * 工具动作表：窄屏横排、宽屏竖排用的是同一份，只是顺序不同。
 *
 * 返回键排最前：顶栏删了以后它是唯一的返回入口，
 * 竖排要滚动、横排要拖到底才找得到它。
 * 窄屏其余按撤销/重做在前（不滚动就能看到）；宽屏按常见绘画软件的顺序排在预设后面。
 */
@Composable
internal fun paintToolActions(
    state: PaintCanvasState,
    vertical: Boolean,
    onToolChange: (PaintTool) -> Unit,
    onCycleShape: () -> Unit,
    /** 调色盘现在开着吗（开着时那个按钮高亮）。 */
    paletteOpen: Boolean,
    /** 点调色盘按钮：展开 / 收起上面那行。 */
    onPalette: () -> Unit,
    onSelectionModeChange: (Boolean) -> Unit,
    onLayers: () -> Unit,
    /** 「视频」：开视频菜单（导入 / 选一个来放）。 */
    onVideo: () -> Unit,
    onExport: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    onDeleteSelection: () -> Unit,
    onClearSelection: () -> Unit,
): List<PaintToolAction> {
    val strings = LocalStrings.current
    val pen = PaintToolAction(
        icon = Icons.Outlined.Brush,
        contentDescription = strings.paintPen,
        selected = state.tool == PaintTool.Pen,
    ) { onToolChange(PaintTool.Pen) }
    // 调色盘：点一下才展开上面那行（笔片 / 色块 / 粗细）。
    val palette = PaintToolAction(
        icon = Icons.Outlined.Palette,
        contentDescription = strings.paintPalette,
        selected = paletteOpen,
        onClick = onPalette,
    )
    val eraser = PaintToolAction(
        icon = Icons.AutoMirrored.Outlined.Backspace,
        contentDescription = strings.paintEraser,
        selected = state.tool == PaintTool.Eraser,
    ) { onToolChange(PaintTool.Eraser) }
    val shape = PaintToolAction(
        icon = when (state.shapeKind) {
            PaintStrokeKind.Ellipse -> Icons.Outlined.Circle
            PaintStrokeKind.Line -> Icons.Outlined.Remove
            else -> Icons.Outlined.CropSquare
        },
        contentDescription = strings.paintShapeTool,
        selected = state.tool == PaintTool.Shape,
        onClick = onCycleShape,
    )
    val select = PaintToolAction(
        icon = Icons.Outlined.CropFree,
        contentDescription = strings.paintSelect,
        selected = state.selectionMode,
    ) { onSelectionModeChange(!state.selectionMode) }
    val layers = PaintToolAction(
        icon = Icons.Outlined.Layers,
        contentDescription = strings.layers,
        onClick = onLayers,
    )
    val undo = PaintToolAction(
        icon = Icons.AutoMirrored.Outlined.Undo,
        contentDescription = strings.undo,
        enabled = state.canUndo,
        onClick = onUndo,
    )
    val redo = PaintToolAction(
        icon = Icons.AutoMirrored.Outlined.Redo,
        contentDescription = strings.redo,
        enabled = state.canRedo,
        onClick = onRedo,
    )
    val video = PaintToolAction(
        icon = Icons.Outlined.Movie,
        contentDescription = strings.paintVideo,
        onClick = onVideo,
    )
    val export = PaintToolAction(
        icon = Icons.Outlined.FileDownload,
        contentDescription = strings.paintExportPng,
        onClick = onExport,
    )
    val clear = PaintToolAction(
        icon = Icons.Outlined.DeleteSweep,
        contentDescription = strings.paintClear,
        onClick = onClear,
    )
    val back = PaintToolAction(
        icon = Icons.AutoMirrored.Outlined.ArrowBack,
        contentDescription = strings.back,
        onClick = onBack,
    )
    val selectionActions = if (state.selection != null) {
        listOf(
            PaintToolAction(
                icon = Icons.Outlined.Delete,
                contentDescription = strings.deleteSelection,
                onClick = onDeleteSelection,
            ),
            PaintToolAction(
                icon = Icons.Outlined.Close,
                contentDescription = strings.cancel,
                onClick = onClearSelection,
            ),
        )
    } else {
        emptyList()
    }
    return if (vertical) {
        // 宽屏竖排：常用工具在前面。
        listOf(back, pen, palette, eraser, shape, select) +
            selectionActions +
            listOf(layers, video, undo, redo, export, clear)
    } else {
        listOf(back) +
            selectionActions +
            listOf(undo, redo, pen, palette, eraser, shape, select, layers, video, export, clear)
    }
}

/**
 * 调色板条：笔片 + 颜色色块 + 粗细滑杆。
 *
 * 笔片 = 当前那支笔（名字 + 颜色）：点它先用素材中心应用的那一组笔，
 * 再点一次在组里三支里挑。
 *
 * 颜色块改的是**当前这支笔**的颜色（色块集合 = 当前色卡的颜色）。
 *
 * 「笔刷预设」与「纸张」两个按钮已从这条删掉：预设的功能在笔面板里，
 * 纸张的入口挪到了工具行（[paintToolActions]）。
 *
 * 窄屏放底栏上层，宽屏放画布底部。
 *
 * 横向可滚动：窄屏（360dp 那种）本来就装不下全部控件，滚动比裁掉强。
 */
@Composable
internal fun PaintPaletteBar(
    brushColor: Int,
    /** 当前笔的名字（笔片上显示）。 */
    brushName: String,
    /** 点笔片：用素材中心应用的那一组笔，或在组里挑一支。 */
    onBrushClick: () -> Unit,
    brushWidth: Float,
    onBrushColorChange: (Int) -> Unit,
    onBrushWidthChange: (Float) -> Unit,
    /** 当前色卡的颜色（素材中心选的）；null = 用默认那 4 个。 */
    brushColors: List<Pair<Int, String>>? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // 当前笔：笔片（名字 + 颜色）。点它 = 用 / 换笔组。
        PaintBrushChip(
            name = brushName,
            color = brushColor,
            onClick = onBrushClick,
        )
        Spacer(Modifier.width(8.dp))
        // 颜色来自当前色卡（素材中心选的）；没选就用默认那 4 个。
        (brushColors ?: paintBrushColorOptions(strings)).forEach { (color, label) ->
            PaintColorSwatch(
                color = color,
                label = label,
                isSelected = color == brushColor,
                onClick = { onBrushColorChange(color) },
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Outlined.LineWeight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(PAINT_TOOL_ICON_SIZE),
        )
        Slider(
            value = brushWidth.coerceIn(PAINT_BRUSH_MIN_WIDTH, PAINT_BRUSH_MAX_WIDTH),
            onValueChange = { onBrushWidthChange(it) },
            valueRange = PAINT_BRUSH_MIN_WIDTH..PAINT_BRUSH_MAX_WIDTH,
            modifier = Modifier
                .width(PAINT_WIDTH_SLIDER_WIDTH)
                .semantics { contentDescription = strings.width },
        )
        // 数值：只看滑杆不知道现在多粗，写个数出来。
        Text(
            text = brushWidth.roundToInt().toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

/**
 * 笔面板：选笔 + 调当前笔的五个参数。
 *
 * 选中即生效，滑杆一动就写回偏好 —— 这个面板只是入口，不做「应用/取消」。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PaintBrushPanel(
    brushes: List<PaintBrush>,
    currentBrush: PaintBrush,
    onSelectBrush: (String) -> Unit,
    onBrushChange: (PaintBrush) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.width(PAINT_BRUSH_PANEL_WIDTH),
        title = {
            Text(
                text = strings.paintBrushSelect,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    brushes.forEach { brush ->
                        FilterChip(
                            selected = brush.id == currentBrush.id,
                            onClick = { onSelectBrush(brush.id) },
                            label = { Text(text = strings.lookup(brush.nameKey), maxLines = 1) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color(brush.color)),
                                )
                            },
                            // FilterChip 默认只有 32dp 高，触摸目标按规矩抬到 48dp。
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                BrushParameterSlider(
                    label = strings.paintBrushStability,
                    value = currentBrush.stability,
                    onChange = { onBrushChange(currentBrush.copy(stability = it)) },
                )
                BrushParameterSlider(
                    label = strings.paintBrushTipSharpness,
                    value = currentBrush.tipSharpness,
                    onChange = { onBrushChange(currentBrush.copy(tipSharpness = it)) },
                )
                BrushParameterSlider(
                    label = strings.pressureSensitivity,
                    value = currentBrush.pressureSensitivity,
                    onChange = { onBrushChange(currentBrush.copy(pressureSensitivity = it)) },
                )
                BrushParameterSlider(
                    label = strings.width,
                    value = currentBrush.width,
                    valueRange = PAINT_BRUSH_MIN_WIDTH..PAINT_BRUSH_MAX_WIDTH,
                    onChange = { onBrushChange(currentBrush.copy(width = it)) },
                )
                BrushParameterSlider(
                    label = strings.paintBrushConcentration,
                    value = currentBrush.concentration,
                    onChange = { onBrushChange(currentBrush.copy(concentration = it)) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.close)
            }
        },
    )
}

/** 笔参数滑杆：一条标签 + 一根滑杆，命中区 48dp。 */
@Composable
private fun BrushParameterSlider(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onChange,
            valueRange = valueRange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = label },
        )
    }
}

/**
 * 当前笔的笔片：颜色 + 笔名。
 *
 * 点它 = 用素材中心应用的那一组笔；再点一次 = 在组里三支里挑。
 */
@Composable
private fun PaintBrushChip(
    name: String,
    color: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .heightIn(min = PAINT_TOOL_TOUCH_SIZE)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(PAINT_COLOR_SWATCH_SIZE)
                .clip(CircleShape)
                .background(Color(color)),
        )
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

/** 颜色色块：32dp 圆点，选中的套一圈 primary 描边。 */
@Composable
private fun PaintColorSwatch(
    color: Int,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(PAINT_TOOL_TOUCH_SIZE)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = isSelected
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(PAINT_COLOR_SWATCH_SIZE)
                .clip(CircleShape)
                .background(Color(color))
                .then(
                    if (isSelected) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    } else {
                        Modifier
                    }
                ),
        )
    }
}

/** 窄屏底部的工具行。 */
@Composable
internal fun PaintToolRow(
    actions: List<PaintToolAction>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        actions.forEach { action ->
            PaintToolButton(
                icon = action.icon,
                contentDescription = action.contentDescription,
                isSelected = action.selected,
                enabled = action.enabled,
                onClick = action.onClick,
            )
        }
    }
}

/**
 * 工具按钮：48dp 命中区，选中时图标用 primary 着色，底下垫一层形状层级的底。
 *
 * 三层尺寸各管各的：命中区 48dp（手指好按）、视觉底衬 24dp（按钮看起来小一半）、
 * 图标 16dp（图标看起来大了一倍）。
 */
@Composable
internal fun PaintToolButton(
    icon: ImageVector,
    contentDescription: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Box(
        modifier = Modifier
            .size(PAINT_TOOL_TOUCH_SIZE)
            .semantics { this.selected = isSelected },
        contentAlignment = Alignment.Center,
    ) {
        // 视觉底衬：只有它缩小到 24dp，命中区仍然是外面的 48dp。
        Box(
            modifier = Modifier
                .size(PAINT_TOOL_BUTTON_SIZE)
                .clip(MaterialTheme.shapes.small)
                .background(
                    if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                ),
        )
        IconButton(onClick = onClick, enabled = enabled) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(PAINT_TOOL_ICON_SIZE),
                tint = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}
