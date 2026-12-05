package com.gimpel.fari.feature.ocr.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SentenceSegmenterTest {
    private val segmenter = SentenceSegmenter()

    @Test
    fun `splits at sentence punctuation and keeps the punctuation`() {
        assertEquals(
            listOf("First sentence.", "A question?", "An exclamation!"),
            segmenter.split("First sentence. A question? An exclamation!"),
        )
    }

    @Test
    fun `trims whitespace around every sentence`() {
        assertEquals(
            listOf("First sentence.", "Second sentence."),
            segmenter.split("  First sentence.\n\t Second sentence.  \n"),
        )
    }

    @Test
    fun `does not split a sentence when OCR wraps it onto another line`() {
        assertEquals(
            listOf("This sentence wraps onto a second line."),
            segmenter.split("This sentence wraps\r\nonto a second line."),
        )
    }

    @Test
    fun `Works with a real life example #1`() {
        val text = """
            sono venuti dall'Italia anni fa per vivere in Inghilterra.
            Ma ancora ci parlano in italiano, così non lo scordiamo.
            Mio padre entra in camera mia. Mi guarda e vede
            che non sono ancora vestito.
            -Daniele! Perché non ti vesti?
            -Mi sono appena svegliato. Ho fatto la doccia cinque
            minuti fa e non sono ancora asciutto.
            Sbrigati! Vogliamo portarvi all'aeroporto. Ma devo
            andare al lavoro e ho poco tempo!
            -Non ti preoccupare, papà. Adesso mi vesto.
            Tua sorella
            dov'è?
            È in camera sua.
            Mio padre va nella camera di mia sorella per parlare
            con lei. Giulia lo guarda.
            Ciao, papà. Ti serve qualcosa?
            Sì, Giulia. Tuo fratello adesso si sta vestendo.
            Prendete questi.
            Mio padre le mostra una mazzetta di banconote.
            Giulia è molto sorpresa.
            Sono un sacco di soldi! - dice.
            Tua madre ed io abbiamo risparmiato parecchi
            soldi. Vogliamo darvi una piccola parte per il viaggio
            in Italia.
            -Grazie, papà. Vado a dirlo a Daniele.
            Giulia sta per uscire quando arrivo alla porta. Mio
            padre mi vede.
            Oh, Daniele!Sei qui! Ti sei già vestito! Questi soldi
            sono per tutti e due.
            Grazie, papà. Saranno molto utili!
            Adesso vostra madre ed io vi accompagniamo
            all'aeroporto in macchina. Andiamo!
        """.trimIndent()

        assertEquals(
            listOf(
                "sono venuti dall'Italia anni fa per vivere in Inghilterra.",
                "Ma ancora ci parlano in italiano, così non lo scordiamo.",
                "Mio padre entra in camera mia.",
                "Mi guarda e vede che non sono ancora vestito.",
                "-Daniele! Perché non ti vesti?",
                "-Mi sono appena svegliato.",
                "Ho fatto la doccia cinque minuti fa e non sono ancora asciutto.",
                "Sbrigati!",
                "Vogliamo portarvi all'aeroporto.",
                "Ma devo andare al lavoro e ho poco tempo!",
                "-Non ti preoccupare, papà.",
                "Adesso mi vesto.",
                "Tua sorella dov'è?",
                "È in camera sua.",
                "Mio padre va nella camera di mia sorella per parlare con lei.",
                "Giulia lo guarda.",
                "Ciao, papà.",
                "Ti serve qualcosa?",
                "Sì, Giulia.",
                "Tuo fratello adesso si sta vestendo.",
                "Prendete questi.",
                "Mio padre le mostra una mazzetta di banconote.",
                "Giulia è molto sorpresa.",
                "Sono un sacco di soldi! - dice.",
                "Tua madre ed io abbiamo risparmiato parecchi soldi.",
                "Vogliamo darvi una piccola parte per il viaggio in Italia.",
                "-Grazie, papà.",
                "Vado a dirlo a Daniele.",
                "Giulia sta per uscire quando arrivo alla porta.",
                "Mio padre mi vede.",
                "Oh, Daniele!",
                "Sei qui!",
                "Ti sei già vestito!",
                "Questi soldi sono per tutti e due.",
                "Grazie, papà.",
                "Saranno molto utili!",
                "Adesso vostra madre ed io vi accompagniamo all'aeroporto in macchina.",
                "Andiamo!"
            ),
            segmenter.split(text),
        )
    }

    @Test
    fun `splits a paragraph with wrapped prose and dialogue into sentences`() {
        val text = """
            First sentence. Is this a question?
            An exclamation!
            This sentence wraps
            onto the next line.
            - Wait for me.
            - I am coming!
        """.trimIndent()

        assertEquals(
            listOf(
                "First sentence.",
                "Is this a question?",
                "An exclamation!",
                "This sentence wraps onto the next line.",
                "- Wait for me.",
                "- I am coming!",
            ),
            segmenter.split(text),
        )
    }

    @Test
    fun `keeps text without ending punctuation as one sentence`() {
        assertEquals(listOf("A line of text"), segmenter.split("  A line of text  "))
    }

    @Test
    fun `returns no sentences for empty or whitespace-only text`() {
        assertEquals(emptyList<String>(), segmenter.split(""))
        assertEquals(emptyList<String>(), segmenter.split(" \n\t"))
    }
}
