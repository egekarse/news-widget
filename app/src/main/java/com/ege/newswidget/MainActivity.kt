package com.ege.newswidget

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val flow = applicationContext.appStore.data.map { it.appSettings() }
        setContent {
            val settings by flow.collectAsState(initial = null)
            settings?.let { s ->
                AppTheme(s.theme) {
                    var showSettings by rememberSaveable { mutableStateOf(false) }
                    BackHandler(showSettings) { showSettings = false }
                    if (showSettings) AppSettingsScreen(s) { showSettings = false }
                    else NewsScreen(s) { showSettings = true }
                }
            }
        }
    }
}

private object NewsCache {
    val map = mutableMapOf<String, Pair<Long, List<Article>>>()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewsScreen(s: AppSettings, onSettings: () -> Unit) {
    val context = LocalContext.current
    val topics = s.topics.mapNotNull { topicOf(it) }
    var regionIdx by rememberSaveable { mutableIntStateOf(0) }
    var topicIdx by rememberSaveable { mutableIntStateOf(0) }
    val region = s.regions[regionIdx.coerceIn(0, s.regions.lastIndex)]
    val topic = topics[topicIdx.coerceIn(0, topics.lastIndex)]
    val key = "${region.name}|${topic.id}"

    var articles by remember(key) { mutableStateOf(NewsCache.map[key]?.second) }
    var loading by remember(key) { mutableStateOf(false) }
    var failed by remember(key) { mutableStateOf(false) }
    var force by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(key, reload) {
        val cached = NewsCache.map[key]
        if (!force && cached != null && System.currentTimeMillis() - cached.first < 10 * 60_000) {
            articles = cached.second
            return@LaunchedEffect
        }
        force = false
        loading = true; failed = false
        withContext(Dispatchers.IO) { runCatching { Feeds.fetchTopic(region, topic) } }
            .onSuccess { NewsCache.map[key] = System.currentTimeMillis() to it; articles = it }
            .onFailure { failed = true }
        loading = false
    }

    fun open(link: String) {
        val uri = Uri.parse(link)
        if (s.openInApp) CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri)
        else context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Headlines") },
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (s.regions.size > 1) {
                ScrollableTabRow(selectedTabIndex = regionIdx.coerceIn(0, s.regions.lastIndex), edgePadding = 8.dp) {
                    s.regions.forEachIndexed { i, r ->
                        Tab(
                            selected = r == region,
                            onClick = { regionIdx = i },
                            text = { Text("${r.flag} ${r.label}") },
                        )
                    }
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(topics) { i, t ->
                    FilterChip(selected = t == topic, onClick = { topicIdx = i }, label = { Text(t.label) })
                }
            }
            PullToRefreshBox(
                isRefreshing = loading && articles != null,
                onRefresh = { force = true; reload++ },
                modifier = Modifier.fillMaxSize(),
            ) {
                val list = articles
                when {
                    list.isNullOrEmpty() && !failed -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                        if (loading || list == null) CircularProgressIndicator() else Text("No news here right now.")
                    }
                    list.isNullOrEmpty() -> Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("Couldn't load the news. Check your connection.")
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { force = true; reload++ }) { Text("Try again") }
                    }
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        itemsIndexed(list) { i, a ->
                            ArticleRow(a, featured = i == 0) { open(a.link) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArticleRow(a: Article, featured: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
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
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppSettingsScreen(s: AppSettings, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun save(n: AppSettings) = scope.launch { context.saveAppSettings(n) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        ) {
            SectionTitle("Countries")
            Hint("These show as tabs on the news screen.")
            RegionPicker(s.regions) { save(s.copy(regions = it)) }

            SectionTitle("Topics")
            Hint("These show as chips above the news, in this order.")
            TopicPicker(s.topics) { save(s.copy(topics = it)) }

            SectionTitle("Theme")
            ChoiceChips(AppThemeMode.entries, s.theme, { it.label }, { save(s.copy(theme = it)) })

            SectionTitle("Reading")
            SwitchRow("Open articles inside the app", s.openInApp) { save(s.copy(openInApp = it)) }

            SectionTitle("Widget")
            Hint(
                "Long-press an empty spot on your home screen, open Widgets and add Headlines. " +
                    "Each widget has its own settings: countries, topics, layout, theme and more. " +
                    "Open them from the sliders icon on the widget."
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}
