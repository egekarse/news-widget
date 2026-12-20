package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class SettingsTest {
    @Test fun editingRemindersDoesNotLoseAnExistingSlot() {
        val daily = AppSettings(digestTimes = listOf(720, 1260))
        assertEquals(listOf(540, 720), daily.withDigestTime(1260, 540).digestTimes)
        assertEquals(listOf(0, 720, 1260), daily.withDigestTime(-1, 0).digestTimes)
        assertEquals(daily, daily.withDigestTime(720, 1260))
        assertEquals(daily, daily.withDigestTime(300, 540))
        assertEquals(daily, daily.withDigestTime(720, 1440))
        assertEquals(listOf(1439), daily.copy(digestTimes = listOf(720)).withDigestTime(720, 1439).digestTimes)
    }

    @Test fun settingsSearchWorksWithTurkishAndPlainKeyboards() {
        assertEquals("ceviri", settingsSearchKey("  ÇEVİRİ "))
        assertEquals("yazi boyutu", settingsSearchKey("Yazı boyutu"))
        assertEquals("gorunum", settingsSearchKey("Görünüm"))
        assertEquals("notifications", settingsSearchKey("NOTIFICATIONS"))
    }
}
