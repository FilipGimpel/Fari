package com.gimpel.fari.feature.library.domain

import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.repository.DeckRepository

class UpdateDeckPlaybackSettingsUseCase(private val repository: DeckRepository) {
    suspend operator fun invoke(deckId: Long, settings: DeckPlaybackSettings) {
        repository.updateDeckPlaybackSettings(deckId, settings)
    }
}
