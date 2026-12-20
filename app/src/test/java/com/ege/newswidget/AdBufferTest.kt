package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class AdBufferTest {
    private var time = 0L
    private val requests = mutableListOf<(String?) -> Unit>()
    private val disposed = mutableListOf<String>()
    private val buffer = AdBuffer<String>({ time }, { disposed.add(it) }, { requests.add(it) })

    @Test fun onePendingRequestAndNoRetroactivePlacement() {
        buffer.warm()
        repeat(10) { buffer.warm() }
        assertEquals(1, requests.size)
        val missed = buffer.take()
        requests.first()("A")
        assertNull(missed)
        buffer.warm()
        assertEquals(1, requests.size)
        assertEquals("A", buffer.take())
        assertNull(buffer.take())
        buffer.warm()
        assertEquals(2, requests.size)
        buffer.close()
        requests.last()("B")
        assertEquals(listOf("B"), disposed)
        assertNull(buffer.take())
    }

    @Test fun noFillBacksOffAndExpiredAdsAreNeverAttached() {
        buffer.warm()
        requests.first()(null)
        time = 29_999L
        buffer.warm()
        assertEquals(1, requests.size)
        time++
        buffer.warm()
        assertEquals(2, requests.size)
        requests.last()("old")
        time += 55 * 60_000L
        assertNull(buffer.take())
        buffer.warm()
        requests.last()("new")
        buffer.close()
        buffer.close()
        assertEquals(listOf("old", "new"), disposed)
    }
}
