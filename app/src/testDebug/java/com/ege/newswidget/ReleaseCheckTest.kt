package com.ege.newswidget

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReleaseCheckTest {
    private val build = Updates.Release(140, "https://example.org/app.apk", 20L, "test")

    @Test fun tapBypassesAutomaticCooldownAndUpdatesSharedOffer() = runBlocking {
        var clock = 0L
        var calls = 0
        val checks = ReleaseCheck({ clock }) { calls++; build.copy(number = 139 + calls) }
        assertTrue(checks.refresh(140))
        assertNull(checks.available)
        clock = 59_999
        assertTrue(checks.refresh(140))
        assertEquals(1, calls)
        assertTrue(checks.refresh(140, manual = true))
        assertEquals(141, checks.available?.number)
        clock += 60_000
        assertTrue(checks.refresh(140))
        assertEquals(142, checks.available?.number)
    }

    @Test fun failedCheckDoesNotReportCurrentOrLeaveStaleOfferAndCanRetry() = runBlocking {
        var remote: Updates.Release? = build
        val checks = ReleaseCheck({ 1L }) { remote }
        assertTrue(checks.refresh(139))
        assertEquals(build, checks.available)
        remote = null
        assertFalse(checks.refresh(139, manual = true))
        assertNull(checks.available)
        remote = build.copy(number = 138)
        assertTrue(checks.refresh(139))
        assertNull(checks.available)
    }
}
