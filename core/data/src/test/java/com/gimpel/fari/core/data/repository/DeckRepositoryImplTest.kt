package com.gimpel.fari.core.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gimpel.fari.core.data.local.DeckLocalDataSource
import com.gimpel.fari.core.data.local.LocalCard
import com.gimpel.fari.core.data.local.LocalDeck
import com.gimpel.fari.core.data.local.LocalDeckPlaybackSettings
import com.gimpel.fari.core.data.local.LocalDeckSummary
import com.gimpel.fari.core.data.local.LocalStudyCard
import com.gimpel.fari.core.data.local.LocalStudyDeck
import com.gimpel.fari.core.data.local.SqliteDeckLocalDataSource
import com.gimpel.fari.core.domain.model.CardOrder
import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import com.gimpel.fari.core.domain.model.RepetitionMode
import com.gimpel.fari.core.domain.model.SideOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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
        assertEquals(
            listOf(com.gimpel.fari.core.domain.model.DeckSummary("Italian", 1, tagCounts = mapOf("basic" to 1, "greetings" to 1))),
            repository.observeLibrary().first(),
        )
    }

    @Test
    fun `maps tags and settings and refreshes library after update`() = runTest {
        val local = FakeDeckLocalDataSource()
        val repository = DeckRepositoryImpl(local, UnconfinedTestDispatcher(testScheduler))
        repository.saveImportedDecks(
            listOf(ImportDeck("Italian", listOf(ImportNote(listOf("ciao", "hello"), setOf("greetings"), "Basic", "guid-1")))),
        )
        val summary = repository.observeLibrary().first().single()
        val settings = DeckPlaybackSettings(
            cardOrder = CardOrder.SHUFFLED,
            sideOrder = SideOrder.BACK_THEN_FRONT,
            autoPlay = true,
            includedTags = setOf("greetings"),
            repetitionMode = RepetitionMode.FIRST_SECOND_FIRST,
        )

        repository.updateDeckPlaybackSettings(summary.id, settings)

        assertEquals(settings, repository.observeLibrary().first().single().settings)
        val studyDeck = repository.getStudyDeck(summary.id)!!
        assertEquals(settings, studyDeck.settings)
        assertEquals(setOf("greetings"), studyDeck.cards.single().tags)
    }

    @Test
    fun `study preserves literal plain text and still renders Anki HTML`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "test-${UUID.randomUUID()}.db"
        val local = SqliteDeckLocalDataSource(context, databaseName)
        try {
            val repository = DeckRepositoryImpl(local, UnconfinedTestDispatcher(testScheduler))
            val literal = "Read <example> and [sound:sample.mp3] aloud."
            repository.saveNewDeck(
                ImportDeck(
                    name = "Plain text",
                    notes = listOf(ImportNote(listOf(literal), emptySet(), null, null, isPlainText = true)),
                ),
            )
            repository.saveImportedDecks(
                listOf(
                    ImportDeck(
                        name = "Anki",
                        notes = listOf(
                            ImportNote(
                                fields = listOf("Read <b>this</b> [sound:sample.mp3] aloud."),
                                tags = emptySet(),
                                noteType = "fari:plain-text",
                                guid = null,
                            ),
                        ),
                    ),
                ),
            )

            val cardByDeck = repository.observeLibrary().first().associate { summary ->
                summary.name to checkNotNull(repository.getStudyDeck(summary.id)).cards.single()
            }
            assertEquals(literal, cardByDeck.getValue("Plain text").frontText)
            assertEquals("", cardByDeck.getValue("Plain text").backText)
            assertEquals("Read this aloud.", cardByDeck.getValue("Anki").frontText)
        } finally {
            local.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun `publishes committed deck to library before retry after cancellation`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "test-${UUID.randomUUID()}.db"
        val sqlite = SqliteDeckLocalDataSource(context, databaseName)
        try {
            var afterCommit: () -> Unit = {}
            val local = object : DeckLocalDataSource by sqlite {
                override fun saveNewDeck(deck: LocalDeck): String {
                    val name = sqlite.saveNewDeck(deck)
                    afterCommit()
                    return name
                }
            }
            val repository = DeckRepositoryImpl(local, StandardTestDispatcher(testScheduler))
            val firstDeck = ImportDeck(
                "Scanned sentences",
                listOf(ImportNote(listOf("First scan."), emptySet(), null, null)),
            )
            val secondDeck = firstDeck.copy(
                notes = listOf(ImportNote(listOf("Second scan."), emptySet(), null, null)),
            )
            assertTrue(repository.observeLibrary().first().isEmpty())

            val firstSave = async(start = CoroutineStart.LAZY) { repository.saveNewDeck(firstDeck) }
            afterCommit = { firstSave.cancel() }
            val failure = runCatching { firstSave.await() }.exceptionOrNull()
            assertTrue(failure is CancellationException)
            assertEquals(listOf("Scanned sentences"), repository.observeLibrary().first().map { it.name })

            afterCommit = {}
            assertEquals("Scanned sentences (2)", repository.saveNewDeck(secondDeck))
            val studyTextByDeck = repository.observeLibrary().first().associate { summary ->
                summary.name to checkNotNull(repository.getStudyDeck(summary.id)).cards.single().frontText
            }
            assertEquals(
                mapOf("Scanned sentences" to "First scan.", "Scanned sentences (2)" to "Second scan."),
                studyTextByDeck,
            )
        } finally {
            sqlite.close()
            context.deleteDatabase(databaseName)
        }
    }

    private class FakeDeckLocalDataSource : DeckLocalDataSource {
        var decks = emptyList<LocalDeck>()
        private val playbackSettings = mutableMapOf<Long, LocalDeckPlaybackSettings>()

        override fun getDeckSummaries() = decks.mapIndexed { index, deck ->
            LocalDeckSummary(
                name = deck.name,
                cardCount = deck.cards.size,
                id = index.toLong(),
                tagCounts = deck.cards.flatMap { it.tags }.groupingBy { it }.eachCount(),
                settings = playbackSettings[index.toLong()] ?: LocalDeckPlaybackSettings(),
            )
        }

        override fun getStudyDeck(deckId: Long): LocalStudyDeck? = decks.getOrNull(deckId.toInt())?.let { deck ->
            LocalStudyDeck(
                id = deckId,
                name = deck.name,
                frontLanguageCode = deck.frontLanguageCode,
                backLanguageCode = deck.backLanguageCode,
                cards = deck.cards.mapIndexed { index, card ->
                    LocalStudyCard(index.toLong(), card.fields, card.tags, card.isPlainText)
                },
                settings = playbackSettings[deckId] ?: LocalDeckPlaybackSettings(),
            )
        }

        override fun updateDeckPlaybackSettings(deckId: Long, settings: LocalDeckPlaybackSettings) {
            playbackSettings[deckId] = settings
        }

        override fun saveNewDeck(deck: LocalDeck): String = error("Unexpected new deck save")

        override fun replaceDecks(decks: List<LocalDeck>) {
            this.decks = decks
        }
    }
}
