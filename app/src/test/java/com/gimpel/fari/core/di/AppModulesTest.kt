package com.gimpel.fari.core.di

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gimpel.fari.core.domain.repository.DeckRepository
import com.gimpel.fari.feature.deckimport.domain.AnkiExportParser
import com.gimpel.fari.feature.deckimport.domain.PrepareAnkiImportUseCase
import com.gimpel.fari.feature.ocr.domain.ImportScannedPagesUseCase
import com.gimpel.fari.feature.ocr.domain.ScannedPageTextRecognizer
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.koinApplication
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppModulesTest {
    @Test
    fun `Koin modules provide import persistence and OCR graph`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val koinApp = koinApplication {
            androidContext(context)
            modules(appModules)
        }
        try {
            assertNotNull(koinApp.koin.get<AnkiExportParser>())
            assertNotNull(koinApp.koin.get<DeckRepository>())
            assertNotNull(koinApp.koin.get<PrepareAnkiImportUseCase>())
            assertNotNull(koinApp.koin.get<ScannedPageTextRecognizer>())
            assertNotNull(koinApp.koin.get<ImportScannedPagesUseCase>())
        } finally {
            koinApp.close()
        }
    }
}
