package com.ege.newswidget

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class PreviewTest {
    @Test fun overlappingPullUsesTheResponseAlreadyInFlight() = runBlocking {
        val cache = FeedRequests()
        val result = listOf(Article("Yeni haber", "https://example.org/yeni", "A", 1L))
        val release = CompletableDeferred<Unit>()
        val original = async(start = CoroutineStart.UNDISPATCHED) {
            cache.load("latest") { release.await(); result }
        }
        val manual = async(ManualRefresh, start = CoroutineStart.UNDISPATCHED) {
            cache.load("latest") { error("Duplicate download") }
        }
        release.complete(Unit)
        assertEquals(result, original.await())
        assertEquals(result, manual.await())
    }

    @Test fun aDelayedPublisherDoesNotHoldBackTheCombinedList() = runBlocking {
        val slow = CompletableDeferred<List<Int>>()
        val jobs = listOf(CompletableDeferred(listOf(1)), slow, CompletableDeferred(listOf(3)))
        var interim = emptyList<Int>()
        val final = withTimeout(3500) {
            jobs.withPreview(checkpoint = { batches ->
                interim = batches.flatten()
                slow.complete(listOf(2))
            }) { }
        }
        assertEquals(listOf(1, 3), interim)
        assertEquals(listOf(1, 2, 3), final.flatten())
    }

    @Test fun fastPublishersDoNotPostAnExtraRanking() = runBlocking {
        val jobs = listOf(1, 2, 3).map { CompletableDeferred(listOf(it)) }
        val final = jobs.withPreview(checkpoint = { error("Unexpected intermediate ranking") }) { }
        assertEquals(listOf(1, 2, 3), final.flatten())
    }

    @Test fun sourceChangesKeepExistingScoresAndUnrelatedPreferences() {
        val scores = mutableMapOf("src:A" to 9f, "src:B" to 2f, "src:C" to -4f, "w:test" to 3f)
        updateSourceScores(scores, listOf("A", "B"), listOf("A", "D"))
        assertEquals(mapOf("src:A" to 9f, "src:C" to -4f, "src:D" to 4f, "w:test" to 3f), scores)
    }

    @Test fun digestHasOneCompactBulletPerDistinctStory() {
        val text = digestBody(listOf(" Başlık\n bir ", "• İkinci   haber", "", "Başlık bir", "Üçüncü haber"))
        assertEquals("• Başlık bir\n• İkinci haber\n• Üçüncü haber", text)
        assertEquals("• Başlık bir...", collapsedDigest(text))
        assertEquals("• Başlık bir...", collapsedDigest("• Başlık bir."))
        assertEquals("• Başlık bir...", collapsedDigest("• Başlık bir…"))
        assertEquals("• Başlık bir...", collapsedDigest("• Başlık bir..."))
    }

    @Test fun plannedPricesHaveNoPurchaseTokens() {
        assertTrue(tenMonthPrice(plannedPrices))
        assertTrue(plannedPrices.values.all { it.token.isBlank() && it.currency == "TRY" })
    }

    @Test fun fastSourceIsVisibleBeforeSlowSourceWithoutChangingFinalOrder() = runBlocking {
        val slow = CompletableDeferred<List<Int>>()
        val fast = CompletableDeferred(listOf(2))
        val seen = mutableListOf<Int>()
        val result = withTimeout(3000) {
            listOf(slow, fast).withPreview {
                seen += it
                if (it == listOf(2)) slow.complete(listOf(1))
            }
        }
        assertEquals(listOf(2, 1), seen)
        assertEquals(listOf(1, 2), result.flatten())
    }
}
