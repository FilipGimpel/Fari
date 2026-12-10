package com.gimpel.fari.feature.study.domain

import com.gimpel.fari.core.domain.model.StudyDeck
import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages
import com.gimpel.fari.core.domain.repository.DeckRepository

class GenerateStudyDeckAudioUseCase(
    private val deckRepository: DeckRepository,
    private val audioGenerator: SpeechAudioGenerator,
) {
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

        var completedSegments = 0
        segments.forEach { segment ->
            if (!audioGenerator.hasAudio(segment.text, segment.languageCode)) {
                audioGenerator.generate(segment.text, segment.languageCode)
            }
            completedSegments++
            onProgress(completedSegments, segments.size)
        }
    }

    private fun StudyDeck.speechSegments(): List<SpeechSegment> = buildList {
        cards.forEach { card ->
            addIfSpeakable(card.frontText, frontLanguageCode)
            addIfSpeakable(card.backText, backLanguageCode)
        }
    }

    private fun MutableList<SpeechSegment>.addIfSpeakable(text: String, languageCode: String?) {
        if (!text.isBlank() && languageCode in SupportedSpeechLanguages.codes) {
            add(SpeechSegment(text, requireNotNull(languageCode)))
        }
    }

    private data class SpeechSegment(val text: String, val languageCode: String)
}
