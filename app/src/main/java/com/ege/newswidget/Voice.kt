package com.ege.newswidget

import android.speech.tts.TextToSpeech
import java.util.Locale

/** Picks the voice language from the text itself, so English news isn't read by a Turkish voice, and the reverse. */
object Voice {
    val SPEEDS = listOf(75, 100, 125, 150, 175, 200)

    fun localeOf(text: String): Locale {
        var tr = 0; var es = 0; var de = 0; var fr = 0; var it = 0
        for (c in text) when (c) {
            'ğ', 'Ğ', 'ı', 'ş', 'Ş', 'İ' -> tr += 3
            'ñ', '¿', '¡', 'á', 'í', 'ó', 'ú' -> es++
            'ß', 'ä', 'Ä' -> de += 2
            'é', 'è', 'ê', 'à', 'â', 'ô', 'î', 'û', 'œ' -> fr++
            'ò', 'ì', 'ù' -> it += 2
        }
        val words = text.lowercase().split(Regex("\\W+")).toHashSet()
        if ("und" in words || "der" in words || "die" in words || "nicht" in words) de += 3
        if ("il" in words || "della" in words || "che" in words || "sono" in words) it += 2
        if ("le" in words || "les" in words || "des" in words || "est" in words) fr += 2
        if ("el" in words || "los" in words || "las" in words || "del" in words) es += 2
        val best = listOf("tr" to tr, "es" to es, "de" to de, "fr" to fr, "it" to it).maxBy { it.second }
        return if (best.second >= 3) Locale.forLanguageTag(best.first) else Locale.ENGLISH
    }

    /** Sets the language (if the phone has that voice) and the listening speed. */
    fun prepare(engine: TextToSpeech, text: String, speed: Int) {
        val want = localeOf(text)
        val ok = runCatching { engine.isLanguageAvailable(want) >= TextToSpeech.LANG_AVAILABLE }.getOrDefault(false)
        engine.language = if (ok) want else Locale.ENGLISH
        engine.setSpeechRate(speed / 100f)
    }
}
