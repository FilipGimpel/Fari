package com.gimpel.fari.core.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gimpel.fari.core.domain.model.CardOrder
import com.gimpel.fari.core.domain.model.RepetitionMode
import com.gimpel.fari.core.domain.model.SideOrder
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

            assertEquals(
                listOf(LocalDeckSummary("Italian", 1, id = 1L, tagCounts = mapOf("basic" to 1))),
                dataSource.getDeckSummaries(),
            )
        } finally {
            dataSource.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun `fresh database returns defaults and round trips saved settings and tags`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "test-${UUID.randomUUID()}.db"
        val dataSource = SqliteDeckLocalDataSource(context, databaseName)
        try {
            dataSource.replaceDecks(listOf(LocalDeck("Italian", listOf(card("ciao")))))
            val initial = dataSource.getDeckSummaries().single()
            assertEquals(LocalDeckPlaybackSettings(), initial.settings)
            assertEquals(mapOf("basic" to 1), initial.tagCounts)
            assertEquals(listOf("basic"), dataSource.getStudyDeck(initial.id)?.cards?.single()?.tags)

            val settings = LocalDeckPlaybackSettings(
                cardOrder = CardOrder.SHUFFLED,
                sideOrder = SideOrder.BACK_THEN_FRONT,
                autoPlay = true,
                sidePauseMillis = 500L,
                cardPauseMillis = 1_500L,
                includedTags = listOf("basic", "greetings"),
                repetitionMode = RepetitionMode.FIRST_SECOND_SECOND,
            )
            dataSource.updateDeckPlaybackSettings(initial.id, settings)

            assertEquals(settings, dataSource.getDeckSummaries().single().settings)
            assertEquals(settings, dataSource.getStudyDeck(initial.id)?.settings)

            val updatedSettings = settings.copy(autoPlay = false, includedTags = listOf("greetings"))
            dataSource.updateDeckPlaybackSettings(initial.id, updatedSettings)

            assertEquals(updatedSettings, dataSource.getDeckSummaries().single().settings)
            assertEquals(updatedSettings, dataSource.getStudyDeck(initial.id)?.settings)
        } finally {
            dataSource.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun `replacing same named deck keeps playback settings`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "test-${UUID.randomUUID()}.db"
        val dataSource = SqliteDeckLocalDataSource(context, databaseName)
        try {
            dataSource.replaceDecks(listOf(LocalDeck("Italian", listOf(card("ciao")))))
            val original = dataSource.getDeckSummaries().single()
            val settings = LocalDeckPlaybackSettings(autoPlay = true, includedTags = listOf("basic"))
            dataSource.updateDeckPlaybackSettings(original.id, settings)

            dataSource.replaceDecks(listOf(LocalDeck("Italian", listOf(card("grazie")))))

            val replaced = dataSource.getDeckSummaries().single()
            assertEquals(original.id, replaced.id)
            assertEquals(settings, replaced.settings)
        } finally {
            dataSource.close()
            context.deleteDatabase(databaseName)
        }
    }

    private fun card(value: String) = LocalCard(listOf(value, "translation"), listOf("basic"), "Basic", value)
}
