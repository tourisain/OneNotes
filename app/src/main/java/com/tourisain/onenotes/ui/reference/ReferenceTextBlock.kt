package com.tourisain.onenotes.ui.reference

/**
 * 一个文字块。
 *
 * 字段刻意跟画作文字图层的最终字段**解耦**：接线时由调用方把这里的数据
 * 映射到真实图层字段（位置、字号、颜色、字体）。
 *
 * @param text 文字内容。
 * @param relativeX 文字块中心的横坐标（0~1，相对画布宽）。
 * @param relativeY 文字块中心的纵坐标（0~1，相对画布高）。
 * @param relativeWidth 文字块宽度（0~1，相对画布宽）。
 * @param relativeHeight 文字块高度（0~1，相对画布高）。
 * @param fontSize 字号（画布像素单位）。
 * @param colorArgb 文字颜色（0xAARRGGBB）。
 * @param fontId 字体 id，原样带进每个块，由调用方解释。
 */
data class ReferenceTextBlock(
    val text: String,
    val relativeX: Float,
    val relativeY: Float,
    val relativeWidth: Float,
    val relativeHeight: Float,
    val fontSize: Float,
    val colorArgb: Long,
    val fontId: String,
)

/**
 * 把「真题正文 + 答案解析」切成文字块。
 *
 * - 答案排在最后（顺序由 [concatenateExamAndAnswer] 保证）。
 * - 一段文字按行切开，一行太长再按 [MAX_CHARS_PER_LINE] 折断。
 * - 字号按最长的一行自适应，保证一行不会溢出画布宽度。
 *
 * 纯函数，不碰任何 Android API。
 *
 * @param title 画作标题（最上面一块）。
 * @param bodyText 真题正文。
 * @param answerText 答案解析（排在最后）。
 * @param fontId 字体 id，原样写进每个块。
 */
fun buildReferenceTextBlocks(
    title: String,
    bodyText: String,
    answerText: String,
    fontId: String,
    canvasWidth: Float = DEFAULT_CANVAS_WIDTH,
    canvasHeight: Float = DEFAULT_CANVAS_HEIGHT,
    colorArgb: Long = DEFAULT_TEXT_COLOR,
): List<ReferenceTextBlock> {
    val chunks = splitIntoChunks(concatenateExamAndAnswer(bodyText, answerText))
    val minFont = canvasWidth * MIN_FONT_RATIO
    val maxFont = canvasWidth * MAX_FONT_RATIO
    val usableWidth = canvasWidth * USABLE_WIDTH_RATIO
    val bodyFontSize = fitFontSize(
        chunks.maxOfOrNull { textWidthUnits(it) } ?: 0f,
        usableWidth,
        minFont,
        maxFont,
    )

    val blocks = mutableListOf<ReferenceTextBlock>()
    var cursorY = canvasHeight * TOP_MARGIN_RATIO

    val trimmedTitle = title.trim()
    if (trimmedTitle.isNotEmpty()) {
        val titleFontSize = (bodyFontSize * TITLE_FONT_FACTOR).coerceAtMost(canvasWidth * MAX_TITLE_FONT_RATIO)
        val height = titleFontSize * LINE_SPACING
        blocks += ReferenceTextBlock(
            text = trimmedTitle,
            relativeX = 0.5f,
            relativeY = (cursorY + height / 2f) / canvasHeight,
            relativeWidth = USABLE_WIDTH_RATIO,
            relativeHeight = height / canvasHeight,
            fontSize = titleFontSize,
            colorArgb = colorArgb,
            fontId = fontId,
        )
        cursorY += height + titleFontSize * TITLE_GAP_RATIO
    }

    for (chunk in chunks) {
        if (chunk.isEmpty()) {
            // 空行 = 段落分隔：正文和答案之间就靠它分开。
            cursorY += bodyFontSize * PARAGRAPH_GAP_RATIO
            continue
        }
        val height = bodyFontSize * LINE_SPACING
        blocks += ReferenceTextBlock(
            text = chunk,
            relativeX = 0.5f,
            relativeY = (cursorY + height / 2f) / canvasHeight,
            relativeWidth = USABLE_WIDTH_RATIO,
            relativeHeight = height / canvasHeight,
            fontSize = bodyFontSize,
            colorArgb = colorArgb,
            fontId = fontId,
        )
        cursorY += height
    }
    return blocks
}

/**
 * 把整段文字切成一行一行的块。
 *
 * 空串代表段落分隔（不产生文字块，只留白）。
 */
