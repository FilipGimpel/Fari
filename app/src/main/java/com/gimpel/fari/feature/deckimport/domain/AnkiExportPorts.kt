package com.gimpel.fari.feature.deckimport.domain

import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportFileLocation

interface AnkiExportSource {
    suspend fun read(location: ImportFileLocation): String
}

interface AnkiExportParser {
    fun parse(text: String): List<ImportDeck>
}
