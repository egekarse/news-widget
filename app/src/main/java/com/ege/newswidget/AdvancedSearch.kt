package com.ege.newswidget

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Advanced search (davranis.md, 7): words to include and leave out, outlets to keep or leave out, and a date range.
 * Kept only while the app is open; nothing of a search is stored.
 */
internal data class SearchFilter(
    val include: String = "",
    val exclude: String = "",
    val outlets: List<String> = emptyList(),
    val except: Boolean = false,
    /** Start and end of the range, in milliseconds (UTC midnight from the date picker); null for none. */
    val from: Long? = null,
    val to: Long? = null,
) {
    val active get() = include.isNotBlank() || exclude.isNotBlank() || outlets.isNotEmpty() || from != null || to != null
    val count get() = listOf(include.isNotBlank(), exclude.isNotBlank(), outlets.isNotEmpty(), from != null || to != null).count { it }
}

internal object AdvancedSearch {
    private val quoted = Regex("\"[^\"]+\"|\\S+")

    /** Words and "quoted phrases", in the order typed. */
    fun terms(text: String) = quoted.findAll(text).map { it.value.trim() }.filter { it.isNotBlank() && it != "\"" }.toList()

    private fun norm(t: String) = outletQuery(t)

    /** Whether a story fits the filter's words and dates (for feeds that Google doesn't search). */
    fun fits(a: Article, words: List<String>, out: List<String>, from: Long?, to: Long?): Boolean {
        val text = norm(a.title + " " + a.summary)
        if (words.any { norm(it.trim('"')) !in text }) return false
        if (out.any { norm(it.trim('"')) in text }) return false
        if (from != null && a.time != 0L && a.time < from) return false
        if (to != null && a.time != 0L && a.time >= to + 24 * 3600_000L) return false
        return true
    }

    /** The site of an outlet, for Google's site: search. */
    fun site(p: Publisher): String? = p.siteScope() ?: runCatching { java.net.URI(p.url).host }.getOrNull()?.lowercase()
        ?.removePrefix("www.")?.removePrefix("feeds.")?.removePrefix("rss.")?.takeIf { '.' in it && it != "news.google.com" }

    private fun day(ms: Long) = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(ms)

    /** The Google News query for the words, the outlets and the dates. */
    fun query(words: List<String>, out: List<String>, sites: List<String>, except: Boolean, window: String?, from: Long?, to: Long?) =
        buildList {
            addAll(words)
            out.forEach { add("-" + it) }
            if (sites.isNotEmpty()) {
                if (except) sites.forEach { add("-site:$it") }
                else add(sites.joinToString(" OR ", "(", ")") { "site:$it" })
            }
            if (from != null) add("after:" + day(from - 24 * 3600_000L))
            if (to != null) add("before:" + day(to + 24 * 3600_000L))
            if (from == null && to == null && window != null) add("when:$window")
        }.joinToString(" ")

    /**
     * One search across the news language's editions on Google News, plus the person's own outlets and, with
     * "only these", the chosen outlets' own feeds, all checked against the same words and dates (bug 6).
     */
    suspend fun run(s: AppSettings, plain: String, f: SearchFilter, window: String?): List<Article> = withContext(Dispatchers.IO) {
        Demo.content?.let { demo -> return@withContext demo.feed().filter { plain.isBlank() || plain.trim('"').lowercase() in it.title.lowercase() } }
        val words = terms(plain) + terms(f.include)
        val out = terms(f.exclude)
        val all = (s.contentLanguage.editions.flatMap { outletDirectory(it, Feeds.custom) } + Feeds.mineOutlets()).distinctBy { it.name }
        val chosen = all.filter { it.name in f.outlets }
        val sites = chosen.mapNotNull(::site).distinct()
        val q = query(words, out, sites, f.except, window, f.from, f.to)
        val since = f.from ?: when (window) { "1d" -> System.currentTimeMillis() - 24 * 3600_000L; "7d" -> System.currentTimeMillis() - 7 * 24 * 3600_000L; else -> null }
        coroutineScope {
            val google = s.contentLanguage.editions.map { r -> async { runCatching { Feeds.search(r, q) }.getOrDefault(emptyList()) } }
            val direct = ((if (f.except) emptyList() else chosen.filter { site(it) == null || !it.url.startsWith("https://news.google.com/") }) +
                Feeds.mineOutlets().filter { f.outlets.isEmpty() || (it.name in f.outlets) != f.except })
                .distinctBy { it.url }.take(24).map { p ->
                    async { runCatching { Feeds.publisher(p) }.getOrDefault(emptyList()).filter { fits(it, words, out, since, f.to) } }
                }
            val lists = (google + direct).awaitAll()
            val excluded = if (f.except) f.outlets.map(::norm).toSet() else emptySet()
            lists.flatten().filter { norm(it.source) !in excluded }.distinctBy { it.link }.sortedByDescending { it.time }
        }
    }
}

