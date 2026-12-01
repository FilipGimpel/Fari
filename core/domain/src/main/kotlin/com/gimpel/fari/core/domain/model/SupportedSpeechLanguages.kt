package com.gimpel.fari.core.domain.model

data class SpeechLanguage(
    val code: String,
    val name: String,
)

object SupportedSpeechLanguages {
    val all: List<SpeechLanguage> = listOf(
        SpeechLanguage("en", "English (US)"),
        SpeechLanguage("fr", "French"),
        SpeechLanguage("es", "Spanish"),
        SpeechLanguage("it", "Italian"),
        SpeechLanguage("pt", "Portuguese (Brazil)"),
        SpeechLanguage("hi", "Hindi"),
        SpeechLanguage("ja", "Japanese"),
        SpeechLanguage("zh", "Chinese (Mandarin)"),
    )

    val codes: Set<String> = all.mapTo(linkedSetOf(), SpeechLanguage::code)

    fun nameOf(code: String?): String? = all.firstOrNull { it.code == code }?.name
}
