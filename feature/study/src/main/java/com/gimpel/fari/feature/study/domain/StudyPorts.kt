package com.gimpel.fari.feature.study.domain

import com.gimpel.fari.core.domain.model.TtsModelStatus
import kotlinx.coroutines.flow.StateFlow

interface TtsModelRepository {
    val status: StateFlow<TtsModelStatus>
    suspend fun download()
}

interface SpeechSynthesizer {
    suspend fun speak(text: String, languageCode: String)
    fun stop()
    fun release()
}
