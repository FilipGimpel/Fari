package com.gimpel.fari.feature.study.di

import android.content.Context
import com.gimpel.fari.core.domain.repository.TtsGenerationRepository
import com.gimpel.fari.feature.study.data.KokoroModelStore
import com.gimpel.fari.feature.study.data.SherpaKokoroSpeechSynthesizer
import com.gimpel.fari.feature.study.data.TtsAudioCache
import com.gimpel.fari.feature.study.data.SharedPreferencesTtsGenerationQueueStore
import com.gimpel.fari.feature.study.data.TtsGenerationQueueStore
import com.gimpel.fari.feature.study.data.TtsGenerationRepositoryImpl
import com.gimpel.fari.feature.study.data.TtsGenerationWorkScheduler
import com.gimpel.fari.feature.study.data.WorkManagerTtsGenerationWorkScheduler
import com.gimpel.fari.feature.study.domain.CreateStudySessionUseCase
import com.gimpel.fari.feature.study.domain.GetStudyDeckUseCase
import com.gimpel.fari.feature.study.domain.SpeakStudyTextUseCase
import com.gimpel.fari.feature.study.domain.GenerateStudyDeckAudioUseCase
import com.gimpel.fari.feature.study.domain.SpeechAudioGenerator
import com.gimpel.fari.feature.study.presentation.StudyViewModel
import com.gimpel.fari.feature.study.domain.SpeechSynthesizer
import com.gimpel.fari.core.domain.repository.TtsModelRepository
import com.gimpel.fari.core.domain.usecase.DownloadTtsModelUseCase
import com.gimpel.fari.core.domain.usecase.ObserveTtsModelStatusUseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import java.io.File

val studyModule = module {
    single { KokoroModelStore(androidContext(), get(named("ioDispatcher"))) }
    single<TtsModelRepository> { get<KokoroModelStore>() }
    single {
        TtsAudioCache(
            directory = File(androidContext().noBackupFilesDir, "tts-audio"),
            ioDispatcher = get(named("ioDispatcher")),
        )
    }
    factory<SpeechSynthesizer> {
        SherpaKokoroSpeechSynthesizer(
            modelStore = get(),
            audioCache = get(),
            workerDispatcher = get<CoroutineDispatcher>(named("defaultDispatcher")),
            playbackDispatcher = get<CoroutineDispatcher>(named("ioDispatcher")),
        )
    }
    factory<SpeechAudioGenerator> {
        SherpaKokoroSpeechSynthesizer(
            modelStore = get(),
            audioCache = get(),
            workerDispatcher = get<CoroutineDispatcher>(named("defaultDispatcher")),
            playbackDispatcher = get<CoroutineDispatcher>(named("ioDispatcher")),
        )
    }
    factory { GenerateStudyDeckAudioUseCase(get(), get()) }
    single<TtsGenerationQueueStore> {
        SharedPreferencesTtsGenerationQueueStore(
            androidContext().getSharedPreferences("tts-generation-queue", Context.MODE_PRIVATE),
        )
    }
    single<TtsGenerationWorkScheduler> { WorkManagerTtsGenerationWorkScheduler(androidContext()) }
    single<CoroutineScope>(named("ttsGenerationScope")) {
        CoroutineScope(SupervisorJob() + get<CoroutineDispatcher>(named("ioDispatcher")))
    }
    single<TtsGenerationRepository> {
        TtsGenerationRepositoryImpl(
            queueStore = get(),
            workScheduler = get(),
            modelRepository = get(),
            deckRepository = get(),
            audioGenerator = get(),
            cacheRevision = get<TtsAudioCache>().revision,
            ioDispatcher = get(named("ioDispatcher")),
            scope = get(named("ttsGenerationScope")),
        )
    }
    factory { GetStudyDeckUseCase(get()) }
    factory { CreateStudySessionUseCase() }
    factory { SpeakStudyTextUseCase(get()) }
    viewModel { parameters ->
        StudyViewModel(
            deckId = parameters.get(),
            getStudyDeck = get(),
            createStudySession = get(),
            observeModelStatus = get(),
            downloadModel = get(),
            speakText = get(),
        )
    }
}
