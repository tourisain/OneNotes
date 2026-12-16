package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.data.security.Base64StreamEncoder
import java.io.File
import java.io.OutputStream
import org.json.JSONObject

/**
 * 备份正文（明文 JSON）的**流式**写。
 *
 * 正文长这样：`{"format":...,"settings":{...},"notebooks":{...},"paintings":[...]}`。
 * 画作一幅一幅写，图片一个一个从文件里流着读 —— 内存只跟一幅画成正比，
 * 备份再大也不会把它整个塞进内存（这是「备份不限大小」能成立的前提）。
 *
 * 纯 JVM（只用 java.* + org.json），单测直接跑。
 */
internal class BackupPayloadWriter(private val out: OutputStream) {
    private var paintingCount = 0

    fun writeHeader(exportedAt: Long, settings: JSONObject, notebooks: JSONObject) {
        val head = "{" +
            "\"format\":\"" + BACKUP_FORMAT + "\"," +
            "\"version\":" + BACKUP_VERSION + "," +
            "\"exportedAt\":" + exportedAt + "," +
            "\"settings\":" + settings.toString() + "," +
            "\"notebooks\":" + notebooks.toString() + "," +
            "\"paintings\":["
        out.write(head.toByteArray(Charsets.UTF_8))
    }

    /**
     * 写一幅画。图片从文件里流着读 —— [images] 是「相对路径 → 图片文件」。
     */
    fun writePainting(painting: BackupPainting, images: List<Pair<String, File>>) {
        if (paintingCount > 0) out.write(COMMA)
        paintingCount++
        val head = "{" +
            "\"id\":" + JSONObject.quote(painting.id) + "," +
            "\"title\":" + JSONObject.quote(painting.title) + "," +
            "\"contentJson\":" + JSONObject.quote(painting.contentJson) + "," +
            "\"strokeCount\":" + painting.strokeCount + "," +
            "\"createdAt\":" + painting.createdAt + "," +
            "\"updatedAt\":" + painting.updatedAt + "," +
            "\"notebookId\":" + JSONObject.quote(painting.notebookId) + "," +
            "\"images\":{"
        out.write(head.toByteArray(Charsets.UTF_8))
        images.forEachIndexed { index, entry ->
            if (index > 0) out.write(COMMA)
            // base64 的值也是 JSON 字符串 —— 引号不能少。
            out.write((JSONObject.quote(entry.first) + ":\"").toByteArray(Charsets.UTF_8))
            // 每张图**各编各的**：一张图是一个独立的 base64 字符串，
            // 共用一个编码器会把 3 字节分组跨图错位（后面的图全解不出来）。
            val encoder = Base64StreamEncoder(out)
            entry.second.inputStream().use { input ->
                val buffer = ByteArray(IMAGE_CHUNK_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    encoder.write(buffer, read)
                }
            }
            // 收尾（大小 % 3 != 0 时带填充位的那一组）**必须在收尾引号之前** ——
            // 写在引号后面的话，JSON 里那个值就少了最后一组（图会少最后一个字节）。
            encoder.finish()
            out.write(QUOTE)
        }
        out.write("}}".toByteArray(Charsets.UTF_8))
    }

    fun finish() {
        out.write("]}".toByteArray(Charsets.UTF_8))
    }

    private companion object {
        val COMMA = ",".toByteArray(Charsets.UTF_8)
        val QUOTE = "\"".toByteArray(Charsets.UTF_8)
        const val IMAGE_CHUNK_BYTES = 64 * 1024
    }
}

/** 备份正文的格式标识（写和读共用一份）。 */
internal const val BACKUP_FORMAT = "onenotes.backup"
/** v4 起备份里装的是画作（`paintings` 段）；v1 ~ v3 老备份照样能导，只是旧手写笔记被跳过。 */
internal const val BACKUP_VERSION = 4