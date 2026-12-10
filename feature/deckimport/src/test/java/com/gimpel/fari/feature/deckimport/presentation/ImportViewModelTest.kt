package com.gimpel.fari.feature.deckimport.presentation

import androidx.lifecycle.SavedStateHandle
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.feature.deckimport.domain.AnkiExportParser
import com.gimpel.fari.feature.deckimport.domain.AnkiExportSource
import com.gimpel.fari.feature.deckimport.domain.ConfirmDeckImportUseCase
import com.gimpel.fari.feature.deckimport.domain.DetectLanguageUseCase
import com.gimpel.fari.feature.deckimport.domain.GetAvailableLanguagesUseCase
import com.gimpel.fari.feature.deckimport.domain.PrepareAnkiImportUseCase
import com.gimpel.fari.feature.deckimport.domain.TextLanguageIdentifier
import com.gimpel.fari.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ImportViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `selection remains pending and only selected filtered notes are saved on confirmation`() = runTest(mainDispatcherRule.dispatcher) {
        val deck = ImportDeck(
            "Italian",
            listOf(
                ImportNote(listOf("ciao", "hello"), setOf("basic"), "Basic", "1"),
                ImportNote(listOf("arrivederci", "goodbye"), setOf("hard"), "Basic", "2"),
            ),
        )
        val repository = RecordingDeckRepository()
        val parser = object : AnkiExportParser {
            override fun parse(text: String) = listOf(deck)
        }
        val source = object : AnkiExportSource {
            override suspend fun read(location: com.gimpel.fari.core.domain.model.ImportFileLocation) = "export text"
        }
        val prepare = PrepareAnkiImportUseCase(source, parser, UnconfinedTestDispatcher(testScheduler))
        val viewModel = ImportViewModel(
            prepare,
            ConfirmDeckImportUseCase(repository),
            GetAvailableLanguagesUseCase(),
            DetectLanguageUseCase(object : TextLanguageIdentifier {
                override suspend fun identify(text: String) = null
            }),
            SavedStateHandle(),
        )

        viewModel.onAction(ImportAction.FileSelected("content://export.txt"))
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.selectedCount)
        assertEquals(emptyList<ImportDeck>(), repository.saved)

        viewModel.onAction(ImportAction.SetTagExcluded("Italian", "hard", true))
        viewModel.onAction(ImportAction.SetDeckLanguage("Italian", LanguageSide.FRONT, "en"))
        viewModel.onAction(ImportAction.SetDeckLanguage("Italian", LanguageSide.BACK, "en"))
        assertEquals(1, viewModel.uiState.value.selectedCount)
        viewModel.onAction(ImportAction.ConfirmImport)
        advanceUntilIdle()

        assertEquals(listOf("ciao"), repository.saved.single().notes.map { it.fields.first() })
        assertEquals(ImportEffect.ImportCompleted, viewModel.effects.first())
    }

    private class RecordingDeckRepository : DeckRepository {
        var saved: List<ImportDeck> = emptyList()
        override fun observeLibrary(): Flow<List<DeckSummary>> = emptyFlow()
        override suspend fun getStudyDeck(deckId: Long) = null
        override suspend fun saveNewDeck(deck: ImportDeck): String = error("Unexpected new deck save")

        override suspend fun saveImportedDecks(decks: List<ImportDeck>) { saved = decks }
        override suspend fun updateDeckPlaybackSettings(deckId: Long, settings: com.gimpel.fari.core.domain.model.DeckPlaybackSettings) = Unit
    }
}
