package com.gimpel.fari.feature.study.data

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import audio.soniqo.speech.KokoroPack
import audio.soniqo.speech.ModelManager
import audio.soniqo.speech.TtsModel
import com.gimpel.fari.feature.study.domain.TtsModelRepository
import com.gimpel.fari.feature.study.domain.TtsModelStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class KokoroModelStore(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher,
) : TtsModelRepository {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val enqueueMutex = Mutex()
    private val mutableStatus = MutableStateFlow<TtsModelStatus>(TtsModelStatus.Missing)

    override val status: StateFlow<TtsModelStatus> = mutableStatus.asStateFlow()

    init {
        scope.launch {
            if (isModelReady()) {
                mutableStatus.compareAndSet(TtsModelStatus.Missing, TtsModelStatus.Ready)
            }
            workManager.getWorkInfosForUniqueWorkFlow(InstallKokoroModelWork.WORK_NAME).collect { workInfos ->
                mutableStatus.value = statusFor(workInfos)
            }
        }
    }

    override suspend fun download() = enqueueMutex.withLock {
        if (isModelReady()) {
            mutableStatus.value = TtsModelStatus.Ready
            return@withLock
        }
        if (mutableStatus.value is TtsModelStatus.Downloading) return@withLock

        mutableStatus.value = TtsModelStatus.Downloading(progress = null)
        try {
            InstallKokoroModelWork.enqueue(appContext, ExistingWorkPolicy.REPLACE)
        } catch (error: Exception) {
            mutableStatus.value = TtsModelStatus.Failed(
                error.message ?: "Could not schedule Kokoro model download.",
            )
            throw error
        }
    }

    private suspend fun isModelReady() = withContext(ioDispatcher) {
        ModelManager.areTtsModelsReady(appContext, TTS_MODEL, kokoroPack = KokoroPack.MULTILINGUAL)
    }

    private suspend fun statusFor(workInfos: List<WorkInfo>): TtsModelStatus {
        val runTag = InstallKokoroModelWork.currentRunTag(appContext)
        val currentRun = if (runTag == null) emptyList() else workInfos.filter { runTag in it.tags }
        if (currentRun.isEmpty()) {
            val currentStatus = mutableStatus.value
            if (currentStatus is TtsModelStatus.Downloading || currentStatus is TtsModelStatus.Ready) {
                return currentStatus
            }
            return if (isModelReady()) TtsModelStatus.Ready else TtsModelStatus.Missing
        }

        val work = currentRun.first()
        if (work.state == WorkInfo.State.ENQUEUED || work.state == WorkInfo.State.RUNNING) {
            return TtsModelStatus.Downloading(work.progress.progressFraction())
        }
        if (isModelReady()) return TtsModelStatus.Ready
        if (work.state == WorkInfo.State.FAILED) {
            val message = work.outputData.getString(InstallKokoroModelWork.KEY_ERROR_MESSAGE)
                ?.takeIf(String::isNotBlank)
                ?: "The Kokoro voice model download failed."
            return TtsModelStatus.Failed(message)
        }
        return TtsModelStatus.Missing
    }

    private fun androidx.work.Data.progressFraction(): Float? {
        val total = getLong(InstallKokoroModelWork.KEY_TOTAL_BYTES, -1L)
        val done = getLong(InstallKokoroModelWork.KEY_DONE_BYTES, 0L)
        return if (total > 0L) (done.toFloat() / total).coerceIn(0f, 1f) else null
    }

    private companion object {
        val TTS_MODEL = TtsModel.KOKORO_SHORT_TURN
    }
}
