package com.ege.newswidget

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

internal enum class NoticeKind(val label: Int) {
    BREAKING(R.string.breaking_news), FOLLOWING(R.string.tracking), DAILY(R.string.digest_title)
}

internal data class Notice(val sentAt: Long, val kind: NoticeKind, val stories: List<Pair<Article, String>>)

// Keep the actual displayed lines separate from the original articles opened in the reader.
// This store stays on the device, outside account sync and the worker's suppression history.
private val Context.inbox by preferencesDataStore("notification_inbox")
private val history = stringPreferencesKey("history")
private const val LIMIT = 50

internal fun encodeNotices(items: List<Notice>) = items.take(LIMIT).joinToString("\n\n") { item ->
    val lines = item.stories.joinToString("\n") { (article, line) ->
        line.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ') + "\t" + encode(listOf(article))
    }
    "${item.sentAt}\t${item.kind.name}\n$lines"
}

internal fun decodeNotices(raw: String?): List<Notice> = raw.orEmpty().split("\n\n").mapNotNull { block ->
    val header = block.substringBefore('\n')
    val sentAt = header.substringBefore('\t').toLongOrNull() ?: return@mapNotNull null
    val kind = NoticeKind.entries.find { it.name == header.substringAfter('\t') } ?: return@mapNotNull null
    val stories = block.lineSequence().drop(1).mapNotNull { row ->
        val line = row.substringBefore('\t')
        val article = decode(row.substringAfter('\t', "")).singleOrNull()
        if (line.isBlank() || article == null || article.link.isBlank()) null else article to line
    }.toList()
    if (stories.isEmpty()) null else Notice(sentAt, kind, stories)
}.take(LIMIT)

internal suspend fun Context.postNotice(id: Int, notification: Notification, kind: NoticeKind, stories: List<Pair<Article, String>>) {
    val manager = getSystemService(NotificationManager::class.java)
    if (!manager.areNotificationsEnabled() ||
        manager.getNotificationChannel(notification.channelId)?.importance == NotificationManager.IMPORTANCE_NONE) return
    try {
        manager.notify(id, notification)
    } catch (_: SecurityException) {
        return // Permission was revoked during the check.
    }
    val item = Notice(System.currentTimeMillis(), kind, stories)
    try {
        inbox.edit { prefs -> prefs[history] = encodeNotices(listOf(item) + decodeNotices(prefs[history])) }
    } catch (_: IOException) {
        // A storage failure must not trigger a second delivery.
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationInbox(onOpen: (Article) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val notices by remember(context) {
        context.inbox.data.map { decodeNotices(it[history]) }.catch {
            if (it !is IOException) throw it
            emit(emptyList())
        }
    }.collectAsState(initial = null)
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.notifications)) }, navigationIcon = { BackButton(onBack) })
    }) { padding ->
        val entries = notices ?: return@Scaffold
        if (entries.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.inbox_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else LazyColumn(
            Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(entries) { item ->
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(item.kind.label), Modifier.weight(1f),
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(DateUtils.formatDateTime(context, item.sentAt,
                                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        item.stories.forEachIndexed { index, (article, line) ->
                            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            Column(Modifier.fillMaxWidth().clickable { onOpen(article) }.padding(16.dp, 12.dp)) {
                                Text(line, style = MaterialTheme.typography.titleMedium)
                                if (article.source.isNotBlank()) Text(article.source, Modifier.padding(top = 4.dp),
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
