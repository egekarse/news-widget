package com.ege.newswidget

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class PreviewTest {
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
