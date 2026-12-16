package com.tourisain.onenotes.ui.reference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 正文抽取的检查：Markdown 记号要脱掉、HTML 标签要脱掉、行数要封顶。
 */
class ReferenceDocumentTextTest {

    @Test
    fun markdownMarkersAreStrippedButTheWordsStay() {
        val source = """
            ---
            title: Demo
            ---

            # Heading

            Some **bold** and *italic* and `code` text.

            * item one
            1. item two

            [link text](https://example.com)
        """.trimIndent()

        val text = ReferenceDocumentText.stripMarkdown(source)

        assertFalse(text.contains("---"))
        assertFalse(text.contains("title: Demo"))
        assertFalse(text.contains("#"))
        assertFalse(text.contains("**"))
        assertFalse(text.contains("`"))
        assertFalse(text.contains("https://example.com"))
        assertTrue(text.contains("Heading"))
        assertTrue(text.contains("bold"))
        assertTrue(text.contains("italic"))
        assertTrue(text.contains("code"))
        assertTrue(text.contains("item one"))
        assertTrue(text.contains("link text"))
    }

    @Test
    fun markdownTablesKeepTheirRowsButLoseTheSeparator() {
        val source = """
            | Verb | Form |
            |------|------|
            | 가다 | 갈 수 있다 |
        """.trimIndent()

        val text = ReferenceDocumentText.stripMarkdown(source)

        assertTrue(text.contains("Verb"))
        assertTrue(text.contains("갈 수 있다"))
        assertFalse(text.contains("------"))
    }

    @Test
    fun htmlTagsAndScriptsAreRemoved() {
        val source = """
            <html><head><style>body{color:red}</style></head>
            <body><script>var x = 1;</script><h1>Verb</h1><p>갈 수 있다</p></body></html>
        """.trimIndent()

        val text = ReferenceDocumentText.stripHtml(source)

        assertFalse(text.contains("<"))
        assertFalse(text.contains("var x"))
        assertFalse(text.contains("color:red"))
        assertTrue(text.contains("Verb"))
        assertTrue(text.contains("갈 수 있다"))
    }

    @Test
    fun entitiesAreDecoded() {
        val text = ReferenceDocumentText.decodeEntities("a &amp; b &mdash; c &#65;")

        assertEquals("a & b — c A", text)
    }

    @Test
    fun onlyTheFirstLinesAreKept() {
        val source = (1..10).joinToString("\n") { "line $it" }

        assertEquals(3, ReferenceDocumentText.limitLines(source, 3).split('\n').size)
        assertTrue(ReferenceDocumentText.limitLines(source, 3).startsWith("line 1"))
        // 行数不够时原样返回。
        assertEquals(source, ReferenceDocumentText.limitLines(source, 100))
    }
}
