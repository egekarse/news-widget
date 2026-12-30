package com.ege.newswidget

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.ui.semantics.semantics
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
/**
 * The story's picture leads: one among the first two blocks moves to the top, so the order is always picture,
 * summary, text, never paragraph, picture, summary (Ege, Dec 27).
 */
internal fun leadPicture(blocks: List<Block>): List<Block> {
    val i = blocks.indexOfFirst { it is Block.Img }.takeIf { it in 1..1 } ?: return blocks
    return listOf(blocks[i]) + blocks.filterIndexed { j, _ -> j != i }
}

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
            Demo.content?.text(a.link)?.let { return@withContext a to it }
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
            for (candidate in others.distinctBy { it.link }.take(6)) {
                // Google News links from the same-story search are read from the outlet's page, never Google's own.
                val o = if (isGoogle(candidate)) GoogleLinks.decode(candidate.link)?.let { candidate.copy(link = it) } ?: continue
                    else candidate
                val r = loadOne(o)
                if (r is ReadResult.Text) return@withContext o to r
            }
            // Nothing readable: show at least the outlet's own description of the story.
            val shown = direct ?: a
            shown.copy(summary = shown.summary.ifBlank { descriptions[shown.link].orEmpty() }) to (first ?: ReadResult.Unavailable)
        }

    private val descriptions = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Many sites also put the article's text in their structured data. */
    /**
     * Some outlets build the story page in the browser from their own public article address, so the page
     * itself holds no text. The reader asks that same address the outlet's page uses.
     */
    internal fun siteApi(link: String): String? {
        val m = Regex("""^https://(?:www\.)?merlininkazani\.com/[^?#]*-(\d+)/?(?:[?#].*)?$""").find(link) ?: return null
        return "https://www.merlininkazani.com/api/article/${m.groupValues[1]}?includeBody=true"
    }

    private fun apiBody(json: String): String? {
        val o = org.json.JSONObject(json)
        if (!o.optBoolean("bodyAvailable", false)) return null
        val body = o.optJSONArray("body") ?: return null
        return (0 until body.length()).joinToString("") { body.optString(it) }.takeIf { it.isNotBlank() }
    }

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

    /** A news.google.com page is a redirect, never the story; its text and description must not be shown. */
    internal fun isStoryPage(link: String) = !GoogleLinks.isGoogle(link)

    private fun loadOne(a: Article, onHeadline: ((String) -> Unit)? = null): ReadResult {
        if (!isStoryPage(a.link)) return ReadResult.Unavailable
        if (a.content.isNotBlank()) {
            val feed = Jsoup.parse(a.content)
            if (isPaywalled(feed)) return ReadResult.Paywalled
            val r = ReadResult.Text(withLead(blocks(feed), a.image))
            if (r.length > 300) return r
        }
        siteApi(a.link)?.let { api ->
            val html = runCatching {
                apiBody(Jsoup.connect(api).ignoreContentType(true).userAgent("Mozilla/5.0 (Linux; Android 14) Gozet")
                    .timeout(15_000).execute().body())
            }.getOrNull()
            if (html != null) {
                val r = ReadResult.Text(withLead(blocks(Jsoup.parse(html)), a.image))
                if (r.length > 200) return r
            }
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
    internal fun withLead(blocks: List<Block>, lead: String): List<Block> {
        // A page often carries one picture in several sizes; keep the first of each.
        val seen = HashSet<String>()
        val unique = blocks.filter { it !is Block.Img || seen.add(imageKey(it.url)) }
        return if (lead.startsWith("https://") && unique.take(2).none { it is Block.Img } && imageKey(lead) !in seen) {
            listOf(Block.Img(lead)) + unique
        } else unique
    }

    /** The same picture in another size or crop maps to the same key. */
    internal fun imageKey(url: String): String {
        val path = url.substringBefore('#').substringBefore('?').substringAfter("://").lowercase()
        val host = path.substringBefore('/').removePrefix("www.")
        val size = Regex("""(\d{2,4}x\d{2,4}|[wh]_?\d{2,4}|\d{2,4}[wh]|c_\w+|crop|resize[d]?|thumbs?|small|medium|large|original)""")
        val dirs = path.substringAfter('/', "").substringBeforeLast('/', "").split('/')
            .filter { it.isNotEmpty() && !it.split(',').all { part -> size.matches(part) } }
        val file = path.substringAfterLast('/')
            .replace(Regex("""[-_@](\d{2,4}x\d{2,4}|\d{2,4}w|w\d{2,4}|\d(\.\d)?x|scaled|thumb|small|medium|large)(?=[-_.]|$)"""), "")
            .substringBeforeLast('.')
        return (listOf(host) + dirs + file).joinToString("/")
    }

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
        if (url.contains(turkishRegex("\\.(svg|gif|ico)(\\?|$)"))) return null
        if (JUNK_IMG.containsMatchIn(url.substringAfter("://").substringAfter('/'))) return null
        // Logos, icons, author photos and share or follow buttons, by their own or their wrappers' names.
        var p: org.jsoup.nodes.Element? = e
        repeat(4) {
            val el = p ?: return@repeat
            if (JUNK_IMG.containsMatchIn(el.className() + " " + el.id() + " " + el.attr("alt") + " " + el.attr("title"))) return null
            if (HOUSE_BOX.containsMatchIn(el.className() + " " + el.id())) return null
            if (el.tagName() == "a" && houseLink(el.absUrl("href"))) return null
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

    /**
     * Outlets' own banners inside a story (Sözcü's "Seni haberlerle kandırmalarına izin verme", Dec 27): a picture that
     * links to a short link, the outlet's home page, a subscription or app page, or a social profile. A story's own
     * photos aren't links to such places. The same rule is in gozet/halit-paketi/davranis.md for the iPhone version.
     */
    internal fun houseLink(href: String): Boolean {
        if (href.isBlank()) return false
        if (HOUSE_LINK.containsMatchIn(href)) return true
        val uri = runCatching { java.net.URI(href) }.getOrNull() ?: return false
        // The outlet's (or any site's) home page: no path, no query.
        return uri.host != null && (uri.path.isNullOrEmpty() || uri.path == "/") && uri.query.isNullOrEmpty()
    }

    private val HOUSE_LINK = turkishRegex(
        "google\\.com|news\\.google|twitter|x\\.com|facebook|instagram|whatsapp|t\\.me|linkedin|/yazar|/author|" +
            "//(bit\\.ly|t\\.co|goo\\.gl|tinyurl\\.com|ow\\.ly|buff\\.ly|lnkd\\.in|rebrand\\.ly|cutt\\.ly|shorturl\\.at)/|" +
            "apps\\.apple\\.com|play\\.google\\.com|appgallery|/abone|abonelik|/uyelik|uyelik\\.|subscribe|/subscription|/premium")

    /** Boxes that hold an outlet's own promotions between paragraphs, by their usual names. */
    private val HOUSE_BOX = turkishRegex("inline-content-block|post-inline|house-?ad|\\bpromo|\\bcta\\b|kaynak-?olarak-?ekle")

    /** Pictures that aren't part of the story. */
    private val JUNK_IMG = turkishRegex(
        "logo|icon|ikon|avatar|author|yazar|profil|badge|rozet|sprite|emoji|button|btn|follow|takip|share|paylas|social|" +
            "google|gnews|placeholder|pixel|1x1|spacer|loading|banner|reklam|\\bads?\\b|app-?store|play-?store|" +
            "kaynak olarak ekle|tercih edilen kaynak|preferred source")

    /** Lists of other stories, share bars, tags and the like, by their usual names (also Turkish ones). */
    private val JUNK = turkishRegex(
        "related|recommend|most-?read|popular|trending|\\btags?\\b|share|social|newsletter|comment|breadcrumb|promo|" +
            "outbrain|taboola|sponsor|sidebar|more-news|read-?also|also-?read|ilgili|diger-?haber|cok-?okunan|okunan|etiket|" +
            "haber-?listesi|news-?list|son-?dakika-?list|gallery-?list|video-?list")

    /**
     * Google's "preferred source" band and lines like it, kept when its logo drops out: "'u Favori Basketbol
     * kaynağınız olarak kullanın" (Halit, TestFlight). Only short lines, so a story about Google isn't cut.
     */
    private val PROMO = turkishRegex(
        "(tercih edilen kaynak|kaynağınız olarak (kullanın|ekleyin|seçin)|google'?(da|de) .{0,40}(kaynak|takip)|" +
            "google haberler'?(de|den) (takip|abone)|google news'?(te|ten) (takip|abone)|preferred source|" +
            "add .{0,60} (as a|to your) (preferred|favou?rite) source|follow us on google news|on google news$)")

    internal fun promo(line: String) = line.length < 220 && PROMO.containsMatchIn(line)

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

    internal fun blocks(doc: Document): List<Block> {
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
                    e.text().trim().takeIf { it.length >= 25 && linkShare(e) < 0.6 && !promo(it) && seen.add(it) }?.let { Block.Para(it) }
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
    next: Article? = null, onNext: () -> Unit = {}, onHideSource: ((String) -> Unit)? = null,
    onOutlet: ((Article) -> Unit)? = null,
    onSources: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Back from the outlet's page the story is there at once, so the list comes back where it was.
    val kept = LastRead.takeIf { it.link == article.link }
    var shown by remember(article.link) { mutableStateOf(kept?.shown ?: article) }
    var result by remember(article.link) { mutableStateOf(kept?.result) }
    val speaking by remember(article.link) {
        Briefing.state.map { it?.link == article.link && Briefing.kind == Briefing.Kind.ARTICLE }.distinctUntilChanged()
    }.collectAsState(initial = Briefing.isReading(article.link))
    var sheet by remember { mutableStateOf(false) }
    // Reading mode (no pictures) is one switch in Aa and stays on for the next stories (shared design).
    val readingMode = s.readingDefault
    LaunchedEffect(article.link) {
        if (result != null) return@LaunchedEffect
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
        LastRead.link = article.link; LastRead.shown = shown; LastRead.result = result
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

    val showResult = result
    val showTitle = shown.title

    // The article/reading toggle controls images only. Aa applies in both modes.
    val bg = MaterialTheme.colorScheme.background
    val fg = MaterialTheme.colorScheme.onBackground
    val family = if (s.readerFont == ReaderFont.SERIF) FontFamily.Serif else FontFamily.SansSerif
    val type = LocalGozetType.current
    val size = type.storyBodySize * s.readerScale / 100f
    val spacing = type.storyBodyLine
    val body = TextStyle(fontSize = size.sp, lineHeight = (size * spacing).sp, fontFamily = family, color = fg)
    val openSite = if (shown.source.isBlank()) stringResource(R.string.reader_site)
        else stringResource(R.string.reader_open_site, shown.source)

    val displayedBlocks = remember(showResult, readingMode) {
        val blocks = (showResult as? ReadResult.Text)?.blocks.orEmpty()
        if (readingMode) blocks.filterIsInstance<Block.Para>() else leadPicture(blocks)
    }
    val breaks = remember(displayedBlocks) { if (monetization == null) emptyList() else readerAdBreaks(displayedBlocks) }

    Scaffold(
        containerColor = bg,
        bottomBar = {
            // Four equal cells on the app's bottom-bar grid: Daha çok, Daha az, Kaydet, Paylaş (OLCULER.md, "Alt satır").
            Surface(color = bg, contentColor = fg) {
                // Its own size (StoryRowSize); the room under it follows the bottom bar's rule.
                Column(Modifier.barBottom(story = true)) {
                    HorizontalDivider(color = fg.copy(alpha = .12f))
                    Row(Modifier.fillMaxWidth().heightIn(min = StoryRowSize.height - 1.dp).padding(horizontal = 8.dp)) {
                        val ready = original.title.isNotBlank()
                        if (s.personalize && ready) ReaderFeedback(original)
                        StoryCell(if (saved) R.drawable.ic_saved else R.drawable.ic_save,
                            stringResource(if (saved) R.string.saved_short else R.string.save_short), saved, ready) { onSave(original) }
                        StoryCell(R.drawable.ic_share, stringResource(R.string.share), false) { onShare(shown) }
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
                    IconButton(onClick = { onOpenSite(shown) }) {
                        Icon(painterResource(R.drawable.ic_external), openSite, Modifier.size(24.dp))
                    }
                    // Two choices only: follow this subject, hide the outlet (shared design).
                    Box {
                        var more by remember { mutableStateOf(false) }
                        var follow by remember { mutableStateOf(false) }
                        IconButton(onClick = { more = true }) { Icon(painterResource(R.drawable.ic_more_horiz), stringResource(R.string.more_options)) }
                        DropdownMenu(expanded = more, onDismissRequest = { more = false }, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.follow_this_story)) },
                                onClick = { more = false; follow = true })
                            if (onHideSource != null && shown.source.isNotBlank()) DropdownMenuItem(
                                text = { Text(stringResource(R.string.hide_source, shown.source)) },
                                onClick = { more = false; onHideSource(shown.source) })
                        }
                        if (follow) FollowDialog(shown) { follow = false }
                    }
                },
            )
        },
    ) { padding ->
        // Collapsed at first; Gemini is only asked when the user opens it. The state lives outside the
        // list, so scrolling the card away neither closes it nor stops a summary being written.
        var draft by remember(article.link) { mutableStateOf<String?>(null) }
        var summary by remember(article.link) { mutableStateOf<String?>(null) }
        // What the summary has typed so far, kept while the box is closed, so opening it again shows the whole summary.
        val typed = androidx.compose.runtime.saveable.rememberSaveable(article.link) { mutableStateOf("") }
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
        val summaryText = (result as? ReadResult.Text)?.takeIf { s.aiSummary }
        LaunchedEffect(article.link, summaryText, open, language) {
            val r = summaryText
            if (r != null && open && summary == null) {
                failed = false
                draft = null
                // Reuse the publisher URL across Google News redirects and browser opens.
                val legacy = article.link.takeIf { it != shown.link && shown.source == article.source }
                val got = AiSummary.article(shown.link, shown.title, r.paragraphs.joinToString("\n"), legacy, language) { draft = it }
                draft = null
                val text = r.paragraphs.joinToString("\n")
                val local = if (got == null && AiSummary.fitsLanguage(language, text))
                    LocalSummary.of(shown.title, r.paragraphs) else null
                if (got == null && local == null) failed = true else summary = got ?: local
            }
        }
        // Picture, summary, text (Ege, Dec 27): the summary goes under a leading picture, else first.
        val aiAfter = (showResult as? ReadResult.Text)?.let { 0.takeIf { displayedBlocks.firstOrNull() is Block.Img } }
        val aiBox: @Composable () -> Unit = {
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
                            if (open && sum != null) StreamingSummary(sum, size = (size * .84f).coerceAtLeast(14f), family = family, spacing = spacing - .13f, typed = typed)
                        }
                    }
        }
        LazyColumn(
            Modifier.padding(padding).fillMaxSize().background(bg),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Only when the text really comes from another outlet. The same outlet can be spelled
            // differently in Google News and in its own feed ("Savunma Sanayi ST", "SavunmaSanayiST").
            if (result is ReadResult.Text && shown.source.isNotBlank() && article.source.isNotBlank() &&
                Gundem.sourceKey(shown) != Gundem.sourceKey(article)) {
                item {
                    Text(
                        stringResource(R.string.reader_alternative, article.source, shown.source),
                        style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.7f),
                    )
                }
            }
            item {
                val minutes = (result as? ReadResult.Text)?.let { r -> (r.length / 1100).coerceAtLeast(1) }
                val others = alternatives.map { Gundem.sourceKey(it) }.filter { it.isNotEmpty() && it != Gundem.sourceKey(shown) }.distinct().size
                val rest = listOfNotNull(cardTime(shown.time).takeIf { it.isNotBlank() }, minutes?.let { stringResource(R.string.minutes_read, it) },
                    others.takeIf { it > 0 && onSources == null }?.let { stringResource(R.string.more_sources_short, it) }).filter { it.isNotBlank() }
                Text(
                    showTitle,
                    style = TextStyle(fontSize = (size * type.storyTitleRatio).sp, lineHeight = (size * type.storyTitleRatio * 30f / 23f).sp,
                        fontFamily = family, fontWeight = FontWeight.Bold, letterSpacing = (-0.008).em, color = fg),
                )
                // Under the title (drawing): logo, outlet in the accent colour, time, reading time and other outlets; the site link is in the top bar.
                // The logo and the outlet's name open the outlet's page (Ege, Dec 27); the touch area reaches 12 above
                // and below without moving the row.
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (shown.source.isNotBlank()) {
                        val label = stringResource(R.string.open_outlet, shown.source)
                        Row(Modifier
                            .layout { m, c ->
                                val grow = 12.dp.roundToPx()
                                val p = m.measure(c)
                                layout(p.width, (p.height - 2 * grow).coerceAtLeast(0)) { p.place(0, -grow) }
                            }
                            .then(if (onOutlet != null) Modifier.clickable(onClickLabel = label, role = androidx.compose.ui.semantics.Role.Button) { onOutlet(shown) } else Modifier)
                            .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            OutletLogo(shown, s.showImages); Spacer(Modifier.width(6.dp))
                            Text(shown.source, style = type.storySource, color = MaterialTheme.colorScheme.secondary, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
                        }
                    }
                    if (rest.isNotEmpty()) Text((if (shown.source.isBlank()) "" else " · ") + rest.joinToString(" · "),
                        style = type.storyMeta, color = fg.copy(alpha = .72f), maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    // "+N kaynak" opens the other outlets (Ege, Dec 30): in the accent colour like the outlet's name, which
                    // also opens something, with a touch area 12 dp above and below and at least 48 dp wide.
                    if (others > 0 && onSources != null) {
                        if (shown.source.isNotBlank() || rest.isNotEmpty()) Text(" · ", style = type.storyMeta, color = fg.copy(alpha = .72f), maxLines = 1)
                        val spoken = androidx.compose.ui.res.pluralStringResource(R.plurals.more_outlets, others, others)
                        Text(stringResource(R.string.more_sources_short, others), style = type.storyMeta, color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1, softWrap = false, modifier = Modifier
                                .layout { m, c ->
                                    val grow = 12.dp.roundToPx()
                                    val p = m.measure(c)
                                    layout(p.width, (p.height - 2 * grow).coerceAtLeast(0)) { p.place(0, -grow) }
                                }
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) { onSources() }
                                .semantics { contentDescription = spoken }
                                .widthIn(min = 48.dp).padding(vertical = 12.dp))
                    }
                }
            }
            // The summary sits under the story's picture when the text starts with one (drawing), else above the text.
            if (summaryText != null && aiAfter == null) item(key = "ai") { aiBox() }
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
                    if (summaryText != null && index == aiAfter) Box(Modifier.padding(top = 16.dp)) { aiBox() }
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
                OutlinedButton(onClick = { onOpenSite(shown) }, modifier = Modifier.padding(bottom = 16.dp)) {
                    Text(openSite)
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
            ReadingSheet(s) { change -> edit(change) }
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

/** Daha çok and Daha az: one cancels the other, a second tap takes it back (the old like and "less" logic). */
@Composable
private fun RowScope.ReaderFeedback(article: Article) {
    val context = LocalContext.current
    val id = remember(article.link) { heartId(article.link) }
    val liked = id in Interests.liked.collectAsState().value
    val reduced = id in Interests.less.collectAsState().value
    StoryCell(if (liked) R.drawable.ic_thumb_up_filled else R.drawable.ic_thumb_up, stringResource(R.string.more_like_this_short), liked) {
        Interests.rate(context, article, if (liked) null else Interests.Signal.LIKE)
    }
    StoryCell(if (reduced) R.drawable.ic_thumb_down_filled else R.drawable.ic_thumb_down, stringResource(R.string.less_like_this_short), reduced) {
        Interests.rate(context, article, if (reduced) null else Interests.Signal.DISLIKE)
    }
}

/** One cell of the story's bottom row: a 24 dp icon and its name, on the row's own numbers (StoryRowSize). */
@Composable
private fun RowScope.StoryCell(icon: Int, label: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val type = LocalGozetType.current
    val ink = androidx.compose.material3.LocalContentColor.current
    val tint = if (on) MaterialTheme.colorScheme.secondary else ink
    Column(Modifier.weight(1f).clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
        .padding(top = StoryRowSize.top - 1.dp).alpha(if (enabled) 1f else .4f),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(StoryRowSize.iconBox), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(24.dp), tint = tint)
        }
        Spacer(Modifier.height(StoryRowSize.gap))
        Text(label, style = if (on) type.storyBarLabelSelected else type.storyBarLabel, color = if (on) tint else ink, maxLines = 1, softWrap = false)
    }
}

