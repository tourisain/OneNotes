package com.tourisain.onenotes.ui.paint

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tourisain.onenotes.core.TimeProvider
import com.tourisain.onenotes.data.repository.PaintRepository
import com.tourisain.onenotes.data.settings.SettingsRepository
import com.tourisain.onenotes.domain.model.PaintDocument
import com.tourisain.onenotes.domain.model.PaintImageStore
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintPaperType
import com.tourisain.onenotes.domain.model.PaintPoint
import com.tourisain.onenotes.domain.model.PaintStroke
import com.tourisain.onenotes.domain.model.PaintStrokeKind
import com.tourisain.onenotes.domain.model.PaintTool
import com.tourisain.onenotes.domain.model.PaintVideo
import com.tourisain.onenotes.domain.model.PaintVideoStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 形状工具能画哪几种。 */
internal val PAINT_SHAPE_KINDS = listOf(
    PaintStrokeKind.Rectangle,
    PaintStrokeKind.Ellipse,
    PaintStrokeKind.Line,
)

private const val ERASER_WIDTH = 28f
private const val DEFAULT_BRUSH_COLOR = 0xFF1D1B18.toInt()

/** 默认选中的那支笔。 */
private const val DEFAULT_BRUSH_ID = "graphite"

/** 笔的粗细范围（画布像素）。 */
const val PAINT_BRUSH_MIN_WIDTH = 1f
const val PAINT_BRUSH_MAX_WIDTH = 40f

/** 绘画世界首页：画作列表。 */
@HiltViewModel
class PaintWorkspaceViewModel @Inject constructor(
    private val paintRepository: PaintRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val documents: StateFlow<List<PaintDocument>> = paintRepository.observeDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun deleteDocument(id: String) {
        viewModelScope.launch {
            runCatching { paintRepository.deleteDocument(id) }
            // 画没了，图片和视频也别留着占地方。
            PaintImageStore.deleteForPainting(context.filesDir, id)
            PaintVideoStore.deleteForPainting(context.filesDir, id)
        }
    }

    /** 改名：只改标题，画布内容原样存回去。 */
    fun renameDocument(id: String, title: String) {
        viewModelScope.launch {
            runCatching {
                val document = paintRepository.getDocument(id) ?: return@runCatching
                paintRepository.saveDocument(document.copy(title = title))
            }
        }
    }

    /** 批量删除：一幅一幅删，删掉一幅算一幅，失败不影响后面的。 */
    fun deleteDocuments(ids: List<String>) {
        viewModelScope.launch {
            ids.forEach { id ->
                runCatching { paintRepository.deleteDocument(id) }
                PaintImageStore.deleteForPainting(context.filesDir, id)
                PaintVideoStore.deleteForPainting(context.filesDir, id)
            }
        }
    }

    /**
     * 批量导出：每幅画渲染成一张 PNG。
     *
     * 渲染要真 Bitmap，放后台线程；空画布（没东西可导出）直接跳过。
     *
     * @param themePaperColor 没挑过背景色的画作跟着它走（跟画布页用的是同一份纸面色）。
     */
    fun exportDocuments(
        ids: List<String>,
        themePaperColor: Int,
        onReady: (List<PaintExportFile>) -> Unit,
    ) {
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) {
                runCatching {
                    ids.mapIndexedNotNull { index, id ->
                        val document = runCatching { paintRepository.getDocument(id) }.getOrNull()
                            ?: return@mapIndexedNotNull null
                        val background = PaintPaperPolicy.resolveBackgroundColor(
                            document.backgroundColor,
                            themePaperColor,
                        )
                        val plan = PaintExportPolicy.plan(document.layers, document.paperType, background)
                            ?: return@mapIndexedNotNull null
                        val bytes = PaintExporter.renderPng(plan, PaintImageStore.dir(context.filesDir)) { fontId ->
                            PaintFont.typeface(context, fontId)
                        } ?: return@mapIndexedNotNull null
                        PaintExportFile(
                            name = "painting-${index + 1}-${System.currentTimeMillis()}.png",
                            bytes = bytes,
                        )
                    }
                }.getOrDefault(emptyList())
            }
            onReady(files)
        }
    }
}

/** 导出结果：文件名 + PNG 字节。 */
class PaintExportFile(val name: String, val bytes: ByteArray)

