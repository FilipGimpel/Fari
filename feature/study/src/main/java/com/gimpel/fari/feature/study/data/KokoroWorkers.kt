package com.gimpel.fari.feature.study.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class WorkType(val title: String, val progressVerb: String) {
    DOWNLOAD(title = "Downloading voice model", progressVerb = "downloaded"),
    PREPARING(title = "Preparing voice model", progressVerb = "checked"),
}

/**
 * Shared flow for one stage of the model install: report progress, run the stage on
 * the IO dispatcher, and turn any failure into a notification plus a failed result.
 */
internal abstract class KokoroStageWorker(
    context: Context,
    parameters: WorkerParameters,
    private val workType: WorkType,
    private val fallbackError: String,
) : CoroutineWorker(context, parameters) {

    /** Performs the stage. [onProgress] receives bytes done and the total, if known. */
    protected abstract suspend fun runStage(onProgress: suspend (done: Long, total: Long?) -> Unit)

    /** Called after [runStage] completes without error. */
    protected open fun onSuccess() = Unit

    /** Allows a stage to pause before it starts while keeping its work request enqueued. */
    protected open fun shouldRunStage(): Boolean = true

    final override suspend fun doWork(): Result {
        return try {
            if (!shouldRunStage()) {
                Result.retry()
            } else {
                reportProgress(doneBytes = 0L, totalBytes = null)
                withContext(Dispatchers.IO) {
                    runStage(::reportProgress)
                }
                onSuccess()
                Result.success()
            }
        } catch (e: CancellationException) {
            throw e // Must propagate; the generic catch below would swallow it.
        } catch (e: Exception) {
            val message = e.message ?: fallbackError
            TtsModelNotifications.showFailure(applicationContext, message)
            Result.failure(workDataOf(InstallKokoroModelWork.KEY_ERROR_MESSAGE to message))
        }
    }

    private suspend fun reportProgress(doneBytes: Long, totalBytes: Long?) {
        val knownTotal = totalBytes?.takeIf { it > 0L }
        setProgress(
            workDataOf(
                InstallKokoroModelWork.KEY_DONE_BYTES to doneBytes,
                InstallKokoroModelWork.KEY_TOTAL_BYTES to (knownTotal ?: InstallKokoroModelWork.UNKNOWN_TOTAL),
            ),
        )
        setForeground(
            TtsModelNotifications.foregroundInfo(
                context = applicationContext,
                workerId = id,
                title = workType.title,
                doneBytes = doneBytes,
                totalBytes = knownTotal,
                detail = if (doneBytes == 0L) "" else progressText(doneBytes, knownTotal, workType.progressVerb),
            ),
        )
    }
}

internal class KokoroDownloadWorker(
    context: Context,
    parameters: WorkerParameters,
) : KokoroStageWorker(
    context = context,
    parameters = parameters,
    workType = WorkType.DOWNLOAD,
    fallbackError = "The voice model download failed.",
) {
    override fun shouldRunStage(): Boolean {
        if (!applicationContext.isConnectedToInternet()) return false
        return inputData.getBoolean(InstallKokoroModelWork.KEY_ALLOW_CELLULAR, false) ||
            !applicationContext.isConnectedToCellularData()
    }

    override suspend fun runStage(onProgress: suspend (done: Long, total: Long?) -> Unit) {
        KokoroModelFiles.downloadSnapshot(applicationContext, onProgress)
    }
}

internal class KokoroPrepareWorker(
    context: Context,
    parameters: WorkerParameters,
) : KokoroStageWorker(
    context = context,
    parameters = parameters,
    workType = WorkType.PREPARING,
    fallbackError = "The voice model could not be prepared.",
) {
    override suspend fun runStage(onProgress: suspend (done: Long, total: Long?) -> Unit) {
        KokoroModelFiles.prepareAndInstall(applicationContext, onProgress)
    }

    override fun onSuccess() {
        TtsModelNotifications.showSuccessIfAppIsBackground(applicationContext)
    }
}

private const val BYTES_PER_MB = 1_000_000L

internal fun Context.isConnectedToCellularData(): Boolean {
    val connectivityManager = getSystemService(ConnectivityManager::class.java) ?: return false
    val network = connectivityManager.activeNetwork ?: return false
    val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
        !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
}

internal fun Context.isConnectedToInternet(): Boolean {
    val connectivityManager = getSystemService(ConnectivityManager::class.java) ?: return false
    val network = connectivityManager.activeNetwork ?: return false
    val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

private fun progressText(doneBytes: Long, totalBytes: Long?, verb: String): String {
    val doneMb = doneBytes / BYTES_PER_MB
    return if (totalBytes == null) {
        "$doneMb MB $verb"
    } else {
        "$doneMb / ${totalBytes / BYTES_PER_MB} MB $verb"
    }
}
