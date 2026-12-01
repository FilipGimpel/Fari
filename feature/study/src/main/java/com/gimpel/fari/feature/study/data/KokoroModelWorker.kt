package com.gimpel.fari.feature.study.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import audio.soniqo.speech.KokoroPack
import audio.soniqo.speech.ModelManager
import audio.soniqo.speech.TtsModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

internal class KokoroModelWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result = coroutineScope {
        val workerJob = currentCoroutineContext()[Job]
            ?: error("Kokoro model worker has no coroutine job.")
        val progressEvents = Channel<ModelManager.Progress>(Channel.CONFLATED)
        val progressJob = launch {
            for (progress in progressEvents) {
                reportProgress(progress.totalBytesDownloaded, progress.totalBytes)
            }
        }

        try {
            reportProgress(doneBytes = 0L, totalBytes = null)
            withContext(Dispatchers.IO) {
                KokoroModelDownloadLock.mutex.withLock {
                    workerJob.ensureActive()
                    ModelManager.ensureTtsModels(
                        context = applicationContext,
                        ttsModel = TtsModel.KOKORO_SHORT_TURN,
                        kokoroPack = KokoroPack.MULTILINGUAL,
                        onProgress = { progress ->
                            workerJob.ensureActive()
                            progressEvents.trySend(progress)
                        },
                    )
                }
            }
            currentCoroutineContext().ensureActive()
            TtsModelNotifications.showSuccessIfAppIsBackground(applicationContext)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: IOException) {
            currentCoroutineContext().ensureActive()
            if (runAttemptCount < MAX_IO_RETRIES) Result.retry() else failure(error)
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            failure(error)
        } finally {
            progressEvents.close()
            progressJob.join()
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
                title = "Downloading Kokoro voice model",
                doneBytes = doneBytes,
                totalBytes = knownTotal,
                detail = progressText(doneBytes, knownTotal),
            ),
        )
    }

    private fun failure(error: Exception): Result {
        val message = error.message?.takeIf(String::isNotBlank)
            ?: "The Kokoro voice model download failed."
        TtsModelNotifications.showFailure(applicationContext, message)
        return Result.failure(workDataOf(InstallKokoroModelWork.KEY_ERROR_MESSAGE to message))
    }

    private fun progressText(doneBytes: Long, totalBytes: Long?): String {
        val downloadedMb = doneBytes / BYTES_PER_MB
        return if (totalBytes == null) {
            "$downloadedMb MB downloaded"
        } else {
            "$downloadedMb / ${totalBytes / BYTES_PER_MB} MB downloaded"
        }
    }

    private companion object {
        const val BYTES_PER_MB = 1_000_000L
        const val MAX_IO_RETRIES = 3
    }
}

private object KokoroModelDownloadLock {
    val mutex = Mutex()
}
