package com.tourisain.onenotes.ui.reference

import android.content.Context
import com.tourisain.onenotes.data.logging.AppCrashLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody

/** 下载失败的原因分类。 */
enum class ReferenceDownloadFailure {
    /** 网络不可达：连不上、超时、TLS 失败。 */
    NetworkUnavailable,

    /** 服务端返回了错误状态码。 */
    ServerError,

    /** 服务端说这个文件不存在。 */
    NotFound,

    /** 拿到的不是 PDF（文件头不对）或内容为空。 */
    InvalidFile,

    /** 文件大得离谱。 */
    TooLarge,

    /** 写文件失败。 */
    WriteFailed,
}

/**
 * 下载结果的判定规则。
 *
 * 纯函数，不碰网络也不碰磁盘 —— 「给定 HTTP 响应字节，判定成功还是失败、为什么失败」
 * 这一步必须能单测，否则「下载失败」只有一个笼统的提示。
 */
object ReferenceDownloadPolicy {
    /** PDF 文件头。 */
    const val PDF_MAGIC = "%PDF-"

    /** 小于这个字节数不可能是一份真题 PDF。 */
    const val MIN_PDF_BYTES = 1024L

    /** 多语种资料（文本 / HTML）的小于这个字节数也不像正文。 */
    const val MIN_DOC_BYTES = 256L

    /** 单份文件体积上限：64 MB。 */
    const val MAX_PDF_BYTES = 64L * 1024 * 1024

    /**
     * 判定一次下载。
     *
     * 只看**文件头 + 字节数**就够判 —— 内容是流式写盘的，整个文件不在内存里。
     *
     * @param statusCode HTTP 状态码；0 表示根本没拿到响应。
     * @param head 文件头几个字节（判断是不是 PDF 用）。
     * @param length 实际收到的字节数。
     * @param declaredLength 服务端声明的长度；小于 0 表示未知。
     * @param expectPdf 是不是 PDF。真题是 PDF，多语种资料是文本 / HTML ——
     *   后者不能拿 `%PDF-` 文件头去卡。
     * @return null 表示成功，否则是失败原因。
     */
    fun classify(
        statusCode: Int,
        head: ByteArray,
        length: Long,
        declaredLength: Long,
        expectPdf: Boolean = true,
    ): ReferenceDownloadFailure? = when {
        statusCode <= 0 -> ReferenceDownloadFailure.NetworkUnavailable
        statusCode == 404 -> ReferenceDownloadFailure.NotFound
        statusCode !in 200..299 -> ReferenceDownloadFailure.ServerError
        length <= 0L -> ReferenceDownloadFailure.InvalidFile
        declaredLength > MAX_PDF_BYTES -> ReferenceDownloadFailure.TooLarge
        length > MAX_PDF_BYTES -> ReferenceDownloadFailure.TooLarge
        length < if (expectPdf) MIN_PDF_BYTES else MIN_DOC_BYTES ->
            ReferenceDownloadFailure.InvalidFile

        expectPdf && !hasPdfMagic(head) -> ReferenceDownloadFailure.InvalidFile
        else -> null
    }

    /** 内容是不是 PDF（看文件头 `%PDF-`）。 */
    fun hasPdfMagic(bytes: ByteArray): Boolean {
        val magic = PDF_MAGIC.toByteArray(Charsets.US_ASCII)
        if (bytes.size < magic.size) return false
        for (index in magic.indices) {
            if (bytes[index] != magic[index]) return false
        }
        return true
    }

    /** 缓存文件能不能直接用：大小在合理区间 + 文件头对得上。 */
    fun isUsableCache(head: ByteArray, size: Long, expectPdf: Boolean = true): Boolean =
        size in (if (expectPdf) MIN_PDF_BYTES else MIN_DOC_BYTES)..MAX_PDF_BYTES &&
            (!expectPdf || hasPdfMagic(head))

