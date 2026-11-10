package com.gimpel.fari.feature.library.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.repository.DeckRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LibraryUiState(
    val isLoading: Boolean = true,
    val decks: List<DeckSummary> = emptyList(),
    val errorMessage: String? = null,
)

sealed interface LibraryAction {
    data object Retry : LibraryAction
}

class LibraryViewModel(private val repository: DeckRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()
    private var observeJob: Job? = null

    init {
        observeLibrary()
    }

    fun onAction(action: LibraryAction) {
        when (action) {
            LibraryAction.Retry -> observeLibrary()
        }
    }

    private fun observeLibrary() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            _uiState.value = LibraryUiState(isLoading = true)
            try {
                repository.observeLibrary().collect { decks ->
                    _uiState.value = LibraryUiState(isLoading = false, decks = decks)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.value = LibraryUiState(isLoading = false, errorMessage = error.message ?: "The library could not be loaded.")
            }
        }
    }
}
