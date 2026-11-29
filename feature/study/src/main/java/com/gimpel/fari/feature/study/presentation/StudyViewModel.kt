package com.gimpel.fari.feature.study.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gimpel.fari.core.domain.model.StudyCard
import com.gimpel.fari.core.domain.model.StudyDeck
import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages
import com.gimpel.fari.feature.study.domain.DownloadTtsModelUseCase
import com.gimpel.fari.feature.study.domain.GetStudyDeckUseCase
import com.gimpel.fari.feature.study.domain.ObserveTtsModelStatusUseCase
import com.gimpel.fari.feature.study.domain.SpeakStudyTextUseCase
import com.gimpel.fari.feature.study.domain.TtsModelStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StudyUiState(
    val isLoading: Boolean = true,
    val deck: StudyDeck? = null,
    val cardIndex: Int = 0,
    val isBackVisible: Boolean = false,
    val modelStatus: TtsModelStatus = TtsModelStatus.Missing,
    val isSpeaking: Boolean = false,
    val errorMessage: String? = null,
) {
    val currentCard: StudyCard? get() = deck?.cards?.getOrNull(cardIndex)
}

sealed interface StudyAction {
    data object RevealBack : StudyAction
    data object NextCard : StudyAction
    data object PreviousCard : StudyAction
    data object Replay : StudyAction
    data object StopSpeech : StudyAction
    data object DownloadModel : StudyAction
}

class StudyViewModel(
    private val deckId: Long,
    private val getStudyDeck: GetStudyDeckUseCase,
    private val observeModelStatus: ObserveTtsModelStatusUseCase,
    private val downloadModel: DownloadTtsModelUseCase,
    private val speakText: SpeakStudyTextUseCase,
) : ViewModel() {
    private val mutableState = MutableStateFlow(StudyUiState())
    val uiState: StateFlow<StudyUiState> = mutableState.asStateFlow()
    private var loadJob: Job? = null
    private var speechJob: Job? = null
    private var speechGeneration = 0L

    init {
        viewModelScope.launch {
            observeModelStatus().collect { status ->
                mutableState.update { it.copy(modelStatus = status) }
                if (status is TtsModelStatus.Ready && mutableState.value.currentCard != null) {
                    speakCurrentSide(force = false)
                }
            }
        }
        loadDeck()
    }

    fun onAction(action: StudyAction) {
        when (action) {
            StudyAction.RevealBack -> {
                val card = mutableState.value.currentCard ?: return
                stopSpeech()
                if (card.backText.isBlank()) {
                    mutableState.update { it.copy(isBackVisible = true, errorMessage = "This card has no back text.") }
                } else {
                    mutableState.update { it.copy(isBackVisible = true, errorMessage = null) }
                    speakCurrentSide(force = true)
                }
            }
            StudyAction.NextCard -> moveCard(1)
            StudyAction.PreviousCard -> moveCard(-1)
            StudyAction.Replay -> {
                stopSpeech()
                speakCurrentSide(force = true)
            }
            StudyAction.StopSpeech -> stopSpeech()
            StudyAction.DownloadModel -> downloadVoiceModel()
        }
    }

    private fun loadDeck() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                val deck = getStudyDeck(deckId)
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        deck = deck,
                        cardIndex = 0,
                        isBackVisible = false,
                        errorMessage = when {
                            deck == null -> "This deck could not be found."
                            deck.cards.isEmpty() -> "This deck has no cards to study."
                            else -> null
                        },
                    )
                }
                if (deck?.cards?.isNotEmpty() == true && mutableState.value.modelStatus is TtsModelStatus.Ready) {
                    speakCurrentSide(force = false)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(isLoading = false, errorMessage = error.message ?: "The deck could not be loaded.")
                }
            }
        }
    }

    private fun moveCard(delta: Int) {
        val state = mutableState.value
        val cardCount = state.deck?.cards?.size ?: return
        if (cardCount == 0) return
        val newIndex = (state.cardIndex + delta).coerceIn(0, cardCount - 1)
        if (newIndex == state.cardIndex) return
        stopSpeech()
        mutableState.update { it.copy(cardIndex = newIndex, isBackVisible = false, isSpeaking = false, errorMessage = null) }
        speakCurrentSide(force = false)
    }

    private fun downloadVoiceModel() {
        if (mutableState.value.modelStatus is TtsModelStatus.Downloading ||
            mutableState.value.modelStatus is TtsModelStatus.Extracting
        ) return
        viewModelScope.launch {
            try {
                mutableState.update { it.copy(errorMessage = null) }
                downloadModel()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(errorMessage = error.message ?: "The voice model could not be downloaded.")
                }
            }
        }
    }

    private fun speakCurrentSide(force: Boolean) {
        val state = mutableState.value
        val card = state.currentCard ?: return
        if (state.modelStatus !is TtsModelStatus.Ready) return
        val languageCode = if (state.isBackVisible) state.deck?.backLanguageCode else state.deck?.frontLanguageCode
        val text = if (state.isBackVisible) card.backText else card.frontText
        if (text.isBlank()) return
        if (languageCode !in SUPPORTED_LANGUAGE_CODES) {
            mutableState.update {
                it.copy(
                    isSpeaking = false,
                    errorMessage = "Set this side to a supported language in the deck import settings to use Supertonic 3 speech.",
                )
            }
            return
        }
        if (!force && mutableState.value.isSpeaking) return
        val request = ++speechGeneration
        mutableState.update { it.copy(isSpeaking = true, errorMessage = null) }
        speechJob = viewModelScope.launch {
            try {
                speakText(text, languageCode!!)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (speechGeneration == request) {
                    mutableState.update {
                        it.copy(errorMessage = error.message ?: "Speech could not be played.")
                    }
                }
            } finally {
                if (speechGeneration == request) {
                    mutableState.update { it.copy(isSpeaking = false) }
                    speechJob = null
                }
            }
        }
    }

    private fun stopSpeech() {
        speechGeneration++
        speechJob?.cancel()
        speechJob = null
        speakText.stop()
        mutableState.update { it.copy(isSpeaking = false) }
    }

    override fun onCleared() {
        speechGeneration++
        speechJob?.cancel()
        speakText.release()
    }

    private companion object {
        val SUPPORTED_LANGUAGE_CODES = SupportedSpeechLanguages.codes
    }
}