    /**
     * 多个节点都失败时的最终原因。
     *
     * - 全都说「没有这个文件」→ 确实不存在（每个节点都这么认为）。
     * - 有人说「连不上」→ 报网络不可达：用户该换网，而不是以为文件没了。
     * - 其余（服务端出错 / 内容不对 / 太大）→ 取第一个这样的原因。
     *
     * 纯函数：多节点回退的判定规则必须能单测。
     */
    fun resolveFallbackFailure(reasons: List<ReferenceDownloadFailure>): ReferenceDownloadFailure {
        if (reasons.isEmpty()) return ReferenceDownloadFailure.NetworkUnavailable
        val others = reasons.filter { it != ReferenceDownloadFailure.NotFound }
        if (others.isEmpty()) return ReferenceDownloadFailure.NotFound
        return others.firstOrNull { it == ReferenceDownloadFailure.NetworkUnavailable } ?: others.first()
    }
}

/** 下载结果。 */
sealed class ReferenceDownloadResult {
    /** 下载成功。真题是「真题 + 答案」，多语种资料只有「正文」。 */
    data class Success(val primaryFile: File, val secondaryFile: File?) : ReferenceDownloadResult()

    /** 下载失败，知道原因。 */
    data class Failure(val reason: ReferenceDownloadFailure) : ReferenceDownloadResult()
}

/**
 * 资料下载器。
 *
 * - 落到应用私有目录（`filesDir/reference-cache`），不写公共目录。
 * - 同时最多 [MAX_CONCURRENT_DOWNLOADS] 个下载。
 * - 已经下过、且大小对得上的文件直接复用，不重下。
 * - 下载地址**并发试所有节点**，谁先拿到用谁（见 [ReferenceCatalog.candidateUrls]）。
 * - 失败分「没网」和「服务端出错」，让上层能给对的提示。
 */
