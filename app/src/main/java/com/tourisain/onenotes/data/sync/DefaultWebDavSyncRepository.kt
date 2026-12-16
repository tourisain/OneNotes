package com.tourisain.onenotes.data.sync

import com.tourisain.onenotes.data.repository.PaintRepository
import com.tourisain.onenotes.data.security.BackupPasswordPolicy
import com.tourisain.onenotes.data.settings.SettingsRepository
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody

@Singleton
class DefaultWebDavSyncRepository @Inject constructor(
    private val paintRepository: PaintRepository,
    private val settingsRepository: SettingsRepository,
    @ApplicationContext private val context: Context,
) : WebDavSyncRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .writeTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    override suspend fun syncNow(): WebDavSyncResult = withContext(Dispatchers.IO) {
        val preferences = settingsRepository.preferences.first()
        val endpoint = preferences.webDavUrl.trim()
        val syncPassword = preferences.webDavSyncPassword
        if (!endpoint.startsWith("https://", ignoreCase = true)) {
            throw WebDavSyncException(WebDavSyncFailure.InsecureEndpoint, "WebDAV URL must use HTTPS.")
        }
        if (!BackupPasswordPolicy.isStrong(syncPassword)) {
            throw WebDavSyncException(
                WebDavSyncFailure.WeakPassword,
                "Sync password does not meet the backup password policy.",
            )
        }

        val remote = WebDavEndpoint(
            paths = endpoint.toRemotePathsOrThrow(),
            username = preferences.webDavUsername,
            password = preferences.webDavPassword,
            client = client,
        )
        remote.ensureFolder()
        // 备份可能很大 —— 一律走临时文件，别把整份同步内容塞进内存。
        val workspace = File(context.cacheDir, "webdav")
        val downloaded = File(workspace, REMOTE_BACKUP_FILE)
        val imported = if (remote.downloadTo(downloaded)) {
            downloaded.inputStream().use { paintRepository.importBackupFrom(it, syncPassword) }
        } else {
            0
        }
        val uploaded = File(workspace, "onenotes-backup-upload.json")
        uploaded.outputStream().use { paintRepository.exportBackupTo(syncPassword, it) }
        remote.put(uploaded)
        settingsRepository.setWebDavLastSyncedAt(System.currentTimeMillis())
        WebDavSyncResult(importedPaintings = imported, uploaded = true)
    }

    /**
     * 连接测试：发一次 PROPFIND，**只读** —— 不写偏好、不改用户的任何设置。
     *
     * 密码只进 Authorization 头：异常、日志、返回值里都不出现它。
     * 用的是 WebDAV 密码（`webDavPassword`），不是同步加密密码 —— 后者跟连不连得上服务端无关。
     */
    override suspend fun probeConnection(
        url: String,
        username: String,
        password: String,
    ): WebDavProbeResult = withContext(Dispatchers.IO) {
        val endpoint = url.trim()
        if (!endpoint.startsWith("https://", ignoreCase = true)) {
            // 与同步同一条规矩：只走 HTTPS。地址不对时按「未知」处理（UI 上这个按钮本来就是灰的）。
            return@withContext WebDavProbeResult.Unknown
        }
        try {
            val request = Request.Builder()
                .url(endpoint)
                .method("PROPFIND", PROPFIND_BODY)
                .header("Depth", "0")
                .apply {
                    if (username.isNotBlank() || password.isNotBlank()) {
                        header("Authorization", Credentials.basic(username, password, Charsets.UTF_8))
                    }
                }
                .build()
            client.newCall(request).execute().use { response ->
                classifyWebDavProbe(response.code, null)
            }
        } catch (error: Exception) {
            // 异常只用来判「连不上」：它的 message 可能带地址（地址里可能带密码），所以不放行。
            classifyWebDavProbe(null, error)
        }
    }

    private data class WebDavEndpoint(
        val paths: RemotePaths,
        val username: String,
        val password: String,
        val client: OkHttpClient,
    ) {
        fun ensureFolder() {
            val request = requestBuilder(paths.folderUrl)
                .method("MKCOL", EMPTY_BODY)
                .build()
            client.newCall(request).execute().use { response ->
                val code = response.code
                if (code !in 200..299 && code != 405) {
                    throw WebDavSyncException(
                        webDavStatusFailure(code),
                        "WebDAV folder creation failed: $code ${response.safeMessage()}",
                    )
                }
            }
        }

        /**
         * 把远端备份下到本地文件。
         *
         * 远端还没有备份时返回 false —— 那是正常的首次同步，不是错误。
         */
        fun downloadTo(target: File): Boolean {
            val request = requestBuilder(paths.backupUrl).get().build()
            return client.newCall(request).execute().use { response ->
                when (response.code) {
                    200 -> {
                        val body = response.body
                        if (body == null) {
                            false
                        } else {
                            target.parentFile?.mkdirs()
                            body.byteStream().use { input ->
                                target.outputStream().use { output -> input.copyTo(output) }
                            }
                            true
                        }
                    }
                    204, 404 -> false
                    else -> throw WebDavSyncException(
                        webDavStatusFailure(response.code),
                        "WebDAV download failed: ${response.code} ${response.safeMessage()}",
                    )
                }
            }
        }

        /** 把本地备份文件传上去。 */
        fun put(file: File) {
            val request = requestBuilder(paths.backupUrl)
                .put(file.asRequestBody(JSON_MEDIA_TYPE))
                .build()
            client.newCall(request).execute().use { response ->
                if (response.code !in 200..299) {
                    throw WebDavSyncException(
                        webDavStatusFailure(response.code),
                        "WebDAV upload failed: ${response.code} ${response.safeMessage()}",
                    )
                }
            }
        }

        private fun requestBuilder(url: String): Request.Builder =
            Request.Builder()
                .url(url)
                .header("Accept", "application/json, text/plain, */*")
                .apply {
                    if (username.isNotBlank() || password.isNotBlank()) {
                        header("Authorization", Credentials.basic(username, password, Charsets.UTF_8))
                    }
                }

        private fun okhttp3.Response.safeMessage(): String =
            message.takeIf { it.isNotBlank() }.orEmpty()
    }

    private data class RemotePaths(
        val folderUrl: String,
        val backupUrl: String,
    )

    /**
     * 地址解析失败时抛一个安全的异常。
     *
     * OkHttp 自己的报错会把整个地址带出来，而地址里可能带密码，所以换成不含地址的固定文案。
     */
    private fun String.toRemotePathsOrThrow(): RemotePaths =
        try {
            toRemotePaths()
        } catch (error: IllegalArgumentException) {
            throw WebDavSyncException(WebDavSyncFailure.Unknown, "WebDAV URL is not valid.")
        }

    private fun String.toRemotePaths(): RemotePaths {
        val original = toHttpUrl()
        val builder = original.newBuilder()
            .query(null)
            .fragment(null)
        val lastSegment = original.pathSegments.lastOrNull().orEmpty()
        if (!endsWith("/") && lastSegment.contains(".")) {
            builder.removePathSegment(original.pathSegments.lastIndex)
        }

        val folderUrl = builder
            .addPathSegment(REMOTE_FOLDER)
            .addPathSegment("")
            .build()
            .toString()
        val backupUrl = folderUrl.toHttpUrl()
            .newBuilder()
            .addPathSegment(REMOTE_BACKUP_FILE)
            .build()
            .toString()
        return RemotePaths(
            folderUrl = folderUrl,
            backupUrl = backupUrl,
        )
    }

    private companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val EMPTY_BODY = ByteArray(0).toRequestBody(null)
        private val PROPFIND_BODY = (
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
                "<d:propfind xmlns:d=\"DAV:\"><d:prop><d:displayname/></d:prop></d:propfind>"
            ).toRequestBody("application/xml; charset=utf-8".toMediaType())
        private const val REMOTE_FOLDER = "OneNotes"
        private const val REMOTE_BACKUP_FILE = "onenotes-backup.json"
    }
}

private const val TIMEOUT_MS = 20_000L
