package com.gimpel.fari.core.domain.model

enum class TtsGenerationStatus {
    NOT_GENERATED,
    QUEUED,
    GENERATING,
    PAUSED,
    PARTIALLY_READY,
    READY,
}

data class TtsGenerationItemState(
    val deckId: Long,
    val status: TtsGenerationStatus,
    val completedSegments: Int,
    val totalSegments: Int,
)

data class TtsGenerationQueueState(
    val active: TtsGenerationItemState? = null,
    val upNext: List<TtsGenerationItemState> = emptyList(),
    val partiallyReady: List<TtsGenerationItemState> = emptyList(),
    val ready: List<TtsGenerationItemState> = emptyList(),
)
