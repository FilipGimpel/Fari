package com.gimpel.fari.feature.deckimport.domain

import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportFileLocation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class PrepareAnkiImportUseCase(
    private val source: AnkiExportSource,
    private val parser: AnkiExportParser,
    private val parseDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(location: ImportFileLocation): List<ImportDeck> {
        val content = source.read(location)
        return withContext(parseDispatcher) { parser.parse(content) }
            .also { decks -> require(decks.isNotEmpty()) { "No Anki notes were found in this file." } }
    }
}
