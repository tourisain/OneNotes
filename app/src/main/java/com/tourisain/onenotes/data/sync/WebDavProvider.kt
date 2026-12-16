package com.tourisain.onenotes.data.sync

import java.net.URLEncoder

/**
 * WebDAV 服务商预设。
 *
 * 预设**只用来预填地址**：它不碰密码，也不覆盖用户自己手填的地址（手填优先）。
 */
enum class WebDavProvider {
    Nutstore,
    Nextcloud,
    Custom,
}

/** 坚果云的 WebDAV 根地址（固定，不用用户拼）。 */
const val NUTSTORE_WEBDAV_URL = "https://dav.jianguoyun.com/dav/"

/**
 * 按服务商给出建议的地址。
 *
 * - 坚果云：固定地址
 * - Nextcloud：用户只填域名和用户名，这里拼成 `https://<域名>/remote.php/dav/files/<用户名>/`
 * - 自定义：不预填
 */
fun suggestedUrl(
    provider: WebDavProvider,
    nextcloudHost: String,
    nextcloudUser: String,
): String = when (provider) {
    WebDavProvider.Nutstore -> NUTSTORE_WEBDAV_URL
    WebDavProvider.Nextcloud -> nextcloudUrl(nextcloudHost, nextcloudUser)
    WebDavProvider.Custom -> ""
}

/**
 * 拼 Nextcloud 的地址。
 *
 * 域名或用户名为空时只拼到能确定的那一步（宁可不完整，也不要拼出一个错的地址）。
 */
fun nextcloudUrl(host: String, user: String): String {
    val trimmedHost = host.trim().trim('/')
    if (trimmedHost.isEmpty()) return ""
    val base = if (trimmedHost.startsWith("http://", ignoreCase = true) ||
        trimmedHost.startsWith("https://", ignoreCase = true)
    ) {
        trimmedHost
    } else {
        "https://$trimmedHost"
    }
    val trimmedUser = user.trim()
    val path = if (trimmedUser.isEmpty()) {
        "/remote.php/dav/files/"
    } else {
        "/remote.php/dav/files/${encodePathSegment(trimmedUser)}/"
    }
    return base + path
}

/** 从已保存的地址反推服务商（重新打开弹窗时别把坚果云显示成「自定义」）。 */
fun providerForUrl(url: String): WebDavProvider {
    val trimmed = url.trim()
    return when {
        trimmed.startsWith("https://dav.jianguoyun.com", ignoreCase = true) -> WebDavProvider.Nutstore
        trimmed.contains("/remote.php/dav/files/", ignoreCase = true) -> WebDavProvider.Nextcloud
        else -> WebDavProvider.Custom
    }
}

/** 用户名要放进 URL 路径段，空格/中文/斜杠都得转义，否则拼出来的地址是坏的。 */
private fun encodePathSegment(value: String): String =
    URLEncoder.encode(value, "UTF-8").replace("+", "%20")
