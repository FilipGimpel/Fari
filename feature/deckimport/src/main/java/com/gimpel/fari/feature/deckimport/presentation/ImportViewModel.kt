package com.gimpel.fari.feature.deckimport.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gimpel.fari.core.domain.model.DeckImportSelection
import com.gimpel.fari.core.domain.model.ImportFileLocation
import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages
import com.gimpel.fari.feature.deckimport.domain.ConfirmDeckImportUseCase
import com.gimpel.fari.feature.deckimport.domain.AvailableLanguage
import com.gimpel.fari.feature.deckimport.domain.DetectLanguageUseCase
import com.gimpel.fari.feature.deckimport.domain.GetAvailableLanguagesUseCase
import com.gimpel.fari.feature.deckimport.domain.PrepareAnkiImportUseCase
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
    val languageSuggestions: Map<String, DeckLanguageSuggestions> = emptyMap(),
    val showCancelConfirmation: Boolean = false,
    val editingTagRulesFor: String? = null,
    val editingLanguageFor: LanguageSheetTarget? = null,
    val availableLanguages: List<AvailableLanguage> = emptyList(),
    val errorMessage: String? = null,
) {
    val enabledDeckCount: Int get() = decks.count { it.enabled }
    val totalCount: Int get() = decks.sumOf { it.deck.notes.size }
    val selectedCount: Int get() = decks.filter { it.enabled }.sumOf { it.selectedNotes.size }
    val skippedCount: Int get() = totalCount - selectedCount
}

enum class LanguageSide { FRONT, BACK }

data class LanguageSheetTarget(val deckName: String, val side: LanguageSide)

data class DeckLanguageSuggestions(val frontCode: String?, val backCode: String?)

sealed interface ImportAction {
    data object ChooseFile : ImportAction
    data class FileSelected(val location: String) : ImportAction
    data object PickerCancelled : ImportAction
    data class SetDeckEnabled(val deckName: String, val enabled: Boolean) : ImportAction
    data class SetTagExcluded(val deckName: String, val tag: String, val excluded: Boolean) : ImportAction
    data class EditTagRules(val deckName: String?) : ImportAction
    data class EditLanguage(val deckName: String, val side: LanguageSide) : ImportAction
    data object DismissLanguageSheet : ImportAction
    data class SetDeckLanguage(val deckName: String, val side: LanguageSide, val languageCode: String?) : ImportAction
    data object RequestCancel : ImportAction
    data object DismissCancel : ImportAction
    data object ConfirmCancel : ImportAction
    data object ConfirmImport : ImportAction
    data object DismissError : ImportAction
}

sealed interface ImportEffect {
    data object OpenFilePicker : ImportEffect
    data object NavigateBack : ImportEffect
    data object ImportCompleted : ImportEffect
}

