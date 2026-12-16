package com.tourisain.onenotes.data.security

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 备份文件的加密（**流式**）。
 *
 * 备份不带大小上限（用户明确要求）—— 那就不能再「拼一个大 String 再加密」：
 * 那样一份几十 MB 的备份会在内存里存好几份副本，手机直接 OOM。
 *
 * 所以这里是**流式**的：
 * - 导出：正文一段一段喂进 AES-GCM，密文一段一段 base64 之后直接写进目标流；
 * - 导入：目标文件从头读，base64 一段一段解，密文一段一段喂进解密器，正文落到临时文件。
 *
 * **文件格式没变**：还是那个 JSON 信封（format/version/exportedAt/kdf/iterations/salt/iv/payload），
 * payload 还是 base64 的密文 —— 1.0.392 导出的老备份照样能导回来，WebDAV 同步也照样能用。
 *
 * 纯 JVM（只用 java.*），单测直接跑。
 */
object BackupCrypto {
    const val FORMAT = "onenotes.backup.password"
    private const val VERSION = 4
    private const val ITERATIONS = 240_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KDF = "PBKDF2WithHmacSHA256"

    /** 信封里 payload 字段的标记 —— 它是**最后一个**字段，所以正文可以接着往后流。 */
    private const val PAYLOAD_MARKER = "\"payload\":\""
    private const val PAYLOAD_TAIL = "\"}"
    /** 信封前面那些小字段一共不到 300 字节 —— 扫这么多足够把它们全读出来。 */
    private const val HEADER_SCAN_BYTES = 8 * 1024
    private const val QUOTE = 0x22.toByte()
    private const val BASE64_CHUNK_BYTES = 8 * 1024

    /**
     * 加密并写成备份文件。
     *
     * @param writePayload 把**明文正文**写进给它的流（流会负责加密 + base64 + 落盘）。
     */
    fun encryptTo(
        password: String,
        exportedAt: Long,
        out: OutputStream,
        writePayload: (OutputStream) -> Unit,
    ) {
        require(BackupPasswordPolicy.isStrong(password)) { "Backup password is not strong enough." }
        val salt = randomBytes(SALT_BYTES)
        val iv = randomBytes(IV_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(TAG_BITS, iv))
        out.write(envelopeHead(salt, iv, exportedAt).toByteArray(Charsets.UTF_8))
        val sink = EncryptingSink(out, cipher)
        writePayload(sink)
        sink.finish()
        out.write(PAYLOAD_TAIL.toByteArray(Charsets.UTF_8))
    }

