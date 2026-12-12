package com.gimpel.fari.feature.library.presentation

import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.CardOrder
import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.SideOrder
import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import com.gimpel.fari.core.domain.model.TtsModelStatus
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.core.domain.repository.TtsModelRepository
import com.gimpel.fari.core.domain.usecase.DownloadTtsModelUseCase
import com.gimpel.fari.core.domain.usecase.ObserveTtsModelStatusUseCase
import com.gimpel.fari.feature.library.domain.UpdateDeckPlaybackSettingsUseCase
import com.gimpel.fari.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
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
        val viewModel = createViewModel(repository)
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
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(LibraryAction.OpenDeckSettings(7L))

        assertEquals(7L, viewModel.uiState.value.editingDeckId)
    }

    @Test
    fun `saving settings persists selected deck settings`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeDeckRepository(MutableStateFlow(listOf(DeckSummary("Italian", 12, id = 7L))))
        val viewModel = createViewModel(repository)
        val settings = DeckPlaybackSettings(cardOrder = CardOrder.SHUFFLED, sideOrder = SideOrder.BACK_THEN_FRONT, autoPlay = true)
        advanceUntilIdle()

        viewModel.onAction(LibraryAction.SaveDeckSettings(7L, settings))
        advanceUntilIdle()

        assertEquals(7L, repository.savedDeckId)
        assertEquals(settings, repository.savedSettings)
        assertEquals(settings, viewModel.uiState.value.decks.single().settings)
    }

    @Test
    fun `queued edits persist in order and stale library values do not replace latest edit`() = runTest(mainDispatcherRule.dispatcher) {
        val initialDeck = DeckSummary("Italian", 12, id = 7L)
        val library = MutableStateFlow(listOf(initialDeck))
        val repository = GatedDeckRepository(library)
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        val first = DeckPlaybackSettings(autoPlay = true)
        val latest = first.copy(sidePauseMillis = 3_500L)

        viewModel.onAction(LibraryAction.SaveDeckSettings(7L, first))
        runCurrent()
        viewModel.onAction(LibraryAction.SaveDeckSettings(7L, latest))
        library.value = listOf(initialDeck.copy(settings = first))
        runCurrent()

        assertEquals(latest, viewModel.uiState.value.decks.single().settings)
        assertEquals(listOf(first), repository.startedSettings)

        repository.allowFirstWrite.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(first, latest), repository.savedSettings)
        assertEquals(latest, viewModel.uiState.value.decks.single().settings)
    }

    @Test
    fun `dismissing settings clears selected deck`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeDeckRepository(MutableStateFlow(listOf(DeckSummary("Italian", 12, id = 7L))))
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        viewModel.onAction(LibraryAction.OpenDeckSettings(7L))

        viewModel.onAction(LibraryAction.DismissDeckSettings)

        assertEquals(null, viewModel.uiState.value.editingDeckId)
    }

    private fun createViewModel(repository: DeckRepository): LibraryViewModel {
        val ttsModelRepository = FakeTtsModelRepository()
        return LibraryViewModel(
            repository,
            UpdateDeckPlaybackSettingsUseCase(repository),
            ObserveTtsModelStatusUseCase(ttsModelRepository),
            DownloadTtsModelUseCase(ttsModelRepository),
            CoroutineScope(mainDispatcherRule.dispatcher),
        )
    }

    private class FakeTtsModelRepository : TtsModelRepository {
        override val status = MutableStateFlow<TtsModelStatus>(TtsModelStatus.Ready)
        override suspend fun download(policy: TtsModelDownloadPolicy) = Unit
    }

    private class FakeDeckRepository(private val library: Flow<List<DeckSummary>>) : DeckRepository {
        var savedDeckId: Long? = null
        var savedSettings: DeckPlaybackSettings? = null
        override fun observeLibrary(): Flow<List<DeckSummary>> = library
        override suspend fun getStudyDeck(deckId: Long) = null
        override suspend fun saveNewDeck(deck: ImportDeck): String = error("Unexpected new deck save")

        override suspend fun saveImportedDecks(decks: List<ImportDeck>) = Unit
        override suspend fun updateDeckPlaybackSettings(deckId: Long, settings: DeckPlaybackSettings) {
            savedDeckId = deckId
            savedSettings = settings
            (library as? MutableStateFlow<List<DeckSummary>>)?.let { state ->
                state.value = state.value.map { deck -> if (deck.id == deckId) deck.copy(settings = settings) else deck }
            }
        }
    }

    private class GatedDeckRepository(private val library: MutableStateFlow<List<DeckSummary>>) : DeckRepository {
        val startedSettings = mutableListOf<DeckPlaybackSettings>()
        val savedSettings = mutableListOf<DeckPlaybackSettings>()
        val allowFirstWrite = CompletableDeferred<Unit>()
        override fun observeLibrary(): Flow<List<DeckSummary>> = library
        override suspend fun getStudyDeck(deckId: Long) = null
        override suspend fun saveNewDeck(deck: ImportDeck): String = error("Unexpected new deck save")

        override suspend fun saveImportedDecks(decks: List<ImportDeck>) = Unit
        override suspend fun updateDeckPlaybackSettings(deckId: Long, settings: DeckPlaybackSettings) {
            startedSettings += settings
            if (startedSettings.size == 1) allowFirstWrite.await()
            savedSettings += settings
            library.value = library.value.map { deck -> if (deck.id == deckId) deck.copy(settings = settings) else deck }
        }
    }
}
