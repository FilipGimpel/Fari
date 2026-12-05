package com.gimpel.fari.feature.ocr.data

import android.content.Context
import android.net.Uri
import com.gimpel.fari.feature.ocr.domain.ScannedPageTextRecognizer
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class MlKitScannedPageTextRecognizer(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher,
) : ScannedPageTextRecognizer {
    private val applicationContext = context.applicationContext

    override suspend fun recognize(imageLocations: List<String>): String = withContext(ioDispatcher) {
        if (imageLocations.isEmpty()) return@withContext ""

        val textRecognizer: TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val pageTexts = mutableListOf<String>()
        try {
            for (imageLocation in imageLocations) {
                val image = InputImage.fromFilePath(applicationContext, Uri.parse(imageLocation))
                val recognizedText = textRecognizer.process(image).await()
                pageTexts += recognizedText.text
            }
        } finally {
            textRecognizer.close()
        }
        pageTexts.joinToString(separator = "\n")
    }
}
