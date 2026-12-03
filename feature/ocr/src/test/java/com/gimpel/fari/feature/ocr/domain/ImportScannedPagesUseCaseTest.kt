package com.gimpel.fari.feature.ocr.domain

import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import com.gimpel.fari.core.domain.repository.DeckRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ImportScannedPagesUseCaseTest {
    @Test
    fun `passes all pages in order and saves one field per sentence`() = runTest {
        val repository = RecordingDeckRepository()
        val useCase = ImportScannedPagesUseCase(
            recognizer = { locations ->
                assertEquals(listOf("page-one", "page-two"), locations)
                "First page.\nSecond page!"
            },
            repository = repository,
            segmenter = SentenceSegmenter(),
        )

        val result = useCase(listOf("page-one", "page-two"))

        assertEquals(ScannedTextImportResult.Imported("Scanned sentences", 2), result)
        assertEquals(
            ImportDeck(
                name = "Scanned sentences",
                notes = listOf(
                    ImportNote(listOf("First page."), emptySet(), null, null),
                    ImportNote(listOf("Second page!"), emptySet(), null, null),
                ),
            ),
            repository.saved.single(),
        )
    }

    @Test
    fun `returns no sentences without saving a deck for blank recognition`() = runTest {
        val repository = RecordingDeckRepository()
        val useCase = ImportScannedPagesUseCase({ " \n\t" }, repository, SentenceSegmenter())

        assertEquals(ScannedTextImportResult.NoSentences, useCase(listOf("blank-page")))
        assertEquals(0, repository.saveCalls)
    }

    @Test
    fun `uses the first available number when scanned deck names collide`() = runTest {
        val repository = RecordingDeckRepository(
            listOf(
                DeckSummary("Scanned sentences", 1),
                DeckSummary("Scanned sentences (2)", 1),
                DeckSummary("Scanned sentences (4)", 1),
            ),
        )
        val useCase = ImportScannedPagesUseCase({ "A new sentence." }, repository, SentenceSegmenter())

        assertEquals(ScannedTextImportResult.Imported("Scanned sentences (3)", 1), useCase(listOf("page")))
        assertEquals("Scanned sentences (3)", repository.saved.single().name)
    }

    @Test
    fun `propagates recognition failure without saving a deck`() = runTest {
        val repository = RecordingDeckRepository()
        val expected = IllegalStateException("Second page could not be recognized")
        val useCase = ImportScannedPagesUseCase({ throw expected }, repository, SentenceSegmenter())

        val result = runCatching { useCase(listOf("page-one", "page-two")) }

        assertSame(expected, result.exceptionOrNull())
        assertEquals(0, repository.saveCalls)
    }

    @Test
    fun `concurrent scans save under different names`() = runTest {
        val repository = RecordingDeckRepository()
        val firstImport = ImportScannedPagesUseCase({ "First scan." }, repository, SentenceSegmenter())
        val secondImport = ImportScannedPagesUseCase({ "Second scan." }, repository, SentenceSegmenter())

        val first = async { firstImport(listOf("first-page")) }
        val second = async { secondImport(listOf("second-page")) }

        assertEquals(ScannedTextImportResult.Imported("Scanned sentences", 1), first.await())
        assertEquals(ScannedTextImportResult.Imported("Scanned sentences (2)", 1), second.await())
        assertEquals(listOf("Scanned sentences", "Scanned sentences (2)"), repository.saved.map(ImportDeck::name))
    }

    private class RecordingDeckRepository(existingDecks: List<DeckSummary> = emptyList()) : DeckRepository {
        private val library = MutableStateFlow(existingDecks)
        val saved = mutableListOf<ImportDeck>()
        var saveCalls = 0
            private set

        override fun observeLibrary() = library

        override suspend fun saveImportedDecks(decks: List<ImportDeck>) {
            saveCalls++
            yield()
            saved += decks
            library.value += decks.map { DeckSummary(it.name, it.notes.size) }
        }

        override suspend fun getStudyDeck(deckId: Long) = error("Unexpected study deck lookup")

        override suspend fun updateDeckPlaybackSettings(deckId: Long, settings: DeckPlaybackSettings) {
            error("Unexpected playback settings update")
        }
    }
}
