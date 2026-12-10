package com.gimpel.fari.feature.study.domain

/** Reads and creates cached speech audio without starting playback. */
interface SpeechAudioGenerator {
    suspend fun hasAudio(text: String, languageCode: String): Boolean

    suspend fun generate(text: String, languageCode: String)

    fun release() = Unit
}
