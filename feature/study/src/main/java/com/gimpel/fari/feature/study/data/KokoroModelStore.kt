package com.gimpel.fari.feature.study.data

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import com.gimpel.fari.core.domain.model.TtsModelStatus
import com.gimpel.fari.core.domain.repository.TtsModelRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

internal class KokoroModelStore(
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
            workManager.getWorkInfosForUniqueWorkFlow(InstallKokoroModelWork.WORK_NAME).collect { workInfos ->
                mutableStatus.value = statusFor(workInfos)
            }
        }
    }

    override suspend fun download(policy: TtsModelDownloadPolicy) = enqueueMutex.withLock {
        if (withContext(ioDispatcher) { KokoroModelFiles.isInstalled(appContext) }) {
            mutableStatus.value = TtsModelStatus.Ready
            return@withLock
        }
        if (mutableStatus.value is TtsModelStatus.Downloading || mutableStatus.value is TtsModelStatus.Preparing) {
            return@withLock
        }
        val workPolicy = when (policy) {
            TtsModelDownloadPolicy.UnmeteredOnly -> ExistingWorkPolicy.KEEP
            TtsModelDownloadPolicy.AnyConnectedNetwork -> ExistingWorkPolicy.REPLACE
        }
        if (policy == TtsModelDownloadPolicy.UnmeteredOnly &&
            mutableStatus.value is TtsModelStatus.WaitingForWifi
        ) {
            return@withLock
        }
        if (workPolicy == ExistingWorkPolicy.KEEP) {
            val workInfos = workManager.getWorkInfosForUniqueWorkFlow(InstallKokoroModelWork.WORK_NAME).first()
            if (workInfos.any { !it.state.isFinished }) {
                mutableStatus.value = statusFor(workInfos)
                return@withLock
            }
        }
        mutableStatus.value = TtsModelStatus.Downloading(progress = null)
        try {
            InstallKokoroModelWork.enqueue(appContext, policy, workPolicy)
            if (workPolicy == ExistingWorkPolicy.KEEP) {
                val workInfos = workManager.getWorkInfosForUniqueWorkFlow(InstallKokoroModelWork.WORK_NAME).first()
                mutableStatus.value = statusFor(workInfos)
            }
        } catch (error: Exception) {
            val message = error.message?.takeIf(String::isNotBlank) ?: "Could not schedule voice model setup."
            mutableStatus.value = TtsModelStatus.Failed(message)
            throw error
        }
    }

    fun installedModelDirectory(): File? = KokoroModelFiles.installedDirectory(appContext)

    private fun initialStatus(): TtsModelStatus =
        if (KokoroModelFiles.isInstalled(appContext)) TtsModelStatus.Ready else TtsModelStatus.Missing

    private fun statusFor(workInfos: List<WorkInfo>): TtsModelStatus {
        if (KokoroModelFiles.isInstalled(appContext)) return TtsModelStatus.Ready
        val runTag = InstallKokoroModelWork.currentRunTag(appContext)
        val currentRun = if (runTag == null) emptyList() else workInfos.filter { runTag in it.tags }
        if (currentRun.isEmpty()) {
            return mutableStatus.value.takeIf {
                it is TtsModelStatus.Downloading || it is TtsModelStatus.Preparing || it is TtsModelStatus.Failed
            } ?: TtsModelStatus.Missing
        }

        val failedWork = currentRun.firstOrNull { it.state == WorkInfo.State.FAILED }
        if (failedWork != null) {
            val message = failedWork.outputData.getString(InstallKokoroModelWork.KEY_ERROR_MESSAGE)
                ?.takeIf(String::isNotBlank)
                ?: "The voice model could not be prepared."
            return TtsModelStatus.Failed(message)
        }

        val download = currentRun.firstOrNull { InstallKokoroModelWork.DOWNLOAD_TAG in it.tags }
        val preparing = currentRun.firstOrNull { InstallKokoroModelWork.PREPARING_TAG in it.tags }
        if (download?.state == WorkInfo.State.ENQUEUED &&
            download.constraints.requiredNetworkType == NetworkType.UNMETERED
        ) {
            return TtsModelStatus.WaitingForWifi
        }
        if (download?.state == WorkInfo.State.ENQUEUED || download?.state == WorkInfo.State.RUNNING) {
            return TtsModelStatus.Downloading(download.progress.progressFraction())
        }
        if (download?.state == WorkInfo.State.SUCCEEDED && preparing?.state == WorkInfo.State.SUCCEEDED) {
            return TtsModelStatus.Missing
        }
        if (download?.state == WorkInfo.State.SUCCEEDED || preparing?.state == WorkInfo.State.ENQUEUED ||
            preparing?.state == WorkInfo.State.BLOCKED || preparing?.state == WorkInfo.State.RUNNING
        ) {
            return TtsModelStatus.Preparing(preparing?.progress?.progressFraction())
        }
        return TtsModelStatus.Missing
    }

    private fun androidx.work.Data.progressFraction(): Float? {
        val total = getLong(InstallKokoroModelWork.KEY_TOTAL_BYTES, -1L)
        val done = getLong(InstallKokoroModelWork.KEY_DONE_BYTES, 0L)
        return if (total > 0L) (done.toFloat() / total).coerceIn(0f, 1f) else null
    }
}
