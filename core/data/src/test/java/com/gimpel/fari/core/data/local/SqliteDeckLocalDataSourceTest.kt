package com.gimpel.fari.core.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SqliteDeckLocalDataSourceTest {
    @Test
    fun `creates deck and replaces same named deck without duplicating rows`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "test-${UUID.randomUUID()}.db"
        val dataSource = SqliteDeckLocalDataSource(context, databaseName)
        try {
            dataSource.replaceDecks(listOf(LocalDeck("Italian", listOf(card("ciao"), card("grazie")))))
            dataSource.replaceDecks(listOf(LocalDeck("Italian", listOf(card("arrivederci")))))

            assertEquals(listOf(LocalDeckSummary("Italian", 1, id = 1L)), dataSource.getDeckSummaries())
        } finally {
            dataSource.close()
            context.deleteDatabase(databaseName)
        }
    }

    private fun card(value: String) = LocalCard(listOf(value, "translation"), listOf("basic"), "Basic", value)
}
