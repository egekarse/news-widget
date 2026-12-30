package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetForYouTest {
    @Test fun bananOzelIsOneFeedOnItsOwn() {
        val s = WidgetSettings(topics = listOf(ForYou.ID), regions = listOf(Region.TURKIYE, Region.WORLD))
        assertTrue(s.forYou)
        assertEquals(listOf(Region.TURKIYE), s.sections)
    }

    @Test fun existingWidgetsKeepTheirChoice() {
        val s = WidgetSettings()
        assertFalse(s.forYou)
        assertEquals(listOf("TOP"), s.topics)
        assertEquals(listOf(ForYou.ID), topicsOf(ForYou.ID))
    }
}
