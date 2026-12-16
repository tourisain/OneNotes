package com.tourisain.onenotes.ui.reference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceDownloadPolicyTest {
    /** PDF 文件头（判定只看这几个字节）。 */
    private val pdfHead = "%PDF-".toByteArray(Charsets.US_ASCII)

    /** 造一份带 PDF 文件头的假内容。 */
    private fun pdfBytes(size: Int = 4096): ByteArray {
        val bytes = ByteArray(size)
        pdfHead.copyInto(bytes)
        return bytes
    }

    @Test
    fun aWellFormedPdfPasses() {
        val bytes = pdfBytes()
        assertNull(
            ReferenceDownloadPolicy.classify(
                statusCode = 200,
                head = bytes,
                length = bytes.size.toLong(),
                declaredLength = bytes.size.toLong(),
            ),
        )
    }

    @Test
    fun htmlInsteadOfPdfIsRejected() {
        val html = "<html>not a pdf</html>".toByteArray(Charsets.UTF_8)
        assertEquals(
            ReferenceDownloadFailure.InvalidFile,
            ReferenceDownloadPolicy.classify(
                statusCode = 200,
                head = html,
                length = html.size.toLong(),
                declaredLength = html.size.toLong(),
            ),
        )
    }

    @Test
    fun theStatusCodeIsJudgedBeforeTheBody() {
        // 0 = 根本没拿到响应（没网）。
        assertEquals(
            ReferenceDownloadFailure.NetworkUnavailable,
            ReferenceDownloadPolicy.classify(0, ByteArray(0), 0L, -1L),
        )
        assertEquals(
            ReferenceDownloadFailure.NotFound,
            ReferenceDownloadPolicy.classify(404, ByteArray(0), 0L, -1L),
        )
        assertEquals(
            ReferenceDownloadFailure.ServerError,
            ReferenceDownloadPolicy.classify(500, ByteArray(0), 0L, -1L),
        )
    }

    @Test
    fun anEmptyBodyIsAFailure() {
        assertEquals(
            ReferenceDownloadFailure.InvalidFile,
            ReferenceDownloadPolicy.classify(200, ByteArray(0), 0L, 0L),
        )
    }

    @Test
    fun aTooSmallFileIsRejected() {
        assertEquals(
            ReferenceDownloadFailure.InvalidFile,
            ReferenceDownloadPolicy.classify(200, pdfHead, pdfHead.size.toLong(), -1L),
        )
    }

    @Test
    fun anOversizedFileIsRejected() {
        // 服务端声明的长度超了上限：直接当失败，不把 64 MB 拉下来再判断。
        assertEquals(
            ReferenceDownloadFailure.TooLarge,
            ReferenceDownloadPolicy.classify(
                statusCode = 200,
                head = pdfHead,
                length = 4096L,
                declaredLength = ReferenceDownloadPolicy.MAX_PDF_BYTES + 1,
            ),
        )
        // 实际收到的超了上限也一样。
        assertEquals(
            ReferenceDownloadFailure.TooLarge,
            ReferenceDownloadPolicy.classify(
                statusCode = 200,
                head = pdfHead,
                length = ReferenceDownloadPolicy.MAX_PDF_BYTES + 1,
                declaredLength = -1L,
            ),
        )
    }

    @Test
    fun theCacheIsOnlyReusableWhenTheHeadIsPdfAndTheSizeIsSane() {
        assertTrue(ReferenceDownloadPolicy.isUsableCache(pdfHead, 4096L))
        assertFalse(
            ReferenceDownloadPolicy.isUsableCache("<html>".toByteArray(Charsets.UTF_8), 4096L),
        )
        assertFalse(ReferenceDownloadPolicy.isUsableCache(pdfHead, 10L))
        assertFalse(
            ReferenceDownloadPolicy.isUsableCache(pdfHead, ReferenceDownloadPolicy.MAX_PDF_BYTES + 1),
        )
    }

    /** 多语种资料不是 PDF：不能用 `%PDF-` 文件头去卡它。 */
    @Test
    fun textAndHtmlPassWhenTheyAreNotExpectedToBePdf() {
        val html = "<html><body>".plus("gramática ".repeat(60)).plus("</body></html>")
            .toByteArray(Charsets.UTF_8)

        assertNull(
            ReferenceDownloadPolicy.classify(
                statusCode = 200,
                head = html,
                length = html.size.toLong(),
                declaredLength = html.size.toLong(),
                expectPdf = false,
            ),
        )
        assertTrue(ReferenceDownloadPolicy.isUsableCache(html, html.size.toLong(), expectPdf = false))
        // 但太小还是不行。
        val tiny = "hi".toByteArray(Charsets.UTF_8)
        assertEquals(
            ReferenceDownloadFailure.InvalidFile,
            ReferenceDownloadPolicy.classify(
                statusCode = 200,
                head = tiny,
                length = tiny.size.toLong(),
                declaredLength = tiny.size.toLong(),
                expectPdf = false,
            ),
        )
    }

    /** 每个节点都说没有这个文件 → 确实不存在。 */
    @Test
    fun everyNodeSayingNotFoundMeansTheFileIsMissing() {
        assertEquals(
            ReferenceDownloadFailure.NotFound,
            ReferenceDownloadPolicy.resolveFallbackFailure(
                listOf(ReferenceDownloadFailure.NotFound, ReferenceDownloadFailure.NotFound),
            ),
        )
    }

    /** 有一个节点连不上 → 报网络不可达（让用户去换网，而不是以为文件没了）。 */
    @Test
    fun anUnreachableNodeWinsOverNotFound() {
        assertEquals(
            ReferenceDownloadFailure.NetworkUnavailable,
            ReferenceDownloadPolicy.resolveFallbackFailure(
                listOf(
                    ReferenceDownloadFailure.NotFound,
                    ReferenceDownloadFailure.NetworkUnavailable,
                ),
            ),
        )
    }

    /** 没有网络问题时，取第一个非 404 的原因。 */
    @Test
    fun theFirstNonNotFoundReasonIsUsedWhenThereIsNoNetworkProblem() {
        assertEquals(
            ReferenceDownloadFailure.ServerError,
            ReferenceDownloadPolicy.resolveFallbackFailure(
                listOf(
                    ReferenceDownloadFailure.NotFound,
                    ReferenceDownloadFailure.ServerError,
                    ReferenceDownloadFailure.InvalidFile,
                ),
            ),
        )
    }

    @Test
    fun noFailureAtAllIsTreatedAsUnreachable() {
        assertEquals(
            ReferenceDownloadFailure.NetworkUnavailable,
            ReferenceDownloadPolicy.resolveFallbackFailure(emptyList()),
        )
    }
}
