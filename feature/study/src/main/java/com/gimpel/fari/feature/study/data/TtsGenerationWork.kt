package com.gimpel.fari.feature.study.data

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkContinuation
import androidx.work.workDataOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.File
import java.util.UUID

internal data class TtsGenerationWorkInfo(
    val deckId: Long,
    val status: TtsGenerationWorkStatus,
    val completedSegments: Int,
    val totalSegments: Int,
)

internal enum class TtsGenerationWorkStatus {
    ENQUEUED,
    BLOCKED,
    RUNNING,
    SUCCEEDED,
    FAILED,
    CANCELLED,
}

internal interface TtsGenerationWorkScheduler {
    val workInfos: Flow<List<TtsGenerationWorkInfo>>

    suspend fun replaceChain(deckIds: List<Long>)

    suspend fun cancel()
}

internal class WorkManagerTtsGenerationWorkScheduler(context: Context) : TtsGenerationWorkScheduler {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)

    override val workInfos: Flow<List<TtsGenerationWorkInfo>> =
        workManager.getWorkInfosForUniqueWorkFlow(TtsGenerationWork.WORK_NAME)
            .map { workInfos ->
                val runTag = currentRunTag()
                if (runTag == null) emptyList() else workInfos
                    .filter { runTag in it.tags }
                    .mapNotNull { it.toGenerationWorkInfo() }
            }
            .distinctUntilChanged()

    override suspend fun replaceChain(deckIds: List<Long>) {
        if (deckIds.isEmpty()) {
            cancel()
            return
        }
        val runTag = TtsGenerationWork.RUN_TAG_PREFIX + UUID.randomUUID().toString()
        saveCurrentRunTag(runTag)
        val requests = deckIds.map { deckId ->
            OneTimeWorkRequestBuilder<TtsDeckGenerationWorker>()
                .setInputData(workDataOf(TtsGenerationWork.KEY_DECK_ID to deckId))
                .addTag(TtsGenerationWork.WORK_TAG)
                .addTag(TtsGenerationWork.deckTag(deckId))
                .addTag(runTag)
                .build()
        }
        var continuation: WorkContinuation = workManager.beginUniqueWork(
            TtsGenerationWork.WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            requests.first(),
        )
        requests.drop(1).forEach { request -> continuation = continuation.then(request) }
        continuation.enqueue()
    }

    override suspend fun cancel() {
        currentRunFile().delete()
        workManager.cancelUniqueWork(TtsGenerationWork.WORK_NAME)
    }

    private fun WorkInfo.toGenerationWorkInfo(): TtsGenerationWorkInfo? {
        val deckId = tags.asSequence()
            .firstNotNullOfOrNull(TtsGenerationWork::deckIdFromTag)
            ?: return null
        return TtsGenerationWorkInfo(
            deckId = deckId,
            status = state.toGenerationWorkStatus(),
            completedSegments = progress.getInt(TtsGenerationWork.KEY_COMPLETED_SEGMENTS, 0),
            totalSegments = progress.getInt(TtsGenerationWork.KEY_TOTAL_SEGMENTS, 0),
        )
    }

    private fun WorkInfo.State.toGenerationWorkStatus() = when (this) {
        WorkInfo.State.ENQUEUED -> TtsGenerationWorkStatus.ENQUEUED
        WorkInfo.State.BLOCKED -> TtsGenerationWorkStatus.BLOCKED
        WorkInfo.State.RUNNING -> TtsGenerationWorkStatus.RUNNING
        WorkInfo.State.SUCCEEDED -> TtsGenerationWorkStatus.SUCCEEDED
        WorkInfo.State.FAILED -> TtsGenerationWorkStatus.FAILED
        WorkInfo.State.CANCELLED -> TtsGenerationWorkStatus.CANCELLED
    }

    private fun currentRunTag(): String? = runCatching { currentRunFile().readText() }
        .getOrNull()
        ?.takeIf(String::isNotBlank)

    private fun saveCurrentRunTag(tag: String) {
        val file = currentRunFile()
        file.parentFile?.let { parent -> check(parent.isDirectory || parent.mkdirs()) }
        file.writeText(tag)
    }

    private fun currentRunFile() = File(appContext.noBackupFilesDir, TtsGenerationWork.RUN_TAG_FILE)
}

internal object TtsGenerationWork {
    const val WORK_NAME = "tts-deck-audio-generation"
    const val WORK_TAG = "tts-deck-audio"
    const val KEY_DECK_ID = "deck_id"
    const val KEY_COMPLETED_SEGMENTS = "completed_segments"
    const val KEY_TOTAL_SEGMENTS = "total_segments"
    const val KEY_ERROR_MESSAGE = "error_message"
    const val INVALID_DECK_ID = Long.MIN_VALUE

    const val RUN_TAG_PREFIX = "tts-deck-audio-run-"
    const val RUN_TAG_FILE = "speech-models/tts-generation-current-run"
    private const val DECK_TAG_PREFIX = "tts-deck-audio-deck-"

    fun deckTag(deckId: Long) = DECK_TAG_PREFIX + deckId

    fun deckIdFromTag(tag: String): Long? = tag
        .takeIf { it.startsWith(DECK_TAG_PREFIX) }
        ?.removePrefix(DECK_TAG_PREFIX)
        ?.toLongOrNull()
}
