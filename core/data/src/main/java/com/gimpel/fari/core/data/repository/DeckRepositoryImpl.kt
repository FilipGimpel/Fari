package com.gimpel.fari.core.data.repository

import com.gimpel.fari.core.data.local.DeckLocalDataSource
import com.gimpel.fari.core.data.local.LocalCard
import com.gimpel.fari.core.data.local.LocalDeck
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.repository.DeckRepository
import kotlinx.coroutines.CoroutineDispatcher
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
            localDataSource.replaceDecks(
                decks.map { deck ->
                    LocalDeck(
                        name = deck.name,
                        cards = deck.notes.map { note ->
                            LocalCard(
                                fields = note.fields,
                                tags = note.tags.sorted(),
                                noteType = note.noteType,
                                guid = note.guid,
                            )
                        },
                    )
                },
            )
        }
        library.value = loadLibrary()
    }

    private suspend fun loadLibrary(): List<DeckSummary> = withContext(ioDispatcher) {
        localDataSource.getDeckSummaries().map { local ->
            DeckSummary(name = local.name, cardCount = local.cardCount)
        }
    }
}
