package com.gimpel.fari.feature.library.presentation

import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.CardOrder
import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.SideOrder
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.feature.library.domain.UpdateDeckPlaybackSettingsUseCase
import com.gimpel.fari.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `exposes library updates as immutable screen state`() = runTest(mainDispatcherRule.dispatcher) {
        val library = MutableStateFlow<List<DeckSummary>>(emptyList())
        val repository = FakeDeckRepository(library)
        val viewModel = LibraryViewModel(repository, UpdateDeckPlaybackSettingsUseCase(repository))
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(emptyList<DeckSummary>(), viewModel.uiState.value.decks)

        library.value = listOf(DeckSummary("Italian", 12))
        advanceUntilIdle()

        assertEquals(listOf(DeckSummary("Italian", 12)), viewModel.uiState.value.decks)
    }

    @Test
    fun `opening settings selects deck`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeDeckRepository(MutableStateFlow(listOf(DeckSummary("Italian", 12, id = 7L))))
        val viewModel = LibraryViewModel(repository, UpdateDeckPlaybackSettingsUseCase(repository))
        advanceUntilIdle()

        viewModel.onAction(LibraryAction.OpenDeckSettings(7L))

        assertEquals(7L, viewModel.uiState.value.editingDeckId)
    }

    @Test
    fun `saving settings persists selected deck settings`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeDeckRepository(MutableStateFlow(listOf(DeckSummary("Italian", 12, id = 7L))))
        val viewModel = LibraryViewModel(repository, UpdateDeckPlaybackSettingsUseCase(repository))
        val settings = DeckPlaybackSettings(cardOrder = CardOrder.SHUFFLED, sideOrder = SideOrder.BACK_THEN_FRONT, autoPlay = true)
        advanceUntilIdle()

        viewModel.onAction(LibraryAction.SaveDeckSettings(7L, settings))
        advanceUntilIdle()

        assertEquals(7L, repository.savedDeckId)
        assertEquals(settings, repository.savedSettings)
        assertEquals(settings, viewModel.uiState.value.decks.single().settings)
    }

    @Test
    fun `dismissing settings clears selected deck`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeDeckRepository(MutableStateFlow(listOf(DeckSummary("Italian", 12, id = 7L))))
        val viewModel = LibraryViewModel(repository, UpdateDeckPlaybackSettingsUseCase(repository))
        advanceUntilIdle()
        viewModel.onAction(LibraryAction.OpenDeckSettings(7L))

        viewModel.onAction(LibraryAction.DismissDeckSettings)

        assertEquals(null, viewModel.uiState.value.editingDeckId)
    }

    private class FakeDeckRepository(private val library: Flow<List<DeckSummary>>) : DeckRepository {
        var savedDeckId: Long? = null
        var savedSettings: DeckPlaybackSettings? = null
        override fun observeLibrary(): Flow<List<DeckSummary>> = library
        override suspend fun getStudyDeck(deckId: Long) = null
        override suspend fun saveImportedDecks(decks: List<ImportDeck>) = Unit
        override suspend fun updateDeckPlaybackSettings(deckId: Long, settings: DeckPlaybackSettings) {
            savedDeckId = deckId
            savedSettings = settings
            (library as? MutableStateFlow<List<DeckSummary>>)?.let { state ->
                state.value = state.value.map { deck -> if (deck.id == deckId) deck.copy(settings = settings) else deck }
            }
        }
    }
}
