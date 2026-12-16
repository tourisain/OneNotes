package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.data.security.Base64StreamEncoder
import java.io.ByteArrayOutputStream
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 流式 base64 编码（纯 JVM）。
 *
 * 第 32 期实测挖出来的坑：**大小 % 3 == 1 的图片，导出后少了最后一个字节**
 * （JPEG 的 EOI 标记 d9 就这么没了，图会打不开）。
 * 所以这里用「刚好需要填充位」的长度钉住它。
 */
class Base64StreamEncoderTest {
    private fun encode(data: ByteArray, chunkSize: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val encoder = Base64StreamEncoder(out)
        var index = 0
        while (index < data.size) {
            val length = minOf(chunkSize, data.size - index)
            encoder.write(data.copyOfRange(index, index + length), length)
            index += length
        }
        encoder.finish()
        return out.toByteArray()
    }

    @Test
    fun everyByteSurvivesTheRoundTrip() {
        // 长度 % 3 == 1 —— base64 要补两个 '='，正是丢字节的那一档。
        val data = ByteArray(227_047) { (it % 251).toByte() }

        val encoded = encode(data, chunkSize = 64 * 1024)
        val decoded = Base64.getDecoder().decode(encoded)

        assertEquals(data.size, decoded.size)
        assertTrue(data.contentEquals(decoded))
    }

    @Test
    fun everyByteSurvivesWithTinyChunks() {
        // 换一种分块方式（每块都不是 3 的整数倍）—— 同样不能丢字节。
        val data = ByteArray(1024) { (it % 97).toByte() }

        val decoded = Base64.getDecoder().decode(encode(data, chunkSize = 7))

        assertEquals(data.size, decoded.size)
        assertTrue(data.contentEquals(decoded))
    }

    @Test
    fun everyByteSurvivesWithOneByteChunks() {
        val data = ByteArray(64) { it.toByte() }

        val decoded = Base64.getDecoder().decode(encode(data, chunkSize = 1))

        assertTrue(data.contentEquals(decoded))
    }
}
