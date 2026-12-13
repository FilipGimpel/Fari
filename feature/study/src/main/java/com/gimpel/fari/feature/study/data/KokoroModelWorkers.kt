package com.gimpel.fari.feature.study.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import java.io.File
import java.util.UUID

/**
 * Schedules the two-step voice model install: download, then verify and install.
 *
 * Each [enqueue] call creates a new run id, persisted to disk and attached to both
 * workers as a tag, so the UI can find the work belonging to the current run via
 * [currentRunTag].
 */
internal object InstallKokoroModelWork {
    const val WORK_NAME = "kokoro-model-install"
    const val DOWNLOAD_TAG = "kokoro-model-download"
    const val ALLOW_CELLULAR_TAG = "kokoro-model-allow-cellular"
    const val PREPARING_TAG = "kokoro-model-preparing"

    const val KEY_DONE_BYTES = "done_bytes"

    /** Holds [UNKNOWN_TOTAL] while the total size is not known. */
    const val KEY_TOTAL_BYTES = "total_bytes"
    const val KEY_ERROR_MESSAGE = "error_message"
    const val KEY_ALLOW_CELLULAR = "allow_cellular"
    const val UNKNOWN_TOTAL = -1L

    private const val RUN_TAG_PREFIX = "kokoro-model-run-"
    private const val RUN_ID_FILE_PATH = "speech-models/current-work-run"
    private const val SCHEDULE_ERROR = "Could not schedule voice model setup."

    fun currentRunTag(context: Context): String? {
        val runId = runCatching { runIdFile(context).readText() }.getOrNull()
        return runId
            ?.takeIf(String::isNotBlank)
            ?.let { RUN_TAG_PREFIX + it }
    }

    fun currentRunInfos(context: Context, workInfos: List<androidx.work.WorkInfo>): List<androidx.work.WorkInfo> {
        val activeRunTag = workInfos.asSequence()
            .filter { !it.state.isFinished }
            .flatMap { it.tags.asSequence() }
            .firstOrNull { it.startsWith(RUN_TAG_PREFIX) }
        val runTag = activeRunTag ?: currentRunTag(context)
        return if (runTag == null) emptyList() else workInfos.filter { runTag in it.tags }
    }

    fun enqueue(
        context: Context,
        downloadPolicy: TtsModelDownloadPolicy,
        existingWorkPolicy: ExistingWorkPolicy,
    ) {
        val appContext = context.applicationContext
        val workManager = WorkManager.getInstance(appContext)
        val runId = UUID.randomUUID().toString()
        val runTag = RUN_TAG_PREFIX + runId

        val runFile = runIdFile(appContext)
        runFile.ensureParentDirectory()
        runFile.writeText(runId)

        val downloadBuilder = OneTimeWorkRequestBuilder<KokoroDownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setInputData(
                workDataOf(KEY_ALLOW_CELLULAR to (downloadPolicy == TtsModelDownloadPolicy.AnyConnectedNetwork)),
            )
            .addTag(DOWNLOAD_TAG)
            .addTag(runTag)
        if (downloadPolicy == TtsModelDownloadPolicy.AnyConnectedNetwork) {
            downloadBuilder.addTag(ALLOW_CELLULAR_TAG)
        }
        val download = downloadBuilder.build()
        val preparing = OneTimeWorkRequestBuilder<KokoroPrepareWorker>()
            .addTag(PREPARING_TAG)
            .addTag(runTag)
            .build()

        try {
            workManager.beginUniqueWork(WORK_NAME, existingWorkPolicy, download)
                .then(preparing)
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
