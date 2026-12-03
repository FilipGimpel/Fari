package com.gimpel.fari.feature.ocr.presentation

import android.content.Intent
import android.content.IntentSender
import androidx.activity.result.contract.ActivityResultContracts
import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.feature.ocr.domain.ImportScannedPagesUseCase
import com.gimpel.fari.feature.ocr.domain.ScannedPageTextRecognizer
import com.gimpel.fari.feature.ocr.domain.SentenceSegmenter
import com.gimpel.fari.testutil.MainDispatcherRule
import com.google.mlkit.common.MlKitException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OcrViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `activity result send intent exception is preserved`() {
        val failure = IntentSender.SendIntentException("The scanner could not start.")
        val resultData = Intent().putExtra(
            ActivityResultContracts.StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION,
            failure,
        )

        assertSame(failure, readSendIntentException(resultData))
    }

    @Test
    fun `activity result without send intent exception remains cancellation`() {
        assertNull(readSendIntentException(Intent()))
    }

    @Test
    fun `pending scanner launch is re-emitted when route starts again`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = viewModel(RecordingDeckRepository()) { "A sentence." }

        viewModel.onScreenStarted()
        advanceUntilIdle()
        assertEquals(OcrEffect.LaunchScanner, viewModel.effects.first())

        viewModel.onScannerLaunchEffectConsumed()
        viewModel.onScreenStarted()
        advanceUntilIdle()
        assertEquals(OcrEffect.LaunchScanner, withTimeoutOrNull(1L) { viewModel.effects.first() })
    }

    @Test
    fun `recreation before launch effect is consumed does not queue a duplicate`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = viewModel(RecordingDeckRepository()) { "A sentence." }

        viewModel.onScreenStarted()
        viewModel.onScreenStarted()
        advanceUntilIdle()

        assertEquals(OcrEffect.LaunchScanner, viewModel.effects.first())
        assertNull(withTimeoutOrNull(1L) { viewModel.effects.first() })
    }

    @Test
    fun `retry while scanner launch is queued does not enqueue a duplicate`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = viewModel(RecordingDeckRepository()) { "A sentence." }

        viewModel.onRetry()
        viewModel.onRetry()
        advanceUntilIdle()

        assertEquals(OcrEffect.LaunchScanner, viewModel.effects.first())
        assertNull(withTimeoutOrNull(1L) { viewModel.effects.first() })
    }

    @Test
    fun `accepted scanner launch is not repeated when route starts again`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = viewModel(RecordingDeckRepository()) { "A sentence." }

        viewModel.onScreenStarted()
        advanceUntilIdle()
        assertEquals(OcrEffect.LaunchScanner, viewModel.effects.first())

        viewModel.onScannerLaunchAccepted()
        viewModel.onScreenStarted()
        advanceUntilIdle()

        assertNull(withTimeoutOrNull(1L) { viewModel.effects.first() })
    }

    @Test
    fun `scanner launch failure clears pending request and remains retryable`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = viewModel(RecordingDeckRepository()) { "A sentence." }
        viewModel.onScreenStarted()
        advanceUntilIdle()
        assertEquals(OcrEffect.LaunchScanner, viewModel.effects.first())

        viewModel.onScannerFailed(IllegalStateException("The scanner could not start."))
        viewModel.onScreenStarted()
        advanceUntilIdle()

        assertEquals("The scanner could not start.", viewModel.uiState.value.errorMessage)
        assertNull(withTimeoutOrNull(1L) { viewModel.effects.first() })
    }

    @Test
    fun `scanner cancellation returns without recognition or saving`() = runTest(mainDispatcherRule.dispatcher) {
        var recognitionCalls = 0
        val repository = RecordingDeckRepository()
        val viewModel = viewModel(repository) {
            recognitionCalls += 1
            "A sentence."
        }

        viewModel.onScannerCancelled()
        advanceUntilIdle()

        assertEquals(0, recognitionCalls)
        assertTrue(repository.saved.isEmpty())
        assertEquals(OcrEffect.NavigateBack, viewModel.effects.first())
    }

    @Test
    fun `recognition failure keeps retryable error and never saves a partial deck`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = RecordingDeckRepository()
        val viewModel = viewModel(repository) { throw IllegalStateException("The second page failed.") }

        viewModel.onPagesCaptured(listOf("page-one", "page-two"))
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isProcessing)
        assertEquals("The second page failed.", viewModel.uiState.value.errorMessage)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun `empty recognition shows a retry message and retry relaunches the scanner`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = RecordingDeckRepository()
        val viewModel = viewModel(repository) { " \n\t" }

        viewModel.onPagesCaptured(listOf("blank-page"))
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isProcessing)
        assertTrue(viewModel.uiState.value.errorMessage.orEmpty().contains("No sentences were found"))
        assertTrue(repository.saved.isEmpty())

        viewModel.onRetry()
        advanceUntilIdle()
        assertEquals(OcrEffect.LaunchScanner, viewModel.effects.first())
    }

    @Test
    fun `unsupported scanner failure explains device requirement`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = RecordingDeckRepository()
        val viewModel = viewModel(repository) { "A sentence." }

        viewModel.onScannerFailed(MlKitException("Unsupported device", MlKitException.UNSUPPORTED))

        assertTrue(viewModel.uiState.value.errorMessage.orEmpty().contains("1.7 GB"))
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun `successful import navigates back after saving all recognized sentences`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = RecordingDeckRepository()
        val viewModel = viewModel(repository) { "First sentence. Second sentence!" }

        viewModel.onPagesCaptured(listOf("page-one"))
        advanceUntilIdle()

        assertEquals(
            listOf(
                ImportNote(listOf("First sentence."), emptySet(), null, null, isPlainText = true),
                ImportNote(listOf("Second sentence!"), emptySet(), null, null, isPlainText = true),
            ),
            repository.saved.single().notes,
        )
        assertEquals(OcrEffect.NavigateBack, viewModel.effects.first())
    }

    private fun viewModel(
        repository: RecordingDeckRepository,
        recognize: suspend (List<String>) -> String,
    ) = OcrViewModel(
        ImportScannedPagesUseCase(
            recognizer = ScannedPageTextRecognizer(recognize),
            repository = repository,
            segmenter = SentenceSegmenter(),
        ),
    )

    private class RecordingDeckRepository : DeckRepository {
        val saved = mutableListOf<ImportDeck>()

        override fun observeLibrary(): Flow<List<DeckSummary>> = emptyFlow()
        override suspend fun getStudyDeck(deckId: Long) = null
        override suspend fun saveImportedDecks(decks: List<ImportDeck>) = error("Unexpected imported deck save")
        override suspend fun saveNewDeck(deck: ImportDeck): String {
            saved += deck
            return deck.name
        }

        override suspend fun updateDeckPlaybackSettings(deckId: Long, settings: DeckPlaybackSettings) = Unit
    }
}
