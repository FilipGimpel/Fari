package com.gimpel.fari.feature.deckimport.data

import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import com.gimpel.fari.feature.deckimport.domain.AnkiExportParser

/** Parses the directives and tab-separated rows written by Anki's "Notes in Plain Text" export. */
class AnkiTextParser : AnkiExportParser {
    override fun parse(text: String): List<ImportDeck> {
        var separator = '\t'
        var tagsColumn: Int? = null
        var deckColumn: Int? = null
        var noteTypeColumn: Int? = null
        var guidColumn: Int? = null
        val rows = mutableListOf<String>()

        text.removePrefix("\uFEFF").lineSequence().forEach { rawLine ->
            val line = rawLine.trimEnd('\r')
            when {
                line.startsWith("#separator:", ignoreCase = true) -> {
                    separator = parseSeparator(line.substringAfter(':').trim())
                }
                line.startsWith("#tags column:", ignoreCase = true) -> tagsColumn = parseColumn(line)
                line.startsWith("#deck column:", ignoreCase = true) -> deckColumn = parseColumn(line)
                line.startsWith("#notetype column:", ignoreCase = true) -> noteTypeColumn = parseColumn(line)
                line.startsWith("#guid column:", ignoreCase = true) -> guidColumn = parseColumn(line)
                line.startsWith("#") || line.isBlank() -> Unit
                else -> rows += line
            }
        }

        val decks = linkedMapOf<String, MutableList<ImportNote>>()
        rows.forEach { row ->
            val columns = row.split(separator)
            fun metadata(column: Int?): String? = column
                ?.let { columns.getOrNull(it - 1) }
                ?.takeIf { it.isNotBlank() }

            val reservedColumns = setOfNotNull(tagsColumn, deckColumn, noteTypeColumn, guidColumn)
                .map { it - 1 }
                .toSet()
            val fields = columns.filterIndexed { index, _ -> index !in reservedColumns }
            if (fields.isEmpty() || fields.all(String::isBlank)) return@forEach

            val name = metadata(deckColumn)?.trim()?.takeIf(String::isNotEmpty) ?: "Imported deck"
            val tags = metadata(tagsColumn)
                ?.split(Regex("\\s+"))
                ?.filter(String::isNotBlank)
                ?.toSet()
                .orEmpty()
            decks.getOrPut(name) { mutableListOf() } += ImportNote(
                fields = fields,
                tags = tags,
                noteType = metadata(noteTypeColumn),
                guid = metadata(guidColumn),
            )
        }
        return decks.map { (name, notes) -> ImportDeck(name, notes) }
    }

    private fun parseColumn(line: String): Int? =
        line.substringAfter(':', "").trim().toIntOrNull()?.takeIf { it > 0 }

    private fun parseSeparator(value: String): Char = when (value.lowercase()) {
        "tab", "\\t" -> '\t'
        "comma", "," -> ','
        "semicolon", ";" -> ';'
        else -> value.singleOrNull() ?: '\t'
    }
}
