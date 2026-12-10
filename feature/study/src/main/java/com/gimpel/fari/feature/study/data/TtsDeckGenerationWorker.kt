package com.gimpel.fari.feature.study.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.feature.study.domain.GenerateStudyDeckAudioUseCase
import com.gimpel.fari.feature.study.domain.SpeechAudioCacheWriteException
import kotlinx.coroutines.CancellationException
import timber.log.Timber

internal class TtsDeckGenerationWorker(
    context: Context,
    parameters: WorkerParameters,
    private val deckRepository: DeckRepository,
    private val generateStudyDeckAudio: GenerateStudyDeckAudioUseCase,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val deckId = inputData.getLong(TtsGenerationWork.KEY_DECK_ID, TtsGenerationWork.INVALID_DECK_ID)
        if (deckId == TtsGenerationWork.INVALID_DECK_ID) return Result.failure()
        val deck = deckRepository.getStudyDeck(deckId)
            ?: return Result.failure(workDataOf(TtsGenerationWork.KEY_ERROR_MESSAGE to "Deck $deckId was not found."))

        return try {
            generateStudyDeckAudio(deckId) { completed, total ->
                val progress = workDataOf(
                    TtsGenerationWork.KEY_DECK_ID to deckId,
                    TtsGenerationWork.KEY_COMPLETED_SEGMENTS to completed,
                    TtsGenerationWork.KEY_TOTAL_SEGMENTS to total,
                )
                setProgress(progress)
                if (total > 0) {
                    setForeground(
                        TtsGenerationNotifications.foregroundInfo(
                            context = applicationContext,
                            deckName = deck.name,
                            completedSegments = completed,
                            totalSegments = total,
                        ),
                    )
                }
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: SpeechAudioCacheWriteException) {
            Timber.w(error, "Retrying speech generation because the audio cache write did not persist.")
            Result.retry()
        } catch (error: Exception) {
            Timber.e(error, "Could not generate speech for deck %s.", deck.name)
            Result.failure(
                workDataOf(
                    TtsGenerationWork.KEY_ERROR_MESSAGE to
                        (error.message?.takeIf(String::isNotBlank) ?: "Speech generation failed."),
                ),
            )
        } finally {
            generateStudyDeckAudio.release()
        }
    }
}
