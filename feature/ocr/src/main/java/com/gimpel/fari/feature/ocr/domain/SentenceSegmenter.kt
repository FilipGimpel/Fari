package com.gimpel.fari.feature.ocr.domain

import android.icu.text.BreakIterator
import android.icu.util.ULocale
import java.util.Locale

class SentenceSegmenter(
    private val uLocale: ULocale = ULocale.forLocale(Locale.getDefault())
) {
    constructor(locale: Locale) : this(ULocale.forLocale(locale))

    private val lineSplit = Regex("\\R")
    private val horizontalWhitespace = Regex("[ \\t\\x0B\\f]+")
    private val dialogueStart = Regex("^[-–—]")
    private val dialogueCallBeforeQuestion = Regex(
        "^[-–—]\\s*[\\p{L}][\\p{L}'’\\-]*!\\s+.+\\?\\s*$"
    )
    private val dashAttribution = Regex(
        "^[-–—]\\s*(?:dice|disse|risponde|chiede|esclama)\\b.*$",
        RegexOption.IGNORE_CASE
    )
    private val terminalPunctuationSplit = Regex("(?<=[.!?])(?:\\s+|(?=[\\p{Lu}]))")
    private val trailingAbbreviation = Regex(
        "\\b(?:e\\.g|i\\.e|etc|dr|mr|mrs|ms|prof|vs|al)\\.$",
        RegexOption.IGNORE_CASE
    )

    fun split(text: String): List<String> {
        if (text.isBlank()) return emptyList()

        val blocks = buildDialogueAwareBlocks(text)
        val iterator = BreakIterator.getSentenceInstance(uLocale)

        val sentences = mutableListOf<String>()

        fun addSentence(sentence: String) {
            if (dashAttribution.matches(sentence) && sentences.isNotEmpty()) {
                val previous = sentences.removeAt(sentences.lastIndex)
                sentences += "$previous $sentence"
            } else {
                sentences += sentence
            }
        }

        for (block in blocks) {
            if (block.isBlank()) continue

            if (dialogueCallBeforeQuestion.matches(block)) {
                addSentence(block)
                continue
            }

            iterator.setText(block)
            var start = iterator.first()
            var end = iterator.next()
            while (end != BreakIterator.DONE) {
                val candidate = block.substring(start, end).trim()
                if (candidate.isNotEmpty()) {
                    enforceTerminalPunctuation(candidate).forEach(::addSentence)
                }
                start = end
                end = iterator.next()
            }
        }

        return sentences
    }

    private fun buildDialogueAwareBlocks(text: String): List<String> {
        val rawLines = text.split(lineSplit)
        val blocks = mutableListOf<String>()
        val currentParagraph = StringBuilder()
        var currentIsDialogue = false

        fun flushParagraph() {
            val cleaned = currentParagraph.toString().replace(horizontalWhitespace, " ").trim()
            if (cleaned.isNotEmpty()) {
                blocks += cleaned
            }
            currentParagraph.clear()
            currentIsDialogue = false
        }

        for (rawLine in rawLines) {
            val line = rawLine.replace(horizontalWhitespace, " ").trim()
            if (line.isEmpty()) {
                flushParagraph()
                continue
            }

            if (dialogueStart.containsMatchIn(line)) {
                flushParagraph()
                currentParagraph.append(line)
                currentIsDialogue = true
                if (endsWithTerminalPunctuation(line)) flushParagraph()
            } else {
                if (currentParagraph.isNotEmpty()) {
                    currentParagraph.append(' ')
                }
                currentParagraph.append(line)
                if (currentIsDialogue && endsWithTerminalPunctuation(line)) {
                    flushParagraph()
                }
            }
        }

        flushParagraph()
        return blocks
    }

    private fun endsWithTerminalPunctuation(text: String): Boolean =
        text.lastOrNull() in setOf('.', '!', '?', '…')

    private fun enforceTerminalPunctuation(segment: String): List<String> {
        val rawParts = terminalPunctuationSplit.split(segment)
        if (rawParts.size <= 1) return listOf(segment)

        val merged = mutableListOf<String>()
        val buffer = StringBuilder()

        for (part in rawParts) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue

            if (buffer.isNotEmpty()) {
                buffer.append(' ').append(trimmed)
            } else {
                buffer.append(trimmed)
            }

            val current = buffer.toString()
            val endsWithPeriodOnly = current.endsWith('.') && !current.endsWith("..")
            if (endsWithPeriodOnly && trailingAbbreviation.containsMatchIn(current)) {
                continue
            }

            merged += current
            buffer.clear()
        }

        if (buffer.isNotEmpty()) {
            merged += buffer.toString()
        }

        return merged
    }
}
