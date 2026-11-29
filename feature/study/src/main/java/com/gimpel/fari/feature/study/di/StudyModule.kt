package com.gimpel.fari.feature.study.di

import com.gimpel.fari.feature.study.data.SupertonicModelStore
import com.gimpel.fari.feature.study.data.SherpaSupertonicSpeechSynthesizer
import com.gimpel.fari.feature.study.data.TtsAudioCache
import com.gimpel.fari.feature.study.domain.DownloadTtsModelUseCase
import com.gimpel.fari.feature.study.domain.CreateStudySessionUseCase
import com.gimpel.fari.feature.study.domain.GetStudyDeckUseCase
import com.gimpel.fari.feature.study.domain.ObserveTtsModelStatusUseCase
import com.gimpel.fari.feature.study.domain.SpeakStudyTextUseCase
import com.gimpel.fari.feature.study.domain.SpeechSynthesizer
import com.gimpel.fari.feature.study.domain.TtsModelRepository
import com.gimpel.fari.feature.study.presentation.StudyViewModel
import kotlinx.coroutines.CoroutineDispatcher
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import java.io.File

val studyModule = module {
    single { SupertonicModelStore(androidContext(), get(named("ioDispatcher"))) }
    single<TtsModelRepository> { get<SupertonicModelStore>() }
    single {
        TtsAudioCache(
            directory = File(androidContext().noBackupFilesDir, "tts-audio"),
            ioDispatcher = get(named("ioDispatcher")),
        )
    }
    factory<SpeechSynthesizer> {
        SherpaSupertonicSpeechSynthesizer(
            modelStore = get(),
            audioCache = get(),
            workerDispatcher = get<CoroutineDispatcher>(named("defaultDispatcher")),
            playbackDispatcher = get<CoroutineDispatcher>(named("ioDispatcher")),
        )
    }
    factory { GetStudyDeckUseCase(get()) }
    factory { CreateStudySessionUseCase() }
    factory { ObserveTtsModelStatusUseCase(get()) }
    factory { DownloadTtsModelUseCase(get()) }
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
