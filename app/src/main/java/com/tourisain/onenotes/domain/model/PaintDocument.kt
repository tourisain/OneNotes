package com.tourisain.onenotes.domain.model

import java.io.File

/**
 * 一幅画 —— 也就是现在的「笔记」。
 *
 * 一幅画 = 若干个图层，从底到顶依次叠放。
 */
data class PaintDocument(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val layers: List<PaintLayer>,
    /** 纸张类型：背景上画什么花样。 */
    val paperType: PaintPaperType = PaintPaperType.Blank,
    /** 画布背景色。 [PaintPaperType.FOLLOW_THEME_BACKGROUND] = 跟随主题纸面色。 */
    val backgroundColor: Int = PaintPaperType.FOLLOW_THEME_BACKGROUND,
    /** 归属哪个笔记库；空串 = 未分类。 */
    val notebookId: String = "",
) {
    /** 全部图层的笔画总数，画作列表上显示用。 */
    val strokeCount: Int get() = layers.sumOf { it.strokes.size }
}

/**
 * 纸张类型：画布背景上画什么花样。
 *
 * 够用就好 —— 纸张花纹是给「找地方写字」用的，不是装饰系统。
 */
enum class PaintPaperType {
    /** 素纸：只有背景色。 */
    Blank,
    /** 横线纸。 */
    Ruled,
    /** 方格纸。 */
    Grid,
    /** 点阵纸。 */
    Dots,
    /** 康奈尔笔记纸：按页平铺，每页左边提示栏竖线、底部总结横线，笔记区带横线。 */
    Cornell;

    companion object {
        /**
         * 背景色哨兵：跟随主题的纸面色（深浅色主题各一份）。
         *
         * 存这个值而不是存死颜色，老画作在深色主题下才不会突然变成一张白纸。
         */
        const val FOLLOW_THEME_BACKGROUND = 0
    }
}

/**
 * 一个图层。
 *
 * 没有名字字段 —— 面板上按序号显示「图层 1 / 图层 2」，用不着多存一份文案。
 *
 * **图层有三种**：笔画层（默认）、文字层与图片层。文字层装的是一段文字
 * （真题、笔记正文这类），图片层装的是一张完整的图片（导入的图片、PDF 的页面图），
 * 画在画布上，跟笔画层一样能调不透明度与混合模式。
 */
data class PaintLayer(
    val id: String,
    val isVisible: Boolean = true,
    /** 不透明度，0~1。 */
    val opacity: Float = 1f,
    val blendMode: PaintBlendMode = PaintBlendMode.Normal,
    val strokes: List<PaintStroke> = emptyList(),
    /** 这层是笔画层、文字层还是图片层。老画作没有这个字段 —— 默认笔画层。 */
    val kind: PaintLayerKind = PaintLayerKind.Stroke,
    /** 文字层的内容；笔画层不用这个字段。 */
    val text: PaintText = PaintText(),
    /** 图片层的内容；笔画层与文字层不用这个字段。 */
    val image: PaintImage? = null,
    /** 视频层的内容；别的层不用这个字段。 */
    val video: PaintVideo? = null,
)

/** 图层种类。 */
enum class PaintLayerKind {
    /** 笔画层：老画作全是这种。 */
    Stroke,

    /** 文字层：一段文字。 */
    Text,

    /** 图片层：一张完整的图片。 */
    Image,

    /** 视频层：一段视频。画面是浮在画布上的一小块播放器。 */
    Video,
}

/**
 * 图片层的内容。
 *
 * 位置在**画布坐标系**里（跟笔画、文字一个坐标系），随缩放平移一起变换。
 *
 * 图片**不进数据库列**，只记文件在哪（[fileName]）：Android 的 SQLite 游标窗口只有 2 MB，
 * 一行塞不下大 blob（读的时候直接报 "Row too big to fit into CursorWindow"）——
 * 那样连画都打不开，存进去等于没存。
 */
