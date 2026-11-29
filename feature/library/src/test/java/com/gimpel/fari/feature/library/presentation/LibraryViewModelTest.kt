package com.gimpel.fari.feature.library.presentation

import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.repository.DeckRepository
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
        val viewModel = LibraryViewModel(FakeDeckRepository(library))
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(emptyList<DeckSummary>(), viewModel.uiState.value.decks)

        library.value = listOf(DeckSummary("Italian", 12))
        advanceUntilIdle()

        assertEquals(listOf(DeckSummary("Italian", 12)), viewModel.uiState.value.decks)
    }

    private class FakeDeckRepository(private val library: Flow<List<DeckSummary>>) : DeckRepository {
        override fun observeLibrary(): Flow<List<DeckSummary>> = library
        override suspend fun getStudyDeck(deckId: Long) = null
        override suspend fun saveImportedDecks(decks: List<ImportDeck>) = Unit
    }
}
