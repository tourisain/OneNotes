package com.tourisain.onenotes.ui.reference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导入时怎么分派文件。
 *
 * 关键契约：系统给的 MIME 不可信（`.pdf` 会收到 `application/octet-stream`），
 * 扩展名能定案时以扩展名为准。
 */
class FileImportPolicyTest {
    @Test
    fun aPdfIsRecognisedByItsExtensionEvenWhenTheMimeIsGeneric() {
        assertEquals(FileImportKind.Pdf, FileImportPolicy.kindOf("application/octet-stream", "CET4.pdf"))
    }

    @Test
    fun aPdfIsRecognisedByItsMimeWhenTheNameSaysNothing() {
        assertEquals(FileImportKind.Pdf, FileImportPolicy.kindOf("application/pdf", "download"))
    }

    @Test
    fun imagesAreRecognisedByExtensionAndByMime() {
        assertEquals(FileImportKind.Image, FileImportPolicy.kindOf(null, "photo.png"))
        assertEquals(FileImportKind.Image, FileImportPolicy.kindOf("image/jpeg", "photo"))
    }

    @Test
    fun theExtensionWinsOverAMisleadingMime() {
        assertEquals(FileImportKind.Image, FileImportPolicy.kindOf("application/pdf", "photo.png"))
    }

    @Test
    fun everythingElseIsTreatedAsText() {
        assertEquals(FileImportKind.Text, FileImportPolicy.kindOf("text/plain", "notes.md"))
        assertEquals(FileImportKind.Text, FileImportPolicy.kindOf(null, null))
    }

    @Test
    fun htmlIsDetectedByExtensionAndByMime() {
        assertTrue(FileImportPolicy.isHtml("text/html", "page.html"))
        assertTrue(FileImportPolicy.isHtml(null, "page.htm"))
        assertFalse(FileImportPolicy.isHtml("text/plain", "notes.md"))
    }
}
