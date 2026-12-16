package com.tourisain.onenotes.ui.reference

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 导入失败的原因。
 */
enum class FileImportFailure {
    /** 文件读不到（权限没了、文件被删了、格式不认识）。 */
    Unreadable,

    /** 文件里没有可导入的内容（空文本、渲染不出来的 PDF）。 */
    Empty,

    /** 存不成画作（数据库满、磁盘写不进去）。 */
    SaveFailed,
}

/**
 * 导入结果。
 */
sealed interface FileImportResult {
    /** 读到了内容。 */
    data class Success(val title: String, val content: FileImportContent) : FileImportResult

    /** 读不到。 */
    data class Failure(val reason: FileImportFailure) : FileImportResult
}

/**
 * 导入出来的东西。
 *
 * 图片与 PDF 进图片层（PDF 是逐页），文本文件进文字层 —— **不把图片认成文字**。
 */
sealed interface FileImportContent {
    /** 文本文件 → 一段正文。 */
    data class Text(val text: String) : FileImportContent

    /** 图片文件 → 一张图；PDF → 逐页的图。 */
    data class Images(val images: List<ImportedImage>) : FileImportContent
}

/**
 * 把用户选的文件读成能画到画布上的东西。
 *
 * 三类文件三种走法：
 * - **图片**：整张图搬进画作（图片层）。
 * - **PDF**：逐页渲染成图（每页一层）。
 * - **文本 / Markdown / HTML**：读出来剥掉记号（文字层）。
 *
 * 这里**不做文字识别**：识别引擎只随 arm64 发布，在别的架构上会直接把进程带崩。
 */
@Singleton
class FileImporter @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** 导入用的临时目录。 */
    private val tempDir: File
        get() = File(context.cacheDir, TEMP_DIR).apply { mkdirs() }

    /**
     * 读一个文件。
     *
     * @param uri 用户选中的文件（SAF 给的 Uri）。
     * @param mode 图片进来时的样子（原图 / 铅笔素描）；PDF 与文本不看这个。
     */
    suspend fun import(uri: Uri, mode: ImportedImageMode): FileImportResult = withContext(Dispatchers.IO) {
        val name = displayName(uri)
        val mime = mimeType(uri)
        when (FileImportPolicy.kindOf(mime, name)) {
            FileImportKind.Image -> {
                val image = ImportedImages.fromUri(context, uri, mode)
                    ?: return@withContext FileImportResult.Failure(FileImportFailure.Unreadable)
                FileImportResult.Success(titleOf(name), FileImportContent.Images(listOf(image)))
            }

            FileImportKind.Pdf -> {
                val file = copyToTemp(uri, name)
                    ?: return@withContext FileImportResult.Failure(FileImportFailure.Unreadable)
                val images = try {
                    ImportedImages.fromPdf(context, file)
                } finally {
                    file.delete()
                }
                if (images.isEmpty()) {
                    FileImportResult.Failure(FileImportFailure.Empty)
                } else {
                    FileImportResult.Success(titleOf(name), FileImportContent.Images(images))
                }
            }

            FileImportKind.Text -> {
                val file = copyToTemp(uri, name)
                    ?: return@withContext FileImportResult.Failure(FileImportFailure.Unreadable)
                val text = try {
                    val format = if (FileImportPolicy.isHtml(mime, name)) {
                        ReferenceDocFormat.Html
                    } else {
                        ReferenceDocFormat.Text
                    }
                    ReferenceDocumentText.extract(file, format)
                } finally {
                    file.delete()
                }
                if (text.isBlank()) {
                    FileImportResult.Failure(FileImportFailure.Empty)
                } else {
                    FileImportResult.Success(titleOf(name), FileImportContent.Text(text))
                }
            }
        }
    }

    /** 文件名（系统给的显示名；拿不到就用 URI 尾巴）。 */
    private fun displayName(uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        }.getOrNull()
        return fromProvider?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment.orEmpty()
    }

    /** MIME 类型。 */
    private fun mimeType(uri: Uri): String? = runCatching {
        context.contentResolver.getType(uri)
    }.getOrNull()

    /** 标题：文件名去掉扩展名。 */
    private fun titleOf(name: String): String {
        val base = name.substringAfterLast('/')
        val dot = base.lastIndexOf('.')
        return if (dot > 0) base.substring(0, dot) else base
    }

    /** 复制到临时目录（PDFBox 与文本读取都要真实文件）。 */
    private fun copyToTemp(uri: Uri, name: String): File? {
        val target = File(tempDir, "import-${System.nanoTime()}-${safeName(name)}")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            target
        }.getOrElse {
            target.delete()
            null
        }
    }

    /** 文件名里的怪字符换成下划线。 */
    private fun safeName(name: String): String {
        val cleaned = name.map { if (it.isLetterOrDigit() || it == '.' || it == '-' || it == '_') it else '_' }
            .joinToString("")
        return cleaned.ifEmpty { "file" }
    }

    private companion object {
        /** 导入用的临时目录（相对 cacheDir）。 */
        const val TEMP_DIR = "import-temp"
    }
}
