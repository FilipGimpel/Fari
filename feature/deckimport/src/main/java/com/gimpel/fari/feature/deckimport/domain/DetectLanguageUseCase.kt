package com.gimpel.fari.feature.deckimport.domain

class DetectLanguageUseCase(
    private val textLanguageIdentifier: TextLanguageIdentifier,
) {
    suspend operator fun invoke(text: String): String? {
        if (text.isBlank()) return null
        return textLanguageIdentifier.identify(text)?.takeUnless { it == "und" }
    }
}
