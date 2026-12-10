package com.gimpel.fari.feature.study.data

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.feature.study.domain.GenerateStudyDeckAudioUseCase
import org.koin.core.context.GlobalContext

class TtsGenerationWorkerFactory : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? {
        if (workerClassName != TtsDeckGenerationWorker::class.java.name) return null
        val koin = GlobalContext.get()
        return TtsDeckGenerationWorker(
            context = appContext,
            parameters = workerParameters,
            deckRepository = koin.get<DeckRepository>(),
            generateStudyDeckAudio = koin.get<GenerateStudyDeckAudioUseCase>(),
        )
    }
}
