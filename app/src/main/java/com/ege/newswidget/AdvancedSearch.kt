package com.ege.newswidget

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

    /** The words with the newly typed ones added, each once. */
    fun add(words: String, typed: String): String = (terms(words) + terms(typed)).distinctBy { norm(it) }.joinToString(" ")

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
        val since = f.from ?: when (window) { "1d" -> 1; "3d" -> 3; "7d" -> 7; else -> null }?.let { System.currentTimeMillis() - it * 24 * 3600_000L }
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

/** The sheet the button opens (davranis.md, 7; Ege's layout of Dec 26). [window] is the Ara page's time choice. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AdvancedSearchSheet(s: AppSettings, start: SearchFilter, window: String, onDismiss: () -> Unit,
                                 onApply: (SearchFilter, String) -> Unit) {
    var f by rememberSaveable(stateSaver = SearchFilterSaver) { mutableStateOf(start) }
    var w by rememberSaveable { mutableStateOf(window) }
    var include by rememberSaveable { mutableStateOf("") }
    var exclude by rememberSaveable { mutableStateOf("") }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var dates by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(0) }
    val colors = MaterialTheme.colorScheme
    val range = f.from != null || f.to != null
    val set = f.active || w.isNotEmpty() || include.isNotBlank() || exclude.isNotBlank()
    // A word still being typed counts when Ara is pressed.
    fun done() = f.copy(include = AdvancedSearch.add(f.include, include), exclude = AdvancedSearch.add(f.exclude, exclude))
    AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.advanced_search), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold))
                TextButton(enabled = set, onClick = { f = SearchFilter(); w = ""; include = ""; exclude = "" }) {
                    Text(stringResource(R.string.adv_clear), fontSize = 15.sp, fontWeight = FontWeight.Medium,
                        color = if (set) colors.secondary else colors.outline.copy(alpha = 0.7f))
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(14.dp))
                Column(Modifier.fillMaxWidth().background(colors.surfaceContainer, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp)) {
                    WordField(R.string.adv_include, f.include, include, { include = it }) { all, typed -> f = f.copy(include = all); include = typed }
                    HorizontalDivider(color = colors.outlineVariant)
                    WordField(R.string.adv_exclude, f.exclude, exclude, { exclude = it }) { all, typed -> f = f.copy(exclude = all); exclude = typed }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surfaceContainer)
                    .clickable { choosing = true }.heightIn(min = 60.dp).padding(start = 16.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.adv_outlets), Modifier.weight(1f), fontSize = 16.sp, color = colors.onSurface)
                    val n = f.outlets.size
                    Text(when {
                        n == 0 -> stringResource(R.string.adv_all)
                        f.except -> pluralStringResource(R.plurals.adv_except_n, n, n)
                        else -> pluralStringResource(R.plurals.adv_only_n, n, n)
                    }, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (n == 0) colors.onSurfaceVariant else colors.secondary)
                    Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.padding(start = 4.dp).size(18.dp), tint = colors.onSurfaceVariant)
                }
                Spacer(Modifier.height(20.dp))
                Text(stringResource(R.string.adv_date), Modifier.padding(start = 4.dp), fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    color = colors.onSurfaceVariant)
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to R.string.adv_any, "1d" to R.string.adv_today, "3d" to R.string.adv_3d, "7d" to R.string.adv_7d).forEach { (v, label) ->
                        SheetChip(stringResource(label), !range && w == v) { w = v; f = f.copy(from = null, to = null) }
                    }
                    SheetChip(if (range) rangeLabel(f.from, f.to) else stringResource(R.string.adv_range), range || dates) { dates = !dates || range }
                }
                // Two of Google's own calendars, one for each end (Ege, Dec 27).
                if (dates || range) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DayBox(stringResource(R.string.adv_from), f.from, Modifier.weight(1f)) { picking = 1 }
                    DayBox(stringResource(R.string.adv_to), f.to, Modifier.weight(1f)) { picking = 2 }
                }
                Spacer(Modifier.height(24.dp))
            }
            Button(onClick = { onApply(done(), if (range) "" else w) },
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp).height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.background)) {
                Text(stringResource(R.string.adv_search), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (choosing) OutletChooser(s, f.outlets, f.except, { choosing = false }) { list, except -> f = f.copy(outlets = list, except = except); choosing = false }
    if (picking == 1) GoogleDate(stringResource(R.string.adv_from), f.from, null, f.to, { picking = 0 }) { d ->
        f = f.copy(from = d, to = f.to ?: d); picking = 0 }
    if (picking == 2) GoogleDate(stringResource(R.string.adv_to), f.to ?: f.from, f.from, null, { picking = 0 }) { d ->
        f = f.copy(from = f.from ?: d, to = d); picking = 0 }
}

/** One end of the range: its name and day, or Seç. */
@Composable
private fun DayBox(label: String, day: Long?, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(colors.surfaceContainer).clickable(onClick = onClick)
        .heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 9.dp), verticalArrangement = Arrangement.Center) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant, maxLines = 1)
        Text(day?.let { rangeLabel(it, it) } ?: stringResource(R.string.adv_pick), fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            color = if (day == null) colors.onSurfaceVariant else colors.onSurface, maxLines = 1)
    }
}

/** A chip of the sheet: 40 dp, the card colour, Kil when chosen (Ege's layout). */
@Composable
private fun SheetChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp))
        .background(if (selected) colors.secondaryContainer else colors.surfaceContainer)
        .selectable(selected, role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick)
        .padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (selected) colors.onSecondaryContainer else colors.onSurface)
    }
}