data class PaintCanvasState(
    val documentId: String = "",
    val title: String = "",
    val createdAt: Long = 0L,
    /** 归属哪个笔记库；空串 = 未分类。保存时必须原样写回，弄丢笔记就从库里逃回未分类。 */
    val notebookId: String = "",
    /** 从底到顶。 */
    val layers: List<PaintLayer> = emptyList(),
    val activeLayerId: String = "",
    val activeStroke: PaintStroke? = null,
    /** 正在画的那一笔的预测点：手指还没追上，先把笔画画出去。 */
    val activePrediction: List<PaintPoint> = emptyList(),
    val tool: PaintTool = PaintTool.Pen,
    /** 触控笔模式：关掉以后笔按手指处理（防误触 / 橡皮头 / 侧倒全失效）。 */
    val stylusModeEnabled: Boolean = true,
    /** 形状工具当前画哪一种。 */
    val shapeKind: PaintStrokeKind = PaintStrokeKind.Rectangle,
    /** 正在拖的那个形状（带着按下的原点）。 */
    val shapeDrag: PaintShapeDrag? = null,
    /** 正在拉的形状（预览点列）。 */
    val shapePreview: List<PaintPoint> = emptyList(),
    /** 缩放平移。笔画存的是画布坐标，变换只影响显示。 */
    val transform: PaintCanvasTransform = PaintCanvasTransform(),
    /** 所有笔（存在偏好里，退出重进还在）。 */
    val brushes: List<PaintBrush> = defaultPaintBrushes(),
    /** 当前用的那支笔。 */
    val currentBrushId: String = DEFAULT_BRUSH_ID,
    /** 画布正在用的笔组 id（空串 = 还没用）。 */
    val activeBrushGroupId: String = "",
    /** 素材中心应用了哪一组笔（空串 = 没应用）。 */
    val appliedBrushGroupId: String = "",
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    /** 选择模式：开着的时候画布拖动是「框选」而不是「画线」。 */
    val selectionMode: Boolean = false,
    val selection: PaintSelection? = null,
    /** 正在拉的那个框。 */
    val marquee: PaintBounds? = null,
    /** 正在拖动的位移（预览用）。 */
    val move: PaintMove? = null,
    /** 正在缩放的手柄下标，-1 = 没在缩放。 */
    val scaleHandle: Int = -1,
    /** 缩放中的框预览。 */
    val scalePreview: PaintBounds? = null,
    /** 缩放中的变换（松手时落到笔画上）。 */
    val scaleTransform: PaintTransform = PaintTransform(),
    /** 纸张类型（背景花样）。 */
    val paperType: PaintPaperType = PaintPaperType.Blank,
    /** 画布背景色。[PaintPaperType.FOLLOW_THEME_BACKGROUND] = 跟随主题纸面色。 */
    val backgroundColor: Int = PaintPaperType.FOLLOW_THEME_BACKGROUND,
    val isLoaded: Boolean = false,
    /**
     * 这幅画**读不出来**（密文解不开、内容行太大）。
     *
     * 这种情况下画布只显示一片空白，而且**不许写回** ——
     * 拿空白盖掉原件就是数据丢失。
     */
    val loadFailed: Boolean = false,
) {
    /**
     * 能不能写回库。
     *
     * 读不出来（密文坏了、内容行太大）时一律**不写** ——
     * 拿空白盖掉原件就是数据丢失。
     */
    val canWriteBack: Boolean
        get() = documentId.isNotBlank() && !loadFailed

    /**
     * 正在落笔的图层。找不到就落到最上面那层 —— 绝不让用户无处可画。
     */
    val activeLayer: PaintLayer?
        get() = PaintLayerPolicy.activeLayer(layers, activeLayerId)

    /**
     * 当前笔。找不到就用第一支 —— 绝不让用户无处可画。
     *
     * 笔的颜色与粗细都从这儿来：工具栏不再是所有笔共用一套颜色。
     */
    val currentBrush: PaintBrush
        get() = brushes.firstOrNull { it.id == currentBrushId }
            ?: brushes.firstOrNull()
            ?: defaultPaintBrushes().first()
}

/**
 * 画布页的状态机。
 *
 * 落笔 → 移动 → 抬笔就写一次库；离开页面再补写一次。
 * 笔画级撤销重做走 [PaintUndoStack]，缩放平移走 [PaintCanvasTransform]。
 */
