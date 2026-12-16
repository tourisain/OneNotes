package com.tourisain.onenotes.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 绘画模式的画作。
 *
 * title 与 contentJson 存的是密文（ContentCrypto），不是明文。
 *
 * **contentJson 这一列的列名还是老的 strokesJson** —— 第 3 期内容从「笔画数组」
 * 升级成「图层数组」，但为了不动 Room schema（不冒老用户升级的风险），
 * 列名保持不变，Kotlin 侧改名成 contentJson 以免名不副实。
 */
@Entity(
    tableName = "paint_documents",
    indices = [Index(value = ["updatedAt"])],
)
data class PaintDocumentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    @ColumnInfo(name = "strokesJson") val contentJson: String,
    val strokeCount: Int,
    /** 归属哪个笔记库；空串 = 未分类。 */
    @ColumnInfo(defaultValue = "") val notebookId: String = "",
)
