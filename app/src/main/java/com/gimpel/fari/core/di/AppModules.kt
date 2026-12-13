package com.gimpel.fari.core.di

import com.gimpel.fari.core.data.local.DeckLocalDataSource
import com.gimpel.fari.core.data.local.SqliteDeckLocalDataSource
import com.gimpel.fari.core.data.repository.DeckRepositoryImpl
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.core.domain.repository.TtsGenerationRepository
import com.gimpel.fari.core.domain.usecase.DownloadTtsModelUseCase
import com.gimpel.fari.core.domain.usecase.ObserveTtsModelStatusUseCase
import com.gimpel.fari.feature.deckimport.data.AndroidAnkiExportSource
import com.gimpel.fari.feature.deckimport.data.AnkiTextParser
import com.gimpel.fari.feature.deckimport.data.MlKitTextLanguageIdentifier
import com.gimpel.fari.feature.deckimport.domain.AnkiExportParser
import com.gimpel.fari.feature.deckimport.domain.AnkiExportSource
import com.gimpel.fari.feature.deckimport.domain.ConfirmDeckImportUseCase
import com.gimpel.fari.feature.deckimport.domain.DetectLanguageUseCase
import com.gimpel.fari.feature.deckimport.domain.GetAvailableLanguagesUseCase
import com.gimpel.fari.feature.deckimport.domain.PrepareAnkiImportUseCase
import com.gimpel.fari.feature.deckimport.domain.TextLanguageIdentifier
import com.gimpel.fari.feature.deckimport.presentation.ImportViewModel
import com.gimpel.fari.feature.library.presentation.LibraryViewModel
import com.gimpel.fari.feature.library.presentation.SetupViewModel
import com.gimpel.fari.feature.library.domain.UpdateDeckPlaybackSettingsUseCase
import com.gimpel.fari.feature.ocr.di.ocrModule
import com.gimpel.fari.feature.study.di.studyModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.core.module.dsl.viewModel

private val dataModule = module {
    single<kotlinx.coroutines.CoroutineDispatcher>(named("ioDispatcher")) { Dispatchers.IO }
    single<kotlinx.coroutines.CoroutineDispatcher>(named("defaultDispatcher")) { Dispatchers.Default }
    single<DeckLocalDataSource> { SqliteDeckLocalDataSource(androidContext()) }
    single<DeckRepository> { DeckRepositoryImpl(get(), get(named("ioDispatcher"))) }
    single<AnkiExportSource> {
        AndroidAnkiExportSource(androidContext().contentResolver, get(named("ioDispatcher")))
    }
    single<AnkiExportParser> { AnkiTextParser() }
    single<TextLanguageIdentifier> { MlKitTextLanguageIdentifier() }
}

private val applicationScopeModule = module {
    single<CoroutineScope>(named("applicationScope")) {
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
}

private val domainModule = module {
    factory { PrepareAnkiImportUseCase(get(), get(), get(named("defaultDispatcher"))) }
    factory { ConfirmDeckImportUseCase(get(), get()) }
    factory { GetAvailableLanguagesUseCase() }
    factory { DetectLanguageUseCase(get()) }
    factory { UpdateDeckPlaybackSettingsUseCase(get()) }
    factory { ObserveTtsModelStatusUseCase(get()) }
    factory { DownloadTtsModelUseCase(get()) }
}

private val presentationModule = module {
    viewModel { ImportViewModel(get(), get(), get(), get(), get()) }
    viewModel { LibraryViewModel(get(), get(), get(), get(), get(), get(named("applicationScope"))) }
    viewModel { SetupViewModel(get(), get(), get(), get(named("applicationScope"))) }
}

val appModules = listOf(applicationScopeModule, dataModule, domainModule, presentationModule, ocrModule, studyModule)
