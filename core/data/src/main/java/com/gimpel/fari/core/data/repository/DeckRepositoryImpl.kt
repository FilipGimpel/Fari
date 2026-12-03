package com.gimpel.fari.core.data.repository

import android.text.Html
import com.gimpel.fari.core.data.local.DeckLocalDataSource
import com.gimpel.fari.core.data.local.LocalCard
import com.gimpel.fari.core.data.local.LocalDeck
import com.gimpel.fari.core.data.local.LocalDeckPlaybackSettings
import com.gimpel.fari.core.data.local.LocalStudyCard
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.StudyCard
import com.gimpel.fari.core.domain.model.StudyDeck
import com.gimpel.fari.core.domain.repository.DeckRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

class DeckRepositoryImpl(
    private val localDataSource: DeckLocalDataSource,
    private val ioDispatcher: CoroutineDispatcher,
) : DeckRepository {
    private val library = MutableStateFlow<List<DeckSummary>?>(null)

    override fun observeLibrary(): Flow<List<DeckSummary>> = flow {
        if (library.value == null) library.value = loadLibrary()
        emitAll(library.filterNotNull())
    }

    override suspend fun saveImportedDecks(decks: List<ImportDeck>) {
        withContext(ioDispatcher) {
            localDataSource.replaceDecks(decks.map { it.toLocalDeck() })
        }
        library.value = loadLibrary()
    }

    override suspend fun saveNewDeck(deck: ImportDeck): String = withContext(ioDispatcher) {
        val name = localDataSource.saveNewDeck(deck.toLocalDeck())
        // Publish the committed deck before cancellation can end the save call.
        library.value = readLibrary()
        ensureActive()
        name
    }

    private fun ImportDeck.toLocalDeck() = LocalDeck(
        name = name,
        cards = notes.map { note ->
            LocalCard(
                fields = note.fields,
                tags = note.tags.sorted(),
                noteType = note.noteType,
                guid = note.guid,
                isPlainText = note.isPlainText,
            )
        },
        frontLanguageCode = frontLanguageCode,
        backLanguageCode = backLanguageCode,
    )

    override suspend fun getStudyDeck(deckId: Long): StudyDeck? = withContext(ioDispatcher) {
        localDataSource.getStudyDeck(deckId)?.let { local ->
            StudyDeck(
                id = local.id,
                name = local.name,
                frontLanguageCode = local.frontLanguageCode,
                backLanguageCode = local.backLanguageCode,
                cards = local.cards.map { card ->
                    StudyCard(
                        id = card.id,
                        frontText = card.studyText(0),
                        backText = card.studyText(1),
                        tags = card.tags.toSet(),
                    )
                },
                settings = local.settings.toDomain(),
            )
        }
    }

    override suspend fun updateDeckPlaybackSettings(deckId: Long, settings: DeckPlaybackSettings) {
        withContext(ioDispatcher) {
            localDataSource.updateDeckPlaybackSettings(deckId, settings.toLocal())
        }
        library.value = loadLibrary()
    }

    private fun LocalStudyCard.studyText(fieldIndex: Int): String {
        val field = fields.getOrNull(fieldIndex).orEmpty()
        return if (isPlainText) field else field.toStudyText()
    }

    private fun String.toStudyText(): String = Html.fromHtml(this, Html.FROM_HTML_MODE_COMPACT)
        .toString()
        .replace(SOUND_REFERENCE, " ")
        .replace(WHITESPACE, " ")
        .trim()

    private suspend fun loadLibrary(): List<DeckSummary> = withContext(ioDispatcher) { readLibrary() }

    private fun readLibrary(): List<DeckSummary> = localDataSource.getDeckSummaries().map { local ->
        DeckSummary(
            name = local.name,
            cardCount = local.cardCount,
            id = local.id,
            frontLanguageCode = local.frontLanguageCode,
            backLanguageCode = local.backLanguageCode,
            settings = local.settings.toDomain(),
            tagCounts = local.tagCounts,
        )
    }

    private fun LocalDeckPlaybackSettings.toDomain() = DeckPlaybackSettings(
        cardOrder = cardOrder,
        sideOrder = sideOrder,
        autoPlay = autoPlay,
        sidePauseMillis = sidePauseMillis.coerceAtLeast(0L),
        cardPauseMillis = cardPauseMillis.coerceAtLeast(0L),
        includedTags = includedTags.toSet(),
        repetitionMode = repetitionMode,
    )

    private fun DeckPlaybackSettings.toLocal() = LocalDeckPlaybackSettings(
        cardOrder = cardOrder,
        sideOrder = sideOrder,
        autoPlay = autoPlay,
        sidePauseMillis = sidePauseMillis.coerceAtLeast(0L),
        cardPauseMillis = cardPauseMillis.coerceAtLeast(0L),
        includedTags = includedTags.sorted(),
        repetitionMode = repetitionMode,
    )

    private companion object {
        val SOUND_REFERENCE = Regex("\\[sound:[^\\]]+\\]", RegexOption.IGNORE_CASE)
        val WHITESPACE = Regex("\\s+")
    }
}
