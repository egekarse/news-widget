package com.ege.newswidget

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DeletionTest {
    @Test fun deletionRequiresRecentProofAndStopsAtEachFailure() = runBlocking {
        val calls = mutableListOf<String>()
        suspend fun attempt(uid: String = "a", anonymous: Boolean = false, now: Long = 11, fail: String = ""): Boolean {
            calls.clear()
            return runCatching {
                Account.completeDeletion(Account.DeletionProof("a", 10), uid, anonymous, now,
                    pause = { calls.add("pause"); fail != "pause" },
                    removeData = { calls.add("data"); check(fail != "data") },
                    removeIdentity = { calls.add("auth"); check(fail != "auth") },
                    finish = { calls.add("done") })
            }.isSuccess
        }
        assertFalse(attempt(uid = "b")); assertTrue(calls.isEmpty())
        assertFalse(attempt(anonymous = true)); assertTrue(calls.isEmpty())
        assertFalse(attempt(now = 120011)); assertTrue(calls.isEmpty())
        assertFalse(attempt(now = 9)); assertTrue(calls.isEmpty())
        val steps = listOf("pause", "data", "auth", "done")
        for (i in 0..2) {
            assertFalse(attempt(fail = steps[i]))
            assertEquals(steps.take(i + 1), calls)
        }
        assertTrue(attempt())
        assertEquals(steps, calls)
    }
}
