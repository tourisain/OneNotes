package com.tourisain.onenotes.ui.reference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceTextBlockTest {
    @Test
    fun theTitleIsTheFirstBlockAndIsBiggerThanTheBody() {
        val blocks = buildReferenceTextBlocks("CET-4 2025.06 Set 1", "EXAM", "ANSWER", "font-a")

        assertEquals("CET-4 2025.06 Set 1", blocks.first().text)
        assertTrue(blocks.first().fontSize > blocks[1].fontSize)
    }

    @Test
    fun theAnswerComesAfterTheBody() {
        val blocks = buildReferenceTextBlocks("T", "EXAM BODY", "ANSWER KEY", "font-a")
        val texts = blocks.map { it.text }

        val bodyIndex = texts.indexOf("EXAM BODY")
        val answerIndex = texts.indexOf("ANSWER KEY")
        assertTrue(bodyIndex >= 0)
        assertTrue("答案必须排在正文后面", answerIndex > bodyIndex)
    }

    @Test
    fun everyBlockCarriesTheFontIdAndColor() {
        val blocks = buildReferenceTextBlocks("T", "EXAM", "ANSWER", "font-a", colorArgb = 0xFF112233L)

        assertTrue(blocks.isNotEmpty())
        blocks.forEach { assertEquals("font-a", it.fontId) }
        blocks.forEach { assertEquals(0xFF112233L, it.colorArgb) }
    }

    @Test
    fun blocksAreStackedTopToBottomWithoutOverlap() {
        val blocks = buildReferenceTextBlocks("Title", "line one\nline two\nline three", "answer", "font-a")

        assertTrue(blocks.size >= 5)
        for (index in 1 until blocks.size) {
            val previousBottom = blocks[index - 1].relativeY + blocks[index - 1].relativeHeight / 2f
            val currentTop = blocks[index].relativeY - blocks[index].relativeHeight / 2f
            assertTrue("块 $index 与上一块重叠", currentTop >= previousBottom - 1e-5f)
        }
    }

    @Test
    fun longLinesAreWrappedSoTheyDoNotOverflowTheCanvas() {
        val longLine = "word ".repeat(60).trim()
        val blocks = buildReferenceTextBlocks("T", longLine, "", "font-a")
        val bodyBlocks = blocks.drop(1)

        assertTrue(bodyBlocks.size > 1)
        bodyBlocks.forEach { assertTrue(it.text.length <= MAX_CHARS_PER_LINE) }
    }

    @Test
    fun theFontSizeShrinksWhenTheContentGetsLonger() {
        val short = buildReferenceTextBlocks("T", "short", "", "f").drop(1).first().fontSize
        val long = buildReferenceTextBlocks("T", "x".repeat(42), "", "f").drop(1).first().fontSize

        assertTrue("长文本的字号应该更小", long < short)
    }

    /** 全角字符按两个单位算：同样字数的中日韩行要更小的字号才不出纸面。 */
    @Test
    fun wideCharactersTakeMoreRoomThanLatinOnes() {
        val latin = buildReferenceTextBlocks("T", "a".repeat(42), "", "f").drop(1).first().fontSize
        val cjk = buildReferenceTextBlocks("T", "語".repeat(42), "", "f").drop(1).first().fontSize

        assertTrue("全角行的字号应该更小", cjk < latin)
    }

    @Test
    fun anEmptyBodyStillProducesTheTitle() {
        val blocks = buildReferenceTextBlocks("Only title", "", "", "f")

        assertEquals(1, blocks.size)
        assertEquals("Only title", blocks.first().text)
    }

    @Test
    fun relativePositionsStayInsideTheCanvas() {
        val blocks = buildReferenceTextBlocks("T", "a\nb\nc", "answer", "f")

        blocks.forEach {
            assertTrue(it.relativeX in 0f..1f)
            assertTrue(it.relativeY in 0f..1f)
            assertTrue(it.relativeWidth in 0f..1f)
            assertTrue(it.relativeHeight > 0f)
        }
    }
}
