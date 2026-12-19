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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

internal fun suggestedRegion(input: String): Region? {
    fun host(s: String) = s.trim().lowercase().substringAfter("://").substringBefore('/').substringBefore('?')
        .substringBefore(':').removePrefix("www.").trimEnd('.')
    val domain = host(input)
    if ('.' !in domain || '@' in domain) return null
    val matches = PUBLISHERS.filterValues { list -> list.any { host(it.url) == domain } }.keys
    if (matches.size == 1 && matches.first() != Region.WORLD) return matches.first()
    if (domain.endsWith(".ct.tr")) return Region.KKTC
    val suffix = domain.substringAfterLast('.')
    if (suffix == "uk") return Region.UK
    return Region.entries.firstOrNull { it != Region.WORLD && it.gl.lowercase() == suffix }
}

@Composable
internal fun ArticleOpeningPicker(s: AppSettings, edit: ((AppSettings) -> AppSettings) -> Unit) {
    SectionTitle(stringResource(R.string.open_with))
    ChoiceChips(OpenMode.entries, s.openMode, { stringResource(it.labelRes) }, { mode ->
        edit { it.copy(openMode = mode) }
    })
    if (s.openMode == OpenMode.READER) {
        SwitchRow(stringResource(R.string.reading_default), s.readingDefault) { value ->
            edit { it.copy(readingDefault = value) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppTextSizePicker(s: AppSettings, change: (TextSize) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.text_size)
    Row(Modifier.fillMaxWidth().clickable { open = true }.heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(s.appTextSize.labelRes), color = MaterialTheme.colorScheme.primary)
        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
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
                ChoiceChips(TextSize.entries, s.appTextSize, { stringResource(it.labelRes) }, change)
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
                        Text(r.flag)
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
            ChoiceChips(COUNTRIES, s.home, { "${it.flag} ${regionName(it)}" }, { r ->
                edit { it.copy(home = r, regions = it.tabs()) }
                choosingHome = false
            })
        } },
        confirmButton = { TextButton(onClick = { choosingHome = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun SectorMenu(s: AppSettings, selectedOnly: Boolean, toggle: (String) -> Unit) {
    val local = Region.TURKIYE in s.tabs()
    val ctx = LocalContext.current
    val topics = PRESET_TOPICS.filter { (local || it.id == WORLD_TOPIC) && it.id in TRADE_FEEDS && (!selectedOnly || it.id in s.topics) }
        .sortedByDescending { it.id in s.topics }
    if (topics.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf("") }
    fun outlets(id: String) = if (id == WORLD_TOPIC) Feeds.worldPublishers(s.international) else TRADE_FEEDS.getValue(id)
    val active = topics.filter { it.id in s.topics }.flatMap { outlets(it.id) }
        .map { it.name }.distinct().count { it !in s.muted }
    OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.specialists) + " · $active " + if (expanded) "▴" else "▾")
    }
    if (!expanded) {
        if (selectedOnly) Hint(topics.joinToString(" · ") { it.label(ctx) })
        return
    }
    Hint(stringResource(R.string.sector_hint))
    topics.forEach { topic ->
        val list = outlets(topic.id)
        TextButton(onClick = { open = if (open == topic.id) "" else topic.id }) {
            Text((if (topic.id in s.topics) "✓ " else "") + topic.label(ctx) + " · " +
                list.count { it.name !in s.muted } + "/" + list.size + if (open == topic.id) " ▴" else " ▾")
        }
        if (open == topic.id) OutletChoices(s, list, toggle)
    }
}

@Composable
internal fun PersonalisationSettings(s: AppSettings, onToggle: (Boolean) -> Unit, onSourcesChanged: () -> Unit) {
    val context = LocalContext.current
    val revision by Interests.version.collectAsState()
    val preferred by produceState(emptyList<String>(), revision) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            Interests.load(context)
            Interests.preferredSources()
        }
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.padding(vertical = 20.dp), shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            SwitchRow(stringResource(R.string.personalize_switch), s.personalize, onToggle)
            HorizontalDivider(Modifier.padding(top = 4.dp), thickness = .5.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.you_like), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { editing = true }) {
                    Text(stringResource(R.string.edit_sources), color = colors.secondary)
                }
            }
            if (preferred.isNotEmpty()) {
                Text(preferred.take(5).joinToString(" · "), Modifier.padding(bottom = 10.dp),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
    }
    if (editing) SourceEditor(s, preferred, onSourcesChanged) { editing = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceEditor(s: AppSettings, preferred: List<String>, onChange: () -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf(false) }
    // Keep the tapped row in place until the editor is closed.
    val initial = remember { preferred }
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
    AppSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.you_like), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = close) { Text(stringResource(R.string.ok)) }
            }
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, placeholder = { Text(stringResource(R.string.source_search)) })
            LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                if (visible.isEmpty()) item { Text(stringResource(R.string.source_empty), Modifier.padding(16.dp)) }
                items(visible, key = { it }) { name ->
                    val selected = name in preferred
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(selected, role = Role.Checkbox, onValueChange = {
                            Interests.setPreferred(ctx, name, it)
                            onChange()
                        }), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Checkbox(checked = selected, onCheckedChange = null)
                    }
                }
            }
            HorizontalDivider()
            TextButton(onClick = { confirm = true }) {
                Text(stringResource(R.string.reset_learning), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirm) AppAlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.reset_learning)) },
        text = { Text(stringResource(R.string.reset_learning_detail)) },
        confirmButton = { TextButton(onClick = {
            Interests.reset(ctx)
            onChange()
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
