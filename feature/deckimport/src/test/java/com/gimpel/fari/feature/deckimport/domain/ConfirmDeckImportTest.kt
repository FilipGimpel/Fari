package com.gimpel.fari.feature.deckimport.domain

import com.gimpel.fari.core.domain.model.DeckImportSelection
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import com.gimpel.fari.core.domain.repository.DeckRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ConfirmDeckImportTest {
    @Test
    fun `saves only enabled decks and notes not excluded by selected tags`() = runTest {
        val repository = RecordingDeckRepository()
        val useCase = ConfirmDeckImportUseCase(repository)
        val first = ImportDeck(
            name = "Italian",
            notes = listOf(
                note("ciao", setOf("greetings")),
                note("arrivederci", setOf("greetings", "hard")),
            ),
        )
        val disabled = ImportDeck("French", listOf(note("bonjour")))

        val imported = useCase(
            listOf(
                DeckImportSelection(first, excludedTags = setOf("hard")),
                DeckImportSelection(disabled, enabled = false),
            ),
        )

        assertEquals(listOf("Italian"), imported.map(ImportDeck::name))
        assertEquals(listOf("ciao"), imported.single().notes.map { it.fields.single() })
        assertEquals(imported, repository.saved)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects a selection with no importable notes`() = runTest {
        ConfirmDeckImportUseCase(RecordingDeckRepository())(
            listOf(DeckImportSelection(ImportDeck("Empty", listOf(note("one", setOf("skip")))), excludedTags = setOf("skip"))),
        )
    }

    private fun note(text: String, tags: Set<String> = emptySet()) =
        ImportNote(fields = listOf(text), tags = tags, noteType = "Basic", guid = text)

    private class RecordingDeckRepository : DeckRepository {
        var saved: List<ImportDeck> = emptyList()
        override fun observeLibrary(): Flow<List<DeckSummary>> = emptyFlow()
        override suspend fun getStudyDeck(deckId: Long) = null
        override suspend fun saveNewDeck(deck: ImportDeck): String = error("Unexpected new deck save")

        override suspend fun saveImportedDecks(decks: List<ImportDeck>) { saved = decks }
        override suspend fun updateDeckPlaybackSettings(deckId: Long, settings: com.gimpel.fari.core.domain.model.DeckPlaybackSettings) = Unit
    }
}
