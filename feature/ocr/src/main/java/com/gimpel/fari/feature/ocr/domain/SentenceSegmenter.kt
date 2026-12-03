package com.gimpel.fari.feature.ocr.domain

import java.text.BreakIterator
import java.util.Locale

class SentenceSegmenter {
    fun split(text: String): List<String> {
        val boundaries = BreakIterator.getSentenceInstance(Locale.ROOT)
        boundaries.setText(text)

        return buildList {
            var start = boundaries.first()
            var end = boundaries.next()
            while (end != BreakIterator.DONE) {
                val sentence = text.substring(start, end).trim()
                if (sentence.isNotEmpty()) add(sentence)
                start = end
                end = boundaries.next()
            }
        }
    }
}
