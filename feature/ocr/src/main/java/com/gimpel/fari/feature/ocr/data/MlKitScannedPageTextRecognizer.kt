package com.gimpel.fari.feature.ocr.data

import android.content.Context
import android.net.Uri
import com.gimpel.fari.feature.ocr.domain.ScannedPageTextRecognizer
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

class MlKitScannedPageTextRecognizer(context: Context) : ScannedPageTextRecognizer {
    private val applicationContext = context.applicationContext

    override suspend fun recognize(imageLocations: List<String>): String {
        if (imageLocations.isEmpty()) return ""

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
        return pageTexts.joinToString(separator = "\n")
    }
}
