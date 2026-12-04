package com.gimpel.fari.core.data.local

import com.gimpel.fari.core.domain.model.CardOrder
import com.gimpel.fari.core.domain.model.RepetitionMode
import com.gimpel.fari.core.domain.model.SideOrder

data class LocalCard(
    val fields: List<String>,
    val tags: List<String>,
    val noteType: String?,
    val guid: String?,
    // Keeps OCR text out of Anki field sanitization during study rendering.
    val isPlainText: Boolean = false,
)

data class LocalDeck(
    val name: String,
    val cards: List<LocalCard>,
    val frontLanguageCode: String? = null,
    val backLanguageCode: String? = null,
)

data class LocalDeckSummary(
    val name: String,
    val cardCount: Int,
    val id: Long = 0L,
    val frontLanguageCode: String? = null,
    val backLanguageCode: String? = null,
    val settings: LocalDeckPlaybackSettings = LocalDeckPlaybackSettings(),
    val tagCounts: Map<String, Int> = emptyMap(),
)

data class LocalDeckPlaybackSettings(
    val cardOrder: CardOrder = CardOrder.SORTED,
    val sideOrder: SideOrder = SideOrder.FRONT_THEN_BACK,
    val autoPlay: Boolean = false,
    val sidePauseMillis: Long = 1_000L,
    val cardPauseMillis: Long = 2_000L,
    val includedTags: List<String> = emptyList(),
    val repetitionMode: RepetitionMode = RepetitionMode.NONE,
)

data class LocalStudyCard(
    val id: Long,
    val fields: List<String>,
    val tags: List<String> = emptyList(),
    val isPlainText: Boolean = false,
)

data class LocalStudyDeck(
    val id: Long,
    val name: String,
    val frontLanguageCode: String?,
    val backLanguageCode: String?,
    val cards: List<LocalStudyCard>,
    val settings: LocalDeckPlaybackSettings = LocalDeckPlaybackSettings(),
)

interface DeckLocalDataSource {
    fun getDeckSummaries(): List<LocalDeckSummary>
    fun getStudyDeck(deckId: Long): LocalStudyDeck?
    fun replaceDecks(decks: List<LocalDeck>)
    fun saveNewDeck(deck: LocalDeck): String
    fun updateDeckPlaybackSettings(deckId: Long, settings: LocalDeckPlaybackSettings)
}
