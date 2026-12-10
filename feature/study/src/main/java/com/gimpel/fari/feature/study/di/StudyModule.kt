package com.gimpel.fari.feature.study.di

import com.gimpel.fari.feature.study.data.KokoroModelStore
import com.gimpel.fari.feature.study.data.SherpaKokoroSpeechSynthesizer
import com.gimpel.fari.feature.study.data.TtsAudioCache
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