@Composable
internal fun StreamingSummary(
    text: String, modifier: Modifier = Modifier, size: Float = 15f, family: FontFamily? = null, spacing: Float = 1.42f,
    /** Held by the caller where the summary can be closed and opened again: it types only the first time. */
    typed: androidx.compose.runtime.MutableState<String>? = null,
) {
    // Normalise only when a chunk arrives. A new bullet never shifts earlier lines to the right.
    val points = remember(text) { AiSummary.points(text).take(5) }
    val target = remember(points) { points.joinToString("\n") }
    // Saved with the list item, so scrolling away and back shows the finished summary instead of retyping it.
    val own = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var shown by (typed ?: own)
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

/** The Aa sheet as drawn: size slider between a small and a large A, a two-part font switch, four colour circles, reading mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReadingSheet(s: AppSettings, edit: ((AppSettings) -> AppSettings) -> Unit) {
    val type = LocalGozetType.current
    val colors = MaterialTheme.colorScheme
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Text(stringResource(R.string.reader_settings), style = type.sheetTitle, color = colors.onSurface)
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.text_size), Modifier.weight(1f), style = type.sheetRow, color = colors.onSurface)
            Text("%${s.readerScale}", style = type.settingValue, color = colors.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("A", style = type.settingValue, color = colors.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics { })
            val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val sliderColors = androidx.compose.material3.SliderDefaults.colors(thumbColor = colors.secondary,
                activeTrackColor = colors.secondary, inactiveTrackColor = colors.surfaceContainerHighest)
            Slider(
                value = s.readerScale.toFloat(),
                onValueChange = { v -> edit { it.copy(readerScale = (v / 5).toInt() * 5) } },
                valueRange = 70f..210f, modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                interactionSource = interaction, colors = sliderColors,
                thumb = { Box(Modifier.size(22.dp).background(colors.secondary, androidx.compose.foundation.shape.CircleShape)) },
                track = { state ->
                    androidx.compose.material3.SliderDefaults.Track(sliderState = state, modifier = Modifier.height(4.dp),
                        colors = sliderColors, drawStopIndicator = null, thumbTrackGapSize = 0.dp)
                },
            )
            Text("A", style = type.sheetTitle.copy(fontSize = type.sheetTitle.fontSize * 1.4f), color = colors.onSurface,
                modifier = Modifier.clearAndSetSemantics { })
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.font), Modifier.weight(1f), style = type.sheetRow, color = colors.onSurface)
            Row(Modifier.width(228.dp).height(36.dp).background(colors.surfaceContainer, RoundedCornerShape(18.dp))) {
                ReaderFont.entries.forEach { f ->
                    val on = f == s.readerFont
                    Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp))
                        .background(if (on) colors.secondaryContainer else Color.Transparent)
                        .selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { edit { it.copy(readerFont = f) } },
                        contentAlignment = Alignment.Center) {
                        Text(stringResource(f.labelRes), style = if (on) type.chipSelected else type.chip,
                            color = if (on) colors.onSecondaryContainer else colors.onSurface)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.Top) {
            Text(stringResource(R.string.reader_colors_short), Modifier.weight(1f).padding(top = 8.dp), style = type.sheetRow, color = colors.onSurface)
            ReaderTheme.entries.forEach { t ->
                val on = t == s.readerTheme
                val bg = t.bg?.let { Color(it) } ?: colors.background
                val fg = t.fg?.let { Color(it) } ?: colors.onSurface
                Column(Modifier.width(57.dp).selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { edit { it.copy(readerTheme = t) } },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(36.dp).background(bg, androidx.compose.foundation.shape.CircleShape)
                        .border(if (on) 2.dp else 1.dp, if (on) colors.secondary else colors.outlineVariant, androidx.compose.foundation.shape.CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text("Aa", color = fg, style = type.chipSelected, modifier = Modifier.clearAndSetSemantics { })
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(t.labelRes), style = if (on) type.cardSource else type.cardMeta,
                        color = if (on) colors.secondary else colors.onSurfaceVariant, maxLines = 1, softWrap = false)
                }
            }
        }
        HorizontalDivider(Modifier.padding(top = 16.dp, bottom = 4.dp), color = colors.outlineVariant)
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(s.readingDefault, role = androidx.compose.ui.semantics.Role.Switch) { v -> edit { it.copy(readingDefault = v) } },
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.reading_mode), style = type.sheetRow, color = colors.onSurface)
                Text(stringResource(R.string.reading_mode_sub), style = type.cardMeta, color = colors.onSurfaceVariant)
            }
            KesitSwitch(s.readingDefault)
        }
    }
}

/** The story last shown in the reader, so leaving for its outlet's page and coming back keeps it as it was. */
private object LastRead {
    var link = ""
    var shown: Article? = null
    var result: ReadResult? = null
}
