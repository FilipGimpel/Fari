package com.gimpel.fari.feature.study.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gimpel.fari.core.domain.model.StudyCard
import com.gimpel.fari.core.domain.model.StudyDeck
import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages
import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import com.gimpel.fari.core.domain.model.TtsModelStatus
import com.gimpel.fari.feature.study.domain.CreateStudySessionUseCase
import com.gimpel.fari.core.domain.usecase.DownloadTtsModelUseCase
import com.gimpel.fari.feature.study.domain.GetStudyDeckUseCase
import com.gimpel.fari.core.domain.usecase.ObserveTtsModelStatusUseCase
import com.gimpel.fari.feature.study.domain.SpeakStudyTextUseCase
import com.gimpel.fari.feature.study.domain.StudySession
import com.gimpel.fari.feature.study.domain.StudySide
import com.gimpel.fari.feature.study.domain.StudyStep
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

data class StudyUiState(
    val isLoading: Boolean = true,
    val deck: StudyDeck? = null,
    val session: StudySession? = null,
    val currentStepIndex: Int = 0,
    val modelStatus: TtsModelStatus = TtsModelStatus.Missing,
    val isSpeaking: Boolean = false,
    val isAutoPlaying: Boolean = false,
    val errorMessage: String? = null,
) {
    val currentStep: StudyStep? get() = session?.steps?.getOrNull(currentStepIndex)
    val currentCard: StudyCard? get() = currentStep?.let { session?.cards?.getOrNull(it.cardIndex) }
    val isBackVisible: Boolean get() = currentStep?.side == StudySide.BACK
    val cardIndex: Int get() = currentStep?.cardIndex ?: 0
}

sealed interface StudyAction {
    data object NextStep : StudyAction
    data object PreviousStep : StudyAction
    data object Replay : StudyAction
    data object StopSpeech : StudyAction
    data object DownloadModel : StudyAction
    data object DownloadModelOverMobileData : StudyAction
}

