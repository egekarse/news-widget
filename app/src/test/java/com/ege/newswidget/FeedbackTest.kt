package com.ege.newswidget

import java.net.ServerSocket
import java.net.SocketException
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URL
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

class FeedbackTest {
    private val id = UUID.randomUUID()
    private val requests = CopyOnWriteArrayList<Pair<String, String>>()
    private val server = ServerSocket().apply { bind(InetSocketAddress("127.0.0.1", 0)) }
    private val endpoint = URL("http://127.0.0.1:${server.localPort}/exec")
    @Volatile private var reply = "OK:$id"

    // Apps Script responds to a POST with a redirect to a GET-only receipt.
    private val relay = thread(isDaemon = true) {
        try {
            while (!server.isClosed) server.accept().use { socket ->
                socket.soTimeout = 5000
                val input = socket.getInputStream().bufferedReader()
                val (method, path) = input.readLine().split(' ')
                val headers = generateSequence { input.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                val size = headers.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                    ?.substringAfter(':')?.trim()?.toInt() ?: 0
                val body = buildString { repeat(size) { append(input.read().toChar()) } }
                requests.add(method to body)
                val data = if (path == "/exec") "" else reply
                val status = if (path == "/exec") "302 Found\r\nLocation: /result" else "200 OK"
                val response = "HTTP/1.1 $status\r\nConnection: close\r\nContent-Length: ${data.length}\r\n\r\n$data"
                socket.getOutputStream().write(response.toByteArray())
            }
        } catch (e: SocketException) {
            if (!server.isClosed) throw e
        }
    }

    @After fun close() {
        server.close()
        relay.join(1000)
    }

    @Test fun sendsOnlyFormFieldsAndFollowsReceiptRedirect() = runBlocking {
        val text = "Öneri + sorun & görüş = %100\nİçerik #1?"
        assertTrue(submitFeedback(endpoint, false, " $text ", id))
        assertEquals(listOf("POST", "GET"), requests.map { it.first })
        assertEquals("", requests.last().second)
        val fields = requests.first().second.split('&').associate {
            it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }
        assertEquals(mapOf("kind" to "idea", "message" to text, "id" to id.toString()), fields)
    }

    @Test fun onlyMatchingReceiptConfirmsDeliveryAndRetryUsesSameId() = runBlocking {
        for (response in listOf("BUSY", "UNAVAILABLE", "<html>Login</html>", "OK:${UUID.randomUUID()}", "OK:$id bad")) {
            reply = response
            assertFalse(submitFeedback(endpoint, true, "Sorun", id))
        }
        reply = "OK:$id"
        assertTrue(submitFeedback(endpoint, true, "Sorun", id))
        val posts = requests.filter { it.first == "POST" }.map { it.second }
        assertEquals(6, posts.size)
        assertEquals(listOf("kind=issue&message=Sorun&id=$id"), posts.distinct())
    }

    @Test fun ignoresEmptyOrOversizedMessagesWithoutNetworkRequests() = runBlocking {
        assertFalse(submitFeedback(endpoint, false, " \n ", id))
        assertFalse(submitFeedback(endpoint, false, "a".repeat(1501), id))
        assertTrue(requests.isEmpty())
        assertTrue(submitFeedback(endpoint, false, "ç".repeat(1500), id))
    }
}
