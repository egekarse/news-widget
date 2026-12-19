package com.ege.newswidget

import java.util.Collections
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A timeout, an invalid record and an offline miss do not prove a summary is absent. */
internal sealed interface SummaryLookup {
    data class Hit(val text: String) : SummaryLookup
    data object Missing : SummaryLookup
    data object Unavailable : SummaryLookup
}

internal class SharedSummaries(
    private val read: suspend (String) -> SummaryLookup,
    private val publish: suspend (String, String) -> String?,
) {
    private val memory = Collections.synchronizedMap(object : LinkedHashMap<String, String>(64, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 256
    })
    private val locks = Array(32) { Mutex() }

    fun remember(id: String, text: String) { memory[id] = text }

    suspend fun lookup(id: String): SummaryLookup {
        memory[id]?.let { return SummaryLookup.Hit(it) }
        return read(id).also { if (it is SummaryLookup.Hit) remember(id, it.text) }
    }

    suspend fun resolve(id: String, legacy: String? = null, generate: suspend () -> String?): String? =
        locks[id.hashCode() and (locks.size - 1)].withLock {
            when (val state = lookup(id)) {
                is SummaryLookup.Hit -> state.text
                SummaryLookup.Unavailable -> null
                SummaryLookup.Missing -> {
                    val draft = when (val prior = legacy?.takeIf { it != id }?.let { lookup(it) }) {
                        is SummaryLookup.Hit -> prior.text
                        SummaryLookup.Unavailable -> return@withLock null
                        else -> generate() ?: return@withLock null
                    }
                    // If another device finished first, show its committed version.
                    val result = publish(id, draft) ?: draft
                    remember(id, result)
                    result
                }
            }
        }
}
