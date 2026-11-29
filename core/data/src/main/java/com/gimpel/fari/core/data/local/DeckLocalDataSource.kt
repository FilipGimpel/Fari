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
)

data class LocalStudyCard(val id: Long, val fields: List<String>)

data class LocalStudyDeck(
    val id: Long,
    val name: String,
    val frontLanguageCode: String?,
    val backLanguageCode: String?,
    val cards: List<LocalStudyCard>,
)

interface DeckLocalDataSource {
    fun getDeckSummaries(): List<LocalDeckSummary>
    fun getStudyDeck(deckId: Long): LocalStudyDeck?
    fun replaceDecks(decks: List<LocalDeck>)
}
