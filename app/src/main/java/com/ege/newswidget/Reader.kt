package com.ege.newswidget

import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconToggleButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Surface
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.Locale

/** What the reader can show for an article. */
sealed interface Block {
    data class Para(val text: String) : Block
    data class Img(val url: String) : Block
}

sealed interface ReadResult {
    /** The article in order: paragraphs and pictures. Reading mode shows only the paragraphs. */
    data class Text(val blocks: List<Block>) : ReadResult {
        val paragraphs get() = blocks.filterIsInstance<Block.Para>().map { it.text }
        val length get() = paragraphs.sumOf { it.length }
    }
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
            // A Google News story is read from the outlet's own page, once its address is found.
            val direct = if (isGoogle(a)) GoogleLinks.decode(a.link)?.let { a.copy(link = it) } else a
            // A shared link has no trusted headline. Use the page we already fetched,
            // without searching for an alternative story or trusting sender-supplied text.
            if (a.title.isBlank()) {
                val page = direct ?: return@withContext a.copy(title = a.source) to ReadResult.Unavailable
                var headline = ""
                val result = loadOne(page) { headline = it }
                val source = if (page.link != a.link) page.outletHost().ifBlank { a.source } else a.source
                return@withContext page.copy(title = headline.ifBlank { source }, source = source,
                    summary = descriptions[page.link].orEmpty()) to result
            }
            val first = direct?.let { loadOne(it) }
            if (first is ReadResult.Text) return@withContext direct to first
            val others = alternatives.filter { !isGoogle(it) && it.link != a.link } +
                (if (first !is ReadResult.Paywalled || alternatives.isEmpty()) sameStory(a, home) else emptyList())
            for (o in others.distinctBy { it.link }.take(6)) {
                val r = loadOne(o)
                if (r is ReadResult.Text) return@withContext o to r
            }
            // Nothing readable: show at least the outlet's own description of the story.
            val shown = direct ?: a
            shown.copy(summary = shown.summary.ifBlank { descriptions[shown.link].orEmpty() }) to (first ?: ReadResult.Unavailable)
        }

    private val descriptions = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Many sites also put the article's text in their structured data. */
    private fun ldBody(doc: Document): String? {
        fun find(x: Any?): String? = when (x) {
            is org.json.JSONObject -> x.optString("articleBody").takeIf { it.length > 200 }
                ?: x.keys().asSequence().firstNotNullOfOrNull { find(x.opt(it)) }
            is org.json.JSONArray -> (0 until x.length()).firstNotNullOfOrNull { find(x.opt(it)) }
            else -> null
        }
        return doc.select("script[type=application/ld+json]").firstNotNullOfOrNull { s ->
            runCatching { find(org.json.JSONTokener(s.data().trim()).nextValue()) }.getOrNull()
        }
    }

    private fun paragraphsOf(text: String): List<Block> {
        val clean = org.jsoup.parser.Parser.unescapeEntities(Jsoup.parse(text).text(), false)
        val parts = clean.split(Regex("\\n+|\n+")).map { it.trim() }.filter { it.isNotBlank() }
        val src = if (parts.size > 1) parts else Regex("(?<=[.!?])\\s+").split(clean).chunked(3).map { it.joinToString(" ") }
        return src.filter { it.length >= 25 }.map { Block.Para(it) }
    }

    // Never use the alternate-source fallback when changing a publisher's displayed headline.
    internal fun original(a: Article): ReadResult.Text? = loadOne(a) as? ReadResult.Text

    private fun loadOne(a: Article, onHeadline: ((String) -> Unit)? = null): ReadResult {
        if (a.content.isNotBlank()) {
            val feed = Jsoup.parse(a.content)
            if (isPaywalled(feed)) return ReadResult.Paywalled
            val r = ReadResult.Text(withLead(blocks(feed), a.image))
            if (r.length > 300) return r
        }
        val doc = runCatching {
            Jsoup.connect(a.link).userAgent("Mozilla/5.0 (Linux; Android 14) Gozet").timeout(15_000).get()
        }.getOrNull() ?: return ReadResult.Unavailable
        onHeadline?.invoke(doc.selectFirst("meta[property=og:title]")?.attr("content").orEmpty()
            .ifBlank { doc.selectFirst("h1")?.text().orEmpty() }.ifBlank { doc.title() }.trim().take(350))
        if (isPaywalled(doc)) return ReadResult.Paywalled
        doc.selectFirst("meta[property=og:description], meta[name=description]")?.attr("content")?.trim()
            ?.takeIf { it.length > 40 }?.let { descriptions[a.link] = it }
        val lead = doc.selectFirst("meta[property=og:image]")?.absUrl("content").orEmpty().ifBlank { a.image }
        val body = ldBody(doc)
        var b = blocks(doc)
        // The site's own copy of the text tells which paragraphs belong to the story: keep only those.
        if (body != null) {
            val key = norm(body)
            val kept = b.filter { it !is Block.Para || key.contains(norm(it.text).take(60)) }
            if (kept.filterIsInstance<Block.Para>().sumOf { it.text.length } >= body.length / 2) b = kept
        }
        val r = ReadResult.Text(withLead(b, lead))
        if (r.length > 200 && (body == null || r.length >= body.length / 2)) return r
        // The page's layout hid the text from us; its structured data still has it.
        if (body != null) return ReadResult.Text(withLead(paragraphsOf(body), lead))
        return if (r.length > 200) r else ReadResult.Unavailable
    }

    /** Adds the article's main picture on top, unless the text already starts with one. */
    private fun withLead(blocks: List<Block>, lead: String): List<Block> =
        if (lead.startsWith("https://") && blocks.take(2).none { it is Block.Img } && blocks.none { it is Block.Img && it.url == lead }) {
            listOf(Block.Img(lead)) + blocks
        } else blocks

    /** The same story in the home country's outlets. */
    private suspend fun sameStory(a: Article, home: Region): List<Article> {
        val pool = runCatching { Feeds.fetchLatest(home) }.getOrDefault(emptyList())
        return Breaking.cluster(listOf(a) + pool).firstOrNull { it.first() === a }?.drop(1).orEmpty()
    }

    /** Respects the outlet's own subscriber marking, even when the text is in the page. */
    internal fun isPaywalled(doc: Document): Boolean {
        if (doc.select("script[type=application/ld+json]").any { PAYWALL.containsMatchIn(it.data()) }) return true
        if (doc.select("[itemprop=isAccessibleForFree]").any { it.attr("content").trim().equals("false", true) }) return true
        return doc.select("meta[property=article:content_tier], meta[name=article:content_tier]").any {
            it.attr("content").trim().lowercase() in setOf("locked", "metered", "paid", "premium", "subscriber")
        }
    }

    private fun imageUrl(e: org.jsoup.nodes.Element): String? {
        val url = listOf("src", "data-src", "data-lazy-src", "data-original")
            .map { e.absUrl(it).ifBlank { e.attr(it) } }
            .firstOrNull { it.startsWith("https://") } ?: return null
        if (url.contains(Regex("\\.(svg|gif|ico)(\\?|$)", RegexOption.IGNORE_CASE))) return null
        if (JUNK_IMG.containsMatchIn(url.substringAfter("://").substringAfter('/'))) return null
        // Logos, icons, author photos and share or follow buttons, by their own or their wrappers' names.
        var p: org.jsoup.nodes.Element? = e
        repeat(4) {
            val el = p ?: return@repeat
            if (JUNK_IMG.containsMatchIn(el.className() + " " + el.id() + " " + el.attr("alt") + " " + el.attr("title"))) return null
            if (el.tagName() == "a" && el.absUrl("href").let { h -> h.isNotBlank() && Regex("google\\.com|news\\.google|twitter|x\\.com|facebook|instagram|whatsapp|t\\.me|linkedin|/yazar|/author", RegexOption.IGNORE_CASE).containsMatchIn(h) }) return null
            p = el.parent()
        }
        val w = e.attr("width").toIntOrNull()
        val h = e.attr("height").toIntOrNull()
        if (w != null && w < 200) return null
        if (h != null && h < 150) return null
        if (w != null && h != null && w < 500 && kotlin.math.abs(w - h) < w / 8) return null
        return url
    }

    private fun norm(t: String) = t.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** Pictures that aren't part of the story. */
    private val JUNK_IMG = Regex(
        "logo|icon|ikon|avatar|author|yazar|profil|badge|rozet|sprite|emoji|button|btn|follow|takip|share|paylas|social|" +
            "google|gnews|placeholder|pixel|1x1|spacer|loading|banner|reklam|\\bads?\\b|app-?store|play-?store",
        RegexOption.IGNORE_CASE,
    )

    /** Lists of other stories, share bars, tags and the like, by their usual names (also Turkish ones). */
    private val JUNK = Regex(
        "related|recommend|most-?read|popular|trending|\\btags?\\b|share|social|newsletter|comment|breadcrumb|promo|" +
            "outbrain|taboola|sponsor|sidebar|more-news|read-?also|also-?read|ilgili|diger-?haber|cok-?okunan|okunan|etiket|" +
            "haber-?listesi|news-?list|son-?dakika-?list|gallery-?list|video-?list",
        RegexOption.IGNORE_CASE,
    )

    /** How much of an element's text is links: lists of headlines are mostly links. */
    private fun linkShare(e: org.jsoup.nodes.Element): Double {
        val all = e.text().length
        if (all == 0) return 0.0
        return e.select("a").sumOf { it.text().length }.toDouble() / all
    }

    /** Drops a run of headline-like lines at the end: no closing full stop, or cut off with "...". */
    private fun trimTail(out: List<Block>): List<Block> {
        var end = out.size
        while (end > 1) {
            val b = out[end - 1]
            if (b is Block.Img) { end--; continue }
            val t = (b as Block.Para).text.trim()
            val headline = t.length < 160 && (t.endsWith("...") || t.endsWith("…") || t.last() !in ".!?\"”’»)")
            if (!headline) break
            end--
        }
        return out.subList(0, end)
    }

    private fun blocks(doc: Document): List<Block> {
        doc.select("script, style, noscript, nav, header, footer, aside, figcaption, form, iframe, button").remove()
        doc.select("[class], [id]").filter { e ->
            // Only link-heavy ones, so a story wrapper that happens to have such a name stays.
            JUNK.containsMatchIn(e.className() + " " + e.id()) && e.tagName() != "body" && e.tagName() != "article" &&
                linkShare(e) >= 0.35
        }.forEach { runCatching { it.remove() } }
        val root = doc.selectFirst("article") ?: doc.selectFirst("[itemprop=articleBody]") ?: doc.body() ?: return emptyList()
        fun collect(r: org.jsoup.nodes.Element): List<Block> {
            val seen = HashSet<String>()
            var pictures = 0
            return r.select("p, h2, h3, li, img").mapNotNull { e ->
                if (e.tagName() == "img") {
                    imageUrl(e)?.takeIf { pictures < 8 && seen.add(it) }?.let { pictures++; Block.Img(it) }
                } else {
                    e.text().trim().takeIf { it.length >= 25 && linkShare(e) < 0.6 && seen.add(it) }?.let { Block.Para(it) }
                }
            }
        }
        val out = collect(root)
        return trimTail(
            if (out.filterIsInstance<Block.Para>().sumOf { it.text.length } < 400 && root !== doc.body()) {
                doc.body()?.let { collect(it) }.orEmpty()
            } else out,
        )
    }
}

