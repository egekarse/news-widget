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
            personalize = false, aiSummary = false, breaking = false, digest = false)
        val fresh = old.resetSetup()
        assertFalse(Account.canSync("onboarded"))
        assertFalse(fresh.onboarded)
        assertEquals(AppSettings().topics, fresh.topics)
        assertTrue(fresh.muted.isEmpty())
        assertEquals(old.saved, fresh.saved)
        assertFalse(fresh.personalize || fresh.aiSummary || fresh.breaking || fresh.digest)
        assertEquals(fresh, fresh.resetSetup())
    }
}
