package com.gimpel.fari.feature.library.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.TtsGenerationQueueState
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.core.domain.repository.TtsGenerationRepository
import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import com.gimpel.fari.core.domain.model.TtsModelStatus
import com.gimpel.fari.core.domain.usecase.DownloadTtsModelUseCase
import com.gimpel.fari.core.domain.usecase.ObserveTtsModelStatusUseCase
import com.gimpel.fari.feature.library.domain.UpdateDeckPlaybackSettingsUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val isLoading: Boolean = true,
    val decks: List<DeckSummary> = emptyList(),
    val errorMessage: String? = null,
    val editingDeckId: Long? = null,
    val ttsGenerationQueue: TtsGenerationQueueState = TtsGenerationQueueState(),
    val ttsModelStatus: TtsModelStatus = TtsModelStatus.Ready,
)

sealed interface LibraryAction {
    data object Retry : LibraryAction
    data class OpenDeckSettings(val deckId: Long) : LibraryAction
    data object DismissDeckSettings : LibraryAction
    data class SaveDeckSettings(val deckId: Long, val settings: DeckPlaybackSettings) : LibraryAction
    data class GenerateAudio(val deckId: Long) : LibraryAction
    data class MoveQueuedDeckToTop(val deckId: Long) : LibraryAction
    data class RemoveQueuedDeck(val deckId: Long) : LibraryAction
    data object PauseGeneration : LibraryAction
    data object StopGeneration : LibraryAction
    data class ResumeGeneration(val deckId: Long) : LibraryAction
    data class DownloadTtsModel(val policy: TtsModelDownloadPolicy) : LibraryAction
}

class LibraryViewModel(
    private val repository: DeckRepository,
    private val updateDeckPlaybackSettings: UpdateDeckPlaybackSettingsUseCase,
    private val ttsGenerationRepository: TtsGenerationRepository,
    private val observeModelStatus: ObserveTtsModelStatusUseCase,
    private val downloadModel: DownloadTtsModelUseCase,
    private val applicationScope: CoroutineScope,
) : ViewModel() {
    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()
    private var observeJob: Job? = null
    private val pendingSettings = mutableMapOf<Long, DeckPlaybackSettings>()
    private val settingsSaveJobs = mutableMapOf<Long, Job>()
    private val persistedSettings = mutableMapOf<Long, DeckPlaybackSettings>()
    private var observeGenerationJob: Job? = null

    init {
        observeLibrary()
        observeGenerationQueue()
        observeTtsModelStatus()
    }

    fun onAction(action: LibraryAction) {
        when (action) {
            LibraryAction.Retry -> observeLibrary()
            is LibraryAction.OpenDeckSettings -> _uiState.update { it.copy(editingDeckId = action.deckId) }
            LibraryAction.DismissDeckSettings -> _uiState.update { it.copy(editingDeckId = null) }
            is LibraryAction.SaveDeckSettings -> saveDeckSettings(action.deckId, action.settings)
            is LibraryAction.GenerateAudio -> updateGenerationQueue { ttsGenerationRepository.enqueueDeck(action.deckId) }
            is LibraryAction.MoveQueuedDeckToTop -> updateGenerationQueue { ttsGenerationRepository.enqueueDeck(action.deckId) }
            is LibraryAction.RemoveQueuedDeck -> updateGenerationQueue { ttsGenerationRepository.removeFromQueue(action.deckId) }
            LibraryAction.PauseGeneration -> updateGenerationQueue { ttsGenerationRepository.pause() }
            LibraryAction.StopGeneration -> updateGenerationQueue { ttsGenerationRepository.stop() }
            is LibraryAction.ResumeGeneration -> updateGenerationQueue { ttsGenerationRepository.resume(action.deckId) }
            is LibraryAction.DownloadTtsModel -> requestTtsModelDownload(action.policy)
        }
    }

    private fun observeTtsModelStatus() {
        viewModelScope.launch {
            observeModelStatus().collect { status ->
                _uiState.update { it.copy(ttsModelStatus = status) }
            }
        }
    }

    private fun requestTtsModelDownload(policy: TtsModelDownloadPolicy) {
        applicationScope.launch {
            try {
                downloadModel(policy)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Scheduling failures are shown through the model status flow.
            }
        }
    }

    private fun observeGenerationQueue() {
        observeGenerationJob?.cancel()
        observeGenerationJob = viewModelScope.launch {
            ttsGenerationRepository.queueState.collect { queue ->
                _uiState.update { it.copy(ttsGenerationQueue = queue) }
            }
        }
    }

    private fun updateGenerationQueue(update: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                update()
                _uiState.update { it.copy(errorMessage = null) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(errorMessage = error.message ?: "Audio generation could not be updated.") }
            }
        }
    }

    private fun saveDeckSettings(deckId: Long, settings: DeckPlaybackSettings) {
        pendingSettings[deckId] = settings
        _uiState.update { state ->
            state.copy(
                decks = state.decks.map { deck -> if (deck.id == deckId) deck.copy(settings = settings) else deck },
                errorMessage = null,
            )
        }
        if (settingsSaveJobs[deckId]?.isActive == true) return

        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            while (true) {
                val nextSettings = pendingSettings[deckId] ?: break
                try {
                    updateDeckPlaybackSettings(deckId, nextSettings)
                    if (pendingSettings[deckId] == nextSettings) pendingSettings.remove(deckId)
                    _uiState.update { it.copy(errorMessage = null) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (pendingSettings[deckId] == nextSettings) {
                        pendingSettings.remove(deckId)
                        val savedSettings = persistedSettings[deckId]
                        _uiState.update { state ->
                            state.copy(
                                decks = if (savedSettings == null) state.decks else state.decks.map { deck ->
                                    if (deck.id == deckId) deck.copy(settings = savedSettings) else deck
                                },
                                errorMessage = error.message ?: "Deck settings could not be saved.",
                            )
                        }
                    }
                }
            }
            if (settingsSaveJobs[deckId] === currentCoroutineContext()[Job]) settingsSaveJobs.remove(deckId)
        }
        settingsSaveJobs[deckId] = job
        job.start()
    }

    private fun observeLibrary() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = true, decks = emptyList(), errorMessage = null, editingDeckId = null)
            }
            try {
                repository.observeLibrary().collect { decks ->
                    decks.forEach { persistedSettings[it.id] = it.settings }
                    val visibleDecks = decks.map { deck ->
                        pendingSettings[deck.id]?.let { settings -> deck.copy(settings = settings) } ?: deck
                    }
                    _uiState.update { it.copy(isLoading = false, decks = visibleDecks, errorMessage = null) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        decks = emptyList(),
                        errorMessage = error.message ?: "The library could not be loaded.",
                    )
                }
            }
        }
    }
}
