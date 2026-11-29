package com.gimpel.fari.feature.study.domain

import kotlinx.coroutines.flow.StateFlow

sealed interface TtsModelStatus {
    data object Missing : TtsModelStatus
    data object Ready : TtsModelStatus
    data class Downloading(val progress: Float?) : TtsModelStatus
    data class Extracting(val progress: Float?) : TtsModelStatus
    data class Failed(val message: String) : TtsModelStatus
}

interface TtsModelRepository {
    val status: StateFlow<TtsModelStatus>
    suspend fun download()
}

interface SpeechSynthesizer {
    suspend fun speak(text: String, languageCode: String)
    fun stop()
    fun release()
}
