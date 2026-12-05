package com.gimpel.fari.feature.ocr.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SentenceSegmenterTest {
    private val segmenter = SentenceSegmenter()

    @Test
    fun `splits at sentence punctuation and keeps the punctuation`() {
        assertEquals(
            listOf("First sentence.", "A question?", "An exclamation!"),
            segmenter.split("First sentence. A question? An exclamation!"),
        )
    }

    @Test
    fun `trims whitespace around every sentence`() {
        assertEquals(
            listOf("First sentence.", "Second sentence."),
            segmenter.split("  First sentence.\n\t Second sentence.  \n"),
        )
    }

    @Test
    fun `does not split a sentence when OCR wraps it onto another line`() {
        assertEquals(
            listOf("This sentence wraps onto a second line."),
            segmenter.split("This sentence wraps\r\nonto a second line."),
        )
    }

    @Test
    fun `keeps text without ending punctuation as one sentence`() {
        assertEquals(listOf("A line of text"), segmenter.split("  A line of text  "))
    }

    @Test
    fun `returns no sentences for empty or whitespace-only text`() {
        assertEquals(emptyList<String>(), segmenter.split(""))
        assertEquals(emptyList<String>(), segmenter.split(" \n\t"))
    }
}
