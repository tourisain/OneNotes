package com.tourisain.onenotes.data.sync

import java.io.IOException

/**
 * 连接测试的结果分类。
 *
 * UI 只按分类给文案，**不显示原始异常** —— 异常里可能带地址，而地址里可能带密码。
 */
enum class WebDavProbeResult {
    Ok,
    Unreachable,
    Unauthorized,
    Forbidden,
    NotFound,
    ServerError,
    Unknown,
}

/**
 * 把一次探测归类。
 *
 * `error` 非空 = 连不上（DNS、超时、TLS、连接被拒都归这里）；
 * 有状态码时按 HTTP 语义分类。这是探测与同步共用的唯一一套 HTTP 判定。
 */
fun classifyWebDavProbe(statusCode: Int?, error: Throwable?): WebDavProbeResult = when {
    error != null -> WebDavProbeResult.Unreachable
    statusCode == null -> WebDavProbeResult.Unknown
    statusCode in 200..299 -> WebDavProbeResult.Ok
    statusCode == 401 -> WebDavProbeResult.Unauthorized
    statusCode == 403 -> WebDavProbeResult.Forbidden
    statusCode == 404 -> WebDavProbeResult.NotFound
    statusCode in 500..599 -> WebDavProbeResult.ServerError
    else -> WebDavProbeResult.Unknown
}

/** 同步失败的原因分类。 */
enum class WebDavSyncFailure {
    /** 地址不是 HTTPS。 */
    InsecureEndpoint,

    /** 同步加密密码不满足备份密码强度要求。 */
    WeakPassword,

    Unreachable,
    Unauthorized,
    Forbidden,
    NotFound,
    ServerError,
    Unknown,
}

/**
 * 仓库里抛出的带分类的异常。
 *
 * `message` 里永远不含密码：只写地址格式、状态码和服务端的 HTTP reason phrase。
 */
class WebDavSyncException(
    val failure: WebDavSyncFailure,
    message: String,
) : Exception(message)

/** HTTP 状态码 → 同步失败分类（与探测共用 [classifyWebDavProbe] 的语义）。 */
fun webDavStatusFailure(statusCode: Int): WebDavSyncFailure =
    when (classifyWebDavProbe(statusCode, null)) {
        WebDavProbeResult.Unauthorized -> WebDavSyncFailure.Unauthorized
        WebDavProbeResult.Forbidden -> WebDavSyncFailure.Forbidden
        WebDavProbeResult.NotFound -> WebDavSyncFailure.NotFound
        WebDavProbeResult.ServerError -> WebDavSyncFailure.ServerError
        else -> WebDavSyncFailure.Unknown
    }

/** 把同步抛出的异常归类。 */
fun classifyWebDavFailure(error: Throwable): WebDavSyncFailure = when {
    error is WebDavSyncException -> error.failure
    error is IOException -> WebDavSyncFailure.Unreachable
    else -> WebDavSyncFailure.Unknown
}