/** PressReader has no public API, so this just opens its app, or its store page. */
private fun openPressReader(context: android.content.Context) {
    val pkg = "com.newspaperdirect.pressreader.android"
    val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        ?: android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$pkg"))
    runCatching { context.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Keep the byline, summary, buttons and Aa controls legible even when the app uses the opposite theme. */
@Composable
internal fun ReaderAppearance(theme: ReaderTheme, content: @Composable () -> Unit) {
    val app = MaterialTheme.colorScheme
    val scheme = remember(app, theme) {
        val bg = theme.bg
        val fg = theme.fg
        if (bg == null || fg == null) app else {
            val colors = kesitColors(dark = theme != ReaderTheme.PAPER, black = theme == ReaderTheme.BLACK)
            colors.copy(
                background = Color(bg), onBackground = Color(fg), surface = Color(bg), onSurface = Color(fg),
                primary = Color(fg), onPrimary = Color(bg),
                surfaceContainerLow = androidx.compose.ui.graphics.lerp(Color(bg), Color(fg), .07f),
            )
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    article: Article, alternatives: List<Article>, s: AppSettings, saved: Boolean,
    onBack: () -> Unit, onOpenSite: (Article) -> Unit, onShare: (Article) -> Unit, onSave: (Article) -> Unit,
    next: Article? = null, onNext: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shown by remember(article.link) { mutableStateOf(article) }
    var result by remember(article.link) { mutableStateOf<ReadResult?>(null) }
    val speaking by remember(article.link) {
        Briefing.state.map { it?.link == article.link && Briefing.kind == Briefing.Kind.ARTICLE }.distinctUntilChanged()
    }.collectAsState(initial = Briefing.isReading(article.link))
    var sheet by remember { mutableStateOf(false) }
    var readingMode by androidx.compose.runtime.saveable.rememberSaveable(article.link, s.readingDefault) { mutableStateOf(s.readingDefault) }
    LaunchedEffect(article.link) {
        // A deterministic slow page for the emulator's loading-state screenshot only.
        if (BuildConfig.DEBUG && article.link == "https://example.org/summary" && article.content.isNotEmpty()) delay(9_000)
        val cached = withContext(Dispatchers.IO) { TextCache.get(context, article) }
        if (cached != null) {
            shown = cached.first; result = cached.second
        } else {
            val (a, r) = ArticleText.loadBest(article, alternatives, s.home)
            shown = a; result = r
            if (r is ReadResult.Text) withContext(Dispatchers.IO) { TextCache.put(context, article, a, r) }
        }
    }

    val original = if (article.title.isEmpty()) article.copy(title = shown.title, source = shown.source) else article
    val latestArticle by rememberUpdatedState(original)
    DisposableEffect(article.link) {
        val opened = System.currentTimeMillis()
        onDispose {
            // Time spent tells what the user cares about: a long read counts, a quick return a little against.
            val secs = (System.currentTimeMillis() - opened) / 1000
            if (secs >= 40) Interests.record(context, latestArticle, Interests.Signal.READ)
            else if (secs < 5) Interests.record(context, latestArticle, Interests.Signal.BACK_OUT)
        }
    }
    /** Read aloud in the background: it goes on after leaving the article, with the player bar at the bottom. */
    fun speak(title: String, paras: List<String>) {
        if (speaking) { Briefing.command(context, BriefingService.STOP); return }
        Interests.record(context, original, Interests.Signal.LISTEN)
        Briefing.readArticle(context, shown.copy(title = title, link = article.link), paras)
    }

    // Foreign articles in Turkish (ML Kit, on the phone), with a switch back to the original.
    var lang by remember(article.link) { mutableStateOf<String?>(null) }
    var turkish by remember(article.link) { mutableStateOf(s.translate) }
    var tr by remember(article.link) { mutableStateOf<Pair<String, ReadResult.Text>?>(null) }
    var translating by remember(article.link) { mutableStateOf(false) }
    var translationError by remember(article.link) { mutableStateOf<Int?>(null) }
    var partial by remember(article.link) { mutableStateOf(false) }
    var retry by remember(article.link) { mutableStateOf(0) }
    LaunchedEffect(result) {
        val r = result as? ReadResult.Text ?: return@LaunchedEffect
        lang = Translate.language(r.paragraphs.take(3).joinToString(" ").take(600))
    }
    LaunchedEffect(result, turkish, lang, retry) {
        val r = result as? ReadResult.Text ?: return@LaunchedEffect
        val l = lang ?: return@LaunchedEffect
        if (!turkish || !Translate.supports(l) || tr != null) return@LaunchedEffect
        translationError = null
        translating = true
        try {
            if (!Translate.prepare(l, retry > 0)) {
                translationError = R.string.translation_pack
                return@LaunchedEffect
            }
            val blocks = r.blocks.map { b -> if (b is Block.Para) Block.Para(Translate.toTurkish(b.text, l)) else b }
            if (blocks == r.blocks) translationError = R.string.translation_failed
            else {
                val title = Translate.headline(shown, l)
                partial = (title == shown.title && title.length >= 35) || blocks.indices.any { i ->
                    val b = blocks[i]
                    b is Block.Para && b.text.length >= 60 && b == r.blocks[i]
                }
                tr = title to ReadResult.Text(blocks)
            }
        } finally {
            translating = false
        }
    }
    val foreign = lang?.let(Translate::supports) == true
    val showResult = if (foreign && turkish) tr?.second ?: result else result
    val showTitle = if (foreign && turkish) tr?.first ?: shown.title else shown.title

    // The article/reading toggle controls images only. Aa applies in both modes.
    val bg = MaterialTheme.colorScheme.background
    val fg = MaterialTheme.colorScheme.onBackground
    val family = if (s.readerFont == ReaderFont.SERIF) FontFamily.Serif else FontFamily.SansSerif
    val size = 18f * s.readerScale / 100f
    val spacing = s.readerSpacing.factor
    val body = TextStyle(fontSize = size.sp, lineHeight = (size * spacing).sp, fontFamily = family, color = fg)
    val openSite = if (shown.source.isBlank()) stringResource(R.string.reader_site)
        else stringResource(R.string.reader_open_site, shown.source)

    val displayedBlocks = remember(showResult, readingMode) {
        val blocks = (showResult as? ReadResult.Text)?.blocks.orEmpty()
        if (readingMode) blocks.filterIsInstance<Block.Para>() else blocks
    }
    val breaks = remember(displayedBlocks) { if (monetization == null) emptyList() else readerAdBreaks(displayedBlocks) }

    Scaffold(
        containerColor = bg,
        bottomBar = {
            Surface(color = bg, contentColor = fg) {
                Column(Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = fg.copy(alpha = .12f))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                        if (s.personalize && original.title.isNotBlank()) ReaderFeedback(original)
                        IconButton(enabled = original.title.isNotBlank(), onClick = { onSave(original) }) {
                            Icon(painterResource(if (saved) R.drawable.ic_saved else R.drawable.ic_save), stringResource(if (saved) R.string.unsave_article else R.string.save_article))
                        }
                        IconButton(onClick = { onShare(shown) }) { Icon(painterResource(R.drawable.ic_share), stringResource(R.string.share)) }
                    }
                }
            }
        },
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
                    val paras = (showResult as? ReadResult.Text)?.paragraphs ?: listOfNotNull(shown.summary.ifBlank { null })
                    val switchLabel = stringResource(if (readingMode) R.string.article_view else R.string.reading_mode)
                    if (LocalConfiguration.current.screenWidthDp < 320 || LocalDensity.current.fontScale > 1.3f) {
                        IconButton(onClick = { readingMode = !readingMode }) {
                            Icon(painterResource(R.drawable.ic_layout), switchLabel)
                        }
                    } else TextButton(onClick = { readingMode = !readingMode }) {
                        Text(switchLabel, color = fg, maxLines = 1)
                    }
                    IconButton(enabled = showResult != null || speaking, onClick = { speak(showTitle, paras) }) {
                        Icon(
                            painterResource(if (speaking) R.drawable.ic_stop else R.drawable.ic_listen),
                            stringResource(if (speaking) R.string.reader_stop else R.string.reader_listen),
                        )
                    }
                    IconButton(onClick = { sheet = true }) {
                        val label = stringResource(R.string.reader_settings)
                        Text("Aa", color = fg, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clearAndSetSemantics { contentDescription = label })
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize().background(bg),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (result is ReadResult.Text && shown.source != article.source && shown.source.isNotBlank()) {
                item {
                    Text(
                        stringResource(R.string.reader_free_version, shown.source),
                        style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.7f),
                    )
                }
            }
            item {
                val minutes = (result as? ReadResult.Text)?.let { r -> (r.length / 1100).coerceAtLeast(1) }
                val meta = listOfNotNull(
                    shown.source, timeAgo(shown.time), minutes?.let { stringResource(R.string.minutes_read, it) },
                ).filter { it.isNotBlank() }.joinToString(" · ")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(meta, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                        color = fg.copy(alpha = .78f))
                    val compact = LocalConfiguration.current.screenWidthDp < 355 || LocalDensity.current.fontScale > 1.2f
                    val linkColor = fg.copy(alpha = .85f)
                    Row(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                        .clickable(role = Role.Button) { onOpenSite(shown) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End)) {
                        if (!compact) Text(stringResource(R.string.reader_site_short),
                            modifier = Modifier.clearAndSetSemantics { },
                            style = MaterialTheme.typography.labelMedium, color = linkColor)
                        Icon(painterResource(R.drawable.ic_external), openSite, tint = linkColor)
                    }
                }
                Text(
                    showTitle,
                    style = TextStyle(fontSize = (size * 1.45f).sp, lineHeight = (size * (spacing + .30f)).sp, fontFamily = family, fontWeight = FontWeight.Bold, color = fg),
                )
            }
            if (foreign) item(key = "translate") {
                val error = translationError.takeIf { turkish }
                Row(Modifier.animateContentSize(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(when {
                        error != null -> error
                        turkish && partial -> R.string.translation_partial
                        turkish && tr != null -> R.string.translated
                        turkish && translating -> R.string.translating
                        else -> R.string.original_language
                    }), style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.78f),
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = { if (error != null) retry++ else turkish = !turkish }) {
                        Text(stringResource(when {
                            error != null -> R.string.try_again
                            turkish -> R.string.show_original
                            else -> R.string.translate_to_turkish
                        }), color = fg)
                    }
                }
            }
            if (s.aiSummary) (result as? ReadResult.Text)?.let { r ->
                item(key = "ai") {
                    // Collapsed at first; Gemini is only asked when the user opens it.
                    var draft by remember(article.link) { mutableStateOf<String?>(null) }
                    var summary by remember(article.link) { mutableStateOf<String?>(null) }
                    var open by remember(article.link) { mutableStateOf(false) }
                    var failed by remember(article.link) { mutableStateOf(false) }
                    var picking by remember(article.link) { mutableStateOf(false) }
                    var language by remember(article.link) { mutableStateOf(s.summaryLanguage) }
                    if (picking) FirstSummaryDialog({ picking = false }) { choice ->
                        language = choice
                        picking = false
                        open = true
                        scope.launch { context.editApp { it.copy(summaryLanguage = choice) } }
                    }
                    LaunchedEffect(article.link, r, open, language) {
                        if (open && summary == null) {
                            failed = false
                            draft = null
                            // Reuse the publisher URL across Google News redirects and browser opens.
                            val legacy = article.link.takeIf { it != shown.link && shown.source == article.source }
                            val got = AiSummary.article(shown.link, shown.title, r.paragraphs.joinToString("\n"), legacy, language) { draft = it }
                            draft = null
                            if (got == null) failed = true else summary = got
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                            if (summaryLanguage(language) == null)
                                picking = true
                            else open = !open
                        },
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                stringResource(R.string.ai_summary) + if (open) "  ▲" else "  ▼", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            val sum = summary ?: draft
                            if (open && sum == null && failed) Text(
                                stringResource(R.string.ai_unavailable), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 4.dp),
                            )
                            if (open && sum == null && !failed) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                            if (open && sum != null) StreamingSummary(sum, size = (size * .84f).coerceAtLeast(14f), family = family, spacing = spacing - .13f)
                        }
                    }
                }
            }
            when (val r = showResult) {
                null -> {
                    item(key = "reader-loading") { ArticleSkeleton(fg, size) }
                    return@LazyColumn
                }
                is ReadResult.Text -> itemsIndexed(displayedBlocks) { index, b ->
                    when (b) {
                        is Block.Para -> SelectionContainer { Text(b.text, style = body) }
                        is Block.Img -> {
                            // Small or square pictures are logos, icons or head shots, not the story's photos.
                            var keep by remember(b.url) { mutableStateOf(true) }
                            if (keep) AsyncImage(
                                model = b.url, contentDescription = null, contentScale = ContentScale.FillWidth,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)),
                                onSuccess = { st ->
                                    val w = st.result.drawable.intrinsicWidth
                                    val h = st.result.drawable.intrinsicHeight
                                    if (w in 1 until 300 || h in 1 until 150 || (w in 1 until 600 && kotlin.math.abs(w - h) < w / 8)) keep = false
                                },
                            )
                        }
                    }
                    if (index in breaks) monetization?.ReaderAd(article)
                }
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
            if (showResult !is ReadResult.Text) item {
                OutlinedButton(onClick = { openPressReader(context) }, modifier = Modifier.padding(bottom = 16.dp)) {
                    Text(stringResource(R.string.open_pressreader))
                }
            }
            if (next != null) item {
                Surface(
                    onClick = onNext, shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 32.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            stringResource(R.string.up_next) + " · " + next.source,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
                        )
                        Text(
                            next.title, style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 3, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }

    if (sheet) {
        AppSheet(onDismissRequest = { sheet = false },
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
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
                SectionTitle(stringResource(R.string.listen_speed))
                ChoiceChips(Voice.SPEEDS, s.speechRate, { speedLabel(it) }, { v ->
                    if (speaking) Briefing.command(context, BriefingService.SPEED, v)
                    else edit { it.copy(speechRate = v) }
                })
                SwitchRow(stringResource(R.string.reading_default), s.readingDefault) { v -> edit { it.copy(readingDefault = v) } }
                SectionTitle(stringResource(R.string.next_open_with))
                ChoiceChips(OpenMode.entries, s.openMode, { stringResource(it.labelRes) }, { v -> edit { it.copy(openMode = v) } })
            }
        }
    }
}