internal val SearchFilterSaver = Saver<SearchFilter, List<Any?>>(
    save = { listOf(it.include, it.exclude, it.outlets.joinToString("\n"), it.except, it.from, it.to) },
    restore = { l -> SearchFilter(l[0] as String, l[1] as String, (l[2] as String).split('\n').filter(String::isNotBlank),
        l[3] as Boolean, l[4] as Long?, l[5] as Long?) },
)

/** The filter button beside the search box, with a dot while a filter is on. */
@Composable
internal fun AdvancedSearchButton(filter: SearchFilter, onClick: () -> Unit) {
    val label = stringResource(if (filter.active) R.string.adv_filters_on else R.string.advanced_search)
    Box(Modifier.size(48.dp).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_tune), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
        if (filter.active) Box(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 11.dp).size(6.dp)
            .background(MaterialTheme.colorScheme.secondary, CircleShape))
    }
}

/** The sheet the button opens (davranis.md, 7). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AdvancedSearchSheet(s: AppSettings, start: SearchFilter, onDismiss: () -> Unit, onApply: (SearchFilter) -> Unit) {
    var f by rememberSaveable(stateSaver = SearchFilterSaver) { mutableStateOf(start) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var dates by rememberSaveable { mutableStateOf(false) }
    val type = LocalGozetType.current
    val colors = MaterialTheme.colorScheme
    AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.advanced_search), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.heightIn(min = 16.dp))
            OutlinedTextField(f.include, { f = f.copy(include = it) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.adv_include)) }, placeholder = { Text(stringResource(R.string.adv_include_hint)) })
            Spacer(Modifier.heightIn(min = 10.dp))
            OutlinedTextField(f.exclude, { f = f.copy(exclude = it) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.adv_exclude)) }, placeholder = { Text(stringResource(R.string.adv_exclude_hint)) })
            Spacer(Modifier.heightIn(min = 18.dp))
            Text(stringResource(R.string.adv_outlets), style = type.groupTitle, color = colors.onSurfaceVariant)
            Spacer(Modifier.heightIn(min = 8.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(false to R.string.adv_only, true to R.string.adv_except).forEachIndexed { i, (except, label) ->
                    SegmentedButton(selected = f.except == except, onClick = { f = f.copy(except = except) },
                        shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(stringResource(label)) }
                }
            }
            if (f.outlets.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                f.outlets.forEach { name ->
                    InputChip(selected = true, onClick = { f = f.copy(outlets = f.outlets - name) }, label = { Text(name) },
                        trailingIcon = { Icon(painterResource(R.drawable.ic_close), null, Modifier.size(16.dp)) })
                }
            }
            TextButton(onClick = { choosing = true }) { Text(stringResource(R.string.adv_choose_outlets), color = colors.secondary) }
            Spacer(Modifier.heightIn(min = 8.dp))
            Text(stringResource(R.string.adv_date), style = type.groupTitle, color = colors.onSurfaceVariant)
            val range = f.from != null || f.to != null
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = range, onClick = { dates = true }, label = {
                    Text(if (range) rangeLabel(f.from, f.to) else stringResource(R.string.adv_range))
                })
                if (range) TextButton(onClick = { f = f.copy(from = null, to = null) }) { Text(stringResource(R.string.adv_clear)) }
            }
            Text(stringResource(R.string.adv_date_note), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { f = SearchFilter() }) { Text(stringResource(R.string.adv_clear)) }
                Spacer(Modifier.weight(1f))
                Button(onClick = { onApply(f) }) { Text(stringResource(R.string.adv_apply)) }
            }
        }
    }
    if (choosing) OutletChooser(s, f.outlets, { choosing = false }) { f = f.copy(outlets = it); choosing = false }
    if (dates) {
        val state = rememberDateRangePickerState(initialSelectedStartDateMillis = f.from, initialSelectedEndDateMillis = f.to)
        DatePickerDialog(onDismissRequest = { dates = false }, confirmButton = {
            TextButton(onClick = {
                f = f.copy(from = state.selectedStartDateMillis, to = state.selectedEndDateMillis ?: state.selectedStartDateMillis)
                dates = false
            }) { Text(stringResource(R.string.adv_apply)) }
        }, dismissButton = { TextButton(onClick = { dates = false }) { Text(stringResource(R.string.cancel)) } }) {
            DateRangePicker(state, Modifier.heightIn(max = 520.dp), title = { Text(stringResource(R.string.adv_range), Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

@Composable
internal fun rangeLabel(from: Long?, to: Long?): String {
    val fmt = remember { java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).apply { timeZone = TimeZone.getTimeZone("UTC") } }
    return listOfNotNull(from, to).distinct().joinToString(" – ") { fmt.format(java.util.Date(it)) }
}

/** Every outlet in the app and the person's own, with a search box and Select all / Clear all. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OutletChooser(s: AppSettings, start: List<String>, onDismiss: () -> Unit, onDone: (List<String>) -> Unit) {
    val all = remember(s.contentLanguage, s.customOutlets) {
        (Feeds.mineOutlets() + s.contentLanguage.editions.flatMap { outletDirectory(it, Feeds.custom) }).distinctBy { it.name }
            .sortedBy { outletQuery(it.name) }
    }
    var picked by rememberSaveable { mutableStateOf(start.joinToString("\n")) }
    val chosen = picked.split('\n').filter(String::isNotBlank).toSet()
    var find by rememberSaveable { mutableStateOf("") }
    val shown = all.filter { find.isBlank() || outletQuery(find) in outletQuery(it.name) }
    AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.adv_choose_outlets), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                val allOn = shown.isNotEmpty() && shown.all { it.name in chosen }
                TextButton(onClick = {
                    picked = (if (allOn) chosen - shown.map { it.name }.toSet() else chosen + shown.map { it.name }).joinToString("\n")
                }) { Text(stringResource(if (allOn) R.string.clear_all else R.string.select_all), color = MaterialTheme.colorScheme.secondary) }
            }
            OutlinedTextField(find, { find = it }, Modifier.fillMaxWidth(), singleLine = true,
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(18.dp)) },
                placeholder = { Text(stringResource(R.string.source_search)) })
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(shown, key = { it.name }) { p ->
                    val on = p.name in chosen
                    Row(Modifier.fillMaxWidth().clickable {
                        picked = (if (on) chosen - p.name else chosen + p.name).joinToString("\n")
                    }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = on, onCheckedChange = null)
                        Spacer(Modifier.width(12.dp))
                        Text(p.name, style = type().settingRow)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Spacer(Modifier.weight(1f))
                Button(onClick = { onDone(all.map { it.name }.filter { it in chosen }) }) { Text(stringResource(R.string.adv_apply)) }
            }
        }
    }
}

@Composable
private fun type() = LocalGozetType.current
