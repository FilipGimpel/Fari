package com.gimpel.fari.feature.study.domain

import com.gimpel.fari.core.domain.model.StudyDeck
import com.gimpel.fari.core.domain.repository.DeckRepository

class GetStudyDeckUseCase(private val repository: DeckRepository) {
    suspend operator fun invoke(deckId: Long): StudyDeck? = repository.getStudyDeck(deckId)
}

class SpeakStudyTextUseCase(private val synthesizer: SpeechSynthesizer) {
    suspend operator fun invoke(text: String, languageCode: String) = synthesizer.speak(text, languageCode)
    fun stop() = synthesizer.stop()
    fun release() = synthesizer.release()
}
