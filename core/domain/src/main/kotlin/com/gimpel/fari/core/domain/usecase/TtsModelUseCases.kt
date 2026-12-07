package com.gimpel.fari.core.domain.usecase

import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import com.gimpel.fari.core.domain.model.TtsModelStatus
import com.gimpel.fari.core.domain.repository.TtsModelRepository
import kotlinx.coroutines.flow.StateFlow

class ObserveTtsModelStatusUseCase(private val repository: TtsModelRepository) {
    operator fun invoke(): StateFlow<TtsModelStatus> = repository.status
}

class DownloadTtsModelUseCase(private val repository: TtsModelRepository) {
    suspend operator fun invoke(
        policy: TtsModelDownloadPolicy = TtsModelDownloadPolicy.AnyConnectedNetwork,
    ) = repository.download(policy)
}
