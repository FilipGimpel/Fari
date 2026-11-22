package com.gimpel.fari.feature.deckimport.domain

import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportFileLocation
import com.gimpel.fari.core.domain.model.ImportNote
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PrepareAnkiImportTest {
    @Test
    fun `reads selected source and parses it into preview decks`() = runTest {
        var requestedLocation: ImportFileLocation? = null
        val source = object : AnkiExportSource {
            override suspend fun read(location: ImportFileLocation): String {
                requestedLocation = location
                return "anki text"
            }
        }
        val parser = object : AnkiExportParser {
            override fun parse(text: String): List<ImportDeck> {
                assertEquals("anki text", text)
                return listOf(ImportDeck("Italian", listOf(ImportNote(listOf("ciao"), emptySet(), null, null))))
            }
        }

        val preview = PrepareAnkiImportUseCase(source, parser, UnconfinedTestDispatcher(testScheduler))(
            ImportFileLocation("content://test/export.txt"),
        )

        assertEquals("content://test/export.txt", requestedLocation?.value)
        assertEquals("Italian", preview.single().name)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects exports with no notes`() = runTest {
        val source = object : AnkiExportSource {
            override suspend fun read(location: ImportFileLocation) = "empty"
        }
        val parser = object : AnkiExportParser {
            override fun parse(text: String) = emptyList<ImportDeck>()
        }

        PrepareAnkiImportUseCase(source, parser, UnconfinedTestDispatcher(testScheduler))(ImportFileLocation("uri"))
    }
}
