package com.gimpel.fari.feature.deckimport.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gimpel.fari.core.domain.model.DeckImportSelection
import com.gimpel.fari.core.domain.model.ImportFileLocation
import com.gimpel.fari.feature.deckimport.domain.ConfirmDeckImport
import com.gimpel.fari.feature.deckimport.domain.PrepareAnkiImport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImportUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val decks: List<DeckImportSelection> = emptyList(),
    val showCancelConfirmation: Boolean = false,
    val editingTagRulesFor: String? = null,
    val errorMessage: String? = null,
) {
    val enabledDeckCount: Int get() = decks.count { it.enabled }
    val totalCount: Int get() = decks.sumOf { it.deck.notes.size }
    val selectedCount: Int get() = decks.filter { it.enabled }.sumOf { it.selectedNotes.size }
    val skippedCount: Int get() = totalCount - selectedCount
}

sealed interface ImportAction {
    data object ChooseFile : ImportAction
    data class FileSelected(val location: String) : ImportAction
    data object PickerCancelled : ImportAction
    data class SetDeckEnabled(val deckName: String, val enabled: Boolean) : ImportAction
    data class SetTagExcluded(val deckName: String, val tag: String, val excluded: Boolean) : ImportAction
    data class EditTagRules(val deckName: String?) : ImportAction
    data object RequestCancel : ImportAction
    data object DismissCancel : ImportAction
    data object ConfirmCancel : ImportAction
    data object ConfirmImport : ImportAction
    data object DismissError : ImportAction
}

sealed interface ImportEffect {
    data object OpenFilePicker : ImportEffect
    data object NavigateBack : ImportEffect
}

class ImportViewModel(
    private val prepareAnkiImport: PrepareAnkiImport,
    private val confirmDeckImport: ConfirmDeckImport,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ImportUiState())
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    private val effectChannel = Channel<ImportEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()
    private var hasRequestedInitialPicker = false

    fun onScreenStarted() {
        if (hasRequestedInitialPicker) return
        hasRequestedInitialPicker = true
        emitEffect(ImportEffect.OpenFilePicker)
    }

    fun onAction(action: ImportAction) {
        when (action) {
            ImportAction.ChooseFile -> emitEffect(ImportEffect.OpenFilePicker)
            is ImportAction.FileSelected -> loadFile(action.location)
            ImportAction.PickerCancelled -> {
                _uiState.value = ImportUiState()
                emitEffect(ImportEffect.NavigateBack)
            }
            is ImportAction.SetDeckEnabled -> updateDeck(action.deckName) { it.copy(enabled = action.enabled) }
            is ImportAction.SetTagExcluded -> updateDeck(action.deckName) { selection ->
                val tags = if (action.excluded) selection.excludedTags + action.tag else selection.excludedTags - action.tag
                selection.copy(excludedTags = tags)
            }
            is ImportAction.EditTagRules -> _uiState.update { it.copy(editingTagRulesFor = action.deckName) }
            ImportAction.RequestCancel -> _uiState.update { it.copy(showCancelConfirmation = true) }
            ImportAction.DismissCancel -> _uiState.update { it.copy(showCancelConfirmation = false) }
            ImportAction.ConfirmCancel -> {
                _uiState.value = ImportUiState()
                emitEffect(ImportEffect.OpenFilePicker)
            }
            ImportAction.ConfirmImport -> saveSelection()
            ImportAction.DismissError -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun loadFile(location: String) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val decks = prepareAnkiImport(ImportFileLocation(location))
                _uiState.value = ImportUiState(decks = decks.map(::DeckImportSelection))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = error.message ?: "The selected file could not be read.")
                }
            }
        }
    }

    private fun saveSelection() {
        val selection = _uiState.value.decks
        if (selection.none { it.enabled && it.selectedNotes.isNotEmpty() }) return
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                confirmDeckImport(selection)
                _uiState.value = ImportUiState()
                emitEffect(ImportEffect.NavigateBack)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = error.message ?: "The selected decks could not be imported.")
                }
            }
        }
    }

    private fun updateDeck(deckName: String, transform: (DeckImportSelection) -> DeckImportSelection) {
        _uiState.update { state ->
            state.copy(decks = state.decks.map { selection ->
                if (selection.deck.name == deckName) transform(selection) else selection
            })
        }
    }

    private fun emitEffect(effect: ImportEffect) {
        viewModelScope.launch { effectChannel.send(effect) }
    }
}
