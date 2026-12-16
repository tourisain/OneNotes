package com.tourisain.onenotes.ui.paint

import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import android.content.Intent
import android.content.Context
import android.view.MotionEvent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tourisain.onenotes.domain.model.PaintBlendMode
import com.tourisain.onenotes.domain.model.PaintImageStore
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintTool
import com.tourisain.onenotes.domain.model.PaintVideoStore
import com.tourisain.onenotes.ui.assets.MaterialCatalog
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog as AlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings
import com.tourisain.onenotes.ui.theme.PaperPalette
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 画布页。
 *
 * 单指拖动 = 画；双指 = 缩放平移（第二根手指落下时正在画的那一笔作废）。
 * 笔画存的是**画布坐标**，缩放平移只改显示，不动存下来的数据。
 * 抬笔写一次库，离开页面再补写一次。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaintCanvasScreen(
    paintId: String,
    viewModel: PaintCanvasViewModel,
    onBack: () -> Unit,
    /** 当前色卡的笔刷颜色（素材中心选的）；null = 用默认那 4 个。 */
    brushColors: List<Pair<Int, String>>? = null,
    /** 素材中心选的纸张模板 id；空串 = 不套用。 */
    templateId: String = "",
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val state by viewModel.canvasState.collectAsStateWithLifecycle()
    // 背景色：没挑过就跟着主题的纸面色（深浅色主题各一份）。
    val backgroundColor = PaintPaperPolicy.resolveBackgroundColor(
        state.backgroundColor,
        PaperPalette.paperSurface(isSystemInDarkTheme()).toArgb(),
    )
    var showClearConfirm by remember { mutableStateOf(false) }
    var showLayers by remember { mutableStateOf(false) }
    var showBrushPanel by remember { mutableStateOf(false) }
    // 调色盘（笔片 / 色块 / 粗细）：默认收起，点底栏那个调色盘按钮才展开。
    var showPalette by remember { mutableStateOf(false) }
    // 组内选笔：画布上点「笔」时弹出来。
    var showBrushGroup by remember { mutableStateOf<PaintBrushGroup?>(null) }
    // 视频菜单（导入新的 / 放一个已经导入的）。
    var showVideoMenu by remember { mutableStateOf(false) }
    // 这一幅画里已经导入过的视频文件（菜单里挑）。
    var videoFiles by remember(paintId) { mutableStateOf<List<File>>(emptyList()) }
    // 拖动 / 缩放中的临时量：拖的时候先动这个，松手才写回画作（免得撤销栈被拖成一堆）。
    var videoDrag by remember { mutableStateOf(Offset.Zero) }
    var videoResize by remember { mutableStateOf<Float?>(null) }
    // 底栏 10 秒没人碰就自己藏起来 —— **只算底栏自己的操作**，画布上画多久都不算数。
    var bottomBarVisible by remember { mutableStateOf(true) }
    var barIdleJob by remember { mutableStateOf<Job?>(null) }
    val selectionColor = MaterialTheme.colorScheme.primary
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 底栏的空闲计时：每次碰它就重新计时，10 秒不动就藏起来。
    val touchBar: () -> Unit = {
        barIdleJob?.cancel()
        barIdleJob = scope.launch {
            delay(BOTTOM_BAR_IDLE_MS)
            // 笔组选框 / 笔面板开着的时候别藏底栏 —— 那是底栏自己的流程。
            // 藏了的话，用户选完笔回来第一笔点不出来（那一下只用来唤起底栏）。
            if (showBrushGroup == null && !showBrushPanel) bottomBarVisible = false
        }
    }
    LaunchedEffect(Unit) { touchBar() }
    // 导出 PNG：写进 cacheDir/exports，再交给系统分享（FileProvider 的 exports 路径已配好）。
    val shareExport: (ByteArray) -> Unit = { bytes ->
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                File(dir, "painting-${System.currentTimeMillis()}.png").apply { writeBytes(bytes) }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, strings.paintExportPng))
        }
    }
    // 已提交笔画的轮廓：算一次就够，不必每帧重算（几千个顶点/笔，每帧重算会掉帧）。
    // **按层记**：某一层改了笔迹，只有那一层重算 ——
    // 以前落一笔要把**所有**层的笔画重算一遍（几千笔的画作会明显掉帧）。
    val outlinesByLayer = state.layers.mapIndexed { index, layer ->
        // 键里带下标：备份里的图层 id 不可信，重复的 id 不能让 Compose 报「键已用过」而崩掉。
        key("$index:${layer.id}") { remember(layer.strokes) { layer.strokes.map { it.toPaintedStroke() } } }
    }
    // 图片层的位图：解码一次要几十毫秒，缓存住，别每帧重解。
    val imageCache = remember { PaintImageCache(PaintImageStore.dir(context.filesDir)) }
    // 解码好的图有几张：解好一张就 +1，触发重绘把新图画上去。
    var decodedCount by remember { mutableStateOf(0) }
    // 正在画的那一笔：每一帧都要重算（预测点也算进去 —— 笔画画在手指前面，更跟手）
    val activeOutline = state.activeStroke?.let { stroke ->
        stroke.copy(points = stroke.points + state.activePrediction)
            .toPaintedStroke(state.currentBrush.profile())
    }
    val selection = state.selection
    val move = state.move

    // ---------------- 视频浮窗 ----------------
    // 视频是图层里的一个对象：位置与大小存在 [PaintVideo] 里（贴纸=画布坐标，悬浮=屏幕坐标）。
    val videoLayer = PaintVideoPolicy.videoLayer(state.layers)
    val video = videoLayer?.video
    val videoTransform = state.transform
    // 屏幕像素 ↔ 画布像素的换算：贴纸要除以缩放比例，悬浮按 1:1。
    val videoScale = if (video != null && !video.floating) videoTransform.scale else 1f
    // 当前摆法（把拖动 / 缩放的临时量也算进来）。
    val shownVideo = video?.let {
        val moved = PaintVideoPolicy.moved(it, videoDrag.x / videoScale, videoDrag.y / videoScale)
        val resizing = videoResize
        if (resizing != null) {
            PaintVideoPolicy.resized(moved, resizing / videoScale)
        } else {
            moved
        }
    }?.let {
        PaintVideoPolicy.clampedToScreen(
            video = it,
            viewportWidth = videoTransform.viewportWidth,
            viewportHeight = videoTransform.viewportHeight,
        )
    }
    // 浮窗在屏幕上的位置与大小。
    val videoScreenPos = shownVideo?.let {
        if (it.floating) {
            Offset(it.x, it.y)
        } else {
            val point = videoTransform.canvasToScreen(it.x, it.y)
            Offset(point.x, point.y)
        }
    }
    val videoScreenWidth = shownVideo?.let {
        if (it.floating) it.width else it.width * videoTransform.scale
    } ?: 0f
    val videoScreenHeight = shownVideo?.let {
        if (it.floating) it.height else it.height * videoTransform.scale
    } ?: 0f

    // 某一层里被选中的笔画下标（正在拖的笔画要用位移后的版本画）。
    fun pickedStrokeIndices(layerIndex: Int): Set<Int> =
        selection?.picked
            ?.filter { it.layerIndex == layerIndex }
            ?.map { it.strokeIndex }
            ?.toSet()
            .orEmpty()

    // 调色板上的颜色：素材中心当前色卡里的颜色。
    // 点哪个色块就改**当前这支笔**的颜色。
    val colorOptions = (brushColors ?: paintBrushColorOptions(strings))
        .map { (color, label) -> color to label.ifBlank { strings.paintBrushColor } }
        .distinctBy { it.first }

    // 点「笔」：把素材中心应用的那一组摆出来挑。
    //
    // 以前是「第一次点静默用组、第二次点才弹选择」—— 用户反馈第二次点看不到那一组的其他笔。
    // 现在每次点都弹组内选择；第一次点顺带把这一组用上（三支并进笔列表）。
    // 素材中心还没应用过笔组（或那一组已经不存在了）时，退回笔面板（选任意一支 + 调手感）。
    val onBrushChipClick = {
        val applied = PaintBrushGroups.groupOf(state.appliedBrushGroupId)
        val active = PaintBrushGroups.groupOf(state.activeBrushGroupId)
        when {
            applied != null && applied.id != active?.id -> {
                viewModel.useBrushGroup(applied.id)
                showBrushGroup = applied
            }
            active != null -> showBrushGroup = active
            else -> showBrushPanel = true
        }
    }

    LaunchedEffect(paintId) {
        viewModel.load(paintId)
    }

    // 这一幅画里已经导入过的视频文件。
    LaunchedEffect(paintId) {
        videoFiles = withContext(Dispatchers.IO) { PaintVideoStore.list(context.filesDir, paintId) }
    }

    // 「导入视频」：系统选片器挑一个，复制进这一幅画的私有目录，然后放起来。
    val pickVideo = rememberPaintVideoUriPicker { uri ->
        viewModel.importVideo(uri) { ok ->
            if (!ok) {
                Toast.makeText(context, strings.importFileFailed, Toast.LENGTH_SHORT).show()
            } else {
                scope.launch {
                    videoFiles = withContext(Dispatchers.IO) {
                        PaintVideoStore.list(context.filesDir, paintId)
                    }
                }
            }
        }
    }

    // 素材中心选的纸张模板：画布加载完之后套上（纸型 + 底色）。
    LaunchedEffect(templateId, state.isLoaded) {
        if (templateId.isBlank() || !state.isLoaded) return@LaunchedEffect
        val template = MaterialCatalog.templateOf(templateId)
        if (state.paperType != template.paperType) {
            viewModel.setPaperType(template.paperType)
        }
        if (state.backgroundColor != template.backgroundColor) {
            viewModel.setBackgroundColor(template.backgroundColor)
        }
    }

    // **图片层的后台解码**。
    //
    // 解一张页图要几十毫秒，在主线程上解就是直接把画布卡死。
    // 所以：算出视口里有哪些图片层 → 后台线程解 → 解好了回调触发重绘。
    // 画布每帧只 [PaintImageCache.peek] 查缓存，绝不同步解码。
    LaunchedEffect(state.layers, state.transform, decodedCount) {
        if (!state.isLoaded) return@LaunchedEffect
        val transform = state.transform
        if (transform.viewportWidth <= 0f || transform.viewportHeight <= 0f) return@LaunchedEffect
        val topLeft = transform.screenToCanvas(0f, 0f)
        val bottomRight = transform.screenToCanvas(transform.viewportWidth, transform.viewportHeight)
        val visible = state.layers.filter {
            it.kind == PaintLayerKind.Image &&
                it.isVisible &&
                PaintLayerPolicy.isVisibleInViewport(
                    layer = it,
                    viewportLeft = topLeft.x,
                    viewportTop = topLeft.y,
                    viewportRight = bottomRight.x,
                    viewportBottom = bottomRight.y,
                )
        }
        if (visible.isEmpty()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            visible.forEach { layer ->
                val image = layer.image ?: return@forEach
                val decodeSize = maxOf(
                    (image.width * transform.scale).roundToInt(),
                    (image.height * transform.scale).roundToInt(),
                )
                imageCache.prefetch(layer, maxDecodeSize = decodeSize) {
                    // 解码线程上回调：通知界面重绘。
                    scope.launch { decodedCount++ }
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // 平板（≥600dp）或横屏：左侧竖排工具栏 + 右侧画布；其余走窄屏的两层底栏。
        val wideLayout = maxWidth >= 600.dp || maxWidth > maxHeight
        val toolActions = paintToolActions(
            state = state,
            vertical = wideLayout,
            onToolChange = { tool ->
                viewModel.setTool(tool)
                // 点「笔」＝挑笔：弹出素材中心应用的那一组的三支。
                if (tool == PaintTool.Pen) onBrushChipClick()
            },
            onCycleShape = viewModel::cycleShapeKind,
            paletteOpen = showPalette,
            onPalette = { showPalette = !showPalette },
            onSelectionModeChange = viewModel::setSelectionMode,
            onLayers = { showLayers = true },
            onVideo = { showVideoMenu = true },
            onExport = {
                viewModel.exportPng(backgroundColor) { bytes ->
                    if (bytes == null) {
                        Toast.makeText(context, strings.paintExportEmpty, Toast.LENGTH_SHORT).show()
                    } else {
                        shareExport(bytes)
                    }
                }
            },
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onClear = { showClearConfirm = true },
            onBack = { viewModel.saveNow(onBack) },
            onDeleteSelection = viewModel::deleteSelection,
            onClearSelection = viewModel::clearSelection,
        ).map { action ->
            // 底栏里的每个动作都重新计时（10 秒不动就藏起来）。
            // 这里**不能**用 pointerInput 挂在底栏上：那样会把笔片、色块这些
            // 控件的点击吃掉（它们在横向滚动条里）—— 改成动作自己调，最稳。
            PaintToolAction(action.icon, action.contentDescription, action.selected, action.enabled) {
                touchBar()
                action.onClick()
            }
        }
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            // 画布要铺到状态栏底下（状态栏透明），所以内容区不吃系统栏 inset ——
            // 底栏自己带 navigationBarsPadding，标题自己带 statusBarsPadding。
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                // 10 秒没碰底栏就藏起来；点画面中间把它唤回来。
                if (bottomBarVisible) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                    ) {
                        Column {
                            // 调色盘默认收起，点工具行的调色盘按钮才展开。
                            if (showPalette) {
                                PaintPaletteBar(
                                    brushColor = state.currentBrush.color,
                                    brushName = strings.lookup(state.currentBrush.nameKey),
                                    onBrushClick = { touchBar(); onBrushChipClick() },
                                    brushWidth = state.currentBrush.width,
                                    onBrushColorChange = { touchBar(); viewModel.setBrushColor(it) },
                                    onBrushWidthChange = { touchBar(); viewModel.setBrushWidth(it) },
                                    brushColors = colorOptions,
                                )
                            }
                            // 工具栏默认只占一行 —— 竖排那一列会占掉半屏高度。
                            PaintToolRow(actions = toolActions)
                        }
                    }
                }
            },
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        // 左右不留空：画纸要铺满整个可视区（留白会变成一条底色带）。
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    // 顶栏删了，标题挪到画布左上角 —— 窄屏宽屏都在同一个位置。
                    Text(
                        text = state.title.ifBlank { strings.paintCanvasTitle },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            // 状态栏透明了，标题要自己躲开（横屏时状态栏在左边）。
                            .statusBarsPadding()
                            .padding(8.dp),
                    )
                    // 画布还在加载：给一句提示，别让用户对着空白纸面以为坏了。
                    if (!state.isLoaded) {
                        Text(
                            text = strings.paintCanvasLoading,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    // 画读不出来：明说，别让用户以为是自己弄空了。
                    if (state.loadFailed) {
                        Text(
                            text = strings.paintCanvasLoadFailed,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            // 纸面是按「看得见的范围 + 240f 余量」画的，会画到画布外面去。
                            // 不裁剪的话，它会把左边那条竖排工具栏盖住（竖屏没工具栏，所以看不出来）。
                            .clipToBounds()
                            .onSizeChanged {
                                viewModel.onViewportChanged(it.width.toFloat(), it.height.toFloat())
                            }
                            // 画布还没加载完时不收手势：那时 layers 是空的，落笔会被静默丢掉，
                            // 用户看着就是「画不上」。
                            .pointerInput(state.tool, state.selectionMode, state.isLoaded, bottomBarVisible) {
                                if (!state.isLoaded) return@pointerInput
                                // 工具栏藏着的时候，点一下画面 = 唤起它（这一下不算落笔）。
                                val onTap: (() -> Unit)? = if (bottomBarVisible) {
                                    null
                                } else {
                                    {
                                        bottomBarVisible = true
                                        touchBar()
                                    }
                                }
                                awaitEachGesture {
                                    when {
                                        state.selectionMode -> selectGesture(viewModel, onTap)
                                        state.tool == PaintTool.Shape -> shapeGesture(viewModel, onTap)
                                        else -> drawGesture(viewModel, onTap)
                                    }
                                }
                            },
                    ) {
                        // 读一下 decodedCount：后台解码好一张图就 +1。
                        // **必须在这里读** —— 画布的 draw lambda 不读它的话，
                        // Compose 的强跳过会认为这次重组什么都没变，**画布不重绘**，
                        // 刚解出来的页面图就贴不上来（用户看到的现象：打开画作是白纸，
                        // 滑一下才出图）。在绘制阶段读它，变化的只是重绘，不牵动别的。
                        @Suppress("UNUSED_EXPRESSION")
                        decodedCount
                        val transform = state.transform
                        withTransform({
                            translate(transform.offsetX + size.width / 2f, transform.offsetY + size.height / 2f)
                            scale(transform.scale, transform.scale, pivot = Offset.Zero)
                        }) {
                            // 纸面跟着一起缩放平移：拖到边上能看到纸的边界，像一张无限大的纸
                            val topLeft = transform.screenToCanvas(0f, 0f)
                            val bottomRight = transform.screenToCanvas(size.width, size.height)
                            val margin = 240f
                            val paperLeft = topLeft.x - margin
                            val paperTop = topLeft.y - margin
                            val paperRight = bottomRight.x + margin
                            val paperBottom = bottomRight.y + margin
                            drawRect(
                                color = Color(backgroundColor),
                                topLeft = Offset(paperLeft, paperTop),
                                size = Size(
                                    paperRight - paperLeft,
                                    paperBottom - paperTop,
                                ),
                            )
                            // 纸面花纹：横线 / 方格 / 点阵。线的颜色从背景色推出来。
                            val paperLayout = PaintPaperPolicy.layout(
                                type = state.paperType,
                                left = paperLeft,
                                top = paperTop,
                                right = paperRight,
                                bottom = paperBottom,
                            )
                            val paperLineColor = Color(PaintPaperPolicy.lineColor(backgroundColor))
                            paperLayout.lines.forEach { line ->
                                drawLine(
                                    color = paperLineColor,
                                    start = Offset(line.x1, line.y1),
                                    end = Offset(line.x2, line.y2),
                                    strokeWidth = PaintPaperPolicy.LINE_WIDTH,
                                )
                            }
                            paperLayout.dots.forEach { dot ->
                                drawCircle(
                                    color = paperLineColor,
                                    radius = PaintPaperPolicy.DOT_RADIUS,
                                    center = Offset(dot.x, dot.y),
                                )
                            }
                            // 从底到顶逐层画，每层用自己的不透明度与混合模式。
                            // 视口外的层直接跳过 —— 二十多页的 PDF 全画一遍会把画布卡死。
                            state.layers.forEachIndexed { layerIndex, layer ->
                                if (!layer.isVisible) return@forEachIndexed
                                // 视频层不是画在纸上的东西（它是浮在画布上的播放器），这里跳过。
                                if (layer.kind == PaintLayerKind.Video) return@forEachIndexed
                                if (!PaintLayerPolicy.isVisibleInViewport(
                                        layer = layer,
                                        viewportLeft = topLeft.x,
                                        viewportTop = topLeft.y,
                                        viewportRight = bottomRight.x,
                                        viewportBottom = bottomRight.y,
                                    )
                                ) {
                                    return@forEachIndexed
                                }
                                // 图片层：整张图原样画出来。
                                if (layer.kind == PaintLayerKind.Image) {
                                    val image = layer.image
                                    // 只查缓存 —— 解码在后台线程（见上面的预加载）。
                                    // 要的尺寸按屏幕上的显示大小算：缩小时的原图纯属白解。
                                    val needSize = if (image == null) 0 else maxOf(
                                        (image.width * transform.scale).roundToInt(),
                                        (image.height * transform.scale).roundToInt(),
                                    )
                                    val bitmap = imageCache.peek(layer, minDecodeSize = needSize)
                                    if (image != null && bitmap != null) {
                                        drawImage(
                                            image = bitmap,
                                            dstOffset = IntOffset(
                                                image.x.roundToInt(),
                                                image.y.roundToInt(),
                                            ),
                                            dstSize = IntSize(
                                                image.width.roundToInt().coerceAtLeast(1),
                                                image.height.roundToInt().coerceAtLeast(1),
                                            ),
                                            alpha = layer.opacity,
                                        )
                                    }
                                    // 图上写的字迹要跟着图一起画出来（导入的资料上直接批注）。
                                    drawLayerStrokes(
                                        layer = layer,
                                        outlines = outlinesByLayer.getOrNull(layerIndex).orEmpty(),
                                        paperColor = Color(backgroundColor),
                                        pickedStrokes = pickedStrokeIndices(layerIndex),
                                        move = move,
                                    )
                                    return@forEachIndexed
                                }
                                // 文字层没有笔画轮廓，直接画文字。
                                if (layer.kind == PaintLayerKind.Text) {
                                    drawPaintText(layer, context)
                                    return@forEachIndexed
                                }
                                drawLayerStrokes(
                                    layer = layer,
                                    outlines = outlinesByLayer.getOrNull(layerIndex).orEmpty(),
                                    paperColor = Color(backgroundColor),
                                    pickedStrokes = pickedStrokeIndices(layerIndex),
                                    move = move,
                                )
                            }
                            // 正在画的那一笔画在最上面
                            activeOutline?.let {
                                drawPaintStroke(
                                    stroke = it,
                                    layerOpacity = 1f,
                                    layerBlendMode = PaintBlendMode.Normal,
                                    paperColor = Color(backgroundColor),
                                )
                            }
                            // 选区框
                            selection?.rect?.let { rect ->
                                drawRect(
                                    color = selectionColor.copy(alpha = 0.10f),
                                    topLeft = Offset(rect.left, rect.top),
                                    size = Size(rect.width, rect.height),
                                )
                                drawRect(
                                    color = selectionColor,
                                    topLeft = Offset(rect.left, rect.top),
                                    size = Size(rect.width, rect.height),
                                    style = Stroke(width = 3f),
                                )
                            }
                            // 正在拉的框
                            state.marquee?.let { rect ->
                                drawRect(
                                    color = selectionColor.copy(alpha = 0.08f),
                                    topLeft = Offset(rect.left, rect.top),
                                    size = Size(rect.width, rect.height),
                                )
                                drawRect(
                                    color = selectionColor,
                                    topLeft = Offset(rect.left, rect.top),
                                    size = Size(rect.width, rect.height),
                                    style = Stroke(width = 3f),
                                )
                            }
                            // 正在拉的形状：按当前笔刷颜色填一块预览
                            if (state.shapePreview.size >= 2) {
                                val path = Path()
                                state.shapePreview.forEachIndexed { index, point ->
                                    if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                                }
                                path.close()
                                drawPath(
                                    path = path,
                                    color = Color(PaintBrushPolicy.strokeColor(state.currentBrush)),
                                )
                            }
                        }
                        // 选区手柄画在屏幕空间：大小固定，不跟着画布缩放
                        (state.scalePreview ?: state.selection?.rect)?.let { rect ->
                            PaintShapePolicy.handles(rect).forEach { handle ->
                                val onScreen = transform.canvasToScreen(handle.x, handle.y)
                                val half = PaintShapePolicy.HANDLE_SIZE * transform.scale / 2f
                                drawRect(
                                    color = selectionColor,
                                    topLeft = Offset(onScreen.x - half, onScreen.y - half),
                                    size = Size(half * 2f, half * 2f),
                                )
                            }
                        }
                    }
                    // 视频浮窗：叠在画布上（不挡底栏），画布其余地方照样能落笔。
                    if (video != null && videoLayer != null && videoLayer.isVisible) {
                        val file = File(PaintVideoStore.paintingDir(context.filesDir, paintId), video.fileName)
                        if (file.exists()) {
                            PaintVideoPanel(
                                file = file,
                                boxWidth = videoScreenWidth,
                                boxHeight = videoScreenHeight,
                                floating = video.floating,
                                locked = video.locked,
                                dragDelta = videoDrag,
                                onDrag = { delta -> videoDrag += delta },
                                // 松手才写回画作 —— 拖着的时候撤销栈别被拖成一堆。
                                onDragEnd = {
                                    shownVideo?.let { viewModel.updateVideo(it) }
                                    videoDrag = Offset.Zero
                                },
                                resizeWidth = videoResize,
                                onResize = { delta -> videoResize = (videoResize ?: videoScreenWidth) + delta },
                                onResizeEnd = {
                                    shownVideo?.let { viewModel.updateVideo(it) }
                                    videoResize = null
                                },
                                onToggleLock = { viewModel.updateVideo(video.copy(locked = !video.locked)) },
                                onToggleFloating = {
                                    if (video.floating) {
                                        val point = videoTransform.screenToCanvas(video.x, video.y)
                                        viewModel.updateVideo(PaintVideoPolicy.toPaper(video, point.x, point.y))
                                    } else {
                                        val point = videoTransform.canvasToScreen(video.x, video.y)
                                        viewModel.updateVideo(PaintVideoPolicy.toFloating(video, point.x, point.y))
                                    }
                                },
                                onClose = { viewModel.setLayerVisible(videoLayer.id, false) },
                                onError = {
                                    Toast.makeText(context, strings.paintVideoFailed, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.offset {
                                    IntOffset(
                                        (videoScreenPos?.x ?: 0f).roundToInt(),
                                        (videoScreenPos?.y ?: 0f).roundToInt(),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(strings.paintClear) },
            text = { Text(strings.paintClearConfirm) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        viewModel.clearCanvas()
                    },
                ) {
                    Text(strings.paintClear)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(strings.cancel)
                }
            },
        )
    }

    if (showVideoMenu) {
        PaintVideoDialog(
            videos = videoFiles,
            onPick = { file ->
                showVideoMenu = false
                viewModel.setVideoFile(file.name)
            },
            onImport = {
                showVideoMenu = false
                pickVideo()
            },
            onDismiss = { showVideoMenu = false },
        )
    }

    if (showLayers) {
        PaintLayersSheet(
            layers = state.layers,
            activeLayerId = state.activeLayerId,
            onSelectLayer = viewModel::setActiveLayer,
            onToggleVisible = viewModel::setLayerVisible,
            onOpacityChange = viewModel::setLayerOpacity,
            onCycleBlendMode = viewModel::cycleLayerBlendMode,
            onAddLayer = viewModel::addLayer,
            onDeleteLayer = viewModel::deleteLayer,
            onMoveLayerUp = viewModel::moveLayerUp,
            onMoveLayerDown = viewModel::moveLayerDown,
            onDuplicateLayer = viewModel::duplicateLayer,
            onMergeLayerDown = viewModel::mergeLayerDown,
            onSetLayerText = viewModel::setLayerText,
            onDismiss = { showLayers = false },
        )
    }

    if (showBrushPanel) {
        PaintBrushPanel(
            brushes = state.brushes,
            currentBrush = state.currentBrush,
            onSelectBrush = viewModel::selectBrush,
            onBrushChange = viewModel::updateCurrentBrush,
            onDismiss = { touchBar(); showBrushPanel = false },
        )
    }

    // 组内选笔：只在这组的三支里挑。
    showBrushGroup?.let { group ->
        PaintBrushGroupDialog(
            group = group,
            currentBrushId = state.currentBrushId,
            onSelect = { id ->
                touchBar()
                viewModel.pickBrushFromGroup(group.id, id)
                showBrushGroup = null
            },
            onDismiss = { touchBar(); showBrushGroup = null },
        )
    }
}

/** 底栏没人碰多久就自己藏起来（毫秒）。 */
private const val BOTTOM_BAR_IDLE_MS = 10_000L

/**
 * 指针种类：Compose 的类型 → 自己的枚举（判定逻辑都在纯策略里）。
 *
 * 触控笔模式关着时，笔也当手指 —— 防误触、橡皮头、侧倒全部失效。
 */
private fun PointerInputChange.paintKind(stylusMode: Boolean): PaintPointerKind =
    PaintStylusPolicy.kindOf(
        when (type) {
            PointerType.Stylus -> PaintPointerKind.STYLUS
            PointerType.Eraser -> PaintPointerKind.ERASER
            else -> PaintPointerKind.FINGER
        },
        stylusMode,
    )

/** 这一帧这个指针是不是刚按下（Compose 1.10 没有 changedToDown() 了）。 */
private fun PointerInputChange.justPressed(): Boolean = pressed && !previousPressed

/**
 * 笔身侧倒的角度（度）。
 *
 * Compose 1.10 的 [PointerInputChange] 不带倾斜了，只能从原始 MotionEvent 读 ——
 * 读的是当前活动指针的值；手上没有笔时就是 0，行为跟以前一模一样。
 */
private fun PointerEvent.tiltDegrees(): Float =
    motionEvent?.getAxisValue(MotionEvent.AXIS_TILT) ?: 0f

/** 一笔的起点：跟的指针 + 它侧倒的角度。 */
private class StylusPointer(val change: PointerInputChange, val tiltDegrees: Float)

/**
 * 这一笔跟谁：**笔优先**（手掌落在屏上不算数）。
 *
 * 手上没有笔时才是手指 —— 只用手指的用户，行为跟以前一模一样。
 */
private suspend fun AwaitPointerEventScope.awaitStylusDown(stylusMode: Boolean): StylusPointer? {
    while (true) {
        val event = awaitPointerEvent()
        val pen = event.changes.firstOrNull {
            it.justPressed() && it.paintKind(stylusMode) != PaintPointerKind.FINGER
        }
        // 触控笔模式关着时笔没有「侧倒」这回事：倾角一律当 0。
        if (pen != null) return StylusPointer(pen, if (stylusMode) event.tiltDegrees() else 0f)
        val finger = event.changes.firstOrNull {
            it.justPressed() && it.paintKind(stylusMode) == PaintPointerKind.FINGER
        }
        // 笔在手上时，这一下是手掌 —— 不算，继续等笔。
        if (finger != null &&
            event.changes.none { it.pressed && it.paintKind(stylusMode) != PaintPointerKind.FINGER }
        ) {
            return StylusPointer(finger, if (stylusMode) event.tiltDegrees() else 0f)
        }
    }
}

/**
 * 双指缩放平移：画线 / 形状 / 选区三个模式共用。
 *
 * 返回 true = 这次事件被双指接管了（调用方要把自己那条单指会话作废）。
 *
 * 以前只有画线模式认双指 —— 切到形状或选区就没法缩放纸面了，
 * 而且捏合会在纸上留下一个莫名其妙的形状。
 */
private fun AwaitPointerEventScope.applyTransform(
    event: PointerEvent,
    viewModel: PaintCanvasViewModel,
    stylusMode: Boolean,
): Boolean {
    if (event.changes.count { it.pressed } < 2) return false
    // 笔在手上时不做缩放：手掌也是一根手指，它一碰屏幕就会误触双指缩放。
    if (event.changes.any { it.pressed && it.paintKind(stylusMode) != PaintPointerKind.FINGER }) return false
    viewModel.onTransform(
        zoomFactor = event.calculateZoom(),
        panX = event.calculatePan().x,
        panY = event.calculatePan().y,
        focusX = event.calculateCentroid().x,
        focusY = event.calculateCentroid().y,
    )
    event.changes.forEach { it.consume() }
    return true
}

/**
 * 画线手势：单指画线，双指缩放平移。
 *
 * [onTap] 非空 = 「只点了一下」时要回调（工具栏藏着时，点一下是用来唤起它的）。
 * 这时这一笔不算 —— 不在纸上留个点。
 */
private suspend fun AwaitPointerEventScope.drawGesture(
    viewModel: PaintCanvasViewModel,
    onTap: (() -> Unit)? = null,
) {
    val stylusMode = viewModel.canvasState.value.stylusModeEnabled
    val pointer = awaitStylusDown(stylusMode) ?: return
    var down = pointer.change
    down.consume()
    var kind = down.paintKind(stylusMode)
    var drawing = true
    var moved = false
    viewModel.onStrokeStart(
        down.position.x,
        down.position.y,
        down.uptimeMillis,
        PaintStylusPolicy.effectivePressure(down.pressure, pointer.tiltDegrees),
        PaintStylusPolicy.toolFor(kind, viewModel.canvasState.value.tool),
        stylus = kind != PaintPointerKind.FINGER,
    )
    while (true) {
        val event = awaitPointerEvent()
        if (applyTransform(event, viewModel, stylusMode)) {
            // 第二根手指：这一笔作废，改成缩放平移
            if (drawing) {
                viewModel.onStrokeCancel()
                drawing = false
            }
            continue
        }
        if (!drawing) {
            // 双指缩放期间剩下的单指事件都丢掉；手指全抬就退出，
            // 否则这个循环永远不结束，之后所有单指落笔都被吞掉（伸缩后写不出字的根因）。
            if (event.changes.none { it.pressed }) break
            continue
        }
        // 手掌：笔一落下，手指这一笔就作废，改跟笔。
        if (kind == PaintPointerKind.FINGER) {
            val pen = event.changes.firstOrNull {
                it.pressed && it.paintKind(stylusMode) != PaintPointerKind.FINGER
            }
            if (pen != null) {
                viewModel.onStrokeCancel()
                down = pen
                kind = pen.paintKind(stylusMode)
                moved = false
                pen.consume()
                viewModel.onStrokeStart(
                    pen.position.x,
                    pen.position.y,
                    pen.uptimeMillis,
                    PaintStylusPolicy.effectivePressure(pen.pressure, event.tiltDegrees()),
                    PaintStylusPolicy.toolFor(kind, viewModel.canvasState.value.tool),
                    stylus = kind != PaintPointerKind.FINGER,
                )
                continue
            }
        }
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) break
        if (change.positionChanged()) {
            moved = true
            change.consume()
            viewModel.onStrokeMove(
                change.position.x,
                change.position.y,
                change.uptimeMillis,
                PaintStylusPolicy.effectivePressure(
                    change.pressure,
                    if (stylusMode) event.tiltDegrees() else 0f,
                ),
            )
        }
    }
    if (drawing) {
        if (!moved && onTap != null) {
            // 只点了一下：这一笔不算（点一下是用来唤起工具栏的）。
            viewModel.onStrokeCancel()
            onTap()
        } else {
            viewModel.onStrokeEnd()
        }
    }
}

/**
 * 选择手势：先看是不是按在手柄上（缩放），再看是不是在选区里（搬动），都不是就拉新框。
 *
 * 双指一律交给 [applyTransform] 缩放平移。
 */
private suspend fun AwaitPointerEventScope.selectGesture(
    viewModel: PaintCanvasViewModel,
    onTap: (() -> Unit)? = null,
) {
    val stylusMode = viewModel.canvasState.value.stylusModeEnabled
    val down = awaitStylusDown(stylusMode)?.change ?: return
    down.consume()
    var moved = false
    val snapshot = viewModel.canvasState.value
    val handle = snapshot.selection?.let {
        PaintShapePolicy.hitHandleScreen(it.rect, snapshot.transform, down.position.x, down.position.y)
    } ?: -1
    // 单指会话：0 = 拖手柄，1 = 搬选区，2 = 拉新框。
    val mode = if (handle >= 0) {
        0
    } else {
        val current = snapshot.selection
        val downCanvas = snapshot.transform.screenToCanvas(down.position.x, down.position.y)
        val insideSelection = current != null &&
            downCanvas.x >= current.rect.left && downCanvas.x <= current.rect.right &&
            downCanvas.y >= current.rect.top && downCanvas.y <= current.rect.bottom
        if (insideSelection) 1 else 2
    }
    when (mode) {
        0 -> viewModel.onScaleStart(handle)
        1 -> viewModel.onMoveStart()
        else -> viewModel.onMarqueeStart(down.position.x, down.position.y)
    }
    var single = true
    while (true) {
        val event = awaitPointerEvent()
        if (applyTransform(event, viewModel, stylusMode)) {
            // 第二根手指：这一段单指会话作废，改成缩放平移。
            if (single) {
                endSelectSession(viewModel, mode)
                single = false
            }
            continue
        }
        if (!single) {
            if (event.changes.none { it.pressed }) break
            continue
        }
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) break
        if (change.positionChanged()) {
            moved = true
            change.consume()
            when (mode) {
                0 -> {
                    val point = viewModel.canvasState.value.transform
                        .screenToCanvas(change.position.x, change.position.y)
                    viewModel.onScaleBy(point.x, point.y)
                }
                1 -> viewModel.onMoveBy(
                    change.position.x - down.position.x,
                    change.position.y - down.position.y,
                )
                else -> viewModel.onMarqueeMove(change.position.x, change.position.y)
            }
        }
    }
    if (single) {
        endSelectSession(viewModel, mode)
        if (!moved && onTap != null) onTap()
    }
}

/** 结束选区手势的一段会话（拖手柄 / 搬选区 / 拉新框）。 */
private fun endSelectSession(viewModel: PaintCanvasViewModel, mode: Int) {
    when (mode) {
        0 -> viewModel.onScaleEnd()
        1 -> viewModel.onMoveEnd()
        else -> viewModel.onMarqueeEnd()
    }
}

/** 形状手势：按下记起点，拖动出预览，松手落成一笔；双指缩放平移。 */
private suspend fun AwaitPointerEventScope.shapeGesture(
    viewModel: PaintCanvasViewModel,
    onTap: (() -> Unit)? = null,
) {
    val stylusMode = viewModel.canvasState.value.stylusModeEnabled
    var down = awaitStylusDown(stylusMode)?.change ?: return
    down.consume()
    var kind = down.paintKind(stylusMode)
    viewModel.onShapeStart(down.position.x, down.position.y)
    var drawing = true
    var moved = false
    while (true) {
        val event = awaitPointerEvent()
        if (applyTransform(event, viewModel, stylusMode)) {
            // 第二根手指：这一笔作废（不然捏合会留下一个莫名其妙的形状）。
            if (drawing) {
                viewModel.onShapeCancel()
                drawing = false
            }
            continue
        }
        if (!drawing) {
            if (event.changes.none { it.pressed }) break
            continue
        }
        // 手掌：笔一落下，这一笔作废，改跟笔。
        if (kind == PaintPointerKind.FINGER) {
            val pen = event.changes.firstOrNull {
                it.pressed && it.paintKind(stylusMode) != PaintPointerKind.FINGER
            }
            if (pen != null) {
                viewModel.onShapeCancel()
                down = pen
                kind = pen.paintKind(stylusMode)
                moved = false
                pen.consume()
                viewModel.onShapeStart(pen.position.x, pen.position.y)
                continue
            }
        }
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) break
        if (change.positionChanged()) {
            moved = true
            change.consume()
            viewModel.onShapeMove(change.position.x, change.position.y)
        }
    }
    if (drawing) {
        if (!moved && onTap != null) {
            viewModel.onShapeCancel()
            onTap()
        } else {
            viewModel.onShapeEnd()
        }
    }
}

/**
 * 画一个文字层。
 *
 * 用 android.graphics 的 Paint 画（导出 PNG 时也是它，两边长得一样）。
 * 文字位置在画布坐标系里 —— 外面已经套了缩放平移，跟着一起变换。
 */
private fun DrawScope.drawPaintText(layer: PaintLayer, context: Context) {
    val text = layer.text
    if (text.content.isBlank()) return
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = text.color
        textSize = text.fontSize
        typeface = PaintFont.typeface(context, text.fontId)
        // 图层的不透明度与混合模式跟笔画层一样。
        alpha = (layer.opacity * 255).toInt().coerceIn(0, 255)
    }
    drawContext.canvas.nativeCanvas.drawText(text.content, text.x, text.y, paint)
}
