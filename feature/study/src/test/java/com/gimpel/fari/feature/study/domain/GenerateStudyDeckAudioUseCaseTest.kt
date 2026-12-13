package com.gimpel.fari.feature.study.domain

import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.StudyCard
import com.gimpel.fari.core.domain.model.StudyDeck
import com.gimpel.fari.core.domain.repository.DeckRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerateStudyDeckAudioUseCaseTest {
    @Test
    fun `generates missing sides and counts cached sides as progress`() = runTest {
        val deck = deck(
            cards = listOf(
                StudyCard(id = 1L, frontText = "cached", backText = "missing"),
                StudyCard(id = 2L, frontText = "", backText = "back-only"),
            ),
            frontLanguageCode = "it",
            backLanguageCode = "en",
        )
        val audioGenerator = RecordingSpeechAudioGenerator(cached = setOf("cached" to "it"))
        val progress = mutableListOf<Pair<Int, Int>>()

        GenerateStudyDeckAudioUseCase(RecordingDeckRepository(deck), audioGenerator)(1L) { completed, total ->
            progress += completed to total
        }

        assertEquals(listOf("missing" to "en", "back-only" to "en"), audioGenerator.generated)
        assertTrue(audioGenerator.checked.contains("cached" to "it"))
        assertEquals(listOf(0 to 3, 1 to 3, 2 to 3, 3 to 3), progress)
    }

    @Test
    fun `skips blank sides`() = runTest {
        val audioGenerator = RecordingSpeechAudioGenerator()
        val progress = mutableListOf<Pair<Int, Int>>()

        GenerateStudyDeckAudioUseCase(
            RecordingDeckRepository(deck(listOf(StudyCard(1L, "  ", "")), "it", "en")),
            audioGenerator,
        )(1L) { completed, total -> progress += completed to total }

        assertTrue(audioGenerator.checked.isEmpty())
        assertTrue(audioGenerator.generated.isEmpty())
        assertEquals(listOf(0 to 0), progress)
    }

    @Test
    fun `rejects a missing deck`() = runTest {
        val audioGenerator = RecordingSpeechAudioGenerator()

        val error = runCatching {
            GenerateStudyDeckAudioUseCase(RecordingDeckRepository(null), audioGenerator)(1L) { _, _ -> }
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals(emptyList<Pair<String, String>>(), audioGenerator.checked)
    }

    @Test
    fun `fails when generated speech is not saved to cache`() = runTest {
        val audioGenerator = RecordingSpeechAudioGenerator(cacheGeneratedAudio = false)

        val error = runCatching {
            GenerateStudyDeckAudioUseCase(
                RecordingDeckRepository(deck(listOf(StudyCard(1L, "hello", "")), "en", "en")),
                audioGenerator,
            )(1L) { _, _ -> }
        }.exceptionOrNull()

        assertTrue(error is SpeechAudioCacheWriteException)
    }

    private fun deck(
        cards: List<StudyCard>,
        frontLanguageCode: String? = "it",
        backLanguageCode: String? = "en",
    ) = StudyDeck(
        id = 1L,
        name = "Italian",
        frontLanguageCode = frontLanguageCode,
        backLanguageCode = backLanguageCode,
        cards = cards,
        settings = DeckPlaybackSettings(),
    )

    private class RecordingDeckRepository(private val deck: StudyDeck?) : DeckRepository {
        override fun observeLibrary(): Flow<List<com.gimpel.fari.core.domain.model.DeckSummary>> = emptyFlow()
        override suspend fun getStudyDeck(deckId: Long) = deck?.takeIf { it.id == deckId }
        override suspend fun saveImportedDecks(decks: List<com.gimpel.fari.core.domain.model.ImportDeck>) = Unit
        override suspend fun saveNewDeck(deck: com.gimpel.fari.core.domain.model.ImportDeck) = deck.name
        override suspend fun updateDeckPlaybackSettings(
            deckId: Long,
            settings: DeckPlaybackSettings,
        ) = Unit
    }

    private class RecordingSpeechAudioGenerator(
        cached: Set<Pair<String, String>> = emptySet(),
        private val cacheGeneratedAudio: Boolean = true,
    ) : SpeechAudioGenerator {
        private val cached = cached.toMutableSet()
        val checked = mutableListOf<Pair<String, String>>()
        val generated = mutableListOf<Pair<String, String>>()

        override suspend fun hasAudio(text: String, languageCode: String): Boolean {
            checked += text to languageCode
            return text to languageCode in cached
        }

        override suspend fun generate(text: String, languageCode: String) {
            generated += text to languageCode
            if (cacheGeneratedAudio) cached += text to languageCode
        }
    }
}
