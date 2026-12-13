package com.gimpel.fari.feature.study.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
import timber.log.Timber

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
        observeNetworkChanges()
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
        if (policy == TtsModelDownloadPolicy.AnyConnectedNetwork &&
            (mutableStatus.value is TtsModelStatus.Downloading || mutableStatus.value is TtsModelStatus.Preparing)
        ) {
            return@withLock
        }
        val workInfos = workManager.getWorkInfosForUniqueWorkFlow(InstallKokoroModelWork.WORK_NAME).first()
        val currentRun = InstallKokoroModelWork.currentRunInfos(appContext, workInfos)
        val activeDownload = currentRun
            .firstOrNull { InstallKokoroModelWork.DOWNLOAD_TAG in it.tags }
            ?.takeIf { !it.state.isFinished }
        val replaceLegacyDownload = policy == TtsModelDownloadPolicy.UnmeteredOnly &&
            activeDownload?.constraints?.requiredNetworkType == NetworkType.NOT_REQUIRED
        val hasUnfinishedInstall = currentRun.any { !it.state.isFinished }

        if (policy == TtsModelDownloadPolicy.UnmeteredOnly &&
            mutableStatus.value is TtsModelStatus.WaitingForMobileData && !replaceLegacyDownload
        ) {
            return@withLock
        }
        if (policy == TtsModelDownloadPolicy.UnmeteredOnly && hasUnfinishedInstall && !replaceLegacyDownload) {
            mutableStatus.value = statusFor(workInfos)
            return@withLock
        }

        val workPolicy = when {
            replaceLegacyDownload -> ExistingWorkPolicy.REPLACE
            policy == TtsModelDownloadPolicy.UnmeteredOnly -> ExistingWorkPolicy.KEEP
            else -> ExistingWorkPolicy.REPLACE
        }
        mutableStatus.value = when {
            !appContext.isConnectedToInternet() -> TtsModelStatus.NoInternetConnection
            policy == TtsModelDownloadPolicy.UnmeteredOnly && appContext.isConnectedToCellularData() ->
                TtsModelStatus.WaitingForMobileData
            else -> TtsModelStatus.Downloading(progress = null)
        }
        try {
            InstallKokoroModelWork.enqueue(appContext, policy, workPolicy)
            if (workPolicy == ExistingWorkPolicy.KEEP) {
                val workInfos = workManager.getWorkInfosForUniqueWorkFlow(InstallKokoroModelWork.WORK_NAME).first()
                mutableStatus.value = statusFor(workInfos)
            }
        } catch (error: Exception) {
            val detail = error.message?.takeIf(String::isNotBlank) ?: "Unknown error"
            Timber.e(error, "Could not schedule voice model setup: %s", detail)
            mutableStatus.value = TtsModelStatus.Failed("Could not schedule voice model setup.")
            throw error
        }
    }

    fun installedModelDirectory(): File? = KokoroModelFiles.installedDirectory(appContext)

    private fun observeNetworkChanges() {
        val connectivityManager = appContext.getSystemService(ConnectivityManager::class.java) ?: return
        connectivityManager.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    scope.launch { handleNetworkCapabilitiesChanged(capabilities) }
                }

                override fun onLost(network: Network) {
                    scope.launch { refreshStatus() }
                }
            },
        )
    }

    private suspend fun handleNetworkCapabilitiesChanged(capabilities: NetworkCapabilities) = enqueueMutex.withLock {
        val workInfos = workManager.getWorkInfosForUniqueWorkFlow(InstallKokoroModelWork.WORK_NAME).first()
        val activeDownload = InstallKokoroModelWork.currentRunInfos(appContext, workInfos)
            .firstOrNull { InstallKokoroModelWork.DOWNLOAD_TAG in it.tags && !it.state.isFinished }
        val cellularApproved = activeDownload != null &&
            InstallKokoroModelWork.ALLOW_CELLULAR_TAG in activeDownload.tags
        val isCellularOnly = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
            !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val canResumeRetry = activeDownload != null &&
            activeDownload.state == WorkInfo.State.ENQUEUED &&
            activeDownload.runAttemptCount > 0 &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
            (!isCellularOnly || cellularApproved)

        if (canResumeRetry) {
            mutableStatus.value = TtsModelStatus.Downloading(progress = null)
            InstallKokoroModelWork.enqueue(
                appContext,
                TtsModelDownloadPolicy.UnmeteredOnly,
                ExistingWorkPolicy.REPLACE,
            )
        } else {
            mutableStatus.value = statusFor(workInfos)
        }
    }

    private suspend fun refreshStatus() = enqueueMutex.withLock {
        val workInfos = workManager.getWorkInfosForUniqueWorkFlow(InstallKokoroModelWork.WORK_NAME).first()
        mutableStatus.value = statusFor(workInfos)
    }

    private fun initialStatus(): TtsModelStatus =
        if (KokoroModelFiles.isInstalled(appContext)) TtsModelStatus.Ready else TtsModelStatus.Missing

    private fun statusFor(workInfos: List<WorkInfo>): TtsModelStatus {
        if (KokoroModelFiles.isInstalled(appContext)) return TtsModelStatus.Ready
        val currentRun = InstallKokoroModelWork.currentRunInfos(appContext, workInfos)
        if (currentRun.isEmpty()) {
            return mutableStatus.value.takeIf {
                it is TtsModelStatus.Downloading || it is TtsModelStatus.Preparing ||
                    it is TtsModelStatus.Failed || it is TtsModelStatus.NoInternetConnection ||
                    it is TtsModelStatus.WaitingForMobileData
            } ?: TtsModelStatus.Missing
        }

        val failedWork = currentRun.firstOrNull { it.state == WorkInfo.State.FAILED }
        if (failedWork != null) {
            val message = failedWork.outputData.getString(InstallKokoroModelWork.KEY_ERROR_MESSAGE)
                ?.takeIf(String::isNotBlank)
                ?: "The voice model could not be prepared."
            Timber.e("Voice model setup work failed: %s", message)
            return TtsModelStatus.Failed("The voice model could not be prepared.")
        }

        val download = currentRun.firstOrNull { InstallKokoroModelWork.DOWNLOAD_TAG in it.tags }
        val preparing = currentRun.firstOrNull { InstallKokoroModelWork.PREPARING_TAG in it.tags }

        if (download?.state == WorkInfo.State.ENQUEUED || download?.state == WorkInfo.State.RUNNING) {
            if (!appContext.isConnectedToInternet() && !appContext.isConnectedToCellularData()) {
                return TtsModelStatus.NoInternetConnection
            }
            if (InstallKokoroModelWork.ALLOW_CELLULAR_TAG !in download.tags &&
                appContext.isConnectedToCellularData()
            ) {
                return TtsModelStatus.WaitingForMobileData
            }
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
