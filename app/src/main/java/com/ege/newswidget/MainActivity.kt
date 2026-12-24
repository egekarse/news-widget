package com.ege.newswidget

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import android.Manifest
import android.app.Activity
import android.app.LocaleManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.os.PowerManager
import android.provider.Settings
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    /** Saves test audio as a WAV file for the emulator test to collect. */
    private fun testWav(name: String, a: FloatArray, rate: Int) {
        val f = java.io.File(getExternalFilesDir(null), name)
        java.io.DataOutputStream(f.outputStream().buffered()).use { o ->
            fun le32(v: Int) = o.write(byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte()))
            fun le16(v: Int) = o.write(byteArrayOf(v.toByte(), (v shr 8).toByte()))
            o.writeBytes("RIFF"); le32(36 + a.size * 2); o.writeBytes("WAVEfmt "); le32(16); le16(1); le16(1)
            le32(rate); le32(rate * 2); le16(2); le16(16); o.writeBytes("data"); le32(a.size * 2)
            for (x in a) le16((x.coerceIn(-1f, 1f) * 32767).toInt())
        }
    }

    /** A story from the widget or a notification, waiting to be shown. */
    private val opened = mutableStateOf<Article?>(null)
    private val openedReader = mutableStateOf(false)
    private val pendingDigest = mutableStateOf<Long?>(null)

    private fun receiveDestination(intent: Intent) {
        val digest = Digest.inboxTarget(intent)
        val article = OpenArticle.read(intent)
        if (digest == null && article == null) return
        pendingDigest.value = digest
        opened.value = article
        openedReader.value = article != null && OpenArticle.wantsReader(intent)
    }

    override fun onPause() {
        super.onPause()
        Distribution.pause()
    }

    override fun onResume() {
        super.onResume()
        if (!Decisions.current(this)) return
        monetization?.refresh(applicationContext)
        Distribution.resume(this)
    }

    override fun onStop() {
        super.onStop()
        if (!Decisions.current(this)) return
        val now = System.currentTimeMillis()
        lifecycleScope.launch { applicationContext.editApp { it.copy(lastSeen = now) } }
        // Leaving the app brings the home screen widget up to date too.
        runCatching {
            val ids = android.appwidget.AppWidgetManager.getInstance(this)
                .getAppWidgetIds(android.content.ComponentName(this, NewsWidgetReceiver::class.java))
            if (ids.isNotEmpty()) { Refresh.schedule(applicationContext); Refresh.now(applicationContext) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Decisions.current(this)) loadAccount()
        if (savedInstanceState == null) {
            receiveDestination(intent)
            handleExtras(intent)
        }
        val flow = applicationContext.appStore.data.map { it.appSettings() }.flowOn(Dispatchers.Default)
        setContent {
            val settings by flow.collectAsState(initial = null)
            settings?.let { s ->
                Feeds.custom = remember(s.customOutlets) { s.customMap() }
                // A natural voice that is selected but not on the phone (a reinstall) comes back on Wi-Fi.
                LaunchedEffect(s.voice, s.onboarded) { if (s.onboarded) VoicePacks.resume(applicationContext, s.voice) }
                AdBlock.enabled = s.adBlock
                AiSummary.enabled = s.aiSummary
                Interests.enabled = s.personalize
                LaunchedEffect(s.personalize) {
                    if (s.personalize) withContext(Dispatchers.IO) { Interests.load(applicationContext) }
                }
                AppTheme(s.theme, s.appTextSize) {
                    EntryGate(onboarded = s.onboarded) {
                        var firstTour by rememberSaveable { mutableStateOf(!s.onboarded) }
                        // Keep direct opens unobstructed after App consumes the incoming intent.
                        var directOpen by rememberSaveable { mutableStateOf(false) }
                        val incoming = opened.value != null || pendingDigest.value != null
                        if (incoming) androidx.compose.runtime.SideEffect { directOpen = true }
                        if (s.onboarded) Background(s, allowBatteryPrompt = !firstTour && !incoming && !directOpen)
                        if (!s.onboarded) {
                            LaunchedEffect(Unit) { firstTour = true }
                            WelcomeScreen(s)
                        }
                        else App(s, opened.value, openedReader.value, firstTour, pendingDigest.value) {
                            opened.value = null
                            openedReader.value = false
                            pendingDigest.value = null
                        }
                    }
                }
            }
        }
    }

    internal fun loadAccount() {
        monetization?.start(this)
        Account.loadRegistration(this)
        Account.refresh()
        if (intent.action == Intent.ACTION_VIEW) intent.dataString?.let { Account.receiveRegistration(it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (Decisions.current(this) && intent.action == Intent.ACTION_VIEW) intent.dataString?.let { Account.receiveRegistration(it) }
        receiveDestination(intent)
        handleExtras(intent)
    }

    fun playMorningPublic() = playMorning()

    /** Plays today's morning briefing; makes it first if there isn't one yet. */
    private fun playMorning() {
        if (Morning.play(this)) return
        android.widget.Toast.makeText(this, R.string.morning_preparing, android.widget.Toast.LENGTH_LONG).show()
        lifecycleScope.launch {
            val s = applicationContext.appStore.data.first().appSettings()
            val sc = runCatching { Morning.prepare(applicationContext, s) }.getOrNull()
            if (sc == null) android.widget.Toast.makeText(this@MainActivity, R.string.morning_none, android.widget.Toast.LENGTH_LONG).show()
            else Morning.play(this@MainActivity)
        }
    }

    private fun handleExtras(intent: Intent?) {
        if (intent?.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            if (Briefing.state.value != null) {
                startService(Intent(this, BriefingService::class.java).setAction(intent.action)
                    .putExtra(android.app.SearchManager.QUERY, intent.getStringExtra(android.app.SearchManager.QUERY)))
            }
            return
        }
        Distribution.open(this, intent)
        if (Morning.SHOWN && intent?.getBooleanExtra("morning", false) == true) { Morning.clearNote(this); playMorning() }
        // Test extras require a private marker placed by the emulator runner on a debug build.
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0 ||
            !java.io.File(noBackupFilesDir, "emulator-tests").isFile) return
        intent?.getIntExtra("test_feed_density", 0)?.takeIf { it in 1..2 }?.let { density ->
            lifecycleScope.launch { editApp { it.copy(density = density) } }
        }
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("test_summary", false) == true) {
            val link = "https://example.org/summary"
            val points = listOf(
                "Polis, “Huzur İstanbul” denetimlerinde 1.160 kişiyi gözaltına aldı.",
                "Gözaltına alınanların 733’ü aranıyordu.",
                "Polis aramalarda 13 ruhsatsız tabanca, 2 tüfek ve uyuşturucu ele geçirdi.",
                "Dört iş yerine toplam 204 bin lira ceza kesildi.",
            )
            AiSummary.sample(link, points.joinToString(" "))
            val details = listOf(
                "İstanbul’da polis ekipleri iki aşamalı “Huzur İstanbul” uygulamasında 316 bin 860 kişinin kimliğini kontrol etti.",
                "Denetimlerde gözaltına alınan bin 160 kişiden 733’ünün arandığı belirlendi. Aramalarda 13 ruhsatsız tabanca, iki tüfek ve uyuşturucu bulundu.",
                "Ekipler, denetledikleri 463 iş yerinden dördüne 204 bin lira para cezası uyguladı.",
                "Trafik ekipleri de 38 bin 928 araç ve 2 bin 129 motosikleti kontrol etti.",
            )
            openedReader.value = true
            opened.value = Article("İstanbul’da asayiş denetimi", link, "Örnek", System.currentTimeMillis(),
                content = details.joinToString("") { "<p>$it</p>" })
            return
        }
        // Tests download the EMA voice, time it on this device and save a sample.
        if (intent?.getBooleanExtra("test_ema", false) == true) {
            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val t0 = System.currentTimeMillis()
                val ok = EmaVoice.ensure(applicationContext)
                android.util.Log.i("PulseTest", "ema ready $ok after ${(System.currentTimeMillis() - t0) / 1000}s")
                if (!ok) return@launch
                val text = "Günaydın! Bugün 17 Aralık Perşembe. THY'nin yolcu sayısı %12 arttı ve 3. çeyrekte 1.250.000 kişiye ulaştı. Dolar 34,5 lira oldu."
                android.util.Log.i("PulseTest", "ema text: " + EmaVoice.prepare(applicationContext, text))
                runCatching {
                    val t1 = System.currentTimeMillis()
                    val a = EmaVoice.speak(applicationContext, text, 1f, 0L)
                    val took = (System.currentTimeMillis() - t1) / 1000f
                    val rms = kotlin.math.sqrt(a.fold(0.0) { acc, x -> acc + x * x } / a.size.coerceAtLeast(1))
                    android.util.Log.i("PulseTest", "ema ${a.size / 48000f}s of audio in ${took}s, rms $rms")
                    val f = java.io.File(getExternalFilesDir(null), "ema-test.wav")
                    java.io.DataOutputStream(f.outputStream().buffered()).use { o ->
                        fun le32(v: Int) = o.write(byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte()))
                        fun le16(v: Int) = o.write(byteArrayOf(v.toByte(), (v shr 8).toByte()))
                        o.writeBytes("RIFF"); le32(36 + a.size * 2); o.writeBytes("WAVEfmt "); le32(16); le16(1); le16(1)
                        le32(48000); le32(96000); le16(2); le16(16); o.writeBytes("data"); le32(a.size * 2)
                        for (x in a) le16((x.coerceIn(-1f, 1f) * 32767).toInt())
                    }
                }.onFailure { android.util.Log.w("PulseTest", "ema failed", it) }
            }
        }
        // Tests make the morning briefing and log what it would say.
        if (intent?.getBooleanExtra("test_morning", false) == true) {
            lifecycleScope.launch {
                val s = applicationContext.appStore.data.first().appSettings()
                val t0 = System.currentTimeMillis()
                val sc = runCatching { Morning.prepare(applicationContext, s) }.onFailure { android.util.Log.w("PulseTest", "morning failed", it) }.getOrNull()
                android.util.Log.i("PulseTest", "morning ${sc?.stories} stories, ~${sc?.minutes} min, made in ${(System.currentTimeMillis() - t0) / 1000}s")
                sc?.parts?.take(4)?.forEach { android.util.Log.i("PulseTest", "morning part: " + it.text.take(300)) }
                sc?.let { Morning.notifyReady(this@MainActivity, it) }
                // The whole briefing in the natural voice, as one file to listen to.
                if (sc != null) withContext(kotlinx.coroutines.Dispatchers.Default) {
                    val t1 = System.currentTimeMillis()
                    val done = runCatching { Morning.render(applicationContext, s, sc, android.os.SystemClock.uptimeMillis() + 25 * 60_000L) }
                        .onFailure { android.util.Log.w("PulseTest", "render failed", it) }.getOrDefault(false)
                    val engine = sc.parts.firstNotNullOfOrNull { Speech.engine(applicationContext, s, it.text) }
                    val all = sc.parts.indices.mapNotNull { i -> engine?.let { Morning.rendered(applicationContext, i, it.id) } }
                    val audio = FloatArray(all.sumOf { it.size }).also { out -> var at = 0; all.forEach { it.copyInto(out, at); at += it.size } }
                    android.util.Log.i("PulseTest", "morning audio ${engine?.id} done=$done ${audio.size / (engine?.rate ?: 1)}s in ${(System.currentTimeMillis() - t1) / 1000}s")
                    if (engine != null) testWav("morning-sample.wav", audio, engine.rate)
                    android.util.Log.i("PulseTest", "morning audio saved")
                }
            }
        }
        if (intent?.getBooleanExtra("test_yazgi", false) == true) {
            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val t0 = System.currentTimeMillis()
                val ok = YazgiVoice.ensure(applicationContext)
                android.util.Log.i("PulseTest", "yazgi ready $ok after ${(System.currentTimeMillis() - t0) / 1000}s")
                if (ok) runCatching {
                    val text = "Günaydın! Bugün 17 Aralık Perşembe. THY'nin yolcu sayısı %12 arttı ve 3. çeyrekte 1.250.000 kişiye ulaştı. Trump, Google ve WhatsApp hakkında yeni bir açıklama yaptı."
                    val t1 = System.currentTimeMillis()
                    val a = Speech.pieces(text).flatMap { p -> listOf(YazgiVoice.speak(applicationContext, p).toList(), List((YazgiVoice.RATE * Speech.pauseAfter(p)).toInt()) { 0f }) }.flatten().toFloatArray()
                    val took = (System.currentTimeMillis() - t1) / 1000f
                    android.util.Log.i("PulseTest", "yazgi ${a.size / 24000f}s of audio in ${took}s")
                    testWav("yazgi-test.wav", a, YazgiVoice.RATE)
                }.onFailure { android.util.Log.w("PulseTest", "yazgi failed", it) }
                android.util.Log.i("PulseTest", "yazgi done")
            }
        }
        if (intent?.getBooleanExtra("test_gundem", false) == true) {
            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { Feeds.topWithOutlets(Region.TURKIYE) }.getOrDefault(emptyList()).let { list ->
                    Breaking.cluster(list, keepAll = true).take(25).forEachIndexed { i, g ->
                        android.util.Log.i("PulseTest", "gundem ${i + 1}. [${g.map { it.source }.distinct().size}] ${g.first().title.take(110)}")
                    }
                }
            }
        }
        // Android's regex engine folds case differently from the JVM's: checks Turkish capitals on the device.
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("test_turkish_case", false) == true) {
            TurkishCase.probes().forEach { (name, ok) -> android.util.Log.i("PulseTest", "turkish case ${if (ok) "ok" else "FAIL"} $name") }
            android.util.Log.i("PulseTest", "turkish case done")
        }
        // The player: an article read aloud in the background, with the bar at the bottom.
        if (intent?.getBooleanExtra("test_player", false) == true) {
            val a = Article("Merkez Bankası faiz kararını açıkladı", "https://example.com/test", "Test Haber", System.currentTimeMillis())
            Briefing.readArticle(this, a, listOf("Merkez Bankası bugün politika faizini yüzde kırk beşte sabit tuttu. Karar piyasalarda beklentilere uygun karşılandı.", "Ekonomistler, enflasyondaki düşüşün sürmesi halinde ilk indirimin şubatta gelebileceğini söylüyor."))
        }
        // Debug screenshots of a notice over the feed.
        if (BuildConfig.DEBUG) intent?.getStringExtra("notice_preview")?.let { NoticePreview.state.value = it }
        if (BuildConfig.DEBUG) intent?.getStringExtra("set_theme")?.let { name ->
            AppThemeMode.entries.find { it.name == name }?.let { mode -> lifecycleScope.launch { editApp { it.copy(theme = mode) } } }
        }
        // Lets automated tests go straight to the news.
        if (intent?.getBooleanExtra("skip_welcome", false) == true) {
            lifecycleScope.launch {
                val now = System.currentTimeMillis()
                editApp {
                    it.copy(onboarded = true, batteryAskedAt = now, updateAskedFor = Int.MAX_VALUE, updateAskedAt = now)
                }
            }
        }
        // Tests download the newest release and hand it to the installer.
        if (intent?.getBooleanExtra("test_update", false) == true) {
            Distribution.test(this)
        }
        // Tests check that Google News stories open with their text, and which stories count as sports.
        intent?.getStringExtra("test_read")?.let { sites ->
            lifecycleScope.launch {
                for (site in sites.split(',')) {
                    val a = runCatching { Feeds.search(Region.TURKIYE, "site:$site", "7d").firstOrNull() }.getOrNull()
                    if (a == null) { android.util.Log.i("PulseTest", "read $site -> no story"); continue }
                    val (shown, r) = ArticleText.loadBest(a, emptyList(), Region.TURKIYE)
                    val n = (r as? ReadResult.Text)?.length ?: 0
                    val last = (r as? ReadResult.Text)?.paragraphs?.lastOrNull()?.take(90)
                    android.util.Log.i("PulseTest", "read $site -> ${r::class.simpleName} $n chars from ${shown.link.take(90)} | ends: $last")
                }
                val top = runCatching { Feeds.topWithOutlets(Region.TURKIYE) }.getOrDefault(emptyList())
                top.filter { Classify.of(it) != null }.take(12).forEach {
                    android.util.Log.i("PulseTest", "kind ${Classify.of(it)}: ${it.source} | ${it.title.take(70)}")
                }
            }
        }
        // Tests open a news site in Pulse's own browser.
        intent?.getStringExtra("test_browser")?.let { u ->
            lifecycleScope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AdBlock.load(applicationContext); if (AdBlock.ruleCount == 0) AdBlock.update(applicationContext) }
                android.util.Log.i("PulseTest", "adblock rules ${AdBlock.ruleCount}")
                BrowserActivity.open(this@MainActivity, u)
            }
        }
        // Tests send one breaking alert: a single "son dakika" story if there is one, else the top story.
        if (intent?.getBooleanExtra("test_breaking", false) == true) {
            lifecycleScope.launch {
                val s0 = applicationContext.appStore.data.first().appSettings()
                val found = runCatching { Breaking.find(Region.TURKIYE, s0, System.currentTimeMillis()) }.getOrDefault(emptyList())
                val story = found.firstOrNull() ?: runCatching { Feeds.fetchTopic(Region.TURKIYE, topicOf("TOP")!!) }.getOrDefault(emptyList()).take(1)
                val (a, g) = Breaking.alertLine(story, Region.TURKIYE) ?: return@launch
                android.util.Log.i("PulseTest", "breaking found ${found.size}; title: ${Breaking.cleanTitle(a.title)} | gist: $g")
                Breaking.notify(this@MainActivity, listOf(a) + story.filter { it.link != a.link }, g, feedback = s0.personalize)
            }
        }
        // Offline UI fixture. Only reachable with the private debug marker above.
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("sample_digest", false) == true) {
            lifecycleScope.launch {
                Digest.post(this@MainActivity, listOf("Örnek haber bir", "Örnek haber iki", "Örnek haber üç").mapIndexed { i, line ->
                    val article = Article(line, "https://example.org/$i", "Örnek", System.currentTimeMillis())
                    Digest.Entry(article, line, listOf(article))
                })
            }
        }
        // Tests post the 12:00 summary: one notification, one line of news per story.
        if (intent?.getBooleanExtra("test_digest", false) == true) {
            lifecycleScope.launch {
                val ranked = runCatching { Feeds.topWithOutlets(Region.TURKIYE) }.getOrDefault(emptyList())
                getSystemService(android.app.NotificationManager::class.java).cancelAll()
                val entries = Digest.choose(ranked, AppSettings())
                Digest.post(this@MainActivity, entries)
                android.util.Log.i("PulseTest", "digest posted " + entries.joinToString { it.line })
            }
        }
        // Debug builds save the raw Türkiye feeds, so the digest and Gündem can be replayed in unit tests.
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("dump_feeds", false) == true) {
            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val top = runCatching { Feeds.fetchTopic(Region.TURKIYE, topicOf("TOP")!!) }.getOrDefault(emptyList())
                val outlets = runCatching { Feeds.fetchLatest(Region.TURKIYE) }.getOrDefault(emptyList())
                java.io.File(filesDir, "replay-top.tsv").writeText(encode(top))
                java.io.File(filesDir, "replay-outlets.tsv").writeText(encode(outlets))
                java.io.File(filesDir, "replay-done").writeText(System.currentTimeMillis().toString())
                android.util.Log.i("PulseTest", "feeds saved ${top.size} ${outlets.size}")
            }
        }
        // Tests show the battery prompt again.
        if (intent?.getBooleanExtra("test_battery_prompt", false) == true) {
            lifecycleScope.launch { editApp { it.copy(batteryAskedAt = 0L) } }
        }
        // Tests check that finding a site's feed works: logs what was found.
        intent?.getStringExtra("test_outlet")?.let { site ->
            lifecycleScope.launch {
                val p = Feeds.discover(site, Region.WORLD)
                android.util.Log.i("PulseTest", "outlet $site -> ${p?.name} ${p?.url}")
            }
        }
        // Asks the home screen to add the widget (also used by tests).
        if (intent?.getBooleanExtra("pin_widget", false) == true) {
            runCatching {
                android.appwidget.AppWidgetManager.getInstance(this)
                    .requestPinAppWidget(android.content.ComponentName(this, NewsWidgetReceiver::class.java), null, null)
            }
        }
    }
}

