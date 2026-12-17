package com.ege.newswidget

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import androidx.compose.material3.ScrollableTabRow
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.map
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

    override fun onPause() {
        super.onPause()
        Installer.foreground = false
    }

    override fun onResume() {
        super.onResume()
        Installer.resume(this)
        Installer.foreground = true
    }

    override fun onStop() {
        super.onStop()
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
        Premium.start(this)
        Ads.start(this)
        if (savedInstanceState == null) {
            opened.value = OpenArticle.read(intent)
            openedReader.value = OpenArticle.wantsReader(intent)
            handleExtras(intent)
        }
        val flow = applicationContext.appStore.data.map { it.appSettings() }
        setContent {
            val settings by flow.collectAsState(initial = null)
            settings?.let { s ->
                Feeds.custom = s.customMap()
                AdBlock.enabled = s.adBlock
                AiSummary.enabled = s.aiSummary
                AppTheme(s.theme) {
                    Background(s)
                    if (!s.onboarded && opened.value == null) WelcomeScreen(s)
                    else App(s, opened.value, openedReader.value) { opened.value = null; openedReader.value = false }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        OpenArticle.read(intent)?.let { openedReader.value = OpenArticle.wantsReader(intent); opened.value = it }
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
        if (intent?.getBooleanExtra("install_update", false) == true) Installer.ready.value?.let { Installer.install(this, it) }
        if (intent?.getBooleanExtra("morning", false) == true) { Morning.clearNote(this); playMorning() }
        // Test extras require a private marker placed by the emulator runner on a debug build.
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0 ||
            !java.io.File(noBackupFilesDir, "emulator-tests").isFile) return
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
        // The player: an article read aloud in the background, with the bar at the bottom.
        if (intent?.getBooleanExtra("test_player", false) == true) {
            val a = Article("Merkez Bankası faiz kararını açıkladı", "https://example.com/test", "Test Haber", System.currentTimeMillis())
            Briefing.readArticle(this, a, listOf("Merkez Bankası bugün politika faizini yüzde kırk beşte sabit tuttu. Karar piyasalarda beklentilere uygun karşılandı.", "Ekonomistler, enflasyondaki düşüşün sürmesi halinde ilk indirimin şubatta gelebileceğini söylüyor."))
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
            lifecycleScope.launch { Updates.latest()?.let { Installer.start(this@MainActivity, it) } }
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
                val a = story.firstOrNull() ?: return@launch
                val g = Breaking.gist(a, Region.TURKIYE)
                android.util.Log.i("PulseTest", "breaking found ${found.size}; title: ${Breaking.cleanTitle(a.title)} | gist: $g")
                Breaking.notify(this@MainActivity, story, g)
            }
        }
        // Tests post the 12:00 summary: one notification, one line of news per story.
        if (intent?.getBooleanExtra("test_digest", false) == true) {
            lifecycleScope.launch {
                val top = runCatching { Feeds.fetchTopic(Region.TURKIYE, topicOf("TOP")!!) }.getOrDefault(emptyList()).take(3)
                if (top.isNotEmpty()) Digest.post(this@MainActivity, Region.TURKIYE, top, Region.TURKIYE)
                // The lines from Ege's phone on Dec 17, where a long name used to leave a gap.
                delay(5_000)
                // Alone in the shade, so it shows expanded for the screenshot.
                getSystemService(android.app.NotificationManager::class.java).cancelAll()
                Digest.postLines(
                    this@MainActivity, Region.TURKIYE,
                    listOf(
                        "AP, Made in Europe kuralları için üye devletlerle müzakere yetkisini onayladı.",
                        "Fenerbahçeli futbolcu Oosterwolde'nin vergi borcu 18,4 milyon lira oldu.",
                        "MSB, F-35 tedariki ve CAATSA yaptırımları için ABD ile temasların sürdüğünü açıkladı.",
                    ),
                )
                val ai = top.firstOrNull()?.let { AiSummary.oneLine(it.link + "#t", it.title, it.title) }
                android.util.Log.i("LahzaTest".replace("Lahza", "Pulse"), "digest posted ${top.size}; ai ${if (ai == null) "unavailable" else "ok: $ai"}")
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

private enum class Screen { NEWS, SEARCH, SAVED, SETTINGS, READER, TRACKING, ACCOUNT }

/** Keeps the alert and digest schedules in step with the settings, and asks once for notifications. */
@Composable
private fun Background(s: AppSettings) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(s.breaking) { if (s.breaking) Breaking.schedule(context) else Breaking.cancel(context) }
    LaunchedEffect(s.digest, s.digestTimes) { Digest.schedule(context, s) }
    LaunchedEffect(s.morning, s.morningTime) { Morning.schedule(context, s) }
    LaunchedEffect(s.voice) { if (s.voice != VoiceEngine.PHONE) Speech.scheduleDownload(context) }
    LaunchedEffect(s.offlineAuto) { Offline.schedule(context, s.offlineAuto) }
    LaunchedEffect(Unit) {
        if (!s.askedNotif && (s.breaking || s.digest)) {
            context.editApp { it.copy(askedNotif = true) }
            if (Build.VERSION.SDK_INT >= 33 && !Breaking.canNotify(context)) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    BatteryPrompt(s)
    LaunchedEffect(s.adBlock) {
        if (s.adBlock) AdBlock.schedule(context.applicationContext)
    }
    // Signed in: changes are saved to the account a few seconds after they're made.
    val user by Account.user.collectAsState()
    val learned by Interests.version.collectAsState()
    LaunchedEffect(Unit) { Account.refresh() }
    LaunchedEffect(user, s, learned) {
        if (user == null) return@LaunchedEffect
        kotlinx.coroutines.delay(8_000)
        runCatching { Account.upload(context) }
    }
}

/** Sign in with Google to keep settings on a new phone; sign out; delete the account. */
@Composable
private fun AccountPage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by Account.user.collectAsState()
    val synced by Account.lastSync.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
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
                if (e !is androidx.credentials.exceptions.GetCredentialCancellationException) note = failed
            }
            busy = false
        }
    }
    val u = user
    if (u == null) {
        Hint(stringResource(R.string.account_why))
        Button(enabled = !busy, onClick = { run { Account.signIn(context) } }, modifier = Modifier.padding(top = 8.dp).fillMaxWidth()) {
            Text(stringResource(R.string.sign_in_google))
        }
        SectionTitle(stringResource(R.string.or_email))
        var creating by remember { mutableStateOf(false) }
        var name by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var again by remember { mutableStateOf("") }
        // A short wait between attempts, so a button can't be used to flood sign-ups or reset emails.
        var waitUntil by remember { mutableStateOf(0L) }
        var now by remember { mutableStateOf(System.currentTimeMillis()) }
        LaunchedEffect(waitUntil) { while (System.currentTimeMillis() < waitUntil) { kotlinx.coroutines.delay(1000); now = System.currentTimeMillis() } }
        val waiting = now < waitUntil
        fun cooled(block: suspend () -> Unit) { waitUntil = System.currentTimeMillis() + 30_000; now = System.currentTimeMillis(); runEmail(creating, block) }
        val emailKb = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Email)
        val pwKb = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password)
        val hidden = androidx.compose.ui.text.input.PasswordVisualTransformation()
        if (creating) {
            OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, singleLine = true,
                label = { Text(stringResource(R.string.name)) }, modifier = Modifier.fillMaxWidth())
        }
        OutlinedTextField(value = email, onValueChange = { email = it.take(120) }, singleLine = true,
            label = { Text(stringResource(R.string.email)) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), keyboardOptions = emailKb)
        OutlinedTextField(value = password, onValueChange = { password = it.take(128) }, singleLine = true,
            label = { Text(stringResource(if (creating) R.string.password_new else R.string.password)) },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp), visualTransformation = hidden, keyboardOptions = pwKb)
        if (creating) {
            OutlinedTextField(value = again, onValueChange = { again = it.take(128) }, singleLine = true,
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
        val validEmail = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(email.trim())
        val ready = !busy && !waiting && validEmail && if (creating) {
            name.isNotBlank() && Account.strong(password) && again == password
        } else password.isNotEmpty()
        Button(enabled = ready, modifier = Modifier.padding(top = 8.dp).fillMaxWidth(), onClick = {
            if (creating) cooled { Account.createEmail(name, email, password); note = context.getString(R.string.verify_sent, email.trim()) }
            else cooled { Account.signInEmail(context, email, password) }
        }) { Text(stringResource(if (creating) R.string.create_account else R.string.sign_in)) }
        if (waiting) Hint(stringResource(R.string.wait_seconds, ((waitUntil - now) / 1000).toInt() + 1))
        Row {
            TextButton(onClick = { creating = !creating; note = null }) {
                Text(stringResource(if (creating) R.string.have_account else R.string.no_account))
            }
            if (!creating) TextButton(enabled = validEmail && !busy && !waiting, onClick = {
                cooled { Account.resetPassword(email); note = context.getString(R.string.reset_sent, email.trim()) }
            }) { Text(stringResource(R.string.forgot_password)) }
        }
    } else {
        SectionTitle(stringResource(R.string.signed_in_as, u.name.ifBlank { u.email }))
        if (!u.verified) {
            // Nothing is saved to the account until the email address is confirmed.
            Hint(stringResource(R.string.verify_needed, u.email))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, onClick = {
                    run { if (!Account.checkVerified(context)) note = context.getString(R.string.verify_not_yet) }
                }) { Text(stringResource(R.string.verify_done)) }
                OutlinedButton(enabled = !busy, onClick = { run { Account.resendVerification(); note = context.getString(R.string.verify_sent, u.email) } }) {
                    Text(stringResource(R.string.verify_resend))
                }
            }
        }
        if (synced > 0) {
            val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(synced))
            Hint(stringResource(R.string.last_synced, time))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            OutlinedButton(enabled = !busy, onClick = { run { Account.upload(context) } }) { Text(stringResource(R.string.sync_now)) }
            OutlinedButton(enabled = !busy, onClick = { Account.signOut() }) { Text(stringResource(R.string.sign_out)) }
        }
        TextButton(enabled = !busy, onClick = { confirmDelete = true }, modifier = Modifier.padding(top = 8.dp)) {
            Text(stringResource(R.string.delete_account), color = MaterialTheme.colorScheme.error)
        }
    }
    if (busy) CircularProgressIndicator(Modifier.padding(top = 12.dp).size(24.dp), strokeWidth = 2.dp)
    note?.let { Hint(it) }
    SectionTitle(stringResource(R.string.privacy))
    Hint(stringResource(R.string.privacy_note))
    if (confirmDelete && u != null) {
        val needsPassword = remember(u) { Account.needsPassword() }
        var password by remember(u) { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_account)) },
            text = {
                Column {
                    Text(stringResource(R.string.delete_account_text))
                    Text(u.email, style = MaterialTheme.typography.titleSmall)
                    if (needsPassword) androidx.compose.material3.OutlinedTextField(
                        value = password, onValueChange = { password = it }, singleLine = true,
                        label = { Text(stringResource(R.string.current_password)) },
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = !needsPassword || password.isNotEmpty(), onClick = { confirmDelete = false; run { Account.delete(context, password) } }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/**
 * Asks on opening to let Pulse run in the background without battery limits, so the widget,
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
    var dismissed by remember { mutableStateOf(false) }
    val due = System.currentTimeMillis() - s.batteryAskedAt > 3 * 24 * 3_600_000L
    if (exempt || dismissed || !due || !s.onboarded || !s.askedNotif) return
    fun later() {
        dismissed = true
        scope.launch { context.editApp { it.copy(batteryAskedAt = System.currentTimeMillis()) } }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { later() },
        title = { Text(stringResource(R.string.battery_prompt_title)) },
        text = { Text(stringResource(R.string.battery_prompt_text)) },
        confirmButton = {
            TextButton(onClick = {
                dismissed = true
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + context.packageName)),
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
    /** The stories of the list this was opened from, so the reader can offer the next one. */
    val queue: List<List<Article>> = emptyList(),
) {
    fun withQueue(q: List<List<Article>>) = ArticleActions(context, scope, mode, onRead, q)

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
        runCatching {
            if (mode == OpenMode.BROWSER) context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            // Pulse's own browser (blocking ads when that's on), with a button for reading mode.
            else BrowserActivity.open(context, a.link, a)
        }
    }

    fun share(a: Article) {
        Interests.record(context, a, Interests.Signal.SHARE)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${a.title}\n${a.link}")
        context.startActivity(Intent.createChooser(send, null))
    }

    fun toggleSave(a: Article) = scope.launch {
        context.editApp { s ->
            if (s.saved.any { it.link == a.link }) s.copy(saved = s.saved.filter { it.link != a.link })
            else { Interests.record(context, a, Interests.Signal.SAVE); s.copy(saved = listOf(a) + s.saved) }
        }
    }

    fun mute(source: String) = scope.launch { context.editApp { it.copy(muted = (it.muted - source) + source) } }

    fun like(a: Article) = Interests.record(context, a, Interests.Signal.LIKE)
    fun dislike(a: Article) = Interests.record(context, a, Interests.Signal.DISLIKE)
}

@Composable
private fun App(s: AppSettings, opened: Article?, forceReader: Boolean = false, onOpened: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = androidx.activity.compose.LocalActivity.current
    // "screen" lets a link or a test open a page directly, e.g. settings.
    var screen by rememberSaveable {
        mutableStateOf(Screen.entries.find { it.name.equals(activity?.intent?.getStringExtra("screen"), true) } ?: Screen.NEWS)
    }
    var topicId by rememberSaveable { mutableStateOf(s.topics.first()) }
    // Bana özel always heads the menu.
    val topics = (listOf(ForYou.ID) + s.topics.filter { it != ForYou.ID }).mapNotNull { topicOf(it) }
    val topic = topics.find { it.id == topicId } ?: topics.first()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    var reading by remember { mutableStateOf<Article?>(null) }
    var readingOthers by remember { mutableStateOf(emptyList<Article>()) }
    var readingQueue by remember { mutableStateOf(emptyList<List<Article>>()) }
    // Stories that came out after the app was last left are marked new for this visit.
    val since = remember { s.lastSeen }
    newSince = since
    var backTo by rememberSaveable { mutableStateOf(Screen.NEWS) }
    val actions = remember(s.openMode) {
        ArticleActions(context, scope, s.openMode, onRead = { a, others, queue ->
            reading = a; readingOthers = others; readingQueue = queue
            if (screen != Screen.READER) backTo = screen
            screen = Screen.READER
        })
    }

    LaunchedEffect(opened) {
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
    var update by remember { mutableStateOf<Updates.Release?>(null) }
    LaunchedEffect(Unit) { update = Updates.newer(context) }
    UpdatePrompt(s, update)

    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(screen != Screen.NEWS && !drawer.isOpen) {
        screen = if (screen == Screen.READER) backTo else Screen.NEWS
    }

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
                        label = { Text(stringResource(R.string.tracking)) },
                        icon = { Icon(painterResource(R.drawable.ic_notification), null) },
                        selected = screen == Screen.TRACKING,
                        onClick = { go(Screen.TRACKING) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    NavigationDrawerItem(
                        label = { Text(stringResource(R.string.saved) + if (s.saved.isNotEmpty()) "  ${s.saved.size}" else "") },
                        icon = { Icon(painterResource(R.drawable.ic_saved), null) },
                        selected = screen == Screen.SAVED,
                        onClick = { go(Screen.SAVED) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    NavigationDrawerItem(
                        label = { Text(stringResource(R.string.download_offline)) },
                        icon = { Icon(painterResource(R.drawable.ic_download), null) },
                        selected = false,
                        onClick = {
                            Offline.now(context)
                            android.widget.Toast.makeText(context, R.string.downloading, android.widget.Toast.LENGTH_LONG).show()
                            scope.launch { drawer.close() }
                        },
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
                    val who by Account.user.collectAsState()
                    NavigationDrawerItem(
                        label = { Text(who?.email?.ifBlank { null } ?: stringResource(R.string.sign_in_menu)) },
                        icon = { Text("👤") },
                        selected = screen == Screen.ACCOUNT,
                        onClick = { go(Screen.ACCOUNT) },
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
        val playing by Briefing.state.collectAsState()
        Column(Modifier.fillMaxSize()) {
            val destinations = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            Box(Modifier.weight(1f).pageEntrance(screen).then(if (playing != null) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)) {
                destinations.SaveableStateProvider(screen.name) {
                    when (screen) {
                        Screen.NEWS -> NewsScreen(s, topic, actions, openMenu) { screen = Screen.SEARCH }
                        Screen.SEARCH -> SearchScreen(s, actions) { screen = Screen.NEWS }
                        Screen.SAVED -> SavedScreen(s, actions) { screen = Screen.NEWS }
                        Screen.SETTINGS -> AppSettingsScreen(s) { screen = Screen.NEWS }
                        Screen.TRACKING -> TrackingScreen(s, actions) { screen = Screen.NEWS }
                        Screen.ACCOUNT -> AccountScreen { screen = Screen.NEWS }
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
            NowPlayingBar()
        }
    }
}

/** Asks once per release, on opening, whether to update now; downloads and installs inside the app. */
@Composable
private fun UpdatePrompt(s: AppSettings, u: Updates.Release?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val p by Installer.progress.collectAsState()
    val failed by Installer.failed.collectAsState()
    var dismissed by remember { mutableStateOf(false) }
    if (p != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.update_downloading)) },
            text = { androidx.compose.material3.LinearProgressIndicator(progress = { (p ?: 0) / 100f }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = { Installer.cancel() }) { Text(stringResource(R.string.cancel)) }
            },
        )
        return
    }
    if (failed) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { Installer.failed.value = false },
            title = { Text(stringResource(R.string.update_failed)) },
            confirmButton = { TextButton(onClick = { Installer.failed.value = false }) { Text(stringResource(R.string.ok)) } },
        )
        return
    }
    // Downloaded while Pulse was in the background: offer to install it now.
    val readyFile by Installer.ready.collectAsState()
    readyFile?.let { f ->
        UpdateDialog(
            stringResource(R.string.update_downloaded), stringResource(R.string.update_ready_text),
            onInstall = { Installer.install(context, f) }, onLater = { Installer.ready.value = null },
        )
        return
    }
    // A new release is offered once when the app opens; after "Not now" it waits a day before asking again.
    val waited = System.currentTimeMillis() - s.updateAskedAt > 24 * 3_600_000L
    if (u == null || dismissed || !s.onboarded || (s.updateAskedFor >= u.number && !waited)) return
    fun asked() {
        dismissed = true
        scope.launch { context.editApp { it.copy(updateAskedFor = u.number, updateAskedAt = System.currentTimeMillis()) } }
    }
    UpdateDialog(
        stringResource(R.string.update_prompt_title),
        stringResource(R.string.update_prompt_text, u.number) + if (u.bytes > 0) "\n" + stringResource(R.string.update_size, u.size()) else "",
        onInstall = { asked(); Installer.start(context, u) }, onLater = { asked() },
    )
}

/** The update question in Pulse's own style: what's ready, then Install or Not now. */
@Composable
private fun UpdateDialog(title: String, text: String, onInstall: () -> Unit, onLater: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onLater) {
        androidx.compose.material3.Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(painterResource(R.drawable.ic_notification), null, Modifier.padding(14.dp).size(28.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Spacer(Modifier.height(16.dp))
                Text(title, style = MaterialTheme.typography.titleLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.update_install)) }
                TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.not_now)) }
            }
        }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewsScreen(
    s: AppSettings, topic: Topic, actions: ArticleActions, onMenu: () -> Unit,
    banner: @Composable () -> Unit = {}, onSearch: () -> Unit,
) {
    val context = LocalContext.current
    val tabs = s.tabs()
    // The page count follows the settings when countries are added or removed.
    val tabCount = androidx.compose.runtime.rememberUpdatedState(tabs.size)
    val pager = rememberPagerState(pageCount = { tabCount.value })
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column(Modifier.clickable(onClick = onMenu)) {
                        Text(topicName(topic))
                        val today = remember {
                            java.time.LocalDate.now().format(
                                java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL)
                                    .withLocale(java.util.Locale.getDefault()),
                            )
                        }
                        Text(today, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onMenu) { Icon(painterResource(R.drawable.ic_menu), stringResource(R.string.menu)) }
                },
                actions = {
                    IconButton(onClick = {
                        val r = tabs[pager.currentPage.coerceIn(0, tabs.lastIndex)]
                        val list = NewsCache.map[feedKey(topic.id, r, tabs, s.translate)]?.second.orEmpty().filter { s.shows(it) }
                        Briefing.start(context, Breaking.cluster(list, keepAll = true).map { it.first() }.take(15))
                    }) { Icon(painterResource(R.drawable.ic_listen), stringResource(R.string.listen_briefing)) }
                    Box {
                        var sortMenu by remember { mutableStateOf(false) }
                        IconButton(onClick = { sortMenu = true }) { Icon(painterResource(R.drawable.ic_sort), stringResource(R.string.sort)) }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            SortMode.entries.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text((if (m == s.sort) "✓  " else "     ") + stringResource(m.labelRes)) },
                                    onClick = {
                                        sortMenu = false
                                        scope.launch { context.editApp { it.copy(sort = m) } }
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onSearch) { Icon(painterResource(R.drawable.ic_search), stringResource(R.string.search)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            banner()
            if (topic.id != ForYou.ID) {
                val current = pager.currentPage.coerceIn(0, tabs.lastIndex)
                ScrollableTabRow(selectedTabIndex = current, edgePadding = 8.dp) {
                    tabs.forEachIndexed { i, r ->
                        Tab(
                            selected = i == current,
                            onClick = { scope.launch { pager.animateScrollToPage(i) } },
                            text = { Text("${r.flag} ${regionName(r)}") },
                        )
                    }
                    var adding by remember { mutableStateOf(false) }
                    Tab(selected = false, onClick = { adding = true }, icon = { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_country)) })
                    if (adding) AddCountryDialog(s.regions, onDismiss = { adding = false }) { r ->
                        adding = false
                        scope.launch { context.editApp { it.copy(regions = it.regions + r) } }
                    }
                }
            }
            if (topic.id == ForYou.ID) {
                FeedView(feedKey(topic.id, s.home, tabs, s.translate), s, actions) {
                    ForYou.build(context, s).let { l -> if (s.translate) Translate.list(context, l) else l }
                }
                return@Column
            }
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
                val r = tabs[page.coerceIn(0, tabs.lastIndex)]
                // Other countries' news in Turkish, unless the user chose the original languages.
                val translate = s.translate && r.lang != "tr"
                FeedView(feedKey(topic.id, r, tabs, s.translate), s, actions) { show ->
                    val list = if (topic.id == "TOP") Feeds.topWithOutlets(r, if (translate) { _ -> } else show) else Feeds.fetchTopic(r, topic)
                    if (translate) Translate.list(context, list) else list
                }
            }
        }
    }
}

