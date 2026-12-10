package com.gimpel.fari.feature.study.data

import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.TtsGenerationItemState
import com.gimpel.fari.core.domain.model.TtsGenerationQueueState
import com.gimpel.fari.core.domain.model.TtsGenerationStatus
import com.gimpel.fari.core.domain.model.TtsModelStatus
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.core.domain.repository.TtsGenerationRepository
import com.gimpel.fari.core.domain.repository.TtsModelRepository
import com.gimpel.fari.feature.study.domain.SpeechAudioGenerator
import com.gimpel.fari.feature.study.domain.StudyDeckSpeechSegment
import com.gimpel.fari.feature.study.domain.speechSegments
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber

internal class TtsGenerationRepositoryImpl(
    private val queueStore: TtsGenerationQueueStore,
    private val workScheduler: TtsGenerationWorkScheduler,
    private val modelRepository: TtsModelRepository,
    private val deckRepository: DeckRepository,
    private val audioGenerator: SpeechAudioGenerator,
    private val cacheChanges: Flow<TtsAudioCacheChange>,
    private val ioDispatcher: CoroutineDispatcher,
    scope: CoroutineScope,
) : TtsGenerationRepository {
    private val mutex = Mutex()
    private val mutableQueueState = MutableStateFlow(TtsGenerationQueueState())
    private var ledger = queueStore.read().normalized()
    private var modelStatus = modelRepository.status.value
    private var libraryDecks = emptyList<DeckSummary>()
    private val progressByDeck = mutableMapOf<Long, SegmentProgress>()
    private val segmentCountsByDeck = mutableMapOf<Long, Map<StudyDeckSpeechSegment, Int>>()
    private val cachedSegmentsByDeck = mutableMapOf<Long, Set<StudyDeckSpeechSegment>>()
    private val deckIdsBySpeechSegment = mutableMapOf<StudyDeckSpeechSegment, MutableSet<Long>>()
    private val workInfoByDeck = mutableMapOf<Long, TtsGenerationWorkInfo>()

    override val queueState: StateFlow<TtsGenerationQueueState> = mutableQueueState.asStateFlow()

    init {
        scope.launch {
            modelRepository.status.collect { status ->
                mutex.withLock {
                    val stoppedBeingReady = modelStatus is TtsModelStatus.Ready && status !is TtsModelStatus.Ready
                    modelStatus = status
                    if (status is TtsModelStatus.Ready || stoppedBeingReady) rebuildWorkLocked()
                    publishQueueStateLocked()
                }
            }
        }
        scope.launch {
            deckRepository.observeLibrary().collect { decks ->
                mutex.withLock {
                    libraryDecks = decks
                    val validDeckIds = decks.mapTo(mutableSetOf(), DeckSummary::id)
                    cachedSegmentsByDeck.keys.filterNot(validDeckIds::contains).forEach(::removeDeckSegmentsLocked)
                    val remainingIds = ledger.deckIds.filter(validDeckIds::contains)
                    if (remainingIds != ledger.deckIds) {
                        ledger = ledger.copy(
                            deckIds = remainingIds,
                            pausedDeckId = ledger.pausedDeckId?.takeIf(validDeckIds::contains),
                        )
                        persistLedgerLocked()
                        rebuildWorkLocked()
                    }
                    decks.forEach { summary -> progressByDeck[summary.id] = readProgress(summary.id) }
                    publishQueueStateLocked()
                }
            }
        }
        scope.launch {
            cacheChanges.collect { change ->
                mutex.withLock {
                    val segment = StudyDeckSpeechSegment(change.text, change.languageCode)
                    deckIdsBySpeechSegment[segment].orEmpty().forEach { deckId ->
                        val cachedSegments = cachedSegmentsByDeck[deckId].orEmpty()
                        if (segment !in cachedSegments) {
                            val segmentCount = segmentCountsByDeck[deckId]?.get(segment) ?: 0
                            val progress = progressByDeck[deckId] ?: return@forEach
                            cachedSegmentsByDeck[deckId] = cachedSegments + segment
                            progressByDeck[deckId] = progress.copy(
                                completedSegments = (progress.completedSegments + segmentCount)
                                    .coerceAtMost(progress.totalSegments),
                            )
                        }
                    }
                    publishQueueStateLocked()
                }
            }
        }
        scope.launch {
            workScheduler.workInfos.collect { infos ->
                mutex.withLock { consumeWorkInfosLocked(infos) }
            }
        }
    }

    override suspend fun enqueueImportedDecks(deckIds: List<Long>) = withContext(ioDispatcher) {
        mutex.withLock {
            val requested = ledger.deckIds.toMutableList()
            deckIds.distinct().forEach { deckId ->
                val progress = readProgress(deckId)
                progressByDeck[deckId] = progress
                if (progress.isComplete) {
                    requested.remove(deckId)
                } else if (deckId !in requested) {
                    requested += deckId
                }
            }
            updateLedgerLocked(requested, ledger.pausedDeckId)
            rebuildWorkLocked()
            publishQueueStateLocked()
        }
    }

    override suspend fun enqueueDeck(deckId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            enqueueWithPriorityLocked(deckId)
            rebuildWorkLocked()
            publishQueueStateLocked()
        }
    }

    override suspend fun removeFromQueue(deckId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val requested = ledger.deckIds.filterNot { it == deckId }
            updateLedgerLocked(requested, ledger.pausedDeckId?.takeUnless { it == deckId })
            progressByDeck[deckId] = readProgress(deckId)
            rebuildWorkLocked()
            publishQueueStateLocked()
        }
    }

    override suspend fun pause() = withContext(ioDispatcher) {
        mutex.withLock {
            val activeDeckId = ledger.deckIds.firstOrNull()?.takeIf { modelStatus is TtsModelStatus.Ready }
                ?: return@withLock
            updateLedgerLocked(ledger.deckIds, activeDeckId)
            cancelWorkLocked()
            progressByDeck[activeDeckId] = readProgress(activeDeckId)
            publishQueueStateLocked()
        }
    }

    override suspend fun stop() = withContext(ioDispatcher) {
        mutex.withLock {
            val activeDeckId = ledger.deckIds.firstOrNull() ?: return@withLock
            updateLedgerLocked(ledger.deckIds.drop(1), ledger.pausedDeckId?.takeUnless { it == activeDeckId })
            progressByDeck[activeDeckId] = readProgress(activeDeckId)
            rebuildWorkLocked()
            publishQueueStateLocked()
        }
    }

    override suspend fun resume(deckId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val progress = readProgress(deckId)
            progressByDeck[deckId] = progress
            if (progress.isComplete) {
                updateLedgerLocked(ledger.deckIds.filterNot { it == deckId }, ledger.pausedDeckId?.takeUnless { it == deckId })
            } else if (ledger.pausedDeckId == deckId && ledger.deckIds.firstOrNull() == deckId) {
                updateLedgerLocked(ledger.deckIds, null)
            } else {
                enqueueWithPriorityLocked(deckId)
            }
            rebuildWorkLocked()
            publishQueueStateLocked()
        }
    }

    private suspend fun enqueueWithPriorityLocked(deckId: Long) {
        val progress = readProgress(deckId)
        progressByDeck[deckId] = progress
        if (progress.isComplete) {
            updateLedgerLocked(ledger.deckIds.filterNot { it == deckId }, ledger.pausedDeckId?.takeUnless { it == deckId })
            return
        }

        val previous = ledger.deckIds
        val activeDeckId = previous.firstOrNull()?.takeIf {
            modelStatus is TtsModelStatus.Ready || ledger.pausedDeckId == it
        }
        val withoutRequested = previous.filterNot { it == deckId }
        val prioritized = if (activeDeckId == null || activeDeckId == deckId) {
            listOf(deckId) + withoutRequested
        } else {
            listOf(activeDeckId, deckId) + withoutRequested.filterNot { it == activeDeckId }
        }
        updateLedgerLocked(prioritized, ledger.pausedDeckId?.takeIf { it in prioritized })
    }

    private suspend fun consumeWorkInfosLocked(infos: List<TtsGenerationWorkInfo>) {
        workInfoByDeck.clear()
        infos.forEach { workInfoByDeck[it.deckId] = it }
        val activeDeckId = ledger.deckIds.firstOrNull()
        if (activeDeckId == null || ledger.pausedDeckId == activeDeckId) {
            publishQueueStateLocked()
            return
        }

        when (workInfoByDeck[activeDeckId]?.status) {
            TtsGenerationWorkStatus.SUCCEEDED -> {
                progressByDeck[activeDeckId] = readProgress(activeDeckId)
                updateLedgerLocked(ledger.deckIds.drop(1), null)
                publishQueueStateLocked()
            }
            TtsGenerationWorkStatus.FAILED, TtsGenerationWorkStatus.CANCELLED -> {
                progressByDeck[activeDeckId] = readProgress(activeDeckId)
                updateLedgerLocked(ledger.deckIds.drop(1), null)
                rebuildWorkLocked()
                publishQueueStateLocked()
            }
            else -> publishQueueStateLocked()
        }
    }

    private suspend fun readProgress(deckId: Long): SegmentProgress {
        val deck = deckRepository.getStudyDeck(deckId) ?: run {
            replaceDeckSegmentsLocked(deckId, emptyMap(), emptySet())
            return SegmentProgress()
        }
        val segments = deck.speechSegments()
        var completed = 0
        val cachedSegments = mutableSetOf<StudyDeckSpeechSegment>()
        segments.forEach { segment ->
            if (audioGenerator.hasAudio(segment.text, segment.languageCode)) {
                completed++
                cachedSegments += segment
            }
        }
        replaceDeckSegmentsLocked(deckId, segments.groupingBy { it }.eachCount(), cachedSegments)
        return SegmentProgress(completed, segments.size)
    }

    private fun replaceDeckSegmentsLocked(
        deckId: Long,
        segmentCounts: Map<StudyDeckSpeechSegment, Int>,
        cachedSegments: Set<StudyDeckSpeechSegment>,
    ) {
        segmentCountsByDeck.remove(deckId)?.keys?.forEach { segment ->
            deckIdsBySpeechSegment[segment]?.let { deckIds ->
                deckIds.remove(deckId)
                if (deckIds.isEmpty()) deckIdsBySpeechSegment.remove(segment)
            }
        }
        if (segmentCounts.isNotEmpty()) {
            segmentCountsByDeck[deckId] = segmentCounts
            segmentCounts.keys.forEach { segment ->
                deckIdsBySpeechSegment.getOrPut(segment) { mutableSetOf() } += deckId
            }
        }
        cachedSegmentsByDeck[deckId] = cachedSegments
    }

    private fun removeDeckSegmentsLocked(deckId: Long) {
        replaceDeckSegmentsLocked(deckId, emptyMap(), emptySet())
        cachedSegmentsByDeck.remove(deckId)
    }

    private suspend fun rebuildWorkLocked() {
        if (modelStatus !is TtsModelStatus.Ready || ledger.pausedDeckId != null || ledger.deckIds.isEmpty()) {
            cancelWorkLocked()
            return
        }
        runCatching { workScheduler.replaceChain(ledger.deckIds) }
            .onFailure { Timber.e(it, "Could not schedule speech generation; the saved queue will be retried.") }
    }

    private suspend fun cancelWorkLocked() {
        runCatching { workScheduler.cancel() }
            .onFailure { Timber.e(it, "Could not cancel speech generation work.") }
    }

    private fun updateLedgerLocked(deckIds: List<Long>, pausedDeckId: Long?) {
        val normalized = TtsGenerationQueueLedger(
            deckIds = deckIds.distinct(),
            pausedDeckId = pausedDeckId?.takeIf { it in deckIds },
        )
        if (ledger != normalized) {
            ledger = normalized
            persistLedgerLocked()
        }
    }

    private fun persistLedgerLocked() = queueStore.write(ledger)

    private fun TtsGenerationQueueLedger.normalized() = copy(
        deckIds = deckIds.distinct(),
        pausedDeckId = pausedDeckId?.takeIf { it in deckIds },
    )

    private fun publishQueueStateLocked() {
        val queuedIds = ledger.deckIds.toSet()
        val activeDeckId = ledger.deckIds.firstOrNull()?.takeIf { modelStatus is TtsModelStatus.Ready }
        val activeItem = activeDeckId?.let { deckId ->
            val progress = workInfoByDeck[deckId]
                ?.takeIf { it.status == TtsGenerationWorkStatus.RUNNING }
                ?.let { SegmentProgress(it.completedSegments, it.totalSegments) }
                ?: progressByDeck[deckId]
                ?: SegmentProgress()
            TtsGenerationItemState(
                deckId = deckId,
                status = if (ledger.pausedDeckId == deckId) TtsGenerationStatus.PAUSED else TtsGenerationStatus.GENERATING,
                completedSegments = progress.completedSegments,
                totalSegments = progress.totalSegments,
            )
        }
        val upNextIds = if (activeDeckId == null) ledger.deckIds else ledger.deckIds.drop(1)
        val upNext = upNextIds.map { deckId ->
            val progress = progressByDeck[deckId] ?: SegmentProgress()
            TtsGenerationItemState(deckId, TtsGenerationStatus.QUEUED, progress.completedSegments, progress.totalSegments)
        }
        val partial = mutableListOf<TtsGenerationItemState>()
        val ready = mutableListOf<TtsGenerationItemState>()
        libraryDecks.forEach { deck ->
            if (deck.id in queuedIds) return@forEach
            val progress = progressByDeck[deck.id] ?: return@forEach
            when {
                progress.isComplete -> ready += TtsGenerationItemState(
                    deck.id,
                    TtsGenerationStatus.READY,
                    progress.completedSegments,
                    progress.totalSegments,
                )
                progress.completedSegments > 0 -> partial += TtsGenerationItemState(
                    deck.id,
                    TtsGenerationStatus.PARTIALLY_READY,
                    progress.completedSegments,
                    progress.totalSegments,
                )
            }
        }
        mutableQueueState.value = TtsGenerationQueueState(activeItem, upNext, partial, ready)
    }

    private data class SegmentProgress(
        val completedSegments: Int = 0,
        val totalSegments: Int = 0,
    ) {
        val isComplete: Boolean get() = completedSegments >= totalSegments
    }
}
