package com.gimpel.fari.core.domain.repository

import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.ImportDeck
import kotlinx.coroutines.flow.Flow

interface DeckRepository {
    fun observeLibrary(): Flow<List<DeckSummary>>
    suspend fun saveImportedDecks(decks: List<ImportDeck>)
}
