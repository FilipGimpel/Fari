package com.gimpel.fari.core.data.repository

import com.gimpel.fari.core.data.local.DeckLocalDataSource
import com.gimpel.fari.core.data.local.LocalCard
import com.gimpel.fari.core.data.local.LocalDeck
import com.gimpel.fari.core.data.local.LocalDeckSummary
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeckRepositoryImplTest {
    @Test
    fun `maps persisted summaries and writes complete Anki note metadata`() = runTest {
        val local = FakeDeckLocalDataSource()
        val repository = DeckRepositoryImpl(local, UnconfinedTestDispatcher(testScheduler))
        val importedDeck = ImportDeck(
            "Italian",
            listOf(ImportNote(listOf("<b>ciao</b>", "hello"), setOf("greetings", "basic"), "Basic", "guid-1")),
        )

        repository.saveImportedDecks(listOf(importedDeck))

        assertEquals(listOf(LocalDeck("Italian", listOf(LocalCard(listOf("<b>ciao</b>", "hello"), listOf("basic", "greetings"), "Basic", "guid-1")))), local.decks)
        assertEquals(listOf(com.gimpel.fari.core.domain.model.DeckSummary("Italian", 1)), repository.observeLibrary().first())
    }

    private class FakeDeckLocalDataSource : DeckLocalDataSource {
        var decks = emptyList<LocalDeck>()

        override fun getDeckSummaries() = decks.map { LocalDeckSummary(it.name, it.cards.size) }

        override fun getStudyDeck(deckId: Long) = null

        override fun replaceDecks(decks: List<LocalDeck>) {
            this.decks = decks
        }
    }
}
