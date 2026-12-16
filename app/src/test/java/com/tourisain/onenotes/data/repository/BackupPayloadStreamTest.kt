package com.tourisain.onenotes.data.repository

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 备份正文的**流式**读写（纯 JVM）。
 *
 * 第 32 期：备份不再有大小上限 —— 正文是流着写、流着读的，图片一张一张落盘。
 * 这里盯三件事：
 * - 一幅画和它的图片能原样回来；
 * - 1.0.392 导出的老备份（整个正文一个长行、图片塞在画作对象里）照样读得动；
 * - 一幅画解不出内容时只丢那一幅，不带崩整份备份。
 */
class BackupPayloadStreamTest {
    private val root = File(System.getProperty("java.io.tmpdir"), "onenotes-backup-payload-${System.nanoTime()}")

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    private class Collected {
        val images = LinkedHashMap<String, ByteArrayOutputStream>()
        val paintings = mutableListOf<JSONObject>()
        var settings: JSONObject? = null
        var notebooks: JSONObject? = null

        val sink = BackupImageSink { path ->
            ByteArrayOutputStream().also { images[path] = it }
        }

        fun decoded(): List<BackupPainting> = paintings.mapNotNull { BackupPaintingCodec.decodeOne(it) }
    }

    private fun read(payload: String): Collected {
        val collected = Collected()
        runBlocking {
            BackupPayloadReader.read(
                payload = ByteArrayInputStream(payload.toByteArray(Charsets.UTF_8)),
                images = collected.sink,
                onSettings = { collected.settings = it },
                onNotebooks = { collected.notebooks = it },
                onPainting = { collected.paintings.add(it) },
            )
        }
        return collected
    }

    @Test
    fun aPaintingAndItsPicturesSurviveTheRoundTrip() {
        val image = File(root, "p1/0.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(7, 8, 9))
        }
        val out = ByteArrayOutputStream()
        val writer = BackupPayloadWriter(out)
        writer.writeHeader(
            exportedAt = 1L,
            settings = JSONObject().put("language", "System"),
            notebooks = JSONObject().put("items", JSONArray()),
        )
        writer.writePainting(
            BackupPainting(
                id = "p1",
                title = "标题",
                contentJson = """{"layers":[]}""",
                strokeCount = 3,
                createdAt = 10L,
                updatedAt = 20L,
                notebookId = "nb1",
            ),
            listOf("p1/0.jpg" to image),
        )
        writer.finish()

        val collected = read(out.toString(Charsets.UTF_8.name()))

        val painting = collected.decoded().single()
        assertEquals("p1", painting.id)
        assertEquals("标题", painting.title)
        assertEquals(3, painting.strokeCount)
        assertEquals("nb1", painting.notebookId)
        assertEquals("System", collected.settings?.optString("language"))
        assertEquals(listOf(7, 8, 9), collected.images.getValue("p1/0.jpg").toByteArray().map { it.toInt() })
    }

    @Test
    fun anOldBackupLayoutIsStillReadable() {
        // 1.0.392 导出的备份：整个正文是一个长行，图片塞在画作对象里。
        val bytes = byteArrayOf(4, 5, 6)
        val legacy = JSONObject()
            .put("format", "onenotes.backup")
            .put("version", 4)
            .put("exportedAt", 1)
            .put("settings", JSONObject().put("language", "System"))
            .put("notebooks", JSONObject().put("items", JSONArray()).put("links", JSONArray()))
            .put(
                "paintings",
                JSONArray().put(
                    JSONObject()
                        .put("id", "p1")
                        .put("title", "旧备份")
                        .put("contentJson", "{\"layers\":[]}")
                        .put("strokeCount", 2)
                        .put("createdAt", 1)
                        .put("updatedAt", 2)
                        .put("notebookId", "")
                        .put(
                            "images",
                            JSONObject().put("p1/0.jpg", Base64.getEncoder().encodeToString(bytes)),
                        ),
                ),
            )

        val collected = read(legacy.toString())

        val painting = collected.decoded().single()
        assertEquals("p1", painting.id)
        assertEquals("旧备份", painting.title)
        assertEquals(listOf(4, 5, 6), collected.images.getValue("p1/0.jpg").toByteArray().map { it.toInt() })
    }

    @Test
    fun aPaintingWithoutContentIsSkippedAndTheRestIsRead() {
        val payload = """
            {"format":"onenotes.backup","paintings":[{"title":"没有 id"},{"id":"p2","title":"好的"}]}
        """.trimIndent()

        val decoded = read(payload).decoded()

        assertEquals(1, decoded.size)
        assertEquals("p2", decoded.single().id)
    }

    @Test
    fun aBackupWithoutPaintingsIsReadWithoutError() {
        // v1 ~ v3 的备份只有旧手写笔记的 notes 段 —— 没有 paintings 段。
        val payload = """{"format":"onenotes.backup","version":3,"notes":[{"id":"n1"}]}"""

        val collected = read(payload)

        assertTrue(collected.decoded().isEmpty())
        // 这份老备份没有 settings 段 —— 读不出就算了，不报错。
        assertEquals(null, collected.settings)
    }
}
