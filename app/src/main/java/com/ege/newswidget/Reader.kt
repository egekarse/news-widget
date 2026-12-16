package com.ege.newswidget

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.Locale

/** What the reader can show for an article. */
sealed interface ReadResult {
    data class Text(val paragraphs: List<String>) : ReadResult
    /** The outlet marks the article as for subscribers: only the feed summary is shown. */
    data object Paywalled : ReadResult
    data object Unavailable : ReadResult
}

object ArticleText {
    private val PAYWALL = Regex("\"isAccessibleForFree\"\\s*:\\s*\"?(false|False|FALSE)\"?")

    private fun isGoogle(a: Article) = a.link.contains("news.google.com")

    /**
     * The article's own text when the outlet gives it freely. If it's for subscribers or unavailable,
     * the same story from another outlet that's free to read.
     */
    suspend fun loadBest(a: Article, alternatives: List<Article>, home: Region): Pair<Article, ReadResult> =
        withContext(Dispatchers.IO) {
            val first = if (isGoogle(a)) null else loadOne(a)
            if (first is ReadResult.Text) return@withContext a to first
            val others = alternatives.filter { !isGoogle(it) && it.link != a.link } +
                (if (isGoogle(a) || alternatives.isEmpty()) sameStory(a, home) else emptyList())
            for (o in others.distinctBy { it.link }.take(6)) {
                val r = loadOne(o)
                if (r is ReadResult.Text) return@withContext o to r
            }
            a to (first ?: ReadResult.Unavailable)
        }

    private fun loadOne(a: Article): ReadResult {
        if (a.content.isNotBlank()) {
            val paras = paragraphs(Jsoup.parse(a.content))
            if (paras.joinToString("").length > 300) return ReadResult.Text(paras)
        }
        val doc = runCatching {
            Jsoup.connect(a.link).userAgent("Mozilla/5.0 (Linux; Android 14) Headlines").timeout(15_000).get()
        }.getOrNull() ?: return ReadResult.Unavailable
        if (isPaywalled(doc)) return ReadResult.Paywalled
        val paras = paragraphs(doc)
        return if (paras.joinToString("").length > 400) ReadResult.Text(paras) else ReadResult.Unavailable
    }

    /** The same story in the home country's outlets. */
    private suspend fun sameStory(a: Article, home: Region): List<Article> {
        val pool = runCatching { Feeds.fetchLatest(home) }.getOrDefault(emptyList())
        return Breaking.cluster(listOf(a) + pool).firstOrNull { it.first() === a }?.drop(1).orEmpty()
    }

    /** Respects the outlet's own subscriber marking, even when the text is in the page. */
    private fun isPaywalled(doc: Document): Boolean {
        if (doc.select("script[type=application/ld+json]").any { PAYWALL.containsMatchIn(it.data()) }) return true
        val tier = doc.selectFirst("meta[property=article:content_tier], meta[name=article:content_tier]")?.attr("content")
        return tier.equals("locked", ignoreCase = true)
    }

    private fun paragraphs(doc: Document): List<String> {
        doc.select("script, style, noscript, nav, header, footer, aside, figure, figcaption, form, iframe, button").remove()
        val root = doc.selectFirst("article") ?: doc.selectFirst("[itemprop=articleBody]") ?: doc.body() ?: return emptyList()
        val out = root.select("p, h2, h3, li").map { it.text().trim() }
            .filter { it.length >= 40 || (it.length in 3..120 && it.split(' ').size <= 14 && !it.endsWith(":")) }
            .filter { it.length >= 25 }
            .distinct()
        return if (out.joinToString("").length < 400 && root !== doc.body()) {
            doc.body()?.select("p")?.map { it.text().trim() }?.filter { it.length >= 40 }?.distinct().orEmpty()
        } else out
    }
}

