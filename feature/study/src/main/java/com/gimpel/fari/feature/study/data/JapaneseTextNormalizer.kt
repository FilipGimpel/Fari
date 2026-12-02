package com.gimpel.fari.feature.study.data

import com.atilika.kuromoji.ipadic.Tokenizer

/** Converts kanji readings to kana so Kokoro's Chinese-only CJK tokenizer won't consume them. */
internal object JapaneseTextNormalizer {
    private val tokenizer by lazy(LazyThreadSafetyMode.SYNCHRONIZED, ::Tokenizer)

    fun toKana(text: String): String =
        tokenizer.tokenize(text).joinToString(separator = "") { token ->
            val reading = token.reading
                ?.takeUnless { it.isBlank() || it == "*" }
                ?: token.surface
            reading.toHiragana()
        }

    private fun String.toHiragana(): String = buildString(length) {
        for (character in this@toHiragana) {
            val codePoint = character.code
            append(
                if (codePoint in KATAKANA_START..KATAKANA_END) {
                    (codePoint - KATAKANA_TO_HIRAGANA_OFFSET).toChar()
                } else {
                    character
                },
            )
        }
    }

    private const val KATAKANA_START = 0x30A1
    private const val KATAKANA_END = 0x30F6
    private const val KATAKANA_TO_HIRAGANA_OFFSET = 0x60
}
