package com.tourisain.onenotes.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 笔记库的名字是明文存的（没走 ContentCrypto），所以入库前必须洗干净：
 * 控制字符、斜杠、超长名字都不能进库。
 */
class NotebookNameSanitizationTest {
    @Test
    fun slashesAndControlCharactersAreDropped() {
        assertEquals("WorkPlan", "Work/Plan".sanitizedOrganizationText())
        assertEquals("ab", "a\u0007b".sanitizedOrganizationText())
    }

    @Test
    fun spacesAreCollapsedAndTrimmed() {
        assertEquals("Work Plan", "  Work   Plan  ".sanitizedOrganizationText())
    }

    @Test
    fun longNamesAreTruncated() {
        val long = "n".repeat(60)

        assertEquals(40, long.sanitizedOrganizationText().length)
    }
}