/** Include or exclude: the words as chips with an x, then the box for the next word. Enter or a comma makes a chip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordField(title: Int, words: String, typed: String, onTyped: (String) -> Unit, onChange: (String, String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val list = AdvancedSearch.terms(words)
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(stringResource(title), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant)
        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            list.forEach { word ->
                val remove = stringResource(R.string.adv_remove_word, word.trim('"'))
                Row(Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(18.dp)).background(colors.secondaryContainer)
                    .clickable(onClickLabel = remove) { onChange(list.filter { it != word }.joinToString(" "), typed) }
                    .padding(start = 14.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(word.trim('"'), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.onSecondaryContainer)
                    Icon(painterResource(R.drawable.ic_close), null, Modifier.padding(start = 6.dp).size(14.dp), tint = colors.onSecondaryContainer)
                }
            }
            androidx.compose.foundation.text.BasicTextField(typed, { v ->
                if (',' in v) onChange(AdvancedSearch.add(words, v.replace(',', ' ')), "") else onTyped(v.take(80))
            }, Modifier.widthIn(min = 96.dp).heightIn(min = 36.dp).wrapContentHeight(Alignment.CenterVertically),
                singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, color = colors.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.secondary),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onChange(AdvancedSearch.add(words, typed), "") }),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (typed.isEmpty()) Text(stringResource(R.string.adv_add_word), fontSize = if (list.isEmpty()) 16.sp else 15.sp, color = colors.outline)
                        field()
                    }
                })
        }
    }
}

@Composable
internal fun rangeLabel(from: Long?, to: Long?): String {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0] ?: java.util.Locale.getDefault()
    val a = (from ?: to)?.let(DateRange::date) ?: return ""
    return DateRange.label(a, (to ?: from)!!.let(DateRange::date), locale)
}

/** Every outlet in the app and the person's own: only these or all but these, a search box, Select all, round marks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OutletChooser(s: AppSettings, start: List<String>, startExcept: Boolean, onDismiss: () -> Unit,
                          onDone: (List<String>, Boolean) -> Unit) {
    val all = remember(s.contentLanguage, s.customOutlets) {
        (Feeds.mineOutlets() + s.contentLanguage.editions.flatMap { outletDirectory(it, Feeds.custom) }).distinctBy { it.name }
            .sortedBy { outletQuery(it.name) }
    }
    // The ones chosen when the page opened come first.
    val order = remember(all) { all.sortedBy { it.name !in start } }
    var picked by rememberSaveable { mutableStateOf(start.joinToString("\n")) }
    var except by rememberSaveable { mutableStateOf(startExcept) }
    val chosen = picked.split('\n').filter(String::isNotBlank).toSet()
    var find by rememberSaveable { mutableStateOf("") }
    val shown = order.filter { find.isBlank() || outletQuery(find) in outletQuery(it.name) }
    val colors = MaterialTheme.colorScheme
    AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.adv_outlets), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold))
                val allOn = shown.isNotEmpty() && shown.all { it.name in chosen }
                TextButton(onClick = {
                    picked = (if (allOn) chosen - shown.map { it.name }.toSet() else chosen + shown.map { it.name }).joinToString("\n")
                }) { Text(stringResource(if (allOn) R.string.clear_all else R.string.select_all), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.secondary) }
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().height(44.dp)
                .background(colors.surfaceContainer, RoundedCornerShape(22.dp)).padding(3.dp).selectableGroup()) {
                listOf(false to R.string.adv_only, true to R.string.adv_except).forEach { (v, label) ->
                    val on = except == v
                    Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(19.dp))
                        .background(if (on) colors.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { except = v }, contentAlignment = Alignment.Center) {
                        Text(stringResource(label), fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (on) colors.onSecondaryContainer else colors.onSurface)
                    }
                }
            }
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(46.dp).background(colors.surfaceContainer, RoundedCornerShape(23.dp))
                .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_search), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                androidx.compose.foundation.text.BasicTextField(find, { find = it }, Modifier.weight(1f), singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, color = colors.onSurface),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.secondary),
                    decorationBox = { field ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (find.isEmpty()) Text(stringResource(R.string.source_search), fontSize = 15.sp, color = colors.onSurfaceVariant)
                            field()
                        }
                    })
            }
            LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().padding(top = 6.dp)) {
                items(shown, key = { it.name }) { p ->
                    val on = p.name in chosen
                    Column {
                        Row(Modifier.fillMaxWidth().selectable(on, role = androidx.compose.ui.semantics.Role.Checkbox) {
                            picked = (if (on) chosen - p.name else chosen + p.name).joinToString("\n")
                        }.heightIn(min = 52.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(p.name, Modifier.weight(1f), fontSize = 16.sp, color = colors.onSurface)
                            if (on) Box(Modifier.size(24.dp).background(colors.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(14.dp), tint = colors.onSecondaryContainer)
                            } else Box(Modifier.size(24.dp).border(1.6.dp, colors.outline, CircleShape))
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = colors.outlineVariant.copy(alpha = 0.6f))
                    }
                }
            }
            val n = chosen.size
            Button(onClick = { onDone(all.map { it.name }.filter { it in chosen }, except) },
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp).height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.background)) {
                Text(if (n == 0) stringResource(R.string.adv_all_sources) else pluralStringResource(R.plurals.adv_apply_n, n, n),
                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun type() = LocalGozetType.current