fun splitIntoChunks(text: String): List<String> {
    val chunks = mutableListOf<String>()
    for (rawLine in text.split('\n')) {
        val line = rawLine.trim()
        if (line.isEmpty()) {
            chunks += ""
            continue
        }
        chunks += wrapTextLine(line)
    }
    // 去掉首尾的空段（不影响排版，只会多留白）。
    while (chunks.isNotEmpty() && chunks.first().isEmpty()) chunks.removeAt(0)
    while (chunks.isNotEmpty() && chunks.last().isEmpty()) chunks.removeAt(chunks.lastIndex)
    return chunks
}

/**
 * 一行太长就折断。
 *
 * 优先在空格处断（英文单词不会被劈开），实在没有空格才硬断。
 */
fun wrapTextLine(line: String, maxChars: Int = MAX_CHARS_PER_LINE): List<String> {
    if (line.length <= maxChars) return listOf(line)
    val out = mutableListOf<String>()
    var rest = line
    while (rest.length > maxChars) {
        val cut = rest.lastIndexOf(' ', maxChars).takeIf { it > 0 } ?: maxChars
        out += rest.substring(0, cut).trim()
        rest = rest.substring(cut).trimStart()
    }
    if (rest.isNotEmpty()) out += rest
    return out
}

/**
 * 字号自适应：让最长的一行刚好落在可用宽度里。
 *
 * 拉丁字母按字号的 0.55 倍估宽；中日韩全角字符算两个单位（见 [textWidthUnits]）。
 */
private fun fitFontSize(widthUnits: Float, usableWidth: Float, minFont: Float, maxFont: Float): Float {
    if (widthUnits <= 0f) return maxFont
    val estimated = usableWidth / (widthUnits * CHAR_WIDTH_RATIO)
    return estimated.coerceIn(minFont, maxFont)
}

/**
 * 一行的宽度单位数：全角字符算 2 个。
 *
 * 拉丁字母本来就按 0.55 倍字号估（偏保守），全角字符不补这一份的话，
 * 导入的日文 / 韩文 / 中文行会横向溢出纸面。
 */
private fun textWidthUnits(line: String): Float {
    var units = 0f
    for (ch in line) {
        units += if (isWideChar(ch)) 2f else 1f
    }
    return units
}

/** 是不是全角（中日韩）字符。 */
private fun isWideChar(ch: Char): Boolean {
    val code = ch.code
    return code in 0x1100..0x115F || // 谚文字母
        code in 0x2E80..0x303E || // 中日韩符号与标点
        code in 0x3041..0x33FF || // 平假名 / 片假名 / 注音 / 谚文兼容字母
        code in 0x3400..0x4DBF || // 汉字扩展 A
        code in 0x4E00..0x9FFF || // 汉字基本区
        code in 0xA000..0xA4CF || // 彝文
        code in 0xAC00..0xD7A3 || // 谚文音节
        code in 0xF900..0xFAFF || // 汉字兼容
        code in 0xFE30..0xFE6F || // 中日韩兼容形式
        code in 0xFF00..0xFF60 || // 全角形式
        code in 0xFFE0..0xFFE6 // 全角符号
}

/** 画布默认宽高（像素）。 */
const val DEFAULT_CANVAS_WIDTH = 1080f
const val DEFAULT_CANVAS_HEIGHT = 1440f

/** 默认文字颜色：接近黑。 */
const val DEFAULT_TEXT_COLOR = 0xFF1A1A1AL

/** 一行最多多少个字符。 */
const val MAX_CHARS_PER_LINE = 42

/** 英文单字符宽度 ≈ 字号的这个倍数。 */
private const val CHAR_WIDTH_RATIO = 0.55f

/** 可用宽度占画布宽度的比例（左右各留一点边距）。 */
private const val USABLE_WIDTH_RATIO = 0.86f

/** 最小字号占画布宽度的比例。 */
private const val MIN_FONT_RATIO = 0.015f

/** 最大字号占画布宽度的比例。 */
private const val MAX_FONT_RATIO = 0.06f

/** 标题最大字号占画布宽度的比例。 */
private const val MAX_TITLE_FONT_RATIO = 0.09f

/** 标题相对正文的放大倍数。 */
private const val TITLE_FONT_FACTOR = 1.4f

/** 行距（相对字号）。 */
private const val LINE_SPACING = 1.35f

/** 标题与正文之间的额外留白（相对标题字号）。 */
private const val TITLE_GAP_RATIO = 0.6f

/** 段落之间的额外留白（相对正文字号）。 */
private const val PARAGRAPH_GAP_RATIO = 0.8f

/** 顶部留白占画布高度的比例。 */
private const val TOP_MARGIN_RATIO = 0.05f
