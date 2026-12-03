package com.gimpel.fari.feature.ocr.domain

import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import com.gimpel.fari.core.domain.repository.DeckRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface ScannedTextImportResult {
    data object NoSentences : ScannedTextImportResult

    data class Imported(val deckName: String, val sentenceCount: Int) : ScannedTextImportResult
}

class ImportScannedPagesUseCase(
    private val recognizer: ScannedPageTextRecognizer,
    private val repository: DeckRepository,
    private val segmenter: SentenceSegmenter,
) {
    suspend operator fun invoke(imageLocations: List<String>): ScannedTextImportResult {
        val sentences = segmenter.split(recognizer.recognize(imageLocations))
        if (sentences.isEmpty()) return ScannedTextImportResult.NoSentences

        val notes = sentences.map { sentence ->
            ImportNote(fields = listOf(sentence), tags = emptySet(), noteType = null, guid = null)
        }

        return importMutex.withLock {
            val existingNames = repository.observeLibrary().first().map { it.name }.toSet()
            val deckName = availableDeckName(existingNames)
            repository.saveImportedDecks(listOf(ImportDeck(name = deckName, notes = notes)))
            ScannedTextImportResult.Imported(deckName = deckName, sentenceCount = notes.size)
        }
    }

    private fun availableDeckName(existingNames: Set<String>): String {
        var name = BASE_DECK_NAME
        var suffix = 2
        while (name in existingNames) {
            name = "$BASE_DECK_NAME ($suffix)"
            suffix++
        }
        return name
    }

    private companion object {
        const val BASE_DECK_NAME = "Scanned sentences"

        // The repository replaces same-named decks, so concurrent scans must choose and save in turn.
        val importMutex = Mutex()
    }
}
