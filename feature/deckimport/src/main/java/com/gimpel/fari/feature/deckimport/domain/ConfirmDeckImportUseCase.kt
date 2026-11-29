package com.gimpel.fari.feature.deckimport.domain

import com.gimpel.fari.core.domain.model.DeckImportSelection
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.repository.DeckRepository

class ConfirmDeckImportUseCase(private val repository: DeckRepository) {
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
        return decksToSave
    }
}
