package com.ege.newswidget

import androidx.compose.foundation.selection.selectable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.runtime.snapshotFlow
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
        Rights.init(applicationContext)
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
        MessageBar.show(this, R.string.morning_preparing, long = true)
        lifecycleScope.launch {
            val s = applicationContext.appStore.data.first().appSettings()
            val sc = runCatching { Morning.prepare(applicationContext, s) }.getOrNull()
            if (sc == null) MessageBar.show(this@MainActivity, R.string.morning_none, long = true)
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
            // test_summary_picture: a story whose second block is its picture, as Ege's (davranis.md, 23).
            val picture = intent?.getBooleanExtra("test_summary_picture", false) == true
            opened.value = Article("İstanbul’da asayiş denetimi", link, "Örnek", System.currentTimeMillis(),
                content = details.mapIndexed { i, p -> "<p>$p</p>" + if (picture && i == 0)
                    "<img src=\"https://raw.githubusercontent.com/egekarse/news-widget/main/docs/store-demo/img/kopru.jpg\" width=\"1280\" height=\"960\">" else "" }.joinToString(""))
            if (intent?.getBooleanExtra("test_notice", false) == true) lifecycleScope.launch { delay(16_000); MessageBar.show(this@MainActivity, R.string.link_unavailable) }
            return
        }
        // The Dinleme samples: both natural voices read their sentence, saved for res/raw (debug builds only).
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("make_samples", false) == true) {
            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    if (YazgiVoice.ensure(applicationContext)) {
                        val text = "Merhaba, ben Duru. Haberlerini istersen sana ben okuyayım."
                        val a = Speech.pieces(text).flatMap { p -> listOf(YazgiVoice.speak(applicationContext, p, seed = 7L).toList(), List((YazgiVoice.RATE * Speech.pauseAfter(p)).toInt()) { 0f }) }.flatten().toFloatArray()
                        testWav("sample-duru.wav", a, YazgiVoice.RATE)
                    }
                    if (EmaVoice.ensure(applicationContext)) {
                        testWav("sample-ekin.wav", EmaVoice.speak(applicationContext, "Merhaba, ben Ekin. Haberlerini istersen sana ben okuyayım.", 1f, 7L), EmaVoice.RATE)
                    }
                }.onFailure { android.util.Log.w("PulseTest", "samples failed", it) }
                android.util.Log.i("PulseTest", "samples done")
            }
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
                    // Tests read the usual categories, not a new install's empty pick.
                    it.copy(onboarded = true, topics = if (it.onboarded) it.topics else AppSettings().topics, batteryAskedAt = now, updateAskedFor = Int.MAX_VALUE, updateAskedAt = now)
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
        // The four notification kinds with sample headlines, for the format check (davranis.md, 22).
        if (BuildConfig.DEBUG && intent?.hasExtra("sample_notices") == true) {
            NoticeFormat.forceBrand = intent?.getBooleanExtra("sample_notices", false)
            lifecycleScope.launch {
                getSystemService(android.app.NotificationManager::class.java).cancelAll()
                val now = System.currentTimeMillis()
                fun story(t: String, n: Int) = (0 until n).map { Article(t, "https://example.org/${t.hashCode()}/$it", "Kaynak $it", now) }
                val digest = listOf("Merkez Bankası politika faizini yüzde 38'e indirdi", "KAAN'ın ikinci prototipi ilk uçuşunu yaptı",
                    "İstanbul'da yarın kar yağışı bekleniyor").map { val a = Article(it, "https://example.org/d${it.hashCode()}", "Örnek", now); Digest.Entry(a, it, listOf(a)) }
                Digest.post(this@MainActivity, digest)
                val high = story("Merkez Bankası faiz kararını açıkladı: Politika faizi yüzde 38'e indirildi", 9)
                Highlights.post(this@MainActivity, Digest.Entry(high.first(), high.first().title, high), feedback = true)
                Breaking.notify(this@MainActivity, story("Kandilli: Ege Denizi'nde 4,3 büyüklüğünde deprem meydana geldi, can kaybı yok", 3),
                    following = true, feedback = true, followed = "deprem")
                Breaking.notify(this@MainActivity, story("Malatya'da 5,1 büyüklüğünde deprem: AFAD ilk bilgileri paylaştı", 6), feedback = true)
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
        // Screenshots only: one widget setting for every widget, as "show_thumbs=false" or "text_size=LARGE".
        if (BuildConfig.DEBUG) intent?.getStringExtra("widget_option")?.let { opt ->
            lifecycleScope.launch {
                val (k, v) = opt.split('=', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                val manager = androidx.glance.appwidget.GlanceAppWidgetManager(this@MainActivity)
                manager.getGlanceIds(NewsWidget::class.java).forEach { id ->
                    androidx.glance.appwidget.state.updateAppWidgetState(this@MainActivity, id) { prefs ->
                        if (v == "true" || v == "false") prefs[androidx.datastore.preferences.core.booleanPreferencesKey(k)] = v == "true"
                        else prefs[androidx.datastore.preferences.core.stringPreferencesKey(k)] = v
                    }
                    NewsWidget().update(this@MainActivity, id)
                }
            }
        }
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
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Rights.refresh(context.applicationContext) } }
    LaunchedEffect(s.morning, s.morningTime) { Morning.schedule(context, s) }
    LaunchedEffect(Unit) { SharedDesign.migrate(context) }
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
            // Underlined like the other text links (Ege, Dec 27).
            Text(stringResource(R.string.delete_account), color = MaterialTheme.colorScheme.error,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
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
 * alerts and digests come on time. "Allow" opens Gözet's own app info page (BatteryAccess), with what to tap there.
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
        text = { Text(stringResource(R.string.battery_prompt_text) + "\n\n" + stringResource(R.string.battery_hint_on),
            Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            TextButton(onClick = { later(); BatteryAccess.open(context) }) { Text(stringResource(R.string.battery_hint_go)) }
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

    private fun feedback(id: Int) = MessageBar.show(context, id)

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
    // Bana Özel, Gündem and Son haberler always; Kaynaklarım once the person has an outlet of their own (davranis.md, 2-3).
    val mine = if (s.customOutlets.isNotEmpty()) listOf(MINE_TOPIC) else emptyList()
    val topics = (listOf(ForYou.ID, "TOP", LATEST) + mine + s.topics.filter { it != MINE_TOPIC }).distinct().mapNotNull { topicOf(it) }
    val topic = topics.find { it.id == topicId } ?: topics.find { it.id == "TOP" } ?: topics.first()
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

    // The ☰ menu is back (Ege, Dec 25): only its button opens it, the edge swipe stays the system's back gesture.
    // It covers the bottom bar too, and a choice goes to that category from its start.
    // An event, not a state: each tap counts up once, and only the category it was for goes to its start.
    // Coming back to the feed from a story must not count as a new tap (1023 jumped to the top, Ege, Dec 27).
    var toTop by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    var toTopFor by rememberSaveable { mutableStateOf<String?>(null) }
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        scrimColor = MenuStyle.scrim,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(MenuStyle.width()),
                drawerShape = RoundedCornerShape(topEnd = MenuStyle.corner, bottomEnd = MenuStyle.corner),
                drawerContainerColor = MenuStyle.container(), windowInsets = WindowInsets(0)) {
                FeedMenu(topics, topic.id,
                    onTopic = { id -> topicId = id; toTopFor = id; toTop++; go(Screen.NEWS) },
                    onEdit = { settingsPage = "TOPICS"; go(Screen.SETTINGS) })
            }
        },
    ) {
        val playing by remember {
            Briefing.state.map { it != null }.distinctUntilChanged()
        }.collectAsState(initial = Briefing.state.value != null)
        val bottom = screen == Screen.NEWS || screen == Screen.SAVED || screen == Screen.SETTINGS || screen == Screen.SEARCH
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
        // The keyboard covers the bottom bar, which stays at the bottom (Ege, Dec 25): only the page above it makes
        // room, by the part of the keyboard that rises above the bar, and screens inside take no keyboard room again.
        var under by remember { mutableStateOf(0) }
        val imeRoom = with(androidx.compose.ui.platform.LocalDensity.current) {
            (WindowInsets.ime.getBottom(this) - under).coerceAtLeast(0).toDp()
        }
        Column(Modifier.fillMaxSize().spotlight(spot)) {
            val destinations = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            Box(Modifier.weight(1f).pageEntrance(screen).padding(bottom = imeRoom).consumeWindowInsets(WindowInsets.ime)
                .then(if (playing || bottom) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)) {
                destinations.SaveableStateProvider(screen.name) {
                    when (screen) {
                        Screen.NEWS -> NewsScreen(s, topics, topic.id, { topicId = it }, actions,
                            onInbox = { screen = Screen.INBOX },
                            onEditTopics = { settingsPage = "TOPICS"; screen = Screen.SETTINGS },
                            onMenu = { scope.launch { drawer.open() } }, toTop = ToTop(toTop, toTopFor), onTop = { toTopFor = topic.id; toTop++ })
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
                                        onHideSource = { source -> actions.mute(source); screen = backTo },
                                        onOutlet = { shown -> actions.onOutlet?.invoke(shown, "") },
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
            Column(Modifier.onSizeChanged { under = it.height }) {
            NowPlayingBar(if (bottom) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)
            if (bottom) GozetBottomBar(listOf(
                BarItem(Screen.NEWS, R.drawable.ic_feed, R.string.nav_news),
                BarItem(Screen.SEARCH, R.drawable.ic_search, R.string.search),
                BarItem(Screen.SAVED, R.drawable.ic_save, R.string.nav_saved, TourStep.LIBRARY),
                BarItem(Screen.SETTINGS, R.drawable.ic_settings, R.string.settings),
            ), screen) { target ->
                target as Screen
                if (target == Screen.SETTINGS && screen == target) settingsPage = null
                if (target == Screen.NEWS && screen == target) { toTopFor = topic.id; toTop++ }
                screen = target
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
internal fun SortMenu(current: SortMode, search: Boolean = false, onSelect: (SortMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_sort), stringResource(R.string.sort),
                tint = if (current == SortMode.TOP) androidx.compose.material3.LocalContentColor.current else MaterialTheme.colorScheme.secondary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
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
    s: AppSettings, topics: List<Topic>, topicId: String, onTopic: (String) -> Unit, actions: ArticleActions,
    onInbox: () -> Unit, onEditTopics: () -> Unit, banner: @Composable () -> Unit = {},
    onMenu: () -> Unit = {}, toTop: ToTop = ToTop(), onTop: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val home = s.home
    // Pages are the categories now that countries are gone (shared design); swiping changes the category.
    val count = androidx.compose.runtime.rememberUpdatedState(topics.size)
    val start = topics.indexOfFirst { it.id == topicId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start, pageCount = { count.value })
    LaunchedEffect(topicId, topics) {
        val target = topics.indexOfFirst { it.id == topicId }
        if (target >= 0 && target != pager.currentPage) pager.scrollToPage(target)
    }
    LaunchedEffect(pager.settledPage, topics) { topics.getOrNull(pager.settledPage)?.let { if (it.id != topicId) onTopic(it.id) } }
    val unread = inboxUnread()
    // Each category's list keeps its own scroll, so the logo follows the list on screen.
    val scrolled = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf<String, Float>() }
    val moving = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    Scaffold(
        topBar = {
            FeedStrip(unread, onMenu = onMenu, onLogo = onTop, onBell = onInbox,
                title = topics.getOrNull(pager.currentPage)?.let { topicName(it) }.orEmpty(),
                scrolled = { scrolled[topics.getOrNull(pager.currentPage)?.id] ?: 0f },
                scrolling = { moving[topics.getOrNull(pager.currentPage)?.id] == true },
                menuModifier = Modifier.tourFocus(TourStep.MENU),
                sort = { SortMenu(s.sort) { mode -> scope.launch { context.editApp { it.copy(sort = mode) } } } })
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            banner()
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 0, key = { topics.getOrNull(it)?.id ?: it }) { page ->
                val topic = topics[page.coerceIn(0, topics.lastIndex)]
                val personal = topic.id == ForYou.ID
                val onScrolled: (Float, Boolean) -> Unit = { at, on -> scrolled[topic.id] = at; moving[topic.id] = on }
                val warm = home.takeIf { page == pager.currentPage && !pager.isScrollInProgress }
                // The large name and the date under the line, scrolling with the stories (49 + the featured card's own 4 = 53).
                val gap: @Composable () -> Unit = { FeedNameRow(topicName(topic)) { scrolled[topic.id] ?: 0f } }
                androidx.compose.runtime.CompositionLocalProvider(LocalToTop provides toTop.copy(topic = if (toTop.topic == topic.id) topic.id else null)) {
                when {
                    personal -> FeedView(personalKey(s), s, actions, warmFrom = warm, onScrolled = onScrolled, header = gap) { show ->
                        ForYou.build(context, s, show)
                    }
                    topic.id == WORLD_TOPIC -> key(worldKey(s)) {
                        FeedView(worldKey(s), s, actions, warmFrom = warm, onScrolled = onScrolled, header = gap) { show ->
                            Feeds.forLanguage(s, topic, show)
                        }
                    }
                    else -> FeedView(languageKey(topic.id, s), s, actions,
                        warmFrom = warm, onScrolled = onScrolled, header = gap,
                        // Kaynaklarım goes further back where the person's sites have feed pages (davranis.md, 10).
                        footer = if (topic.id != MINE_TOPIC) null else { shown ->
                            OlderStories(shown, s, actions) { page, before ->
                                // Each own outlet on its own: its feed's older pages, or Google's dated search for its site.
                                coroutineScope {
                                    Feeds.mineOutlets().map { p -> async { runCatching { Feeds.older(listOf(p), p.siteHost(), page, before) }.getOrDefault(emptyList()) } }
                                        .awaitAll().flatten().distinctBy { it.link }
                                }
                            }
                        }) { show ->
                        Feeds.forLanguage(s, topic, show)
                    }
                }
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
        val next = queue.take(3).map { it.key }.toSet()
        // The next lists already loaded get their first pictures now; the others as soon as they arrive.
        withContext(Dispatchers.IO) {
            val lists = (listOf(visible) + next).mapNotNull { load(context, it)?.second }
            Pictures.prefetch(context, settings, listOf(false to lists.firstOrNull().orEmpty().drop(4).take(10)) + lists.drop(1).map { true to it })
        }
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
                if (feed.key in next) withContext(Dispatchers.IO) { Pictures.prefetch(context, settings, listOf(true to list)) }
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
    /** The date row that scrolls with the list, and whether the list has scrolled past 24 dp. */
    header: (@Composable () -> Unit)? = null,
    onScrolled: (Float, Boolean) -> Unit = { _, _ -> },
    /** Under the list, with the stories shown (older stories, davranis.md 10). */
    footer: (@Composable (List<Article>) -> Unit)? = null,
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
                    // Only the ring, no words (Ege, Dec 27); TalkBack still says what is happening.
                    val spoken = stringResource(if (list.isNullOrEmpty()) R.string.loading else R.string.refreshing_news)
                    Surface(
                        modifier = Modifier.semantics {
                            if (busy) { contentDescription = spoken; liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }
                        }.graphicsLayer {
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
                        key.startsWith("outlet|") && "|q=" in key -> R.string.outlet_no_match
                        key.startsWith("outlet|") -> R.string.no_outlet_news
                        key.startsWith(ForYou.ID + "|") -> R.string.no_personal
                        else -> R.string.no_news
                    }
                    // A search with no match has nothing to retry.
                    val retry = failed || message != R.string.outlet_no_match
                    Column { header?.invoke(); EmptyFeed(message, if (retry) R.string.try_again else null) { force = true; reload++ } }
                }
                else -> Column(Modifier.graphicsLayer {
                    // The list follows the pull, with more resistance past the refresh point, so both feel like one movement.
                    val pulledBy = pull.distanceFraction.coerceAtLeast(0f).let { if (it <= 1f) it else 1f + RubberBand.stretch(0f, (it - 1f) * 100f, 60f) / 100f }
                    translationY = (24.dp.toPx() + 16.sp.toPx()) * maxOf(space, pulledBy)
                }) {
                    if (failed) TextButton(onClick = { force = true; reload++ }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.stale_news))
                    }
                    ArticleList(list, s, actions, feed = key, sort = sort, header = header, onScrolled = onScrolled, footer = footer)
                }
            }
        }
    }
}

@Composable
private fun ArticleList(
    list: List<Article>, s: AppSettings, actions: ArticleActions, featureFirst: Boolean = true,
    sort: SortMode = s.sort, feed: String = "", header: (@Composable () -> Unit)? = null, onScrolled: (Float, Boolean) -> Unit = { _, _ -> },
    footer: (@Composable (List<Article>) -> Unit)? = null,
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
            // The featured story: the most widely carried lately, in Gündem and the categories (not Bana Özel,
            // Son haberler, the newest-first order, an outlet's page or a search). Worked out when the list loads.
            val feature = featureFirst && sort == SortMode.TOP && !singleOutlet && !feed.startsWith(ForYou.ID + "|") &&
                !feed.startsWith("search|") && !feed.startsWith("track|") && feed.substringAfter('|').substringBefore('|') != LATEST
            // The story on top stays until another is clearly ahead (Featured, Ege Dec 29); this phone remembers it per list.
            val sorted = sort.orderStories(groups).let {
                if (!feature) it
                else Featured.choose(it, held = FeaturedMemory.get(context, feed)).also { c -> FeaturedMemory.put(context, feed, c.held) }.stories
            }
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
    val agenda = feed.substringBefore('|').split('+').all { e -> e in Region.entries.map { it.name } } && feed.substringAfter('|').substringBefore('|') == "TOP" && sort == SortMode.TOP
    val updates = remember(stories, newSince) {
        if (newSince <= 0) 0 else stories.count { st -> st.any { it.time > newSince } }
    }
    val highlights = if (agenda) minOf(5, stories.size) else 0
    var showQuiet by remember(list) { mutableStateOf(false) }
    val listActions = remember(actions, stories, quiet, feed) { actions.withQueue(stories + quiet, feed) }
    val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
    // The logo, a menu choice or Akış tapped again takes the list to its start, once per tap. The last tap the list
    // has seen is kept with it, so coming back from a story (or the page being built again) doesn't jump.
    val toTop = LocalToTop.current
    var seenTap by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(toTop.count) }
    LaunchedEffect(toTop) {
        val jump = toTop.jumps(seenTap)
        seenTap = toTop.count
        if (jump) scroll.animateScrollToItem(0)
    }
    var lastSort by remember { mutableStateOf(sort) }
    LaunchedEffect(sort, guiding) {
        if (guiding || lastSort != sort) scroll.scrollToItem(0)
        lastSort = sort
    }
    // How far the list is from its start, in dp and continuous over the first rows, for the logo's move
    // (logo-gecisi.md): the first row's height is kept so the second row's offset carries on from it.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val firstHeight = remember(scroll) { IntArray(1) }
    LaunchedEffect(scroll) {
        snapshotFlow {
            val i = scroll.firstVisibleItemIndex; val o = scroll.firstVisibleItemScrollOffset
            if (i == 0) scroll.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.let { firstHeight[0] = it }
            val px = when (i) { 0 -> o; 1 -> if (firstHeight[0] > 0) firstHeight[0] + scroll.layoutInfo.mainAxisItemSpacing + o else 100_000; else -> 100_000 }
            with(density) { px.toDp().value } to scroll.isScrollInProgress
        }.collect { (at, on) -> onScrolled(at, on) }
    }
    LazyColumn(Modifier.fillMaxSize(), state = scroll) {
        if (header != null) item(key = "header", contentType = "header") { header() }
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
        if (footer != null) item(key = "footer", contentType = "footer") { footer(list) }
    }
}

/**
 * "Daha eski haberler" under one outlet's list or Kaynaklarım (davranis.md, 10): each press loads the site's next feed
 * page, or else Google News for the site before the oldest story shown. When nothing older comes, the row goes away.
 */
@Composable
private fun OlderStories(shown: List<Article>, s: AppSettings, actions: ArticleActions,
                         load: suspend (page: Int, before: Long) -> List<Article>) {
    var older by remember { mutableStateOf(emptyList<Article>()) }
    var page by remember { androidx.compose.runtime.mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var none by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val read = remember(s.read) { s.read.toHashSet() }
    val saved = remember(s.saved) { s.saved.map { it.link }.toHashSet() }
    Column(Modifier.fillMaxWidth()) {
        older.forEach { a -> ArticleRow(a, false, a.link in read, a.link in saved, actions, s.personalize, showImages = s.showImages, densityMode = s.density) }
        val oldest = (shown + older).filter { it.time > 0L }.minOfOrNull { it.time }
        if (!done && oldest != null) Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else TextButton(onClick = {
                busy = true
                scope.launch {
                    val seen = (shown + older).map { it.link }.toHashSet()
                    val next = runCatching { load(page + 1, oldest) }.getOrDefault(emptyList()).filter { it.link !in seen }
                    if (next.isEmpty()) { done = true; none = true } else { older = older + next.sortedByDescending { it.time }; page++ }
                    busy = false
                }
            }) { Text(stringResource(R.string.older_stories), color = MaterialTheme.colorScheme.secondary) }
        }
        if (none) Text(stringResource(R.string.no_older_stories), Modifier.fillMaxWidth().padding(16.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Grows each time the shown feed should go back to its start. */
/** "Go to the start" taps: how many so far and the category the last one was for (null: none of this list's). */
internal data class ToTop(val count: Int = 0, val topic: String? = null) {
    /** Whether a list that last saw tap [seen] goes to its start: only for a new tap meant for it. */
    fun jumps(seen: Int) = count > seen && topic != null
}

internal val LocalToTop = androidx.compose.runtime.compositionLocalOf { ToTop() }

/** Set once per visit by the app screen: stories newer than this are new to the reader. */
private var newSince = 0L

@Composable
internal fun OutletLogo(article: Article, showImages: Boolean, size: androidx.compose.ui.unit.Dp = 16.dp, gap: androidx.compose.ui.unit.Dp = 5.dp) {
    if (article.source.isBlank()) return
    val icon = remember(article.site, article.link, showImages) {
        if (showImages) article.icon else ""
    }
    var failed by remember(icon) { mutableStateOf(false) }
    Box(Modifier.padding(end = gap).size(size).clip(RoundedCornerShape(4.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (icon.isNotEmpty() && !failed) {
            AsyncImage(model = icon, contentDescription = null, modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit, onError = { failed = true })
        } else {
            Text(article.source.trim().take(1), Modifier.clearAndSetSemantics { },
                fontSize = (size.value * .62f).sp, lineHeight = (size.value * .75f).sp, maxLines = 1, fontWeight = FontWeight.Bold)
        }
    }
}

/** The shared design's story card (OLCULER.md, Haber kartı): one text block, the picture at its right and a strip with ⋮ above save. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArticleRow(
    a: Article, featured: Boolean, read: Boolean, saved: Boolean, actions: ArticleActions, personalize: Boolean,
    others: List<Article> = emptyList(),
    showImages: Boolean = true,
    densityMode: Int = 1,
    guide: Boolean = false,
    allowHeadline: Boolean = false,
) = Column(Modifier.fillMaxWidth()) {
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
    var lines by remember(a.link) { mutableStateOf(2) }
    var menu by remember(a.link) { mutableStateOf(false) }
    var sourcesSheet by remember(a.link) { mutableStateOf(false) }
    val thumbnails = supportsStoryThumbnail()
    val feedImage = if (showImages && !compact && thumbnails)
        Rights.photo(a).ifBlank { null } ?: others.firstNotNullOfOrNull { o -> Rights.photo(o).ifBlank { null } } else null
    // Only the feed's own photo, of an outlet whose photos may be shown (Rights); never one taken from the story's page.
    val pageContext = LocalContext.current
    val image = feedImage
    // A card left without a photo (Rights): for Ege's choice, debug builds can draw it three ways (PhotoFallback).
    val fallback = if (image == null && showImages && !compact && thumbnails && a.source.isNotBlank()) PhotoFallback.style else 0
    val big = featured && (image != null || fallback == 1)
    val type = LocalGozetType.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < .5f
    val style = when {
        big -> type.featured
        featured -> type.featuredNoImage
        else -> type.rowTitle
    }
    val titleColor = if (read) (if (dark) colors.outline else colors.onSurfaceVariant) else colors.onSurface
    val density = androidx.compose.ui.platform.LocalDensity.current
    val lineHeight = with(density) { style.lineHeight.toDp() }
    val articleTour = LocalTour.current?.takeIf { guide }
    val title = if (original) a.title else selected?.takeIf { allowHeadline } ?: a.title
    val openMenu = { menu = true }
    fun toggleSave() {
        if (articleTour?.step == TourStep.SAVE) {
            if (!saved) actions.toggleSave(a)
            articleTour.advance()
        } else actions.toggleSave(a)
    }
    val block: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text(title, style = style, color = titleColor,
                maxLines = if (fullTitle) Int.MAX_VALUE else if (featured) 4 else 5, overflow = TextOverflow.Ellipsis,
                onTextLayout = {
                    lines = it.lineCount
                    if (!fullTitle) clipped = it.hasVisualOverflow
                })
            Spacer(Modifier.height(6.dp))
            CardSourceLine(a, others, read, showImages, allowHeadline && selected != null && !original, actions) { sourcesSheet = true }
        }
    }
    // The text box starts 3 above the picture, so the picture's top meets the first line's capitals.
    val textHeight = lineHeight * lines + 22.dp
    val pictureHeight = (textHeight - 6.dp).coerceIn(64.dp, 80.dp)
    val single = lines == 1 && !big
    // The featured text block starts under the full-width picture (16 margins, 4 above, 12 below).
    val bigTop = 4.dp + (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 32.dp) * (178f / 328f) + 12.dp
    val anchorTop = 13.dp + if (single) 0.dp else 3.dp
    val anchorHeight = if (image != null || fallback != 0) pictureHeight else 64.dp
    Box(Modifier.fillMaxWidth().combinedClickable(onLongClick = openMenu) { actions.open(a, others) }) {
        // The two buttons sit at the picture's edges, or over the same span without one.
        if (big) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp)) {
                if (image == null) Box(Modifier.fillMaxWidth().aspectRatio(328f / 178f).clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceContainerHigh).alpha(if (read) .55f else 1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        OutletLogo(a, showImages, size = 56.dp, gap = 0.dp)
                        Spacer(Modifier.height(10.dp))
                        Text(a.source, style = type.cardSource, color = colors.secondary, maxLines = 1)
                    }
                } else AsyncImage(model = remember(image) { Pictures.request(pageContext, image, wide = true) }, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(328f / 178f).clip(RoundedCornerShape(16.dp)).alpha(if (read) .55f else 1f))
                Spacer(Modifier.height(12.dp))
                block(Modifier.fillMaxWidth().padding(end = 34.dp, bottom = 13.dp))
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 13.dp, bottom = 13.dp, end = 50.dp)
                .heightIn(min = 64.dp), verticalAlignment = if (single) Alignment.CenterVertically else Alignment.Top) {
                block(Modifier.weight(1f))
                if (image != null) {
                    Spacer(Modifier.width(14.dp))
                    AsyncImage(model = remember(image) { Pictures.request(pageContext, image, wide = false) }, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.padding(top = if (single) 0.dp else 3.dp).size(78.dp, pictureHeight)
                            .clip(RoundedCornerShape(12.dp)).alpha(if (read) .55f else 1f))
                } else if (fallback != 0) {
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.padding(top = if (single) 0.dp else 3.dp).size(78.dp, pictureHeight).clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerHigh).alpha(if (read) .55f else 1f), contentAlignment = Alignment.Center) {
                        OutletLogo(a, showImages, size = 30.dp, gap = 0.dp)
                    }
                }
            }
        }
        // Touch: the row's height split in two, ⋮ above and save below, from the picture's edge to the screen's.
        Column(Modifier.matchParentSize().padding(top = if (big) bigTop else 0.dp)) {
            Row(Modifier.weight(1f)) {
                Spacer(Modifier.weight(1f))
                Column(Modifier.width(50.dp).fillMaxHeight()) {
                    val more = stringResource(R.string.more)
                    Box(Modifier.weight(1f).fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button,
                        onClick = openMenu).semantics { contentDescription = more })
                    val label = stringResource(if (saved) R.string.unsave_article else R.string.save_article)
                    Box(Modifier.weight(1f).fillMaxWidth()
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) { toggleSave() }
                        .semantics { contentDescription = label })
                }
            }
        }
        // Drawn on top of the touch halves: 28 dp icons on one axis 24 from the right edge.
        if (big) BigStrip(saved, bigTop + lineHeight / 2 - 14.dp, guide) else Box(Modifier.align(Alignment.TopEnd).padding(top = anchorTop, end = 11.dp)
            .size(28.dp, anchorHeight).clearAndSetSemantics { }) {
            Icon(painterResource(R.drawable.ic_more), null, Modifier.align(Alignment.TopCenter).offset(y = (-4.7).dp).size(28.dp),
                tint = colors.onSurfaceVariant)
            Icon(painterResource(if (saved) R.drawable.ic_saved else R.drawable.ic_save), null,
                Modifier.align(Alignment.BottomCenter).offset(y = 3.5.dp).size(28.dp),
                tint = if (saved) colors.secondary else colors.onSurfaceVariant)
        }
        // The tour's cutout goes round the drawn save icon, not the larger touch half.
        if (!big && guide) Box(Modifier.align(Alignment.TopEnd).padding(top = anchorTop + anchorHeight - 28.dp + 3.5.dp - 8.dp, end = 3.dp)
            .size(44.dp).tourFocus(TourStep.SAVE))
    }
    if (menu) CardMenu(a, personalize, clipped, fullTitle, selected != null && allowHeadline, original, actions,
        onFullTitle = { fullTitle = !fullTitle },
        onOriginal = { original = !original; fullTitle = true }) { menu = false }
    if (sourcesSheet) SourcesSheet(a, others, showImages, actions) { sourcesSheet = false }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outlineVariant.copy(alpha = 0.5f))
}

/** The featured card's strip: ⋮ beside the title's first line, save one picture-row span (44,2) below it. */
@Composable
private fun BoxScope.BigStrip(saved: Boolean, dots: androidx.compose.ui.unit.Dp, guide: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.matchParentSize().clearAndSetSemantics { }) {
        Icon(painterResource(R.drawable.ic_more), null, Modifier.align(Alignment.TopEnd).padding(top = dots, end = 11.dp).size(28.dp),
            tint = colors.onSurfaceVariant)
        Icon(painterResource(if (saved) R.drawable.ic_saved else R.drawable.ic_save), null,
            Modifier.align(Alignment.TopEnd).padding(top = dots + 44.2.dp, end = 11.dp).size(28.dp),
            tint = if (saved) colors.secondary else colors.onSurfaceVariant)
        // The tour's cutout goes round the drawn save icon, not the larger touch half.
        if (guide) Box(Modifier.align(Alignment.TopEnd).padding(top = dots + 44.2.dp - 8.dp, end = 3.dp).size(44.dp).tourFocus(TourStep.SAVE))
    }
}

/** Logo 14, the outlet in the accent colour, then time and "+N kaynak" in grey. "+N kaynak" shortens first, then the name; the time never. */
@Composable
private fun CardSourceLine(
    a: Article, others: List<Article>, read: Boolean, showImages: Boolean, aiTitle: Boolean, actions: ArticleActions, onSources: () -> Unit,
) {
    val type = LocalGozetType.current
    val colors = MaterialTheme.colorScheme
    val count = remember(others, a.source) { others.map { it.source }.filter { it.isNotBlank() && it != a.source }.distinct().size }
    var short by remember(a.link) { mutableStateOf(false) }
    val browse = actions.canBrowse(a)
    val grey = colors.onSurfaceVariant
    val time = cardTime(a.time)
    val updated = others.any { it.time > newSince && it.time > a.time && it.source != a.source } && newSince > 0 && a.time in 1..newSince
    val rest = listOfNotNull(time.takeIf { it.isNotBlank() }, if (updated) stringResource(R.string.coverage_update) else null,
        if (aiTitle) stringResource(R.string.selected_credit, "").trimEnd(' ', '·') else null)
    Row(Modifier.height(16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!read && newSince > 0 && a.time > newSince) {
            Box(Modifier.padding(end = 6.dp).size(7.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFEB4E2D)))
        }
        if (a.source.isNotBlank()) {
            OutletLogo(a, showImages, size = 14.dp, gap = 6.dp)
            val outletNews = stringResource(R.string.outlet_news, a.source)
            Text(a.source, style = type.cardSource, color = colors.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (it.hasVisualOverflow && count > 0) short = true },
                modifier = Modifier.weight(1f, fill = false).then(if (browse) Modifier.requiredHeight(32.dp)
                    .clickable(onClickLabel = outletNews) { actions.browse(a) }.wrapContentHeight() else Modifier))
        }
        if (rest.isNotEmpty()) Text((if (a.source.isBlank()) "" else " · ") + rest.joinToString(" · "),
            style = type.cardMeta, color = grey, maxLines = 1, softWrap = false)
        if (count > 0) {
            Text(" · ", style = type.cardMeta, color = grey, maxLines = 1, softWrap = false)
            val spoken = androidx.compose.ui.res.pluralStringResource(R.plurals.more_outlets, count, count)
            Text(stringResource(if (short) R.string.more_sources_tiny else R.string.more_sources_short, count),
                style = type.cardMeta, color = grey, maxLines = 1, softWrap = false,
                modifier = Modifier.requiredHeight(32.dp).widthIn(min = 44.dp).clickable(role = androidx.compose.ui.semantics.Role.Button,
                    onClick = onSources).semantics { contentDescription = spoken }.wrapContentHeight())
        }
    }
}

/** The card's short time: "12 dk", "1 sa", "3 g" (OLCULER.md, Kaynak satırı). */
@Composable
internal fun cardTime(t: Long): String {
    if (t <= 0) return ""
    val minutes = ((System.currentTimeMillis() - t) / 60_000).coerceAtLeast(0)
    return when {
        minutes < 1 -> stringResource(R.string.time_now)
        minutes < 60 -> stringResource(R.string.time_min, minutes.toInt())
        minutes < 24 * 60 -> stringResource(R.string.time_hour, (minutes / 60).toInt())
        else -> stringResource(R.string.time_day, (minutes / (24 * 60)).toInt())
    }
}

/** The ⋮ sheet, also opened by a long press: more, less, follow, share, hide the outlet, and the title choices. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardMenu(
    a: Article, personalize: Boolean, clipped: Boolean, fullTitle: Boolean, hasSelected: Boolean, original: Boolean,
    actions: ArticleActions, onFullTitle: () -> Unit, onOriginal: () -> Unit, close: () -> Unit,
) {
    val context = LocalContext.current
    var follow by remember { mutableStateOf(false) }
    if (follow) { FollowDialog(a) { follow = false; close() }; return }
    val state = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val id = remember(a.link) { heartId(a.link) }
    val liked = id in Interests.liked.collectAsState().value
    val reduced = id in Interests.less.collectAsState().value
    val type = LocalGozetType.current
    AppSheet(onDismissRequest = close, sheetState = state) {
        Column(Modifier.padding(bottom = 16.dp)) {
            // The story it acts on: picture, title, outlet.
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (Rights.photo(a).isNotBlank()) {
                    AsyncImage(model = Rights.photo(a), contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)))
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(a.title, style = type.rowTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (a.source.isNotBlank()) Text(a.source, style = type.cardMeta, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            HorizontalDivider(Modifier.padding(bottom = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
            if (personalize) {
                SheetRow(if (liked) R.drawable.ic_thumb_up_filled else R.drawable.ic_thumb_up, stringResource(R.string.card_more_like), on = liked) {
                    Interests.rate(context, a, if (liked) null else Interests.Signal.LIKE); close()
                }
                SheetRow(if (reduced) R.drawable.ic_thumb_down_filled else R.drawable.ic_thumb_down, stringResource(R.string.card_less_like), on = reduced) {
                    actions.dislike(a, reduced); close()
                }
            }
            SheetRow(R.drawable.ic_tag, stringResource(R.string.follow_this_story), sub = stringResource(R.string.follow_sub)) { follow = true }
            SheetRow(R.drawable.ic_share, stringResource(R.string.share)) { close(); actions.share(a) }
            if (actions.canBrowse(a)) SheetRow(R.drawable.ic_visibility_off, stringResource(R.string.hide_source, a.source)) { close(); actions.mute(a.source) }
            if (clipped || fullTitle) SheetRow(R.drawable.ic_subject, stringResource(if (fullTitle) R.string.shorten_title else R.string.full_title)) {
                close(); onFullTitle()
            }
            if (hasSelected) SheetRow(R.drawable.ic_subject, stringResource(if (original) R.string.selected_text else R.string.headline_ai)) {
                close(); onOriginal()
            }
        }
    }
}

@Composable
private fun SheetRow(icon: Int, label: String, sub: String? = null, on: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = if (on) colors.secondary else colors.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(label, style = LocalGozetType.current.sheetRow, color = if (on) colors.secondary else colors.onSurface)
            if (sub != null) Text(sub, style = LocalGozetType.current.cardMeta, color = colors.onSurfaceVariant)
        }
    }
}

/** "+N kaynak": the outlets that wrote the same story, in a sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourcesSheet(a: Article, others: List<Article>, showImages: Boolean, actions: ArticleActions, close: () -> Unit) {
    val state = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val type = LocalGozetType.current
    val all = remember(a, others) { (listOf(a) + others).distinctBy { it.link } }
    AppSheet(onDismissRequest = close, sheetState = state) {
        Text(androidx.compose.ui.res.pluralStringResource(R.plurals.more_outlets, all.size - 1, all.size - 1), style = type.sheetTitle,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp))
        androidx.compose.foundation.lazy.LazyColumn(Modifier.padding(bottom = 16.dp)) {
            items(all.size) { i ->
                val o = all[i]
                Column(Modifier.fillMaxWidth().clickable { close(); actions.open(o, all - o) }.padding(horizontal = 24.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutletLogo(o, showImages, size = 14.dp, gap = 6.dp)
                        Text(listOf(o.source, cardTime(o.time)).filter { it.isNotBlank() }.joinToString(" · "),
                            style = type.cardSource, color = MaterialTheme.colorScheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(o.title, style = type.sheetRow, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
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
    // Search in this outlet (davranis.md, 6): its loaded stories and Google News for the site, newest first.
    var searching by rememberSaveable(feed) { mutableStateOf(false) }
    var query by rememberSaveable(feed) { mutableStateOf("") }
    var asked by rememberSaveable(feed) { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    BackHandler(searching) { searching = false; query = ""; asked = "" }
    Scaffold(topBar = {
        TopAppBar(navigationIcon = { BackButton { if (searching) { searching = false; query = ""; asked = "" } else onBack() } }, title = {
            if (searching) {
                androidx.compose.foundation.text.BasicTextField(query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus),
                    singleLine = true, textStyle = LocalGozetType.current.settingRow.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.secondary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { asked = query.trim(); keyboard?.hide() }),
                    decorationBox = { field ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text(stringResource(R.string.search_in_outlet, outlet.name), style = LocalGozetType.current.settingRow,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            field()
                        }
                    })
                LaunchedEffect(Unit) { focus.requestFocus() }
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                OutletLogo(icon, s.showImages)
                Text(outlet.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }, actions = {
            if (!searching) IconButton(onClick = { searching = true }) {
                Icon(painterResource(R.drawable.ic_search), stringResource(R.string.search_in_outlet, outlet.name))
            } else if (query.isNotEmpty()) IconButton(onClick = { query = ""; asked = "" }) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear_search), Modifier.size(18.dp))
            }
        })
    }) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (asked.isBlank()) FeedView(feed, prefs, actions, sort = SortMode.RECENT,
                footer = { shown -> OlderStories(shown, prefs, actions) { page, before -> outlet.older(page, before) } }) { outlet.latest() }
            else FeedView("$feed|q=$asked", prefs, actions, sort = SortMode.RECENT) {
                coroutineScope {
                    val words = AdvancedSearch.terms(asked)
                    val own = async { outlet.latest().filter { AdvancedSearch.fits(it, words, emptyList(), null, null) } }
                    val site = async {
                        if (outlet.host.isEmpty() || outlet.host == "news.google.com") emptyList()
                        // One more try: Google News sometimes answers a site search empty.
                        // Both editions: Google's Turkish one leaves out English sites.
                        else Feeds.searchSite("site:${outlet.host} $asked", first = outlet.region).second.filter(outlet::matches)
                    }
                    (own.await() + site.await()).distinctBy { it.link }.sortedByDescending { it.time }
                        .map { if (it.source == outlet.name) it else it.copy(source = outlet.name) }
                }
            }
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
    val region = s.home
    var window by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable(stateSaver = SearchFilterSaver) { mutableStateOf(SearchFilter()) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    var searchSort by rememberSaveable { mutableStateOf(SortMode.TOP) }
    val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    fun submit() {
        submitted = query.trim()
        // The keyboard's search key always closes it (Halit: it stayed open).
        keyboard?.hide()
        focusManager.clearFocus(force = true)
    }
    val directory = remember(s.contentLanguage, s.customOutlets) {
        s.contentLanguage.editions.flatMap { outletDirectory(it, s.customMap()) }.distinctBy { it.name }.sortedBy { outletQuery(it.name) }
    }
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
            // The G at the left, the search box (40 dp) beside it (shared design).
            val colors = MaterialTheme.colorScheme
            Column(Modifier.fillMaxWidth().background(colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
                Row(Modifier.fillMaxWidth().height(50.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    GozetLogo(true)
                    Spacer(Modifier.width(12.dp))
                    Row(Modifier.weight(1f).height(40.dp).background(colors.surfaceContainer, RoundedCornerShape(14.dp)).padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text(stringResource(R.string.search_news), style = LocalGozetType.current.settingRow,
                                color = colors.onSurfaceVariant, maxLines = 1)
                            androidx.compose.foundation.text.BasicTextField(
                                value = query,
                                onValueChange = {
                                    query = it
                                    if (it.trim() != submitted) submitted = ""
                                },
                                singleLine = true,
                                textStyle = LocalGozetType.current.settingRow.copy(color = colors.onSurface),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.secondary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { submit() }),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { event ->
                                    if (event.key != Key.Enter && event.key != Key.NumPadEnter) false
                                    else {
                                        if (event.type == KeyEventType.KeyUp) submit()
                                        true
                                    }
                                },
                            )
                        }
                        if (query.isNotEmpty()) IconButton(onClick = {
                            query = ""
                            submitted = ""
                            focus.requestFocus()
                            keyboard?.show()
                        }) {
                            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear_search), Modifier.size(18.dp))
                        }
                    }
                    AdvancedSearchButton(filter) { keyboard?.hide(); focusManager.clearFocus(force = true); filtering = true }
                    SortMenu(searchSort, search = true) { mode ->
                        searchSort = mode
                        if (submitted.isNotEmpty()) focusManager.clearFocus()
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)
            }
        },
    ) { padding ->
        if (filtering) AdvancedSearchSheet(s, filter, window, { filtering = false }) { f, w -> filter = f; window = w; filtering = false }
        val searching = submitted.isNotBlank() || filter.active
        // Scrolling the list or tapping beside it closes the keyboard (Halit).
        val hideKeyboard = remember(keyboard, focusManager) {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource):
                    androidx.compose.ui.geometry.Offset {
                    if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput && available.y != 0f) {
                        keyboard?.hide(); focusManager.clearFocus()
                    }
                    return androidx.compose.ui.geometry.Offset.Zero
                }
            }
        }
        Column(Modifier.padding(padding).fillMaxSize()
            .nestedScroll(hideKeyboard)
            .pointerInput(Unit) { detectTapGestures { keyboard?.hide(); focusManager.clearFocus() } }) {
            val range = filter.from != null || filter.to != null
            if (searching || window.isNotEmpty()) LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // The same choices as the advanced search sheet's dates.
                items(listOf("" to R.string.adv_any, "1d" to R.string.adv_today, "3d" to R.string.adv_3d, "7d" to R.string.adv_7d)) { (w, label) ->
                    FilterChip(selected = !range && w == window, onClick = { window = w; filter = filter.copy(from = null, to = null) },
                        label = { Text(stringResource(label)) })
                }
                item { FilterChip(selected = range, onClick = { filtering = true },
                    label = { Text(if (range) rangeLabel(filter.from, filter.to) else stringResource(R.string.adv_range)) }) }
            }
            // After a search: keep up with that word, in the same list as Ayarlar > Takip ettiğin kelimeler (as on iPhone).
            // Nothing else of the search is kept.
            if (submitted.isNotBlank()) {
                val word = submitted.trim().take(60)
                val followed = s.alertWords.any { Breaking.norm(it) == Breaking.norm(word) }
                if (!followed) {
                    val context = LocalContext.current
                    val scope = rememberCoroutineScope()
                    val done = stringResource(R.string.follow_done)
                    val type = LocalGozetType.current
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.search_follow_prompt, word), Modifier.weight(1f), style = type.cardMeta.copy(fontSize = type.settingValue.fontSize),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = {
                            scope.launch {
                                context.editApp { st -> if (st.alertWords.any { Breaking.norm(it) == Breaking.norm(word) }) st
                                    else st.copy(alertWords = st.alertWords + word) }
                                MessageBar.show(context, done)
                            }
                        }) { Text(stringResource(R.string.follow_button), style = type.chipSelected, color = MaterialTheme.colorScheme.secondary) }
                    }
                }
            }
            if (!searching && matches.isNotEmpty()) {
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
            if (searching) {
                if (submitted.isNotBlank()) matches.firstOrNull { term.isNotBlank() && outletQuery(it.name) == term }?.let {
                    PublisherRow(it, s.showImages, ::openSource)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                val q = submitted
                val w = window
                val f = filter
                FeedView("search|${s.contentLanguage}|$w|$q|${f.hashCode()}", s, actions, sort = searchSort) {
                    AdvancedSearch.run(s, q, f, w.ifEmpty { null })
                }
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
    // Search in Kayıtlar (davranis.md, 5): title, outlet and saved summary, Turkish letters folded.
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler(searching) { searching = false; query = "" }
    Scaffold(
        topBar = {
            if (!searching) ScreenHeader(stringResource(R.string.nav_saved)) {
                if (s.saved.isNotEmpty()) IconButton(onClick = { searching = true }) {
                    Icon(painterResource(R.drawable.ic_search), stringResource(R.string.search_saved))
                }
            } else {
                val colors = MaterialTheme.colorScheme
                Column(Modifier.fillMaxWidth().background(colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
                    Row(Modifier.fillMaxWidth().height(50.dp).padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        BackButton { searching = false; query = "" }
                        androidx.compose.foundation.text.BasicTextField(query, { query = it }, Modifier.weight(1f).focusRequester(focus),
                            singleLine = true, textStyle = LocalGozetType.current.settingRow.copy(color = colors.onSurface),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.secondary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                            decorationBox = { field ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isEmpty()) Text(stringResource(R.string.search_saved), style = LocalGozetType.current.settingRow,
                                        color = colors.onSurfaceVariant, maxLines = 1)
                                    field()
                                }
                            })
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear_search), Modifier.size(18.dp))
                        }
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                }
                LaunchedEffect(Unit) { focus.requestFocus() }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // One list, the last saved first (shared design): no tabs, no note.
            val words = remember(query) { AdvancedSearch.terms(query) }
            val list = remember(s.saved, words) {
                if (words.isEmpty()) s.saved
                else s.saved.filter { a -> AdvancedSearch.fits(a.copy(summary = a.summary + " " + a.source), words, emptyList(), null, null) }
            }
            if (s.saved.isEmpty()) EmptyFeed(R.string.saved_empty, R.string.nav_news, onBack)
            else if (list.isEmpty()) Text(stringResource(R.string.saved_no_match), Modifier.fillMaxWidth().padding(24.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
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
    s: AppSettings, requested: String?, onPageChange: (String?) -> Unit,
    onTour: () -> Unit, onBack: () -> Unit,
) {
    // The short main page of Dec 23 (Ege, Dec 27): older page names land on the page that holds them now.
    val page = settingsPageOf(requested)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun edit(change: (AppSettings) -> AppSettings) = scope.launch { context.editApp(change) }
    fun goBack() {
        when (page) {
            "AD_PREFS", "LEGAL" -> onPageChange("ABOUT")
            "WORDS", "MUTED_WORDS" -> onPageChange("TOPICS")
            null -> onBack()
            else -> onPageChange(null)
        }
    }
    BackHandler(page != null) { goBack() }

    Scaffold(
        topBar = {
            if (page == null) ScreenHeader(stringResource(R.string.settings)) { SettingsSearch(settingsTitles, onPageChange) }
            else TopAppBar(
                title = { Text(settingsTitles[page]?.let { stringResource(it) } ?: stringResource(R.string.settings)) },
                navigationIcon = { BackButton { goBack() } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize().pageEntrance(page)
                .verticalScroll(key(page) { rememberScrollState() }).padding(horizontal = 16.dp)
        ) {
            run {
                if (page == null) { Distribution.Prompt(s); SettingsMenu(s) { onPageChange(it) } }
                if (page == "ACCOUNT") {
                    monetization?.ManagePlan()
                    AccountPage(onBack)
                }
                if (page == "PREMIUM") monetization?.Plans()
                if (page == "OUTLETS") {
                    // A short page: rows that open sheets, nothing opens in the page itself (Ege, Dec 27, davranis.md, 24).
                    PreferenceGroup {
                        PreferenceEditor(stringResource(R.string.content_language), stringResource(s.contentLanguage.labelRes)) {
                            ContentLanguageChoice(s) { option -> edit { it.copy(contentLanguage = option) } }
                            Hint(stringResource(R.string.content_language_note))
                        }
                    }
                    SectionTitle(stringResource(R.string.set_outlets))
                    PreferenceGroup {
                        PreferenceEditor(stringResource(R.string.topic_mine), "") {
                            MyOutletsSheet(s, { change -> edit(change) }) {
                                AddOutlet(s) { line -> edit { it.copy(customOutlets = it.customOutlets.filterNot { l -> l == line } + line) } }
                            }
                        }
                        s.tabs().forEachIndexed { i, r ->
                            PreferenceDivider()
                            PreferenceEditor(regionName(r), "") {
                                OutletSwitchList(s, Feeds.outlets(r)) { name -> edit { it.toggleOutlet(name) } }
                                val orphans = if (i == 0) orphanOutlets(s) else emptyList()
                                if (orphans.isNotEmpty()) {
                                    SectionTitle(stringResource(R.string.other_outlets))
                                    orphans.forEachIndexed { k, p -> if (k > 0) PreferenceDivider(); OutletSwitch(s, p) { name -> edit { it.toggleOutlet(name) } } }
                                }
                            }
                        }
                        PreferenceDivider()
                        SectorMenu(s, false) { name -> edit { it.toggleOutlet(name) } }
                        PreferenceDivider()
                        SwitchRow(stringResource(R.string.international_short), s.international) { v ->
                            scope.launch {
                                context.editApp { it.copy(international = v) }
                                Refresh.now(context)
                            }
                        }
                    }
                }
                if (page == "TOPICS") {
                    PreferenceGroup {
                        PreferenceEditor(stringResource(R.string.feed_topics),
                            stringResource(R.string.selected_count, s.topics.size)) {
                            TopicPicker(s.topics, app = true) { l -> edit { it.copy(topics = l) } }
                        }
                    }
                    // Words can be long lists, so each opens its own page.
                    Spacer(Modifier.height(12.dp))
                    SettingsRows(listOf("WORDS" to R.string.set_followed_words, "MUTED_WORDS" to R.string.set_muted_words),
                        buildMap {
                            if (s.alertWords.isNotEmpty()) put("WORDS", s.alertWords.size.toString() to false)
                            if (s.mutedWords.isNotEmpty()) put("MUTED_WORDS", s.mutedWords.size.toString() to false)
                        }) { onPageChange(it) }
                    PersonalisationSettings(s,
                        onToggle = { enabled -> edit { it.copy(personalize = enabled) } },
                        onSourcesChanged = { NewsCache.expirePersonal(context, s) })
                }
                if (page == "WORDS") {
                    if (s.alertWords.isEmpty()) Hint(stringResource(R.string.tracking_empty))
                    WordEditor(s.alertWords,
                        onRemove = { w -> edit { it.copy(alertWords = it.alertWords - w) } },
                        onAdd = { w -> edit { it.copy(alertWords = (it.alertWords + w).distinct()) } })
                }
                if (page == "MUTED_WORDS") WordEditor(s.mutedWords,
                    onRemove = { w -> edit { it.copy(mutedWords = it.mutedWords - w) } },
                    onAdd = { w -> edit { it.copy(mutedWords = (it.mutedWords + w).distinct()) } })
                if (page == "READING") {
                    PreferenceGroup {
                        PreferenceChoice(stringResource(R.string.theme), AppThemeMode.entries, s.theme,
                            { stringResource(it.labelRes) }) { v -> edit { it.copy(theme = v) } }
                    }
                    SectionTitle(stringResource(R.string.text_size))
                    PreferenceGroup { AppTextSizePicker(s) { v -> edit { it.copy(appTextSize = v) } } }
                    SectionTitle(stringResource(R.string.density))
                    PreferenceGroup {
                        LayoutPreview(s)
                        DensityPicker(s) { v -> edit { it.copy(density = v) } }
                        if (s.density == 1) SwitchRow(stringResource(R.string.show_images), s.showImages) { v ->
                            edit { it.copy(showImages = v) }
                        }
                    }
                }
                if (page == "READING") {
                    SectionTitle(stringResource(R.string.open_with))
                    PreferenceGroup {
                        PreferenceChoice(stringResource(R.string.open_with), OpenMode.entries, s.openMode,
                            { stringResource(it.labelRes) }) { v -> edit { it.copy(openMode = v) } }
                        if (s.openMode == OpenMode.IN_APP) {
                            PreferenceDivider()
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
                        var pickingMorning by rememberSaveable { mutableStateOf(false) }
                        OutlinedButton(onClick = { pickingMorning = true }) { Text(timeLabel(s.morningTime)) }
                        if (pickingMorning) GoogleTime(stringResource(R.string.morning_time), s.morningTime, onDismiss = { pickingMorning = false }) { t ->
                            edit { it.copy(morningTime = t) }; pickingMorning = false
                        }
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
                        // No explanation under the voices (Ege, Dec 27); off Wi-Fi the download still asks first.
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
                    // Only Android can change it: a tap says at once what to tap on Gözet's app info page, then opens it.
                    // The switch shows the phone's real state again on return (Ege, Dec 29: taps did nothing).
                    var hint by rememberSaveable { mutableStateOf<Boolean?>(null) }
                    PreferenceGroup {
                        SwitchRow(stringResource(R.string.background_toggle), unlimited) { enable -> hint = enable }
                    }
                    hint?.let { on ->
                        AppAlertDialog(
                            onDismissRequest = { hint = null },
                            title = { Text(stringResource(if (on) R.string.background_toggle else R.string.battery_off_title)) },
                            text = { Text(stringResource(if (on) R.string.battery_hint_on else R.string.battery_hint_off)) },
                            confirmButton = { TextButton(onClick = { hint = null; BatteryAccess.open(context) }) { Text(stringResource(R.string.battery_hint_go)) } },
                            dismissButton = { TextButton(onClick = { hint = null }) { Text(stringResource(R.string.cancel)) } },
                        )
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

/** Türkçe, İngilizce or both (davranis.md, 1); Turkish stays the default. */
@Composable
private fun ContentLanguageChoice(s: AppSettings, onPick: (ContentLanguage) -> Unit) {
    PreferenceGroup {
        Column(Modifier.selectableGroup()) {
            ContentLanguage.entries.forEach { option ->
                Row(Modifier.fillMaxWidth().selectable(option == s.contentLanguage, role = androidx.compose.ui.semantics.Role.RadioButton) {
                    if (option != s.contentLanguage) onPick(option)
                }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(option.labelRes), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    androidx.compose.material3.RadioButton(selected = option == s.contentLanguage, onClick = null)
                }
            }
        }
    }
}

/** Type a news site's address; Gözet finds its feed and adds it to the outlets. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddOutlet(s: AppSettings, onAdd: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var site by remember { mutableStateOf("") }
    // Every outlet is added to Türkiye's list now that countries are gone.
    val region = Region.TURKIYE
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val added = stringResource(R.string.outlet_added)
    val none = stringResource(R.string.outlet_not_found)
    val quiet = stringResource(R.string.outlet_added_quiet)
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { expanded = !expanded }.heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(if (expanded) R.drawable.ic_close else R.drawable.ic_add), null,
            Modifier.size(20.dp), tint = MaterialTheme.colorScheme.secondary)
        Text(stringResource(R.string.add_outlet), color = MaterialTheme.colorScheme.secondary)
    }
    if (!expanded) return
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            enabled = !busy, value = site, onValueChange = {
                val before = site.substringAfter("://").substringBefore('/')
                site = it.take(160); note = null
            },
            label = { Text(stringResource(R.string.outlet_site)) }, singleLine = true,
            modifier = Modifier.weight(1f),
        )
        TextButton(enabled = site.isNotBlank() && !busy, onClick = {
            busy = true; note = null
            scope.launch {
                val destination = region
                val found = Feeds.find(site, destination)
                busy = false
                if (found == null) note = none else {
                    val p = found.publisher
                    onAdd(customLine(destination, p)); site = ""
                    // Said at once when the site has published nothing for two weeks (davranis.md, 11).
                    note = (if (found.fresh) added else quiet).format(p.name)
                }
            }
        }) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.add)) }
    }
    note?.let { Hint(it) }
}

// The groups and rows of the shared design (OLCULER.md, ayarlar drawing). Tema, Yazı boyutu and "Haberler nerede
// açılsın?" each open their own part of the old Görünüm page.
private val settingsGroups = listOf(
    R.string.group_feed to listOf(
        "TOPICS" to R.string.set_cats_words,
        "OUTLETS" to R.string.set_sources_lang,
        "NOTIFICATIONS" to R.string.set_notifications,
    ),
    R.string.group_app to listOf(
        "READING" to R.string.group_reading,
        "AUDIO" to R.string.set_audio,
        "GENERAL" to R.string.set_general,
    ),
    R.string.group_account to listOf(
        "ABOUT" to R.string.set_about,
        "FEEDBACK" to R.string.feedback_title,
    ),
)

/** Pages that were their own before Dec 27 and now sit inside another (links, search, the tour). */
internal fun settingsPageOf(id: String?): String? = when (id) {
    "LANGUAGE" -> "OUTLETS"
    "TEXT_SIZE", "OPEN_WITH" -> "READING"
    else -> id
}
private val aboutRows = listOfNotNull(
    "TOUR" to R.string.revisit_setup,
    ("AD_PREFS" to R.string.ad_privacy).takeIf { monetization != null },
    "LEGAL" to R.string.legal_title,
    "LICENSES" to R.string.licenses,
)
private val settingsTitles = (settingsGroups.flatMap { it.second } +
    listOf("WORDS" to R.string.set_followed_words, "MUTED_WORDS" to R.string.set_muted_words,
        "LANGUAGE" to R.string.set_sources_lang, "TEXT_SIZE" to R.string.group_reading, "OPEN_WITH" to R.string.group_reading) + aboutRows + ("ACCOUNT" to R.string.set_account) + listOfNotNull(("PREMIUM" to R.string.ad_free_title).takeIf { monetization != null })).toMap()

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
private fun SettingsMenu(s: AppSettings, onOpen: (String) -> Unit) {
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
        Text(stringResource(group), Modifier.padding(start = 12.dp, top = 16.dp, bottom = 6.dp),
            style = LocalGozetType.current.groupTitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val available = if (testDistribution || BuildConfig.FEEDBACK_DEPLOYMENT.isNotBlank()) pages
            else pages.filterNot { it.first == "FEEDBACK" }
        SettingsRows(available, settingValues(s), onOpen)
    }
}

/** The account at the top of Settings: who is signed in and when it last synced, or a way to sign in. */
@Composable
private fun AccountSummary(onOpen: () -> Unit) {
    val user by Account.user.collectAsState()
    val synced by Account.lastSync.collectAsState()
    val u = user
    Surface(onClick = onOpen, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurface) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Icon(painterResource(R.drawable.ic_person), null, Modifier.padding(10.dp).size(22.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (u == null) {
                    Text(stringResource(R.string.account_sign_in_title), style = LocalGozetType.current.settingRow.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface)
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

/** A row's value at the right ("9", "Açık", "Sistem") or under its name ("Gözet okuyucusu"). */
@Composable
private fun settingValues(s: AppSettings): Map<String, Pair<String, Boolean>> = buildMap {
    // Only Bildirimler shows a value on the main page (Ege, Dec 27).
    put("NOTIFICATIONS", stringResource(if (s.breaking || s.digest || s.highlights) R.string.set_on else R.string.off) to false)
}

@Composable
private fun SettingsRows(pages: List<Pair<String, Int>>, values: Map<String, Pair<String, Boolean>> = emptyMap(), onOpen: (String) -> Unit) {
    val type = LocalGozetType.current
    val colors = MaterialTheme.colorScheme
    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainer)) {
        pages.forEachIndexed { index, (id, title) ->
            val icon = when (id) {
                "TOPICS" -> R.drawable.ic_feed
                "OUTLETS" -> R.drawable.ic_globe
                "LANGUAGE" -> R.drawable.ic_subject
                "NOTIFICATIONS" -> R.drawable.ic_bell
                "WORDS" -> R.drawable.ic_tag
                "MUTED_WORDS" -> R.drawable.ic_visibility_off
                "READING" -> R.drawable.ic_layout
                "OPEN_WITH" -> R.drawable.ic_external
                "AUDIO" -> R.drawable.ic_listen
                "GENERAL" -> R.drawable.ic_settings
                "ACCOUNT" -> R.drawable.ic_person
                "ABOUT" -> R.drawable.ic_info
                "FEEDBACK" -> R.drawable.ic_feedback
                else -> null
            }
            val aa = id == "TEXT_SIZE"
            if (index > 0) HorizontalDivider(Modifier.padding(start = if (icon == null && !aa) 16.dp else 50.dp, end = 16.dp),
                thickness = 0.5.dp, color = colors.outlineVariant)
            val value = values[id]
            Row(Modifier.fillMaxWidth().clickable { onOpen(id) }.heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                else if (aa) Text("Aa", Modifier.width(20.dp).clearAndSetSemantics { }, style = type.settingValue.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurfaceVariant, maxLines = 1, softWrap = false)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(title), style = type.settingRow, color = colors.onSurface)
                    if (value != null && value.second) Text(value.first, style = type.cardMeta, color = colors.onSurfaceVariant)
                }
                if (value != null && !value.second) Text(value.first, style = type.settingValue, color = colors.onSurfaceVariant, maxLines = 1)
                Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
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

/** Battery limits are Android's to change: the closest place is Gözet's own app info page, where Pil holds the choice. */
internal object BatteryAccess {
    fun open(context: Context) {
        val info = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
        runCatching { context.startActivity(info) }.onFailure {
            // A phone without that page: Android's list of battery limits, where Gözet is one of the apps.
            runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
    }
}

/**
 * How a card shows a story whose photo may not be shown (Rights), until Ege picks one: 0 as today (text only),
 * 1 the outlet's logo in the photo's place on every card, 2 the logo on rows and the featured card as text.
 * Only debug builds change it, for the pictures (no_backup/demo-fotosuz-1, -2).
 */
internal object PhotoFallback { @Volatile var style = 0 }
