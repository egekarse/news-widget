package com.ege.newswidget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

internal fun suggestedRegion(input: String): Region? {
    fun host(s: String) = s.trim().lowercase().substringAfter("://").substringBefore('/').substringBefore('?')
        .substringBefore(':').removePrefix("www.").trimEnd('.')
    val domain = host(input)
    if ('.' !in domain || '@' in domain) return null
    val matches = PUBLISHERS.filterValues { list -> list.any { (it.siteScope() ?: host(it.url)) == domain } }.keys
    if (matches.size == 1 && matches.first() != Region.WORLD) return matches.first()
    if (domain.endsWith(".ct.tr")) return Region.KKTC
    val suffix = domain.substringAfterLast('.')
    if (suffix == "uk") return Region.UK
    return Region.entries.firstOrNull { it != Region.WORLD && it.gl.lowercase() == suffix }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppTextSizePicker(s: AppSettings, change: (AppTextSize) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.text_size)
    PreferenceLink(title, stringResource(s.appTextSize.labelRes)) { open = true }
    if (open) {
        AppSheet(onDismissRequest = { open = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                .padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                val compact = s.density == 2
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.text_size_example), fontWeight = FontWeight.SemiBold,
                            fontSize = (if (compact) 15 else 17).sp, lineHeight = (if (compact) 20 else 23).sp)
                        Text(stringResource(R.string.app_name), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                ChoiceChips(AppTextSize.entries, s.appTextSize, { stringResource(it.labelRes) }, change)
                Button(onClick = { open = false }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ok)) }
            }
        }
    }
}

@Composable
internal fun DensityPicker(s: AppSettings, change: (Int) -> Unit) {
    SectionTitle(stringResource(R.string.density))
    ChoiceChips(listOf(1, 2), s.density, { stringResource(if (it == 1) R.string.balanced else R.string.compact) }, change)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OutletChoices(s: AppSettings, list: List<Publisher>, toggle: (String) -> Unit) {
    val names = list.map { it.name }.distinct()
    // Select all / Clear all for the group (davranis.md, 3).
    val allOn = names.none { it in s.muted }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = { names.filter { (it in s.muted) != allOn }.forEach(toggle) }) {
            Text(stringResource(if (allOn) R.string.clear_all else R.string.select_all), color = MaterialTheme.colorScheme.secondary)
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        list.distinctBy { it.name }.forEach { p ->
            val on = p.name !in s.muted
            FilterChip(selected = on, onClick = { toggle(p.name) },
                label = { Text(if (on) "✓ " + p.name else p.name) })
        }
    }
}

internal fun AppSettings.toggleOutlet(name: String) =
    copy(muted = if (name in muted) muted - name else muted + name)

