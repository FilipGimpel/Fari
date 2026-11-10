package com.gimpel.fari.core.data.local

data class LocalCard(
    val fields: List<String>,
    val tags: List<String>,
    val noteType: String?,
    val guid: String?,
)

data class LocalDeck(val name: String, val cards: List<LocalCard>)

data class LocalDeckSummary(val name: String, val cardCount: Int)

interface DeckLocalDataSource {
    fun getDeckSummaries(): List<LocalDeckSummary>
    fun replaceDecks(decks: List<LocalDeck>)
}