/** Static, theme-aware lines leave the title and navigation readable without an animation loop. */
@Composable
private fun ArticleSkeleton(ink: Color, size: Float) {
    val line = with(LocalDensity.current) { (size * .68f).sp.toDp() }
    val loading = stringResource(R.string.loading)
    Column(Modifier.fillMaxWidth().padding(top = 6.dp).clearAndSetSemantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(line * 1.2f)) {
        repeat(3) { paragraph ->
            Column(verticalArrangement = Arrangement.spacedBy(line)) {
                for (fraction in listOf(.97f, .90f, 1f, .95f, .59f + .08f * paragraph)) {
                    Spacer(Modifier.fillMaxWidth(fraction).height(line)
                        .background(ink.copy(alpha = .10f), RoundedCornerShape(6.dp)))
                }
            }
        }
    }
}

@Composable
private fun ReaderFeedback(article: Article) {
    val context = LocalContext.current
    val reduced by Interests.less.collectAsState()
    val selected = remember(article.link) { heartId(article.link) } in reduced
    ArticleHeart(article)
    IconToggleButton(checked = selected, onCheckedChange = {
        Interests.rate(context, article, if (it) Interests.Signal.DISLIKE else null)
    }) {
        Icon(
            painterResource(if (selected) R.drawable.ic_less_filled else R.drawable.ic_less),
            stringResource(if (selected) R.string.undo_less else R.string.less_like_this),
            tint = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
internal fun StreamingSummary(
    text: String, modifier: Modifier = Modifier, size: Float = 15f, family: FontFamily? = null, spacing: Float = 1.42f,
) {
    // Normalise only when a chunk arrives. A new bullet never shifts earlier lines to the right.
    val points = remember(text) { AiSummary.points(text).take(5) }
    val target = remember(points) { points.joinToString("\n") }
    var shown by remember { mutableStateOf("") }
    LaunchedEffect(target) {
        if (!target.startsWith(shown)) shown = shown.commonPrefixWith(target)
        var position = shown.length
        // Do not redraw the entire list faster than the display or lag behind on slow devices.
        val start = androidx.compose.runtime.withFrameNanos { it }
        val initial = position
        while (position < target.length) {
            val elapsed = androidx.compose.runtime.withFrameNanos { it } - start
            val until = minOf(target.length, initial + 1 + (elapsed / 14_000_000L).toInt())
            while (position < until) position = Character.offsetByCodePoints(target, position, 1)
            shown = target.take(position)
        }
    }
    val style = MaterialTheme.typography.bodyMedium.copy(
        fontSize = size.sp, lineHeight = (size * spacing).sp, fontFamily = family,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Column(modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        shown.split('\n').forEachIndexed { i, point ->
            if (point.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("•", Modifier.clearAndSetSemantics { }, style = style,
                    color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                Text(point, style = style, fontWeight = if (i == 0) FontWeight.Medium else FontWeight.Normal)
            }
        }
    }
}

@Composable
fun speedLabel(p: Int): String {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return remember(p, locale) { java.text.NumberFormat.getNumberInstance(locale).format(p / 100.0) + "×" }
}
