package com.gimpel.fari.feature.ocr.domain

import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import com.gimpel.fari.core.domain.repository.DeckRepository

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
            ImportNote(
                fields = listOf(sentence),
                tags = emptySet(),
                noteType = null,
                guid = null,
                isPlainText = true,
            )
        }
        val deckName = repository.saveNewDeck(ImportDeck(name = BASE_DECK_NAME, notes = notes))
        return ScannedTextImportResult.Imported(deckName = deckName, sentenceCount = notes.size)
    }

    private companion object {
        const val BASE_DECK_NAME = "Scanned sentences"
    }
}
