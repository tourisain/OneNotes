package com.tourisain.onenotes.ui.reference

/**
 * 要导入的文件是什么类型。
 */
enum class FileImportKind {
    /** PDF 文档。 */
    Pdf,

    /** 图片。 */
    Image,

    /** 文本 / Markdown / HTML 这类纯文本文件。 */
    Text,
}

/**
 * 导入的纯规则：文件是什么类型、正文从哪儿来。
 *
 * 都是纯函数（不碰 Android 也不碰文件），能直接单测。
 */
object FileImportPolicy {
    /**
     * 按 MIME 与文件名判断文件类型。
     *
     * MIME 有时不准（系统给 `.md` 发 `text/plain`、给 `.pdf` 发 `application/octet-stream`），
     * 所以两个都看，**扩展名能定案就以扩展名为准**，MIME 只在扩展名不认识时兜底。
     */
    fun kindOf(mimeType: String?, fileName: String?): FileImportKind {
        val mime = mimeType?.lowercase()?.trim().orEmpty()
        val name = fileName?.lowercase()?.trim().orEmpty()
        return when {
            name.endsWith(".pdf") -> FileImportKind.Pdf
            IMAGE_EXTENSIONS.any { name.endsWith(it) } -> FileImportKind.Image
            mime == "application/pdf" -> FileImportKind.Pdf
            mime.startsWith("image/") -> FileImportKind.Image
            else -> FileImportKind.Text
        }
    }

    /** 是不是 HTML（决定要不要剥标签）。 */
    fun isHtml(mimeType: String?, fileName: String?): Boolean {
        val mime = mimeType?.lowercase()?.trim().orEmpty()
        val name = fileName?.lowercase()?.trim().orEmpty()
        return mime == "text/html" || name.endsWith(".html") || name.endsWith(".htm")
    }

    /** 认不出来的文件（没有扩展名）按文本试：纯文本读出来就是正文。 */
    private val IMAGE_EXTENSIONS = listOf(".jpg", ".jpeg", ".png", ".webp", ".bmp", ".heic", ".gif")
}
