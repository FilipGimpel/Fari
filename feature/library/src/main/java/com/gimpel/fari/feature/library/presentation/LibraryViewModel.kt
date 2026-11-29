package com.gimpel.fari.feature.library.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.feature.library.domain.UpdateDeckPlaybackSettingsUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
)

sealed interface LibraryAction {
    data object Retry : LibraryAction
    data class OpenDeckSettings(val deckId: Long) : LibraryAction
    data object DismissDeckSettings : LibraryAction
    data class SaveDeckSettings(val deckId: Long, val settings: DeckPlaybackSettings) : LibraryAction
}

class LibraryViewModel(
    private val repository: DeckRepository,
    private val updateDeckPlaybackSettings: UpdateDeckPlaybackSettingsUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()
    private var observeJob: Job? = null

    init {
        observeLibrary()
    }

    fun onAction(action: LibraryAction) {
        when (action) {
            LibraryAction.Retry -> observeLibrary()
            is LibraryAction.OpenDeckSettings -> _uiState.update { it.copy(editingDeckId = action.deckId) }
            LibraryAction.DismissDeckSettings -> _uiState.update { it.copy(editingDeckId = null) }
            is LibraryAction.SaveDeckSettings -> saveDeckSettings(action.deckId, action.settings)
        }
    }

    private fun saveDeckSettings(deckId: Long, settings: DeckPlaybackSettings) {
        viewModelScope.launch {
            try {
                updateDeckPlaybackSettings(deckId, settings)
                _uiState.update { it.copy(errorMessage = null) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(errorMessage = error.message ?: "Deck settings could not be saved.")
                }
            }
        }
    }

    private fun observeLibrary() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            _uiState.value = LibraryUiState(isLoading = true)
            try {
                repository.observeLibrary().collect { decks ->
                    _uiState.update { it.copy(isLoading = false, decks = decks, errorMessage = null) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.value = LibraryUiState(isLoading = false, errorMessage = error.message ?: "The library could not be loaded.")
            }
        }
    }
}
