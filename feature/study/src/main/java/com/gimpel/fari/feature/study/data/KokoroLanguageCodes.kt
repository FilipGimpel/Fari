package com.gimpel.fari.feature.study.data

import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages

/** Maps the app's language identifiers to voice names understood by eSpeak NG. */
internal object KokoroLanguageCodes {
    private val espeakVoices = mapOf(
        "ar" to "ar",
        "bg" to "bg",
        "hr" to "hr",
        "cs" to "cs",
        "da" to "da",
        "nl" to "nl",
        "en" to "en-us",
        "et" to "et",
        "fi" to "fi",
        "fr" to "fr-fr",
        "de" to "de",
        "el" to "el",
        "hi" to "hi",
        "hu" to "hu",
        "id" to "id",
        "it" to "it",
        "ja" to "ja",
        "ko" to "ko",
        "lv" to "lv",
        "lt" to "lt",
        "pl" to "pl",
        "pt" to "pt-br",
        "ro" to "ro",
        "ru" to "ru",
        "sk" to "sk",
        "sl" to "sl",
        "es" to "es",
        "sv" to "sv",
        "tr" to "tr",
        "uk" to "uk",
        "vi" to "vi",
    )

    init {
        check(espeakVoices.keys == SupportedSpeechLanguages.codes) {
            "Every supported speech language must map to an eSpeak voice."
        }
    }

    fun forLanguage(languageCode: String): String =
        espeakVoices[languageCode]
            ?: error("No eSpeak voice is mapped for '$languageCode'.")

    fun speakerId(languageCode: String): Int =
        when (languageCode) {
            "ja" -> JAPANESE_SPEAKER_ID
            else -> DEFAULT_SPEAKER_ID
        }

    private const val DEFAULT_SPEAKER_ID = 0
    private const val JAPANESE_SPEAKER_ID = 37
}
