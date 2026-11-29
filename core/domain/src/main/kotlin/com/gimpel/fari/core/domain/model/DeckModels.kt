package com.gimpel.fari.core.domain.model

data class ImportNote(
    val fields: List<String>,
    val tags: Set<String>,
    val noteType: String?,
    val guid: String?,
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
)

data class StudyCard(
    val id: Long,
    val frontText: String,
    val backText: String,
)

data class StudyDeck(
    val id: Long,
    val name: String,
    val frontLanguageCode: String?,
    val backLanguageCode: String?,
    val cards: List<StudyCard>,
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
