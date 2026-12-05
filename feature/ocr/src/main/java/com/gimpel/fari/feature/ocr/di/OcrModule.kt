package com.gimpel.fari.feature.ocr.di

import com.gimpel.fari.feature.ocr.data.MlKitScannedPageTextRecognizer
import com.gimpel.fari.feature.ocr.domain.ImportScannedPagesUseCase
import com.gimpel.fari.feature.ocr.domain.ScannedPageTextRecognizer
import com.gimpel.fari.feature.ocr.domain.SentenceSegmenter
import com.gimpel.fari.feature.ocr.presentation.OcrViewModel
import com.google.mlkit.vision.documentscanner.GmsDocumentScanner
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val ocrModule = module {
    single<GmsDocumentScanner> {
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(false)
            .setPageLimit(1)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_BASE)
            .build()
        GmsDocumentScanning.getClient(options)
    }
    single<ScannedPageTextRecognizer> {
        MlKitScannedPageTextRecognizer(androidContext(), get(named("ioDispatcher")))
    }
    factory { SentenceSegmenter() }
    factory { ImportScannedPagesUseCase(get(), get(), get()) }
    viewModel { OcrViewModel(get(), get()) }
}
