package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class ResetTest {
    @Test fun homeIsFirstAndNeverDuplicated() {
        val s = AppSettings(home = Region.USA, regions = listOf(Region.WORLD, Region.USA, Region.WORLD))
        assertEquals(listOf(Region.USA, Region.WORLD), s.tabs())
    }

    @Test fun setupIsLocalAndResetPreservesPrivateChoices() {
        val old = AppSettings(onboarded = true, topics = listOf("SPORTS"), muted = listOf("test"),
            saved = listOf(Article("Test", "https://example.org", "Test", 123L)),
            openMode = OpenMode.READER, readingDefault = true, personalize = false, aiSummary = false, breaking = false, digest = false)
        val fresh = old.resetSetup()
        assertFalse(Account.canSync("onboarded"))
        assertFalse(fresh.onboarded)
        assertEquals(AppSettings().topics, fresh.topics)
        assertTrue(fresh.muted.isEmpty())
        assertEquals(AppSettings().openMode, fresh.openMode)
        assertFalse(fresh.readingDefault)
        assertFalse(Account.canSync("unknown_key"))
        assertEquals("i", settingTypes["reader_scale"])
        assertEquals("s", settingTypes["saved"])
        assertEquals(old.saved, fresh.saved)
        assertFalse(fresh.personalize || fresh.aiSummary || fresh.breaking || fresh.digest)
        assertEquals(fresh, fresh.resetSetup())
    }
}
