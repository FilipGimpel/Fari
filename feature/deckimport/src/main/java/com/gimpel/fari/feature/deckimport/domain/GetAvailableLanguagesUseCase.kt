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
            "ar" to "🇸🇦",
            "bg" to "🇧🇬",
            "hr" to "🇭🇷",
            "cs" to "🇨🇿",
            "da" to "🇩🇰",
            "nl" to "🇳🇱",
            "en" to "🇬🇧",
            "et" to "🇪🇪",
            "fi" to "🇫🇮",
            "fr" to "🇫🇷",
            "de" to "🇩🇪",
            "el" to "🇬🇷",
            "hi" to "🇮🇳",
            "hu" to "🇭🇺",
            "id" to "🇮🇩",
            "it" to "🇮🇹",
            "ja" to "🇯🇵",
            "ko" to "🇰🇷",
            "lv" to "🇱🇻",
            "lt" to "🇱🇹",
            "pl" to "🇵🇱",
            "pt" to "🇵🇹",
            "ro" to "🇷🇴",
            "ru" to "🇷🇺",
            "sk" to "🇸🇰",
            "sl" to "🇸🇮",
            "es" to "🇪🇸",
            "sv" to "🇸🇪",
            "tr" to "🇹🇷",
            "uk" to "🇺🇦",
            "vi" to "🇻🇳",
            "zh" to "🇨🇳",
        )
    }
}