class PaintImage(
    /** 图片文件在 [PaintImageStore.DIR] 目录下的相对路径。 */
    val fileName: String,
    /** 左上角在画布坐标系里的位置。 */
    val x: Float,
    val y: Float,
    /** 在画布坐标系里的显示宽高。 */
    val width: Float,
    val height: Float,
)

/**
 * 视频层的内容。
 *
 * 位置在**画布坐标系**里（跟图片层一个坐标系）—— 除非 [floating] 为 true，
 * 那时按**屏幕坐标**算：视频钉在屏幕上，画布缩放平移不带它走。
 *
 * 视频**不进数据库列**，只记文件在哪（[fileName]）—— 跟 [PaintImage] 同样的理由：
 * 一列塞不下大文件，而且视频不进备份。
 */
data class PaintVideo(
    /** 视频文件在 [PaintVideoStore.DIR] 目录下的文件名。 */
    val fileName: String,
    /** 左上角位置：画布坐标（贴纸）或屏幕坐标（悬浮）。 */
    val x: Float,
    val y: Float,
    /** 视频画面的大小。悬浮时按屏幕像素算，贴纸时按画布坐标算。 */
    val width: Float,
    val height: Float,
    /** 悬浮在屏幕上：不随画布缩放平移。 */
    val floating: Boolean = false,
    /** 固定：锁住位置和大小，不能再拖。 */
    val locked: Boolean = false,
)

/**
 * 图片层的图片存在哪。
 *
 * 放在 app 私有目录（filesDir）里，不进 cacheDir —— 缓存会被系统清掉。
 */
object PaintImageStore {
    /** 相对 filesDir 的目录名。 */
    const val DIR = "paint-images"

    /** 图片目录。 */
    fun dir(filesDir: File): File = File(filesDir, DIR)

    /** 画被删了，图片也别留着。 */
    fun deleteForPainting(filesDir: File, paintingId: String) {
        runCatching { File(dir(filesDir), paintingId).deleteRecursively() }
    }
}

/**
 * 文字层的内容。
 *
 * 位置在**画布坐标系**里（跟笔画一个坐标系），随缩放平移一起变换。
 */
data class PaintText(
    val content: String = "",
    /** 文字左上角在画布坐标系里的位置。 */
    val x: Float = 0f,
    val y: Float = 0f,
    /** 字号（画布像素）。 */
    val fontSize: Float = 32f,
    /** ARGB。 */
    val color: Int = 0xFF1D1B18.toInt(),
    /** 手写字体 id（assets 里的字体文件名去掉扩展名）；空串 = 系统默认字体。 */
    val fontId: String = "",
)

enum class PaintBlendMode {
    Normal,
    Multiply,
    Screen;

    /** 下一个模式，界面上点一下就切。 */
    fun next(): PaintBlendMode = entries[(ordinal + 1) % entries.size]
}

data class PaintStroke(
    val points: List<PaintPoint>,
    /** ARGB。 */
    val color: Int,
    /** 画笔宽度（px）。 */
    val width: Float,
    val tool: PaintTool,
    /** 这一笔是什么形状。自由手绘之外，矩形/椭圆/直线都是规则形状，画法不一样。 */
    val kind: PaintStrokeKind = PaintStrokeKind.Freehand,
)

/** 笔画类型。 */
enum class PaintStrokeKind {
    Freehand,
    Rectangle,
    Ellipse,
    Line,
}

data class PaintPoint(
    val x: Float,
    val y: Float,
    /** 压感。取不到压感的设备固定给 1.0，但字段必须留着，笔刷引擎要用。 */
    val pressure: Float,
    val timeMs: Long,
)

enum class PaintTool {
    Pen,
    Eraser,
    /** 形状工具：画矩形/椭圆/直线，具体哪一种看当前选的 [PaintStrokeKind]。 */
    Shape,
}
