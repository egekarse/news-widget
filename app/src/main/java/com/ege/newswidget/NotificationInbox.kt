package com.ege.newswidget

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.text.format.DateUtils
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

internal enum class NoticeKind(val label: Int) {
    BREAKING(R.string.breaking_news), FOLLOWING(R.string.tracking), DAILY(R.string.digest_title), HIGHLIGHT(R.string.highlights)
}

internal data class Notice(
    val sentAt: Long, val kind: NoticeKind, val stories: List<Pair<Article, String>>,
    val votes: Map<String, Int> = emptyMap(),
) {
    fun rate(link: String, value: Int): Notice {
        if (value !in -1..1 || stories.none { it.first.link == link }) return this
        return copy(votes = if (value == 0) votes - link else votes + (link to value))
    }
}

// Keep the actual displayed lines separate from the original articles opened in the reader.
// This store stays on the device, outside account sync and the worker's suppression history.
private val Context.inbox by preferencesDataStore("notification_inbox")
private val history = stringPreferencesKey("history")
private val seenAt = androidx.datastore.preferences.core.longPreferencesKey("seen_at")

/** A notification came after the inbox was last opened: the bell gets its dot. */
@Composable
internal fun inboxUnread(): Boolean {
    val context = LocalContext.current
    val unread by remember(context) {
        context.inbox.data.map { p -> (decodeNotices(p[history]).maxOfOrNull { it.sentAt } ?: 0L) > (p[seenAt] ?: 0L) }
            .flowOn(Dispatchers.Default).catch { if (it !is IOException) throw it; emit(false) }
    }.collectAsState(initial = false)
    return unread
}
private const val LIMIT = 50

internal fun encodeNotices(items: List<Notice>) = items.take(LIMIT).joinToString("\n\n") { item ->
    val lines = item.stories.joinToString("\n") { (article, line) ->
        line.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ') + "\t" + encode(listOf(article))
    }
    val votes = item.stories.joinToString(",") { (item.votes[it.first.link] ?: 0).toString() }
    "${item.sentAt}\t${item.kind.name}\t$votes\n$lines"
}

internal fun decodeNotices(raw: String?): List<Notice> = raw.orEmpty().split("\n\n").mapNotNull { block ->
    val header = block.substringBefore('\n')
    val sentAt = header.substringBefore('\t').toLongOrNull() ?: return@mapNotNull null
    val fields = header.split('\t')
    val kind = NoticeKind.entries.find { it.name == fields.getOrNull(1) } ?: return@mapNotNull null
    val stories = block.lineSequence().drop(1).mapNotNull { row ->
        val line = row.substringBefore('\t')
        val article = decode(row.substringAfter('\t', "")).singleOrNull()
        if (line.isBlank() || article == null || article.link.isBlank()) null else article to line
    }.toList()
    // Version 125 stored just the timestamp and kind, with no ratings.
    val values = fields.getOrNull(2)?.split(',').orEmpty()
    val votes = stories.mapIndexedNotNull { index, (article, _) ->
        values.getOrNull(index)?.toIntOrNull()?.takeIf { it == 1 || it == -1 }?.let { article.link to it }
    }.toMap()
    if (stories.isEmpty()) null else Notice(sentAt, kind, stories, votes)
}.take(LIMIT)

internal suspend fun Context.notificationPreferences(enabled: Boolean): NotificationPreferences {
    if (!enabled) return NotificationPreferences.NONE
    return try {
        NotificationPreferences(decodeNotices(inbox.data.first()[history]))
    } catch (_: IOException) { NotificationPreferences.NONE }
}

internal suspend fun Context.voteOnNotice(sentAt: Long, value: Int, link: String? = null, notificationId: Int? = null): Boolean {
    var found = false
    try {
        inbox.edit { prefs ->
            val updated = decodeNotices(prefs[history]).map { item ->
                if (item.sentAt != sentAt) return@map item
                val target = link ?: item.stories.singleOrNull()?.first?.link?.takeIf {
                    item.kind != NoticeKind.DAILY && it.hashCode() == notificationId
                } ?: return@map item
                found = true
                item.rate(target, value)
            }
            if (found) prefs[history] = encodeNotices(updated)
        }
    } catch (_: IOException) { return false }
    return found
}

internal suspend fun Context.clearNotificationVotes() {
    inbox.edit { prefs ->
        prefs[history] = encodeNotices(decodeNotices(prefs[history]).map { it.copy(votes = emptyMap()) })
    }
}

internal suspend fun Context.postNotice(
    id: Int, builder: Notification.Builder, kind: NoticeKind, stories: List<Pair<Article, String>>, feedback: Boolean = false,
    sentAt: Long = System.currentTimeMillis(),
) {
    val manager = getSystemService(NotificationManager::class.java)
    if (feedback) builder.addFeedbackActions(this, sentAt, id)
    val posted = builder.build()
    if (!manager.areNotificationsEnabled() ||
        manager.getNotificationChannel(posted.channelId)?.importance == NotificationManager.IMPORTANCE_NONE) return
    try {
        manager.notify(id, posted)
    } catch (_: SecurityException) {
        return // Permission was revoked during the check.
    }
    val item = Notice(sentAt, kind, stories)
    try {
        inbox.edit { prefs -> prefs[history] = encodeNotices(listOf(item) + decodeNotices(prefs[history])) }
    } catch (_: IOException) {
        // A storage failure must not trigger a second delivery.
    }
}

