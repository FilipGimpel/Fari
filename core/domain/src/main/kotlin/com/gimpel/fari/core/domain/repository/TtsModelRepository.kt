package com.gimpel.fari.core.domain.repository

import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import com.gimpel.fari.core.domain.model.TtsModelStatus
import kotlinx.coroutines.flow.StateFlow

interface TtsModelRepository {
    val status: StateFlow<TtsModelStatus>
    suspend fun download(policy: TtsModelDownloadPolicy)
}
