package com.gimpel.fari.feature.ocr.domain

import java.text.BreakIterator
import java.util.Locale

class SentenceSegmenter {
    private val lineBreak = Regex("[\\r\\n]+")

    fun split(text: String): List<String> {
        val normalizedText = text.replace(lineBreak, " ")
        val boundaries = BreakIterator.getSentenceInstance(Locale.ROOT)
        boundaries.setText(normalizedText)

        return buildList {
            var start = boundaries.first()
            var end = boundaries.next()
            while (end != BreakIterator.DONE) {
                val sentence = normalizedText.substring(start, end).trim()
                if (sentence.isNotEmpty()) add(sentence)
                start = end
                end = boundaries.next()
            }
        }
    }
}
