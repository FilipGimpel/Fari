package com.gimpel.fari.feature.study.presentation

import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.StudyCard
import com.gimpel.fari.core.domain.model.StudyDeck
import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import com.gimpel.fari.core.domain.model.TtsModelStatus
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.feature.study.domain.CreateStudySessionUseCase
import com.gimpel.fari.core.domain.usecase.DownloadTtsModelUseCase
import com.gimpel.fari.feature.study.domain.GetStudyDeckUseCase
import com.gimpel.fari.core.domain.usecase.ObserveTtsModelStatusUseCase
import com.gimpel.fari.feature.study.domain.SpeakStudyTextUseCase
import com.gimpel.fari.feature.study.domain.SpeechSynthesizer
import com.gimpel.fari.core.domain.repository.TtsModelRepository
import com.gimpel.fari.testutil.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.coroutines.CoroutineContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StudyViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `autoplay waits until model is ready`() = runTest(mainDispatcherRule.dispatcher) {
        val deck = deck(cards = listOf(card("front", "back")), settings = autoSettings(sidePauseMillis = 0L))
        val model = FakeTtsModelRepository(TtsModelStatus.Missing)
        val speech = FakeSpeechSynthesizer()
        val viewModel = viewModel(deck, model, speech)
        advanceUntilIdle()

        assertTrue(speech.spoken.isEmpty())

        model.setStatus(TtsModelStatus.Ready)
        advanceUntilIdle()

        assertEquals(listOf("front", "back"), speech.spoken)
    }

    @Test
    fun `manual mode speaks the initial side once when the model becomes ready`() = runTest(mainDispatcherRule.dispatcher) {
        val model = FakeTtsModelRepository(TtsModelStatus.Missing)
        val speech = FakeSpeechSynthesizer()
        val viewModel = viewModel(
            deck(
                cards = listOf(card("front", "back")),
                settings = DeckPlaybackSettings(sideOrder = com.gimpel.fari.core.domain.model.SideOrder.BACK_THEN_FRONT),
            ),
            model,
            speech,
        )
        advanceUntilIdle()
        assertTrue(speech.spoken.isEmpty())

        model.setStatus(TtsModelStatus.Ready)
        advanceUntilIdle()

        assertEquals(listOf("back"), speech.spoken)
    }

    @Test
    fun `manual mode speaks initial side when deck loads after ready status`() = runTest(mainDispatcherRule.dispatcher) {
        val speech = FakeSpeechSynthesizer()
        val viewModel = viewModel(
            deck(cards = listOf(card("front", "back")), settings = DeckPlaybackSettings()),
            FakeTtsModelRepository(TtsModelStatus.Ready),
            speech,
        )

        advanceUntilIdle()

        assertEquals(listOf("front"), speech.spoken)
        assertFalse(viewModel.uiState.value.isAutoPlaying)
    }

    @Test
    fun `immediate autoplay completion clears playing state`() = runTest(mainDispatcherRule.dispatcher) {
        Dispatchers.setMain(InlineMainDispatcher())
        try {
            val viewModel = viewModel(
                deck(
                    cards = listOf(card("front", "back")),
                    settings = autoSettings(sidePauseMillis = 0L),
                    frontLanguageCode = "xx",
                ),
                FakeTtsModelRepository(TtsModelStatus.Ready),
                FakeSpeechSynthesizer(),
            )

            assertFalse(viewModel.uiState.value.isAutoPlaying)
            assertTrue(viewModel.uiState.value.errorMessage.orEmpty().contains("supported language"))

            val blankDeckViewModel = viewModel(
                deck(
                    cards = listOf(card("", "")),
                    settings = autoSettings(sidePauseMillis = 0L),
                ),
                FakeTtsModelRepository(TtsModelStatus.Ready),
                FakeSpeechSynthesizer(),
            )
            assertFalse(blankDeckViewModel.uiState.value.isAutoPlaying)
        } finally {
            Dispatchers.setMain(mainDispatcherRule.dispatcher)
        }
    }

    @Test
    fun `autoplay uses side and card pauses`() = runTest(mainDispatcherRule.dispatcher) {
        val deck = deck(
            cards = listOf(card("front one", "back one", id = 1L), card("front two", "back two", id = 2L)),
            settings = autoSettings(sidePauseMillis = 1_000L, cardPauseMillis = 2_000L),
        )
        val speech = FakeSpeechSynthesizer()
        val viewModel = viewModel(deck, FakeTtsModelRepository(TtsModelStatus.Ready), speech)
        runCurrent()
        assertEquals(listOf("front one"), speech.spoken)

        advanceTimeBy(999L)
        runCurrent()
        assertEquals(listOf("front one"), speech.spoken)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(listOf("front one", "back one"), speech.spoken)

        advanceTimeBy(1_999L)
        runCurrent()
        assertEquals(listOf("front one", "back one"), speech.spoken)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(listOf("front one", "back one", "front two"), speech.spoken)
    }

    @Test
    fun `skips blank side and stops with an error for unsupported language`() = runTest(mainDispatcherRule.dispatcher) {
        val blankSideSpeech = FakeSpeechSynthesizer()
        val blankSideViewModel = viewModel(
            deck(cards = listOf(card("", "back")), settings = autoSettings(sidePauseMillis = 0L)),
            FakeTtsModelRepository(TtsModelStatus.Ready),
            blankSideSpeech,
        )
        advanceUntilIdle()
        assertEquals(listOf("back"), blankSideSpeech.spoken)

        val unsupportedSpeech = FakeSpeechSynthesizer()
        val unsupportedViewModel = viewModel(
            deck(cards = listOf(card("front", "back")), settings = autoSettings(sidePauseMillis = 0L), backLanguageCode = "xx"),
            FakeTtsModelRepository(TtsModelStatus.Ready),
            unsupportedSpeech,
        )
        advanceUntilIdle()

        assertEquals(listOf("front"), unsupportedSpeech.spoken)
        assertTrue(unsupportedViewModel.uiState.value.errorMessage.orEmpty().contains("supported language"))
        assertFalse(unsupportedViewModel.uiState.value.isAutoPlaying)
    }

    @Test
    fun `autoplay stops at final step`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = viewModel(
            deck(cards = listOf(card("front", "back")), settings = autoSettings(sidePauseMillis = 0L)),
            FakeTtsModelRepository(TtsModelStatus.Ready),
            FakeSpeechSynthesizer(),
        )

        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.currentStepIndex)
        assertFalse(viewModel.uiState.value.isAutoPlaying)
    }

    @Test
    fun `manual navigation and stop cancel autoplay`() = runTest(mainDispatcherRule.dispatcher) {
        val settings = autoSettings(sidePauseMillis = 5_000L, cardPauseMillis = 5_000L)
        val speech = FakeSpeechSynthesizer()
        val viewModel = viewModel(
            deck(cards = listOf(card("front one", "back one", id = 1L), card("front two", "back two", id = 2L)), settings = settings),
            FakeTtsModelRepository(TtsModelStatus.Ready),
            speech,
        )
        runCurrent()

        viewModel.onAction(StudyAction.NextStep)
        advanceUntilIdle()

        assertEquals(listOf("front one", "back one"), speech.spoken)
        assertFalse(viewModel.uiState.value.isAutoPlaying)

        val stoppedSpeech = FakeSpeechSynthesizer()
        val stoppedViewModel = viewModel(
            deck(cards = listOf(card("front one", "back one", id = 1L), card("front two", "back two", id = 2L)), settings = settings),
            FakeTtsModelRepository(TtsModelStatus.Ready),
            stoppedSpeech,
        )
        runCurrent()
        stoppedViewModel.onAction(StudyAction.StopSpeech)
        advanceTimeBy(10_000L)
        runCurrent()

        assertEquals(listOf("front one"), stoppedSpeech.spoken)
        assertFalse(stoppedViewModel.uiState.value.isAutoPlaying)
    }

    @Test
    fun `empty filtered session reports no cards`() = runTest(mainDispatcherRule.dispatcher) {
        val settings = autoSettings(sidePauseMillis = 0L).copy(includedTags = setOf("missing"))
        val viewModel = viewModel(
            deck(cards = listOf(card("front", "back", setOf("known"))), settings = settings),
            FakeTtsModelRepository(TtsModelStatus.Missing),
            FakeSpeechSynthesizer(),
        )

        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.session?.cards?.isEmpty() == true)
        assertTrue(viewModel.uiState.value.errorMessage.orEmpty().contains("no cards"))
    }

    private fun viewModel(deck: StudyDeck, model: FakeTtsModelRepository, speech: FakeSpeechSynthesizer) = StudyViewModel(
        deckId = deck.id,
        getStudyDeck = GetStudyDeckUseCase(FakeDeckRepository(deck)),
        createStudySession = CreateStudySessionUseCase(),
        observeModelStatus = ObserveTtsModelStatusUseCase(model),
        downloadModel = DownloadTtsModelUseCase(model),
        speakText = SpeakStudyTextUseCase(speech),
    )

    private fun deck(
        cards: List<StudyCard>,
        settings: DeckPlaybackSettings,
        frontLanguageCode: String = "en",
        backLanguageCode: String = "en",
    ) = StudyDeck(1L, "Italian", frontLanguageCode, backLanguageCode, cards, settings)

    private fun card(front: String, back: String, tags: Set<String> = emptySet(), id: Long = 1L) = StudyCard(id, front, back, tags)

    private fun autoSettings(sidePauseMillis: Long, cardPauseMillis: Long = 2_000L) =
        DeckPlaybackSettings(autoPlay = true, sidePauseMillis = sidePauseMillis, cardPauseMillis = cardPauseMillis)

    private class FakeDeckRepository(private val deck: StudyDeck) : DeckRepository {
        override fun observeLibrary() = MutableStateFlow(emptyList<com.gimpel.fari.core.domain.model.DeckSummary>())
        override suspend fun getStudyDeck(deckId: Long) = deck.takeIf { it.id == deckId }
        override suspend fun saveNewDeck(deck: ImportDeck): String = error("Unexpected new deck save")

        override suspend fun saveImportedDecks(decks: List<ImportDeck>) = Unit
        override suspend fun updateDeckPlaybackSettings(deckId: Long, settings: DeckPlaybackSettings) = Unit
    }

    private class FakeTtsModelRepository(initialStatus: TtsModelStatus) : TtsModelRepository {
        private val mutableStatus = MutableStateFlow(initialStatus)
        override val status: StateFlow<TtsModelStatus> = mutableStatus
        override suspend fun download(policy: TtsModelDownloadPolicy) {
            mutableStatus.value = TtsModelStatus.Ready
        }
        fun setStatus(status: TtsModelStatus) { mutableStatus.value = status }
    }

    private class FakeSpeechSynthesizer : SpeechSynthesizer {
        val spoken = mutableListOf<String>()
        override suspend fun speak(text: String, languageCode: String) { spoken += text }
        override fun stop() = Unit
        override fun release() = Unit
    }

    private class InlineMainDispatcher : MainCoroutineDispatcher() {
        override val immediate: MainCoroutineDispatcher get() = this
        override fun isDispatchNeeded(context: CoroutineContext) = false
        override fun dispatch(context: CoroutineContext, block: Runnable) = block.run()
    }
}
