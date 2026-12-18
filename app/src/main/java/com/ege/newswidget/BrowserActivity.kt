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
        enableEdgeToEdge()
        val start = intent?.dataString ?: return finish()
        val ctx = applicationContext
        val ready = mutableStateOf(false)
        lifecycleScope.launch {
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
                // AI summary of the page that's open, from the text already on screen (no second download).
                // Collapsed at first; Gemini is only asked when the user opens it.
                var aiDraft by remember { mutableStateOf<String?>(null) }
                var aiJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
                var aiText by remember { mutableStateOf<String?>(null) }
                var aiSrc by remember { mutableStateOf<String?>(null) }
                var aiBusy by remember { mutableStateOf(false) }
                var aiFailed by remember { mutableStateOf(false) }
                var aiOpen by remember { mutableStateOf(false) }
                var aiFor by remember { mutableStateOf("") }
                BackHandler(canBack) { web?.goBack() }
                Scaffold(
                    bottomBar = { NowPlayingBar() },
                    topBar = {
                        TopAppBar(
                            navigationIcon = {
                                IconButton(onClick = { finish() }) { Text("✕", style = MaterialTheme.typography.titleLarge) }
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
                                    val a = Article(
                                        title = ex.getStringExtra("title") ?: title, link = ex.getStringExtra("link") ?: url,
                                        source = ex.getStringExtra("source") ?: Uri.parse(url).host.orEmpty().removePrefix("www."),
                                        time = ex.getLongExtra("time", 0L), summary = ex.getStringExtra("summary").orEmpty(),
                                        image = ex.getStringExtra("image").orEmpty(), site = ex.getStringExtra("site").orEmpty(),
                                    )
                                    startActivity(OpenArticle.intent(this@BrowserActivity, a, reader = true))
                                    finish()
                                }) { Text("Aa", style = MaterialTheme.typography.titleMedium) }
                                IconButton(onClick = { web?.reload() }) { Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.refresh)) }
                                IconButton(onClick = {
                                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
                                    startActivity(Intent.createChooser(send, null))
                                }) { Icon(painterResource(R.drawable.ic_share), stringResource(R.string.share)) }
                                IconButton(onClick = {
                                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                }) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.open_browser)) }
                            },
                        )
                    },
                ) { padding ->
                    Column(Modifier.padding(padding).fillMaxSize()) {
                        if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        aiSrc?.let { src ->
                            androidx.compose.material3.Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    aiOpen = !aiOpen
                                    if (aiOpen && aiText == null && !aiBusy) {
                                        aiFailed = false
                                        val u = aiFor
                                        aiBusy = true
                                        aiJob = lifecycleScope.launch {
                                            val r = AiSummary.article(u, title, src) { if (aiFor == u) aiDraft = it }
                                            if (aiFor == u) { aiDraft = null; aiBusy = false; if (r == null) aiFailed = true else aiText = r }
                                        }
                                    }
                                },
                            ) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    Text(
                                        stringResource(R.string.ai_summary) + if (aiOpen) "  ▲" else "  ▼",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
                                    )
                                    if (aiOpen && aiText == null && aiFailed) Text(
                                        stringResource(R.string.ai_unavailable), style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f), modifier = Modifier.padding(top = 4.dp),
                                    )
                                    if (aiOpen && aiText == null && aiDraft == null && !aiFailed) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                                    val t = aiText ?: aiDraft
                                    if (aiOpen && t != null) Text(t, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(top = 4.dp))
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
                                            val s = req.url.scheme
                                            if (s == "http" || s == "https") return false
                                            // Links to apps (mail, phone, store) open outside.
                                            runCatching { startActivity(Intent(Intent.ACTION_VIEW, req.url)) }
                                            return true
                                        }

                                        override fun onPageStarted(view: WebView, u: String, favicon: Bitmap?) {
                                            pageHost = Uri.parse(u).host; url = u; blocked = 0
                                            aiJob?.cancel(); aiDraft = null
                                            aiFor = ""; aiSrc = null; aiText = null
                                            aiOpen = false; aiBusy = false; aiFailed = false
                                        }

                                        override fun onPageCommitVisible(view: WebView, u: String) { hide(view) }

                                        override fun onPageFinished(view: WebView, u: String) {
                                            if (view.url != u) return
                                            hide(view); canBack = view.canGoBack(); url = u
                                            if (AiSummary.enabled && aiFor != u && intent.hasExtra("link")) {
                                                aiFor = u; aiText = null; aiSrc = null; aiBusy = false; aiOpen = false; aiFailed = false
                                                view.evaluateJavascript(
                                                    "(function(){var a=document.querySelector('article')||document.querySelector('[itemprop=articleBody]');return a?a.innerText.substring(0,8000):'';})()",
                                                ) { raw ->
                                                    val text = runCatching { org.json.JSONTokener(raw).nextValue() as? String }.getOrNull().orEmpty()
                                                    if (aiFor == u && text.length > 400) aiSrc = text
                                                }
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
