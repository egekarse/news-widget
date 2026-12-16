package com.ege.newswidget

import android.Manifest
import android.app.LocaleManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val flow = applicationContext.appStore.data.map { it.appSettings() }
        setContent {
            val settings by flow.collectAsState(initial = null)
            settings?.let { s ->
                AppTheme(s.theme) {
                    Background(s)
                    App(s)
                }
            }
        }
    }
}

private enum class Screen { NEWS, SEARCH, SAVED, SETTINGS }

/** Keeps the alert and digest schedules in step with the settings, and asks once for notifications. */
@Composable
private fun Background(s: AppSettings) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(s.breaking) { if (s.breaking) Breaking.schedule(context) else Breaking.cancel(context) }
    LaunchedEffect(s.digest, s.digestTimes) { Digest.schedule(context, s) }
    LaunchedEffect(Unit) {
        if (!s.askedNotif && (s.breaking || s.digest)) {
            context.editApp { it.copy(askedNotif = true) }
            if (Build.VERSION.SDK_INT >= 33 && !Breaking.canNotify(context)) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** What a tap on a story, or its ⋮ menu, does. */
private class ArticleActions(val context: Context, val scope: CoroutineScope, val openInApp: Boolean) {
    fun open(a: Article) {
        scope.launch { context.editApp { it.copy(read = it.read - a.link + a.link) } }
        val uri = Uri.parse(a.link)
        runCatching {
            if (openInApp) CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri)
            else context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        }
    }

    fun share(a: Article) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${a.title}\n${a.link}")
        context.startActivity(Intent.createChooser(send, null))
    }

    fun toggleSave(a: Article) = scope.launch {
        context.editApp { s ->
            if (s.saved.any { it.link == a.link }) s.copy(saved = s.saved.filter { it.link != a.link })
            else s.copy(saved = listOf(a) + s.saved)
        }
    }

    fun mute(source: String) = scope.launch { context.editApp { it.copy(muted = (it.muted - source) + source) } }
}