class ImportViewModel(
    private val prepareAnkiImport: PrepareAnkiImportUseCase,
    private val confirmDeckImport: ConfirmDeckImportUseCase,
    private val getAvailableLanguages: GetAvailableLanguagesUseCase,
    private val detectLanguage: DetectLanguageUseCase,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val availableLanguages = getAvailableLanguages()
    private var hasLaunchedPicker: Boolean
        get() = savedStateHandle[KEY_LAUNCHED_PICKER] ?: false
        set(value) { savedStateHandle[KEY_LAUNCHED_PICKER] = value }

    private val _uiState = MutableStateFlow(ImportUiState(availableLanguages = availableLanguages))
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    private val effectChannel = Channel<ImportEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    fun onScreenStarted() {
        if (hasLaunchedPicker) return
        hasLaunchedPicker = true
        emitEffect(ImportEffect.OpenFilePicker)
    }

    fun onAction(action: ImportAction) {
        when (action) {
            ImportAction.ChooseFile -> emitEffect(ImportEffect.OpenFilePicker)
            is ImportAction.FileSelected -> loadFile(action.location)
            ImportAction.PickerCancelled -> {
                _uiState.value = ImportUiState(availableLanguages = availableLanguages)
                emitEffect(ImportEffect.NavigateBack)
            }
            is ImportAction.SetDeckEnabled -> updateDeck(action.deckName) { it.copy(enabled = action.enabled) }
            is ImportAction.SetTagExcluded -> updateDeck(action.deckName) { selection ->
                val tags = if (action.excluded) selection.excludedTags + action.tag else selection.excludedTags - action.tag
                selection.copy(excludedTags = tags)
            }
            is ImportAction.EditTagRules -> _uiState.update { it.copy(editingTagRulesFor = action.deckName) }
            is ImportAction.EditLanguage -> _uiState.update { it.copy(editingLanguageFor = LanguageSheetTarget(action.deckName, action.side)) }
            ImportAction.DismissLanguageSheet -> _uiState.update { it.copy(editingLanguageFor = null) }
            is ImportAction.SetDeckLanguage -> {
                updateDeck(action.deckName) { selection ->
                    when (action.side) {
                        LanguageSide.FRONT -> selection.copy(frontLanguageCode = action.languageCode)
                        LanguageSide.BACK -> selection.copy(backLanguageCode = action.languageCode)
                    }
                }
                _uiState.update { it.copy(editingLanguageFor = null) }
            }
            ImportAction.RequestCancel -> _uiState.update { it.copy(showCancelConfirmation = true) }
            ImportAction.DismissCancel -> _uiState.update { it.copy(showCancelConfirmation = false) }
            ImportAction.ConfirmCancel -> {
                _uiState.value = ImportUiState(availableLanguages = availableLanguages)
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
                val languageSuggestions = decks.associate { deck ->
                    deck.name to DeckLanguageSuggestions(
                        frontCode = detectLanguageSafely(deck.notes.mapNotNull { it.fields.getOrNull(0) }),
                        backCode = detectLanguageSafely(deck.notes.mapNotNull { it.fields.getOrNull(1) }),
                    )
                }
                _uiState.value = ImportUiState(
                    decks = decks.map { deck ->
                        val languages = languageSuggestions[deck.name]
                        DeckImportSelection(
                            deck = deck,
                            frontLanguageCode = languages?.frontCode,
                            backLanguageCode = languages?.backCode,
                        )
                    },
                    languageSuggestions = languageSuggestions,
                    availableLanguages = availableLanguages,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = error.message ?: "The selected file could not be read.")
                }
            }
        }
    }

    private suspend fun detectLanguageSafely(samples: List<String>): String? {
        val text = samples.filter(String::isNotBlank).take(30).joinToString(" ")
        if (text.isBlank()) return null
        return try {
            detectLanguage(text)?.takeIf { code -> availableLanguages.any { it.code == code } }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private fun saveSelection() {
        val selection = _uiState.value.decks
        if (selection.none { it.enabled && it.selectedNotes.isNotEmpty() }) return
        val unconfiguredDeck = selection.firstOrNull { deckSelection ->
            if (!deckSelection.enabled || deckSelection.selectedNotes.isEmpty()) return@firstOrNull false
            val notes = deckSelection.selectedNotes
            val hasFrontText = notes.any { it.fields.getOrNull(0).orEmpty().isNotBlank() }
            val hasBackText = notes.any { it.fields.getOrNull(1).orEmpty().isNotBlank() }
            (hasFrontText && deckSelection.frontLanguageCode !in SUPPORTED_SPEECH_LANGUAGES) ||
                (hasBackText && deckSelection.backLanguageCode !in SUPPORTED_SPEECH_LANGUAGES)
        }
        if (unconfiguredDeck != null) {
            _uiState.update {
                it.copy(
                    errorMessage = "Choose a supported language for each non-empty side of ${unconfiguredDeck.deck.name} before importing.",
                )
            }
            return
        }
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                confirmDeckImport(selection)
                _uiState.value = ImportUiState(availableLanguages = availableLanguages)
                emitEffect(ImportEffect.ImportCompleted)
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

    private companion object {
        const val KEY_LAUNCHED_PICKER = "launched_picker"
        val SUPPORTED_SPEECH_LANGUAGES = SupportedSpeechLanguages.codes
    }
}
