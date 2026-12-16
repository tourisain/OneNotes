package com.tourisain.onenotes.ui.reference

import java.io.File

/**
 * 多语种资料的正文抽取：纯文本 / Markdown 与 HTML 两种来源。
 *
 * 都是纯函数（不碰 Android API），所以能在 JVM 单测里逐个分支验。
 */
object ReferenceDocumentText {

    /**
     * 导入时最多取多少行。
     *
     * shortcut: 300 行。再多的话一份语法书能生成几千个文字图层，画作会卡住；
     * 真正要全文时该改成「分页导入」，而不是把上限往上抬。
     */
    const val MAX_LINES = 300

    /** 读文件并按格式抽正文；读不出来返回空串。 */
    fun extract(file: File, format: ReferenceDocFormat): String {
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return ""
        val text = when (format) {
            ReferenceDocFormat.Text -> stripMarkdown(raw)
            ReferenceDocFormat.Html -> stripHtml(raw)
        }
        return limitLines(text, MAX_LINES)
    }

    /**
     * Markdown / 纯文本 → 纯文本。
     *
     * 去掉的是**记号**，内容一字不动：
     * - YAML 头（`---` 包裹的那一段）
     * - 标题井号、列表符号、引用符号
     * - 强调号（`**粗体**`）、行内代码的反引号
     * - 链接的地址部分（`[文字](地址)` → `文字`）
     * - 分隔线与表格的分隔行
     */
    fun stripMarkdown(text: String): String {
        var out = text
        // YAML 头：文件开头连续的 --- ... ---。
        out = FRONT_MATTER.replace(out, "")
        // 代码块围栏只去掉围栏本身，内容留着。
        out = out.replace(Regex("(?m)^\\s*```.*$"), "")
        // 表格分隔行（|---|---|）。
        out = out.replace(Regex("(?m)^\\s*\\|?[\\s:|-]+\\|[\\s:|-]*$"), "")
        // 分隔线。
        out = out.replace(Regex("(?m)^\\s*([-*_])(?:\\s*\\1){2,}\\s*$"), "")
        // 图片与链接：留下文字。
        out = out.replace(Regex("!\\[([^\\]]*)]\\([^)]*\\)"), "$1")
        out = out.replace(Regex("\\[([^\\]]*)]\\([^)]*\\)"), "$1")
        // 行内代码的反引号。
        out = out.replace("`", "")
        // 强调号。
        out = out.replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
        out = out.replace(Regex("__(.+?)__"), "$1")
        out = out.replace(Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)"), "$1")
        // 行首的标题井号、列表符号、引用符号。
        out = out.replace(Regex("(?m)^\\s{0,3}#{1,6}\\s+"), "")
        out = out.replace(Regex("(?m)^\\s*[-*+]\\s+"), "")
        out = out.replace(Regex("(?m)^\\s*\\d+[.)]\\s+"), "")
        out = out.replace(Regex("(?m)^\\s*>\\s?"), "")
        return cleanBlankLines(out)
    }

    /**
     * HTML → 纯文本。
     *
     * 先删脚本与样式（里面的文字不是正文），再把块级标签换成换行，最后去掉剩下的标签。
     */
    fun stripHtml(html: String): String {
        var out = html
        out = out.replace(Regex("(?is)<script.*?</script>"), " ")
        out = out.replace(Regex("(?is)<style.*?</style>"), " ")
        out = out.replace(Regex("(?s)<!--.*?-->"), " ")
        // 块级标签换成换行，免得整篇挤成一行。
        out = out.replace(Regex("(?i)</?(p|div|br|li|ul|ol|tr|table|tbody|thead|section|article|h[1-6]|blockquote|pre|hr|figure|figcaption)[^>]*>"), "\n")
        out = out.replace(Regex("(?i)</?(td|th)[^>]*>"), " ")
        out = out.replace(Regex("(?s)<[^>]+>"), "")
        out = decodeEntities(out)
        return cleanBlankLines(out)
    }

    /** 只留前 [maxLines] 行（空行也算一行）。 */
    fun limitLines(text: String, maxLines: Int): String {
        val lines = text.split('\n')
        if (lines.size <= maxLines) return text
        return lines.take(maxLines).joinToString("\n")
    }

    /** 常见的 HTML 实体（含数字实体）→ 字符。 */
    fun decodeEntities(text: String): String {
        var out = text
        for ((entity, char) in ENTITIES) {
            out = out.replace(entity, char)
        }
        return out.replace(Regex("&#(\\d+);")) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
        }
    }

    /** 去掉行尾空白，把连续空行压成一个。 */
    private fun cleanBlankLines(text: String): String {
        val lines = text.split('\n').map { it.trimEnd() }
        val out = StringBuilder()
        var blank = 0
        for (line in lines) {
            if (line.isBlank()) {
                blank++
                if (blank > 1) continue
            } else {
                blank = 0
            }
            if (out.isNotEmpty()) out.append('\n')
            out.append(line)
        }
        return out.toString()
    }

    /** 文件开头的 YAML 头。 */
    private val FRONT_MATTER = Regex("(?s)\\A---\\r?\\n.*?\\r?\\n---\\r?\\n")

    /** 实体表。 */
    private val ENTITIES = listOf(
        "&nbsp;" to " ",
        "&amp;" to "&",
        "&lt;" to "<",
        "&gt;" to ">",
        "&quot;" to "\"",
        "&apos;" to "'",
        "&mdash;" to "—",
        "&ndash;" to "–",
        "&hellip;" to "…",
        "&middot;" to "·",
        "&laquo;" to "«",
        "&raquo;" to "»",
    )
}
