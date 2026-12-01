package com.gimpel.fari.feature.study.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

internal object InstallKokoroModelWork {
    const val WORK_NAME = "kokoro-model-install"
    const val WORK_TAG = "kokoro-model-download"
    const val KEY_DONE_BYTES = "done_bytes"
    const val KEY_TOTAL_BYTES = "total_bytes"
    const val KEY_ERROR_MESSAGE = "error_message"
    const val UNKNOWN_TOTAL = -1L

    private const val RUN_TAG_PREFIX = "kokoro-model-run-"
    private const val RUN_ID_FILE_PATH = "speech-models/current-kokoro-work-run"
    private const val SCHEDULE_ERROR = "Could not schedule Kokoro model download."

    fun currentRunTag(context: Context): String? {
        val runId = runCatching { runIdFile(context).readText() }.getOrNull()
        return runId
            ?.takeIf(String::isNotBlank)
            ?.let { RUN_TAG_PREFIX + it }
    }

    fun enqueue(context: Context, existingWorkPolicy: ExistingWorkPolicy) {
        val appContext = context.applicationContext
        val runId = UUID.randomUUID().toString()
        val runTag = RUN_TAG_PREFIX + runId
        val runFile = runIdFile(appContext)
        runFile.ensureParentDirectory()
        runFile.writeText(runId)

        val request = OneTimeWorkRequestBuilder<KokoroModelWorker>()
            .addTag(WORK_TAG)
            .addTag(runTag)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                WorkRequest.MIN_BACKOFF_MILLIS,
                TimeUnit.MILLISECONDS,
            )
            .build()

        try {
            WorkManager.getInstance(appContext)
                .enqueueUniqueWork(WORK_NAME, existingWorkPolicy, request)
        } catch (error: Exception) {
            runFile.delete()
            throw error
        }
    }

    private fun runIdFile(context: Context) = File(context.noBackupFilesDir, RUN_ID_FILE_PATH)

    private fun File.ensureParentDirectory() {
        val parent = parentFile
        check(parent != null && (parent.isDirectory || parent.mkdirs())) { SCHEDULE_ERROR }
    }
}
