package com.gimpel.fari.feature.deckimport.data

import com.gimpel.fari.feature.deckimport.domain.TextLanguageIdentifier
import com.google.mlkit.nl.languageid.LanguageIdentification
import kotlinx.coroutines.tasks.await

class MlKitTextLanguageIdentifier : TextLanguageIdentifier {
    private val languageIdentifier = LanguageIdentification.getClient()

    override suspend fun identify(text: String): String = languageIdentifier.identifyLanguage(text).await()
}
