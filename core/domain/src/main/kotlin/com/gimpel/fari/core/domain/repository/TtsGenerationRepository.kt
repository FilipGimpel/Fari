package com.gimpel.fari.core.domain.repository

import com.gimpel.fari.core.domain.model.TtsGenerationQueueState
import kotlinx.coroutines.flow.StateFlow

interface TtsGenerationRepository {
    val queueState: StateFlow<TtsGenerationQueueState>

    suspend fun enqueueImportedDecks(deckIds: List<Long>)
    suspend fun enqueueDeck(deckId: Long)
    suspend fun removeFromQueue(deckId: Long)
    suspend fun pause()
    suspend fun stop()
    suspend fun resume(deckId: Long)
}
