package com.gimpel.fari.feature.study.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal object SupertonicModelWork {
    const val WORK_NAME = "supertonic-model-install"
    const val DOWNLOAD_TAG = "supertonic-model-download"
    const val EXTRACTION_TAG = "supertonic-model-extraction"
    const val KEY_DONE_BYTES = "done_bytes"
    const val KEY_TOTAL_BYTES = "total_bytes"
    const val KEY_ERROR_MESSAGE = "error_message"
    private const val RUN_TAG_PREFIX = "supertonic-model-run-"

    fun currentRunTag(context: Context): String? = runCatching {
        runIdFile(context).takeIf(File::isFile)?.readText()
    }.getOrNull()
        ?.takeIf(String::isNotBlank)
        ?.let { RUN_TAG_PREFIX + it }

    fun enqueue(context: Context, policy: ExistingWorkPolicy) {
        val appContext = context.applicationContext
        val runId = UUID.randomUUID().toString()
        val runFile = runIdFile(appContext)
        check(runFile.parentFile?.let { it.mkdirs() || it.isDirectory } == true) {
            "Could not schedule voice model setup."
        }
        runFile.writeText(runId)
        val runTag = RUN_TAG_PREFIX + runId
        val download = OneTimeWorkRequestBuilder<SupertonicDownloadWorker>()
            .addTag(DOWNLOAD_TAG)
            .addTag(runTag)
            .build()
        val extraction = OneTimeWorkRequestBuilder<SupertonicExtractionWorker>()
            .addTag(EXTRACTION_TAG)
            .addTag(runTag)
            .build()
        try {
            WorkManager.getInstance(appContext)
                .beginUniqueWork(WORK_NAME, policy, download)
                .then(extraction)
                .enqueue()
        } catch (error: Exception) {
            runFile.delete()
            throw error
        }
    }

    private fun runIdFile(context: Context) = File(context.noBackupFilesDir, "speech-models/current-work-run")
}

internal class SupertonicDownloadWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        try {
            reportProgress(WorkType.DOWNLOAD, doneBytes = 0L, totalBytes = null)
            withContext(Dispatchers.IO) {
                SupertonicModelFiles.downloadArchive(applicationContext) { done, total ->
                    reportProgress(WorkType.DOWNLOAD, doneBytes = done, totalBytes = total)
                }
            }
            return Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = error.message ?: "The voice model download failed."
            TtsModelNotifications.showFailure(applicationContext, message)
            return Result.failure(workDataOf(SupertonicModelWork.KEY_ERROR_MESSAGE to message))
        }
    }
}

internal class SupertonicExtractionWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        try {
            reportProgress(WorkType.EXTRACTION, doneBytes = 0L, totalBytes = null)
            withContext(Dispatchers.IO) {
                SupertonicModelFiles.extractArchive(applicationContext) { done, total ->
                    reportProgress(WorkType.EXTRACTION, done, total)
                }
            }
            TtsModelNotifications.showSuccessIfAppIsBackground(applicationContext)
            return Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = error.message ?: "The voice model could not be prepared."
            TtsModelNotifications.showFailure(applicationContext, message)
            return Result.failure(workDataOf(SupertonicModelWork.KEY_ERROR_MESSAGE to message))
        }
    }
}

private enum class WorkType(val title: String, val detail: String) {
    DOWNLOAD("Downloading voice model", "downloaded"),
    EXTRACTION("Preparing voice model", "prepared"),
}

private suspend fun CoroutineWorker.reportProgress(
    workType: WorkType,
    doneBytes: Long,
    totalBytes: Long?,
) {
    setProgress(
        workDataOf(
            SupertonicModelWork.KEY_DONE_BYTES to doneBytes,
            SupertonicModelWork.KEY_TOTAL_BYTES to (totalBytes ?: -1L),
        ),
    )
    setForeground(
        TtsModelNotifications.foregroundInfo(
            context = applicationContext,
            workerId = id,
            title = workType.title,
            doneBytes = doneBytes,
            totalBytes = totalBytes,
            detail = progressText(doneBytes, totalBytes, workType.detail)
        ),
    )
}

private fun progressText(doneBytes: Long, totalBytes: Long?, verb: String): String {
    val doneMb = doneBytes / BYTES_PER_MB
    return if (totalBytes == null || totalBytes <= 0L) {
        "$doneMb MB $verb"
    } else {
        "$doneMb / ${totalBytes / BYTES_PER_MB} MB $verb"
    }
}

private const val BYTES_PER_MB = 1_000_000L
