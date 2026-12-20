package com.ege.newswidget

/** A single unbound creative for the next placement. Accessed on the main thread only. */
internal class AdBuffer<T : Any>(
    private val now: () -> Long,
    private val destroy: (T) -> Unit,
    private val request: ((T?) -> Unit) -> Unit,
) {
    private var pending = false
    private var available: T? = null
    private var expiresAt = 0L
    private var retryAt = 0L
    private var closed = false

    private fun expire() {
        if (now() >= expiresAt) {
            available?.let(destroy)
            available = null
        }
    }

    fun warm() {
        expire()
        if (closed || pending || available != null || now() < retryAt) return
        pending = true
        request { creative ->
            pending = false
            if (creative == null) retryAt = now() + 30_000L
            else if (closed) destroy(creative)
            else {
                available = creative
                expiresAt = now() + 55 * 60_000L
            }
        }
    }

    /** Ownership transfers to a single view. A missed slot never subscribes to a late result. */
    fun take(): T? {
        expire()
        return available.also { available = null }
    }

    fun close() {
        closed = true
        available?.let(destroy)
        available = null
    }
}