@Composable
internal fun CountrySettings(s: AppSettings, edit: ((AppSettings) -> AppSettings) -> Unit) {
    val tabs = s.tabs()
    var editing by rememberSaveable { mutableStateOf(false) }
    var choosingHome by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf<Region?>(null) }
    fun change(regions: List<Region>) = edit { it.copy(regions = regions) }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.countries), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        TextButton(onClick = { editing = !editing; expanded = null }) {
            Text(stringResource(if (editing) R.string.ok else R.string.edit_countries), color = MaterialTheme.colorScheme.secondary)
        }
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
            if (editing) {
                RegionPicker(tabs, changeHome = { choosingHome = true }, onChange = ::change)
            } else {
                tabs.forEachIndexed { index, r ->
                    val outlets = Feeds.outlets(r).distinctBy { it.name }
                    val open = expanded == r
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 10.dp), thickness = 0.5.dp)
                    Row(Modifier.fillMaxWidth().clickable(enabled = outlets.isNotEmpty()) {
                        expanded = if (open) null else r
                    }.heightIn(min = 52.dp).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CountryMark(r)
                        Column(Modifier.weight(1f)) {
                            Text(regionName(r), style = MaterialTheme.typography.bodyLarge)
                            if (r == s.home) Text(stringResource(R.string.home_country),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        }
                        if (outlets.isNotEmpty()) {
                            val active = outlets.count { it.name !in s.muted }
                            Text(stringResource(R.string.active_sources, active, outlets.size),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if (open) "▴" else "▾")
                        }
                    }
                    if (open) OutletChoices(s, outlets) { name -> edit { it.toggleOutlet(name) } }
                }
                AddRegionButton(tabs, ::change)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    if (choosingHome) AppAlertDialog(
        onDismissRequest = { choosingHome = false },
        title = { Text(stringResource(R.string.home_country)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            ChoiceChips(COUNTRIES, s.home, { regionName(it) }, { r ->
                edit { it.copy(home = r, regions = it.tabs()) }
                choosingHome = false
            }, marker = { CountryMark(it) })
        } },
        confirmButton = { TextButton(onClick = { choosingHome = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun SectorMenu(s: AppSettings, selectedOnly: Boolean, toggle: (String) -> Unit) {
    val local = Region.TURKIYE in s.tabs()
    val english = Region.WORLD in s.tabs()
    val ctx = LocalContext.current
    val topics = PRESET_TOPICS.filter {
        ((local && it.id in TRADE_FEEDS) || (english && (it.id in ENGLISH_FEEDS || it.id == WORLD_TOPIC)) || it.id == WORLD_TOPIC) &&
            (!selectedOnly || it.id in s.topics)
    }.sortedByDescending { it.id in s.topics }
    if (topics.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf("") }
    // The lists of the news language: Turkish outlets, the English ones, or both (davranis.md, 1).
    fun outlets(id: String) = ((if (!local) emptyList() else if (id == WORLD_TOPIC) Feeds.worldPublishers(s.international)
        else TRADE_FEEDS[id].orEmpty()) +
        (if (!english) emptyList() else if (id == WORLD_TOPIC) PUBLISHERS.getValue(Region.WORLD) else ENGLISH_FEEDS[id].orEmpty()))
        .distinctBy { it.name }
    if (!selectedOnly) {
        // No counts on the row or its groups (davranis.md, 24).
        PreferenceEditor(stringResource(R.string.specialists), "") {
            var query by rememberSaveable { mutableStateOf("") }
            OutletSearch(query) { query = it }
            if (query.isNotBlank()) {
                val q = outletQuery(query)
                topics.flatMap { outlets(it.id) }.distinctBy { it.name }.filter { q in outletQuery(it.name) }
                    .forEachIndexed { i, p -> if (i > 0) PreferenceDivider(); OutletSwitch(s, p, toggle) }
                return@PreferenceEditor
            }
            topics.forEachIndexed { index, topic ->
                val list = outlets(topic.id)
                val chosen = open == topic.id
                if (index > 0) PreferenceDivider()
                OutletGroupRow(topic.label(ctx), chosen) { open = if (chosen) "" else topic.id }
                if (chosen) OutletSwitchList(s, list, searchable = false, toggle)
            }
        }
        return
    }
    OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.specialists) + if (expanded) " ▴" else " ▾")
    }
    if (!expanded) {
        if (selectedOnly) Hint(topics.joinToString(" · ") { it.label(ctx) })
        return
    }
    Hint(stringResource(R.string.sector_hint))
    topics.forEach { topic ->
        val list = outlets(topic.id)
        TextButton(onClick = { open = if (open == topic.id) "" else topic.id }) {
            Text((if (topic.id in s.topics) "✓ " else "") + topic.label(ctx) + if (open == topic.id) " ▴" else " ▾")
        }
        if (open == topic.id) OutletChoices(s, list, toggle)
    }
}

@Composable
internal fun PersonalisationSettings(s: AppSettings, onToggle: (Boolean) -> Unit, onSourcesChanged: () -> Unit) {
    val context = LocalContext.current
    val revision by Interests.version.collectAsState()
    val preferred by produceState<List<String>?>(null, revision) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            Interests.load(context)
            Interests.preferredSources()
        }
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.padding(vertical = 6.dp), shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            SwitchRow(stringResource(R.string.personalize_switch), s.personalize, onToggle)
            HorizontalDivider(Modifier.padding(top = 4.dp), thickness = .5.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.you_like), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = { editing = true }, enabled = preferred != null) {
                    Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.edit_sources),
                        modifier = Modifier.size(20.dp), tint = colors.secondary)
                }
            }
            if (!preferred.isNullOrEmpty()) {
                Text(preferred.orEmpty().take(5).joinToString(" · "), Modifier.padding(bottom = 10.dp),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
    }
    if (editing) preferred?.let { SourceEditor(s, it, onSourcesChanged) { editing = false } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceEditor(s: AppSettings, preferred: List<String>, onChange: () -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf(false) }
    // Keep the tapped row in place until the editor is closed.
    val initial = rememberSaveable { ArrayList(preferred) }
    var draft by rememberSaveable { mutableStateOf(ArrayList(initial)) }
    var clear by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val choices = remember(initial, s.customOutlets, s.muted, s.international, s.topics, s.regions, s.home) {
        val countries = s.tabs().flatMap { Feeds.outlets(it) }
        val topics = if (Region.TURKIYE in s.tabs())
            TRADE_FEEDS.filterKeys { it in s.topics && it != WORLD_TOPIC }.values.flatten() else emptyList()
        val world = if (WORLD_TOPIC in s.topics) Feeds.worldPublishers(s.international) else emptyList()
        val available = (countries + topics + world).map { it.name }.filterNot { it in s.muted }.sortedBy(::outletQuery)
        (initial + available).distinct()
    }
    val visible = remember(query, choices) {
        val term = outletQuery(query)
        choices.filter { term in outletQuery(it) }
    }
    AppFullScreenDialog(close) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = close) {
                        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                    }
                    Text(stringResource(R.string.you_like), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    TextButton(onClick = { confirm = true }) {
                        Text(stringResource(R.string.clear_preferences), color = colors.error)
                    }
                }
                OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth()
                    .padding(vertical = 10.dp), shape = MaterialTheme.shapes.large,
                    singleLine = true, placeholder = { Text(stringResource(R.string.source_search)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear_search))
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = colors.secondary,
                        unfocusedBorderColor = colors.outlineVariant))
                Surface(Modifier.weight(1f).fillMaxWidth(), shape = MaterialTheme.shapes.large,
                    color = colors.surfaceContainerLow) {
                    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                    LaunchedEffect(query) { listState.scrollToItem(0) }
                    LazyColumn(state = listState) {
                        if (visible.isEmpty()) item { Text(stringResource(R.string.source_empty), Modifier.padding(16.dp)) }
                        items(visible, key = { it }) { name ->
                            val selected = name in draft
                            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp)
                                .toggleable(selected, role = Role.Checkbox, onValueChange = {
                                    draft = ArrayList(if (it) draft + name else draft - name)
                                }).padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                                Checkbox(checked = selected, onCheckedChange = null,
                                    colors = CheckboxDefaults.colors(checkedColor = colors.secondary,
                                        checkmarkColor = colors.onSecondary, uncheckedColor = colors.outline))
                            }
                            if (name != visible.last()) HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                                color = colors.outlineVariant, thickness = .5.dp)
                        }
                    }
                }
                Button(onClick = {
                    if (clear || draft.toSet() != initial.toSet()) {
                        Interests.applySources(ctx, initial, draft, clear)
                        onChange()
                    }
                    close()
                }, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp).heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.save_apply))
                }
            }
        }
    }
    if (confirm) AppAlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.reset_learning)) },
        text = { Text(stringResource(R.string.reset_learning_detail)) },
        confirmButton = { TextButton(onClick = {
            draft = arrayListOf()
            clear = true
            query = ""
            confirm = false
        }) { Text(stringResource(R.string.clear_preferences)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun FollowDialog(a: Article, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var word by rememberSaveable(a.link) { mutableStateOf("") }
    AppAlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.follow_story)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(a.title, style = MaterialTheme.typography.titleSmall)
                Hint(stringResource(R.string.follow_hint))
                OutlinedTextField(value = word, onValueChange = { word = it.take(64).replace('\n',' ') },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    singleLine = true, label = { Text(stringResource(R.string.follow_word)) })
            }
        }, confirmButton = {
            TextButton(enabled = word.trim().length >= 2, onClick = {
                scope.launch {
                    context.editApp { it.copy(alertWords = (it.alertWords + word.trim()).distinctBy(Breaking::norm)) }
                    android.widget.Toast.makeText(context, R.string.follow_done, android.widget.Toast.LENGTH_SHORT).show()
                    close()
                }
            }) { Text(stringResource(R.string.add)) }
        }, dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } })
}

