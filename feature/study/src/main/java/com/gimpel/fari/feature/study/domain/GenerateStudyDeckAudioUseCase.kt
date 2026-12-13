package com.gimpel.fari.feature.study.domain

import com.gimpel.fari.core.domain.repository.DeckRepository

class GenerateStudyDeckAudioUseCase(
    private val deckRepository: DeckRepository,
    private val audioGenerator: SpeechAudioGenerator,
) {
    fun release() = audioGenerator.release()

    suspend operator fun invoke(
        deckId: Long,
        onProgress: suspend (completedSegments: Int, totalSegments: Int) -> Unit,
    ) {
        val deck = requireNotNull(deckRepository.getStudyDeck(deckId)) { "Study deck $deckId was not found." }
        val segments = deck.speechSegments()
        if (segments.isEmpty()) {
            onProgress(0, 0)
            return
        }

        onProgress(0, segments.size)
        var completedSegments = 0
        segments.forEach { segment ->
            if (!audioGenerator.hasAudio(segment.text, segment.languageCode)) {
                audioGenerator.generate(segment.text, segment.languageCode)
                if (!audioGenerator.hasAudio(segment.text, segment.languageCode)) {
                    throw SpeechAudioCacheWriteException()
                }
            }
            completedSegments++
            onProgress(completedSegments, segments.size)
        }
    }
}

class SpeechAudioCacheWriteException : IllegalStateException("Generated speech was not saved to the audio cache.")