/** Last loaded lists, in memory and on disk so the app opens with news even offline. */
private object NewsCache {
    val map = mutableMapOf<String, Pair<Long, List<Article>>>()

    private fun file(context: Context, key: String) =
        java.io.File(context.cacheDir, "feeds").apply { mkdirs() }.resolve(key.hashCode().toString() + ".txt")

    fun load(context: Context, key: String): Pair<Long, List<Article>>? = map[key] ?: runCatching {
        val f = file(context, key)
        if (!f.exists()) null else (f.lastModified() to decode(f.readText())).also { map[key] = it }
    }.getOrNull()

    fun save(context: Context, key: String, list: List<Article>, fresh: Boolean = true) {
        map[key] = (if (fresh) System.currentTimeMillis() else 0L) to list
        runCatching { file(context, key).apply { writeText(encode(list)); if (!fresh) setLastModified(0L) } }
    }
}

/** Loads a list, keeps it for 3 minutes, and refreshes on pull and whenever the app comes back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedView(
    key: String, s: AppSettings, actions: ArticleActions,
    /** Loads the list; may show a first part early through its argument. */
    fetch: suspend (show: (List<Article>) -> Unit) -> List<Article>,
) {
    val context = LocalContext.current
    var articles by remember(key) { mutableStateOf(NewsCache.map[key]?.second) }
    var loading by remember(key) { mutableStateOf(false) }
    var failed by remember(key) { mutableStateOf(false) }
    var force by remember(key) { mutableStateOf(false) }
    var reload by remember(key) { mutableIntStateOf(0) }

    // Coming back to the app checks again, so the list is never older than a few minutes.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner, key) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) reload++
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(key, reload) {
        val cached = NewsCache.load(context, key)
        if (articles == null && cached != null) articles = cached.second
        if (!force && cached != null && System.currentTimeMillis() - cached.first < 3 * 60_000) {
            loading = false
            failed = false
            return@LaunchedEffect
        }
        force = false
        loading = true; failed = false
        runCatching {
            fetch { early ->
                if (articles == null) {
                    articles = early
                    // Kept for offline use too, marked old so it's refreshed next time.
                    NewsCache.save(context, key, early, fresh = false)
                }
            }
        }
            .onSuccess { NewsCache.save(context, key, it); articles = it }
            .onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                failed = articles.isNullOrEmpty()
            }
        loading = false
    }

    PullToRefreshBox(
        isRefreshing = loading && articles != null,
        onRefresh = { force = true; reload++ },
        modifier = Modifier.fillMaxSize(),
    ) {
        val list = articles?.filter { s.shows(it) }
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
private fun ArticleList(
    list: List<Article>, s: AppSettings, actions: ArticleActions, featureFirst: Boolean = true,
    sort: SortMode = s.sort,
) {
    val read = remember(s.read) { s.read.toHashSet() }
    val saved = remember(s.saved) { s.saved.map { it.link }.toHashSet() }
    // One card per story: the same story from several outlets is folded under the first.
    // Grouping runs off the main thread so long lists scroll smoothly.
    val context = LocalContext.current
    val learned by Interests.version.collectAsState()
    val learn = s.personalize && featureFirst
    // Main list in the chosen order, and the stories the user tends to skip, kept in the background.
    val split by produceState(initialValue = list.map { listOf(it) } to emptyList<List<Article>>(), list, sort, learned, learn) {
        value = withContext(Dispatchers.Default) {
            Interests.load(context)
            val c = Breaking.cluster(list, keepAll = true)
            val sorted = when (sort) {
                SortMode.TOP -> c
                // Most covered first: the more outlets run a story, the bigger it is.
                SortMode.POPULAR -> c.sortedWith(
                    compareByDescending<List<Article>> { st -> st.map { it.source }.distinct().size }
                        .thenByDescending { st -> st.maxOf { it.time } },
                )
                SortMode.RECENT -> c.sortedByDescending { st -> st.maxOf { it.time } }
            }
            if (!learn) sorted to emptyList()
            // Widely covered stories (4+ outlets) never go to the background.
            else sorted.partition { st -> Interests.score(st.first()) > -2.5f || st.map { it.source }.distinct().size >= 4 }
        }
    }
    val (stories, quiet) = split
    // "Much talked about": run by 4+ outlets at once, or among the first 5 of Google's top stories.
    val googleTop = remember(list) { list.filter { GoogleLinks.isGoogle(it.link) }.take(5).map { it.link }.toSet() }
    fun hot(st: List<Article>) = featureFirst &&
        (st.map { it.source }.filter { it.isNotBlank() }.distinct().size >= 4 || st.any { it.link in googleTop })
    var showQuiet by remember(list) { mutableStateOf(false) }
    val listActions = remember(actions, stories, quiet) { actions.withQueue(stories + quiet) }
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(stories) { i, story ->
            val a = story.first()
            val forYou = learn && Interests.score(a) >= 2.5f
            ArticleRow(a, featureFirst && i == 0, a.link in read, a.link in saved, listActions, story.drop(1), s.showImages, forYou, i == 0 && hot(story))
            if ((i + 1) % Ads.EVERY == 0) NativeAdSlot()
        }
        if (quiet.isNotEmpty()) {
            item {
                Text(
                    stringResource(if (showQuiet) R.string.less_relevant_hide else R.string.less_relevant_show, quiet.size),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().clickable { showQuiet = !showQuiet }.padding(16.dp),
                )
            }
            if (showQuiet) itemsIndexed(quiet) { _, story ->
                val a = story.first()
                Box(Modifier.alpha(0.7f)) {
                    ArticleRow(a, false, a.link in read, a.link in saved, listActions, story.drop(1), s.showImages)
                }
            }
        }
    }
}

