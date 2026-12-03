package com.gimpel.fari.core.domain.repository

import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.StudyDeck
import kotlinx.coroutines.flow.Flow

interface DeckRepository {
    fun observeLibrary(): Flow<List<DeckSummary>>
    suspend fun getStudyDeck(deckId: Long): StudyDeck?
    suspend fun saveImportedDecks(decks: List<ImportDeck>)

    /** Saves a new deck under its name or the first available numbered variant and returns that name. */
    suspend fun saveNewDeck(deck: ImportDeck): String

    suspend fun updateDeckPlaybackSettings(deckId: Long, settings: DeckPlaybackSettings)
}
