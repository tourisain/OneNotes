package com.tourisain.onenotes.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 库里新建画作时的归属判定。
 *
 * 关键契约：路由参数缺失（白 id）时不能把画挂到一个不存在的库上 —— 退回「未分类」。
 */
class PaintNotebookPolicyTest {
    @Test
    fun aRealNotebookIdIsKept() {
        assertEquals("nb1", PaintNotebookPolicy.targetNotebookId("nb1"))
    }

    @Test
    fun surroundingSpacesAreTrimmed() {
        assertEquals("nb1", PaintNotebookPolicy.targetNotebookId("  nb1  "))
    }

    @Test
    fun aBlankIdFallsBackToUncategorised() {
        assertEquals("", PaintNotebookPolicy.targetNotebookId(""))
        assertEquals("", PaintNotebookPolicy.targetNotebookId("   "))
    }

    @Test
    fun aMissingIdFallsBackToUncategorised() {
        assertEquals("", PaintNotebookPolicy.targetNotebookId(null))
    }
}
