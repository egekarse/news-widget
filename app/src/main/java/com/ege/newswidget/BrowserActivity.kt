package com.ege.newswidget

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pulse's own browser, with ads and trackers blocked. */
class BrowserActivity : ComponentActivity() {
    companion object {
        fun open(context: Context, url: String, article: Article? = null) {
            val i = Intent(context, BrowserActivity::class.java).setData(Uri.parse(url))
            article?.let {
                i.putExtra("title", it.title).putExtra("source", it.source).putExtra("time", it.time)
                    .putExtra("summary", it.summary.take(1200)).putExtra("image", it.image).putExtra("site", it.site)
                    .putExtra("link", it.link)
            }
            if (context !is android.app.Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Decisions.current(this)) return finish()
        enableEdgeToEdge()
        val start = intent?.data?.takeIf { it.isNewsPage() }?.toString() ?: return finish()
        val ctx = applicationContext
        val ready = mutableStateOf(false)
        val selectedLanguage = mutableStateOf("")
        lifecycleScope.launch {
            val settings = ctx.appStore.data.first().appSettings()
            selectedLanguage.value = settings.summaryLanguage
            AiSummary.enabled = settings.aiSummary
            AdBlock.enabled = settings.adBlock
            // Never block first paint on downloading three filter lists.
            withContext(Dispatchers.IO) { AdBlock.load(ctx) }
            ready.value = true
        }
        setContent {
            AppTheme(AppThemeMode.WALLPAPER) {
                var title by remember { mutableStateOf("") }
                var url by remember { mutableStateOf(start) }
                var progress by remember { mutableIntStateOf(0) }
                var blocked by remember { mutableIntStateOf(0) }
                var web by remember { mutableStateOf<WebView?>(null) }
                var canBack by remember { mutableStateOf(false) }
                // Never send WebView DOM, cookies, account pages or browser titles to the model.
                // Collapsed at first; Gemini is only asked when the user opens it.
                var aiDraft by remember { mutableStateOf<String?>(null) }
                var aiJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
                var aiText by remember { mutableStateOf<String?>(null) }
                var aiAvailable by remember { mutableStateOf(false) }
                var aiBusy by remember { mutableStateOf(false) }
                var aiFailed by remember { mutableStateOf(false) }
                var aiOpen by remember { mutableStateOf(false) }
                var aiFor by remember { mutableStateOf("") }
                // Typed once per page: closing and opening the box shows the whole summary.
                val aiTyped = remember(aiFor) { mutableStateOf("") }
                BackHandler(canBack) { web?.goBack() }
                Scaffold(
                    bottomBar = { NowPlayingBar() },
                    topBar = {
                        TopAppBar(
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.done_legal))
                                }
                            },
                            title = {
                                Column {
                                    Text(title.ifBlank { Uri.parse(url).host.orEmpty() }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                    val host = Uri.parse(url).host.orEmpty().removePrefix("www.")
                                    val note = if (AdBlock.enabled && blocked > 0) "  ·  " + stringResource(R.string.ads_blocked, blocked) else ""
                                    Text(host + note, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                            actions = {
                                // Reading mode: the same story in Pulse's clean reader.
                                IconButton(onClick = {
                                    val ex = intent
                                    val current = web?.url ?: url
                                    if (!Uri.parse(current).isNewsPage()) return@IconButton
                                    val a = if (current != start) {
                                        Article(title, current, Uri.parse(current).host.orEmpty().removePrefix("www."), 0L)
                                    } else Article(
                                        title = ex.getStringExtra("title") ?: title, link = ex.getStringExtra("link") ?: url,
                                        source = ex.getStringExtra("source") ?: Uri.parse(url).host.orEmpty().removePrefix("www."),
                                        time = ex.getLongExtra("time", 0L), summary = ex.getStringExtra("summary").orEmpty(),
                                        image = ex.getStringExtra("image").orEmpty(), site = ex.getStringExtra("site").orEmpty(),
                                    )
                                    startActivity(OpenArticle.intent(this@BrowserActivity, a, reader = true))
                                    finish()
                                }) {
                                    val label = stringResource(R.string.open_reader)
                                    Text("Aa", Modifier.clearAndSetSemantics { contentDescription = label },
                                        style = MaterialTheme.typography.titleMedium)
                                }
                                IconButton(onClick = { web?.reload() }) { Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.refresh)) }
                                IconButton(onClick = {
                                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, ArticleLinks.share(url))
                                    startActivity(Intent.createChooser(send, null))
                                }) { Icon(painterResource(R.drawable.ic_share), stringResource(R.string.share)) }
                                IconButton(onClick = {
                                    val page = Uri.parse(url)
                                    if (page.isNewsPage()) runCatching { startActivity(Intent(Intent.ACTION_VIEW, page)) }
                                        .onFailure { MessageBar.show(ctx, R.string.link_unavailable) }
                                }) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.open_browser)) }
                            },
                        )
                    },
                ) { padding ->
                    Column(Modifier.padding(padding).fillMaxSize()) {
                        Box(Modifier.fillMaxWidth().height(2.dp)) {
                            if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxSize())
                        }
                        if (aiAvailable) {
                            var picking by remember(aiFor) { mutableStateOf(false) }
                            fun toggleSummary() {
                                    aiOpen = !aiOpen
                                    if (aiOpen && aiText == null && !aiBusy) {
                                        aiFailed = false
                                        val u = aiFor
                                        aiBusy = true
                                        aiJob = lifecycleScope.launch {
                                            val publicText = withContext(Dispatchers.IO) {
                                                ArticleText.original(Article("", u, "", 0L))?.paragraphs?.joinToString("\n")
                                            }
                                            val r = if (aiFor == u && publicText != null && web?.url == u)
                                                AiSummary.article(u, "", publicText, language = selectedLanguage.value) { if (aiFor == u) aiDraft = it }
                                            else null
                                            if (aiFor == u) { aiDraft = null; aiBusy = false; if (r == null) aiFailed = true else aiText = r }
                                        }
                                    }
                            }
                            if (picking) FirstSummaryDialog({ picking = false }) { choice ->
                                picking = false
                                selectedLanguage.value = choice
                                lifecycleScope.launch { ctx.editApp { it.copy(summaryLanguage = choice) } }
                                toggleSummary()
                            }
                            androidx.compose.material3.Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    if (summaryLanguage(selectedLanguage.value) == null) picking = true else toggleSummary()
                                },
                            ) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    Text(
                                        stringResource(R.string.ai_summary) + if (aiOpen) "  ▲" else "  ▼",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                    if (aiOpen && aiText == null && aiFailed) Text(
                                        stringResource(R.string.ai_unavailable), style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 4.dp),
                                    )
                                    if (aiOpen && aiText == null && aiDraft == null && !aiFailed) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                                    val t = aiText ?: aiDraft
                                    if (aiOpen && t != null) StreamingSummary(t,
                                        Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * .42f).dp)
                                            .verticalScroll(rememberScrollState()), typed = aiTyped)
                                }
                            }
                        }
                        if (ready.value) AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            onReset = null,
                            onRelease = { view ->
                                web = null
                                view.stopLoading()
                                view.webChromeClient = null
                                view.webViewClient = WebViewClient()
                                view.destroy()
                            },
                            factory = { c ->
                                WebView(c).apply {
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.loadWithOverviewMode = true
                                    settings.useWideViewPort = true
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView, p: Int) { progress = p }
                                        override fun onReceivedTitle(view: WebView, t: String?) { title = t.orEmpty() }
                                    }
                                    webViewClient = object : WebViewClient() {
                                        @Volatile var pageHost: String? = Uri.parse(start).host

                                        override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                                            if (req.isForMainFrame) return null
                                            if (AdBlock.blocks(req.url.host, pageHost)) {
                                                view.post { blocked++ }
                                                return AdBlock.EMPTY
                                            }
                                            return null
                                        }

                                        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                                            if (req.url.isNewsPage()) return false
                                            // Only a tap in the main page can hand off to a phone app.
                                            if (req.isForMainFrame && req.hasGesture() &&
                                                req.url.scheme in setOf("mailto", "tel", "sms", "market", "geo")) {
                                                runCatching {
                                                    startActivity(Intent(Intent.ACTION_VIEW, req.url).addCategory(Intent.CATEGORY_BROWSABLE))
                                                }.onFailure {
                                                    MessageBar.show(ctx, R.string.link_unavailable)
                                                }
                                            }
                                            return true
                                        }

                                        override fun onPageStarted(view: WebView, u: String, favicon: Bitmap?) {
                                            pageHost = Uri.parse(u).host; url = u; title = ""; blocked = 0
                                            aiJob?.cancel(); aiDraft = null
                                            aiFor = ""; aiAvailable = false; aiText = null
                                            aiOpen = false; aiBusy = false; aiFailed = false
                                        }

                                        override fun onPageCommitVisible(view: WebView, u: String) { hide(view) }

                                        override fun onPageFinished(view: WebView, u: String) {
                                            if (view.url != u) return
                                            hide(view); canBack = view.canGoBack(); url = u
                                            // A summary of the site's own text only where the reader may show it (Rights):
                                            // a page with no full text in its feed offers none (copyright review, Dec 30).
                                            if (aiFor != u && AiSummary.enabled && Editorial.BROWSER_SUMMARY &&
                                                Editorial.browserArticle(start, u, intent.getStringExtra("link"))) {
                                                aiFor = u
                                                aiAvailable = true
                                            }
                                        }

                                        private fun hide(view: WebView) {
                                            AdBlock.hidingScript(pageHost)?.let { view.evaluateJavascript(it, null) }
                                        }
                                    }
                                    loadUrl(start)
                                    web = this
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
