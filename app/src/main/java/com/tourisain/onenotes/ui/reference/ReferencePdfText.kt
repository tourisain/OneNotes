package com.tourisain.onenotes.ui.reference

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File

/**
 * 页面上一个文字片段。
 *
 * @param text 片段的文字。
 * @param x 左边距（PDF 坐标，已经做过方向修正）。
 * @param y 基线纵坐标（PDF 坐标，已经做过方向修正；向上增长）。
 * @param width 片段宽度。
 * @param height 字高（近似字号）。
 */
data class PdfTextItem(
    val text: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
)

/**
 * 把一页的文字片段按行聚起来。
 *
 * PDF 里同一行会被拆成很多片段，顺序还是乱的 —— 只能靠坐标重建：
 * y 相同（或接近）的是同一行，行内按 x 从左到右排。
 *
 * 纯函数，不碰 PDF。
 *
 * @param yTolerance 同一行的 y 容差（PDF 单位）。
 */
fun groupTextItemsIntoLines(items: List<PdfTextItem>, yTolerance: Float = 2.5f): List<String> {
    if (items.isEmpty()) return emptyList()
    val sorted = items.sortedWith(compareByDescending<PdfTextItem> { it.y }.thenBy { it.x })
    val lines = mutableListOf<String>()
    var group = mutableListOf(sorted.first())
    var anchorY = sorted.first().y
    for (item in sorted.drop(1)) {
        if (anchorY - item.y <= yTolerance) {
            group += item
        } else {
            lines += joinLine(group)
            group = mutableListOf(item)
            anchorY = item.y
        }
    }
    lines += joinLine(group)
    return lines
}

/** 把同一行的片段拼成一句话。 */
private fun joinLine(items: List<PdfTextItem>): String {
    val out = StringBuilder()
    // 组内是按 y 降序排出来的，行内还要按 x 重排一次才是从左到右。
    val ordered = items.sortedBy { it.x }
    for ((index, item) in ordered.withIndex()) {
        if (index > 0) {
            val previous = ordered[index - 1]
            // 片段之间空得够开就补一个空格，否则会粘成一个词。
            val gap = item.x - (previous.x + previous.width)
            if (gap > previous.height * 0.2f) out.append(' ')
        }
        out.append(item.text)
    }
    return out.toString().trim()
}

/**
 * 把真题正文和答案解析拼起来：**答案一定在最后**。
 *
 * 纯函数 —— 导入成笔记时的顺序就靠它，改这里就改全局。
 */
fun concatenateExamAndAnswer(examText: String, answerText: String): String {
    val exam = examText.trim()
    val answer = answerText.trim()
    return when {
        exam.isEmpty() -> answer
        answer.isEmpty() -> exam
        else -> "$exam\n\n$answer"
    }
}

/**
 * 用 PDFBox 提取 PDF 的文字层。
 *
 * 没有文字层的扫描版提取出来是空串 —— 目录里不放那批文件，所以这里返回空就是异常情况。
 */
object ReferencePdfExtractor {
    /** 提取纯文本。失败一律返回空串，不把异常抛给调用方。 */
    fun extractText(context: Context, file: File): String {
        return runCatching {
            PDFBoxResourceLoader.init(context)
            PDDocument.load(file).use { document ->
                val stripper = ItemStripper()
                stripper.sortByPosition = true
                stripper.getText(document)
                stripper.pages.joinToString("\n") { page -> page.joinToString("\n") }
            }
        }.getOrDefault("")
    }

    /**
     * 收集文字片段的 stripper。
     *
     * 自己按页收集片段，再交给 [groupTextItemsIntoLines] 排版 —— 官方 stripper 的排版规则
     * 依赖字体度量，这里要的是「按坐标能重建行」的简单规则。
     */
    private class ItemStripper : PDFTextStripper() {
        val pages = mutableListOf<List<String>>()
        private var current = mutableListOf<PdfTextItem>()

        override fun processPage(page: PDPage) {
            current = mutableListOf()
            super.processPage(page)
            pages += groupTextItemsIntoLines(current)
        }

        override fun processTextPosition(text: TextPosition) {
            current += PdfTextItem(
                text = text.unicode.orEmpty(),
                x = text.xDirAdj,
                y = text.yDirAdj,
                width = text.widthDirAdj,
                height = text.heightDir,
            )
        }
    }
}
