package com.tourisain.onenotes.data.repository

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Base64
import org.json.JSONObject
import org.json.JSONTokener

/**
 * 备份正文（明文 JSON）的**流式**读。
 *
 * 逐幅吐出画作 —— 内存只跟一幅画成正比，整份备份再大也不会整个读进内存。
 *
 * 走的是「顶层字段逐个读」的路子：`paintings` 段一个元素一个元素地读，
 * 别的段（settings / notebooks）读完就交出去。所以老备份（v1 ~ v4，一个长行）
 * 与新备份走的是**同一条**代码路。
 *
 * **图片是一张一张解码落盘的** —— 画作元素里的 `images` 段不攒成一个大字符串，
 * 读到一张就解一张、写一张。所以内存上界是**一张图**，不是一幅画。
 *
 * 纯 JVM（只用 java.* + org.json），单测直接跑。
 */
internal object BackupPayloadReader {
    /**
     * 读一份明文正文。
     *
     * @param images 备份里的图片往哪写（路径不可信，写之前必须过 [BackupImageStore.safeImageFile]）。
     * @param onSettings settings 段（老备份没这一段 → null）。
     * @param onNotebooks notebooks 段（老备份没这一段 → null）。
     * @param onPainting 逐幅吐出画作 —— 一幅一个 JSON 对象（不含图片，图片已经写进 [images] 了）。
     */
    suspend fun read(
        payload: InputStream,
        images: BackupImageSink,
        onSettings: suspend (JSONObject?) -> Unit,
        onNotebooks: suspend (JSONObject?) -> Unit,
        onPainting: suspend (JSONObject) -> Unit,
    ) {
        val reader = Reader(payload)
        reader.readTopLevel(images, onSettings, onNotebooks, onPainting)
    }

    /** 字节级的 JSON 读取器 —— 结构字符都是 ASCII，所以按字节走就够。 */
    private class Reader(private val input: InputStream) {
        private val buffer = ByteArray(16 * 1024)
        private var pos = 0
        private var end = 0

        private fun fill(): Boolean {
            if (pos < end) return true
            pos = 0
            val read = input.read(buffer)
            if (read <= 0) {
                end = 0
                return false
            }
            end = read
            return true
        }

        private fun peek(): Int {
            if (!fill()) return -1
            return buffer[pos].toInt() and 0xFF
        }

        private fun read(): Int {
            if (!fill()) return -1
            return buffer[pos++].toInt() and 0xFF
        }

        private fun skipWhitespace() {
            while (true) {
                val c = peek()
                if (c < 0 || !c.toChar().isWhitespace()) return
                pos++
            }
        }

        private fun expect(expected: Char) {
            skipWhitespace()
            val c = read()
            if (c != expected.code) error("Unexpected character in backup payload.")
        }

        /** 读一个 JSON 字符串的**原文**（含两端的引号）。 */
        private fun readRawString(): String {
            expect(QUOTE)
            val raw = ByteArrayOutputStream()
            raw.write(QUOTE.code)
            var escaped = false
            while (true) {
                val c = read()
                if (c < 0) error("Backup payload is truncated.")
                raw.write(c)
                if (escaped) {
                    escaped = false
                    continue
                }
                if (c == BACKSLASH.code) {
                    escaped = true
                    continue
                }
                if (c == QUOTE.code) break
            }
            return raw.toString(Charsets.UTF_8.name())
        }

        /** 读一个 JSON 字符串的**值**（转义解开）。 */
        private fun readStringValue(): String =
            runCatching { JSONTokener(readRawString()).nextValue() as? String }.getOrNull().orEmpty()

        /** 读一个对象/数组的**原文**（含两端的括号）。 */
        private fun readComposite(): String {
            val out = ByteArrayOutputStream()
            var depth = 0
            var inString = false
            var escaped = false
            while (true) {
                val c = read()
                if (c < 0) error("Backup payload is truncated.")
                out.write(c)
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (c == BACKSLASH.code) {
                        escaped = true
                    } else if (c == QUOTE.code) {
                        inString = false
                    }
                    continue
                }
                when (c) {
                    QUOTE.code -> inString = true
                    OPEN_BRACE.code, OPEN_BRACKET.code -> depth++
                    CLOSE_BRACE.code, CLOSE_BRACKET.code -> {
                        depth--
                        if (depth == 0) return out.toString(Charsets.UTF_8.name())
                    }
                }
            }
        }

        /** 读一个值**原文**（字符串带引号，数字/布尔照抄，对象数组用原文）。 */
        private fun readValueText(): String {
            skipWhitespace()
            return when (peek()) {
                QUOTE.code -> readRawString()
                OPEN_BRACE.code, OPEN_BRACKET.code -> readComposite()
                else -> readLiteral()
            }
        }

        /** 读一个标量（数字 / true / false / null）的原文。 */
        private fun readLiteral(): String {
            val out = StringBuilder()
            while (true) {
                val c = peek()
                if (c < 0 || c == COMMA.code || c == CLOSE_BRACE.code) break
                out.append(read().toChar())
            }
            return out.toString()
        }

