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

data class ScannerLaunchRequest(val id: Long)

sealed interface OcrEffect {
    data object NavigateBack : OcrEffect
}

class OcrViewModel(
    private val importScannedPages: ImportScannedPagesUseCase,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(OcrUiState())
    val uiState: StateFlow<OcrUiState> = mutableUiState.asStateFlow()

    private val mutableScannerLaunchRequest = MutableStateFlow<ScannerLaunchRequest?>(null)
    val scannerLaunchRequest: StateFlow<ScannerLaunchRequest?> = mutableScannerLaunchRequest.asStateFlow()

    private val effectChannel = Channel<OcrEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()
    private var hasStartedScanner = false
    private var nextScannerLaunchId = 0L

    fun onScreenStarted() {
        if (!hasStartedScanner) {
            hasStartedScanner = true
            requestScannerLaunch()
        }
    }

    fun onScannerLaunchAccepted(requestId: Long) {
        clearScannerLaunchRequest(requestId)
    }

    fun isScannerLaunchPending(requestId: Long): Boolean =
        mutableScannerLaunchRequest.value?.id == requestId

    fun onScannerCancelled() {
        mutableScannerLaunchRequest.value = null
        emitEffect(OcrEffect.NavigateBack)
    }

    fun onScannerFailed(error: Throwable) {
        mutableScannerLaunchRequest.value = null
        mutableUiState.value = OcrUiState(errorMessage = error.toUserMessage())
    }

    fun onScannerLaunchFailed(requestId: Long, error: Throwable) {
        if (!clearScannerLaunchRequest(requestId)) return
        mutableUiState.value = OcrUiState(errorMessage = error.toUserMessage())
    }

    fun onPagesCaptured(imageLocations: List<String>) {
        mutableScannerLaunchRequest.value = null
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
        if (mutableUiState.value.errorMessage == null || mutableScannerLaunchRequest.value != null) return
        hasStartedScanner = true
        mutableUiState.value = OcrUiState()
        requestScannerLaunch()
    }

    fun onBack() {
        mutableScannerLaunchRequest.value = null
        emitEffect(OcrEffect.NavigateBack)
    }

    private fun requestScannerLaunch() {
        if (mutableScannerLaunchRequest.value != null) return
        mutableScannerLaunchRequest.value = ScannerLaunchRequest(id = ++nextScannerLaunchId)
    }

    private fun clearScannerLaunchRequest(requestId: Long): Boolean {
        if (mutableScannerLaunchRequest.value?.id != requestId) return false
        mutableScannerLaunchRequest.value = null
        return true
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
