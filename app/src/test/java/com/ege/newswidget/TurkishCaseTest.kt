package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Test

/** The same probes run on the device in the emulator test; the JVM folds case differently, so both are needed. */
class TurkishCaseTest {
    @Test fun turkishCapitalsMatch() {
        assertEquals(emptyList<String>(), TurkishCase.probes().filterNot { it.second }.map { it.first })
    }
}
