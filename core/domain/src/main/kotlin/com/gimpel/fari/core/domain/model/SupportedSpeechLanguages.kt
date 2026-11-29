package com.gimpel.fari.core.domain.model

data class SpeechLanguage(
    val code: String,
    val name: String,
)

object SupportedSpeechLanguages {
    val all: List<SpeechLanguage> = listOf(
        SpeechLanguage("ar", "Arabic"),
        SpeechLanguage("bg", "Bulgarian"),
        SpeechLanguage("hr", "Croatian"),
        SpeechLanguage("cs", "Czech"),
        SpeechLanguage("da", "Danish"),
        SpeechLanguage("nl", "Dutch"),
        SpeechLanguage("en", "English"),
        SpeechLanguage("et", "Estonian"),
        SpeechLanguage("fi", "Finnish"),
        SpeechLanguage("fr", "French"),
        SpeechLanguage("de", "German"),
        SpeechLanguage("el", "Greek"),
        SpeechLanguage("hi", "Hindi"),
        SpeechLanguage("hu", "Hungarian"),
        SpeechLanguage("id", "Indonesian"),
        SpeechLanguage("it", "Italian"),
        SpeechLanguage("ja", "Japanese"),
        SpeechLanguage("ko", "Korean"),
        SpeechLanguage("lv", "Latvian"),
        SpeechLanguage("lt", "Lithuanian"),
        SpeechLanguage("pl", "Polish"),
        SpeechLanguage("pt", "Portuguese"),
        SpeechLanguage("ro", "Romanian"),
        SpeechLanguage("ru", "Russian"),
        SpeechLanguage("sk", "Slovak"),
        SpeechLanguage("sl", "Slovenian"),
        SpeechLanguage("es", "Spanish"),
        SpeechLanguage("sv", "Swedish"),
        SpeechLanguage("tr", "Turkish"),
        SpeechLanguage("uk", "Ukrainian"),
        SpeechLanguage("vi", "Vietnamese"),
    )

    val codes: Set<String> = all.mapTo(linkedSetOf(), SpeechLanguage::code)

    fun nameOf(code: String?): String? = all.firstOrNull { it.code == code }?.name
}
