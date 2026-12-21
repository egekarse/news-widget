package com.ege.newswidget

import androidx.work.ExistingWorkPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SettingsRevisionTest {
    @Test fun legacyFootballMovesToSportsWithoutDuplicates() {
        assertEquals(listOf("SPORTS"), topicsOf("s:football"))
        assertEquals(listOf("TOP", "SPORTS", "SCIENCE"), topicsOf("TOP\ns:football\nSCIENCE\nSPORTS"))
        assertNull(topicOf("s:football"))
        assertEquals(OpenMode.IN_APP, AppSettings().openMode)
    }

    @Test fun perLanguageReuseKeepsLegacySummaries() {
        val link = "https://example.org/article"
        assertEquals(AiSummary.key("a", link), AiSummary.summaryKey(link, SummaryLanguage.ORIGINAL))
        assertEquals(AiSummary.summaryKey(link, SummaryLanguage.TR),
            AiSummary.summaryKey("$link?utm_source=test", SummaryLanguage.TR))
        assertEquals(SummaryLanguage.entries.size, SummaryLanguage.entries.map { AiSummary.summaryKey(link, it) }.distinct().size)
        assertNull(summaryLanguage(""))
        assertTrue(AiSummary.bulletPrompt(SummaryLanguage.TR.prompt).contains("Turkish"))
    }

    @Test fun countryOrderPersistsWithoutChangingHome() {
        val current = AppSettings(regions = listOf(Region.TURKIYE, Region.SPAIN, Region.FRANCE))
        val reordered = current.withFeedCountries(current.tabs().moved(2, 1))
        assertEquals(listOf(Region.TURKIYE, Region.FRANCE, Region.SPAIN), reordered.tabs())
        assertEquals(current.home, reordered.home)
        assertEquals(current.breakingRegions, reordered.breakingRegions)
    }

    @Test fun scheduleChangesOnlyReplacePendingDigestWhenNecessary() {
        assertEquals(ExistingWorkPolicy.KEEP, Digest.schedulePolicy(false, false))
        assertEquals(ExistingWorkPolicy.REPLACE, Digest.schedulePolicy(false, true))
        assertEquals(ExistingWorkPolicy.APPEND_OR_REPLACE, Digest.schedulePolicy(true, false))
    }

    @Test fun coldStartRetriesOnceAndNeverSwallowsCancellation() = runBlocking {
        var attempts = 0
        val stories = listOf(Article("Test", "https://example.org", "Test", 1L))
        assertEquals(stories, retryColdTop({ true }, {}) {
            if (++attempts == 1) error("offline")
            stories
        })
        assertEquals(2, attempts)
        val cancelled = runCatching { retryColdTop({ true }, { error("retried") }) { throw CancellationException() } }
        assertTrue(cancelled.exceptionOrNull() is CancellationException)
    }
}
