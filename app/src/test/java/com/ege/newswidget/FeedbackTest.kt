package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class FeedbackTest {
    @Test fun trimsAndLabels() {
        val data = feedbackData(true, "  Sorun var  ")!!
        assertEquals("issue", data["k"])
        assertEquals("Sorun var", data["m"])
        assertEquals(setOf("k", "m", "at"), data.keys)
    }

    @Test fun refusesEmptyAndTooLong() {
        assertNull(feedbackData(false, "   "))
        assertNull(feedbackData(false, "a".repeat(1501)))
        assertNotNull(feedbackData(false, "a".repeat(1500)))
    }
}
