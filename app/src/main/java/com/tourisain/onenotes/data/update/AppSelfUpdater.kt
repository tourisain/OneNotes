package com.tourisain.onenotes.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * 应用内直装更新：下载官网的 APK → 校验 → 拉起系统安装器。
 *
 * Android 8.0 起普通应用不能静默安装，必须由用户在系统安装器里确认，
 * 所以这里的终点是「拉起安装界面」，不是「装好」。
 */
internal class AppSelfUpdater(
    private val context: Context,
    private val client: OkHttpClient = defaultClient(),
) {
    companion object {
        /** 下载目录在 FileProvider 的授权范围内（见 res/xml/share_paths.xml）。 */
        const val UPDATE_DIR = "updates"
        private const val DOWNLOAD_TIMEOUT_MS = 60_000L

        /** 206：服务器认了 Range，只给了剩下的一段。 */
        private const val HTTP_PARTIAL_CONTENT = 206

        /** 416：服务器说请求的范围越界（本地残片比整个文件还大）。 */
        private const val HTTP_PARTIAL_CONTENT_RANGE_NOT_SATISFIABLE = 416

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15_000L, TimeUnit.MILLISECONDS)
            .readTimeout(DOWNLOAD_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .build()

        /**
         * 安装包名必须是 `application/vnd.android.package-archive`，
         * 否则系统安装器不认。
         */
        const val APK_MIME = "application/vnd.android.package-archive"

        /** 算文件 SHA-256（十六进制小写）。 */
        fun sha256Of(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }

    /** 下载结果。 */
    sealed class Result {
        /** 下载并校验成功，安装包在 [file]。 */
        data class Ready(val file: File) : Result()

        /** 校验值对不上 —— 包可能下坏了或被篡改，不给装。 */
        data class ChecksumMismatch(val expected: String, val actual: String) : Result()

        /** 下载失败（网络 / 磁盘）。 */
        data class Failed(val cause: Throwable) : Result()

        /** 用户中途取消了 —— 不是失败，不该报错也不该弹安装器。 */
        data object Cancelled : Result()
    }

    /** 正在进行的下载。非空时可以把它掐断。 */
    @Volatile
    private var activeCall: Call? = null

    /** 中断正在进行的下载（用户点了「取消」）。 */
    fun cancel() {
        activeCall?.cancel()
    }

    /**
     * 下载安装包并校验 SHA-256。
     *
     * **断点续传**：下载写进 `.part` 临时文件；断了下次带 `Range` 从断处接着下。
     * 正式路径（`fileName`）上的文件**永远只可能是下完的整包** —— 半截包只留在 `.part` 里，
     * 所以不会再出现「拿个残包去装，系统报安装错误」。
     *
     * @param url 官网清单给的直链。
     * @param expectedSha256 清单给的校验值；空串表示服务端没提供，跳过校验。
     * @param fileName 保存的文件名（来自清单，保证与官网一致）。
     * @param expectedSize 清单给的整包字节数；0 表示不知道，只按服务端的长度校验。
     * @param onProgress 已下载字节数回调，用于进度条。
     */
    suspend fun download(
        url: String,
        expectedSha256: String,
        fileName: String,
        expectedSize: Long = 0L,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): Result = withContext(Dispatchers.IO) {
        val target = File(File(context.cacheDir, UPDATE_DIR), fileName)
        val part = File(target.parentFile, target.name + ".part")
        target.parentFile?.mkdirs()
        // 已经下过并且校验通过就直接用 —— 用户去系统设置开完权限回来，
        // 不该再等一遍 14 MB。
        if (target.isFile && target.length() > 0 && isComplete(target, expectedSize, expectedSha256)) {
            onProgress(target.length(), target.length())
            return@withContext Result.Ready(target)
        }
        target.delete()
        // 断点续传：上次断在 .part 里，这次从断处接着下。
        var resumeFrom = if (part.isFile) part.length() else 0L
        var retriedFromScratch = false
        while (true) {
            val call = client.newCall(
                Request.Builder().url(url).apply {
                    if (resumeFrom > 0) header("Range", "bytes=$resumeFrom-")
                }.build(),
            )
            activeCall = call
            var restart = false
            try {
                call.execute().use { response ->
                    val code = response.code
                    if (code == HTTP_PARTIAL_CONTENT_RANGE_NOT_SATISFIABLE && !retriedFromScratch) {
                        // 服务器说这段范围越界（本地残片比整个文件还大）—— 扔掉重来。
                        part.delete()
                        resumeFrom = 0L
                        retriedFromScratch = true
                        restart = true
                    } else if (!response.isSuccessful) {
                        return@withContext Result.Failed(IllegalStateException("HTTP $code"))
                    } else {
                        val body = response.body
                        if (body == null) {
                            return@withContext Result.Failed(IllegalStateException("empty body"))
                        }
                        // 服务器认了 Range 且范围对得上才追加；不认（回 200）就从头写。
                        val append = code == HTTP_PARTIAL_CONTENT &&
                            resumeFrom > 0 &&
                            contentRangeStartsAt(response, resumeFrom)
                        if (!append) resumeFrom = 0L
                        val remaining = body.contentLength()
                        val total = if (remaining >= 0) resumeFrom + remaining else -1L
                        var downloaded = resumeFrom
                        body.byteStream().use { input ->
                            FileOutputStream(part, append).use { output ->
                                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    onProgress(downloaded, total)
                                }
                            }
                        }
                        // 没下完就别装：长度对不上说明中途断了（残片留在 .part 里，下次接着下）。
                        val expectedLength = if (expectedSize > 0) expectedSize else total
                        if (expectedLength >= 0 && part.length() != expectedLength) {
                            return@withContext Result.Failed(
                                IllegalStateException("incomplete: ${part.length()}/$expectedLength"),
                            )
                        }
                    }
                }
                if (restart) continue
                break
            } catch (error: Exception) {
                // 被 cancel() 掐断时 okhttp 抛的是 IOException —— 那不是下载失败，是用户不要了。
                if (call.isCanceled()) return@withContext Result.Cancelled
                return@withContext Result.Failed(error)
            } finally {
                activeCall = null
            }
        }
        val expected = expectedSha256.trim().lowercase()
        if (expected.isNotEmpty()) {
            val actual = sha256Of(part)
            if (actual != expected) {
                part.delete()
                return@withContext Result.ChecksumMismatch(expected, actual)
            }
        }
        // 下完了才转正：正式路径上的文件永远是完整的。
        if (target.exists() && !target.delete()) {
            part.delete()
            return@withContext Result.Failed(IllegalStateException("cannot replace $fileName"))
        }
        if (!part.renameTo(target)) {
            part.delete()
            return@withContext Result.Failed(IllegalStateException("cannot finalize $fileName"))
        }
        Result.Ready(target)
    }

    /**
     * 这个文件是不是一份完整的安装包。
     *
     * 已知整包字节数时长度必须对上（服务端没给校验值时，这是唯一的兜底）；
     * 给了校验值就按校验值算。
     */
    private fun isComplete(file: File, expectedSize: Long, expectedSha256: String): Boolean {
        if (!file.isFile || file.length() <= 0) return false
        if (expectedSize > 0 && file.length() != expectedSize) return false
        val expected = expectedSha256.trim().lowercase()
        if (expected.isNotEmpty() && sha256Of(file) != expected) return false
        return true
    }

    /**
     * 206 响应的 `Content-Range` 是不是从 [offset] 开始 —— 不是就不能追加，会写坏文件。
     */
    private fun contentRangeStartsAt(response: Response, offset: Long): Boolean {
        val range = response.header("Content-Range") ?: return false
        return range.startsWith("bytes $offset-")
    }

    /**
     * 拉起系统安装器的 Intent。
     *
     * 先用 [canRequestInstall] 判断用户是否已授权「安装未知应用」——
     * 没授权时系统安装器会直接报错，得先带去设置页。
     */
    fun installIntent(file: File): Intent {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /** 用户是否已授权本应用「安装未知来源应用」。 */
    fun canRequestInstall(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    /** 跳到系统的「安装未知应用」授权页。 */
    fun unknownSourcesSettingsIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        )
}
