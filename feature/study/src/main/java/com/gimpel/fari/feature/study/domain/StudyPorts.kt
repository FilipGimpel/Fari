package com.gimpel.fari.feature.study.domain

interface SpeechSynthesizer {
    suspend fun speak(text: String, languageCode: String)
    fun stop()
    fun release()
}
