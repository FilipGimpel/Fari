package com.gimpel.fari.feature.deckimport.domain

import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages

data class AvailableLanguage(
    val code: String,
    val name: String,
    val flag: String,
)

class GetAvailableLanguagesUseCase {
    operator fun invoke(): List<AvailableLanguage> = SupportedSpeechLanguages.all.map { language ->
        AvailableLanguage(
            code = language.code,
            name = language.name,
            flag = LANGUAGE_FLAGS.getValue(language.code),
        )
    }

    private companion object {
        val LANGUAGE_FLAGS = mapOf(
            "en" to "🇺🇸",
            "fr" to "🇫🇷",
            "es" to "🇪🇸",
            "it" to "🇮🇹",
            "pt" to "🇧🇷",
            "hi" to "🇮🇳",
            "ja" to "🇯🇵",
            "zh" to "🇨🇳",
        )
    }
}