/** Set once per visit by the app screen: stories newer than this are new to the reader. */
private var newSince = 0L

@Composable
private fun ArticleRow(
    a: Article, featured: Boolean, read: Boolean, saved: Boolean, actions: ArticleActions,
    others: List<Article> = emptyList(),
    showImages: Boolean = true,
    /** Matches what the user likes; gets a small mark. */
    forYou: Boolean = false,
    /** Much talked about right now. */
    hot: Boolean = false,
) = Column(Modifier.fillMaxWidth()) {
    var expanded by remember(a.link) { mutableStateOf(false) }
    // A story's picture can come from any outlet that covered it.
    val image = if (showImages) (listOf(a) + others).firstOrNull { it.image.isNotBlank() }?.image else null
    if (featured && image != null) {
        AsyncImage(
            model = image, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)
                .aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)).clickable { actions.open(a, others) },
        )
    }
    Row(
        Modifier.fillMaxWidth().clickable { actions.open(a, others) }.padding(start = 16.dp, top = 15.dp, bottom = 15.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f).alpha(if (read) 0.72f else 1f)) {
            val meta = listOf(if (forYou) "★ " + a.source else a.source, timeAgo(a.time)).filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val icon = (listOf(a) + others).firstOrNull { it.icon.isNotBlank() }?.icon
                    if (icon != null) {
                        AsyncImage(
                            model = icon, contentDescription = null,
                            modifier = Modifier.padding(end = 6.dp).size(16.dp).clip(RoundedCornerShape(4.dp)),
                        )
                    }
                    if (!read && newSince > 0 && a.time > newSince) {
                        Box(
                            Modifier.padding(end = 6.dp).size(8.dp).clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFFFF5A4E)),
                        )
                    }
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (hot) {
                Text(
                    stringResource(R.string.trending),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(top = 6.dp)
                        .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Text(
                a.title,
                style = if (featured) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
            val sources = others.map { it.source }.filter { it.isNotBlank() && it != a.source }.distinct()
            if (sources.isNotEmpty()) {
                Text(
                    stringResource(R.string.more_outlets, sources.size) + "  " + if (expanded) "▲" else "▼",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 6.dp).clickable { expanded = !expanded },
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column {
                    others.forEach { o ->
                        Column(
                            Modifier.fillMaxWidth().clickable { actions.open(o, listOf(a) + others - o) }
                                .padding(top = 8.dp),
                        ) {
                            Text(o.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(o.title, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        if (!featured && image != null) {
            AsyncImage(
                model = image, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp).size(width = 92.dp, height = 70.dp)
                    .clip(RoundedCornerShape(12.dp)),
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
                DropdownMenuItem(text = { Text(stringResource(R.string.more_like_this)) }, onClick = { menu = false; actions.like(a) })
                DropdownMenuItem(text = { Text(stringResource(R.string.less_like_this)) }, onClick = { menu = false; actions.dislike(a) })
                if (a.source.isNotBlank()) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.hide_source, a.source)) },
                        onClick = { menu = false; actions.mute(a.source) },
                    )
                }
            }
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchScreen(s: AppSettings, actions: ArticleActions, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var region by rememberSaveable { mutableStateOf(s.home) }
    var window by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (submitted.isBlank()) focus.requestFocus() }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                title = {
                    TextField(
                        value = query,
                        onValueChange = {
                            query = it
                            if (it.isBlank()) submitted = ""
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
                        keyboardActions = KeyboardActions(onSearch = {
                            submitted = query.trim()
                            if (submitted.isNotEmpty()) keyboard?.hide()
                        }),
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
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(listOf("" to R.string.any_time, "1d" to R.string.past_day, "7d" to R.string.past_week)) { (w, label) ->
                    FilterChip(selected = w == window, onClick = { window = w }, label = { Text(stringResource(label)) })
                }
            }
            if (submitted.isBlank()) {
                Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) { Hint(stringResource(R.string.search_prompt)) }
            } else {
                val q = submitted
                val r = region
                val w = window
                FeedView("search|${r.name}|$w|$q", s, actions) { Feeds.search(r, q, w.ifEmpty { null }) }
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
            if (s.alertWords.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) { Hint(stringResource(R.string.tracking_empty)) }
            } else {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Hint(s.alertWords.joinToString(" · ")) }
                val words = s.alertWords
                val r = s.home
                FeedView("track|${r.name}|${words.joinToString(",")}", s, actions) {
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
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (s.saved.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) { Hint(stringResource(R.string.saved_empty)) }
            } else {
                ArticleList(s.saved, s, actions, featureFirst = false, sort = SortMode.TOP)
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
    // A short list of groups; each opens its own page.
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(page != null) { page = null }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(SETTINGS_PAGES.find { it.first == page }?.let { stringResource(it.second) } ?: stringResource(R.string.settings)) },
                navigationIcon = { BackButton { if (page != null) page = null else onBack() } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().pageEntrance(page)
                .verticalScroll(key(page) { rememberScrollState() }).padding(horizontal = 16.dp)
        ) {
            run {
                if (page == null) SettingsMenu { page = it }
                if (page == "ACCOUNT") AccountPage()
                if (showsPage(page, "OUTLETS")) {
                    SectionTitle(stringResource(R.string.home_country))
                    Hint(stringResource(R.string.home_country_hint))
                    ChoiceChips(Region.entries, s.home, { "${it.flag} ${regionName(it)}" }, { r -> edit { it.copy(home = r) } })

                    SectionTitle(stringResource(R.string.countries))
                    Hint(stringResource(R.string.app_countries_hint))
                    RegionPicker(s.regions) { l -> edit { it.copy(regions = l) } }

                    SectionTitle(stringResource(R.string.translate_title))
                    ChoiceChips(listOf(true, false), s.translate, { stringResource(if (it) R.string.translate_tr else R.string.translate_off) }, { v -> edit { it.copy(translate = v) } })
                    Hint(stringResource(R.string.translate_hint))

                    SectionTitle(stringResource(R.string.sources))
                    Hint(stringResource(R.string.sources_hint))
                    s.tabs().forEach { r ->
                        val outlets = Feeds.outlets(r)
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
                    AddOutlet(s) { line -> edit { it.copy(customOutlets = it.customOutlets.filterNot { l -> l == line } + line) } }
                    if (s.customOutlets.isNotEmpty()) {
                        Hint(stringResource(R.string.your_outlets))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            s.customMap().forEach { (r, list) ->
                                list.forEach { p ->
                                    FilterChip(
                                        selected = true,
                                        onClick = { edit { it.copy(customOutlets = it.customOutlets - customLine(r, p)) } },
                                        label = { Text("${r.flag} ${p.name}  ✕") },
                                    )
                                }
                            }
                        }
                    }
                    val outletNames = remember(s.customOutlets) { (PUBLISHERS.values.flatten() + s.customMap().values.flatten()).map { it.name }.toSet() }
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
                }
                if (showsPage(page, "TOPICS")) {
                    SectionTitle(stringResource(R.string.topics))
                    Hint(stringResource(R.string.app_topics_hint))
                    TopicPicker(s.topics) { l -> edit { it.copy(topics = l) } }

                    SectionTitle(stringResource(R.string.muted_words))
                    Hint(stringResource(R.string.muted_words_hint))
                    WordEditor(
                        s.mutedWords,
                        onRemove = { w -> edit { it.copy(mutedWords = it.mutedWords - w) } },
                        onAdd = { w -> edit { if (w in it.mutedWords) it else it.copy(mutedWords = it.mutedWords + w) } },
                    )
                }
                if (showsPage(page, "READING")) {
                    SectionTitle(stringResource(R.string.open_with))
                    ChoiceChips(OpenMode.entries, s.openMode, { stringResource(it.labelRes) }, { v -> edit { it.copy(openMode = v) } })

                    SwitchRow(stringResource(R.string.reading_default), s.readingDefault) { v -> edit { it.copy(readingDefault = v) } }
                    Hint(stringResource(R.string.reading_default_hint))
                    SwitchRow(stringResource(R.string.show_images), s.showImages) { v -> edit { it.copy(showImages = v) } }
                    SwitchRow(stringResource(R.string.ai_summary_switch), s.aiSummary) { v -> edit { it.copy(aiSummary = v) } }
                    Hint(stringResource(R.string.ai_summary_hint))
                    SwitchRow(stringResource(R.string.ad_block), s.adBlock) { v -> edit { it.copy(adBlock = v) } }
                    Hint(stringResource(R.string.ad_block_hint))
                }
                if (showsPage(page, "AUDIO")) {
                    if (Morning.SHOWN) {
                    SectionTitle(stringResource(R.string.morning))
                    SwitchRow(stringResource(R.string.morning_switch), s.morning) { v -> edit { it.copy(morning = v) } }
                    Hint(stringResource(R.string.morning_hint))
                    }
                    if (Morning.SHOWN && s.morning) {
                        Text(stringResource(R.string.morning_time), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
                        OutlinedButton(onClick = {
                            TimePickerDialog(context, { _, h, m -> edit { it.copy(morningTime = h * 60 + m) } }, s.morningTime / 60, s.morningTime % 60, true).show()
                        }) { Text(timeLabel(s.morningTime)) }
                        Text(stringResource(R.string.morning_length), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
                        ChoiceChips(listOf(5, 10, 15), s.morningMinutes, { stringResource(R.string.minutes_n, it) }, { v -> edit { it.copy(morningMinutes = v) } })
                    }
                    SectionTitle(stringResource(R.string.voice_title))
                    ChoiceChips(VoiceEngine.entries, s.voice, { stringResource(it.labelRes) }, { v ->
                        edit { it.copy(voice = v) }; Speech.scheduleDownload(context)
                    })
                    if (s.voice == VoiceEngine.YAZGI) {
                        Text(stringResource(R.string.voice_speaker), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
                        val speakers = listOf("female-04", "female-01", "female-02", "female-03", "male-01", "male-02", "male-03", "male-04")
                        ChoiceChips(speakers, s.speaker, { it.replace("female-0", "Kadın ").replace("male-0", "Erkek ") }, { v -> edit { it.copy(speaker = v) } })
                    }
                    val voiceReady = when (s.voice) {
                        VoiceEngine.YAZGI -> YazgiVoice.ready(context)
                        VoiceEngine.EMA -> EmaVoice.ready(context)
                        VoiceEngine.PHONE -> true
                    }
                    if (s.voice != VoiceEngine.PHONE) Hint(
                        stringResource(if (voiceReady) R.string.voice_ready else R.string.voice_waiting) + ". " +
                            stringResource(R.string.voice_hint, YazgiFiles.MEGABYTES),
                    )
                    SectionTitle(stringResource(R.string.listen_speed))
                    ChoiceChips(Voice.SPEEDS, s.speechRate, { speedLabel(it) }, { v -> edit { it.copy(speechRate = v) } })
                    SectionTitle(stringResource(R.string.briefing_length))
                    ChoiceChips(BriefingLength.entries, s.briefingLength, { stringResource(it.labelRes) }, { v -> edit { it.copy(briefingLength = v) } })
                }
                if (showsPage(page, "NOTIFICATIONS")) {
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
                        SwitchRow(stringResource(R.string.quiet_nights), s.quietNights) { v -> edit { it.copy(quietNights = v) } }
                        Text(stringResource(R.string.breaking_countries), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                        RegionPicker(s.breakingRegions) { l -> edit { it.copy(breakingRegions = l) } }
                        Text(stringResource(R.string.alert_sensitivity), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
                        ChoiceChips(Sensitivity.entries, s.sensitivity, { stringResource(it.labelRes) }, { v -> edit { it.copy(sensitivity = v) } })
                        SwitchRow(stringResource(R.string.single_breaking), s.singleBreaking) { v -> edit { it.copy(singleBreaking = v) } }
                        Hint(stringResource(R.string.single_breaking_hint))
                        SectionTitle(stringResource(R.string.alerts_per_hour))
                        ChoiceChips(listOf(1, 2, 3, 5, 10), s.alertsPerHour, { "$it" }, { v -> edit { it.copy(alertsPerHour = v) } })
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
                }
                if (showsPage(page, "LOOK")) {
                    if (Build.VERSION.SDK_INT >= 33) {
                        SectionTitle(stringResource(R.string.language))
                        var lang by remember { mutableStateOf(appLanguage(context).take(2)) }
                        ChoiceChips(
                            listOf("", "en", "tr"), lang,
                            { if (it.isEmpty()) stringResource(R.string.lang_phone) else if (it == "en") "English" else "Türkçe" },
                            { lang = it; setAppLanguage(context, it) },
                        )
                    }

                    SectionTitle(stringResource(R.string.theme))
                    ChoiceChips(AppThemeMode.entries, s.theme, { stringResource(it.labelRes) }, { v -> edit { it.copy(theme = v) } })
                }
                if (showsPage(page, "OFFLINE")) {
                    SwitchRow(stringResource(R.string.offline_auto), s.offlineAuto) { v -> edit { it.copy(offlineAuto = v) } }
                    Hint(stringResource(R.string.offline_hint))

                    SectionTitle(stringResource(R.string.background))
                    val power = remember { context.getSystemService(PowerManager::class.java) }
                    var unlimited by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
                    val battery = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                        unlimited = power.isIgnoringBatteryOptimizations(context.packageName)
                    }
                    Hint(stringResource(if (unlimited) R.string.battery_ok else R.string.battery_limited))
                    if (!unlimited) {
                        OutlinedButton(onClick = {
                            runCatching {
                                battery.launch(
                                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + context.packageName))
                                )
                            }
                        }) { Text(stringResource(R.string.battery_button)) }
                    }
                }
                if (showsPage(page, "WIDGET")) {
                    SectionTitle(stringResource(R.string.widget))
                    Hint(stringResource(R.string.widget_hint))
                }
                if (showsPage(page, "PERSONAL")) {
                    SectionTitle(stringResource(R.string.set_personal))
                    SwitchRow(stringResource(R.string.personalize_switch), s.personalize) { v -> edit { it.copy(personalize = v) } }
                    Hint(stringResource(R.string.personalize_hint))
                    val v by Interests.version.collectAsState()
                    val (liked, disliked) = remember(v) { Interests.load(context); Interests.summary() }
                    fun label(k: String) = PRESET_TOPICS.find { it.id == k }?.labelRes?.let { context.getString(it) } ?: k
                    SectionTitle(stringResource(R.string.you_like))
                    Hint(if (liked.isEmpty()) stringResource(R.string.nothing_yet) else liked.joinToString(", ") { label(it) })
                    SectionTitle(stringResource(R.string.you_skip))
                    Hint(if (disliked.isEmpty()) stringResource(R.string.nothing_yet) else disliked.joinToString(", ") { label(it) })
                    OutlinedButton(onClick = { Interests.reset(context) }, modifier = Modifier.padding(top = 12.dp)) {
                        Text(stringResource(R.string.reset_learning))
                    }
                }
                if (showsPage(page, "ABOUT")) {
                    SectionTitle(stringResource(R.string.about))
                    var checking by remember { mutableStateOf(false) }
                    // null: not checked yet; else the newest release, or a failed check.
                    var latest by remember { mutableStateOf<Result<Updates.Release>?>(null) }
                    val mine = Updates.current(context).toInt()
                    Hint(stringResource(R.string.version, mine))
                    OutlinedButton(enabled = !checking, onClick = {
                        checking = true
                        scope.launch {
                            latest = Updates.latest()?.let { Result.success(it) } ?: Result.failure(IllegalStateException())
                            checking = false
                        }
                    }) { Text(stringResource(if (checking) R.string.checking else R.string.check_updates)) }
                    latest?.let { res ->
                        val u = res.getOrNull()
                        val (text, tone) = when {
                            u == null -> stringResource(R.string.update_check_failed) to MaterialTheme.colorScheme.error
                            u.number > mine -> stringResource(R.string.update_available, mine, u.number) to MaterialTheme.colorScheme.primary
                            else -> stringResource(R.string.update_latest, mine) to MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        androidx.compose.material3.Surface(
                            shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(text, color = tone, style = MaterialTheme.typography.bodyMedium)
                                if (u != null && u.number > mine) {
                                    Button(onClick = { Installer.start(context, u) }, modifier = Modifier.padding(top = 8.dp)) {
                                        Text(stringResource(R.string.update_now))
                                    }
                                }
                            }
                        }
                    }
                    AdFreeSection()
                    var licenses by remember { mutableStateOf(false) }
                    TextButton(onClick = { licenses = true }, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.licenses)) }
                    if (licenses) LicensesDialog { licenses = false }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** Ad-free Pulse: monthly or yearly, through Google Play; and the ads privacy choices where the law asks for them. */
@Composable
private fun AdFreeSection() {
    val context = LocalContext.current
    val adFree by Premium.adFree.collectAsState()
    val plans by Premium.plans.collectAsState()
    SectionTitle(stringResource(R.string.ad_free_title))
    if (adFree) { Hint(stringResource(R.string.ad_free_active)); return }
    Hint(stringResource(R.string.ad_free_hint))
    if (plans.isEmpty()) { Hint(stringResource(R.string.ad_free_unavailable)) } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            plans[Premium.MONTHLY]?.let { (_, price) ->
                OutlinedButton(onClick = { (context as? Activity)?.let { Premium.buy(it, Premium.MONTHLY) } }) { Text(stringResource(R.string.ad_free_monthly, price)) }
            }
            plans[Premium.YEARLY]?.let { (_, price) ->
                Button(onClick = { (context as? Activity)?.let { Premium.buy(it, Premium.YEARLY) } }) { Text(stringResource(R.string.ad_free_yearly, price)) }
            }
        }
    }
    if (Ads.privacyOptionsRequired()) TextButton(onClick = { (context as? Activity)?.let { Ads.showPrivacyOptions(it) } }) {
        Text(stringResource(R.string.ad_privacy))
    }
}

/** Type a news site's address; Pulse finds its feed and adds it to a country's outlets. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddOutlet(s: AppSettings, onAdd: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var site by remember { mutableStateOf("") }
    var region by remember { mutableStateOf(s.tabs().firstOrNull { it != Region.WORLD } ?: s.home) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val added = stringResource(R.string.outlet_added)
    val none = stringResource(R.string.outlet_not_found)
    SectionTitle(stringResource(R.string.add_outlet))
    ChoiceChips(s.tabs(), region, { "${it.flag} ${regionName(it)}" }, { region = it })
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = site, onValueChange = { site = it.take(80); note = null },
            label = { Text(stringResource(R.string.outlet_site)) }, singleLine = true,
            modifier = Modifier.weight(1f),
        )
        TextButton(enabled = site.isNotBlank() && !busy, onClick = {
            busy = true; note = null
            scope.launch {
                val p = Feeds.discover(site, region)
                busy = false
                if (p == null) note = none else {
                    onAdd(customLine(region, p)); site = ""
                    note = added.format(p.name)
                }
            }
        }) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.add)) }
    }
    note?.let { Hint(it) }
}

/** Settings groups: id, title, what's inside. */
private val SETTINGS_PAGES = listOf(
    Triple("OUTLETS", R.string.set_outlets, R.string.set_outlets_sub),
    Triple("TOPICS", R.string.set_topics, R.string.set_topics_sub),
    Triple("READING", R.string.set_reading, R.string.set_reading_sub2),
    Triple("NOTIFICATIONS", R.string.set_notifications, R.string.set_notifications_sub),
    Triple("PERSONAL", R.string.set_personal, R.string.set_personal_sub),
    Triple("ACCOUNT", R.string.set_account, R.string.set_account_sub),
    Triple("GENERAL", R.string.set_general, R.string.set_general_sub),
)

/** Which parts each settings page holds; the update check sits under the list itself. */
private fun showsPage(page: String?, part: String) = when (part) {
    "AUDIO" -> page == "READING"
    "LOOK", "OFFLINE", "WIDGET" -> page == "GENERAL"
    "ABOUT" -> page == null
    else -> page == part
}

/** Animate only the incoming surface so outgoing screens cannot keep collecting or handling back. */
@Composable
private fun Modifier.pageEntrance(route: Any?): Modifier {
    val progress = remember(route) { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(190)) }
    return graphicsLayer {
        alpha = progress.value
        translationY = 10.dp.toPx() * (1f - progress.value)
    }
}

@Composable
private fun SettingsMenu(onOpen: (String) -> Unit) {
    Column(
        Modifier.padding(vertical = 8.dp).clip(RoundedCornerShape(20.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SETTINGS_PAGES.forEach { (id, title, sub) ->
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).clickable { onOpen(id) }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(sub), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The account page, opened from the side menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.set_account)) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            AccountPage()
            Spacer(Modifier.height(32.dp))
        }
    }
}
