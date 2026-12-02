package com.gimpel.fari.feature.study.data

import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages

/** Pairs each available Kokoro speaker with its eSpeak language code. */
internal object KokoroLanguageCodes {
    private val voicesByLanguage = mapOf(
        "zh" to voice("zh", KokoroSpeaker.ZF_XIAOBEI),
        "en" to voice("en-us", KokoroSpeaker.AF_ALLOY),
        "fr" to voice("fr-fr", KokoroSpeaker.FF_SIWIS),
        "hi" to voice("hi", KokoroSpeaker.HF_ALPHA),
        "it" to voice("it", KokoroSpeaker.IF_SARA),
        "ja" to voice("ja", KokoroSpeaker.JF_ALPHA),
        "pt" to voice("pt-br", KokoroSpeaker.PF_DORA),
        "es" to voice("es", KokoroSpeaker.EF_DORA),
    )

    init {
        check(voicesByLanguage.keys == SupportedSpeechLanguages.codes) {
            "Every available speech language must have a Kokoro voice."
        }
    }

    fun forLanguage(languageCode: String): KokoroLanguageVoice =
        voicesByLanguage[languageCode]
            ?: error("Kokoro does not have a speaker voice for '$languageCode'.")

    private fun voice(espeakLanguageCode: String, speaker: KokoroSpeaker) =
        KokoroLanguageVoice(espeakLanguageCode, speaker.id)

    private enum class KokoroSpeaker(val id: Int) {
        AF_ALLOY(0),
        EF_DORA(28),
        FF_SIWIS(30),
        HF_ALPHA(31),
        IF_SARA(35),
        JF_ALPHA(37),
        PF_DORA(42),
        ZF_XIAOBEI(45),
    }
}

internal data class KokoroLanguageVoice(
    val espeakLanguageCode: String,
    val speakerId: Int,
)
