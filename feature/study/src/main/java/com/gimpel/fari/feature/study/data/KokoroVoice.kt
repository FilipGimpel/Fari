package com.gimpel.fari.feature.study.data

internal object KokoroVoice {
    fun forLanguage(languageCode: String): String = when (languageCode) {
        "en" -> "af_heart"
        "fr" -> "ff_siwis"
        "es" -> "ef_dora"
        "it" -> "if_sara"
        "pt" -> "pf_dora"
        "hi" -> "hf_alpha"
        "ja" -> "jf_alpha"
        "zh" -> "zf_xiaobei"
        else -> error("Kokoro does not support the language code '$languageCode'.")
    }
}
