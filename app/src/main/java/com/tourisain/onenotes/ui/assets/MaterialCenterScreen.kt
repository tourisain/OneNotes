package com.tourisain.onenotes.ui.assets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tourisain.onenotes.domain.model.PaintPaperType
import com.tourisain.onenotes.ui.i18n.LocalStrings
import com.tourisain.onenotes.ui.i18n.Strings
import com.tourisain.onenotes.ui.paint.PaintBrushGroups
import com.tourisain.onenotes.ui.paint.PaintBrushPreview
import com.tourisain.onenotes.ui.paint.PaintPaperPolicy
import com.tourisain.onenotes.ui.paint.paintBackgroundColorOptions
import com.tourisain.onenotes.ui.paint.paintPaperTypeOptions

/**
 * 素材卡片的最小列宽。
 *
 * 手机竖屏（≈360dp）放不下两列 → 一列；平板 / 横屏放得下就自动多列。
 */
private val MATERIAL_GRID_MIN_WIDTH = 300.dp

/**
 * 纸型的本地化标签（素纸 / 横线 / 方格 / 点阵 / 康奈尔）。
 */
private fun paperTypeLabel(strings: Strings, type: PaintPaperType): String =
    paintPaperTypeOptions(strings).first { it.first == type }.second

/**
 * 底色的本地化标签（纸白 / 米黄 / 浅灰 / 天蓝 / 淡绿 …）。
 */
private fun paperColorLabel(strings: Strings, color: Int): String =
    paintBackgroundColorOptions(strings).first { it.first == color }.second

/**
 * 素材中心的页面外壳：返回栏 + 标题 + 内容插槽。
 *
 * 内容由 [MaterialCenterContent] 填进去 —— 外壳与内容分开，
 * 免得页面文件被内容撑爆。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaterialCenterScreen(
    onBack: () -> Unit,
    selectedBrushGroupId: String = "",
    onApplyBrushGroup: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = { MaterialCenterContent() },
) {
    val strings = LocalStrings.current
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                title = { Text(strings.paintMaterialCenter) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = strings.back)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            content()
        }
    }
}

/**
 * 素材中心的内容：顶部四个栏目（纸张模板 / 色卡 / 手写字体 / 笔盒），下面只显示当前栏目的内容。
 *
 * 页面自己不改画作 —— 「应用」只把 id 抛给调用方。
 * 选中态由调用方传进来（当前画作的模板 / 当前色卡 / 当前字体）。
 */
@Composable
fun MaterialCenterContent(
    selectedTemplateId: String = "",
    selectedPaletteId: String = "",
    selectedFontId: String = "",
    selectedBrushGroupId: String = "",
    onApplyTemplate: (String) -> Unit = {},
    onApplyPalette: (String) -> Unit = {},
    onApplyFont: (String) -> Unit = {},
    onApplyBrushGroup: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    var tab by remember { mutableStateOf(MaterialTab.Templates) }
    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tab.ordinal) {
            MaterialTab.entries.forEach { entry ->
                Tab(
                    selected = tab == entry,
                    onClick = { tab = entry },
                    text = { Text(text = entry.title(strings), maxLines = 1) },
                )
            }
        }
        LazyVerticalGrid(
            // 手机竖屏一列；平板 / 横屏自动多列（用不满的宽屏才浪费）。
            columns = GridCells.Adaptive(MATERIAL_GRID_MIN_WIDTH),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (tab) {
                MaterialTab.Templates -> {
                    items(MaterialCatalog.paperTemplates, key = { "template_${it.id}" }) { template ->
                        // 名字与说明由「纸型标签 · 底色标签」拼出来 —— 两个标签都是现成的 9 语言词条，
                        // 所以加模板不用再往 Strings 里加词条。
                        val typeLabel = paperTypeLabel(strings, template.paperType)
                        val colorLabel = paperColorLabel(strings, template.backgroundColor)
                        MaterialItemCard(
                            title = "$typeLabel · $colorLabel",
                            description = strings.materialTemplateFormat
                                .replace("%1", typeLabel)
                                .replace("%2", colorLabel),
                            preview = { PaperTemplatePreview(template) },
                            selected = template.id == selectedTemplateId,
                            applyLabel = strings.materialApply,
                            appliedLabel = strings.materialApplied,
                            onApply = { onApplyTemplate(template.id) },
                        )
                    }
                }
                MaterialTab.Palettes -> {
                    items(MaterialCatalog.colorPalettes, key = { "palette_${it.id}" }) { palette ->
                        MaterialItemCard(
                            title = strings.lookup(palette.nameKey),
                            description = strings.lookup(palette.descriptionKey),
                            preview = { ColorPalettePreview(palette) },
                            selected = palette.id == selectedPaletteId,
                            applyLabel = strings.materialApply,
                            appliedLabel = strings.materialApplied,
                            onApply = { onApplyPalette(palette.id) },
                        )
                    }
                }
                MaterialTab.Fonts -> {
                    item(key = "section_fonts_license", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = strings.materialFontLicense,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(MaterialCatalog.handwritingFonts, key = { "font_${it.id}" }) { font ->
                        val name = strings.lookup(font.nameKey)
                        MaterialItemCard(
                            title = name,
                            description = strings.lookup(font.descriptionKey),
                            preview = { FontPreview(name = name, fontId = font.id) },
                            selected = font.id == selectedFontId,
                            applyLabel = strings.materialApply,
                            appliedLabel = strings.materialApplied,
                            onApply = { onApplyFont(font.id) },
                        )
                    }
                }
                MaterialTab.Brushes -> {
                    items(PaintBrushGroups.groups, key = { it.id }) { group ->
                        MaterialItemCard(
                            title = strings.lookup(group.nameKey),
                            description = group.brushes.joinToString(" · ") { strings.lookup(it.nameKey) },
                            preview = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    group.brushes.forEach { brush ->
                                        PaintBrushPreview(brush, width = 56.dp, height = 34.dp)
                                    }
                                }
                            },
                            selected = group.id == selectedBrushGroupId,
                            applyLabel = strings.materialApply,
                            appliedLabel = strings.materialApplied,
                            onApply = { onApplyBrushGroup(group.id) },
                        )
                    }
                }
            }
        }
    }
}

