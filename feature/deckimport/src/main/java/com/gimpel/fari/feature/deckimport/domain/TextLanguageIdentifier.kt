package com.gimpel.fari.feature.deckimport.domain

interface TextLanguageIdentifier {
    suspend fun identify(text: String): String?
}
