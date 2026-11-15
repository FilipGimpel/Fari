package com.gimpel.fari.core.di

import com.gimpel.fari.core.data.local.DeckLocalDataSource
import com.gimpel.fari.core.data.local.SqliteDeckLocalDataSource
import com.gimpel.fari.core.data.repository.DeckRepositoryImpl
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.feature.deckimport.data.AndroidAnkiExportSource
import com.gimpel.fari.feature.deckimport.data.AnkiTextParser
import com.gimpel.fari.feature.deckimport.domain.AnkiExportParser
import com.gimpel.fari.feature.deckimport.domain.AnkiExportSource
import com.gimpel.fari.feature.deckimport.domain.ConfirmDeckImport
import com.gimpel.fari.feature.deckimport.domain.GetAvailableLanguages
import com.gimpel.fari.feature.deckimport.domain.PrepareAnkiImport
import com.gimpel.fari.feature.deckimport.presentation.ImportViewModel
import com.gimpel.fari.feature.library.presentation.LibraryViewModel
import kotlinx.coroutines.Dispatchers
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
}

private val domainModule = module {
    factory { PrepareAnkiImport(get(), get(), get(named("defaultDispatcher"))) }
    factory { ConfirmDeckImport(get()) }
    factory { GetAvailableLanguages() }
}

private val presentationModule = module {
    viewModel { ImportViewModel(get(), get(), get()) }
    viewModel { LibraryViewModel(get()) }
}

val appModules = listOf(dataModule, domainModule, presentationModule)