        /** 跳过一个值（不关心内容的字段）。 */
        private fun skipValue() {
            readValueText()
        }

        private fun readObjectOrNull(): JSONObject? {
            val raw = readComposite()
            return runCatching { JSONObject(raw) }.getOrNull()
        }

        /**
         * 读 `images` 段：**一张一张**解码落盘。
         *
         * 路径来自备份文件（不可信）—— 写之前由 [BackupImageSink] 负责把关。
         * 一张图坏了只丢这一张，不影响整份备份。
         */
        private fun readImages(images: BackupImageSink) {
            expect(OPEN_BRACE)
            while (true) {
                skipWhitespace()
                val c = peek()
                if (c == CLOSE_BRACE.code) {
                    read()
                    return
                }
                if (c == COMMA.code) {
                    read()
                    continue
                }
                if (c < 0) error("Backup payload is truncated.")
                val path = readStringValue()
                expect(COLON)
                val encoded = readStringValue()
                val bytes = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()
                if (bytes != null) {
                    runCatching { images.open(path)?.use { out -> out.write(bytes) } }
                }
            }
        }

        /**
         * 读一幅画：图片流着写进 [images]，其余字段攒成一个**小**的 JSON 对象。
         *
         * 攒的对象里没有图片 —— 那样一幅画的内容就只跟笔画有关，内存跟图片总量无关。
         */
        private fun readPainting(images: BackupImageSink): JSONObject? {
            skipWhitespace()
            if (peek() != OPEN_BRACE.code) {
                // 不是对象 —— 跳到下一个逗号，别把整份备份带崩。
                readLiteral()
                return null
            }
            read()
            val meta = StringBuilder()
            while (true) {
                skipWhitespace()
                val c = peek()
                if (c == CLOSE_BRACE.code) {
                    read()
                    break
                }
                if (c == COMMA.code) {
                    read()
                    continue
                }
                if (c < 0) error("Backup payload is truncated.")
                val keyRaw = readRawString()
                val key = runCatching { JSONTokener(keyRaw).nextValue() as? String }.getOrNull().orEmpty()
                expect(COLON)
                if (key == IMAGES_KEY) {
                    readImages(images)
                    continue
                }
                meta.append(keyRaw).append(COLON_TEXT).append(readValueText()).append(COMMA_TEXT)
            }
            val text = meta.toString().removeSuffix(COMMA_TEXT)
            return runCatching { JSONObject("{$text}") }.getOrNull()
        }

        /** 逐个读 `paintings` 段的元素。 */
        private suspend fun readPaintings(
            images: BackupImageSink,
            onPainting: suspend (JSONObject) -> Unit,
        ) {
            expect(OPEN_BRACKET)
            while (true) {
                skipWhitespace()
                val c = peek()
                if (c == CLOSE_BRACKET.code) {
                    read()
                    return
                }
                if (c == COMMA.code) {
                    read()
                    continue
                }
                if (c < 0) error("Backup payload is truncated.")
                val item = readPainting(images)
                // 一幅画解不出内容 —— 跳过它，继续读下一幅。
                // （JSON 本身坏掉的话读不下去，会报错 —— 跟第 31 期之前一样。）
                if (item != null) onPainting(item)
            }
        }

        suspend fun readTopLevel(
            images: BackupImageSink,
            onSettings: suspend (JSONObject?) -> Unit,
            onNotebooks: suspend (JSONObject?) -> Unit,
            onPainting: suspend (JSONObject) -> Unit,
        ) {
            skipWhitespace()
            expect(OPEN_BRACE)
            while (true) {
                skipWhitespace()
                val c = peek()
                if (c == CLOSE_BRACE.code) {
                    read()
                    return
                }
                if (c == COMMA.code) {
                    read()
                    continue
                }
                if (c < 0) error("Backup payload is truncated.")
                val key = readStringValue()
                expect(COLON)
                when (key) {
                    "paintings" -> readPaintings(images, onPainting)
                    "settings" -> onSettings(readObjectOrNull())
                    "notebooks" -> onNotebooks(readObjectOrNull())
                    else -> skipValue()
                }
            }
        }
    }

    /** 备份里图片段的名字。 */
    private const val IMAGES_KEY = "images"
    private const val COLON_TEXT = ":"
    private const val COMMA_TEXT = ","
    private val QUOTE = '"'
    private val BACKSLASH = '\\'
    private val COMMA = ','
    private val COLON = ':'
    private val OPEN_BRACE = '{'
    private val CLOSE_BRACE = '}'
    private val OPEN_BRACKET = '['
    private val CLOSE_BRACKET = ']'
}

/**
 * 备份里的图片往哪写。
 *
 * 备份文件是用户自己挑的，里面的路径完全可能写着 `../../..` ——
 * 所以实现方必须先过一遍 [BackupImageStore.safeImageFile] 再写。
 */
internal fun interface BackupImageSink {
    /** 打开要写的文件；返回 null = 这张图不写（比如路径不安全）。 */
    fun open(path: String): OutputStream?
}
