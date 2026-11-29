package com.gimpel.fari.feature.study.data

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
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
import java.io.File

internal class SupertonicModelStore(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher,
) : TtsModelRepository {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val enqueueMutex = Mutex()
    private val mutableStatus = MutableStateFlow(initialStatus())

    override val status: StateFlow<TtsModelStatus> = mutableStatus.asStateFlow()

    init {
        scope.launch {
            workManager.getWorkInfosForUniqueWorkFlow(InstallSupertonicModelWork.WORK_NAME).collect { workInfos ->
                mutableStatus.value = statusFor(workInfos)
            }
        }
    }

    override suspend fun download() = enqueueMutex.withLock {
        if (withContext(ioDispatcher) { SupertonicModelFiles.isInstalled(appContext) }) {
            mutableStatus.value = TtsModelStatus.Ready
            return@withLock
        }
        if (mutableStatus.value is TtsModelStatus.Downloading || mutableStatus.value is TtsModelStatus.Extracting) {
            return@withLock
        }
        mutableStatus.value = TtsModelStatus.Downloading(progress = null)
        InstallSupertonicModelWork.enqueue(appContext, ExistingWorkPolicy.REPLACE)
    }

    fun installedModelDirectory(): File? = SupertonicModelFiles.installedDirectory(appContext)

    private fun initialStatus(): TtsModelStatus =
        if (SupertonicModelFiles.isInstalled(appContext)) TtsModelStatus.Ready else TtsModelStatus.Missing

    private fun statusFor(workInfos: List<WorkInfo>): TtsModelStatus {
        if (SupertonicModelFiles.isInstalled(appContext)) return TtsModelStatus.Ready
        val runTag = InstallSupertonicModelWork.currentRunTag(appContext)
        val currentRun = if (runTag == null) emptyList() else workInfos.filter { runTag in it.tags }
        if (currentRun.isEmpty()) {
            return mutableStatus.value.takeIf {
                it is TtsModelStatus.Downloading || it is TtsModelStatus.Extracting
            } ?: TtsModelStatus.Missing
        }

        val failedWork = currentRun.firstOrNull { it.state == WorkInfo.State.FAILED }
        if (failedWork != null) {
            val message = failedWork.outputData.getString(InstallSupertonicModelWork.KEY_ERROR_MESSAGE)
                ?.takeIf(String::isNotBlank)
                ?: "The voice model could not be prepared."
            return TtsModelStatus.Failed(message)
        }

        val download = currentRun.firstOrNull { InstallSupertonicModelWork.DOWNLOAD_TAG in it.tags }
        val extraction = currentRun.firstOrNull { InstallSupertonicModelWork.EXTRACTION_TAG in it.tags }
        if (download?.state == WorkInfo.State.ENQUEUED || download?.state == WorkInfo.State.RUNNING) {
            return TtsModelStatus.Downloading(download.progress.progressFraction())
        }
        if (download?.state == WorkInfo.State.SUCCEEDED && extraction?.state == WorkInfo.State.SUCCEEDED) {
            return TtsModelStatus.Missing
        }
        if (download?.state == WorkInfo.State.SUCCEEDED || extraction?.state == WorkInfo.State.ENQUEUED ||
            extraction?.state == WorkInfo.State.BLOCKED || extraction?.state == WorkInfo.State.RUNNING
        ) {
            return TtsModelStatus.Extracting(extraction?.progress?.progressFraction())
        }
        return TtsModelStatus.Missing
    }

    private fun androidx.work.Data.progressFraction(): Float? {
        val total = getLong(InstallSupertonicModelWork.KEY_TOTAL_BYTES, -1L)
        val done = getLong(InstallSupertonicModelWork.KEY_DONE_BYTES, 0L)
        return if (total > 0L) (done.toFloat() / total).coerceIn(0f, 1f) else null
    }
}
