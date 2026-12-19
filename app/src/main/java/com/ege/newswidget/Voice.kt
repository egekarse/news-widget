package com.ege.newswidget

import android.speech.tts.TextToSpeech
import java.util.Locale

/** Picks the voice language from the text itself, so English news isn't read by a Turkish voice, and the reverse. */
object Voice {
    val SPEEDS = listOf(75, 100, 125, 150, 175, 200)

    private val separator = Regex("[^\\p{L}]+")
    private val markers = mapOf(
        "tr" to listOf("bir", "ve", "son", "yeni", "haber", "ile", "bugün", "sonra", "için", "oldu", "olarak", "fiyat", "daha", "zam", "karar"),
        "en" to listOf("the", "from", "with", "after", "and", "of", "for", "is", "to", "will", "are", "has", "in", "on"),
        "es" to listOf("el", "los", "las", "del", "por", "en", "una", "con", "para", "que"),
        "fr" to listOf("le", "les", "des", "est", "dans", "une", "avec", "pour", "sur", "aux"),
        "it" to listOf("il", "della", "che", "sono", "gli", "nel", "delle", "per", "dei", "alla"),
        "de" to listOf("und", "der", "die", "nicht", "für", "das", "mit", "auf", "von", "ist"),
    )

    fun localeOf(text: String): Locale {
        var tr = 0; var es = 0; var de = 0; var fr = 0; var it = 0
        for (c in text) when (c) {
            'ğ', 'Ğ', 'ı', 'ş', 'Ş', 'İ' -> tr += 3
            'ñ', '¿', '¡', 'á', 'í', 'ó', 'ú' -> es++
            'ß', 'ä', 'Ä' -> de += 2
            'é', 'è', 'ê', 'à', 'â', 'ô', 'î', 'û', 'œ' -> fr++
            'ò', 'ì', 'ù' -> it += 2
        }
        // A single name like İstanbul must not outweigh the language of the story.
        val words = text.lowercase().split(separator).toHashSet()
        val marks = mapOf("tr" to tr, "es" to es, "de" to de, "fr" to fr, "it" to it)
        val best = markers.mapValues { (lang, tokens) ->
            tokens.count { it in words } * 2 + (marks[lang] ?: 0).coerceAtMost(6)
        }.maxBy { it.value }
        return if (best.value >= 3) Locale.forLanguageTag(best.key) else Locale.ENGLISH
    }

    /** Sets the language (if the phone has that voice) and the listening speed. */
    fun prepare(engine: TextToSpeech, text: String, speed: Int) {
        val want = localeOf(text)
        val ok = runCatching { engine.isLanguageAvailable(want) >= TextToSpeech.LANG_AVAILABLE }.getOrDefault(false)
        engine.language = if (ok) want else Locale.ENGLISH
        engine.setSpeechRate(speed / 100f)
    }
}