/** A group row in the outlet lists: its name and a chevron, open or closed (davranis.md, 24). No counts. */
@Composable
internal fun OutletGroupRow(title: String, open: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(painterResource(R.drawable.ic_chevron_right), null,
            Modifier.size(18.dp).rotate(if (open) 270f else 90f), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


/** One outlet per line: its logo, its name and one switch that shows or hides it in the feed (davranis.md, 24). */
@Composable
internal fun OutletSwitch(s: AppSettings, p: Publisher, toggle: (String) -> Unit) {
    val on = p.name !in s.muted
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(on, role = Role.Switch) { toggle(p.name) },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutletMark(s, p)
        Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = on, onCheckedChange = null)
    }
}

@Composable
private fun OutletMark(s: AppSettings, p: Publisher) {
    val host = remember(p.url) { p.siteHost() }
    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
        if (host.isNotEmpty()) OutletLogo(Article("", "", p.name, 0, site = "https://$host"), s.showImages, size = 20.dp, gap = 0.dp)
    }
}

/** A sheet's list of outlets: select all or none, a search field when the list is long, one switch each. */
@Composable
internal fun OutletSwitchList(s: AppSettings, list: List<Publisher>, searchable: Boolean = true, toggle: (String) -> Unit) {
    val outlets = list.distinctBy { it.name }
    var query by rememberSaveable { mutableStateOf("") }
    if (searchable && outlets.size > 12) OutletSearch(query) { query = it }
    val shown = if (query.isBlank()) outlets else outletQuery(query).let { q -> outlets.filter { q in outletQuery(it.name) } }
    val allOn = outlets.none { it.name in s.muted }
    if (query.isBlank() && outlets.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = { outlets.map { it.name }.filter { (it in s.muted) != allOn }.forEach(toggle) }) {
            Text(stringResource(if (allOn) R.string.clear_all else R.string.select_all), color = MaterialTheme.colorScheme.secondary)
        }
    }
    shown.forEachIndexed { i, p -> if (i > 0) PreferenceDivider(); OutletSwitch(s, p, toggle) }
}

