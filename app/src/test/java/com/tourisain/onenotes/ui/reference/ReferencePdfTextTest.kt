package com.tourisain.onenotes.ui.reference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferencePdfTextTest {
    @Test
    fun itemsOnTheSameBaselineBecomeOneLine() {
        val items = listOf(
            PdfTextItem(text = "Hello", x = 10f, y = 700f, width = 30f, height = 12f),
            PdfTextItem(text = "world", x = 45f, y = 700.5f, width = 30f, height = 12f),
        )

        assertEquals(listOf("Hello world"), groupTextItemsIntoLines(items))
    }

    @Test
    fun differentBaselinesBecomeDifferentLinesTopToBottom() {
        val items = listOf(
            PdfTextItem(text = "second", x = 10f, y = 600f, width = 40f, height = 12f),
            PdfTextItem(text = "first", x = 10f, y = 700f, width = 30f, height = 12f),
        )

        assertEquals(listOf("first", "second"), groupTextItemsIntoLines(items))
    }

    @Test
    fun itemsAreOrderedLeftToRightInsideALine() {
        val items = listOf(
            PdfTextItem(text = "world", x = 45f, y = 700f, width = 30f, height = 12f),
            PdfTextItem(text = "Hello", x = 10f, y = 700f, width = 30f, height = 12f),
        )

        assertEquals(listOf("Hello world"), groupTextItemsIntoLines(items))
    }

    @Test
    fun touchingItemsAreNotSeparatedByASpace() {
        // 片段紧挨着（gap = 0）：插空格会把一个词劈成两个。
        val items = listOf(
            PdfTextItem(text = "organi", x = 10f, y = 700f, width = 30f, height = 12f),
            PdfTextItem(text = "zation", x = 40f, y = 700f, width = 30f, height = 12f),
        )

        assertEquals(listOf("organization"), groupTextItemsIntoLines(items))
    }

    @Test
    fun emptyInputProducesNoLines() {
        assertTrue(groupTextItemsIntoLines(emptyList()).isEmpty())
    }

    @Test
    fun theAnswerAlwaysComesAfterTheBody() {
        val merged = concatenateExamAndAnswer("EXAM BODY", "ANSWER KEY")

        assertTrue(merged.startsWith("EXAM BODY"))
        assertTrue(merged.endsWith("ANSWER KEY"))
        assertTrue(merged.indexOf("ANSWER KEY") > merged.indexOf("EXAM BODY"))
    }

    @Test
    fun aMissingAnswerDoesNotBreakTheMerge() {
        assertEquals("EXAM BODY", concatenateExamAndAnswer("EXAM BODY", ""))
        assertEquals("ANSWER KEY", concatenateExamAndAnswer("", "ANSWER KEY"))
        assertEquals("", concatenateExamAndAnswer("  ", "\n"))
    }
}