/** 素材中心的四个栏目。 */
private enum class MaterialTab {
    Templates,
    Palettes,
    Fonts,
    Brushes;

    fun title(strings: Strings): String = when (this) {
        Templates -> strings.materialPaperTemplates
        Palettes -> strings.materialColorPalettes
        Fonts -> strings.materialHandwritingFonts
        Brushes -> strings.materialBrushBox
    }
}

/** 素材中心还没做完时的占位（接线完成后可以删掉）。 */
@Composable
internal fun MaterialCenterPlaceholder(modifier: Modifier = Modifier) {
    val strings = LocalStrings.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = strings.paintCenterComingSoon,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 一项素材：预览 + 名字 + 说明 + 应用按钮。 */
@Composable
private fun MaterialItemCard(
    title: String,
    description: String,
    preview: @Composable () -> Unit,
    selected: Boolean,
    applyLabel: String,
    appliedLabel: String,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                preview()
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = appliedLabel,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            TextButton(onClick = onApply) {
                Text(applyLabel)
            }
        }
    }
}

/** 纸张预览：底色 + 纸面花纹（花纹算法直接复用画布那套，两边长得一样）。 */
@Composable
private fun PaperTemplatePreview(template: PaperTemplate, modifier: Modifier = Modifier) {
    val lineColor = Color(PaintPaperPolicy.lineColor(template.backgroundColor))
    Canvas(
        modifier = modifier
            .size(width = 88.dp, height = 64.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(template.backgroundColor)),
    ) {
        val layout = PaintPaperPolicy.layout(
            type = template.paperType,
            left = 0f,
            top = 0f,
            right = size.width,
            bottom = size.height,
        )
        layout.lines.forEach { line ->
            drawLine(
                color = lineColor,
                start = Offset(line.x1, line.y1),
                end = Offset(line.x2, line.y2),
                strokeWidth = 1.2f * density,
            )
        }
        layout.dots.forEach { dot ->
            drawCircle(
                color = lineColor,
                radius = 2f * density,
                center = Offset(dot.x, dot.y),
            )
        }
    }
}

/** 色卡预览：一排颜色块。 */
@Composable
private fun ColorPalettePreview(palette: ColorPalette, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        palette.colors.forEach { color ->
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(color)),
            )
        }
    }
}

/** 字体预览：用这个字体渲染名字本身。 */
@Composable
private fun FontPreview(name: String, fontId: String, modifier: Modifier = Modifier) {
    Text(
        text = name,
        fontFamily = rememberAssetFontFamily(fontId),
        style = MaterialTheme.typography.titleLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.width(120.dp),
    )
}
