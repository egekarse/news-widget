package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Test

/** The same probes run on the device in the emulator test; the JVM folds case differently, so both are needed. */
class TurkishCaseTest {
    @Test fun turkishCapitalsMatch() {
        assertEquals(emptyList<String>(), TurkishCase.probes().filterNot { it.second }.map { it.first })
    }

    @Test fun theFoldKeepsEscapesClassesAndExactGroups() {
        assertEquals("[iİ]şte", TurkishCase.fold("işte"))
        assertEquals("\\p{L}[ıI]\\b", TurkishCase.fold("\\p{L}ı\\b"))
        assertEquals("[^iİ]", TurkishCase.fold("[^i]"))
        assertEquals("(?-i:[ı])x(?<![iİ])", TurkishCase.fold("(?-i:[ı])x(?<!i)"))
        assertEquals("a{0,24}", TurkishCase.fold("a{0,24}"))
    }
}
