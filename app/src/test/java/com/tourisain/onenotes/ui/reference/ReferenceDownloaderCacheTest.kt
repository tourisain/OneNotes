package com.tourisain.onenotes.ui.reference

import android.content.ContextWrapper
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 「下过的资料再进来要显示已下载」。
 *
 * 判据跟下载器写缓存时完全一致：文件在 + 大小标记对得上 + 文件头对得上。
 * 这三样少一样，就不算下好（半截文件、别人塞进来的文件都不能算）。
 */
class ReferenceDownloaderCacheTest {
    /** 单测用的假 Context：只需要 filesDir。 */
    private class FakeContext(private val filesDir: File) : ContextWrapper(null) {
        override fun getFilesDir(): File = filesDir
    }

    private fun examItem(
        examFileName: String = "cet4_2025_06_1.pdf",
        answerFileName: String? = null,
    ) = ReferenceExamItem(
        level = ReferenceLevel.Cet4,
        session = "2025.06",
        setNo = 1,
        lastSetNo = 1,
        examFileName = examFileName,
        answerFileName = answerFileName,
        sourceUrl = ReferenceCatalog.REPO_URL,
        sourcePath = "四级真题/2025.06/真题PDF/$examFileName",
    )

    private fun docItem() = ReferenceDocItem(
        id = "fr-cod-coi",
        language = ReferenceLanguage.French,
        title = "COD et COI",
        repo = "Chenbao2021/French",
        branch = "main",
        path = "Grammaire/009_ COD COI.md",
        format = ReferenceDocFormat.Text,
    )

    private fun newCache(): File {
        val root = Files.createTempDirectory("ref-cache").toFile()
        root.deleteOnExit()
        return File(root, ReferenceDownloader.CACHE_DIR_NAME).apply { mkdirs() }
    }

    /** 写一份「像 PDF 的」文件：%PDF- 开头 + 凑够最小长度。 */
    private fun writePdf(dir: File, name: String, bytes: Int = 2048) {
        val payload = ByteArray(bytes)
        "%PDF-".toByteArray(Charsets.US_ASCII).copyInto(payload)
        File(dir, name).writeBytes(payload)
    }

    private fun writeMarker(dir: File, name: String, bytes: Long) {
        File(dir, "$name.size").writeText(bytes.toString())
    }

    @Test
    fun cachedPdfCountsAsDownloaded() {
        val cache = newCache()
        writePdf(cache, "cet4_2025_06_1.pdf")
        writeMarker(cache, "cet4_2025_06_1.pdf", 2048)

        val files = ReferenceDownloader(FakeContext(cache.parentFile)).cachedFiles(examItem())

        assertNotNull(files)
        assertEquals("cet4_2025_06_1.pdf", files?.primary?.name)
        assertNull(files?.secondary)
    }

    @Test
    fun fileWithoutSizeMarkerIsNotDownloaded() {
        val cache = newCache()
        writePdf(cache, "cet4_2025_06_1.pdf")
        // 没有大小标记 = 不是下载器转正的完整文件（可能是半截的）。

        val files = ReferenceDownloader(FakeContext(cache.parentFile)).cachedFiles(examItem())

        assertNull(files)
    }

    @Test
    fun truncatedFileIsNotDownloaded() {
        val cache = newCache()
        writePdf(cache, "cet4_2025_06_1.pdf", 2048)
        writeMarker(cache, "cet4_2025_06_1.pdf", 999)
        // 标记记的字节数跟文件实际长度对不上 = 文件被截过。

        val files = ReferenceDownloader(FakeContext(cache.parentFile)).cachedFiles(examItem())

        assertNull(files)
    }

    @Test
    fun answerFileIsOptionalButPickedUpWhenCached() {
        val withAnswerCache = newCache()
        writePdf(withAnswerCache, "cet4_2025_06_1.pdf")
        writeMarker(withAnswerCache, "cet4_2025_06_1.pdf", 2048)
        writePdf(withAnswerCache, "cet4_2025_06_1_ans.pdf")
        writeMarker(withAnswerCache, "cet4_2025_06_1_ans.pdf", 2048)

        val withAnswer = ReferenceDownloader(FakeContext(withAnswerCache.parentFile))
            .cachedFiles(examItem(answerFileName = "cet4_2025_06_1_ans.pdf"))
        assertNotNull(withAnswer)
        assertEquals("cet4_2025_06_1_ans.pdf", withAnswer?.secondary?.name)

        // 答案没下好时，真题照样算下好了（这份考次可以只导真题）。
        val examOnlyCache = newCache()
        writePdf(examOnlyCache, "cet4_2025_06_1.pdf")
        writeMarker(examOnlyCache, "cet4_2025_06_1.pdf", 2048)

        val examOnly = ReferenceDownloader(FakeContext(examOnlyCache.parentFile))
            .cachedFiles(examItem(answerFileName = "cet4_2025_06_1_ans.pdf"))
        assertNotNull(examOnly)
        assertNull(examOnly?.secondary)
    }

    @Test
    fun cachedDocCountsAsDownloaded() {
        val cache = newCache()
        val name = "fr-cod-coi-009__COD_COI.md"
        // 多语种资料的正文至少要 MIN_DOC_BYTES 字节才算数，太短的不认。
        val body = "x".repeat(300)
        File(cache, name).writeText(body)
        writeMarker(cache, name, body.length.toLong())

        val files = ReferenceDownloader(FakeContext(cache.parentFile)).cachedFiles(docItem())

        assertNotNull(files)
        assertEquals(name, files?.primary?.name)
    }
}