private enum class Screen { NEWS, SEARCH, SAVED, SETTINGS, READER, TRACKING, ACCOUNT, OUTLET, INBOX }

/** Keeps the alert and digest schedules in step with the settings, and asks once for notifications. */
@Composable
private fun Background(s: AppSettings, allowBatteryPrompt: Boolean) {
    val context = LocalContext.current
    LaunchedEffect(s.breaking) { if (s.breaking) Breaking.schedule(context) else Breaking.cancel(context) }
    LaunchedEffect(s.digest, s.digestTimes) { Digest.schedule(context, s) }
    LaunchedEffect(Unit) { Highlights.schedule(context) }
    LaunchedEffect(s.morning, s.morningTime) { Morning.schedule(context, s) }
    LaunchedEffect(s.offlineAuto, s.offlineTime) { Offline.schedule(context, s) }
    LaunchedEffect(s.saved.map { it.link }) {
        withContext(Dispatchers.IO) {
            TextCache.cleanup(context, s.saved)
            if (s.saved.any { !TextCache.has(context, it) }) Offline.saved(context)
        }
    }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(owner, s.breaking, s.breakingRegions, s.alertWords) {
        if (s.breaking) owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                if (Breaking.canNotify(context)) Breaking.checkNow(context)
                delay(180_000L)
            }
        }
    }
    var requesting by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        requesting = false
        if (it && s.breaking) Breaking.checkNow(context)
    }
    LaunchedEffect(s.wantsAlerts()) {
        if (!s.askedNotif && s.wantsAlerts()) {
            if (Build.VERSION.SDK_INT >= 33 && !Breaking.canNotify(context)) {
                requesting = true
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            context.editApp { it.copy(askedNotif = true) }
        }
    }
    if (allowBatteryPrompt && !requesting && (s.askedNotif || !s.wantsAlerts())) BatteryPrompt(s)
    LaunchedEffect(s.adBlock) {
        if (s.adBlock) AdBlock.schedule(context.applicationContext)
    }
    // Signed in: changes are saved to the account a few seconds after they're made.
    val user by Account.user.collectAsState()
    val learned by Interests.version.collectAsState()
    LaunchedEffect(Unit) { Account.refresh() }
    LaunchedEffect(user, s, learned) {
        if (user?.verified != true) return@LaunchedEffect
        kotlinx.coroutines.delay(8_000)
        runCatching { Account.sync(context) }
    }
}

