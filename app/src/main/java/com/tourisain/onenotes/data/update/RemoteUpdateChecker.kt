package com.tourisain.onenotes.data.update

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class RemoteVersionInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    /** 官网清单里给的 APK 校验值；为空表示服务端没提供。 */
    val sha256: String = "",
    /** 官网清单里给的安装包文件名；保存时用它，保证与官网一致。 */
    val fileName: String = "",
    /** 官网清单里给的安装包字节数；用于显示体积和进度。 */
    val fileSize: Long = 0L,
)

/** 更新检查的完整结果，区分「能拿到版本」和「为什么拿不到」。 */
internal sealed class RemoteUpdateResult {
    /** 成功拿到远端版本信息。 */
    data class Available(val info: RemoteVersionInfo) : RemoteUpdateResult()

    /** 拿不到版本，且知道原因。 */
    data class Unavailable(val reason: UpdateCheckPolicy.Outcome) : RemoteUpdateResult()
}

internal object RemoteUpdateChecker {
    /**
     * 官网发布清单。
     *
     * 官网的下载中心（`/release/`）由这个 JSON 驱动，机器可读，
     * 而且每次发版都会重新生成 —— 里面既有 Google Play 入口，也有 CDN 上的直装 APK。
     */
    const val RELEASE_MANIFEST_URL = "https://tourisain.cn/releases.json"

    private const val TIMEOUT_MS = 10_000L
    private const val MAX_RESPONSE_BYTES = 64_096L

    private val client = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build()

    /**
     * 检查远端版本。
     *
     * 失败原因要分清楚：服务端返回 404 / HTML 和「手机没网」是两回事，
     * 混成一句「请检查网络」会让人白折腾。
     */
    suspend fun check(): RemoteUpdateResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(RELEASE_MANIFEST_URL)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { resp ->
                val outcome = UpdateCheckPolicy.classify(
                    statusCode = resp.code,
                    contentType = resp.header("Content-Type").orEmpty(),
                )
                if (outcome != UpdateCheckPolicy.Outcome.Available) {
                    return@withContext RemoteUpdateResult.Unavailable(outcome)
                }
                val body = resp.body ?: return@withContext RemoteUpdateResult.Unavailable(
                    UpdateCheckPolicy.Outcome.ServerContractBroken,
                )
                val content = body.source().apply { request(MAX_RESPONSE_BYTES) }.readUtf8()
                val info = UpdateCheckPolicy.parseReleaseManifest(content)
                    ?: return@withContext RemoteUpdateResult.Unavailable(
                        UpdateCheckPolicy.Outcome.ServerContractBroken,
                    )
                RemoteUpdateResult.Available(info)
            }
        } catch (error: Exception) {
            // 连不上、超时、TLS 失败 —— 都算网络不可达。
            RemoteUpdateResult.Unavailable(UpdateCheckPolicy.Outcome.NetworkUnreachable)
        }
    }

    fun isFromGooglePlay(context: Context): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val installSource = context.packageManager.getInstallSourceInfo(context.packageName)
                installSource.installingPackageName == "com.android.vending"
            } else {
                @Suppress("DEPRECATION")
                val installer = context.packageManager.getInstallerPackageName(context.packageName)
                installer == "com.android.vending"
            }
        }.getOrDefault(false)
    }
}