@Composable
internal fun OutletSearch(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(query, onChange, Modifier.fillMaxWidth().padding(bottom = 8.dp), singleLine = true,
        placeholder = { Text(stringResource(R.string.outlet_search)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp)) },
        shape = MaterialTheme.shapes.large)
}

/** Every outlet the sheets can show, so an outlet hidden from the feed and found in none still has a place. */
internal fun knownOutletNames(s: AppSettings): Set<String> =
    (Region.entries.flatMap { Feeds.outlets(it) } + TRADE_FEEDS.values.flatten() + ENGLISH_FEEDS.values.flatten() +
        Feeds.worldPublishers(true) + Feeds.worldPublishers(false) + s.customMap().values.flatten()).mapTo(HashSet()) { it.name }

/** Outlets hidden from the feed that no list holds (from an earlier news language): shown where they can come back. */
internal fun orphanOutlets(s: AppSettings): List<Publisher> {
    val known = knownOutletNames(s)
    return s.muted.filter { it !in known }.map { Publisher(it, "") }
}

/**
 * Kaynaklarım's sheet: Kaynak ekle on top, then one switch per added outlet; Düzenle turns the switches into
 * remove buttons (davranis.md, 24).
 */
@Composable
internal fun MyOutletsSheet(s: AppSettings, edit: ((AppSettings) -> AppSettings) -> Unit, add: @Composable () -> Unit) {
    val mine = s.customMap()
    var editing by rememberSaveable { mutableStateOf(false) }
    PreferenceGroup { add() }
    if (mine.values.all { it.isEmpty() }) {
        Text(stringResource(R.string.mine_empty), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = { editing = !editing }) {
            Text(stringResource(if (editing) R.string.ok else R.string.edit_list), color = MaterialTheme.colorScheme.secondary)
        }
    }
    var first = true
    mine.forEach { (r, list) ->
        list.forEach { p ->
            if (!first) PreferenceDivider(); first = false
            if (!editing) OutletSwitch(s, p) { name -> edit { it.toggleOutlet(name) } }
            else Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutletMark(s, p)
                Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                IconButton(onClick = { edit { it.copy(customOutlets = it.customOutlets - customLine(r, p), muted = it.muted - p.name) } }) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.remove_outlet, p.name), tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
