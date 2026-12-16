package com.tourisain.onenotes.data.security

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.PushbackInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 备份加密的**流式**往返（纯 JVM）。
 *
 * 第 32 期：备份不再有大小上限 —— 加密不能再「拼一个大 String 再加密」。
 * 这里盯两件事：流式加解密能还原出一样的正文；文件格式跟 1.0.392 一样
 * （老备份照样能导回来，WebDAV 同步协议也不变）。
 */
class BackupCryptoStreamTest {
    private val password = "Onenotes.2026x"

    private fun encrypt(payload: String): ByteArray {
        val out = ByteArrayOutputStream()
        BackupCrypto.encryptTo(password, 1234L, out) { sink ->
            sink.write(payload.toByteArray(Charsets.UTF_8))
        }
        return out.toByteArray()
    }

    private fun decrypt(bytes: ByteArray): String {
        val plain = ByteArrayOutputStream()
        BackupCrypto.decryptTo(
            PushbackInputStream(ByteArrayInputStream(bytes), PUSHBACK_BYTES),
            password,
            plain,
        )
        return plain.toString(Charsets.UTF_8.name())
    }

    @Test
    fun thePayloadSurvivesTheRoundTrip() {
        val payload = "{\"hello\":\"世界\",\"n\":\"${"x".repeat(100_000)}\"}"

        assertEquals(payload, decrypt(encrypt(payload)))
    }

    @Test
    fun theFileStillHasTheOldEnvelopeShape() {
        // 1.0.392 的备份也是这个信封 —— 老客户端要能认出来。
        val text = String(encrypt("{}"), Charsets.UTF_8)

        assertTrue(
            text.startsWith(
                "{\"format\":\"onenotes.backup.password\",\"version\":4,\"exportedAt\":1234,",
            ),
        )
        assertTrue(text.contains("\"kdf\":\"PBKDF2WithHmacSHA256\""))
        assertTrue(text.contains("\"iterations\":240000"))
        assertTrue(text.contains("\"salt\":\""))
        assertTrue(text.contains("\"iv\":\""))
        assertTrue(text.contains("\"payload\":\""))
        assertTrue(text.endsWith("\"}"))
    }

    @Test
    fun detectFormatDoesNotConsumeTheStream() {
        val bytes = encrypt("{}")
        val source = PushbackInputStream(ByteArrayInputStream(bytes), PUSHBACK_BYTES)

        assertEquals(BackupCrypto.FORMAT, BackupCrypto.detectFormat(source))
        // 读完格式之后，文件的内容还得在 —— 后面要接着解密。
        assertEquals(bytes.toList(), source.readBytes().toList())
    }

    @Test
    fun theWrongPasswordIsRejected() {
        val bytes = encrypt("{\"secret\":1}")

        val failed = runCatching {
            BackupCrypto.decryptTo(
                PushbackInputStream(ByteArrayInputStream(bytes), PUSHBACK_BYTES),
                "Wrong.Passw0rd",
                ByteArrayOutputStream(),
            )
        }.isFailure

        assertTrue(failed)
    }

    private companion object {
        const val PUSHBACK_BYTES = 32 * 1024
    }
}
