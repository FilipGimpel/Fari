package com.gimpel.fari.core.domain.model

data class SpeechLanguage(
    val code: String,
    val name: String,
)

object SupportedSpeechLanguages {
    val all: List<SpeechLanguage> = listOf(
        SpeechLanguage("zh", "Mandarin Chinese"),
        SpeechLanguage("en", "American English"),
        SpeechLanguage("fr", "French"),
        SpeechLanguage("hi", "Hindi"),
        SpeechLanguage("it", "Italian"),
        SpeechLanguage("ja", "Japanese"),
        SpeechLanguage("pt", "Brazilian Portuguese"),
        SpeechLanguage("es", "Spanish"),
    )

    val codes: Set<String> = all.mapTo(linkedSetOf(), SpeechLanguage::code)

    fun nameOf(code: String?): String? = all.firstOrNull { it.code == code }?.name
}