internal fun digestPosition(entries: List<Notice>, sentAt: Long): Int {
    val match = entries.indexOfFirst { it.kind == NoticeKind.DAILY && it.sentAt == sentAt }
    return if (match >= 0) match else 0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationInbox(
    personalize: Boolean, showImages: Boolean, focus: Long?, onFocused: () -> Unit,
    onOpen: (Article) -> Unit, onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notices by remember(context) {
        context.inbox.data.map { decodeNotices(it[history]) }.flowOn(Dispatchers.Default).catch {
            if (it !is IOException) throw it
            emit(emptyList())
        }
    }.collectAsState(initial = null)
    val list = rememberLazyListState()
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.notifications), fontWeight = FontWeight.SemiBold) },
            navigationIcon = { BackButton(onBack) })
    }) { padding ->
        val entries = notices ?: return@Scaffold
        LaunchedEffect(entries) {
            val newest = entries.maxOfOrNull { it.sentAt } ?: return@LaunchedEffect
            context.inbox.edit { it[seenAt] = newest }
        }
        LaunchedEffect(focus, entries) {
            if (focus != null && entries.isNotEmpty()) {
                list.scrollToItem(digestPosition(entries, focus))
                onFocused()
            }
        }
        if (entries.isEmpty()) {
            Column(Modifier.padding(padding).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
                Box(Modifier.size(56.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_bell), null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Text(stringResource(R.string.inbox_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }
        val zone = ZoneId.systemDefault()
        val days = remember(entries, zone) { entries.map { Instant.ofEpochMilli(it.sentAt).atZone(zone).toLocalDate() } }
        val today = LocalDate.now(zone)
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(), state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(entries, key = { _, n -> "${n.sentAt}:${n.kind}:${n.stories.first().first.link}" }) { index, item ->
                Column {
                    if (days.getOrNull(index - 1) != days[index]) {
                        val label = when (days[index]) {
                            today -> stringResource(R.string.inbox_today)
                            today.minusDays(1) -> stringResource(R.string.inbox_yesterday)
                            else -> DateUtils.formatDateTime(context, item.sentAt, DateUtils.FORMAT_SHOW_DATE)
                        }
                        Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 10.dp).semantics { heading() })
                    }
                    NoticeCard(item, personalize, showImages, onOpen) { link, vote ->
                        scope.launch { context.voteOnNotice(item.sentAt, vote, link) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeCard(
    notice: Notice, personalize: Boolean, showImages: Boolean, onOpen: (Article) -> Unit,
    onVote: (String, Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val daily = notice.kind == NoticeKind.DAILY
    val icon = when (notice.kind) {
        NoticeKind.DAILY -> R.drawable.ic_feed
        NoticeKind.FOLLOWING -> R.drawable.ic_focus
        NoticeKind.BREAKING -> R.drawable.ic_bell
        NoticeKind.HIGHLIGHT -> R.drawable.ic_feed
    }
    Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainerLow) {
        Column {
            Row(Modifier.fillMaxWidth()
                .background(if (daily) colors.secondaryContainer else colors.surfaceContainerLow)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (daily) 12.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val head = if (daily) colors.onSecondaryContainer else colors.secondary
                Icon(painterResource(icon), null, tint = head, modifier = Modifier.size(18.dp))
                Text(stringResource(notice.kind.label), Modifier.weight(1f), color = head,
                    fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                Text(DateUtils.formatDateTime(LocalContext.current, notice.sentAt, DateUtils.FORMAT_SHOW_TIME),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (daily) colors.onSecondaryContainer else colors.onSurfaceVariant)
            }
            notice.stories.forEachIndexed { index, (article, line) ->
                if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                    color = colors.outlineVariant.copy(alpha = .55f), thickness = .5.dp)
                Column(Modifier.fillMaxWidth().clickable { onOpen(article) }
                    .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 4.dp)) {
                    Text(line, Modifier.padding(end = 6.dp), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
                    Row(Modifier.fillMaxWidth().heightIn(min = if (personalize) 48.dp else 36.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        OutletLogo(article, showImages)
                        Text(article.source, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant)
                        if (personalize) {
                            val vote = notice.votes[article.link]
                            VoteButton(1, vote == 1) { onVote(article.link, it) }
                            VoteButton(-1, vote == -1) { onVote(article.link, it) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoteButton(value: Int, selected: Boolean, onVote: (Int) -> Unit) {
    val label = stringResource(if (value == 1) R.string.notification_more else R.string.notification_less)
    val colors = MaterialTheme.colorScheme
    val background by animateColorAsState(colors.secondaryContainer.copy(alpha = if (selected) 1f else 0f),
        label = "vote")
    IconToggleButton(checked = selected, onCheckedChange = { onVote(if (it) value else 0) },
        modifier = Modifier.size(48.dp).semantics { contentDescription = label }) {
        Box(Modifier.size(36.dp).background(background, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(voteIcon(value, selected)), null, Modifier.size(20.dp),
                tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant)
        }
    }
}
