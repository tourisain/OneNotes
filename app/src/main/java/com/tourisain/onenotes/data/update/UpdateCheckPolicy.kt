package com.tourisain.onenotes.data.update

import org.json.JSONArray
import org.json.JSONObject

/**
 * 更新检查结果的判定。
 *
 * 服务端返回 404（页面已下线）或返回 HTML 而不是 JSON 时，
 * 用户看到的应该是「服务端暂不可用」而不是「请检查网络连接」——
 * 把服务端问题说成网络问题会让人白折腾。
 */
internal object UpdateCheckPolicy {
    /** 判定依据。 */
    enum class Outcome {
        /** 正常拿到版本信息。 */
        Available,

        /** 网络不可达 / 超时 / 连接被拒。 */
        NetworkUnreachable,

        /** 服务端返回了非 JSON（契约变了或页面被替换）。 */
        ServerContractBroken,

        /** 服务端明确说这个地址没有（404）。 */
        NotFound,
    }

    /**
     * 按 HTTP 状态码和 Content-Type 判定结果。
     *
     * @param statusCode HTTP 状态码；0 表示根本没拿到响应（网络失败）。
     * @param contentType 响应的 Content-Type，空串表示服务端没给。
     */
    fun classify(statusCode: Int, contentType: String): Outcome = when {
        statusCode <= 0 -> Outcome.NetworkUnreachable
        statusCode == 404 -> Outcome.NotFound
        statusCode !in 200..299 -> Outcome.NetworkUnreachable
        !isJson(contentType) -> Outcome.ServerContractBroken
        else -> Outcome.Available
    }

    /** Content-Type 里带 json 就算 JSON（允许 `application/json; charset=utf-8`）。 */
    fun isJson(contentType: String): Boolean =
        contentType.substringBefore(';').trim().lowercase().endsWith("json")

    /**
     * 从官网发布清单里挑出 OneNotes 的直装版本。
     *
     * 清单（`/releases.json`）里同一个产品可能有两条：
     * `oneNotes` 指向 Google Play（版本字段是 "Google Play"，不是版本号），
     * `oneNotesApk` 指向 CDN 上的直装 APK（版本字段是真实版本号）。
     * **只有后者带版本号、能用来比较新旧**。
     *
     * 挑条目的规则不写死 id，而是「id 以 oneNotes 开头 **且** 版本号是数字」——
     * Play 条目的 version 是 "Google Play"，取不到数字版本号，天然被排除；
     * 官网以后改 id（`oneNotesApk` → `oneNotesDirect` 之类）也不会失效。
     *
     * @return 解析出的版本信息；清单里没有可用的直装条目时返回 null。
     */
    fun parseReleaseManifest(json: String): RemoteVersionInfo? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val products: JSONArray = root.optJSONArray("products") ?: return null
        for (i in 0 until products.length()) {
            val product = products.optJSONObject(i) ?: continue
            val id = product.optString("id")
            if (!id.startsWith(PRODUCT_ID_PREFIX, ignoreCase = true)) continue
            val version = product.optString("version").trim()
            val downloadUrl = product.optString("downloadUrl").trim()
            if (version.isBlank() || downloadUrl.isBlank()) continue
            val versionCode = versionCodeOf(version) ?: continue
            return RemoteVersionInfo(
                versionCode = versionCode,
                versionName = version,
                downloadUrl = downloadUrl,
                sha256 = product.optString("sha256").trim(),
                fileName = product.optString("fileName").trim(),
                fileSize = product.optLong("fileSize", 0L),
            )
        }
        return null
    }
    /**
     * 从版本名里取数字部分作为 versionCode（`1.0.337` → 337）。
     *
     * 取最后一段数字，这样 `1.0.337` 和 `1.0.335` 的大小关系与 BuildConfig.VERSION_CODE 一致。
     * 整段必须都是数字才认 —— `1.0.337-beta` 不是可安装的正式版本，不该被当成更新推给用户。
     */
    fun versionCodeOf(versionName: String): Int? {
        val last = versionName.substringAfterLast('.')
        if (last.isEmpty() || !last.all { it.isDigit() }) return null
        return last.toIntOrNull()
    }

    /** 清单里 OneNotes 相关条目的 id 前缀。 */
    const val PRODUCT_ID_PREFIX = "oneNotes"
}
