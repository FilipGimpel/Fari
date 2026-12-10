package com.gimpel.fari.feature.deckimport.domain

import com.gimpel.fari.core.domain.model.DeckImportSelection
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.core.domain.repository.TtsGenerationRepository
import com.gimpel.fari.core.domain.model.TtsGenerationQueueState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ConfirmDeckImportTest {
    @Test
    fun `saves only enabled decks and notes not excluded by selected tags`() = runTest {
        val repository = RecordingDeckRepository()
        val useCase = ConfirmDeckImportUseCase(repository, RecordingTtsGenerationRepository())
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

    @Test
    fun `queues saved deck ids after successful import`() = runTest {
        val events = mutableListOf<String>()
        val repository = RecordingDeckRepository(
            summaries = listOf(
                DeckSummary(name = "Italian", cardCount = 1, id = 4L),
                DeckSummary(name = "Spanish", cardCount = 1, id = 15L),
                DeckSummary(name = "Unselected", cardCount = 1, id = 25L),
            ),
            events = events,
        )
        val generationRepository = RecordingTtsGenerationRepository(events)
        val useCase = ConfirmDeckImportUseCase(repository, generationRepository)

        useCase(
            listOf(
                DeckImportSelection(ImportDeck("Spanish", listOf(note("hola")))),
                DeckImportSelection(ImportDeck("Italian", listOf(note("ciao")))),
                DeckImportSelection(ImportDeck("Unselected", listOf(note("skip"))), enabled = false),
            ),
        )

        assertEquals(listOf("save", "queue:15,4"), events)
        assertEquals(listOf(listOf(15L, 4L)), generationRepository.importedDeckIds)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects a selection with no importable notes`() = runTest {
        ConfirmDeckImportUseCase(RecordingDeckRepository(), RecordingTtsGenerationRepository())(
            listOf(DeckImportSelection(ImportDeck("Empty", listOf(note("one", setOf("skip")))), excludedTags = setOf("skip"))),
        )
    }

    private fun note(text: String, tags: Set<String> = emptySet()) =
        ImportNote(fields = listOf(text), tags = tags, noteType = "Basic", guid = text)

    private class RecordingDeckRepository(
        private val summaries: List<DeckSummary> = emptyList(),
        private val events: MutableList<String>? = null,
    ) : DeckRepository {
        var saved: List<ImportDeck> = emptyList()
        override fun observeLibrary(): Flow<List<DeckSummary>> = flowOf(
            summaries.ifEmpty {
                saved.mapIndexed { index, deck ->
                    DeckSummary(name = deck.name, cardCount = deck.notes.size, id = index + 1L)
                }
            },
        )
        override suspend fun getStudyDeck(deckId: Long) = null
        override suspend fun saveNewDeck(deck: ImportDeck): String = error("Unexpected new deck save")

        override suspend fun saveImportedDecks(decks: List<ImportDeck>) {
            saved = decks
            events?.add("save")
        }
        override suspend fun updateDeckPlaybackSettings(deckId: Long, settings: com.gimpel.fari.core.domain.model.DeckPlaybackSettings) = Unit
    }

    private class RecordingTtsGenerationRepository(
        private val events: MutableList<String>? = null,
    ) : TtsGenerationRepository {
        override val queueState = MutableStateFlow(TtsGenerationQueueState())
        val importedDeckIds = mutableListOf<List<Long>>()

        override suspend fun enqueueImportedDecks(deckIds: List<Long>) {
            importedDeckIds += deckIds
            events?.add("queue:${deckIds.joinToString(",")}")
        }

        override suspend fun enqueueDeck(deckId: Long) = Unit
        override suspend fun removeFromQueue(deckId: Long) = Unit
        override suspend fun pause() = Unit
        override suspend fun stop() = Unit
        override suspend fun resume(deckId: Long) = Unit
    }
}
