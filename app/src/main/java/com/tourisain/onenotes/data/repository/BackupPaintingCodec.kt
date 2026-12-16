package com.tourisain.onenotes.data.repository

import org.json.JSONObject

/**
 * 备份里的一幅画（纯数据，不碰 Android API）。
 *
 * 备份装的是**画作**：旧手写笔记世界退场后，「笔记」这个词指的就是画作。
 */
data class BackupPainting(
    val id: String,
    val title: String,
    /** 画布内容（图层 + 纸张设置）的明文 JSON。 */
    val contentJson: String,
    val strokeCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    /** 归属哪个笔记库；空串 = 未分类。 */
    val notebookId: String,
)

/**
 * 备份 JSON 里 `paintings` 段的解码。
 *
 * 纯函数，不碰 Android —— 单测直接跑。
 *
 * **向后兼容**：v1 ~ v3 的备份里没有这一段（它们装的是旧手写笔记的 `notes` 段），
 * 导入时跳过，不报错。那些手写笔记按产品决定已经废弃，不再恢复。
 *
 * 注意：解码用普通的私有函数，**不要写成对象里的可空接收者扩展函数** ——
 * lint 31.x 的 Kotlin FIR 分析在那种写法上会崩（findFirCompiledSymbol）。
 */
internal object BackupPaintingCodec {
    /** 备份里这一段的名字。 */
    const val SECTION = "paintings"

    /**
     * 解一幅画。
     *
     * 图片**不在这个对象里** —— 读取器读到一张就解一张、写一张（见 [BackupPayloadReader]），
     * 所以一幅画的内容只跟笔画有关，跟它带多少张图无关。
     */
    fun decodeOne(item: JSONObject): BackupPainting? {
        val id = item.optString("id")
        if (id.isBlank()) return null
        return BackupPainting(
            id = id,
            title = item.optString("title"),
            contentJson = item.optString("contentJson"),
            strokeCount = item.optInt("strokeCount", 0),
            createdAt = item.optLong("createdAt", 0L),
            updatedAt = item.optLong("updatedAt", 0L),
            notebookId = item.optString("notebookId"),
        )
    }
}