@Singleton
class ReferenceDownloader @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** 直连源站：平时最快，但被墙时连不上 —— 早点放弃好换节点。 */
    private val directClient = OkHttpClient.Builder()
        .connectTimeout(DIRECT_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** 节点（CDN / 代理）：都在境外，握手慢一点正常，所以连接超时比直连宽。 */
    private val mirrorClient = OkHttpClient.Builder()
        .connectTimeout(MIRROR_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** 同时最多两个下载。用 JDK 的 Semaphore：协程那版还带实验性标记。 */
    private val gate = java.util.concurrent.Semaphore(MAX_CONCURRENT_DOWNLOADS, true)

    private val cacheDir: File
        get() = File(context.filesDir, CACHE_DIR_NAME).apply { mkdirs() }

    /**
     * 下载一条资料（真题或多语种学习资料）。
     *
     * @param onProgress 进度回调，参数是「当前这个文件已完成的比例」；null 表示不知道总量。
     */
    suspend fun download(
        entry: ReferenceEntry,
        onProgress: (Float?) -> Unit = {},
    ): ReferenceDownloadResult = withContext(Dispatchers.IO) {
        // 同时最多两个下载：多出来的排队等。
        gate.acquire()
        try {
            when (entry) {
                is ReferenceExamItem -> downloadExam(entry, onProgress)
                is ReferenceDocItem -> downloadDoc(entry, onProgress)
            }
        } finally {
            gate.release()
        }
    }

    private suspend fun downloadExam(
        item: ReferenceExamItem,
        onProgress: (Float?) -> Unit,
    ): ReferenceDownloadResult {
        val examFile = File(cacheDir, item.examFileName)
        val exam = fetch(ReferenceCatalog.examUrl(item), examFile, onProgress, expectPdf = true)
        when (exam) {
            is Fetch.Failed -> return ReferenceDownloadResult.Failure(exam.reason)
            is Fetch.Missing -> return ReferenceDownloadResult.Failure(ReferenceDownloadFailure.NotFound)
            is Fetch.Got -> Unit
        }

        // 答案可有可无：这份考次没有答案文件时，真题照样能导入。
        val answerFile = item.answerFileName?.let { name ->
            val target = File(cacheDir, name)
            val url = ReferenceCatalog.rawUrl(item.level, item.session, ReferenceFolder.Answer, name)
            when (val answer = fetch(url, target, onProgress, expectPdf = true)) {
                is Fetch.Failed -> return ReferenceDownloadResult.Failure(answer.reason)
                is Fetch.Missing -> null
                is Fetch.Got -> answer.file
            }
        }
        return ReferenceDownloadResult.Success(examFile, answerFile)
    }

    private suspend fun downloadDoc(
        item: ReferenceDocItem,
        onProgress: (Float?) -> Unit,
    ): ReferenceDownloadResult {
        val target = File(cacheDir, cacheNameOf(item))
        return when (val got = fetch(ReferenceCatalog.docUrl(item), target, onProgress, expectPdf = false)) {
            is Fetch.Failed -> ReferenceDownloadResult.Failure(got.reason)
            is Fetch.Missing -> ReferenceDownloadResult.Failure(ReferenceDownloadFailure.NotFound)
            is Fetch.Got -> ReferenceDownloadResult.Success(got.file, null)
        }
    }

    /**
     * 缓存文件名：`{id}-{原文件名}`。
     *
     * 带 id 是因为不同仓库可能有同名文件（`index.html` 到处都是）；
     * 原文件名里的非字母数字换成下划线，Android 的文件名不认那些字符。
     */
    private fun cacheNameOf(item: ReferenceDocItem): String {
        val raw = item.path.substringAfterLast('/')
        val safe = raw.map { if (it.isLetterOrDigit() || it == '.' || it == '-' || it == '_') it else '_' }
            .joinToString("")
            .ifEmpty { "doc" }
        return "${item.id}-$safe"
    }

    /** 一次取文件的内部结果。 */
    private sealed class Fetch {
        /**
         * 拿到了文件。
         *
         * @param file 缓存命中时是正式路径；节点下完时还在临时路径上（由外层转正）。
         * @param source 内容来自哪儿（缓存 / 节点地址）—— 出问题时用来定位是哪个节点下的。
         */
        class Got(val file: File, val size: Long, val source: String) : Fetch()

        /** 服务端说没有这个文件。 */
        object Missing : Fetch()

        /** 失败。 */
        class Failed(val reason: ReferenceDownloadFailure) : Fetch()
    }

    /**
     * 取一个文件：**所有节点并发试，谁先拿到用谁**。
     *
     * 一个节点慢或不通都不影响其它节点（实测有节点要 21 秒才连上，
     * 另一个 0.25 秒就好 —— 排队等就白等了）。全部失败时按
     * [ReferenceDownloadPolicy.resolveFallbackFailure] 归并原因。
     */
    private suspend fun fetch(
        url: String,
        target: File,
        onProgress: (Float?) -> Unit,
        expectPdf: Boolean,
    ): Fetch {
        cachedSize(target, expectPdf)?.let { size ->
            onProgress(1f)
            return Fetch.Got(target, size, "cache")
        }
        val candidates = ReferenceCatalog.candidateUrls(url)
        val calls = Collections.synchronizedList(mutableListOf<Call>())
        val failures = Collections.synchronizedList(mutableListOf<ReferenceDownloadFailure>())
        val leader = AtomicInteger(LEADER_NONE)
        val pending = AtomicInteger(candidates.size)
        val winner = CompletableDeferred<Fetch>()
        return try {
            coroutineScope {
                candidates.forEachIndexed { index, candidate ->
                    launch(Dispatchers.IO) {
                        val result = attempt(
                            url = candidate,
                            target = target,
                            onProgress = onProgress,
                            expectPdf = expectPdf,
                            mirror = index > 0,
                            slot = index,
                            leader = leader,
                            calls = calls,
                        )
                        when (result) {
                            is Fetch.Got -> {
                                if (winner.complete(result)) {
                                    // 赢了就把其它节点掐断：别白下第二份。
                                    calls.forEach { runCatching { it.cancel() } }
                                }
                            }
                            is Fetch.Missing -> {
                                failures += ReferenceDownloadFailure.NotFound
                                if (pending.decrementAndGet() == 0) winner.complete(failureOf(failures))
                            }
                            is Fetch.Failed -> {
                                failures += result.reason
                                if (pending.decrementAndGet() == 0) winner.complete(failureOf(failures))
                            }
                        }
                    }
                }
                val won = winner.await()
                if (won !is Fetch.Got) {
                    // 失败原因记一笔：用户报「下载不了」时能看出是网不通还是文件没了。
                    AppCrashLogger.recordAction(
                        context,
                        "reference.download.fail:${target.name}:${won.reasonName()}",
                    )
                    return@coroutineScope won
                }
                // 转正：只有赢的那份能进正式路径。
                if (!promote(won.file, target)) {
                    Fetch.Failed(ReferenceDownloadFailure.WriteFailed)
                } else {
                    AppCrashLogger.recordAction(
                        context,
                        "reference.download.ok:${target.name}:${hostOf(won.source)}",
                    )
                    Fetch.Got(target, won.size, won.source)
                }
            }
        } finally {
            calls.forEach { runCatching { it.cancel() } }
            // 输家的临时文件清掉（槽位号区分，互不覆盖）。
            candidates.indices.forEach { slot ->
                File(target.parentFile, target.name + ".part" + slot).delete()
            }
        }
    }

    /** 全部节点都失败时的结论。 */
    private fun failureOf(failures: List<ReferenceDownloadFailure>): Fetch {
        val reason = ReferenceDownloadPolicy.resolveFallbackFailure(failures)
        return if (reason == ReferenceDownloadFailure.NotFound) {
            Fetch.Missing
        } else {
            Fetch.Failed(reason)
        }
    }

    /** 失败原因的名字（写进日志用）。 */
    private fun Fetch.reasonName(): String = when (this) {
        is Fetch.Missing -> "NotFound"
        is Fetch.Failed -> reason.name
        is Fetch.Got -> "Got"
    }

    /** 地址里的主机名（写进日志用：哪个节点下的）。 */
    private fun hostOf(url: String): String =
        url.substringAfter("://").substringBefore('/').ifEmpty { "source" }

    /**
     * 打一个节点：连不上 / 状态码不对 / 内容不对，都算这次失败。
     *
     * 成功时写进**自己的**临时文件（按槽位号区分），由外层把赢的那份转正 ——
     * 并发时多个节点同时下，不能都往同一个正式路径写。
     */
    private fun attempt(
        url: String,
        target: File,
        onProgress: (Float?) -> Unit,
        expectPdf: Boolean,
        mirror: Boolean,
        slot: Int,
        leader: AtomicInteger,
        calls: MutableList<Call>,
    ): Fetch {
        val request = Request.Builder().url(url).build()
        val client = if (mirror) mirrorClient else directClient
        val call = client.newCall(request)
        calls += call
        val result = try {
            call.execute().use { response ->
                val body = response.body
                if (body == null) {
                    Fetch.Failed(ReferenceDownloadFailure.InvalidFile)
                } else {
                    val declared = body.contentLength()
                    if (declared > ReferenceDownloadPolicy.MAX_PDF_BYTES) {
                        Fetch.Failed(ReferenceDownloadFailure.TooLarge)
                    } else {
                        // 流式写盘：整包不进内存（好几个节点同时下呢）。
                        val temp = File(target.parentFile, target.name + ".part" + slot)
                        val length = streamToFile(body, temp, onProgress, slot, leader)
                        if (length > ReferenceDownloadPolicy.MAX_PDF_BYTES) {
                            temp.delete()
                            Fetch.Failed(ReferenceDownloadFailure.TooLarge)
                        } else {
                            val failure = ReferenceDownloadPolicy.classify(
                                response.code,
                                headBytes(temp),
                                length,
                                declared,
                                expectPdf,
                            )
                            when {
                                failure == null -> Fetch.Got(temp, length, url)
                                failure == ReferenceDownloadFailure.NotFound -> {
                                    temp.delete()
                                    Fetch.Missing
                                }
                                else -> {
                                    temp.delete()
                                    Fetch.Failed(failure)
                                }
                            }
                        }
                    }
                }
            }
        } catch (error: IOException) {
            // 连不上、超时、TLS 失败 —— 都算网络不可达。
            Fetch.Failed(ReferenceDownloadFailure.NetworkUnavailable)
        }
        if (result !is Fetch.Got) {
            // 领跑的节点挂了，让别的节点接手报进度。
            leader.compareAndSet(slot, LEADER_NONE)
        }
        return result
    }

    /**
     * 流式写盘：边下边写，整包不进内存。
     *
     * @return 写进去的字节数；超过体积上限就停（外层按「太大」处理）。
     */
    private fun streamToFile(
        body: ResponseBody,
        file: File,
        onProgress: (Float?) -> Unit,
        slot: Int,
        leader: AtomicInteger,
    ): Long {
        var written = 0L
        body.byteStream().use { input ->
            FileOutputStream(file).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    written += read
                    if (written > ReferenceDownloadPolicy.MAX_PDF_BYTES) return written
                    // 谁先开始传数据谁领跑：进度条只跟着领跑的那个节点走。
                    leader.compareAndSet(LEADER_NONE, slot)
                    if (leader.get() == slot) {
                        onProgress(
                            if (body.contentLength() > 0) {
                                val ratio = written.toFloat() / body.contentLength().toFloat()
                                ratio.coerceIn(0f, 1f)
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
        return written
    }

    /** 把赢的那份临时文件转正：删旧文件 → 改名 → 记字节数。 */
    private fun promote(temp: File, target: File): Boolean {
        if (target.exists() && !target.delete()) {
            temp.delete()
            return false
        }
        if (!temp.renameTo(target)) {
            temp.delete()
            return false
        }
        writeSizeMarker(target)
        return true
    }

    /** 记下这次下载的字节数：下次靠它判断缓存是不是完整的。 */
    private fun writeSizeMarker(target: File) {
        runCatching {
            File(target.parentFile, target.name + ".size").writeText(target.length().toString())
        }
    }

    /**
     * 缓存里已经下好的这条资料（文件齐全、大小对得上）。
     *
     * 页面每次进来都靠它把状态恢复成「已下载」—— 不然用户下过的东西
     * 再进来又变成「未下载」，连「导入为笔记」都点不动。
     *
     * 答案文件可有可无：这份考次没有答案（或答案没下好）照样算真题下好了。
     */
    fun cachedFiles(entry: ReferenceEntry): ReferenceDownloadedFiles? = when (entry) {
        is ReferenceExamItem -> {
            val exam = File(cacheDir, entry.examFileName)
            if (cachedSize(exam, expectPdf = true) == null) {
                null
            } else {
                val answer = entry.answerFileName
                    ?.let { File(cacheDir, it) }
                    ?.takeIf { cachedSize(it, expectPdf = true) != null }
                ReferenceDownloadedFiles(exam, answer)
            }
        }
        is ReferenceDocItem -> {
            val doc = File(cacheDir, cacheNameOf(entry))
            if (cachedSize(doc, expectPdf = false) == null) {
                null
            } else {
                ReferenceDownloadedFiles(doc, null)
            }
        }
    }

    /**
     * 缓存能不能复用。
     *
     * 「大小对得上」= 文件长度等于上次记下的字节数 —— 半截文件没有标记文件，会被重下。
     */
    private fun cachedSize(target: File, expectPdf: Boolean): Long? {
        if (!target.isFile) return null
        val marker = File(target.parentFile, target.name + ".size")
        if (!marker.isFile) return null
        val recorded = runCatching { marker.readText().trim().toLong() }.getOrNull() ?: return null
        val actual = target.length()
        if (recorded != actual) return null
        if (!ReferenceDownloadPolicy.isUsableCache(headBytes(target), actual, expectPdf)) return null
        return actual
    }

    /** 读文件头几个字节。 */
    private fun headBytes(target: File): ByteArray {
        val head = ByteArray(ReferenceDownloadPolicy.PDF_MAGIC.length)
        var filled = 0
        runCatching {
            target.inputStream().use { input ->
                while (filled < head.size) {
                    val count = input.read(head, filled, head.size - filled)
                    if (count < 0) break
                    filled += count
                }
            }
        }
        return if (filled == head.size) head else ByteArray(0)
    }

    companion object {
        /** 同时最多两个下载。 */
        const val MAX_CONCURRENT_DOWNLOADS = 2

        /** 应用私有缓存目录名（相对 `filesDir`）。 */
        const val CACHE_DIR_NAME = "reference-cache"

        /** 直连源站的连接超时（秒）：被墙时早点失败，好换节点。 */
        const val DIRECT_CONNECT_TIMEOUT_SECONDS = 8L

        /** 节点（CDN / 代理）的连接超时（秒）：都在境外，握手慢，宽一点。 */
        const val MIRROR_CONNECT_TIMEOUT_SECONDS = 15L

        /** 进度条「领跑节点」的空值。 */
        const val LEADER_NONE = -1

        /** 读超时（秒）：下载正文时的停顿上限。 */
        const val READ_TIMEOUT_SECONDS = 120L
    }
}

/**
 * 一条资料下好的文件。
 *
 * @param primary 正文文件（真题 PDF 或资料正文）。
 * @param secondary 第二个文件（答案解析）；没有就 null。
 */
data class ReferenceDownloadedFiles(
    val primary: File,
    val secondary: File?,
)
