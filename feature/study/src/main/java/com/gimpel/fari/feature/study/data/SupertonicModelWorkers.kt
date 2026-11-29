package com.gimpel.fari.feature.study.data

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.io.File
import java.util.UUID

/**
 * Schedules the two-step voice model install: download, then extraction.
 *
 * Each [enqueue] call creates a new run id, persisted to disk and attached to both
 * workers as a tag, so the UI can find the work belonging to the current run via
 * [currentRunTag].
 */
internal object InstallSupertonicModelWork {
    const val WORK_NAME = "supertonic-model-install"
    const val DOWNLOAD_TAG = "supertonic-model-download"
    const val EXTRACTION_TAG = "supertonic-model-extraction"

    const val KEY_DONE_BYTES = "done_bytes"

    /** Holds [UNKNOWN_TOTAL] while the total size is not known. */
    const val KEY_TOTAL_BYTES = "total_bytes"
    const val KEY_ERROR_MESSAGE = "error_message"
    const val UNKNOWN_TOTAL = -1L

    private const val RUN_TAG_PREFIX = "supertonic-model-run-"
    private const val RUN_ID_FILE_PATH = "speech-models/current-work-run"
    private const val SCHEDULE_ERROR = "Could not schedule voice model setup."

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
                .beginUniqueWork(WORK_NAME, existingWorkPolicy, download)
                .then(extraction)
                .enqueue()
        } catch (e: Exception) {
            runFile.delete()
            throw e
        }
    }

    private fun runIdFile(context: Context) = File(context.noBackupFilesDir, RUN_ID_FILE_PATH)

    private fun File.ensureParentDirectory() {
        val parent = parentFile
        check(parent != null && (parent.isDirectory || parent.mkdirs())) { SCHEDULE_ERROR }
    }
}