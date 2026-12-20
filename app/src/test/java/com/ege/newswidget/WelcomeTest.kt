package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class WelcomeTest {
    @Test fun firstRunAlwaysStartsWithHeadlinesWithoutDuplicatingOrDroppingCustomTopics() {
        val first = AppSettings(topics = listOf("SPORTS", LATEST, "TOP", "k:test")).completeWelcome(55L)
        assertEquals(listOf("TOP", LATEST, "SPORTS", "k:test"), first.topics)
        assertEquals(55L, first.alertsFrom)
        assertTrue(first.onboarded)
        val basic = AppSettings(topics = emptyList()).completeWelcome(1L)
        assertEquals(listOf("TOP", LATEST), basic.topics)
        val returning = first.copy(topics = listOf("SPORTS"))
        assertEquals(returning, returning.completeWelcome(99L))
    }

    @Test fun onlyActiveNotificationsNeedPermission() {
        val off = AppSettings(breaking = false, digest = false, askedNotif = false)
        assertFalse(off.completeWelcome(1L).askedNotif)
        assertTrue(off.copy(breaking = true).completeWelcome(1L).askedNotif)
        assertTrue(off.copy(digest = true).completeWelcome(1L).askedNotif)
        assertFalse(off.copy(digest = true, digestTimes = emptyList()).wantsAlerts())
        assertTrue(off.copy(askedNotif = true).completeWelcome(1L).askedNotif)
    }

    @Test fun topicPickerUsesTurkishAlphabetAndExcludesAutomaticFeeds() {
        val names = mapOf("s:climate" to "İklim", "s:startups" to "Girişimcilik",
            "s:aviation" to "Havacılık", "BUSINESS" to "İş dünyası")
        val choices = welcomeChoices(Locale.forLanguageTag("tr-TR")) { names[it.id] ?: it.id }
        assertEquals(listOf("Girişimcilik", "Havacılık", "İklim", "İş dünyası"), choices.mapNotNull { names[it.id] })
        assertEquals(PRESET_TOPICS.map { it.id }.toSet() - setOf("TOP", LATEST, ForYou.ID), choices.map { it.id }.toSet())
    }

    @Test fun tourOnlyExplainsVisibleControls() {
        assertEquals(listOf(TourStep.MENU, TourStep.COUNTRY, TourStep.SAVE, TourStep.LIKE, TourStep.LIBRARY),
            tourSteps("TOP", true))
        assertFalse(TourStep.COUNTRY in tourSteps(WORLD_TOPIC, true))
        assertFalse(TourStep.LIKE in tourSteps(LATEST, false))
        assertEquals(listOf(TourStep.MENU, TourStep.SAVE, TourStep.LIBRARY), tourSteps(ForYou.ID, false))
    }
}
