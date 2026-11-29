package com.gimpel.fari.feature.study.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class WorkType(val title: String, val progressVerb: String) {
    DOWNLOAD(title = "Downloading voice model", progressVerb = "downloaded"),
    EXTRACTION(title = "Preparing voice model", progressVerb = "prepared"),
}

/**
 * Shared flow for one stage of the model install: report progress, run the stage on
 * the IO dispatcher, and turn any failure into a notification plus a failed result.
 */
internal abstract class SupertonicStageWorker(
    context: Context,
    parameters: WorkerParameters,
    private val workType: WorkType,
    private val fallbackError: String,
) : CoroutineWorker(context, parameters) {

    /** Performs the stage. [onProgress] receives bytes done and the total, if known. */
    protected abstract suspend fun runStage(onProgress: suspend (done: Long, total: Long?) -> Unit)

    /** Called after [runStage] completes without error. */
    protected open fun onSuccess() = Unit

    final override suspend fun doWork(): Result = try {
        reportProgress(doneBytes = 0L, totalBytes = null)
        withContext(Dispatchers.IO) {
            runStage(::reportProgress)
        }
        onSuccess()
        Result.success()
    } catch (e: CancellationException) {
        throw e // Must propagate; the generic catch below would swallow it.
    } catch (e: Exception) {
        val message = e.message ?: fallbackError
        TtsModelNotifications.showFailure(applicationContext, message)
        Result.failure(workDataOf(InstallSupertonicModelWork.KEY_ERROR_MESSAGE to message))
    }

    private suspend fun reportProgress(doneBytes: Long, totalBytes: Long?) {
        val knownTotal = totalBytes?.takeIf { it > 0L }
        setProgress(
            workDataOf(
                InstallSupertonicModelWork.KEY_DONE_BYTES to doneBytes,
                InstallSupertonicModelWork.KEY_TOTAL_BYTES to (knownTotal ?: InstallSupertonicModelWork.UNKNOWN_TOTAL),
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

internal class SupertonicDownloadWorker(
    context: Context,
    parameters: WorkerParameters,
) : SupertonicStageWorker(
    context = context,
    parameters = parameters,
    workType = WorkType.DOWNLOAD,
    fallbackError = "The voice model download failed.",
) {
    override suspend fun runStage(onProgress: suspend (done: Long, total: Long?) -> Unit) {
        SupertonicModelFiles.downloadArchive(applicationContext, onProgress)
    }
}

internal class SupertonicExtractionWorker(
    context: Context,
    parameters: WorkerParameters,
) : SupertonicStageWorker(
    context = context,
    parameters = parameters,
    workType = WorkType.EXTRACTION,
    fallbackError = "The voice model could not be prepared.",
) {
    override suspend fun runStage(onProgress: suspend (done: Long, total: Long?) -> Unit) {
        SupertonicModelFiles.extractArchive(applicationContext, onProgress)
    }

    override fun onSuccess() {
        TtsModelNotifications.showSuccessIfAppIsBackground(applicationContext)
    }
}

private const val BYTES_PER_MB = 1_000_000L

private fun progressText(doneBytes: Long, totalBytes: Long?, verb: String): String {
    val doneMb = doneBytes / BYTES_PER_MB
    return if (totalBytes == null) {
        "$doneMb MB $verb"
    } else {
        "$doneMb / ${totalBytes / BYTES_PER_MB} MB $verb"
    }
}