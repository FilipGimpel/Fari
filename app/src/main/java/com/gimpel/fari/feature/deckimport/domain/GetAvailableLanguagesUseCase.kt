package com.gimpel.fari.feature.deckimport.domain

data class AvailableLanguage(
    val code: String,
    val name: String,
    val flag: String,
)

class GetAvailableLanguagesUseCase {
    operator fun invoke(): List<AvailableLanguage> = listOf(
        AvailableLanguage(code = "la", name = "Latin", flag = "🏛️"),
        AvailableLanguage(code = "en", name = "English", flag = "🇬🇧"),
        AvailableLanguage(code = "it", name = "Italian", flag = "🇮🇹"),
        AvailableLanguage(code = "es", name = "Spanish", flag = "🇪🇸"),
        AvailableLanguage(code = "fr", name = "French", flag = "🇫🇷"),
        AvailableLanguage(code = "de", name = "German", flag = "🇩🇪"),
    )
}
