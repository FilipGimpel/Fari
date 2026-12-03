package com.gimpel.fari.feature.ocr.domain

fun interface ScannedPageTextRecognizer {
    suspend fun recognize(imageLocations: List<String>): String
}
