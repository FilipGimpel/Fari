package com.gimpel.fari.feature.deckimport.domain

import com.gimpel.fari.core.domain.model.DeckImportSelection
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.core.domain.repository.TtsGenerationRepository
import kotlinx.coroutines.flow.first

class ConfirmDeckImportUseCase(
    private val repository: DeckRepository,
    private val ttsGenerationRepository: TtsGenerationRepository,
) {
    suspend operator fun invoke(selections: List<DeckImportSelection>): List<ImportDeck> {
        val decksToSave = selections
            .filter(DeckImportSelection::enabled)
            .map { selection ->
                selection.deck.copy(
                    notes = selection.selectedNotes,
                    frontLanguageCode = selection.frontLanguageCode,
                    backLanguageCode = selection.backLanguageCode,
                )
            }
            .filter { deck -> deck.notes.isNotEmpty() }
        require(decksToSave.isNotEmpty()) { "Select at least one note to import." }
        repository.saveImportedDecks(decksToSave)
        val deckIdsByName = repository.observeLibrary().first().associateBy(DeckSummary::name, DeckSummary::id)
        val importedDeckIds = decksToSave.map { deck ->
            checkNotNull(deckIdsByName[deck.name]) { "Imported deck ${deck.name} could not be found after saving." }
        }
        ttsGenerationRepository.enqueueImportedDecks(importedDeckIds)
        return decksToSave
    }
}