@HiltViewModel
class PaintCanvasViewModel @Inject constructor(
    private val paintRepository: PaintRepository,
    private val timeProvider: TimeProvider,
    private val settingsRepository: SettingsRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val state = MutableStateFlow(PaintCanvasState())
    val canvasState: StateFlow<PaintCanvasState> = state.asStateFlow()

    private val undoStack = PaintUndoStack<PaintLayer>()
    private val writeMutex = Mutex()
    private var pendingSave: Job? = null
    private var loadedId: String? = null

    /** 正在落笔的点列：稳定与美化从它算，算完的结果才进状态。 */
    private val strokeBuffer = PaintStrokeBuffer()

    init {
        // 笔列表与当前选中的笔存在偏好里：退出再进来还是上次那几支、上次那支在用。
        viewModelScope.launch {
            val preferences = settingsRepository.preferences.first()
            val brushes = PaintBrushCodec.decode(preferences.brushesJson)
            val currentId = preferences.currentBrushId
                .takeIf { id -> brushes.any { it.id == id } }
                ?: brushes.firstOrNull()?.id
                ?: DEFAULT_BRUSH_ID
            state.update { it.copy(brushes = brushes, currentBrushId = currentId) }
        }
        // 素材中心应用了哪一组笔：画布这边盯着，点「笔」时才知道该用哪一组。
        viewModelScope.launch {
            settingsRepository.preferences
                .map { it.currentBrushGroupId }
                .distinctUntilChanged()
                .collect { groupId -> state.update { it.copy(appliedBrushGroupId = groupId) } }
        }
        // 触控笔模式：设置里关掉以后，笔就跟普通手指一样画。
        viewModelScope.launch {
            settingsRepository.preferences
                .map { it.stylusModeEnabled }
                .distinctUntilChanged()
                .collect { enabled -> state.update { it.copy(stylusModeEnabled = enabled) } }
        }
    }

    /**
     * 用一组笔：把这组的三支并进用户的笔列表，并选中组里第一支。
     *
     * 组里已有的笔保留用户调过的值（颜色 / 粗细 / 手感）——
     * 换组再换回来，手感别丢。
     */
    fun useBrushGroup(groupId: String) {
        val group = PaintBrushGroups.groupOf(groupId) ?: return
        val current = state.value
        val merged = PaintBrushGroups.mergeGroupInto(current.brushes, group)
        state.update {
            it.copy(
                brushes = merged,
                currentBrushId = group.brushes.first().id,
                activeBrushGroupId = groupId,
            )
        }
        persistBrushes()
    }

    fun load(documentId: String) {
        if (documentId.isBlank() || loadedId == documentId) return
        loadedId = documentId
        viewModelScope.launch {
            val document = runCatching { paintRepository.getDocument(documentId) }.getOrNull()
            state.update { current ->
                // 用户已经动笔了就别用库里的旧内容盖回去。
                if (current.layers.any { it.strokes.isNotEmpty() }) {
                    current
                } else {
                    // 老画作（v1）读进来只有一层；连图层都没有的给补一层空图层。
                    val loaded = document?.layers?.takeIf { it.isNotEmpty() }
                        ?: listOf(PaintLayer(id = UUID.randomUUID().toString()))
                    undoStack.reset(loaded)
                    current.copy(
                        documentId = documentId,
                        title = document?.title.orEmpty(),
                        createdAt = document?.createdAt ?: timeProvider.now(),
                        notebookId = document?.notebookId.orEmpty(),
                        layers = loaded,
                        activeLayerId = loaded.last().id,
                        paperType = document?.paperType ?: PaintPaperType.Blank,
                        backgroundColor = document?.backgroundColor
                            ?: PaintPaperType.FOLLOW_THEME_BACKGROUND,
                        canUndo = false,
                        canRedo = false,
                        isLoaded = true,
                        // 读不出来就只当没读到 —— 千万别拿空白把原件盖掉。
                        loadFailed = document == null,
                    )
                }
            }
        }
    }

    fun setTool(tool: PaintTool) {
        state.update { it.copy(tool = tool) }
    }

    /**
     * 从笔组里挑一支。
     *
     * 这一组还没用上（笔不在列表里）→ 先把这一组用上，再选它。
     */
    fun pickBrushFromGroup(groupId: String, brushId: String) {
        if (state.value.brushes.none { it.id == brushId }) {
            useBrushGroup(groupId)
        }
        selectBrush(brushId)
    }

    /** 换笔：只换当前这支笔，已经画好的笔画不受影响。 */
    fun selectBrush(id: String) {
        state.update { current ->
            if (current.brushes.none { it.id == id }) current else current.copy(currentBrushId = id)
        }
        persistBrushes()
    }

    /** 改当前笔（颜色、粗细、五个手感参数都走这里）。 */
    fun updateCurrentBrush(brush: PaintBrush) {
        state.update { current ->
            current.copy(
                brushes = current.brushes.map { if (it.id == brush.id) brush else it },
            )
        }
        persistBrushes()
    }

    /** 调色板上点颜色：只改**当前这支笔**的颜色。 */
    fun setBrushColor(color: Int) {
        updateCurrentBrush(state.value.currentBrush.copy(color = color))
    }

    /** 粗细滑杆：改**当前这支笔**的粗细。 */
    fun setBrushWidth(width: Float) {
        updateCurrentBrush(
            state.value.currentBrush.copy(width = width.coerceIn(PAINT_BRUSH_MIN_WIDTH, PAINT_BRUSH_MAX_WIDTH)),
        )
    }

    /** 笔列表与当前笔写回偏好：退出再进来还是现在这样。 */
    private fun persistBrushes() {
        val current = state.value
        viewModelScope.launch {
            settingsRepository.setBrushesJson(PaintBrushCodec.encode(current.brushes))
            settingsRepository.setCurrentBrushId(current.currentBrushId)
        }
    }

    /** 形状工具切种类。 */
    fun cycleShapeKind() {
        state.update { current ->
            val index = PAINT_SHAPE_KINDS.indexOf(current.shapeKind)
            val next = PAINT_SHAPE_KINDS[(index + 1).mod(PAINT_SHAPE_KINDS.size)]
            current.copy(shapeKind = next, tool = PaintTool.Shape)
        }
    }

    /** 换纸张类型：立刻生效并写库。 */
    fun setPaperType(type: PaintPaperType) {
        state.update { it.copy(paperType = type) }
        scheduleSave()
    }

    /** 换背景色：立刻生效并写库。 */
    fun setBackgroundColor(color: Int) {
        state.update { it.copy(backgroundColor = color) }
        scheduleSave()
    }

    /** 视口尺寸变了（旋转屏幕、窗口变化）要跟着更新，否则缩放平移会错位。 */
    fun onViewportChanged(width: Float, height: Float) {
        state.update { it.copy(transform = it.transform.withViewport(width, height)) }
    }

    /** 双指：缩放 + 平移。 */
    fun onTransform(zoomFactor: Float, panX: Float, panY: Float, focusX: Float, focusY: Float) {
        state.update {
            it.copy(
                transform = it.transform
                    .zoomed(factor = zoomFactor, focusX = focusX, focusY = focusY)
                    .panned(dx = panX, dy = panY),
            )
        }
    }

    // ---------------- 形状 ----------------

    fun onShapeStart(screenX: Float, screenY: Float) {
        val current = state.value
        val canvas = current.transform.screenToCanvas(screenX, screenY)
        val drag = PaintShapeDrag(
            origin = PaintPoint(canvas.x, canvas.y, 1f, 0L),
            kind = current.shapeKind,
        )
        state.update { it.copy(shapeDrag = drag, shapePreview = listOf(drag.origin)) }
    }

    fun onShapeMove(screenX: Float, screenY: Float) {
        val current = state.value
        val drag = current.shapeDrag ?: return
        val canvas = current.transform.screenToCanvas(screenX, screenY)
        val preview = drag.preview(PaintPoint(canvas.x, canvas.y, 1f, 0L))
        state.update { it.copy(shapePreview = preview) }
    }

    /**
     * 第二根手指落下：这一笔作废（跟画线一样），改成双指缩放平移。
     *
     * 不作废的话，捏合缩放会在纸面上留下一条莫名其妙的形状。
     */
    fun onShapeCancel() {
        state.update { it.copy(shapePreview = emptyList(), shapeDrag = null) }
    }

    /** 松手：形状落成一笔。 */
    fun onShapeEnd() {
        val current = state.value
        val preview = current.shapePreview
        val kind = current.shapeDrag?.kind ?: current.shapeKind
        state.update { it.copy(shapePreview = emptyList(), shapeDrag = null) }
        if (preview.size < 2) return
        val brush = current.currentBrush
        commitStroke(
            PaintStroke(
                points = preview,
                color = PaintBrushPolicy.strokeColor(brush),
                width = brush.width,
                tool = PaintTool.Shape,
                kind = kind,
            ),
        )
    }

    // ---------------- 图层 ----------------

    /** 选当前层。只是换落笔的层，不进撤销记录。 */
    fun setActiveLayer(id: String) {
        val current = state.value
        // 视频层不能当当前层：落笔进视频层的话那一笔没处画（视频是浮在画布上的播放器）。
        if (current.layers.any { it.id == id && it.kind == PaintLayerKind.Video }) return
        state.update { it.copy(activeLayerId = id) }
    }

    /** 加一层到最上面，并且立刻切过去。 */
    fun addLayer() {
        val layer = PaintLayer(id = UUID.randomUUID().toString())
        commitLayers(PaintLayerPolicy.add(state.value.layers, layer), activeLayerId = layer.id)
    }

    /** 删一层。至少留一层（策略层兜着）。 */
    fun deleteLayer(id: String) {
        val current = state.value
        val layers = PaintLayerPolicy.remove(current.layers, id)
        // 层数没变 = 这一层没删掉（不存在，或者是最后一层，策略层会留着）。
        if (layers.size == current.layers.size) return
        commitLayers(
            layers,
            activeLayerId = PaintLayerPolicy.activeLayerAfterRemoval(layers, current.activeLayerId, id),
        )
    }

    /** 上移一层（叠放顺序）。已经在顶就什么都不做。 */
    fun moveLayerUp(id: String) = commitLayerOrder(PaintLayerPolicy.moveUp(state.value.layers, id))

    /** 下移一层。已经在底就什么都不做。 */
    fun moveLayerDown(id: String) = commitLayerOrder(PaintLayerPolicy.moveDown(state.value.layers, id))

    /** 复制一层，插在原层上面。 */
    fun duplicateLayer(id: String) {
        val current = state.value
        val layers = PaintLayerPolicy.duplicate(current.layers, id, UUID.randomUUID().toString())
        if (layers.size == current.layers.size) return
        commitLayers(layers, activeLayerId = current.activeLayerId)
    }

    /** 合并到下面一层：上面的内容并进下面那层，上面那层删掉。 */
    fun mergeLayerDown(id: String) {
        val current = state.value
        val layers = PaintLayerPolicy.mergeDown(current.layers, id)
        if (layers.size == current.layers.size) return
        commitLayers(layers, activeLayerId = current.activeLayerId)
    }

    /** 改文字层的内容。 */
    fun setLayerText(id: String, content: String) {
        val current = state.value
        val layers = PaintLayerPolicy.setText(current.layers, id, content)
        if (layers == current.layers) return
        commitLayers(layers, activeLayerId = current.activeLayerId)
    }

    /** 改叠放顺序：层没变就不进撤销记录。 */
    private fun commitLayerOrder(layers: List<PaintLayer>) {
        val current = state.value
        if (layers == current.layers) return
        commitLayers(layers, activeLayerId = current.activeLayerId)
    }

    fun setLayerVisible(id: String, visible: Boolean) {
        commitLayers(PaintLayerPolicy.setVisible(state.value.layers, id, visible), state.value.activeLayerId)
    }

    fun setLayerOpacity(id: String, opacity: Float) {
        commitLayers(PaintLayerPolicy.setOpacity(state.value.layers, id, opacity), state.value.activeLayerId)
    }

    fun cycleLayerBlendMode(id: String) {
        commitLayers(PaintLayerPolicy.cycleBlendMode(state.value.layers, id), state.value.activeLayerId)
    }

    // ---------------- 视频 ----------------

    /** 更新视频的摆放（拖动、缩放、固定、换模式都走这里）。 */
    fun updateVideo(video: PaintVideo) {
        val current = state.value
        val layers = current.layers.map {
            if (it.kind == PaintLayerKind.Video) it.copy(video = video) else it
        }
        if (layers == current.layers) return
        commitLayers(layers, activeLayerId = current.activeLayerId)
    }

    /**
     * 导入视频：复制进这一幅画的目录，放一个视频层（位置在当前视野正中）。
     *
     * @param onDone 导入成功与否；失败时界面给个提示。
     */
    fun importVideo(uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val id = state.value.documentId
            val file = withContext(Dispatchers.IO) { importVideoIntoStore(context, uri, id) }
            if (file == null) {
                onDone(false)
                return@launch
            }
            placeVideo(file.name, file)
            onDone(true)
        }
    }

    /** 换一个视频文件（菜单里挑一个已经导入过的）。 */
    fun setVideoFile(fileName: String) {
        viewModelScope.launch {
            val dir = PaintVideoStore.paintingDir(context.filesDir, state.value.documentId)
            placeVideo(fileName, File(dir, fileName).takeIf { it.exists() })
        }
    }

    /**
     * 放一个视频：还没有视频层就新建一层（位置在当前视野正中），
     * 已经有了就只换文件，位置大小保持不变。
     */
    private suspend fun placeVideo(fileName: String, file: File?) {
        val size = if (file != null) withContext(Dispatchers.IO) { readVideoSize(file) } else null
        val transform = state.value.transform
        val topLeft = transform.screenToCanvas(0f, 0f)
        val existing = PaintVideoPolicy.videoOf(state.value.layers)
        val video = existing?.copy(fileName = fileName) ?: PaintVideoPolicy.placed(
            fileName = fileName,
            videoWidth = size?.first ?: 0,
            videoHeight = size?.second ?: 0,
            viewportWidth = transform.viewportWidth,
            viewportHeight = transform.viewportHeight,
            canvasLeft = topLeft.x,
            canvasTop = topLeft.y,
        )
        putVideo(video)
    }

    /** 放一个视频：没有视频层就新建一层，有就换掉那一层。 */
    private fun putVideo(video: PaintVideo) {
        val current = state.value
        val existing = PaintVideoPolicy.videoLayer(current.layers)
        val layers = if (existing == null) {
            current.layers + PaintLayer(
                id = UUID.randomUUID().toString(),
                kind = PaintLayerKind.Video,
                video = video,
            )
        } else {
            current.layers.map {
                if (it.id == existing.id) it.copy(video = video, isVisible = true) else it
            }
        }
        commitLayers(layers, activeLayerId = current.activeLayerId)
    }

    /** 图层内容变了：进撤销记录 + 写库。 */
    private fun commitLayers(layers: List<PaintLayer>, activeLayerId: String) {
        undoStack.commit(layers)
        state.update {
            it.copy(
                layers = layers,
                activeLayerId = activeLayerId,
                canUndo = undoStack.canUndo,
                canRedo = undoStack.canRedo,
            )
        }
        scheduleSave()
    }

    // ---------------- 选区 ----------------

    fun setSelectionMode(enabled: Boolean) {
        state.update {
            if (enabled) {
                it.copy(selectionMode = true)
            } else {
                it.copy(selectionMode = false, selection = null, marquee = null, move = null)
            }
        }
    }

    /** 开始拉框（屏幕坐标）。 */
    fun onMarqueeStart(screenX: Float, screenY: Float) {
        val canvas = state.value.transform.screenToCanvas(screenX, screenY)
        state.update {
            it.copy(
                marquee = PaintGeometryPolicy.rectOf(canvas.x, canvas.y, canvas.x, canvas.y),
                move = null,
            )
        }
    }

    fun onMarqueeMove(screenX: Float, screenY: Float) {
        val current = state.value
        val start = current.marquee ?: return
        val canvas = current.transform.screenToCanvas(screenX, screenY)
        state.update {
            it.copy(marquee = PaintGeometryPolicy.rectOf(start.left, start.top, canvas.x, canvas.y))
        }
    }

    /** 松手：框里的笔画成为选区。框空的就不选。 */
    fun onMarqueeEnd() {
        val marquee = state.value.marquee ?: return
        val selection = PaintSelectionPolicy.select(marquee, state.value.layers)
        state.update { it.copy(marquee = null, selection = selection.takeIf { sel -> !sel.isEmpty }) }
    }

    fun onMoveStart() {
        if (state.value.selection == null) return
        state.update { it.copy(move = PaintMove(0f, 0f)) }
    }

    /** 拖动中：位移按视图缩放折算回画布坐标。 */
    fun onMoveBy(screenDx: Float, screenDy: Float) {
        val current = state.value
        if (current.selection == null) return
        val scale = current.transform.scale.coerceAtLeast(0.01f)
        state.update { it.copy(move = PaintMove(screenDx / scale, screenDy / scale)) }
    }

    /** 松手：把位移真的落到笔画上。 */
    fun onMoveEnd() {
        val current = state.value
        val selection = current.selection ?: return
        val move = current.move ?: return
        state.update { it.copy(move = null) }
        if (move.dx == 0f && move.dy == 0f) return
        val transform = PaintTransform(translateX = move.dx, translateY = move.dy)
        applySelectionTransform(selection, transform)
    }

    // ---------------- 选区缩放（拖角） ----------------

    fun onScaleStart(handleIndex: Int) {
        if (state.value.selection == null) return
        state.update { it.copy(scaleHandle = handleIndex) }
    }

    fun onScaleBy(canvasX: Float, canvasY: Float) {
        val current = state.value
        val selection = current.selection ?: return
        if (current.scaleHandle < 0) return
        val (rect, transform) = PaintShapePolicy.scaleRect(selection.rect, current.scaleHandle, canvasX, canvasY)
        state.update { it.copy(scalePreview = rect, scaleTransform = transform) }
    }

    fun onScaleEnd() {
        val current = state.value
        val selection = current.selection ?: return
        val transform = current.scaleTransform
        state.update { it.copy(scaleHandle = -1, scalePreview = null, scaleTransform = PaintTransform()) }
        if (transform.scale == 1f && transform.translateX == 0f && transform.translateY == 0f) return
        applySelectionTransform(selection, transform)
    }

    private fun applySelectionTransform(selection: PaintSelection, transform: PaintTransform) {
        val layers = PaintSelectionPolicy.transform(state.value.layers, selection.picked, transform)
        undoStack.commit(layers)
        state.update {
            it.copy(
                layers = layers,
                selection = selection.copy(rect = PaintSelectionPolicy.transformRect(selection.rect, transform)),
                canUndo = undoStack.canUndo,
                canRedo = undoStack.canRedo,
            )
        }
        scheduleSave()
    }

    /** 删掉选中的笔画。 */
    fun deleteSelection() {
        val selection = state.value.selection ?: return
        val layers = PaintSelectionPolicy.delete(state.value.layers, selection.picked)
        undoStack.commit(layers)
        state.update {
            it.copy(
                layers = layers,
                selection = null,
                canUndo = undoStack.canUndo,
                canRedo = undoStack.canRedo,
            )
        }
        scheduleSave()
    }

    fun clearSelection() {
        state.update { it.copy(selection = null, move = null) }
    }

    // ---------------- 导出 ----------------

    /**
     * 导出 PNG。渲染放后台线程，做完把字节交回去；画布是空的交回 null。
     *
     * [backgroundColor] 是**界面层已经解析好的**背景色（主题色已经替掉了哨兵值），
     * 导出图要跟屏幕上的纸面一模一样。
     */
    fun exportPng(backgroundColor: Int, onReady: (ByteArray?) -> Unit) {
        viewModelScope.launch {
            val current = state.value
            val plan = PaintExportPolicy.plan(
                layers = current.layers,
                paperType = current.paperType,
                backgroundColor = backgroundColor,
            )
            if (plan == null) {
                onReady(null)
                return@launch
            }
            val bytes = withContext(Dispatchers.IO) {
                // 文字层要用手写字体画 —— 跟屏幕上一样。
                PaintExporter.renderPng(plan, PaintImageStore.dir(context.filesDir)) { fontId ->
                    PaintFont.typeface(context, fontId)
                }
            }
            onReady(bytes)
        }
    }

    // ---------------- 笔触 ----------------

    /**
     * 起笔。[tool] 非空 = 这一笔用别的工具（触控笔的橡皮头就是橡皮）。
     * [stylus] = 这一笔是触控笔画的（笔尖即真值：不做美化、不做预测）。
     */
    fun onStrokeStart(
        screenX: Float,
        screenY: Float,
        timeMs: Long,
        pressure: Float,
        tool: PaintTool? = null,
        stylus: Boolean = false,
    ) {
        // 画布还没加载完（layers 是空的）时不要收笔 —— 否则 commitStroke 会因为没有活动图层
        // 把这一笔静默丢掉，用户看着就是「画不上」。
        if (!state.value.isLoaded) return
        val current = state.value
        val canvas = current.transform.screenToCanvas(screenX, screenY)
        val brush = current.currentBrush
        val activeTool = tool ?: current.tool
        strokeBuffer.begin(stylus)
        strokeBuffer.add(
            PaintPoint(
                x = canvas.x,
                y = canvas.y,
                pressure = pressure,
                timeMs = timeMs,
            ),
            timeMs,
        )
        state.update {
            it.copy(
                activeStroke = PaintStroke(
                    points = strokeBuffer.snapshot(),
                    color = PaintBrushPolicy.strokeColor(brush),
                    width = if (activeTool == PaintTool.Eraser) ERASER_WIDTH else brush.width,
                    tool = activeTool,
                ),
                activePrediction = emptyList(),
            )
        }
    }

    fun onStrokeMove(screenX: Float, screenY: Float, timeMs: Long, pressure: Float) {
        val current = state.value
        if (current.activeStroke == null) return
        val canvas = current.transform.screenToCanvas(screenX, screenY)
        // 触控笔 120~240Hz：攒着点，一帧最多推一次给界面（推得再勤也不会多画一帧）。
        // 点还是全收着 —— 抬笔时一起推上去，一个点都不丢。
        val point = PaintPoint(
            x = canvas.x,
            y = canvas.y,
            pressure = pressure,
            timeMs = timeMs,
        )
        if (!strokeBuffer.add(point, timeMs)) return
        publishStroke()
    }

    /**
     * 把这一笔推到界面上。
     *
     * 手指：实时美化（从原始点重算一遍）+ 预测点（手指还没追上的那一点先画出去）。
     * 触控笔：**两样都不做** —— 笔尖本来就在真实位置，整笔重算既慢又让笔画落后于笔尖；
     * 预测点更是直接画到笔尖之外，精准性就是这么丢的。
     */
    private fun publishStroke() {
        val current = state.value
        val active = current.activeStroke ?: return
        val raw = strokeBuffer.snapshot()
        val points = if (strokeBuffer.stylus) {
            raw
        } else {
            PaintStrokeStabilizer.beautify(raw, current.currentBrush.stability)
        }
        val prediction = if (strokeBuffer.stylus) emptyList() else PaintStrokePredictor.predict(points)
        state.update {
            it.copy(
                activeStroke = active.copy(points = points),
                activePrediction = prediction,
            )
        }
    }

    /** 第二根手指落下：这一笔作废，改成缩放平移。 */
    fun onStrokeCancel() {
        state.update { it.copy(activeStroke = null, activePrediction = emptyList()) }
    }

    /** 抬笔：这一笔落进当前图层并写库。 */
    fun onStrokeEnd() {
        // 攒着的点先补上（触控笔节流攒的那一小段不能丢）。
        publishStroke()
        val active = state.value.activeStroke ?: return
        commitStroke(active)
    }

    /** 一笔落进当前图层。 */
    private fun commitStroke(stroke: PaintStroke) {
        val current = state.value
        // 多页资料上写字时，批注记进**那一页自己的批注层**（图片层正上方）——
        // 这样批注能单独隐藏，面板上也认得出哪层是批注。
        val start = stroke.points.firstOrNull()
        val target = PaintLayerPolicy.strokeTarget(
            layers = current.layers,
            activeLayerId = current.activeLayerId,
            strokeX = start?.x ?: 0f,
            strokeY = start?.y ?: 0f,
        )
        val layer = target.layers.firstOrNull { it.id == target.layerId } ?: return
        // 笔的手感烘焙进点列的压力：存进库的笔画按落笔时那支笔渲染，换笔也不变形。
        val baked = stroke.copy(
            points = PaintBrushPolicy.bakeShape(stroke.points, current.currentBrush),
        )
        val layers = target.layers.map {
            if (it.id == layer.id) it.copy(strokes = it.strokes + baked) else it
        }
        val layerAdded = layers.size != current.layers.size
        undoStack.commit(layers)
        state.update {
            it.copy(
                layers = layers,
                activeLayerId = layer.id,
                activeStroke = null,
                activePrediction = emptyList(),
                canUndo = undoStack.canUndo,
                canRedo = undoStack.canRedo,
                // 新插了一层，后面的层序号全变了 —— 旧的选区下标不再对得上。
                selection = if (layerAdded) null else it.selection,
                move = if (layerAdded) null else it.move,
            )
        }
        scheduleSave()
    }

    fun undo() {
        if (!undoStack.undo()) return
        state.update {
            it.copy(
                layers = undoStack.current,
                canUndo = undoStack.canUndo,
                canRedo = undoStack.canRedo,
            )
        }
        scheduleSave()
    }

    fun redo() {
        if (!undoStack.redo()) return
        state.update {
            it.copy(
                layers = undoStack.current,
                canUndo = undoStack.canUndo,
                canRedo = undoStack.canRedo,
            )
        }
        scheduleSave()
    }

    fun clearCanvas() {
        val layer = state.value.activeLayer ?: return
        val layers = state.value.layers.map {
            if (it.id == layer.id) it.copy(strokes = emptyList()) else it
        }
        undoStack.commit(layers)
        state.update {
            it.copy(
                layers = layers,
                activeStroke = null,
                canUndo = undoStack.canUndo,
                canRedo = undoStack.canRedo,
            )
        }
        scheduleSave()
    }

    /** 离开画布前把在画的那一笔也算进去并写库。 */
    fun saveNow(onSaved: () -> Unit) {
        val active = state.value.activeStroke
        if (active != null) {
            commitStroke(active)
        }
        viewModelScope.launch {
            pendingSave?.cancel()
            writeMutex.withLock { writeSnapshot() }
            onSaved()
        }
    }

    private fun scheduleSave() {
        pendingSave?.cancel()
        pendingSave = viewModelScope.launch {
            writeMutex.withLock { writeSnapshot() }
        }
    }

    private suspend fun writeSnapshot() {
        val snapshot = state.value
        // 这幅画没读出来（密文坏了、内容行太大）—— 一律不写回：空白盖掉原件就是数据丢失。
        if (!snapshot.canWriteBack) return
        runCatching {
            paintRepository.saveDocument(
                PaintDocument(
                    id = snapshot.documentId,
                    title = snapshot.title,
                    createdAt = snapshot.createdAt,
                    updatedAt = timeProvider.now(),
                    layers = snapshot.layers,
                    paperType = snapshot.paperType,
                    backgroundColor = snapshot.backgroundColor,
                    notebookId = snapshot.notebookId,
                ),
            )
        }
    }
}
