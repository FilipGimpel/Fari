package com.gimpel.fari.feature.study.domain

import com.gimpel.fari.core.domain.model.StudyDeck
import com.gimpel.fari.core.domain.model.TtsModelStatus
import com.gimpel.fari.core.domain.repository.DeckRepository
import kotlinx.coroutines.flow.StateFlow

class GetStudyDeckUseCase(private val repository: DeckRepository) {
    suspend operator fun invoke(deckId: Long): StudyDeck? = repository.getStudyDeck(deckId)
}

class ObserveTtsModelStatusUseCase(private val repository: TtsModelRepository) {
    operator fun invoke(): StateFlow<TtsModelStatus> = repository.status
}

class DownloadTtsModelUseCase(private val repository: TtsModelRepository) {
    suspend operator fun invoke() = repository.download()
}

class SpeakStudyTextUseCase(private val synthesizer: SpeechSynthesizer) {
    suspend operator fun invoke(text: String, languageCode: String) = synthesizer.speak(text, languageCode)
    fun stop() = synthesizer.stop()
    fun release() = synthesizer.release()
}
