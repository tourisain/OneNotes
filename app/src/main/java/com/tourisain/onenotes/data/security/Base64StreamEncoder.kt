package com.tourisain.onenotes.data.security

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.Base64

/**
 * 流式 base64 编码。
 *
 * 备份可以是几十 MB —— 一次性 [Base64.getEncoder].encode 整份会把它整个复制一份，
 * 内存就吃在这儿。这里按 3 字节一组（base64 的最小单位）边写边编，内存只跟一块缓冲成正比。
 *
 * 用法：write(...) 任意次，最后 finish()。
 */
internal class Base64StreamEncoder(private val out: OutputStream) {
    /** 不足 3 字节的尾巴 —— 等下一块来了拼上一起编。 */
    private val pending = ByteArrayOutputStream()

    fun write(bytes: ByteArray, length: Int) {
        pending.write(bytes, 0, length)
        flushFullTriples()
    }

    fun write(bytes: ByteArray) = write(bytes, bytes.size)

    /** 编掉能编的部分（3 字节的整数倍 —— 编出来的没有填充位）。 */
    private fun flushFullTriples() {
        val size = pending.size()
        val usable = size - size % 3
        if (usable <= 0) return
        val chunk = pending.toByteArray()
        out.write(Base64.getEncoder().encode(chunk.copyOfRange(0, usable)))
        pending.reset()
        pending.write(chunk, usable, size - usable)
    }

    /** 收尾：编完剩下的（不足 3 字节的补填充位）。 */
    fun finish() {
        flushFullTriples()
        val rest = pending.toByteArray()
        if (rest.isNotEmpty()) out.write(Base64.getEncoder().encode(rest))
        pending.reset()
    }
}
