package com.gimpel.fari.feature.library.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import com.gimpel.fari.core.domain.model.TtsModelStatus
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.core.domain.usecase.DownloadTtsModelUseCase
import com.gimpel.fari.core.domain.usecase.ObserveTtsModelStatusUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SetupUiState(
    val ttsModelStatus: TtsModelStatus = TtsModelStatus.Ready,
)

sealed interface SetupAction {
    data class DownloadTtsModel(val policy: TtsModelDownloadPolicy) : SetupAction
}

sealed interface SetupEffect {
    data object NavigateToLibrary : SetupEffect
}

class SetupViewModel(
    private val repository: DeckRepository,
    private val observeModelStatus: ObserveTtsModelStatusUseCase,
    private val downloadModel: DownloadTtsModelUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SetupUiState())
    val uiState: StateFlow<SetupUiState> = _uiState.asStateFlow()

    private val effectChannel = Channel<SetupEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    init {
        observeTtsModelStatus()
        viewModelScope.launch {
            scheduleTtsModelDownload(TtsModelDownloadPolicy.UnmeteredOnly)
            routeExistingLibraryToLibrary()
        }
    }

    fun onAction(action: SetupAction) {
        when (action) {
            is SetupAction.DownloadTtsModel -> requestTtsModelDownload(action.policy)
        }
    }

    private fun observeTtsModelStatus() {
        viewModelScope.launch {
            observeModelStatus().collect { status ->
                _uiState.update { it.copy(ttsModelStatus = status) }
            }
        }
    }

    private fun requestTtsModelDownload(policy: TtsModelDownloadPolicy) {
        viewModelScope.launch { scheduleTtsModelDownload(policy) }
    }

    private suspend fun scheduleTtsModelDownload(policy: TtsModelDownloadPolicy) {
        try {
            downloadModel(policy)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Scheduling failures are shown through the model status flow.
        }
    }

    private suspend fun routeExistingLibraryToLibrary() {
        try {
            if (repository.observeLibrary().first().isNotEmpty()) {
                effectChannel.send(SetupEffect.NavigateToLibrary)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Let LibraryViewModel expose a load error instead of trapping the user in setup.
            effectChannel.send(SetupEffect.NavigateToLibrary)
        }
    }
}
