package com.tourisain.onenotes.ui.reference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 多语种资料目录的检查：条目数量、语种分组、下载地址拼装。
 */
class ReferenceDocCatalogTest {

    @Test
    fun everyLanguageHasItsOwnMaterials() {
        val docs = ReferenceCatalog.docItems
        assertEquals(15, docs.size)
        // 去重：id 必须唯一（状态表用它做 key）。
        assertEquals(docs.size, docs.map { it.id }.distinct().size)

        val byLanguage = docs.groupBy { it.language }
        assertEquals(5, byLanguage.size)
        for (language in ReferenceLanguage.entries) {
            assertEquals("$language 应该有 3 份资料", 3, byLanguage.getValue(language).size)
        }
    }

    @Test
    fun everyLanguageIsNamedInItsOwnTongue() {
        assertEquals("Français", ReferenceLanguage.French.nativeName)
        assertEquals("Deutsch", ReferenceLanguage.German.nativeName)
        assertEquals("한국어", ReferenceLanguage.Korean.nativeName)
        assertEquals("日本語", ReferenceLanguage.Japanese.nativeName)
        assertEquals("Español", ReferenceLanguage.Spanish.nativeName)
    }

    @Test
    fun theDownloadUrlEncodesEveryPathSegment() {
        val item = ReferenceCatalog.docItems.first { it.id == "fr-imparfait" }

        assertEquals(
            "https://raw.githubusercontent.com/Chenbao2021/French/main/" +
                "Grammaire/002_Imparfait%20et%20Pass%C3%A9%20compos%C3%A9.md",
            ReferenceCatalog.docUrl(item),
        )
    }

    @Test
    fun nonAsciiPathsAreEncodedAndKeepTheirFolderStructure() {
        val korean = ReferenceCatalog.docItems.first { it.id == "ko-cando" }

        val url = ReferenceCatalog.docUrl(korean)
        // 目录分隔符留着，段内的非 ASCII 全部百分号编码。
        assertTrue(url.contains("/frontend-next/content/markdown_grammar_korean/"))
        assertFalse(url.contains(" "))
        assertFalse(url.contains("("))
        assertTrue(url.none { it.code > 127 })
        // 路径里的第一个非 ASCII 字符（谚文）在地址里是百分号编码形态。
        val firstHangul = korean.path.first { it.code > 127 }
        assertTrue(url.contains(ReferenceCatalog.encodePathSegment(firstHangul.toString())))
    }

    @Test
    fun everyEntryPointsAtAGitHubRepository() {
        for (doc in ReferenceCatalog.docItems) {
            assertTrue(doc.repo.contains('/'))
            assertTrue(doc.branch.isNotBlank())
            assertTrue(doc.path.isNotBlank())
            assertTrue(doc.title.isNotBlank())
            assertEquals("https://github.com/${doc.repo}", doc.sourceUrl)
            assertEquals(doc.path, doc.sourcePath)
        }
    }

    @Test
    fun htmlAndTextEntriesAreBothSupported() {
        val formats = ReferenceCatalog.docItems.groupBy { it.format }
        assertEquals(9, formats.getValue(ReferenceDocFormat.Text).size)
        assertEquals(6, formats.getValue(ReferenceDocFormat.Html).size)
    }

    @Test
    fun aMalformedRowIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ReferenceCatalog.parseDocRows(listOf("id|fr|repo|main|path"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ReferenceCatalog.parseDocRows(listOf("id|xx|repo|main|path|title|text"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ReferenceCatalog.parseDocRows(listOf("id|fr|repo|main|path|title|docx"))
        }
    }
}
