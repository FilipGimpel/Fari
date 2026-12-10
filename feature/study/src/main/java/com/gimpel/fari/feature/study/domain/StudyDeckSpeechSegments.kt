package com.gimpel.fari.feature.study.domain

import com.gimpel.fari.core.domain.model.StudyDeck
import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages

internal data class StudyDeckSpeechSegment(val text: String, val languageCode: String)

internal fun StudyDeck.speechSegments(): List<StudyDeckSpeechSegment> = buildList {
    cards.forEach { card ->
        addIfSpeakable(card.frontText, frontLanguageCode)
        addIfSpeakable(card.backText, backLanguageCode)
    }
}

private fun MutableList<StudyDeckSpeechSegment>.addIfSpeakable(text: String, languageCode: String?) {
    if (text.isNotBlank() && languageCode in SupportedSpeechLanguages.codes) {
        add(StudyDeckSpeechSegment(text, requireNotNull(languageCode)))
    }
}
