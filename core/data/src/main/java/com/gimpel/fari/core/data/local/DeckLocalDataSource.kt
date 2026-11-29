package com.gimpel.fari.core.data.local

data class LocalCard(
    val fields: List<String>,
    val tags: List<String>,
    val noteType: String?,
    val guid: String?,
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
    val cardOrder: String = "SORTED",
    val sideOrder: String = "FRONT_THEN_BACK",
    val autoPlay: Boolean = false,
    val sidePauseMillis: Long = 1_000L,
    val cardPauseMillis: Long = 2_000L,
    val includedTags: List<String> = emptyList(),
    val repetitionMode: String = "NONE",
)

data class LocalStudyCard(val id: Long, val fields: List<String>, val tags: List<String> = emptyList())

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
    fun updateDeckPlaybackSettings(deckId: Long, settings: LocalDeckPlaybackSettings)
}
