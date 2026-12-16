package com.tourisain.onenotes.data.sync

interface WebDavSyncRepository {
    suspend fun syncNow(): WebDavSyncResult

    /**
     * 只探测、不落任何设置。
     *
     * 参数传「弹窗里正在填」的值（还没保存也能测），密码用 WebDAV 密码，
     * 不是同步加密密码 —— 后者只管备份加密，跟连不连得上服务端没关系。
     */
    suspend fun probeConnection(url: String, username: String, password: String): WebDavProbeResult
}

data class WebDavSyncResult(
    /** 这次同步恢复了几幅画（旧手写笔记不再恢复）。 */
    val importedPaintings: Int,
    val uploaded: Boolean,
)
