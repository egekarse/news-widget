package com.ege.newswidget

import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal object EventSummary {
    private const val warmLimit = 12
    data class Event(val reports: List<Article>, val text: String, val id: String)
    private val lock = Mutex()
    private val attempted = mutableSetOf<String>()
    private var warmed = 0
    var openedAt = 0L
    private val cache = object : LinkedHashMap<String, String>(40, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 120
    }

    fun event(group: List<Article>): Event {
        val reports = group.filter { it.source.isNotBlank() && it.link.isNotBlank() }
            .distinctBy { Gundem.sourceKey(it).ifBlank { it.source } }.take(4)
        val text = reports.sortedBy { it.link }.joinToString("\n\n") {
            "${it.source}: ${it.title.take(200)}\n${it.summary.take(550)}"
        }
        return Event(reports, text, AiSummary.key("event", reports.map { it.link }.sorted().joinToString("|") + "|" + text.hashCode()))
    }

    private fun key(event: Event, language: String) = "${event.id}:$language"
    fun ready(event: Event, language: String) = synchronized(cache) { cache[key(event, language)] }

    suspend fun resolve(event: Event, language: String, warm: Boolean = false): String? = lock.withLock {
        ready(event, language)?.let { return@withLock it }
        if (!AiSummary.enabled || event.text.length < 100) return@withLock null
        if (warm && (warmed >= warmLimit || !attempted.add(key(event, language)))) return@withLock null
        if (warm) warmed++
        val started = SystemClock.elapsedRealtime()
        val summary = try {
            AiSummary.event(event.id, event.text, language)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("GozetSummary", "event_failure=" + e.javaClass.simpleName)
            null
        }
        if (summary != null) synchronized(cache) { cache[key(event, language)] = summary }
        Log.i("GozetSummary", "resolve_ms=${SystemClock.elapsedRealtime() - started} warm=$warm ready=${summary != null}")
        summary
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SummaryReader(
    article: Article, others: List<Article>, settings: AppSettings, saved: Boolean,
    back: () -> Unit, site: (Article) -> Unit, save: (Article) -> Unit,
) {
    val context = LocalContext.current
    val event = remember(article, others) { EventSummary.event(listOf(article) + others) }
    val language = settings.summaryLanguage.ifBlank { "TR" }
    var summary by remember(event, language) { mutableStateOf(EventSummary.ready(event, language)) }
    var loading by remember(event, language) { mutableStateOf(summary == null && settings.aiSummary && event.text.length >= 100) }
    val entered = remember(event) { EventSummary.openedAt.takeIf { it > 0 } ?: SystemClock.elapsedRealtime() }
    LaunchedEffect(event) {
        withFrameNanos { }
        Log.i("GozetSummary", "reader_frame_ms=${SystemClock.elapsedRealtime() - entered} cached=${summary != null}")
    }
    LaunchedEffect(summary) {
        if (summary != null) {
            withFrameNanos { }
            Log.i("GozetSummary", "summary_frame_ms=${SystemClock.elapsedRealtime() - entered}")
        }
    }
    LaunchedEffect(event, language, settings.aiSummary) {
        if (loading) try {
            summary = EventSummary.resolve(event, language)
        } finally { loading = false }
    }
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.event_reader)) },
        navigationIcon = { BackButton(back) }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(article.title, style = MaterialTheme.typography.headlineMedium)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            val text = summary
            if (text != null) {
                Text(stringResource(R.string.ai_summary), style = MaterialTheme.typography.labelLarge)
                for (point in AiSummary.points(text)) Text("•  $point")
            } else {
                if (!loading) Text(stringResource(R.string.event_no_summary))
                for (report in event.reports.ifEmpty { listOf(article) }) {
                    Text(report.source, style = MaterialTheme.typography.labelLarge)
                    Text(report.title, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { save(article) }) {
                    Text(stringResource(if (saved) R.string.event_remove_saved else R.string.save))
                }
                OutlinedButton(onClick = {
                    val share = listOfNotNull(article.title, text?.let { AiSummary.points(it).joinToString("\n") },
                        ArticleLinks.share(article.link)).joinToString("\n\n")
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, share), null))
                }) { Text(stringResource(R.string.share)) }
            }
            Text(stringResource(R.string.event_sources, event.reports.size), style = MaterialTheme.typography.titleMedium)
            for (source in event.reports.ifEmpty { listOf(article) }) {
                TextButton(onClick = { site(source) }) { Text(source.source.ifBlank { source.title }) }
            }
        }
    }
}