/** Sign in with Google to keep settings on a new phone; sign out; delete the account. */
@Composable
private fun AccountPage(onGuest: () -> Unit, firstEntry: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by Account.user.collectAsState()
    val synced by Account.lastSync.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember(user) { mutableStateOf(false) }
    val failed = stringResource(R.string.account_failed)
    // Email sign-in shows the reason it failed, in plain words.
    fun runEmail(@Suppress("UNUSED_PARAMETER") creating: Boolean, block: suspend () -> Unit) {
        busy = true; note = null
        scope.launch {
            runCatching { block() }.onFailure { e -> note = context.getString(Account.reason(e)) }
            busy = false
        }
    }
    fun run(block: suspend () -> Unit) {
        busy = true; note = null
        scope.launch {
            runCatching { block() }.onFailure { e ->
                // Closing Google's account picker isn't an error worth showing.
                note = when (e) {
                    is androidx.credentials.exceptions.GetCredentialCancellationException -> null
                    is androidx.credentials.exceptions.NoCredentialException -> context.getString(R.string.google_no_account)
                    else -> failed
                }
            }
            busy = false
        }
    }
    val u = user
    if (firstEntry && u?.verified == true) {
        LaunchedEffect(busy) { if (!busy) onGuest() }
        androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    val pending by Account.registrationEmail.collectAsState()
    val link by Account.registrationLink.collectAsState()
    val finishing = pending != null && link != null
    fun guest() {
        if (u?.verified == false) Account.signOut()
        Account.leaveRegistration(context)
        onGuest()
    }
    if (u?.verified == false || (u == null && pending != null && !finishing)) {
        val address = u?.email ?: pending.orEmpty()
        VerificationCard(address, busy, note,
            legacy = u != null,
            onCheck = {
                if (u != null) run { if (!Account.checkVerified(context)) note = context.getString(R.string.verify_not_yet) }
                else {
                    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                    val pasted = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.trim().orEmpty()
                    if (!Account.receiveRegistration(pasted)) note = context.getString(R.string.link_invalid)
                    else note = null
                }
            },
            onResend = {
                run {
                    if (u != null) Account.resendVerification() else Account.sendRegistration(context, address)
                    note = context.getString(R.string.verify_sent, address)
                }
            }, onGuest = { guest() })
        return
    }
    if (u == null) {
        var emailOpen by rememberSaveable(finishing) { mutableStateOf(finishing) }
        var creating by rememberSaveable(finishing) { mutableStateOf(finishing) }
        var google by rememberSaveable(finishing) { mutableStateOf(false) }
        fun openGoogle() { note = null; google = true }
        if (google && !finishing) {
            fun back() { if (!busy) { google = false; note = null } }
            BackHandler { back() }
            TextButton(enabled = !busy, onClick = ::back) { Text(stringResource(R.string.account_methods)) }
            Text(stringResource(R.string.google_continue), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.google_first_signin), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
            AccountConfirmation(firstEntry, busy, canContinue = true, google = true) { agreement ->
                run { Account.signIn(context, agreement) }
            }
            if (busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
            note?.let { Hint(it) }
            return
        }
        if (!emailOpen) {
            PreferenceGroup {
                Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Wordmark()
                    Spacer(Modifier.height(24.dp))
                    GoogleButton(enabled = !busy, click = ::openGoogle)
                    OutlinedButton(enabled = !busy, onClick = { creating = false; emailOpen = true; note = null },
                        modifier = Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 52.dp)) {
                        Icon(painterResource(R.drawable.ic_mail_verify), null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.email_login))
                    }
                    TextButton(enabled = !busy, onClick = { creating = true; emailOpen = true; note = null },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.create_account), color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
            if (firstEntry) TextButton(onClick = { guest() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.entry_guest), style = MaterialTheme.typography.labelLarge)
            }
        }
        var name by remember { mutableStateOf("") }
        var email by remember(pending) { mutableStateOf(pending.orEmpty()) }
        var password by remember { mutableStateOf("") }
        var again by remember { mutableStateOf("") }
        BackHandler(emailOpen && !finishing) { emailOpen = false; note = null; password = ""; again = "" }
        // A short wait between attempts, so a button can't be used to flood sign-ups or reset emails.
        var waitUntil by remember { mutableStateOf(0L) }
        var now by remember { mutableStateOf(System.currentTimeMillis()) }
        LaunchedEffect(waitUntil) { while (System.currentTimeMillis() < waitUntil) { kotlinx.coroutines.delay(1000); now = System.currentTimeMillis() } }
        val waiting = now < waitUntil
        fun cooled(block: suspend () -> Unit) { waitUntil = System.currentTimeMillis() + 30_000; now = System.currentTimeMillis(); runEmail(creating, block) }
        // Password sign-in: five tries a minute without waiting, then only until the oldest try is a minute old.
        val signIns = remember { AttemptWindow() }
        // Only failed tries count, so a correct password never shows a wait.
        fun limited(block: suspend () -> Unit) {
            busy = true; note = null
            scope.launch {
                runCatching { block() }.onFailure { e ->
                    note = context.getString(Account.reason(e))
                    val t = System.currentTimeMillis()
                    signIns.record(t); now = t; waitUntil = t + signIns.waitFor(t)
                }
                busy = false
            }
        }
        if (emailOpen) {
            if (!finishing) TextButton(enabled = !busy, onClick = { emailOpen = false; note = null; password = ""; again = "" }) {
                Text(stringResource(R.string.account_methods))
            }
            PreferenceGroup {
                Text(stringResource(if (creating) R.string.create_account else R.string.email_login),
                    style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 10.dp))
                if (creating && !finishing) {
                    GoogleButton(enabled = !busy, click = ::openGoogle)
                    Text(stringResource(R.string.or_email), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp))
                }
                val emailKb = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Email)
                val pwKb = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password)
                val hidden = androidx.compose.ui.text.input.PasswordVisualTransformation()
                if (finishing) {
                    OutlinedTextField(shape = RoundedCornerShape(14.dp), value = name, onValueChange = { name = it.take(60) }, singleLine = true,
                        label = { Text(stringResource(R.string.name)) }, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(shape = RoundedCornerShape(14.dp), value = email, readOnly = finishing, onValueChange = { email = it.take(120) }, singleLine = true,
                    label = { Text(stringResource(R.string.email)) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), keyboardOptions = emailKb)
                if (!creating || finishing) OutlinedTextField(shape = RoundedCornerShape(14.dp), value = password, onValueChange = { password = it.take(128) }, singleLine = true,
                    label = { Text(stringResource(if (creating) R.string.password_new else R.string.password)) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp), visualTransformation = hidden, keyboardOptions = pwKb)
                if (finishing) {
                    OutlinedTextField(shape = RoundedCornerShape(14.dp), value = again, onValueChange = { again = it.take(128) }, singleLine = true,
                        label = { Text(stringResource(R.string.password_again)) },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp), visualTransformation = hidden, keyboardOptions = pwKb,
                        isError = again.isNotEmpty() && again != password)
                    val problem = when {
                        password.isNotEmpty() && !Account.strong(password) -> stringResource(R.string.err_weak_password)
                        again.isNotEmpty() && again != password -> stringResource(R.string.err_mismatch)
                        else -> null
                    }
                    problem?.let { Hint(it) }
                }
                Spacer(Modifier.height(14.dp))
            }
            val validEmail = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(email.trim())
            val ready = !busy && !waiting && validEmail && when {
                finishing -> name.isNotBlank() && Account.strong(password) && again == password
                creating -> true
                else -> password.isNotEmpty()
            }
            if (finishing) {
                Spacer(Modifier.height(12.dp))
                key(pending) {
                    AccountConfirmation(firstEntry, busy, ready, google = false) { agreement ->
                        run {
                            try { Account.finishRegistration(context, name, password, agreement) }
                            catch (_: com.google.firebase.auth.FirebaseAuthInvalidCredentialsException) {
                                note = context.getString(R.string.link_expired)
                            }
                        }
                    }
                }
            } else {
                if (creating) {
                    Spacer(Modifier.height(12.dp))
                    DocumentList(Legal.TERMS, Legal.NOTICE, Legal.PRIVACY)
                }
                Button(enabled = ready, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 52.dp), onClick = {
                    if (creating) cooled { Account.sendRegistration(context, email) }
                    else limited { Account.signInEmail(context, email, password) }
                }) { Text(stringResource(if (creating) R.string.send_link else R.string.sign_in)) }
            }
            if (waiting && !busy) {
                val seconds = ((waitUntil - now + 999) / 1000).toInt()
                Hint(androidx.compose.ui.res.pluralStringResource(R.plurals.wait_seconds, seconds, seconds))
            }
            if (!creating) TextButton(modifier = Modifier.fillMaxWidth(), enabled = validEmail && !busy && !waiting, onClick = {
                cooled { Account.resetPassword(email); note = context.getString(R.string.reset_sent, email.trim()) }
            }) { Text(stringResource(R.string.forgot_password)) }
            if (finishing) TextButton(enabled = !busy, onClick = { guest() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.guest_continue))
            } else TextButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = { creating = !creating; note = null; password = ""; again = "" }) {
                Text(stringResource(if (creating) R.string.have_account else R.string.no_account))
            }
        }
        if (busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
        note?.let { Hint(it) }
    } else {
        PreferenceGroup {
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Icon(painterResource(R.drawable.ic_person), null, Modifier.padding(12.dp).size(24.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(u.name.ifBlank { u.email }, style = MaterialTheme.typography.titleMedium)
                    if (u.name.isNotBlank() && u.name != u.email) Text(u.email, style = MaterialTheme.typography.bodyMedium)
                    if (synced > 0) {
                        val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(synced))
                        Hint(stringResource(R.string.last_synced, time))
                    }
                }
            }
            PreferenceDivider()
            TextButton(enabled = !busy, onClick = { Account.signOut() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.sign_out))
            }
        }
        if (busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
        note?.let { Hint(it) }
        if (Account.deletionPending(context)) Hint(stringResource(R.string.delete_pending))
        TextButton(enabled = !busy, onClick = { confirmDelete = true }, modifier = Modifier.padding(top = 12.dp).fillMaxWidth()) {
            Text(stringResource(R.string.delete_account), color = MaterialTheme.colorScheme.error)
        }
    }
    if (confirmDelete && u != null) {
        val needsPassword = remember(u) { Account.needsPassword() }
        var password by remember(u) { mutableStateOf("") }
        var proof by remember(u) { mutableStateOf<Account.DeletionProof?>(null) }
        var error by remember(u) { mutableStateOf(false) }
        var playError by remember(u) { mutableStateOf(false) }
        AppAlertDialog(
            onDismissRequest = { if (!busy) confirmDelete = false },
            title = { Text(stringResource(if (proof == null) R.string.verify_owner else R.string.delete_account)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(u.email, style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(when {
                        proof != null -> if (monetization == null) R.string.delete_without_plan else R.string.delete_account_text
                        needsPassword -> R.string.delete_password_info
                        else -> R.string.delete_google_info
                    }))
                    if (proof != null && monetization != null) {
                        OutlinedButton(enabled = !busy, onClick = { playError = !monetization.openSubscriptions(context) },
                            modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel_subscription)) }
                        if (playError) Hint(stringResource(R.string.manage_failed))
                    }
                    if (needsPassword && proof == null) OutlinedTextField(
                        value = password, onValueChange = { password = it.take(128) }, singleLine = true,
                        label = { Text(stringResource(R.string.current_password)) },
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    )
                    if (error) Text(stringResource(R.string.verify_owner_error), color = MaterialTheme.colorScheme.error)
                    if (busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val verified = proof
                if (verified == null) {
                    TextButton(enabled = !busy && (!needsPassword || password.isNotEmpty()), onClick = {
                        busy = true
                        error = false
                        scope.launch {
                            try {
                                proof = Account.verifyDeletion(context, password, u.email)
                            } catch (_: androidx.credentials.exceptions.GetCredentialCancellationException) {
                                // Remain at the verification step.
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                error = true
                            } finally {
                                password = ""
                                busy = false
                            }
                        }
                    }) { Text(stringResource(if (needsPassword) R.string.verify_owner else R.string.verify_google)) }
                } else {
                    TextButton(enabled = !busy, onClick = {
                        run {
                            try { Account.delete(context, verified) }
                            finally { confirmDelete = false }
                        }
                    }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/**
 * Asks on opening to let Gözet run in the background without battery limits, so the widget,
 * alerts and digests come on time. "Allow" opens Android's own dialog for exactly that.
 * Never shows once allowed; after "Not now" it waits 3 days.
 */
@Composable
private fun BatteryPrompt(s: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val power = remember { context.getSystemService(android.os.PowerManager::class.java) }
    var exempt by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) exempt = power.isIgnoringBatteryOptimizations(context.packageName)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    var dismissed by remember(s.batteryAskedAt) { mutableStateOf(false) }
    val due = s.batteryAskedAt == 0L
    if (exempt || dismissed || !due || !s.onboarded) return
    fun later() {
        dismissed = true
        scope.launch { context.editApp { it.copy(batteryAskedAt = System.currentTimeMillis()) } }
    }
    AppAlertDialog(
        onDismissRequest = { later() },
        title = { Text(stringResource(R.string.battery_prompt_title)) },
        text = { Text(stringResource(R.string.battery_prompt_text), Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            TextButton(onClick = {
                later()
                runCatching {
                    context.startActivity(
                        Distribution.batterySettings(context.packageName),
                    )
                }.onFailure {
                    // Some phones hide that dialog: open the battery settings list instead.
                    runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                }
            }) { Text(stringResource(R.string.battery_prompt_yes)) }
        },
        dismissButton = { TextButton(onClick = { later() }) { Text(stringResource(R.string.battery_prompt_no)) } },
    )
}

/** What a tap on a story, or its ⋮ menu, does. */
private class ArticleActions(
    val context: Context, val scope: CoroutineScope, val mode: OpenMode,
    val onRead: (Article, List<Article>, List<List<Article>>) -> Unit,
    val onOutlet: ((Article, String) -> Unit)?,
    /** The stories of the list this was opened from, so the reader can offer the next one. */
    val queue: List<List<Article>> = emptyList(),
    val feed: String = "",
    val onMuted: () -> Unit,
) {
    fun withQueue(q: List<List<Article>>, origin: String = "") =
        ArticleActions(context, scope, mode, onRead, onOutlet, q, origin, onMuted)
    fun canBrowse(a: Article) = !feed.startsWith("outlet|") && onOutlet != null && a.source.isNotBlank()
    fun browse(a: Article) { onOutlet?.invoke(a, feed) }

    /** [others] are the same story from other outlets, for the reader's free version. */
    fun open(a: Article, others: List<Article> = emptyList()) {
        Interests.record(context, a, Interests.Signal.OPEN)
        scope.launch { context.editApp { it.copy(read = it.read - a.link + a.link) } }
        if (mode == OpenMode.READER) onRead(a, others, queue) else openSite(a)
    }

    /** Always Pulse's reader, whatever the setting, e.g. from the browser's reading-mode button. */
    fun read(a: Article, others: List<Article> = emptyList()) {
        onRead(a, others, queue)
    }

    fun openSite(a: Article) {
        val uri = Uri.parse(a.link)
        if (!uri.isNewsPage()) return feedback(R.string.link_unavailable)
        runCatching {
            if (mode == OpenMode.BROWSER) context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            // Pulse's own browser (blocking ads when that's on), with a button for reading mode.
            else BrowserActivity.open(context, a.link, a)
        }.onFailure { feedback(R.string.link_unavailable) }
    }

    fun share(a: Article) {
        Interests.record(context, a, Interests.Signal.SHARE)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${a.title}\n${ArticleLinks.share(a.link)}")
        context.startActivity(Intent.createChooser(send, null))
    }

    private fun feedback(id: Int) = android.widget.Toast.makeText(context, id, android.widget.Toast.LENGTH_SHORT).show()

    fun toggleSave(a: Article) = scope.launch {
        var removed = false
        context.editApp { s ->
            removed = s.saved.any { it.link == a.link }
            if (removed) s.copy(saved = s.saved.filter { it.link != a.link })
            else { Interests.record(context, a, Interests.Signal.SAVE); s.copy(saved = listOf(a) + s.saved) }
        }
        feedback(if (removed) R.string.removed_notice else R.string.saved_notice)
    }

    fun mute(source: String) = scope.launch {
        context.editApp { it.copy(muted = (it.muted - source) + source) }
        onMuted()
    }

    fun dislike(a: Article, undo: Boolean) {
        Interests.rate(context, a, if (undo) null else Interests.Signal.DISLIKE)
        if (!undo) feedback(R.string.less_notice)
    }
}

internal val LocalShowPlans = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(s: AppSettings, opened: Article?, forceReader: Boolean = false, firstTour: Boolean, digestTarget: Long?, onOpened: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = androidx.activity.compose.LocalActivity.current
    // "screen" lets a link or a test open a page directly, e.g. settings.
    var screen by rememberSaveable {
        mutableStateOf(if (digestTarget != null) Screen.INBOX else
            Screen.entries.find { it.name.equals(activity?.intent?.getStringExtra("screen"), true) } ?: Screen.NEWS)
    }
    var inboxFocus by rememberSaveable { mutableStateOf<Long?>(null) }
    var settingsPage by rememberSaveable { mutableStateOf<String?>(null) }
    var showPlans by rememberSaveable { mutableStateOf(false) }
    val openPlans = remember { { showPlans = true } }
    if (monetization != null && showPlans && opened == null && digestTarget == null) {
        AppSheet(
            onDismissRequest = { showPlans = false },
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.ad_free_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { showPlans = false }) { Text(stringResource(R.string.done_legal)) }
                }
                monetization.Plans()
            }
        }
    }
    var tour by rememberSaveable { mutableStateOf(if (firstTour) TourStep.MENU else null) }
    LaunchedEffect(screen, opened) { if (screen != Screen.NEWS || opened != null) tour = null }
    var topicId by rememberSaveable { mutableStateOf(s.topics.firstOrNull() ?: "TOP") }
    var replay by rememberSaveable { mutableStateOf(false) }
    if (replay && opened == null && digestTarget == null) {
        BackHandler { replay = false }
        WelcomeScreen(s) {
            topicId = s.topics.firstOrNull() ?: "TOP"
            screen = Screen.NEWS
            tour = TourStep.MENU
            replay = false
        }
        return
    }
    // Bana özel always heads the menu.
    val topics = (listOf(ForYou.ID) + s.topics.filter { it != ForYou.ID }).mapNotNull { topicOf(it) }
    val topic = topics.find { it.id == topicId } ?: topics.first()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val registrationLink by Account.registrationLink.collectAsState()
    LaunchedEffect(registrationLink) {
        if (registrationLink != null) {
            showPlans = false
            drawer.snapTo(DrawerValue.Closed)
            screen = Screen.ACCOUNT
        }
    }
    var reading by remember { mutableStateOf<Article?>(null) }
    var readingOthers by remember { mutableStateOf(emptyList<Article>()) }
    var readingQueue by remember { mutableStateOf(emptyList<List<Article>>()) }
    // Stories that came out after the app was last left are marked new for this visit.
    val since = s.lastSeen
    newSince = since
    var backTo by rememberSaveable { mutableStateOf(Screen.NEWS) }
    var outlet by rememberSaveable { mutableStateOf<Outlet?>(null) }
    var outletBack by rememberSaveable { mutableStateOf(Screen.NEWS) }
    fun leaveOutlet() { screen = outletBack }
    val muteHost = remember { androidx.compose.material3.SnackbarHostState() }
    val actions = remember(s.openMode, s.home) {
        ArticleActions(context, scope, s.openMode, onRead = { a, others, queue ->
            reading = a; readingOthers = others; readingQueue = queue
            if (screen != Screen.READER) backTo = screen
            screen = Screen.READER
        }, onOutlet = { article, feed ->
            outlet = article.outlet(feed, s.home)
            outletBack = screen
            screen = Screen.OUTLET
        }, onMuted = {
            scope.launch {
                muteHost.currentSnackbarData?.dismiss()
                if (muteHost.showSnackbar(context.getString(R.string.muted_notice),
                        context.getString(R.string.settings), duration = androidx.compose.material3.SnackbarDuration.Long)
                    == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                    settingsPage = "OUTLETS"
                    screen = Screen.SETTINGS
                }
            }
        })
    }

    LaunchedEffect(opened, forceReader, digestTarget) {
        if (opened != null || digestTarget != null) { showPlans = false; replay = false; drawer.snapTo(DrawerValue.Closed) }
        if (digestTarget != null) {
            tour = null
            inboxFocus = digestTarget
            screen = Screen.INBOX
            onOpened()
            return@LaunchedEffect
        }
        val first = opened
        if (first != null && !forceReader && s.openMode != OpenMode.READER) {
            // From the widget or an alert, the story opens the way the user chose.
            actions.openSite(first)
            onOpened()
            return@LaunchedEffect
        }
        opened?.let { a ->
            // Show the story first: clearing it restarts this effect.
            reading = a; readingOthers = emptyList(); readingQueue = emptyList(); backTo = Screen.NEWS; screen = Screen.READER
            scope.launch { context.editApp { it.copy(read = it.read - a.link + a.link) } }
            onOpened()
        }
    }

    Distribution.Startup(s, screen == Screen.NEWS && opened == null && digestTarget == null && tour == null && !showPlans && drawer.isClosed)
    if (BuildConfig.DEBUG && NoticePreview.state.value != null) NoticePreview.Show(Modifier.navigationBarsPadding().padding(bottom = 80.dp))

    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(screen != Screen.NEWS && !drawer.isOpen) {
        screen = when (screen) { Screen.READER -> backTo; Screen.OUTLET -> outletBack; else -> Screen.NEWS }
    }

    fun go(to: Screen) { screen = to; scope.launch { drawer.close() } }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.topics), Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                        IconButton(onClick = { settingsPage = "TOPICS"; go(Screen.SETTINGS) }) {
                            Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.edit_categories),
                                modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.secondary)
                        }
                    }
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
                        label = { Text(stringResource(R.string.tracking)) },
                        icon = { Icon(painterResource(R.drawable.ic_notification), null) },
                        selected = screen == Screen.TRACKING,
                        onClick = { go(Screen.TRACKING) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    if (Morning.SHOWN) NavigationDrawerItem(
                        label = { Text(stringResource(R.string.morning)) },
                        icon = { Icon(painterResource(R.drawable.ic_listen), null) },
                        selected = false,
                        onClick = {
                            (context as? MainActivity)?.playMorningPublic()
                            scope.launch { drawer.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    val currentUser by Account.user.collectAsState()
                    val who = currentUser?.takeIf { it.verified }
                    NavigationDrawerItem(
                        label = { Text(who?.email?.ifBlank { null } ?: stringResource(R.string.sign_in_menu)) },
                        icon = { Text((who?.email?.take(1)?.uppercase() ?: "○"), style = MaterialTheme.typography.titleLarge) },
                        selected = screen == Screen.ACCOUNT,
                        onClick = { go(Screen.ACCOUNT) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        },
    ) {
        val openMenu = { scope.launch { drawer.open() }; Unit }
        val playing by remember {
            Briefing.state.map { it != null }.distinctUntilChanged()
        }.collectAsState(initial = Briefing.state.value != null)
        val bottom = screen == Screen.NEWS || screen == Screen.SAVED || screen == Screen.SETTINGS
        val steps = remember(topic.id, s.personalize) { tourSteps(topic.id, s.personalize) }
        val spot = remember(tour, screen, steps) {
            val active = tour
            if (active == null || screen != Screen.NEWS) null
            else {
                // The user can switch to a feed without country tabs or disable personalisation.
                val step = steps.first { it.ordinal >= active.ordinal }
                TourSpotlight(step, steps) { tour = steps.getOrNull(steps.indexOf(step) + 1) }
            }
        }
        var menuTried by remember { mutableStateOf(false) }
        LaunchedEffect(drawer.isOpen, tour) {
            if (tour == TourStep.MENU && drawer.isOpen) menuTried = true
            if (menuTried && !drawer.isOpen) {
                menuTried = false
                if (tour == TourStep.MENU) spot?.advance?.invoke()
            }
        }
        val adScreen = screen != Screen.SETTINGS && screen != Screen.ACCOUNT && screen != Screen.INBOX
        androidx.compose.runtime.CompositionLocalProvider(
            *listOfNotNull(LocalTour provides spot, LocalShowPlans provides openPlans,
                monetization?.provideAds(active = adScreen)).toTypedArray(),
        ) {
        Column(Modifier.fillMaxSize().imePadding().spotlight(spot)) {
            val destinations = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            Box(Modifier.weight(1f).pageEntrance(screen).then(if (playing || bottom) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)) {
                destinations.SaveableStateProvider(screen.name) {
                    when (screen) {
                        Screen.NEWS -> NewsScreen(s, topic, actions, openMenu, onInbox = { screen = Screen.INBOX })
                        Screen.INBOX -> NotificationInbox(
                            personalize = s.personalize, showImages = s.showImages, focus = inboxFocus,
                            onFocused = { inboxFocus = null }, onOpen = { actions.open(it) }, onBack = { screen = Screen.NEWS },
                        )
                        Screen.SEARCH -> SearchScreen(s, actions) { screen = Screen.NEWS }
                        Screen.SAVED -> SavedScreen(s, actions) { screen = Screen.NEWS }
                        Screen.SETTINGS -> AppSettingsScreen(
                            s, settingsPage, onPageChange = { settingsPage = it },
                            onTour = { replay = true }, onBack = { screen = Screen.NEWS },
                        )
                        Screen.TRACKING -> TrackingScreen(s, actions) { screen = Screen.NEWS }
                        Screen.ACCOUNT -> AccountScreen { screen = Screen.NEWS }
                        Screen.OUTLET -> {
                            val target = outlet
                            if (target == null) LaunchedEffect(Unit) { screen = Screen.NEWS }
                            else OutletScreen(target, s, actions, ::leaveOutlet)
                        }
                        Screen.READER -> {
                            val a = reading
                            if (a == null) screen = Screen.NEWS
                            else key(a.link) {
                                val at = readingQueue.indexOfFirst { st -> st.any { it.link == a.link } }
                                val read = s.read.toHashSet()
                                // Next story in the same list, skipping ones already read.
                                // Next unread story of the same kind (no showbiz after a tech story), else the next unread one.
                                val kind = Classify.of(a)
                                val rest = if (at < 0) emptyList() else readingQueue.drop(at + 1)
                                val next = rest.firstOrNull { it.first().link !in read && Classify.of(it.first()) == kind }
                                    ?: rest.firstOrNull { it.first().link !in read } ?: rest.firstOrNull()
                                ReaderAppearance(s.readerTheme) {
                                    ReaderScreen(
                                        a, readingOthers, s, saved = s.saved.any { it.link == a.link },
                                        onBack = { screen = backTo }, onOpenSite = actions::openSite,
                                        onShare = actions::share, onSave = { actions.toggleSave(it) },
                                        next = next?.first(),
                                        onNext = { next?.let { st -> actions.withQueue(readingQueue).open(st.first(), st.drop(1)) } },
                                    )
                                }
                            }
                        }
                    }
                }
                androidx.compose.material3.SnackbarHost(muteHost, Modifier.align(Alignment.BottomCenter)) { data ->
                    QuietNotice(data.visuals.message, stringResource(R.string.settings), onAction = { data.performAction() })
                }
            }
            if (spot != null) FeedGuide(spot, drawer.isOpen) { tour = it }
            NowPlayingBar(if (bottom) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)
            if (bottom) {
                // Keep all four destination names readable at narrow widths and large font scales.
                val width = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
                val navSize = with(androidx.compose.ui.platform.LocalDensity.current) {
                    minOf(12.sp.toDp(), ((width / 4f - 16f) / 4.15f).coerceAtLeast(13f).dp).toSp()
                }
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    listOf(
                        Triple(Screen.NEWS, R.drawable.ic_feed, R.string.nav_news),
                        Triple(Screen.SEARCH, R.drawable.ic_search, R.string.search),
                        Triple(Screen.SAVED, R.drawable.ic_save, R.string.nav_saved),
                        Triple(Screen.SETTINGS, R.drawable.ic_settings, R.string.settings),
                    ).forEach { (target, icon, label) ->
                        NavigationBarItem(
                            modifier = Modifier.tourFocus(if (target == Screen.SAVED) TourStep.LIBRARY else null),
                            selected = screen == target,
                            onClick = {
                                if (target == Screen.SETTINGS && screen == target) settingsPage = null
                                screen = target
                            },
                            icon = { Icon(painterResource(icon), null) },
                            label = { Text(stringResource(label), fontSize = navSize, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
}

@Composable
private fun SortMenu(current: SortMode, search: Boolean = false, onSelect: (SortMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_sort), stringResource(R.string.sort),
                tint = if (current == SortMode.TOP) androidx.compose.material3.LocalContentColor.current else MaterialTheme.colorScheme.secondary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SortMode.entries.forEach { mode ->
                DropdownMenuItem(
                    leadingIcon = { Text(if (mode == current) "✓" else "", color = MaterialTheme.colorScheme.secondary) },
                    text = {
                        val label = if (search && mode == SortMode.TOP) R.string.sort_relevant else mode.labelRes
                        Text(stringResource(label))
                    },
                    onClick = { open = false; onSelect(mode) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun NewsScreen(
    s: AppSettings, topic: Topic, actions: ArticleActions, onMenu: () -> Unit, onInbox: () -> Unit,
    banner: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val tabs = s.tabs()
    // The page count follows the settings when countries are added or removed.
    val tabCount = androidx.compose.runtime.rememberUpdatedState(tabs.size)
    val pager = rememberPagerState(pageCount = { tabCount.value })
    var returnToCountry by remember { mutableStateOf<Region?>(null) }
    LaunchedEffect(tabs) {
        returnToCountry?.let { region ->
            pager.scrollToPage(tabs.indexOf(region).coerceAtLeast(0))
            returnToCountry = null
        }
    }
    val scope = rememberCoroutineScope()
    val personal = topic.id == ForYou.ID
    @Composable fun FeedSort() {
        SortMenu(s.sort) { mode ->
            scope.launch { context.editApp { it.copy(sort = mode) } }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                expandedHeight = if (personal) 96.dp else 64.dp,
                title = {
                    Column(Modifier.clickable(onClick = onMenu)) {
                        Text(topicName(topic))
                        val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                        val date = java.time.LocalDate.now()
                        val today = remember(locale, date) {
                            date.format(
                                java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL)
                                    .withLocale(locale),
                            )
                        }
                        Text(today, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(modifier = Modifier.tourFocus(TourStep.MENU), onClick = onMenu) { Icon(painterResource(R.drawable.ic_menu), stringResource(R.string.menu)) }
                },
                actions = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = onInbox) {
                            Icon(painterResource(R.drawable.ic_bell), stringResource(R.string.notifications))
                        }
                        // Personal has no country row. Keep both actions in the header.
                        if (personal) FeedSort()
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            banner()
            if (!personal) {
                // Match the trailing inset of TopAppBar. Only the country chips scroll.
                Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (topic.id == WORLD_TOPIC) {
                        Box(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)) {
                            SwitchRow(stringResource(R.string.world_international), s.international) { selected ->
                                scope.launch {
                                    context.editApp { it.copy(international = selected) }
                                    Refresh.now(context)
                                }
                            }
                        }
                    } else {
                        val current = pager.currentPage.coerceIn(0, tabs.lastIndex)
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            tabs.forEachIndexed { i, r ->
                                val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                                LaunchedEffect(current) { if (i == current) bring.bringIntoView() }
                                FilterChip(selected = i == current, onClick = { scope.launch { pager.animateScrollToPage(i) } },
                                    modifier = Modifier.padding(horizontal = 3.dp).bringIntoViewRequester(bring),
                                    leadingIcon = { CountryMark(r) }, label = { Text(regionName(r)) })
                            }
                            val countryTour = LocalTour.current?.takeIf { it.step == TourStep.COUNTRY }
                            var adding by remember { mutableStateOf(false) }
                            fun closeCountries() { adding = false; countryTour?.advance?.invoke() }
                            IconButton(modifier = Modifier.tourFocus(TourStep.COUNTRY), onClick = { adding = true }) {
                                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_country))
                            }
                            if (adding) FeedCountriesDialog(tabs, onDismiss = ::closeCountries) { selected ->
                                closeCountries()
                                if (selected != tabs) {
                                    returnToCountry = tabs[current]
                                    scope.launch { context.editApp { it.withFeedCountries(selected) } }
                                }
                            }
                        }
                    }
                    FeedSort()
                }
            }
            if (topic.id == WORLD_TOPIC) {
                val edition = worldKey(s)
                key(edition) {
                    FeedView(edition, s, actions, warmFrom = s.home) { show ->
                        Feeds.fetchTopic(Region.TURKIYE, topic, s.international, preview = show)
                    }
                }
                return@Column
            }
            if (personal) {
                FeedView(personalKey(s), s, actions, warmFrom = s.home) { show ->
                    ForYou.build(context, s, show)
                }
                return@Column
            }
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 0) { page ->
                val r = tabs[page.coerceIn(0, tabs.lastIndex)]
                FeedView(feedKey(topic.id, r, tabs), s, actions,
                    warmFrom = r.takeIf { page == pager.currentPage && !pager.isScrollInProgress }) { show ->
                    if (topic.id == "TOP") Feeds.topWithOutlets(r, show) else Feeds.fetchTopic(r, topic, preview = show)
                }
            }
        }
    }
}

/** Last loaded lists, in memory and on disk so the app opens with news even offline. */
private object NewsCache {
    // Only the latest tabs stay resident. Search and tracking results never go to disk.
    val map: MutableMap<String, Pair<Long, List<Article>>> =
        object : LinkedHashMap<String, Pair<Long, List<Article>>>(16, .75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, List<Article>>>) = size > 16
        }

    private fun persistent(key: String) = !key.startsWith("search|") && !key.startsWith("track|")

    private fun file(context: Context, key: String) =
        java.io.File(context.cacheDir, "feeds").apply { mkdirs() }.resolve(
            (if (key.startsWith("TURKIYE|s:")) "category-v2-" else "source-") + key.hashCode() + ".txt"
        )

    fun expirePersonal(context: Context, settings: AppSettings) {
        val key = personalKey(settings)
        map[key]?.let { map[key] = 0L to it.second }
        val cacheFile = file(context, key)
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            runCatching { cacheFile.setLastModified(0L) }
        }
    }

    fun fresh(at: Long) = System.currentTimeMillis() - at in 0L until 180_000L

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val preloadDispatcher = Dispatchers.Default.limitedParallelism(1)

    suspend fun warm(context: Context, settings: AppSettings, visible: String, current: Region) {
        val queue = upcomingFeeds(settings, visible, current)
        // The memory LRU is main-thread confined. Check disk timestamps without decoding
        // entire lists, and don't evict a screen the reader might be returning to.
        warmSequentially(queue, fresh = { key ->
            val at = map[key]?.first ?: withContext(Dispatchers.IO) { file(context, key).lastModified() }
            fresh(at)
        }) { feed ->
            val list = withContext(preloadDispatcher) {
                feed.fetch(context, settings).map { if (it.content.isEmpty()) it else it.copy(content = "") }
            }
            kotlin.coroutines.coroutineContext.ensureActive()
            if (list.isNotEmpty()) {
                save(context, feed.key, list, background = true)
                if (BuildConfig.DEBUG) android.util.Log.i("PulseTest", "preloaded count=" + list.size)
            }
        }
    }

    suspend fun load(context: Context, key: String): Pair<Long, List<Article>>? {
        map[key]?.let { return it }
        if (!persistent(key)) return null
        val disk = withContext(Dispatchers.IO) {
            runCatching {
                val f = file(context, key)
                if (!f.exists()) null else f.lastModified() to decode(f.readText())
            }.getOrNull()
        }
        return map[key] ?: disk?.also { map[key] = it }
    }

    suspend fun save(context: Context, key: String, list: List<Article>, background: Boolean = false) {
        if (!background || key in map || map.size < 16) map[key] = System.currentTimeMillis() to list
        if (!persistent(key)) return
        withContext(Dispatchers.IO) {
            runCatching {
                val target = file(context, key)
                target.writeText(encode(list))
                target.parentFile?.listFiles()?.filter { it.isFile && it.extension == "txt" }
                    ?.sortedByDescending { it.lastModified() }?.drop(32)?.forEach { it.delete() }
            }
        }
    }
}

/** Loads a list, keeps it for 3 minutes, and refreshes on pull and whenever the app comes back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedView(
    key: String, s: AppSettings, actions: ArticleActions,
    sort: SortMode = s.sort,
    warmFrom: Region? = null,
    /** Followed words: switched-off categories don't hide these stories. */
    followed: Boolean = false,
    /** Loads the list; may show a first part early through its argument. */
    fetch: suspend (show: (List<Article>) -> Unit) -> List<Article>,
) {
    val context = LocalContext.current
    val passes: (Article) -> Boolean = if (followed) s::allows else s::shows
    var articles by remember(key) { mutableStateOf(NewsCache.map[key]?.second) }
    var loading by remember(key) { mutableStateOf(false) }
    var populated by remember(key) { mutableStateOf(false) }
    var failed by remember(key) { mutableStateOf(false) }
    var force by remember(key) { mutableStateOf(false) }
    var reload by remember(key) { mutableIntStateOf(0) }

    // Coming back to the app checks again, so the list is never older than a few minutes.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner, key) {
        // addObserver synchronously replays ON_RESUME. Do not restart a cold fetch.
        var paused = false
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) paused = true
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME && paused) {
                paused = false
                if (!loading) reload++
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(key, reload) {
        val cached = NewsCache.load(context, key)
        if (articles == null && cached != null) articles = cached.second
        if (!force && cached != null && NewsCache.fresh(cached.first)) {
            loading = false
            failed = false
            return@LaunchedEffect
        }
        val manual = force
        force = false
        populated = false
        loading = true; failed = false
        val previous = articles
        var needsPreview = previous.isNullOrEmpty() || withContext(Dispatchers.Default) { previous.none(passes) }
        val cold = needsPreview
        val started = android.os.SystemClock.elapsedRealtime()
        fun showPartial(list: List<Article>, stage: String) {
            if (BuildConfig.DEBUG) android.util.Log.i("PulseTest",
                "feed $stage afterMs=" + (android.os.SystemClock.elapsedRealtime() - started) + " count=" + list.size)
            needsPreview = false
            articles = list
            // A partial list should never start the freshness timer or replace a full disk entry.
            if (cold) NewsCache.map[key] = 0L to list
        }
        val preview = FeedPreview(first = { early ->
            if (needsPreview && early.any(passes)) showPartial(early, "first")
        }, update = { ranked ->
            val usable = withContext(Dispatchers.Default) { ranked.count(passes) }
            if (usable >= 5 || (needsPreview && usable > 0)) {
                showPartial(ranked, "combined")
                populated = usable >= 5
            }
        })
        runCatching {
            if (manual) withContext(ManualRefresh) { fetch(preview) }
            else if (cold && key.substringAfter('|').substringBefore('|') == "TOP") {
                retryColdTop({ articles.isNullOrEmpty() }) { fetch(preview) }
            } else fetch(preview)
        }
            .onSuccess {
                if (it.isEmpty() && !articles.isNullOrEmpty() && !key.startsWith("search|")) failed = true
                else {
                    if (BuildConfig.DEBUG) android.util.Log.i("PulseTest",
                        "feed complete afterMs=" + (android.os.SystemClock.elapsedRealtime() - started) + " count=" + it.size)
                    articles = it
                    NewsCache.save(context, key, it)
                }
            }
            .onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                failed = true
            }
        loading = false
    }

    // Keep the current results visible while classifying new headlines off the UI thread.
    val snapshot = articles
    val filtered by androidx.compose.runtime.key(key, s.topics, s.muted, s.mutedWords) {
        produceState<List<Article>?>(null, snapshot) {
            value = snapshot?.let { withContext(Dispatchers.Default) { it.filter(passes) } }
        }
    }
    val list = filtered
    // Only the visible news screen may schedule preloading. A new selection, manual
    // refresh or pause cancels the queue. Searches and outlet pages never start one.
    if (warmFrom != null && !force && (list?.isNotEmpty() == true || failed || (list != null && !loading))) {
        LaunchedEffect(owner, key, warmFrom, personalKey(s), reload) {
            owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                delay(450)
                NewsCache.warm(context, s, key, warmFrom)
            }
        }
    }
    val pull = rememberPullToRefreshState()
    var status by remember(key) { mutableStateOf(false) }
    val dragging by remember(pull) { derivedStateOf { !pull.isAnimating && pull.distanceFraction > 0.01f } }
    var startedRefresh by remember(key) { mutableStateOf(0L) }
    // Even a cache hit can finish in one frame. Always retire a manual indicator.
    LaunchedEffect(key, loading, populated, force, reload) {
        if (force) return@LaunchedEffect
        val busy = loading && !populated
        if (busy && !status) delay(240)
        if (!busy && status) delay((420L - (android.os.SystemClock.elapsedRealtime() - startedRefresh)).coerceAtLeast(100L))
        status = busy
    }
    // Keep the ring through the threshold snap. Suppress the tail of a completed refresh.
    var pulled by remember(key) { mutableStateOf(false) }
    LaunchedEffect(dragging, status) {
        if (status) pulled = false else if (dragging) pulled = true
    }
    val displaced by remember(pull) { derivedStateOf { pull.distanceFraction > 0.01f } }
    val visible = status || (!loading && (dragging || pulled && displaced))
    val space by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (status && !list.isNullOrEmpty()) 1f else 0f,
        animationSpec = tween(180), label = "refreshSpace")
    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(
            state = pull,
            isRefreshing = status,
            indicator = {
                AnimatedVisibility(
                    visible = visible,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp),
                    enter = fadeIn(tween(100)), exit = fadeOut(tween(150)),
                ) {
                    var busy by remember { mutableStateOf(status) }
                    if (visible) androidx.compose.runtime.SideEffect { busy = status }
                    Surface(
                        modifier = Modifier.graphicsLayer {
                            val fraction = if (busy || status) 1f else pull.distanceFraction.coerceIn(0f, 1f)
                            translationY = -24.dp.toPx() * (1f - fraction)
                            alpha = (fraction * 2f).coerceAtMost(1f)
                            scaleX = 0.85f + fraction * 0.15f
                            scaleY = scaleX
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = 2.dp,
                    ) {
                        Row(Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val ring = Modifier.size(15.dp)
                            val accent = MaterialTheme.colorScheme.secondary
                            if (busy) {
                                CircularProgressIndicator(modifier = ring, strokeWidth = 2.dp, color = accent)
                            } else {
                                CircularProgressIndicator(progress = { pull.distanceFraction.coerceIn(0f, 1f) },
                                    modifier = ring, strokeWidth = 2.dp, color = accent)
                            }
                            AnimatedVisibility(visible = busy, enter = fadeIn(tween(160)) + androidx.compose.animation.expandHorizontally(tween(200)),
                                exit = fadeOut(tween(100))) {
                                Text(stringResource(if (list.isNullOrEmpty()) R.string.loading else R.string.refreshing_news),
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            },
            onRefresh = {
                if (!loading || populated) {
                    startedRefresh = android.os.SystemClock.elapsedRealtime()
                    status = true
                    force = true
                    reload++
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                list.isNullOrEmpty() && !failed && (loading || list == null) -> Unit
                list.isNullOrEmpty() -> {
                    val message = when {
                        failed -> R.string.load_failed
                        key.startsWith("search|") -> R.string.search_empty
                        key.startsWith("track|") -> R.string.no_matches
                        key.startsWith("outlet|") -> R.string.no_outlet_news
                        key.startsWith(ForYou.ID + "|") -> R.string.no_personal
                        else -> R.string.no_news
                    }
                    EmptyFeed(message, R.string.try_again) { force = true; reload++ }
                }
                else -> Column(Modifier.graphicsLayer {
                    translationY = (24.dp.toPx() + 16.sp.toPx()) * maxOf(space, pull.distanceFraction.coerceIn(0f, 1f))
                }) {
                    if (failed) TextButton(onClick = { force = true; reload++ }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.stale_news))
                    }
                    ArticleList(list, s, actions, feed = key, sort = sort)
                }
            }
        }
    }
}

@Composable
private fun ArticleList(
    list: List<Article>, s: AppSettings, actions: ArticleActions, featureFirst: Boolean = true,
    sort: SortMode = s.sort, feed: String = "",
) {
    val read = remember(s.read) { s.read.toHashSet() }
    val saved = remember(s.saved) { s.saved.map { it.link }.toHashSet() }
    // One card per story: the same story from several outlets is folded under the first.
    // Grouping runs off the main thread so long lists scroll smoothly.
    val context = LocalContext.current
    val singleOutlet = feed.startsWith("outlet|")
    val learn = !singleOutlet && s.personalize && featureFirst && sort == SortMode.TOP && !feed.startsWith("search|")
    val learned = if (learn) Interests.version.collectAsState().value else 0
    // Group once per batch. A bookmark, a preference score or a new sort order
    // must not tokenize and cluster hundreds of headlines again.
    val grouped by produceState<List<List<Article>>?>(null, list, singleOutlet) {
        value = withContext(Dispatchers.Default) {
            val unique = list.distinctBy { it.link }
            if (singleOutlet) unique.map { listOf(it) } else Breaking.cluster(unique, keepAll = true)
        }
    }
    val groups = grouped
    val split by produceState<Pair<List<List<Article>>, List<List<Article>>>?>(
        null, groups, sort, learned, learn,
    ) {
        if (groups != null) value = withContext(Dispatchers.Default) {
            val sorted = sort.orderStories(groups)
            if (!learn) sorted to emptyList()
            else {
                Interests.load(context)
                sorted.partition { st -> Interests.score(st.first()) > -2.5f ||
                    (st.size >= 4 && st.map { it.source }.distinct().size >= 4) }
            }
        }
    }
    val current = split ?: return
    // A later ranking can move the keyed first story below the viewport.
    // Keep the same target for both the bookmark and heart steps.
    val guiding = LocalTour.current?.step.let { it == TourStep.SAVE || it == TourStep.LIKE }
    val (stories, quiet) = if (guiding) remember(feed) { current } else current
    val agenda = feed.substringBefore('|') in Region.entries.map { it.name } && feed.substringAfter('|').substringBefore('|') == "TOP" && sort == SortMode.TOP
    val updates = remember(stories, newSince) {
        if (newSince <= 0) 0 else stories.count { st -> st.any { it.time > newSince } }
    }
    val highlights = if (agenda) minOf(5, stories.size) else 0
    var showQuiet by remember(list) { mutableStateOf(false) }
    val listActions = remember(actions, stories, quiet, feed) { actions.withQueue(stories + quiet, feed) }
    val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
    var lastSort by remember { mutableStateOf(sort) }
    LaunchedEffect(sort, guiding) {
        if (guiding || lastSort != sort) scroll.scrollToItem(0)
        lastSort = sort
    }
    LazyColumn(Modifier.fillMaxSize(), state = scroll) {
        if (agenda && updates > 0) item {
            Text(stringResource(R.string.since_visit, updates), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(start = 16.dp, top = 10.dp))
        }
        itemsIndexed(stories, key = { _, group -> group.first().link },
            contentType = { index, _ -> if (hasFeedAd(index)) "withAd" else "story" }) { i, story ->
            val a = story.first()
            ArticleRow(a, featureFirst && i == 0, a.link in read, a.link in saved, listActions, s.personalize,
                remember(story) { story.drop(1) }, s.showImages, s.density,
                guide = i == 0, allowHeadline = s.aiSummary && feed.startsWith("TURKIYE|") && i < 5)
            if (i + 1 == highlights && stories.size > highlights) {
                Text(stringResource(R.string.more_today), style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.fillMaxWidth().padding(16.dp))
            }
            if (hasFeedAd(i)) monetization?.FeedAd()
        }
        if (quiet.isNotEmpty()) {
            item {
                Text(
                    stringResource(if (showQuiet) R.string.less_relevant_hide else R.string.less_relevant_show, quiet.size),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.fillMaxWidth().clickable { showQuiet = !showQuiet }.padding(16.dp),
                )
            }
            if (showQuiet) itemsIndexed(quiet, key = { _, group -> group.first().link }) { _, story ->
                val a = story.first()
                Box(Modifier.alpha(0.7f)) {
                    ArticleRow(a, false, a.link in read, a.link in saved, listActions, s.personalize, remember(story) { story.drop(1) }, s.showImages, s.density)
                }
            }
        }
    }
}

/** Set once per visit by the app screen: stories newer than this are new to the reader. */
private var newSince = 0L

@Composable
internal fun OutletLogo(article: Article, showImages: Boolean) {
    if (article.source.isBlank()) return
    val icon = remember(article.site, article.link, showImages) {
        if (showImages) article.icon else ""
    }
    var failed by remember(icon) { mutableStateOf(false) }
    Box(Modifier.padding(end = 5.dp).size(16.dp).clip(RoundedCornerShape(4.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (icon.isNotEmpty() && !failed) {
            AsyncImage(model = icon, contentDescription = null, modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit, onError = { failed = true })
        } else {
            Text(article.source.trim().take(1), Modifier.clearAndSetSemantics { },
                fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ArticleRow(
    a: Article, featured: Boolean, read: Boolean, saved: Boolean, actions: ArticleActions, personalize: Boolean,
    others: List<Article> = emptyList(),
    showImages: Boolean = true,
    densityMode: Int = 1,
    guide: Boolean = false,
    allowHeadline: Boolean = false,
) = Column(Modifier.fillMaxWidth()) {
    var expanded by remember(a.link) { mutableStateOf(false) }
    var original by remember(a.link, a.title) { mutableStateOf(false) }
    val context = LocalContext.current
    val selected = if (allowHeadline && remember(a.title) { Gundem.vague(a.title) }) {
        produceState<String?>(null, a.link, a.title) {
            delay(900)
            value = try { Editorial.headline(context, a) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { null }
        }.value
    } else null
    val compact = densityMode == 2
    var fullTitle by remember(a.link) { mutableStateOf(false) }
    var clipped by remember(a.link) { mutableStateOf(false) }
    val image = if (showImages && !compact)
        a.image.takeIf { it.isNotBlank() } ?: others.firstOrNull { it.image.isNotBlank() }?.image else null
    Box(
        Modifier.fillMaxWidth().clickable { actions.open(a, others) }
            .padding(start = 16.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = if (compact) 6.dp else 10.dp)
            .heightIn(min = 96.dp).padding(end = 48.dp)) {
            val title = if (original) a.title else selected?.takeIf { allowHeadline } ?: a.title
            val line = if (compact) 20 else 23
            val titleHeight = with(androidx.compose.ui.platform.LocalDensity.current) { (4 * line).sp.toDp() }
            Row(Modifier.fillMaxWidth().heightIn(min = titleHeight), verticalAlignment = Alignment.CenterVertically) {
                Text(title, modifier = Modifier.weight(1f),
                    fontSize = (if (compact) 15 else 17).sp, lineHeight = line.sp,
                    fontWeight = when {
                        read -> FontWeight.Normal
                        featured -> FontWeight.Bold
                        else -> FontWeight.SemiBold
                    },
                    maxLines = if (fullTitle) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (!fullTitle) clipped = it.hasVisualOverflow },
                    color = if (read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                if (image != null && supportsStoryThumbnail()) {
                    AsyncImage(
                        model = image, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.padding(start = 12.dp).size(width = 78.dp, height = 66.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
            }
            val updated = others.any { it.time > newSince && it.time > a.time && it.source != a.source } &&
                newSince > 0 && a.time in 1..newSince
            val updateText = if (updated) stringResource(R.string.coverage_update) else ""
            val browse = actions.canBrowse(a)
            val meta = remember(a.source, a.time, updateText, System.currentTimeMillis() / 60_000, androidx.compose.ui.platform.LocalConfiguration.current.locales) {
                listOf(a.source, timeAgo(a.time), updateText).filter { it.isNotBlank() }.joinToString(" · ")
            }
            val sources = remember(others, a.source) {
                others.map { it.source }.filter { it.isNotBlank() && it != a.source }.distinct()
            }
            Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 34.dp else 38.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (!read && newSince > 0 && a.time > newSince) {
                    Box(Modifier.padding(end = 6.dp).size(7.dp).clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFEB4E2D)))
                }
                val credit = if (selected != null && !original && allowHeadline) stringResource(R.string.selected_credit, meta) else meta
                Box(Modifier.weight(1f)) {
                    Row(Modifier.then(if (browse) Modifier.clickable(
                        onClickLabel = stringResource(R.string.outlet_news, a.source)
                    ) { actions.browse(a) } else Modifier).heightIn(min = if (compact) 34.dp else 38.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        OutletLogo(a, showImages)
                        val accent = MaterialTheme.colorScheme.secondary
                        val byline = remember(credit, a.source, browse, accent) {
                            androidx.compose.ui.text.buildAnnotatedString {
                                append(credit)
                                val start = credit.indexOf(meta)
                                if (browse && start >= 0) addStyle(androidx.compose.ui.text.SpanStyle(
                                    fontWeight = FontWeight.Medium, color = accent), start, start + a.source.length)
                            }
                        }
                        Text(byline, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (sources.isNotEmpty()) {
                    Text(
                        androidx.compose.ui.res.pluralStringResource(R.plurals.more_outlets, sources.size, sources.size) + "  " + if (expanded) "▲" else "▼",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.clickable { expanded = !expanded }.padding(start = 6.dp, top = 8.dp, bottom = 8.dp),
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column {
                    others.forEach { o ->
                        Column(
                            Modifier.fillMaxWidth().clickable { actions.open(o, listOf(a) + others - o) }
                                .padding(top = 8.dp),
                        ) {
                            Row(if (actions.canBrowse(o)) Modifier.clickable(
                                onClickLabel = stringResource(R.string.outlet_news, o.source)
                            ) { actions.browse(o) }.heightIn(min = 36.dp) else Modifier, verticalAlignment = Alignment.CenterVertically) {
                                OutletLogo(o, showImages)
                                Text(o.source,
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                            Text(o.title, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        val articleTour = LocalTour.current?.takeIf { guide }
        // Only the article determines height. Share its full height (including the outer
        // padding) between the actions, even at small font scales or in compact mode.
        val iconSize = if (compact) 20.dp else 22.dp
        Column(Modifier.matchParentSize(), horizontalAlignment = Alignment.End,
            verticalArrangement = if (expanded || fullTitle) Arrangement.Top else Arrangement.Center) {
            val slot = Modifier.weight(1f, fill = false)
            Box(slot) {
                var menu by remember(a.link) { mutableStateOf(false) }
                var follow by remember(a.link) { mutableStateOf(false) }
                fun finishMenu() {
                    menu = false
                    follow = false
                }
                if (follow) FollowDialog(a, ::finishMenu)
                IconButton(onClick = { menu = true }) {
                    Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more), Modifier.offset(y = 5.dp).size(iconSize + 2.dp))
                }
                DropdownMenu(expanded = menu, onDismissRequest = ::finishMenu) {
                    if (clipped || fullTitle) DropdownMenuItem(
                        text = { Text(stringResource(if (fullTitle) R.string.shorten_title else R.string.full_title)) },
                        onClick = { menu = false; fullTitle = !fullTitle },
                    )
                    if (selected != null && allowHeadline) DropdownMenuItem(
                        text = { Text(stringResource(if (original) R.string.selected_text else R.string.headline_ai)) },
                        onClick = { menu = false; original = !original; fullTitle = true },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.follow_story)) },
                        onClick = { menu = false; follow = true },
                    )
                    DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, onClick = { menu = false; actions.share(a) })
                    if (personalize) {
                        val reduced by Interests.less.collectAsState()
                        val undo = remember(a.link) { heartId(a.link) } in reduced
                        DropdownMenuItem(text = { Text(stringResource(if (undo) R.string.undo_less else R.string.less_like_this)) },
                            onClick = { menu = false; actions.dislike(a, undo) })
                    }
                    if (actions.canBrowse(a)) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.hide_source, a.source)) },
                            onClick = { menu = false; actions.mute(a.source) },
                        )
                    }
                }
            }
            IconButton(modifier = slot.tourFocus(if (guide) TourStep.SAVE else null), onClick = {
                if (articleTour?.step == TourStep.SAVE) {
                    if (!saved) actions.toggleSave(a)
                    articleTour.advance()
                } else actions.toggleSave(a)
            }) {
                Icon(painterResource(if (saved) R.drawable.ic_saved else R.drawable.ic_save),
                    stringResource(if (saved) R.string.unsave_article else R.string.save_article), Modifier.size(iconSize + 5.dp))
            }
            if (personalize) ArticleHeart(a, slot.tourFocus(if (guide) TourStep.LIKE else null),
                iconSize, iconOffset = (-5).dp, onGuidedLike = articleTour?.takeIf { it.step == TourStep.LIKE }?.advance)
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OutletScreen(outlet: Outlet, s: AppSettings, actions: ArticleActions, onBack: () -> Unit) {
    val icon = remember(outlet) {
        Article("", "", outlet.name, 0, site = outlet.host.takeIf { it.isNotBlank() }?.let { "https://$it" }.orEmpty())
    }
    val feed = listOf("outlet", outlet.region.name, outlet.host, outlet.name).joinToString("|")
    // Explicit browsing of a saved source does not change the user's mute preferences.
    val prefs = remember(s, outlet) { if (outlet.name in s.muted) s.copy(muted = s.muted - outlet.name) else s }
    Scaffold(topBar = {
        TopAppBar(navigationIcon = { BackButton(onBack) }, title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutletLogo(icon, s.showImages)
                Text(outlet.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        })
    }) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            FeedView(feed, prefs, actions, sort = SortMode.RECENT) { outlet.latest() }
        }
    }
}

@Composable
private fun PublisherRow(publisher: Publisher, showImages: Boolean, open: (Article) -> Unit) {
    val logo = remember(publisher) { Article("", publisher.url, publisher.name, 0) }
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.outlet_news, publisher.name)) {
        open(logo)
    }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutletLogo(logo, showImages)
        Text(publisher.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text("›", Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchScreen(s: AppSettings, actions: ArticleActions, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var region by rememberSaveable { mutableStateOf(s.home) }
    var window by rememberSaveable { mutableStateOf("") }
    var searchSort by rememberSaveable { mutableStateOf(SortMode.TOP) }
    val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    fun submit() {
        submitted = query.trim()
        if (submitted.isNotEmpty()) {
            keyboard?.hide()
            focusManager.clearFocus(force = true)
        }
    }
    val directory = remember(region, s.customOutlets) { outletDirectory(region, s.customMap()) }
    val term = remember(query) { outletQuery(query) }
    val matches = remember(directory, term) {
        if (term.isEmpty()) directory else directory.filter { term in outletQuery(it.name) }
    }
    fun openSource(article: Article) {
        focusManager.clearFocus(force = true)
        keyboard?.hide()
        actions.onOutlet?.invoke(article, region.name)
    }
    var firstFocus by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        if (firstFocus && submitted.isBlank()) focus.requestFocus()
        firstFocus = false
    }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                actions = {
                    SortMenu(searchSort, search = true) { mode ->
                        searchSort = mode
                        if (submitted.isNotEmpty()) focusManager.clearFocus()
                    }
                },
                title = {
                    TextField(
                        value = query,
                        onValueChange = {
                            query = it
                            if (it.trim() != submitted) submitted = ""
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = {
                                query = ""
                                submitted = ""
                                focus.requestFocus()
                                keyboard?.show()
                            }) {
                                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear_search))
                            }
                        },
                        placeholder = { Text(stringResource(R.string.search_news)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit() }),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { event ->
                            if (event.key != Key.Enter && event.key != Key.NumPadEnter) false
                            else {
                                if (event.type == KeyEventType.KeyUp) submit()
                                true
                            }
                        },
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
                    FilterChip(selected = r == region, onClick = { region = r }, leadingIcon = { CountryMark(r) }, label = { Text(regionName(r)) })
                }
            }
            if (submitted.isNotEmpty() || window.isNotEmpty()) LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(listOf("" to R.string.any_time, "1d" to R.string.past_day, "7d" to R.string.past_week)) { (w, label) ->
                    FilterChip(selected = w == window, onClick = { window = w }, label = { Text(stringResource(label)) })
                }
            }
            if (submitted.isBlank() && matches.isNotEmpty()) {
                Text(stringResource(R.string.sources), style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                key(region, term) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(matches, key = { it.name }) { publisher ->
                            PublisherRow(publisher, s.showImages, ::openSource)
                        }
                    }
                }
            }
            if (submitted.isNotBlank()) {
                matches.firstOrNull { term.isNotBlank() && outletQuery(it.name) == term }?.let {
                    PublisherRow(it, s.showImages, ::openSource)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                val q = submitted
                val r = region
                val w = window
                FeedView("search|${r.name}|$w|$q", s, actions, sort = searchSort) { Feeds.search(r, q, w.ifEmpty { null }) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackingScreen(s: AppSettings, actions: ArticleActions, onBack: () -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.tracking)) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (s.alertWords.isEmpty()) Hint(stringResource(R.string.tracking_empty))
                WordEditor(s.alertWords,
                    onRemove = { w -> scope.launch { context.editApp { it.copy(alertWords = it.alertWords - w) } } },
                    onAdd = { w -> scope.launch { context.editApp { it.copy(alertWords = (it.alertWords + w).distinct()) } } },
                )
            }
            if (s.alertWords.isNotEmpty()) {
                val words = s.alertWords
                val r = s.home
                FeedView("track|${r.name}|${words.joinToString(",")}", s, actions, followed = true) {
                    words.flatMap { w -> runCatching { Feeds.search(r, "\"$w\"", "7d") }.getOrDefault(emptyList()) }
                        .distinctBy { it.link }.sortedByDescending { it.time }
                }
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
        Column(Modifier.padding(padding).fillMaxSize()) {
            var daily by rememberSaveable { mutableStateOf(false) }
            if (s.downloaded.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 16.dp)) {
                    ChoiceChips(listOf(false, true), daily, { stringResource(if (it) R.string.daily_tab else R.string.saved) }, { daily = it })
                }
            }
            val list = if (daily && s.downloaded.isNotEmpty()) s.downloaded.filter(s::shows) else s.saved
            if (list.isEmpty()) EmptyFeed(R.string.saved_empty, R.string.nav_news, onBack)
            else {
                Text(stringResource(R.string.saved_hint), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
                ArticleList(list, s, remember(actions) { ArticleActions(actions.context, actions.scope, OpenMode.READER, actions.onRead, actions.onOutlet, onMuted = actions.onMuted) }, featureFirst = false, sort = SortMode.TOP)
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

internal fun timeLabel(min: Int) = "%02d:%02d".format(min / 60, min % 60)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AppSettingsScreen(
    s: AppSettings, page: String?, onPageChange: (String?) -> Unit,
    onTour: () -> Unit, onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun edit(change: (AppSettings) -> AppSettings) = scope.launch { context.editApp(change) }
    fun goBack() {
        when (page) {
            "AD_PREFS", "LEGAL" -> onPageChange("ABOUT")
            null -> onBack()
            else -> onPageChange(null)
        }
    }
    BackHandler(page != null) { goBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(settingsTitles[page]?.let { stringResource(it) } ?: stringResource(R.string.settings)) },
                navigationIcon = { BackButton { goBack() } },
                actions = { if (page == null) SettingsSearch(settingsTitles, onPageChange) },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize().pageEntrance(page)
                .verticalScroll(key(page) { rememberScrollState() }).padding(horizontal = 16.dp)
        ) {
            run {
                if (page == null) { Distribution.Prompt(s); SettingsMenu { onPageChange(it) } }
                if (page == "ACCOUNT") {
                    monetization?.ManagePlan()
                    AccountPage(onBack)
                }
                if (page == "PREMIUM") monetization?.Plans()
                if (page == "OUTLETS") {
                    if (s.muted.isNotEmpty()) {
                        SectionTitle(stringResource(R.string.hidden_sources))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            s.muted.forEach { name ->
                                FilterChip(selected = false, onClick = { edit { it.copy(muted = it.muted - name) } }, label = { Text("+ $name") })
                            }
                        }
                    }
                    CountrySettings(s) { edit(it) }
                    PreferenceGroup {
                        SectorMenu(s, false) { name -> edit { it.toggleOutlet(name) } }
                        PreferenceDivider()
                        SwitchRow(stringResource(R.string.international_sources), s.international) { v ->
                            scope.launch {
                                context.editApp { it.copy(international = v) }
                                Refresh.now(context)
                            }
                        }
                        PreferenceDivider()
                        AddOutlet(s) { line -> edit {
                            it.copy(customOutlets = it.customOutlets.filterNot { l -> l == line } + line,
                                regions = (it.regions + Region.valueOf(line.substringBefore('\t'))).distinct())
                        } }
                    }
                    if (s.customOutlets.isNotEmpty()) {
                        SectionTitle(stringResource(R.string.your_outlets))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            s.customMap().forEach { (r, list) ->
                                list.forEach { p ->
                                    FilterChip(
                                        selected = true,
                                        onClick = { edit { it.copy(customOutlets = it.customOutlets - customLine(r, p)) } },
                                        leadingIcon = { CountryMark(r) },
                                        label = { Text(p.name) },
                                        trailingIcon = { Icon(painterResource(R.drawable.ic_close), null, Modifier.size(16.dp)) },
                                    )
                                }
                            }
                        }
                    }

                }
                if (page == "TOPICS") {
                    PreferenceGroup {
                        PreferenceEditor(stringResource(R.string.feed_topics),
                            stringResource(R.string.selected_count, s.topics.size)) {
                            TopicPicker(s.topics) { l -> edit { it.copy(topics = l) } }
                        }
                        PreferenceDivider()
                        PreferenceEditor(stringResource(R.string.hidden_keywords), selectionSummary(s.mutedWords)) {
                            WordEditor(s.mutedWords,
                                onRemove = { w -> edit { it.copy(mutedWords = it.mutedWords - w) } },
                                onAdd = { w -> edit { it.copy(mutedWords = (it.mutedWords + w).distinct()) } })
                        }
                    }
                    PersonalisationSettings(s,
                        onToggle = { enabled -> edit { it.copy(personalize = enabled) } },
                        onSourcesChanged = { NewsCache.expirePersonal(context, s) })
                }
                if (page == "READING") {
                    PreferenceGroup {
                        PreferenceChoice(stringResource(R.string.theme), AppThemeMode.entries, s.theme,
                            { stringResource(it.labelRes) }) { v -> edit { it.copy(theme = v) } }
                        PreferenceDivider()
                        AppTextSizePicker(s) { v -> edit { it.copy(appTextSize = v) } }
                        PreferenceDivider()
                        LayoutPreview(s)
                        DensityPicker(s) { v -> edit { it.copy(density = v) } }
                        if (s.density == 1) SwitchRow(stringResource(R.string.show_images), s.showImages) { v ->
                            edit { it.copy(showImages = v) }
                        }
                    }
                    PreferenceGroup {
                        PreferenceChoice(stringResource(R.string.open_with), OpenMode.entries, s.openMode,
                            { stringResource(it.labelRes) }) { v -> edit { it.copy(openMode = v) } }
                        if (s.openMode != OpenMode.BROWSER) PreferenceDivider()
                        if (s.openMode == OpenMode.READER) {
                            SwitchRow(stringResource(R.string.reading_default), s.readingDefault) { v -> edit { it.copy(readingDefault = v) } }
                        } else if (s.openMode == OpenMode.IN_APP) {
                            SwitchRow(stringResource(R.string.ad_block), s.adBlock) { v -> edit { it.copy(adBlock = v) } }
                        }
                        PreferenceDivider()
                        SwitchRow(stringResource(R.string.ai_summary_switch), s.aiSummary) { v -> edit { it.copy(aiSummary = v) } }
                        if (s.aiSummary) {
                            PreferenceDivider()
                            Column(Modifier.padding(16.dp)) {
                                Text(stringResource(R.string.summary_language), style = MaterialTheme.typography.titleSmall)
                                SummaryLanguagePicker(s.summaryLanguage) { value -> edit { it.copy(summaryLanguage = value) } }
                            }
                        }
                    }
                }
                if (page == "AUDIO") {
                    if (Morning.SHOWN) {
                    SectionTitle(stringResource(R.string.morning))
                    SwitchRow(stringResource(R.string.morning_switch), s.morning) { v -> edit { it.copy(morning = v) } }
                    }
                    if (Morning.SHOWN && s.morning) {
                        Text(stringResource(R.string.morning_time), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
                        OutlinedButton(onClick = {
                            TimePickerDialog(context, { _, h, m -> edit { it.copy(morningTime = h * 60 + m) } }, s.morningTime / 60, s.morningTime % 60, true).show()
                        }) { Text(timeLabel(s.morningTime)) }
                        Text(stringResource(R.string.morning_length), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
                        ChoiceChips(listOf(5, 10, 15), s.morningMinutes, { stringResource(R.string.minutes_n, it) }, { v -> edit { it.copy(morningMinutes = v) } })
                    }
                    PreferenceGroup {
                        SectionTitle(stringResource(R.string.voice_title))
                        VoiceChoices(s.voice) { voice ->
                            scope.launch {
                                context.editApp { it.copy(voice = voice) }
                                if (voice != VoiceEngine.PHONE) VoicePacks.download(context, voice, mobileData = false)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Hint(stringResource(R.string.voice_download_hint))
                        Spacer(Modifier.height(10.dp))
                    }
                    PreferenceGroup {
                        PreferenceChoice(stringResource(R.string.listen_speed), Voice.SPEEDS, s.speechRate,
                            { speedLabel(it) }) { v -> edit { it.copy(speechRate = v) } }
                        PreferenceDivider()
                        PreferenceChoice(stringResource(R.string.briefing_length), BriefingLength.entries, s.briefingLength,
                            { stringResource(it.labelRes) }) { v -> edit { it.copy(briefingLength = v) } }
                    }
                }
                if (page == "NOTIFICATIONS") NotificationSettings(s) { edit(it) }
                if (page == "GENERAL") {
                    if (Build.VERSION.SDK_INT >= 33) PreferenceGroup {
                        val lang = appLanguage(context).take(2)
                        PreferenceChoice(stringResource(R.string.language), listOf("", "en", "tr"), lang,
                            { if (it.isEmpty()) stringResource(R.string.lang_phone) else if (it == "en") "English" else "Türkçe" }
                        ) { setAppLanguage(context, it) }
                    }
                    val power = remember { context.getSystemService(PowerManager::class.java) }
                    var unlimited by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
                    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                    DisposableEffect(owner) {
                        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) unlimited = power.isIgnoringBatteryOptimizations(context.packageName)
                        }
                        owner.lifecycle.addObserver(obs)
                        onDispose { owner.lifecycle.removeObserver(obs) }
                    }
                    PreferenceGroup {
                        SwitchRow(stringResource(R.string.offline_auto), s.offlineAuto) { v ->
                            edit { it.copy(offlineAuto = v, downloaded = if (v) it.downloaded else emptyList()) }
                        }
                        if (s.offlineAuto) PreferenceLink(stringResource(R.string.download_time), timeLabel(s.offlineTime)) {
                            TimePickerDialog(context, { _, h, min -> edit { it.copy(offlineTime = h * 60 + min) } },
                                s.offlineTime / 60, s.offlineTime % 60, true).show()
                        }
                        PreferenceDivider()
                        SwitchRow(stringResource(R.string.background_toggle), unlimited) { enable ->
                            if (enable) edit { it.copy(batteryAskedAt = 0L) }
                            else runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                        }
                    }
                }
                if (page == "ABOUT") {
                    AboutBrand()
                    var licenses by rememberSaveable { mutableStateOf(false) }
                    SettingsRows(aboutRows) {
                        when (it) {
                            "TOUR" -> onTour()
                            "LICENSES" -> licenses = true
                            else -> onPageChange(it)
                        }
                    }
                    if (licenses) LicensesDialog { licenses = false }
                }
                if (monetization != null && page == "AD_PREFS") AdPreferences()
                if (page == "LEGAL") LegalSection()
                if (page == "FEEDBACK") FeedbackPage()
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** Type a news site's address; Pulse finds its feed and adds it to a country's outlets. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddOutlet(s: AppSettings, onAdd: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var site by remember { mutableStateOf("") }
    var region by remember { mutableStateOf(s.home) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val added = stringResource(R.string.outlet_added)
    val none = stringResource(R.string.outlet_not_found)
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { expanded = !expanded }.heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(if (expanded) R.drawable.ic_close else R.drawable.ic_add), null,
            Modifier.size(20.dp), tint = MaterialTheme.colorScheme.secondary)
        Text(stringResource(R.string.add_outlet), color = MaterialTheme.colorScheme.secondary)
    }
    if (!expanded) return
    var choosing by remember { mutableStateOf(false) }
    TextButton(enabled = !busy, onClick = { choosing = true }) {
        CountryMark(region)
        Text("  ${regionName(region)}  ▾")
    }
    if (choosing) AppAlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text(stringResource(R.string.home_country)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            ChoiceChips(COUNTRIES, region, { regionName(it) }, { region = it; choosing = false }, marker = { CountryMark(it) })
        } },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.cancel)) } },
    )
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            enabled = !busy, value = site, onValueChange = {
                val before = site.substringAfter("://").substringBefore('/')
                site = it.take(160); note = null
                if (before != site.substringAfter("://").substringBefore('/')) suggestedRegion(site)?.let { guess -> region = guess }
            },
            label = { Text(stringResource(R.string.outlet_site)) }, singleLine = true,
            modifier = Modifier.weight(1f),
        )
        TextButton(enabled = site.isNotBlank() && !busy, onClick = {
            busy = true; note = null
            scope.launch {
                val destination = region
                val p = Feeds.discover(site, destination)
                busy = false
                if (p == null) note = none else {
                    onAdd(customLine(destination, p)); site = ""
                    note = added.format(p.name)
                }
            }
        }) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.add)) }
    }
    note?.let { Hint(it) }
}

private val settingsGroups = listOf(
    R.string.group_feed to listOf(
        "TOPICS" to R.string.set_topics,
        "OUTLETS" to R.string.set_outlets,
        "NOTIFICATIONS" to R.string.set_notifications,
    ),
    R.string.group_app to listOf(
        "READING" to R.string.set_reading,
        "AUDIO" to R.string.set_audio,
        "GENERAL" to R.string.set_general,
    ),
    R.string.group_account to listOf(
        "ABOUT" to R.string.set_about,
        "FEEDBACK" to R.string.feedback_title,
    ),
)
private val aboutRows = listOfNotNull(
    "TOUR" to R.string.revisit_setup,
    ("AD_PREFS" to R.string.ad_privacy).takeIf { monetization != null },
    "LEGAL" to R.string.legal_title,
    "LICENSES" to R.string.licenses,
)
private val settingsTitles = (settingsGroups.flatMap { it.second } + aboutRows + ("ACCOUNT" to R.string.set_account) + listOfNotNull(("PREMIUM" to R.string.ad_free_title).takeIf { monetization != null })).toMap()

/** Animate only the incoming surface so outgoing screens cannot keep collecting or handling back. */
@Composable
internal fun Modifier.pageEntrance(route: Any?): Modifier {
    // The reader already has the headline. Paint it in full on the first frame.
    if (route == Screen.READER) return this
    val progress = remember(route) { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(190)) }
    return graphicsLayer {
        alpha = progress.value
        translationY = 10.dp.toPx() * (1f - progress.value)
    }
}

@Composable
private fun SettingsMenu(onOpen: (String) -> Unit) {
    val subscribed = isSubscribed()
    if (monetization != null && !subscribed) {
        Surface(
            onClick = { onOpen("PREMIUM") },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.ic_focus), null, Modifier.size(24.dp))
                Text(stringResource(R.string.remove_ads), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("›", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
    AccountSummary { onOpen("ACCOUNT") }
    settingsGroups.forEach { (group, pages) ->
        Text(stringResource(group), Modifier.padding(start = 12.dp, top = 14.dp, bottom = 6.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
        val available = if (testDistribution || BuildConfig.FEEDBACK_DEPLOYMENT.isNotBlank()) pages
            else pages.filterNot { it.first == "FEEDBACK" }
        SettingsRows(available, onOpen)
    }
}

/** The account at the top of Settings: who is signed in and when it last synced, or a way to sign in. */
@Composable
private fun AccountSummary(onOpen: () -> Unit) {
    val user by Account.user.collectAsState()
    val synced by Account.lastSync.collectAsState()
    val u = user
    Surface(onClick = onOpen, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Icon(painterResource(R.drawable.ic_person), null, Modifier.padding(10.dp).size(22.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (u == null) {
                    Text(stringResource(R.string.account_sign_in_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.account_sign_in_sub), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(u.name.ifBlank { u.email }, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    val sync = if (synced > 0) stringResource(R.string.last_synced,
                        java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(synced)))
                        else stringResource(R.string.account_manage)
                    Text(sync, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsRows(pages: List<Pair<String, Int>>, onOpen: (String) -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        pages.forEachIndexed { index, (id, title) ->
            val icon = when (id) {
                "TOPICS" -> R.drawable.ic_feed
                "OUTLETS" -> R.drawable.ic_globe
                "NOTIFICATIONS" -> R.drawable.ic_bell
                "READING" -> R.drawable.ic_layout
                "AUDIO" -> R.drawable.ic_listen
                "GENERAL" -> R.drawable.ic_settings
                "ACCOUNT" -> R.drawable.ic_person
                "ABOUT" -> R.drawable.ic_info
                "FEEDBACK" -> R.drawable.ic_feedback
                else -> null
            }
            if (index > 0) HorizontalDivider(Modifier.padding(start = if (icon == null) 16.dp else 50.dp, end = 16.dp),
                thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().clickable { onOpen(id) }.heightIn(min = 50.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The account page, opened from the side menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountScreen(firstEntry: Boolean = false, onBack: () -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.set_account)) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            AccountPage(onBack, firstEntry)
            Spacer(Modifier.height(32.dp))
        }
    }
}
