package com.gimpel.fari.feature.ocr.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gimpel.fari.feature.ocr.domain.ImportScannedPagesUseCase
import com.gimpel.fari.feature.ocr.domain.ScannedTextImportResult
import com.google.mlkit.common.MlKitException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class OcrUiState(
    val isProcessing: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface OcrEffect {
    data object LaunchScanner : OcrEffect
    data object NavigateBack : OcrEffect
}

class OcrViewModel(
    private val importScannedPages: ImportScannedPagesUseCase,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(OcrUiState())
    val uiState: StateFlow<OcrUiState> = mutableUiState.asStateFlow()

    private val effectChannel = Channel<OcrEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()
    private var hasStartedScanner = false
    private var scannerLaunchPending = false
    private var scannerLaunchEffectQueued = false

    fun onScreenStarted() {
        if (!hasStartedScanner) {
            hasStartedScanner = true
            requestScannerLaunch()
        } else if (scannerLaunchPending && !scannerLaunchEffectQueued) {
            enqueueScannerLaunchEffect()
        }
    }

    fun onScannerLaunchEffectConsumed() {
        scannerLaunchEffectQueued = false
    }

    fun onScannerLaunchAccepted() {
        clearScannerLaunchRequest()
    }

    fun onScannerCancelled() {
        clearScannerLaunchRequest()
        emitEffect(OcrEffect.NavigateBack)
    }

    fun onScannerFailed(error: Throwable) {
        clearScannerLaunchRequest()
        mutableUiState.value = OcrUiState(errorMessage = error.toUserMessage())
    }

    fun onPagesCaptured(imageLocations: List<String>) {
        clearScannerLaunchRequest()
        mutableUiState.value = OcrUiState(isProcessing = true)
        viewModelScope.launch {
            try {
                when (importScannedPages(imageLocations)) {
                    ScannedTextImportResult.NoSentences -> {
                        mutableUiState.value = OcrUiState(
                            errorMessage = "No sentences were found. Try scanning a page with text.",
                        )
                    }
                    is ScannedTextImportResult.Imported -> {
                        mutableUiState.value = OcrUiState()
                        emitEffect(OcrEffect.NavigateBack)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableUiState.value = OcrUiState(errorMessage = error.toUserMessage())
            }
        }
    }

    fun onRetry() {
        hasStartedScanner = true
        mutableUiState.value = OcrUiState()
        requestScannerLaunch()
    }

    fun onBack() {
        clearScannerLaunchRequest()
        emitEffect(OcrEffect.NavigateBack)
    }

    private fun requestScannerLaunch() {
        scannerLaunchPending = true
        enqueueScannerLaunchEffect()
    }

    private fun enqueueScannerLaunchEffect() {
        if (scannerLaunchEffectQueued) return
        scannerLaunchEffectQueued = true
        emitEffect(OcrEffect.LaunchScanner)
    }

    private fun clearScannerLaunchRequest() {
        scannerLaunchPending = false
        scannerLaunchEffectQueued = false
    }

    private fun emitEffect(effect: OcrEffect) {
        viewModelScope.launch { effectChannel.send(effect) }
    }

    private fun Throwable.toUserMessage(): String = when {
        this is MlKitException && errorCode == MlKitException.UNSUPPORTED ->
            "Document scanning is unavailable on this device. It requires at least 1.7 GB of total RAM."
        !message.isNullOrBlank() -> message.orEmpty()
        else -> "The scan could not be processed. Please try again."
    }
}
