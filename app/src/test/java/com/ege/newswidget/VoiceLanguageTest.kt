package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceLanguageTest {
    @Test fun shortHeadlinesUseWordsAsWellAsDiacritics() {
        assertEquals("tr", Voice.localeOf("Petrole yeni zam").language)
        assertEquals("tr", Voice.localeOf("Bakan Güler’den açıklama").language)
        assertEquals("en", Voice.localeOf("İstanbul is the new venue for the games").language)
        assertEquals("en", Voice.localeOf("Three die in crash").language)
        assertEquals("de", Voice.localeOf("Die Wahl ist vorbei").language)
        assertEquals("fr", Voice.localeOf("Les nouvelles mesures pour Paris").language)
        assertEquals("es", Voice.localeOf("Los precios del alquiler").language)
        assertEquals("it", Voice.localeOf("Il futuro della scuola").language)
    }
}