class StudyViewModel(
    private val deckId: Long,
    private val getStudyDeck: GetStudyDeckUseCase,
    private val createStudySession: CreateStudySessionUseCase,
    private val observeModelStatus: ObserveTtsModelStatusUseCase,
    private val downloadModel: DownloadTtsModelUseCase,
    private val speakText: SpeakStudyTextUseCase,
) : ViewModel() {
    private val mutableState = MutableStateFlow(StudyUiState())
    val uiState: StateFlow<StudyUiState> = mutableState.asStateFlow()
    private var loadJob: Job? = null
    private var autoPlayJob: Job? = null
    private var speechJob: Job? = null
    private var speechGeneration = 0L
    private var autoPlaySuppressed = false
    private var autoPlayConsumed = false
    private var initialManualSpeechConsumed = false

    init {
        viewModelScope.launch {
            observeModelStatus().collect { status ->
                mutableState.update { it.copy(modelStatus = status) }
                if (status is TtsModelStatus.Ready) startAutoPlayIfReady()
            }
        }
        loadDeck()
    }

    fun onAction(action: StudyAction) {
        when (action) {
            StudyAction.NextStep -> moveStep(1)
            StudyAction.PreviousStep -> moveStep(-1)
            StudyAction.Replay -> {
                stopForManualAction()
                playCurrentStepManually()
            }
            StudyAction.StopSpeech -> {
                autoPlaySuppressed = true
                initialManualSpeechConsumed = true
                cancelAutoPlay()
                stopSpeech()
            }
            StudyAction.DownloadModel -> downloadVoiceModel(TtsModelDownloadPolicy.UnmeteredOnly)
            StudyAction.DownloadModelOverMobileData -> downloadVoiceModel(TtsModelDownloadPolicy.AnyConnectedNetwork)
        }
    }

    private fun loadDeck() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                val loadedDeck = getStudyDeck(deckId)
                if (loadedDeck == null) {
                    mutableState.update {
                        it.copy(isLoading = false, deck = null, session = null, errorMessage = "This deck could not be found.")
                    }
                    return@launch
                }
                val session = createStudySession(loadedDeck)
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        deck = loadedDeck.copy(cards = session.cards),
                        session = session,
                        currentStepIndex = 0,
                        errorMessage = if (session.steps.isEmpty()) "This deck has no cards to study." else null,
                    )
                }
                startAutoPlayIfReady()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(isLoading = false, errorMessage = error.message ?: "The deck could not be loaded.")
                }
            }
        }
    }

    private fun startAutoPlayIfReady() {
        val state = mutableState.value
        if (state.isLoading || state.modelStatus !is TtsModelStatus.Ready) return
        if (state.deck?.settings?.autoPlay != true) {
            speakInitialManualSideIfReady()
            return
        }
        if (state.session?.steps.isNullOrEmpty()) return
        if (autoPlaySuppressed || autoPlayConsumed || autoPlayJob?.isActive == true) return

        autoPlayConsumed = true
        val autoPlayCoroutine = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val runningJob = currentCoroutineContext()[Job]
            mutableState.update { it.copy(isAutoPlaying = true, errorMessage = null) }
            try {
                playSession()
            } finally {
                if (autoPlayJob === runningJob) {
                    autoPlayJob = null
                    mutableState.update { it.copy(isAutoPlaying = false, isSpeaking = false) }
                }
            }
        }
        autoPlayJob = autoPlayCoroutine
        autoPlayCoroutine.start()
    }

    private fun speakInitialManualSideIfReady() {
        if (initialManualSpeechConsumed || mutableState.value.session?.steps.isNullOrEmpty()) return
        initialManualSpeechConsumed = true
        playCurrentStepManually()
    }

    private suspend fun playSession() {
        val session = mutableState.value.session ?: return
        var previousSpokenStep: StudyStep? = null
        for (index in mutableState.value.currentStepIndex until session.steps.size) {
            if (!coroutineContext.isActive) return
            val step = session.steps[index]
            val text = textFor(step, session) ?: return
            if (text.isBlank()) {
                mutableState.update { it.copy(currentStepIndex = index) }
                continue
            }

            previousSpokenStep?.let { previous ->
                val sameCard = previous.cardIndex == step.cardIndex
                val pauseMillis = if (sameCard) {
                    mutableState.value.deck?.settings?.sidePauseMillis ?: 0L
                } else {
                    mutableState.value.deck?.settings?.cardPauseMillis ?: 0L
                }
                if (pauseMillis > 0L) delay(pauseMillis)
            }

            mutableState.update { it.copy(currentStepIndex = index, errorMessage = null) }
            if (!speakStep(step, session)) return
            previousSpokenStep = step
        }
    }

    private suspend fun speakStep(step: StudyStep, session: StudySession): Boolean {
        val text = textFor(step, session) ?: return false
        if (text.isBlank()) return true
        val languageCode = languageFor(step)
        if (languageCode !in SUPPORTED_LANGUAGE_CODES) {
            mutableState.update {
                it.copy(
                    isSpeaking = false,
                    errorMessage = "Set this side to a supported language in the deck import settings to use Kokoro speech.",
                )
            }
            return false
        }

        val request = ++speechGeneration
        mutableState.update { it.copy(isSpeaking = true, errorMessage = null) }
        return try {
            speakText(text, languageCode!!)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (speechGeneration == request) {
                mutableState.update {
                    it.copy(errorMessage = error.message ?: "Speech could not be played.")
                }
            }
            false
        } finally {
            if (speechGeneration == request) mutableState.update { it.copy(isSpeaking = false) }
        }
    }

    private fun textFor(step: StudyStep, session: StudySession): String? {
        val card = session.cards.getOrNull(step.cardIndex) ?: return null
        return if (step.side == StudySide.BACK) card.backText else card.frontText
    }

    private fun languageFor(step: StudyStep): String? =
        if (step.side == StudySide.BACK) mutableState.value.deck?.backLanguageCode
        else mutableState.value.deck?.frontLanguageCode

    private fun moveStep(delta: Int) {
        stopForManualAction()
        val state = mutableState.value
        val steps = state.session?.steps.orEmpty()
        if (steps.isEmpty()) return
        val newIndex = (state.currentStepIndex + delta).coerceIn(0, steps.lastIndex)
        mutableState.update { it.copy(currentStepIndex = newIndex, errorMessage = null) }
        if (state.modelStatus is TtsModelStatus.Ready) playCurrentStepManually()
    }

    private fun stopForManualAction() {
        autoPlaySuppressed = true
        cancelAutoPlay()
        stopSpeech()
    }

    private fun playCurrentStepManually() {
        val state = mutableState.value
        val session = state.session ?: return
        val step = state.currentStep ?: return
        if (state.modelStatus !is TtsModelStatus.Ready) return
        speechJob?.cancel()
        speechGeneration++
        speechJob = viewModelScope.launch {
            try {
                speakStep(step, session)
            } finally {
                if (speechJob === currentCoroutineContext()[Job]) speechJob = null
            }
        }
    }

    private fun cancelAutoPlay() {
        autoPlayJob?.cancel()
        autoPlayJob = null
        mutableState.update { it.copy(isAutoPlaying = false) }
    }

    private fun stopSpeech() {
        speechGeneration++
        speechJob?.cancel()
        speechJob = null
        speakText.stop()
        mutableState.update { it.copy(isSpeaking = false) }
    }

    private fun downloadVoiceModel(policy: TtsModelDownloadPolicy) {
        if (mutableState.value.modelStatus is TtsModelStatus.Downloading ||
            mutableState.value.modelStatus is TtsModelStatus.Preparing
        ) return
        viewModelScope.launch {
            try {
                mutableState.update { it.copy(errorMessage = null) }
                downloadModel(policy)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(errorMessage = error.message ?: "The voice model could not be downloaded.")
                }
            }
        }
    }

    override fun onCleared() {
        speechGeneration++
        autoPlayJob?.cancel()
        speechJob?.cancel()
        speakText.release()
    }

    private companion object {
        val SUPPORTED_LANGUAGE_CODES = SupportedSpeechLanguages.codes
    }
}