@Composable
private fun App(s: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var screen by rememberSaveable { mutableStateOf(Screen.NEWS) }
    var topicId by rememberSaveable { mutableStateOf(s.topics.first()) }
    val topics = s.topics.mapNotNull { topicOf(it) }
    val topic = topics.find { it.id == topicId } ?: topics.first()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val actions = remember(s.openInApp) { ArticleActions(context, scope, s.openInApp) }

    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(screen != Screen.NEWS && !drawer.isOpen) { screen = Screen.NEWS }

    fun go(to: Screen) { screen = to; scope.launch { drawer.close() } }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    Text(
                        stringResource(R.string.topics),
                        modifier = Modifier.padding(start = 28.dp, top = 12.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    topics.forEach { t ->
                        NavigationDrawerItem(
                            label = { Text(topicName(t)) },
                            selected = screen == Screen.NEWS && t.id == topic.id,
                            onClick = { topicId = t.id; go(Screen.NEWS) },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
                    NavigationDrawerItem(
                        label = { Text(stringResource(R.string.search)) },
                        icon = { Icon(painterResource(R.drawable.ic_search), null) },
                        selected = screen == Screen.SEARCH,
                        onClick = { go(Screen.SEARCH) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    NavigationDrawerItem(
                        label = { Text(stringResource(R.string.saved) + if (s.saved.isNotEmpty()) "  ${s.saved.size}" else "") },
                        icon = { Icon(painterResource(R.drawable.ic_notification), null) },
                        selected = screen == Screen.SAVED,
                        onClick = { go(Screen.SAVED) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    NavigationDrawerItem(
                        label = { Text(stringResource(R.string.settings)) },
                        icon = { Icon(painterResource(R.drawable.ic_settings), null) },
                        selected = screen == Screen.SETTINGS,
                        onClick = { go(Screen.SETTINGS) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        },
    ) {
        val openMenu = { scope.launch { drawer.open() }; Unit }
        when (screen) {
            Screen.NEWS -> NewsScreen(s, topic, actions, openMenu) { screen = Screen.SEARCH }
            Screen.SEARCH -> SearchScreen(s, actions) { screen = Screen.NEWS }
            Screen.SAVED -> SavedScreen(s, actions) { screen = Screen.NEWS }
            Screen.SETTINGS -> AppSettingsScreen(s) { screen = Screen.NEWS }
        }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewsScreen(s: AppSettings, topic: Topic, actions: ArticleActions, onMenu: () -> Unit, onSearch: () -> Unit) {
    val tabs = s.tabs()
    val pager = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(topicName(topic), Modifier.clickable(onClick = onMenu)) },
                navigationIcon = {
                    IconButton(onClick = onMenu) { Icon(painterResource(R.drawable.ic_menu), stringResource(R.string.menu)) }
                },
                actions = {
                    IconButton(onClick = onSearch) { Icon(painterResource(R.drawable.ic_search), stringResource(R.string.search)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (tabs.size > 1) {
                val current = pager.currentPage.coerceIn(0, tabs.lastIndex)
                ScrollableTabRow(selectedTabIndex = current, edgePadding = 8.dp) {
                    tabs.forEachIndexed { i, r ->
                        Tab(
                            selected = i == current,
                            onClick = { scope.launch { pager.animateScrollToPage(i) } },
                            text = { Text("${r.flag} ${regionName(r)}") },
                        )
                    }
                }
            }
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
                val r = tabs[page.coerceIn(0, tabs.lastIndex)]
                FeedView("${r.name}|${topic.id}", s, actions) { Feeds.fetchTopic(r, topic) }
            }
        }
    }
}

private object NewsCache {
    val map = mutableMapOf<String, Pair<Long, List<Article>>>()
}

/** Loads a list once, keeps it for 10 minutes, and refreshes on pull. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedView(key: String, s: AppSettings, actions: ArticleActions, fetch: suspend () -> List<Article>) {
    var articles by remember(key) { mutableStateOf(NewsCache.map[key]?.second) }
    var loading by remember(key) { mutableStateOf(false) }
    var failed by remember(key) { mutableStateOf(false) }
    var force by remember(key) { mutableStateOf(false) }
    var reload by remember(key) { mutableIntStateOf(0) }

    LaunchedEffect(key, reload) {
        val cached = NewsCache.map[key]
        if (!force && cached != null && System.currentTimeMillis() - cached.first < 10 * 60_000) {
            articles = cached.second
            return@LaunchedEffect
        }
        force = false
        loading = true; failed = false
        runCatching { fetch() }
            .onSuccess { NewsCache.map[key] = System.currentTimeMillis() to it; articles = it }
            .onFailure { failed = true }
        loading = false
    }

    PullToRefreshBox(
        isRefreshing = loading && articles != null,
        onRefresh = { force = true; reload++ },
        modifier = Modifier.fillMaxSize(),
    ) {
        val list = articles?.filter { it.source !in s.muted }
        when {
            list.isNullOrEmpty() && !failed -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                if (loading || list == null) CircularProgressIndicator() else Text(stringResource(R.string.no_news))
            }
            list.isNullOrEmpty() -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(stringResource(R.string.load_failed))
                Spacer(Modifier.height(12.dp))
                Button(onClick = { force = true; reload++ }) { Text(stringResource(R.string.try_again)) }
            }
            else -> ArticleList(list, s, actions)
        }
    }
}

@Composable
private fun ArticleList(list: List<Article>, s: AppSettings, actions: ArticleActions, featureFirst: Boolean = true) {
    val read = remember(s.read) { s.read.toHashSet() }
    val saved = remember(s.saved) { s.saved.map { it.link }.toHashSet() }
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(list) { i, a ->
            ArticleRow(a, featureFirst && i == 0, a.link in read, a.link in saved, actions)
        }
    }
}

@Composable
private fun ArticleRow(a: Article, featured: Boolean, read: Boolean, saved: Boolean, actions: ArticleActions) {
    Row(
        Modifier.fillMaxWidth().clickable { actions.open(a) }.padding(start = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f).alpha(if (read) 0.55f else 1f)) {
            val meta = listOf(a.source, timeAgo(a.time)).filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                a.title,
                style = if (featured) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Box {
            var menu by remember { mutableStateOf(false) }
            IconButton(onClick = { menu = true }) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(if (saved) R.string.unsave_article else R.string.save_article)) },
                    onClick = { menu = false; actions.toggleSave(a) },
                )
                DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, onClick = { menu = false; actions.share(a) })
                if (a.source.isNotBlank()) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.hide_source, a.source)) },
                        onClick = { menu = false; actions.mute(a.source) },
                    )
                }
            }
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchScreen(s: AppSettings, actions: ArticleActions, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var region by rememberSaveable { mutableStateOf(s.home) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                title = {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.search_news)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitted = query.trim() }),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(s.tabs()) { r ->
                    FilterChip(selected = r == region, onClick = { region = r }, label = { Text("${r.flag} ${regionName(r)}") })
                }
            }
            if (submitted.isBlank()) {
                Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) { Hint(stringResource(R.string.search_prompt)) }
            } else {
                val q = submitted
                val r = region
                FeedView("search|${r.name}|$q", s, actions) { Feeds.search(r, q) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedScreen(s: AppSettings, actions: ArticleActions, onBack: () -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.saved)) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (s.saved.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) { Hint(stringResource(R.string.saved_empty)) }
            } else {
                ArticleList(s.saved, s, actions, featureFirst = false)
            }
        }
    }
}

private fun appLanguage(context: Context): String =
    if (Build.VERSION.SDK_INT >= 33) context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags() else ""

private fun setAppLanguage(context: Context, tag: String) {
    if (Build.VERSION.SDK_INT >= 33) {
        context.getSystemService(LocaleManager::class.java).applicationLocales =
            if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
    }
}

private fun timeLabel(min: Int) = "%02d:%02d".format(min / 60, min % 60)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AppSettingsScreen(s: AppSettings, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun edit(change: (AppSettings) -> AppSettings) = scope.launch { context.editApp(change) }
    var canNotify by remember { mutableStateOf(Breaking.canNotify(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.settings)) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        ) {
            if (Build.VERSION.SDK_INT >= 33) {
                SectionTitle(stringResource(R.string.language))
                var lang by remember { mutableStateOf(appLanguage(context).take(2)) }
                ChoiceChips(
                    listOf("", "en", "tr"), lang,
                    { if (it.isEmpty()) stringResource(R.string.lang_phone) else if (it == "en") "English" else "Türkçe" },
                    { lang = it; setAppLanguage(context, it) },
                )
            }

            SectionTitle(stringResource(R.string.home_country))
            Hint(stringResource(R.string.home_country_hint))
            ChoiceChips(Region.entries, s.home, { "${it.flag} ${regionName(it)}" }, { r -> edit { it.copy(home = r) } })

            SectionTitle(stringResource(R.string.countries))
            Hint(stringResource(R.string.app_countries_hint))
            RegionPicker(s.regions) { l -> edit { it.copy(regions = l) } }

            SectionTitle(stringResource(R.string.topics))
            Hint(stringResource(R.string.app_topics_hint))
            TopicPicker(s.topics) { l -> edit { it.copy(topics = l) } }

            SectionTitle(stringResource(R.string.sources))
            Hint(stringResource(R.string.sources_hint))
            s.tabs().forEach { r ->
                val outlets = PUBLISHERS[r].orEmpty()
                if (outlets.isNotEmpty()) {
                    Text(
                        "${r.flag} ${regionName(r)}",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        outlets.forEach { p ->
                            val on = p.name !in s.muted
                            FilterChip(
                                selected = on,
                                onClick = { edit { if (on) it.copy(muted = it.muted + p.name) else it.copy(muted = it.muted - p.name) } },
                                label = { Text(p.name) },
                            )
                        }
                    }
                }
            }
            val outletNames = remember { PUBLISHERS.values.flatten().map { it.name }.toSet() }
            val hidden = s.muted.filter { it !in outletNames }
            if (hidden.isNotEmpty()) {
                SectionTitle(stringResource(R.string.hidden_sources))
                Hint(stringResource(R.string.hidden_sources_hint))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    hidden.forEach { name ->
                        FilterChip(selected = false, onClick = { edit { it.copy(muted = it.muted - name) } }, label = { Text(name) })
                    }
                }
            }

            if ((s.breaking || s.digest) && !canNotify) {
                Spacer(Modifier.height(16.dp))
                Hint(stringResource(R.string.notifications_off))
                if (Build.VERSION.SDK_INT >= 33) {
                    OutlinedButton(onClick = { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                        Text(stringResource(R.string.allow_notifications))
                    }
                }
            }

            SectionTitle(stringResource(R.string.breaking_news))
            SwitchRow(stringResource(R.string.breaking_alerts), s.breaking) { v -> edit { it.copy(breaking = v) } }
            Hint(stringResource(R.string.breaking_hint))
            if (s.breaking) {
                Text(stringResource(R.string.breaking_countries), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                RegionPicker(s.breakingRegions) { l -> edit { it.copy(breakingRegions = l) } }
                Text(stringResource(R.string.alert_sensitivity), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
                ChoiceChips(Sensitivity.entries, s.sensitivity, { stringResource(it.labelRes) }, { v -> edit { it.copy(sensitivity = v) } })
                Text(stringResource(R.string.alert_words), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                Hint(stringResource(R.string.alert_words_hint))
                WordEditor(
                    s.alertWords,
                    onRemove = { w -> edit { it.copy(alertWords = it.alertWords - w) } },
                    onAdd = { w -> edit { if (w in it.alertWords) it else it.copy(alertWords = it.alertWords + w) } },
                )
            }

            SectionTitle(stringResource(R.string.digest))
            SwitchRow(stringResource(R.string.digest_switch), s.digest) { v -> edit { it.copy(digest = v) } }
            Hint(stringResource(R.string.digest_hint))
            if (s.digest) {
                Text(stringResource(R.string.digest_country), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
                ChoiceChips(
                    listOf<Region?>(null) + Region.entries, s.digestRegion,
                    { if (it == null) "📍 " + stringResource(R.string.where_i_am) else "${it.flag} ${regionName(it)}" },
                    { r -> edit { it.copy(digestRegion = r) } },
                )
                Text(stringResource(R.string.digest_times), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.digestTimes.forEach { t ->
                        FilterChip(
                            selected = true,
                            onClick = { edit { it.copy(digestTimes = it.digestTimes - t) } },
                            label = { Text(timeLabel(t) + "  ✕") },
                        )
                    }
                    OutlinedButton(onClick = {
                        TimePickerDialog(context, { _, h, m ->
                            val v = h * 60 + m
                            edit { if (v in it.digestTimes) it else it.copy(digestTimes = (it.digestTimes + v).sorted()) }
                        }, 9, 0, true).show()
                    }) { Text(stringResource(R.string.add_time)) }
                }
            }

            SectionTitle(stringResource(R.string.theme))
            ChoiceChips(AppThemeMode.entries, s.theme, { stringResource(it.labelRes) }, { v -> edit { it.copy(theme = v) } })

            SectionTitle(stringResource(R.string.reading))
            SwitchRow(stringResource(R.string.open_in_app), s.openInApp) { v -> edit { it.copy(openInApp = v) } }

            SectionTitle(stringResource(R.string.widget))
            Hint(stringResource(R.string.widget_hint))
            Spacer(Modifier.height(32.dp))
        }
    }
}