    /**
     * 把备份文件解密成明文正文。
     *
     * @param input 备份文件流（必须是 [PushbackInputStream] —— 读信封小字段时把载荷起点推回去接着读）。
     */
    fun decryptTo(input: PushbackInputStream, password: String, out: OutputStream) {
        // 读信封小字段 —— **不推回**整个头，只把载荷起点之后的那段推回去。
        // （整个头推回去会把推回缓冲区占满，后面再推回一块就溢出了。）
        val head = readHeadBytes(input)
        val text = String(head, Charsets.UTF_8)
        val salt = base64Field(text, "salt") ?: error("Backup file is missing the salt.")
        val iv = base64Field(text, "iv") ?: error("Backup file is missing the IV.")
        val iterations = intField(text, "iterations") ?: ITERATIONS
        val marker = text.indexOf(PAYLOAD_MARKER)
        check(marker >= 0) { "Backup file is missing the payload." }
        val payloadStart = marker + PAYLOAD_MARKER.length
        if (payloadStart < head.size) input.unread(head, payloadStart, head.size - payloadStart)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            deriveKey(password, salt, iterations),
            GCMParameterSpec(TAG_BITS, iv),
        )
        val decoder = Base64.getDecoder()
        val pending = ByteArrayOutputStream()
        val chunk = ByteArray(BASE64_CHUNK_BYTES)
        while (true) {
            val read = input.read(chunk)
            if (read < 0) error("Backup file is truncated.")
            var index = 0
            while (index < read && chunk[index] != QUOTE) {
                pending.write(chunk[index].toInt())
                index++
            }
            decodePending(pending, decoder, cipher, out)
            if (index < read) {
                // 结尾的引号（以及它后面可能有的 }）推回去。
                input.unread(chunk, index, read - index)
                break
            }
        }
        // 最后不足 4 个的一组（带填充位）解出来，喂给解密器做校验。
        val rest = pending.toByteArray()
        if (rest.isNotEmpty()) {
            val tail = decoder.decode(rest)
            if (tail.isNotEmpty()) out.write(cipher.update(tail))
        }
        out.write(cipher.doFinal())
    }

    /**
     * 这个备份文件是什么格式。
     *
     * 决定导入走哪条路：密码格式走流式，老格式（v1 ~ v3、还有用设备密钥加密的那种）整个读进来解析。
     * **不消费输入流**（读到的字节会推回去）。
     */
    fun detectFormat(input: PushbackInputStream): String {
        val head = readHeadBytes(input)
        if (head.isEmpty()) return ""
        input.unread(head, 0, head.size)
        return stringField(String(head, Charsets.UTF_8), "format").orEmpty()
    }

    // ---------------- 内部 ----------------

    /** 明文入口：写进来的字节被加密、base64、落盘。 */
    private class EncryptingSink(
        private val out: OutputStream,
        private val cipher: Cipher,
    ) : OutputStream() {
        private val encoder = Base64StreamEncoder(out)

        override fun write(byteValue: Int) {
            write(byteArrayOf(byteValue.toByte()), 0, 1)
        }

        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            if (length <= 0) return
            val encrypted = cipher.update(bytes, offset, length) ?: return
            if (encrypted.isNotEmpty()) encoder.write(encrypted)
        }

        override fun flush() {
            out.flush()
        }

        fun finish() {
            val tail = cipher.doFinal()
            if (tail.isNotEmpty()) encoder.write(tail)
            encoder.finish()
        }
    }

    private fun envelopeHead(salt: ByteArray, iv: ByteArray, exportedAt: Long): String {
        val saltText = salt.toBase64()
        val ivText = iv.toBase64()
        return "{\"format\":\"$FORMAT\",\"version\":$VERSION,\"exportedAt\":$exportedAt," +
            "\"kdf\":\"$KDF\",\"iterations\":$ITERATIONS," +
            "\"salt\":\"$saltText\",\"iv\":\"$ivText\"," +
            PAYLOAD_MARKER
    }

    /** 读文件开头（**不推回** —— 推回由调用方决定推哪一段）。 */
    private fun readHeadBytes(input: PushbackInputStream): ByteArray {
        val buffer = ByteArray(HEADER_SCAN_BYTES)
        var total = 0
        while (total < buffer.size) {
            val read = input.read(buffer, total, buffer.size - total)
            if (read < 0) break
            total += read
        }
        return buffer.copyOf(total)
    }

    /** 把攒着的 base64 按 4 个一组解开，喂给解密器。 */
    private fun decodePending(
        pending: ByteArrayOutputStream,
        decoder: Base64.Decoder,
        cipher: Cipher,
        out: OutputStream,
    ) {
        val size = pending.size()
        val usable = size - size % 4
        if (usable <= 0) return
        val bytes = pending.toByteArray()
        val decoded = decoder.decode(bytes.copyOfRange(0, usable))
        pending.reset()
        pending.write(bytes, usable, size - usable)
        if (decoded.isNotEmpty()) {
            val plain = cipher.update(decoded)
            if (plain.isNotEmpty()) out.write(plain)
        }
    }

    /** 取一个字符串字段的值（去掉引号）。 */
    private fun stringField(text: String, name: String): String? {
        val marker = "\"$name\":"
        val index = text.indexOf(marker)
        if (index < 0) return null
        val start = index + marker.length
        if (start >= text.length || text[start] != '"') return null
        val end = text.indexOf('"', start + 1)
        if (end < 0) return null
        return text.substring(start + 1, end)
    }

    /** 取一个 base64 字段（salt / iv）。 */
    private fun base64Field(text: String, name: String): ByteArray? {
        val value = stringField(text, name) ?: return null
        return runCatching { Base64.getDecoder().decode(value) }.getOrNull()
    }

    /** 取一个整数字段。 */
    private fun intField(text: String, name: String): Int? {
        val marker = "\"$name\":"
        val index = text.indexOf(marker)
        if (index < 0) return null
        val start = index + marker.length
        var end = start
        while (end < text.length && text[end].isDigit()) end++
        if (end == start) return null
        return text.substring(start, end).toIntOrNull()
    }

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int = ITERATIONS): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        val key = SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(key, "AES")
    }

    private fun randomBytes(size: Int): ByteArray =
        ByteArray(size).also { SecureRandom().nextBytes(it) }

    private fun ByteArray.toBase64(): String = Base64.getEncoder().encodeToString(this)
}
