package com.gimpel.fari.core.domain.model

data class ImportNote(
    val fields: List<String>,
    val tags: Set<String>,
    val noteType: String?,
    val guid: String?,
    val isPlainText: Boolean = false,
)

data class ImportDeck(
    val name: String,
    val notes: List<ImportNote>,
    val frontLanguageCode: String? = null,
    val backLanguageCode: String? = null,
) {
    val tagCounts: Map<String, Int>
        get() = notes.flatMap { it.tags }.groupingBy { it }.eachCount().toSortedMap()
}

data class DeckSummary(
    val name: String,
    val cardCount: Int,
    val id: Long = 0L,
    val frontLanguageCode: String? = null,
    val backLanguageCode: String? = null,
    val settings: DeckPlaybackSettings = DeckPlaybackSettings(),
    val tagCounts: Map<String, Int> = emptyMap(),
)

enum class CardOrder { SORTED, SHUFFLED }

enum class SideOrder { FRONT_THEN_BACK, BACK_THEN_FRONT }

enum class RepetitionMode { NONE, FIRST_FIRST_SECOND, FIRST_SECOND_FIRST }

data class DeckPlaybackSettings(
    val cardOrder: CardOrder = CardOrder.SORTED,
    val sideOrder: SideOrder = SideOrder.FRONT_THEN_BACK,
    val autoPlay: Boolean = false,
    val sidePauseMillis: Long = 1_000L,
    val cardPauseMillis: Long = 2_000L,
    val includedTags: Set<String> = emptySet(),
    val repetitionMode: RepetitionMode = RepetitionMode.NONE,
)

data class StudyCard(
    val id: Long,
    val frontText: String,
    val backText: String,
    val tags: Set<String> = emptySet(),
)

data class StudyDeck(
    val id: Long,
    val name: String,
    val frontLanguageCode: String?,
    val backLanguageCode: String?,
    val cards: List<StudyCard>,
    val settings: DeckPlaybackSettings = DeckPlaybackSettings(),
)

data class DeckImportSelection(
    val deck: ImportDeck,
    val enabled: Boolean = true,
    val excludedTags: Set<String> = emptySet(),
    val frontLanguageCode: String? = null,
    val backLanguageCode: String? = null,
) {
    val selectedNotes: List<ImportNote>
        get() = deck.notes.filter { note -> note.tags.none(excludedTags::contains) }
}

@JvmInline
value class ImportFileLocation(val value: String)
