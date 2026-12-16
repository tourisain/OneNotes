package com.tourisain.onenotes.data.update

import android.content.ContextWrapper
import java.io.File
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 更新下载的断点续连与「不完整包不许装」。
 *
 * 用 OkHttp 拦截器顶替网络（不引新依赖、也不依赖 socket 的关闭时机）：
 * 精确控制「这一段只发多少字节」，于是断线、续传、残包三种情况都能稳定复现。
 */
class AppSelfUpdaterResumeTest {
    /** 单测用的假 Context：只需要 cacheDir。 */
    private class FakeContext(private val cacheDir: File) : ContextWrapper(null) {
        override fun getCacheDir(): File = cacheDir
    }

    /**
     * 假服务器。
     *
     * [cutAfterBytes] 大于 0 时：响应声明完整长度，却只给这么多字节 ——
     * 客户端读到一半就会报「连接提前结束」，正是断网时的样子。
     */
    private class FakeServer(private val payload: ByteArray) {
        val rangeHeaders = mutableListOf<String>()
        var cutAfterBytes: Int = -1

        val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val request = chain.request()
                val range = request.header("Range")
                rangeHeaders += range ?: ""
                val start = range?.removePrefix("bytes=")?.substringBefore('-')?.toLongOrNull() ?: 0L
                val slice = payload.copyOfRange(start.toInt(), payload.size)
                val delivered = if (cutAfterBytes > 0) {
                    slice.copyOfRange(0, minOf(cutAfterBytes, slice.size))
                } else {
                    slice
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (range != null) 206 else 200)
                    .message(if (range != null) "Partial Content" else "OK")
                    .header("Content-Length", slice.size.toString())
                    .apply {
                        if (range != null) {
                            header(
                                "Content-Range",
                                "bytes $start-${payload.size - 1}/${payload.size}",
                            )
                        }
                    }
                    .body(TruncatedBody(delivered, slice.size.toLong()))
                    .build()
            })
            .build()
    }

    /** 声明长度比实际内容长的响应体：客户端会认为连接提前结束。 */
    private class TruncatedBody(private val bytes: ByteArray, private val declared: Long) : ResponseBody() {
        private val buffer = Buffer().apply { write(bytes) }

        override fun contentType(): MediaType? = null

        override fun contentLength(): Long = declared

        override fun source() = buffer
    }

    private fun tempDir(): File =
        File.createTempFile("update-test", "").also {
            it.delete()
            it.mkdirs()
        }

    @Test
    fun anInterruptedDownloadResumesFromWhereItStopped() {
        val payload = ByteArray(50_000) { (it % 251).toByte() }
        val server = FakeServer(payload)
        val dir = tempDir()
        try {
            val updater = AppSelfUpdater(FakeContext(dir), server.client)

            server.cutAfterBytes = 20_000
            val first = runBlocking {
                updater.download(
                    url = "http://example.invalid/app.apk",
                    expectedSha256 = "",
                    fileName = "app.apk",
                    expectedSize = payload.size.toLong(),
                )
            }
            assertTrue("第一次应当失败：$first", first is AppSelfUpdater.Result.Failed)
            // 半截包只能在临时文件里，正式路径上不能有。
            assertFalse(File(dir, "updates/app.apk").exists())
            assertEquals(20_000L, File(dir, "updates/app.apk.part").length())

            server.cutAfterBytes = -1
            val second = runBlocking {
                updater.download(
                    url = "http://example.invalid/app.apk",
                    expectedSha256 = "",
                    fileName = "app.apk",
                    expectedSize = payload.size.toLong(),
                )
            }
            assertTrue(
                "第二次应当下完：$second（服务器收到的 Range：${server.rangeHeaders}）",
                second is AppSelfUpdater.Result.Ready,
            )
            // 第二次请求带了 Range —— 说明是续传，不是从头再下。
            assertEquals(2, server.rangeHeaders.size)
            assertEquals("", server.rangeHeaders[0])
            assertTrue(
                "第二次应当带 Range：${server.rangeHeaders[1]}",
                server.rangeHeaders[1].startsWith("bytes=20000-"),
            )
            val final = File(dir, "updates/app.apk")
            assertEquals(payload.size.toLong(), final.length())
            assertTrue(payload.contentEquals(final.readBytes()))
            // 转正之后不该留下残片。
            assertFalse(File(dir, "updates/app.apk.part").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aTruncatedPackageLeftByAnOlderVersionIsNotTreatedAsDownloaded() {
        val payload = ByteArray(40_000) { (it % 97).toByte() }
        val server = FakeServer(payload)
        val dir = tempDir()
        try {
            // 模拟旧版本直接写正式路径留下的半截包。
            val updates = File(dir, "updates").apply { mkdirs() }
            File(updates, "app.apk").writeBytes(payload.copyOfRange(0, 500))

            val updater = AppSelfUpdater(FakeContext(dir), server.client)
            val result = runBlocking {
                updater.download(
                    url = "http://example.invalid/app.apk",
                    expectedSha256 = "",
                    fileName = "app.apk",
                    expectedSize = payload.size.toLong(),
                )
            }

            assertTrue("应当重新下完整包：$result", result is AppSelfUpdater.Result.Ready)
            assertEquals(payload.size.toLong(), File(updates, "app.apk").length())
            assertTrue(payload.contentEquals(File(updates, "app.apk").readBytes()))
            assertFalse(File(updates, "app.apk.part").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aCompleteDownloadWithTheRightChecksumIsReady() {
        val payload = ByteArray(30_000) { (it % 31).toByte() }
        val server = FakeServer(payload)
        val dir = tempDir()
        try {
            val updater = AppSelfUpdater(FakeContext(dir), server.client)
            val sha = AppSelfUpdater.sha256Of(
                File(dir, "payload").apply { writeBytes(payload) },
            )
            val result = runBlocking {
                updater.download(
                    url = "http://example.invalid/app.apk",
                    expectedSha256 = sha,
                    fileName = "app.apk",
                    expectedSize = payload.size.toLong(),
                )
            }

            assertTrue(result is AppSelfUpdater.Result.Ready)
            assertEquals(payload.size.toLong(), File(dir, "updates/app.apk").length())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aChecksumMismatchIsReportedAndThePartialFileIsDropped() {
        val payload = ByteArray(30_000) { (it % 31).toByte() }
        val server = FakeServer(payload)
        val dir = tempDir()
        try {
            val updater = AppSelfUpdater(FakeContext(dir), server.client)
            val result = runBlocking {
                updater.download(
                    url = "http://example.invalid/app.apk",
                    expectedSha256 = "0".repeat(64),
                    fileName = "app.apk",
                    expectedSize = payload.size.toLong(),
                )
            }

            assertTrue(result is AppSelfUpdater.Result.ChecksumMismatch)
            // 对不上就不能装：正式路径上不能有包，残片也不能留。
            assertFalse(File(dir, "updates/app.apk").exists())
            assertFalse(File(dir, "updates/app.apk.part").exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
