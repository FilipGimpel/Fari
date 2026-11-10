package com.gimpel.fari.feature.deckimport.data

import com.gimpel.fari.core.domain.model.ImportDeck
import org.junit.Assert.assertEquals
import org.junit.Test

class AnkiTextParserTest {
    private val parser = AnkiTextParser()

    @Test
    fun `groups notes by deck and removes metadata columns while preserving html`() {
        val content = listOf(
            "#separator:tab",
            "#html:true",
            "#tags column:3",
            "#deck column:4",
            "#notetype column:5",
            "#guid column:6",
            "<b>Buongiorno</b>\tGood morning\tgreetings easy\tItalian::Basics\tBasic\tguid-1",
            "<img src=\"sound.mp3\">Ciao\tHello\tgreetings\tItalian::Basics\tBasic (and reversed card)\tguid-2",
            "Guten Morgen\tGood morning\tbasics\tGerman::Basics\tBasic\tguid-3",
        ).joinToString("\n")

        val decks = parser.parse(content)

        assertEquals(listOf("Italian::Basics", "German::Basics"), decks.map(ImportDeck::name))
        assertEquals(listOf("<b>Buongiorno</b>", "Good morning"), decks.first().notes.first().fields)
        assertEquals(setOf("greetings", "easy"), decks.first().notes.first().tags)
        assertEquals("Basic", decks.first().notes.first().noteType)
        assertEquals("guid-1", decks.first().notes.first().guid)
        assertEquals(2, decks.first().notes.size)
    }

    @Test
    fun `falls back to a single imported deck when deck metadata is absent`() {
        val decks = parser.parse("#separator:tab\nFront\tBack")

        assertEquals("Imported deck", decks.single().name)
        assertEquals(listOf("Front", "Back"), decks.single().notes.single().fields)
    }
}
