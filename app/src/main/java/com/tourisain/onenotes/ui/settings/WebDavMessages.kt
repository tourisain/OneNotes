package com.tourisain.onenotes.ui.settings

import com.tourisain.onenotes.data.sync.WebDavProbeResult
import com.tourisain.onenotes.data.sync.WebDavProvider
import com.tourisain.onenotes.data.sync.WebDavSyncFailure
import com.tourisain.onenotes.ui.i18n.Strings

/**
 * WebDAV 弹窗里用的文案映射。
 *
 * 都是纯函数（只吃 [Strings] 和一个枚举），所以能在 JVM 单测里逐个分支验。
 */

/** 连接测试的结果 → 文案。 */
internal fun webDavProbeMessage(strings: Strings, result: WebDavProbeResult): String = when (result) {
    WebDavProbeResult.Ok -> strings.webDavTestOk
    WebDavProbeResult.Unreachable -> strings.webDavFailureUnreachable
    WebDavProbeResult.Unauthorized -> strings.webDavFailureUnauthorized
    WebDavProbeResult.Forbidden -> strings.webDavFailureForbidden
    WebDavProbeResult.NotFound -> strings.webDavFailureNotFound
    WebDavProbeResult.ServerError -> strings.webDavFailureServer
    WebDavProbeResult.Unknown -> strings.webDavFailureUnknown
}

/** 同步失败的原因 → 文案。 */
internal fun webDavFailureMessage(strings: Strings, failure: WebDavSyncFailure): String = when (failure) {
    WebDavSyncFailure.InsecureEndpoint -> strings.webDavFailureInsecure
    WebDavSyncFailure.WeakPassword -> strings.webDavFailureWeakPassword
    WebDavSyncFailure.Unreachable -> strings.webDavFailureUnreachable
    WebDavSyncFailure.Unauthorized -> strings.webDavFailureUnauthorized
    WebDavSyncFailure.Forbidden -> strings.webDavFailureForbidden
    WebDavSyncFailure.NotFound -> strings.webDavFailureNotFound
    WebDavSyncFailure.ServerError -> strings.webDavFailureServer
    WebDavSyncFailure.Unknown -> strings.webDavFailureUnknown
}

/** 服务商的名字。 */
internal fun webDavProviderLabel(strings: Strings, provider: WebDavProvider): String = when (provider) {
    WebDavProvider.Nutstore -> strings.webDavProviderNutstore
    WebDavProvider.Nextcloud -> strings.webDavProviderNextcloud
    WebDavProvider.Custom -> strings.webDavProviderCustom
}

/** 服务商的凭据提示（坚果云要应用密码，Nextcloud 是自建服务）。 */
internal fun webDavProviderHint(strings: Strings, provider: WebDavProvider): String = when (provider) {
    WebDavProvider.Nutstore -> strings.webDavNutstoreHint
    WebDavProvider.Nextcloud -> strings.webDavNextcloudHint
    WebDavProvider.Custom -> strings.webDavHint
}
