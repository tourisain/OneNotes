package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.data.security.BackupCrypto
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PushbackInputStream
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 备份整条链（写 → 加密 → 解密 → 读）的端到端往返。
 *
 * 第 32 期设备实测抓到的坑：**每张图都少了最后一个字节**
 * （JPEG 的 EOI 标记 d9 没了，图打不开）。
 * 这里用真实长度的图片（% 3 == 1，要 base64 填充位）钉住整条链。
 */
class BackupRoundTripTest {
    private val root = File(System.getProperty("java.io.tmpdir"), "onenotes-backup-rt-${System.nanoTime()}")

    @org.junit.After
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun aBigPictureSurvivesTheWholeChain() {
        // 227_047 字节：% 3 == 1 —— base64 要补 '=='
        val bytes = ByteArray(227_047) { (it % 251).toByte() }
        val image = File(root, "p1/0.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(bytes)
        }

        val out = ByteArrayOutputStream()
        val writer = BackupPayloadWriter(out)
        writer.writeHeader(1L, JSONObject().put("language", "System"), JSONObject().put("items", JSONArray()))
        writer.writePainting(
            BackupPainting(
                id = "p1",
                title = "big",
                contentJson = """{"layers":[]}""",
                strokeCount = 0,
                createdAt = 1L,
                updatedAt = 2L,
                notebookId = "",
            ),
            listOf("p1/0.jpg" to image),
        )
        writer.finish()

        val plain = out.toString(Charsets.UTF_8.name())
        // 键里的斜杠：参考版 org.json 不转义，Android 版转义 —— 两种都要能找。
        val marker = "0.jpg\":\""
        val key = plain.indexOf(marker)
        assertTrue("正文里找不到那张图", key >= 0)
        val valueStart = key + marker.length
        val valueEnd = plain.indexOf('"', valueStart)
        val base64Chars = valueEnd - valueStart
        assertEquals("base64 字符数不对（少了一个 3 字节组）", 302_732, base64Chars)

        // 解码回来必须还是原来那些字节
        val decoded = Base64.getDecoder().decode(plain.substring(valueStart, valueEnd))
        assertEquals(bytes.size, decoded.size)
        assertTrue(bytes.contentEquals(decoded))
    }

    @Test
    fun aBigPictureSurvivesEncryptionToo() {
        val bytes = ByteArray(227_047) { (it % 251).toByte() }
        val image = File(root, "p2/0.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(bytes)
        }

        val payload = ByteArrayOutputStream()
        val writer = BackupPayloadWriter(payload)
        writer.writeHeader(1L, JSONObject().put("language", "System"), JSONObject().put("items", JSONArray()))
        writer.writePainting(
            BackupPainting(
                id = "p2",
                title = "big",
                contentJson = """{"layers":[]}""",
                strokeCount = 0,
                createdAt = 1L,
                updatedAt = 2L,
                notebookId = "",
            ),
            listOf("p2/0.jpg" to image),
        )
        writer.finish()

        val encrypted = ByteArrayOutputStream()
        BackupCrypto.encryptTo("Onenotes.2026x", 1L, encrypted) { sink ->
            sink.write(payload.toByteArray())
        }
        val decrypted = ByteArrayOutputStream()
        BackupCrypto.decryptTo(
            PushbackInputStream(ByteArrayInputStream(encrypted.toByteArray()), 32 * 1024),
            "Onenotes.2026x",
            decrypted,
        )

        val plain = decrypted.toString(Charsets.UTF_8.name())
        val marker = "0.jpg\":\""
        val key = plain.indexOf(marker)
        assertTrue("正文里找不到那张图", key >= 0)
        val valueStart = key + marker.length
        val valueEnd = plain.indexOf('"', valueStart)
        val decoded = Base64.getDecoder().decode(plain.substring(valueStart, valueEnd))
        assertEquals(bytes.size, decoded.size)
        assertTrue(bytes.contentEquals(decoded))
    }

    @Test
    fun theReaderGetsTheWholePictureBack() {
        val bytes = ByteArray(227_047) { (it % 251).toByte() }
        val image = File(root, "p3/0.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(bytes)
        }

        val out = ByteArrayOutputStream()
        val writer = BackupPayloadWriter(out)
        writer.writeHeader(1L, JSONObject().put("language", "System"), JSONObject().put("items", JSONArray()))
        writer.writePainting(
            BackupPainting(
                id = "p3",
                title = "big",
                contentJson = """{"layers":[]}""",
                strokeCount = 0,
                createdAt = 1L,
                updatedAt = 2L,
                notebookId = "",
            ),
            listOf("p3/0.jpg" to image),
        )
        writer.finish()

        val written = LinkedHashMap<String, ByteArrayOutputStream>()
        runBlocking {
            BackupPayloadReader.read(
                payload = ByteArrayInputStream(out.toByteArray()),
                images = { path -> ByteArrayOutputStream().also { written[path] = it } },
                onSettings = {},
                onNotebooks = {},
                onPainting = {},
            )
        }

        val restored = written.getValue("p3/0.jpg").toByteArray()
        assertEquals(bytes.size, restored.size)
        assertTrue(bytes.contentEquals(restored))
    }
}
