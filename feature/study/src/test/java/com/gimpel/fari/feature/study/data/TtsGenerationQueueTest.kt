package com.gimpel.fari.feature.study.data

import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.StudyCard
import com.gimpel.fari.core.domain.model.StudyDeck
import com.gimpel.fari.core.domain.model.TtsGenerationQueueState
import com.gimpel.fari.core.domain.model.TtsGenerationStatus
import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import com.gimpel.fari.core.domain.model.TtsModelStatus
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.core.domain.repository.TtsGenerationRepository
import com.gimpel.fari.core.domain.repository.TtsModelRepository
import com.gimpel.fari.feature.study.domain.SpeechAudioGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TtsGenerationQueueTest {
    @Test
    fun `promotes requested deck behind the active deck`() = runTest {
        val fixture = fixture(backgroundScope)
        runCurrent()
        fixture.repository.enqueueImportedDecks(listOf(1L, 2L, 3L))

        fixture.repository.enqueueDeck(3L)

        assertEquals(listOf(1L, 3L, 2L), fixture.workScheduler.chains.last())
        assertEquals(1L, fixture.repository.queueState.value.active?.deckId)
        assertEquals(listOf(3L, 2L), fixture.repository.queueState.value.upNext.map { it.deckId })
    }

    @Test
    fun `pause preserves active deck for resume`() = runTest {
        val fixture = fixture(backgroundScope)
        runCurrent()
        fixture.repository.enqueueImportedDecks(listOf(1L, 2L))
        fixture.audioGenerator.cached += "front 1" to "en"
        val cancelCountBeforePause = fixture.workScheduler.cancelCount

        fixture.repository.pause()

        assertEquals(TtsGenerationStatus.PAUSED, fixture.repository.queueState.value.active?.status)
        assertEquals(1, fixture.repository.queueState.value.active?.completedSegments)
        assertEquals(listOf(2L), fixture.repository.queueState.value.upNext.map { it.deckId })
        assertEquals(cancelCountBeforePause + 1, fixture.workScheduler.cancelCount)

        fixture.repository.resume(1L)

        assertEquals(listOf(1L, 2L), fixture.workScheduler.chains.last())
        assertEquals(TtsGenerationStatus.GENERATING, fixture.repository.queueState.value.active?.status)
    }

    @Test
    fun `stop returns not generated with no cached audio`() = runTest {
        val fixture = fixture(backgroundScope)
        runCurrent()
        fixture.repository.enqueueImportedDecks(listOf(1L))

        fixture.repository.stop()

        assertNull(fixture.repository.queueState.value.active)
        assertTrue(fixture.repository.queueState.value.upNext.isEmpty())
        assertTrue(fixture.repository.queueState.value.partiallyReady.isEmpty())
        assertTrue(fixture.repository.queueState.value.ready.isEmpty())
    }

    @Test
    fun `stop returns partial if any audio is cached`() = runTest {
        val fixture = fixture(backgroundScope)
        runCurrent()
        fixture.repository.enqueueImportedDecks(listOf(1L))
        fixture.audioGenerator.cached += "front 1" to "en"

        fixture.repository.stop()

        assertEquals(1L, fixture.repository.queueState.value.partiallyReady.single().deckId)
        assertEquals(1, fixture.repository.queueState.value.partiallyReady.single().completedSegments)
        assertEquals(2, fixture.repository.queueState.value.partiallyReady.single().totalSegments)
    }

    @Test
    fun `remove queued deck returns it to not generated`() = runTest {
        val fixture = fixture(backgroundScope)
        runCurrent()
        fixture.repository.enqueueImportedDecks(listOf(1L, 2L))

        fixture.repository.removeFromQueue(2L)

        assertEquals(listOf(1L), fixture.workScheduler.chains.last())
        assertEquals(1L, fixture.repository.queueState.value.active?.deckId)
        assertTrue(fixture.repository.queueState.value.upNext.isEmpty())
        assertTrue(fixture.repository.queueState.value.partiallyReady.isEmpty())
        assertTrue(fixture.repository.queueState.value.ready.isEmpty())
    }

    @Test
    fun `queues imported decks until the model is ready`() = runTest {
        val fixture = fixture(backgroundScope, modelStatus = TtsModelStatus.Missing)
        runCurrent()
        fixture.repository.enqueueImportedDecks(listOf(1L, 2L))

        assertTrue(fixture.workScheduler.chains.isEmpty())
        assertNull(fixture.repository.queueState.value.active)
        assertEquals(listOf(1L, 2L), fixture.repository.queueState.value.upNext.map { it.deckId })

        fixture.modelRepository.mutableStatus.value = TtsModelStatus.Ready
        runCurrent()

        assertEquals(listOf(1L, 2L), fixture.workScheduler.chains.last())
        assertEquals(1L, fixture.repository.queueState.value.active?.deckId)
    }

    @Test
    fun `restores queued requests after process restart`() = runTest {
        val store = RecordingTtsGenerationQueueStore()
        val first = fixture(backgroundScope, modelStatus = TtsModelStatus.Missing, store = store)
        runCurrent()
        first.repository.enqueueImportedDecks(listOf(2L, 1L))
        val restored = fixture(backgroundScope, store = store)

        runCurrent()

        assertEquals(listOf(2L, 1L), restored.workScheduler.chains.last())
        assertEquals(2L, restored.repository.queueState.value.active?.deckId)
        assertEquals(listOf(1L), restored.repository.queueState.value.upNext.map { it.deckId })
    }

    @Test
    fun `reimport recalculates generation progress from current audio`() = runTest {
        val fixture = fixture(backgroundScope, modelStatus = TtsModelStatus.Missing)
        runCurrent()
        fixture.repository.enqueueImportedDecks(listOf(1L))
        fixture.audioGenerator.cached += "front 1" to "en"

        fixture.repository.enqueueImportedDecks(listOf(1L))

        assertEquals(1, fixture.repository.queueState.value.upNext.single().completedSegments)
        assertEquals(2, fixture.repository.queueState.value.upNext.single().totalSegments)

        fixture.audioGenerator.cached += "back 1" to "it"
        fixture.repository.enqueueImportedDecks(listOf(1L))

        assertTrue(fixture.repository.queueState.value.upNext.isEmpty())
        assertEquals(1L, fixture.repository.queueState.value.ready.single().deckId)
        assertEquals(2, fixture.repository.queueState.value.ready.single().completedSegments)
    }

    @Test
    fun `refreshes library readiness when playback adds cached audio`() = runTest {
        val fixture = fixture(backgroundScope, modelStatus = TtsModelStatus.Missing)
        runCurrent()
        assertTrue(fixture.repository.queueState.value.partiallyReady.isEmpty())
        val cacheChecksBeforeChange = fixture.audioGenerator.checked.size

        fixture.audioGenerator.cached += "front 1" to "en"
        fixture.cacheChanges.emit(TtsAudioCacheChange("front 1", "en"))
        runCurrent()

        assertEquals(cacheChecksBeforeChange, fixture.audioGenerator.checked.size)
        assertEquals(1L, fixture.repository.queueState.value.partiallyReady.single().deckId)
        assertEquals(1, fixture.repository.queueState.value.partiallyReady.single().completedSegments)

        fixture.cacheChanges.emit(TtsAudioCacheChange("front 1", "en"))
        runCurrent()

        assertEquals(1, fixture.repository.queueState.value.partiallyReady.single().completedSegments)
    }

    @Test
    fun `keeps persisted queue when scheduling fails and retries on model update`() = runTest {
        val fixture = fixture(backgroundScope)
        runCurrent()
        fixture.workScheduler.failNextReplacement = true

        fixture.repository.enqueueImportedDecks(listOf(1L))

        assertEquals(listOf(1L), fixture.store.stored.deckIds)
        assertTrue(fixture.workScheduler.chains.isEmpty())

        fixture.modelRepository.mutableStatus.value = TtsModelStatus.Missing
        runCurrent()
        fixture.modelRepository.mutableStatus.value = TtsModelStatus.Ready
        runCurrent()

        assertEquals(listOf(1L), fixture.workScheduler.chains.last())
    }

    @Test
    fun `shows active work progress`() = runTest {
        val fixture = fixture(backgroundScope)
        runCurrent()
        fixture.repository.enqueueImportedDecks(listOf(1L))
        fixture.workScheduler.emit(
            TtsGenerationWorkInfo(
                deckId = 1L,
                status = TtsGenerationWorkStatus.RUNNING,
                completedSegments = 1,
                totalSegments = 2,
            ),
        )
        runCurrent()

        assertEquals(1, fixture.repository.queueState.value.active?.completedSegments)
        assertEquals(2, fixture.repository.queueState.value.active?.totalSegments)
    }

    private fun fixture(
        scope: CoroutineScope,
        modelStatus: TtsModelStatus = TtsModelStatus.Ready,
        store: RecordingTtsGenerationQueueStore = RecordingTtsGenerationQueueStore(),
    ): Fixture {
        val decks = listOf(1L, 2L, 3L).map(::deck)
        val modelRepository = RecordingTtsModelRepository(modelStatus)
        val workScheduler = RecordingTtsGenerationWorkScheduler()
        val audioGenerator = RecordingSpeechAudioGenerator()
        val cacheChanges = MutableSharedFlow<TtsAudioCacheChange>(extraBufferCapacity = 1)
        val repository = TtsGenerationRepositoryImpl(
            queueStore = store,
            workScheduler = workScheduler,
            modelRepository = modelRepository,
            deckRepository = RecordingDeckRepository(decks),
            audioGenerator = audioGenerator,
            cacheChanges = cacheChanges,
            ioDispatcher = scope.coroutineContext[ContinuationInterceptor] as CoroutineDispatcher,
            scope = scope,
        )
        return Fixture(repository, workScheduler, modelRepository, audioGenerator, store, cacheChanges)
    }

    private fun deck(id: Long) = StudyDeck(
        id = id,
        name = "Deck $id",
        frontLanguageCode = "en",
        backLanguageCode = "it",
        cards = listOf(StudyCard(id, "front $id", "back $id")),
        settings = DeckPlaybackSettings(),
    )

    private data class Fixture(
        val repository: TtsGenerationRepository,
        val workScheduler: RecordingTtsGenerationWorkScheduler,
        val modelRepository: RecordingTtsModelRepository,
        val audioGenerator: RecordingSpeechAudioGenerator,
        val store: RecordingTtsGenerationQueueStore,
        val cacheChanges: MutableSharedFlow<TtsAudioCacheChange>,
    )

    private class RecordingDeckRepository(decks: List<StudyDeck>) : DeckRepository {
        private val decksById = decks.associateBy(StudyDeck::id)
        private val summaries = decks.map { DeckSummary(it.name, it.cards.size, it.id) }
        private val library = MutableStateFlow(summaries)

        override fun observeLibrary(): Flow<List<DeckSummary>> = library.asStateFlow()
        override suspend fun getStudyDeck(deckId: Long): StudyDeck? = decksById[deckId]
        override suspend fun saveImportedDecks(decks: List<ImportDeck>) = Unit
        override suspend fun saveNewDeck(deck: ImportDeck): String = deck.name
        override suspend fun updateDeckPlaybackSettings(deckId: Long, settings: DeckPlaybackSettings) = Unit
    }

    private class RecordingTtsModelRepository(initialStatus: TtsModelStatus) : TtsModelRepository {
        val mutableStatus = MutableStateFlow(initialStatus)
        override val status: StateFlow<TtsModelStatus> = mutableStatus.asStateFlow()
        override suspend fun download(policy: TtsModelDownloadPolicy) = Unit
    }

    private class RecordingSpeechAudioGenerator : SpeechAudioGenerator {
        val cached = mutableSetOf<Pair<String, String>>()
        val checked = mutableListOf<Pair<String, String>>()
        override suspend fun hasAudio(text: String, languageCode: String): Boolean {
            checked += text to languageCode
            return text to languageCode in cached
        }
        override suspend fun generate(text: String, languageCode: String) { cached += text to languageCode }
    }

    private class RecordingTtsGenerationQueueStore : TtsGenerationQueueStore {
        var stored = TtsGenerationQueueLedger()
        override fun read(): TtsGenerationQueueLedger = stored
        override fun write(ledger: TtsGenerationQueueLedger) { stored = ledger }
    }

    private class RecordingTtsGenerationWorkScheduler : TtsGenerationWorkScheduler {
        private val mutableWorkInfos = MutableStateFlow(emptyList<TtsGenerationWorkInfo>())
        override val workInfos = mutableWorkInfos.asStateFlow()
        val chains = mutableListOf<List<Long>>()
        var cancelCount = 0
        var failNextReplacement = false

        override suspend fun replaceChain(deckIds: List<Long>) {
            if (failNextReplacement) {
                failNextReplacement = false
                error("WorkManager unavailable")
            }
            chains += deckIds
        }
        override suspend fun cancel() { cancelCount++ }
        fun emit(vararg infos: TtsGenerationWorkInfo) { mutableWorkInfos.value = infos.toList() }
    }
}
