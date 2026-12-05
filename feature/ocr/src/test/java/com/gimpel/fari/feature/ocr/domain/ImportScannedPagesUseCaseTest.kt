package com.gimpel.fari.feature.ocr.domain

import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import com.gimpel.fari.core.domain.repository.DeckRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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
                    ImportNote(listOf("First page."), emptySet(), null, null, isPlainText = true),
                    ImportNote(listOf("Second page!"), emptySet(), null, null, isPlainText = true),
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
    fun `reports the unique name assigned during the save`() = runTest {
        val repository = RecordingDeckRepository(savedDeckName = "Scanned sentences (3)")
        val useCase = ImportScannedPagesUseCase({ "A new sentence." }, repository, SentenceSegmenter())

        assertEquals(ScannedTextImportResult.Imported("Scanned sentences (3)", 1), useCase(listOf("page")))
        assertEquals("Scanned sentences", repository.saved.single().name)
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

    private class RecordingDeckRepository(private val savedDeckName: String? = null) : DeckRepository {
        val saved = mutableListOf<ImportDeck>()
        val saveCalls: Int get() = saved.size

        override fun observeLibrary(): Flow<List<DeckSummary>> = error("Unexpected library lookup")

        override suspend fun saveImportedDecks(decks: List<ImportDeck>) {
            error("Unexpected deck replacement")
        }

        override suspend fun saveNewDeck(deck: ImportDeck): String {
            saved += deck
            return savedDeckName ?: deck.name
        }

        override suspend fun getStudyDeck(deckId: Long) = error("Unexpected study deck lookup")

        override suspend fun updateDeckPlaybackSettings(deckId: Long, settings: DeckPlaybackSettings) {
            error("Unexpected playback settings update")
        }
    }
}