/** PressReader has no public API, so this just opens its app, or its store page. */
private fun openPressReader(context: android.content.Context) {
    val pkg = "com.newspaperdirect.pressreader.android"
    val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        ?: android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$pkg"))
    runCatching { context.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    article: Article, alternatives: List<Article>, s: AppSettings, saved: Boolean,
    onBack: () -> Unit, onOpenSite: (Article) -> Unit, onShare: (Article) -> Unit, onSave: (Article) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shown by remember(article.link) { mutableStateOf(article) }
    var result by remember(article.link) { mutableStateOf<ReadResult?>(null) }
    var speaking by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    LaunchedEffect(article.link) {
        val (a, r) = ArticleText.loadBest(article, alternatives, s.home)
        shown = a; result = r
    }

    val tts = remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        onDispose { tts.value?.stop(); tts.value?.shutdown() }
    }
    fun speak(paras: List<String>) {
        if (speaking) { tts.value?.stop(); speaking = false; return }
        val text = listOf(shown.title) + paras
        val start = { engine: TextToSpeech ->
            val turkish = text.joinToString(" ").any { it in "ğışĞİŞ" }
            engine.language = if (turkish) Locale.forLanguageTag("tr") else Locale.getDefault()
            text.forEachIndexed { i, t -> engine.speak(t, TextToSpeech.QUEUE_ADD, null, "p$i") }
            speaking = true
        }
        tts.value?.let { start(it) } ?: run {
            var engine: TextToSpeech? = null
            engine = TextToSpeech(context) { status -> if (status == TextToSpeech.SUCCESS) engine?.let(start) }
            tts.value = engine
        }
    }

    val bg = s.readerTheme.bg?.let { Color(it) } ?: MaterialTheme.colorScheme.background
    val fg = s.readerTheme.fg?.let { Color(it) } ?: MaterialTheme.colorScheme.onBackground
    val family = if (s.readerFont == ReaderFont.SERIF) FontFamily.Serif else FontFamily.SansSerif
    val size = 17f * s.readerScale / 100f
    val body = TextStyle(fontSize = size.sp, lineHeight = (size * s.readerSpacing.factor).sp, fontFamily = family, color = fg)
    val siteName = shown.source.ifBlank { stringResource(R.string.reader_site) }

    Scaffold(
        containerColor = bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = bg, navigationIconContentColor = fg, actionIconContentColor = fg, titleContentColor = fg,
                ),
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
                },
                actions = {
                    val paras = (result as? ReadResult.Text)?.paragraphs ?: listOfNotNull(shown.summary.ifBlank { null })
                    TextButton(onClick = { speak(paras) }) {
                        Text(stringResource(if (speaking) R.string.reader_stop else R.string.reader_listen), color = fg)
                    }
                    IconButton(onClick = { onSave(shown) }) {
                        Icon(painterResource(if (saved) R.drawable.ic_saved else R.drawable.ic_save), stringResource(R.string.save_article))
                    }
                    IconButton(onClick = { onShare(shown) }) { Icon(painterResource(R.drawable.ic_share), stringResource(R.string.share)) }
                    IconButton(onClick = { sheet = true }) { Text("Aa", color = fg, fontWeight = FontWeight.Bold) }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize().background(bg),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (result is ReadResult.Text && shown.link != article.link) {
                item {
                    Text(
                        stringResource(R.string.reader_free_version, shown.source),
                        style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.7f),
                    )
                }
            }
            item {
                val meta = listOf(shown.source, timeAgo(shown.time)).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                Text(
                    shown.title,
                    style = TextStyle(fontSize = (size * 1.45f).sp, lineHeight = (size * 1.85f).sp, fontFamily = family, fontWeight = FontWeight.Bold, color = fg),
                )
            }
            when (val r = result) {
                null -> item { Box(Modifier.fillMaxSize().padding(48.dp), Alignment.Center) { CircularProgressIndicator() } }
                is ReadResult.Text -> items(r.paragraphs) { Text(it, style = body) }
                else -> {
                    if (shown.summary.isNotBlank()) item { Text(shown.summary, style = body) }
                    item {
                        Text(
                            stringResource(if (r is ReadResult.Paywalled) R.string.reader_paywall else R.string.reader_unavailable),
                            style = MaterialTheme.typography.bodyMedium, color = fg.copy(alpha = 0.7f),
                        )
                    }
                }
            }
            item {
                OutlinedButton(onClick = { onOpenSite(shown) }, modifier = Modifier.padding(top = 16.dp)) {
                    Text(stringResource(R.string.reader_open_site, siteName))
                }
                if (result != null && result !is ReadResult.Text) {
                    OutlinedButton(onClick = { openPressReader(context) }, modifier = Modifier.padding(bottom = 16.dp)) {
                        Text(stringResource(R.string.open_pressreader))
                    }
                }
            }
        }
    }

    if (sheet) {
        ModalBottomSheet(onDismissRequest = { sheet = false }) {
            fun edit(change: (AppSettings) -> AppSettings) = scope.launch { context.editApp(change) }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
                Text(stringResource(R.string.reader_settings), style = MaterialTheme.typography.titleMedium)
                SectionTitle(stringResource(R.string.text_size) + "  ${s.readerScale}%")
                Slider(
                    value = s.readerScale.toFloat(),
                    onValueChange = { v -> edit { it.copy(readerScale = (v / 5).toInt() * 5) } },
                    valueRange = 70f..180f,
                )
                SectionTitle(stringResource(R.string.font))
                ChoiceChips(ReaderFont.entries, s.readerFont, { stringResource(it.labelRes) }, { v -> edit { it.copy(readerFont = v) } })
                SectionTitle(stringResource(R.string.line_spacing))
                ChoiceChips(ReaderSpacing.entries, s.readerSpacing, { stringResource(it.labelRes) }, { v -> edit { it.copy(readerSpacing = v) } })
                SectionTitle(stringResource(R.string.reader_theme))
                ChoiceChips(
                    ReaderTheme.entries, s.readerTheme, { stringResource(it.labelRes) }, { v -> edit { it.copy(readerTheme = v) } },
                    swatch = { t -> t.bg?.let { Color(it) } },
                )
                SectionTitle(stringResource(R.string.open_with))
                ChoiceChips(OpenMode.entries, s.openMode, { stringResource(it.labelRes) }, { v -> edit { it.copy(openMode = v) } })
            }
        }
    }
}
