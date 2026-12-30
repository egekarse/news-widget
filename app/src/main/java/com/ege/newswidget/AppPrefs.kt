package com.ege.newswidget

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

val Context.appStore by preferencesDataStore("app")

enum class AppThemeMode(val labelRes: Int) {
    // Keep the persisted key for automatic light/dark mode.
    WALLPAPER(R.string.theme_system), LIGHT(R.string.theme_light), DARK(R.string.theme_dark), BLACK(R.string.theme_black),
}

/** How many different outlets must run a story within the hour for an alert. */
enum class Sensitivity(val labelRes: Int, val outlets: Int) {
    LOW(R.string.sens_low, 5), NORMAL(R.string.sens_normal, 4), HIGH(R.string.sens_high, 3),
}

enum class OpenMode(val labelRes: Int) {
    IN_APP(R.string.open_in_app_browser), READER(R.string.open_reader), BROWSER(R.string.open_browser),
}

/** How the news lists are ordered. */
enum class SortMode(val labelRes: Int) {
    TOP(R.string.sort_top), POPULAR(R.string.sort_popular), RECENT(R.string.sort_recent),
}

/** Keep each card's visible date in sync with its position when sorting by time. */
internal fun SortMode.orderStories(stories: List<List<Article>>): List<List<Article>> = when (this) {
    SortMode.TOP -> stories
    SortMode.POPULAR -> stories.sortedWith(
        compareByDescending<List<Article>> { group -> group.map { it.source }.filter(String::isNotBlank).distinct().size }
            .thenByDescending { group -> group.maxOf { it.time } },
    )
    SortMode.RECENT -> stories.map { group -> group.sortedByDescending { it.time } }
        .sortedByDescending { it.first().time }
}

/** How much of each story the audio briefing reads. */
enum class BriefingLength(val labelRes: Int) {
    HEADLINES(R.string.length_headlines), SHORT(R.string.length_short), FULL(R.string.length_full),
}

/** Which voice reads aloud. The natural voices run on the phone; the phone's own voice is the fallback. */
enum class VoiceEngine(val labelRes: Int) {
    YAZGI(R.string.voice_yazgi), EMA(R.string.voice_ema), PHONE(R.string.voice_phone),
}

enum class ReaderFont(val labelRes: Int) { SANS(R.string.font_sans), SERIF(R.string.font_serif) }

/** Reader colors: the app's own, or fixed background and text. */
enum class ReaderTheme(val labelRes: Int, val bg: Long?, val fg: Long?) {
    APP(R.string.rtheme_app, null, null),
    PAPER(R.string.theme_paper, 0xFFF4ECD8, 0xFF3B2F2F),
    DARK(R.string.theme_dark, 0xFF1E1E1E, 0xFFE3E3E3),
    BLACK(R.string.theme_black, 0xFF000000, 0xFFDADADA),
}

/** The language of the news (davranis.md, 1): Türkiye's Turkish feeds, the English international ones, or both. */
enum class ContentLanguage(val labelRes: Int, val editions: List<Region>) {
    TR(R.string.content_language_tr, listOf(Region.TURKIYE)),
    EN(R.string.content_language_en, listOf(Region.WORLD)),
    BOTH(R.string.content_language_both, listOf(Region.TURKIYE, Region.WORLD)),
}

data class AppSettings(
    val home: Region = Region.TURKIYE,
    val regions: List<Region> = listOf(Region.TURKIYE),
    val topics: List<String> = listOf(
        "TOP", LATEST, "WORLD", "s:economy", "BUSINESS", "TECHNOLOGY", "SCIENCE", "HEALTH", "SPORTS", "ENTERTAINMENT",
    ),
    val theme: AppThemeMode = AppThemeMode.WALLPAPER,
    val appTextSize: AppTextSize = AppTextSize.NORMAL,
    val openMode: OpenMode = OpenMode.IN_APP,
    val mutedWords: List<String> = emptyList(),
    val readerScale: Int = 100,
    /** Listening speed in percent, for the reader and the audio briefing. */
    val speechRate: Int = 100,
    val briefingLength: BriefingLength = BriefingLength.SHORT,
    val sort: SortMode = SortMode.TOP,
    /** Outlets the user added by their website: "REGION<tab>name<tab>feed address" per line. */
    val customOutlets: List<String> = emptyList(),
    val density: Int = 1,
    val showImages: Boolean = true,
    /** No breaking alerts from 23:00 to 07:00. */
    val quietNights: Boolean = true,
    val onboarded: Boolean = false,
    /** Open stories as text only, instead of with their pictures. */
    val readingDefault: Boolean = false,
    val readerFont: ReaderFont = ReaderFont.SERIF,
    val readerTheme: ReaderTheme = ReaderTheme.APP,
    val breaking: Boolean = true,
    val breakingRegions: List<Region> = listOf(Region.TURKIYE),
    val alertWords: List<String> = emptyList(),
    val sensitivity: Sensitivity = Sensitivity.NORMAL,
    val muted: List<String> = emptyList(),
    val saved: List<Article> = emptyList(),
    val read: List<String> = emptyList(),
    val alertsFrom: Long = 0L,
    val notified: List<String> = emptyList(),
    /** Also alert for one outlet's own "son dakika" story, not only stories many outlets carry. */
    val singleBreaking: Boolean = false,
    /** At most this many breaking alerts in any hour. */
    val alertsPerHour: Int = 3,
    /** When recent alerts went out, to keep to that limit. */
    val alertTimes: List<Long> = emptyList(),
    val askedNotif: Boolean = false,
    val digest: Boolean = true,
    /** "Öne çıkanlar": up to three widely carried stories a day. */
    val highlights: Boolean = true,
    val digestTimes: List<Int> = listOf(12 * 60, 21 * 60),
    /** null means the country the phone is in. */
    val digestRegion: Region? = null,
    val lastDigestAt: Long = 0L,
    /** When "Öne çıkan" notifications went out, to keep to the daily limit and the time between them. */
    val highlightTimes: List<Long> = emptyList(),
    /** Notifications of chosen categories, "time|category", to keep to their daily limits ([TopicAlerts]). */
    val topicAlerts: List<String> = emptyList(),
    /** What the last single-story notifications said, "time|headline", so the digest doesn't repeat it right away. */
    val sentStories: List<String> = emptyList(),
    /** When the app was last left; stories newer than this get a "new" dot. */
    val lastSeen: Long = 0L,
    /** When the app last asked to turn off battery saving for it; asks again after 3 days. */
    val batteryAskedAt: Long = 0L,
    /** The release the update prompt was last shown for, so it asks once per release. */
    val updateAskedFor: Int = 0,
    val updateAskedAt: Long = 0L,
    /** Learn what the user likes and put the rest in the background. */
    val personalize: Boolean = true,
    /** Block ads and trackers in Pulse's own browser. */
    /** Off unless the user turns it on (Dec 30, copyright review): outlets live on their ads. A new key, so the old
     *  default "on", here and in the account's copy, is set aside once. */
    val adBlock: Boolean = false,
    /** A short summary by Gemini at the top of articles. */
    val aiSummary: Boolean = true,
    val summaryLanguage: String = "",
    /** A spoken briefing of the last 24 hours, made from what the user follows, ready each morning. */
    val morning: Boolean = true,
    /** When it's made, in minutes after midnight. */
    val morningTime: Int = 6 * 60 + 30,
    /** About how long it runs. */
    val morningMinutes: Int = 10,
    /** The voice for everything read aloud; Turkish only for the natural voices. */
    val voice: VoiceEngine = VoiceEngine.YAZGI,
    val international: Boolean = false,
    val digestSeen: List<String> = emptyList(),
    val contentLanguage: ContentLanguage = ContentLanguage.TR,
) {
    /** Home country first, then the others in list order. */
    fun tabs(): List<Region> = (listOf(home) + regions).filterNot { it == Region.WORLD }.distinct().ifEmpty { listOf(Region.TURKIYE) }

    /** Hides stories from muted sources or with muted words. */
    private val blockedTerms by lazy { mutedWords.map(Breaking::norm) }
    fun shows(a: Article): Boolean = allows(a) && !Classify.hidden(a, topics)

    /** A story with a followed word passes the category filter; muted sources and words still apply. */
    fun showsStory(story: List<Article>, a: Article = story.first()): Boolean =
        if (alertWords.isNotEmpty() && story.any { s -> alertWords.any { Breaking.follows(s.title, it) } }) allows(a) else shows(a)

    /** For words the reader follows: muted sources and words still hide a story, switched-off categories don't. */
    fun allows(a: Article): Boolean {
        if (a.source in muted) return false
        if (mutedWords.isNotEmpty()) {
            val title = Breaking.norm(a.title)
            if (blockedTerms.any { title.contains(it) }) return false
        }
        return true
    }
}

private object AK {
    val home = stringPreferencesKey("home")
    val regions = stringPreferencesKey("regions")
    val topics = stringPreferencesKey("topics")
    val theme = stringPreferencesKey("theme")
    val appTextSize = stringPreferencesKey("app_text_size")
    // The shared design's smaller type (OLCULER.md): new keys on this phone only, the old ones stay for older versions.
    val appTextSizeV2 = stringPreferencesKey("app_text_size_v2")
    val readerScaleV2 = intPreferencesKey("reader_scale_v2")
    val sharedDesign = booleanPreferencesKey("shared_design_v1")
    val openMode = stringPreferencesKey("open_mode")
    val openModeV2 = booleanPreferencesKey("open_mode_v2")
    val mutedWords = stringPreferencesKey("muted_words")
    val readerScale = intPreferencesKey("reader_scale")
    val speechRate = intPreferencesKey("speech_rate")
    val briefingLength = stringPreferencesKey("briefing_length")
    val sort = stringPreferencesKey("sort")
    val customOutlets = stringPreferencesKey("custom_outlets")
    val density = intPreferencesKey("feed_density")
    val showImages = booleanPreferencesKey("show_images")
    val offlineAuto = booleanPreferencesKey("offline_auto")
    val offlineTime = intPreferencesKey("offline_time")
    val downloaded = stringPreferencesKey("downloaded_daily")
    val quietNights = booleanPreferencesKey("quiet_nights")
    val onboarded = booleanPreferencesKey("onboarded")
    val readingDefault = booleanPreferencesKey("reading_default")
    val readerFont = stringPreferencesKey("reader_font")
    val readerSpacing = stringPreferencesKey("reader_spacing")
    val readerTheme = stringPreferencesKey("reader_theme")
    val breaking = booleanPreferencesKey("breaking")
    val breakingRegions = stringPreferencesKey("breaking_regions")
    val alertWords = stringPreferencesKey("alert_words")
    val sensitivity = stringPreferencesKey("sensitivity")
    val muted = stringPreferencesKey("muted")
    val saved = stringPreferencesKey("saved")
    val read = stringPreferencesKey("read")
    val alertsFrom = longPreferencesKey("alerts_from")
    val notified = stringPreferencesKey("notified")
    val singleBreaking = booleanPreferencesKey("single_breaking")
    val alertsPerHour = intPreferencesKey("alerts_per_hour")
    val alertTimes = stringPreferencesKey("alert_times")
    val highlightTimes = stringPreferencesKey("highlight_times")
    val topicAlerts = stringPreferencesKey("topic_alerts")
    val sentStories = stringPreferencesKey("sent_stories")
    val askedNotif = booleanPreferencesKey("asked_notif")
    val digest = booleanPreferencesKey("digest")
    val highlights = booleanPreferencesKey("highlights")
    val digestTimes = stringPreferencesKey("digest_times")
    val digestRegion = stringPreferencesKey("digest_region")
    val lastDigestAt = longPreferencesKey("last_digest_at")
    val lastSeen = longPreferencesKey("last_seen")
    val batteryAskedAt = longPreferencesKey("battery_asked_at")
    val updateAskedFor = intPreferencesKey("update_asked_for")
    val updateAskedAt = longPreferencesKey("update_asked_at")
    val personalize = booleanPreferencesKey("personalize")
    val adBlock = booleanPreferencesKey("ad_block_v2")
    val summaryLanguage = stringPreferencesKey("summary_language")
    val aiSummary = booleanPreferencesKey("ai_summary")
    val morning = booleanPreferencesKey("morning")
    val morningTime = intPreferencesKey("morning_time")
    val morningMinutes = intPreferencesKey("morning_minutes")
    val voice = stringPreferencesKey("voice")
    val international = booleanPreferencesKey("world_international")
    val digestSeen = stringPreferencesKey("digest_seen")
    val contentLanguage = stringPreferencesKey("content_language")
}

private fun lines(s: String?) = s?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

/**
 * The app text size; from before the shared design it is converted once on phones narrower than 400 dp, so a chosen
 * size looks the same on the new, smaller base (Küçük 15 -> Normal 15, Büyük 19,5 -> Çok büyük, Çok büyük -> En büyük).
 */
internal fun Preferences.appTextSize(): AppTextSize {
    this[AK.appTextSizeV2]?.let { return enumOr(it, AppTextSize.NORMAL) }
    val old = enumOr(this[AK.appTextSize], TextSize.NORMAL)
    if (!ScreenClass.narrow) return enumOr(old.name, AppTextSize.NORMAL)
    return when (old) {
        TextSize.SMALL, TextSize.NORMAL -> AppTextSize.NORMAL
        TextSize.LARGE -> AppTextSize.HUGE
        TextSize.HUGE -> AppTextSize.MAX
    }
}

/** The story text percentage on the new base (15,5 instead of 18); unchanged where the app size was converted. */
internal fun Preferences.readerScale(): Int {
    this[AK.readerScaleV2]?.let { return it.coerceIn(70, 210) }
    val old = (this[AK.readerScale] ?: 100).coerceIn(70, 180)
    val appWasNormal = enumOr(this[AK.appTextSize], TextSize.NORMAL) == TextSize.NORMAL
    return if (old != 100 && appWasNormal) (Math.round(old * 1.16f / 5f) * 5).coerceIn(70, 210) else old
}

fun Preferences.appSettings(): AppSettings {
    val d = AppSettings()
    val previousHome = enumOr(this[AK.home], d.home)
    val previous = regionsOf(this[AK.regions]) ?: if (this[AK.onboarded] == true)
        listOf(Region.TURKIYE, Region.WORLD, Region.SPAIN) else d.regions
    // Countries are gone (shared design): everyone reads Türkiye. The old choices stay stored, unread, for an older
    // second phone; a KKTC choice no longer becomes a category (removed Dec 28).
    // The news language picks the editions: Türkiye (Turkish) and/or World (English). Stored home and countries stay unread.
    val language = enumOr(this[AK.contentLanguage], d.contentLanguage)
    val home = language.editions.first()
    // A new install starts with no category picked on the first step (Ege, Dec 27); a phone that finished it keeps its own.
    val topics = topicsOf(this[AK.topics]) ?: if (this[AK.onboarded] == true) d.topics else freshTopics
    val hadWorld = Region.WORLD in previous || previousHome == Region.WORLD
    return AppSettings(
        home = home,
        regions = language.editions,
        contentLanguage = language,
        // A World country choice became the World category; after the shared design's one-time step it is written.
        topics = if (hadWorld && this[AK.sharedDesign] != true && WORLD_TOPIC !in topics) topics + WORLD_TOPIC else topics,
        international = this[AK.international] ?: false,
        theme = enumOr(this[AK.theme], d.theme),
        appTextSize = appTextSize(),
        // Stories now open on the outlet's site by default; earlier installs move over once.
        openMode = if (this[AK.openModeV2] == true) enumOr(this[AK.openMode], d.openMode) else d.openMode,
        mutedWords = lines(this[AK.mutedWords]),
        readerScale = readerScale(),
        speechRate = (this[AK.speechRate] ?: d.speechRate).coerceIn(50, 300),
        briefingLength = enumOr(this[AK.briefingLength], d.briefingLength),
        sort = enumOr(this[AK.sort], d.sort),
        customOutlets = lines(this[AK.customOutlets]),
        density = (this[AK.density] ?: d.density).coerceIn(1, 2),
        showImages = this[AK.showImages] ?: d.showImages,
        quietNights = this[AK.quietNights] ?: d.quietNights,
        onboarded = this[AK.onboarded] ?: d.onboarded,
        readingDefault = this[AK.readingDefault] ?: d.readingDefault,
        readerFont = enumOr(this[AK.readerFont], d.readerFont),
        readerTheme = enumOr(this[AK.readerTheme], d.readerTheme),
        breaking = this[AK.breaking] ?: d.breaking,
        breakingRegions = language.editions,
        alertWords = lines(this[AK.alertWords]),
        sensitivity = enumOr(this[AK.sensitivity], d.sensitivity),
        muted = lines(this[AK.muted]),
        saved = decode(this[AK.saved]),
        read = lines(this[AK.read]),
        alertsFrom = this[AK.alertsFrom] ?: 0L,
        notified = lines(this[AK.notified]),
        singleBreaking = this[AK.singleBreaking] ?: d.singleBreaking,
        alertsPerHour = (this[AK.alertsPerHour] ?: d.alertsPerHour).coerceIn(1, 10),
        alertTimes = lines(this[AK.alertTimes]).mapNotNull { it.toLongOrNull() },
        highlightTimes = lines(this[AK.highlightTimes]).mapNotNull { it.toLongOrNull() },
        topicAlerts = lines(this[AK.topicAlerts]),
        sentStories = lines(this[AK.sentStories]),
        askedNotif = this[AK.askedNotif] ?: false,
        digest = this[AK.digest] ?: d.digest,
        highlights = this[AK.highlights] ?: d.highlights,
        digestTimes = this[AK.digestTimes]?.split(',')?.mapNotNull { it.toIntOrNull()?.takeIf { time -> time in 0..1439 } }?.distinct()?.sorted() ?: d.digestTimes,
        digestRegion = null,
        lastDigestAt = this[AK.lastDigestAt] ?: 0L,
        lastSeen = this[AK.lastSeen] ?: 0L,
        batteryAskedAt = this[AK.batteryAskedAt] ?: 0L,
        updateAskedFor = this[AK.updateAskedFor] ?: 0,
        updateAskedAt = this[AK.updateAskedAt] ?: 0L,
        personalize = this[AK.personalize] ?: d.personalize,
        adBlock = this[AK.adBlock] ?: d.adBlock,
        summaryLanguage = this[AK.summaryLanguage].orEmpty(),
        aiSummary = this[AK.aiSummary] ?: d.aiSummary,
        morning = this[AK.morning] ?: d.morning,
        morningTime = this[AK.morningTime] ?: d.morningTime,
        morningMinutes = this[AK.morningMinutes] ?: d.morningMinutes,
        voice = enumOr(this[AK.voice], d.voice),
        digestSeen = lines(this[AK.digestSeen]),
    )
}

private fun MutablePreferences.putApp(s: AppSettings) {
    this[AK.topics] = s.topics.joinToString("\n")
    this[AK.theme] = s.theme.name
    this[AK.appTextSizeV2] = s.appTextSize.name
    this[AK.openMode] = s.openMode.name
    this[AK.openModeV2] = true
    this[AK.mutedWords] = s.mutedWords.joinToString("\n")
    this[AK.readerScaleV2] = s.readerScale
    this[AK.speechRate] = s.speechRate
    this[AK.briefingLength] = s.briefingLength.name
    this[AK.sort] = s.sort.name
    this[AK.customOutlets] = s.customOutlets.joinToString("\n")
    this[AK.density] = s.density
    this[AK.showImages] = s.showImages
    this[AK.quietNights] = s.quietNights
    this[AK.onboarded] = s.onboarded
    this[AK.readingDefault] = s.readingDefault
    this[AK.readerFont] = s.readerFont.name
    this[AK.readerTheme] = s.readerTheme.name
    this[AK.breaking] = s.breaking
    this[AK.alertWords] = s.alertWords.joinToString("\n")
    this[AK.sensitivity] = s.sensitivity.name
    this[AK.muted] = s.muted.joinToString("\n")
    this[AK.saved] = encode(s.saved)
    this[AK.read] = s.read.takeLast(300).joinToString("\n")
    this[AK.alertsFrom] = s.alertsFrom
    this[AK.notified] = s.notified.takeLast(600).joinToString("\n")
    this[AK.singleBreaking] = s.singleBreaking
    this[AK.alertsPerHour] = s.alertsPerHour
    this[AK.alertTimes] = s.alertTimes.takeLast(30).joinToString("\n")
    this[AK.highlightTimes] = s.highlightTimes.takeLast(10).joinToString("\n")
    this[AK.topicAlerts] = s.topicAlerts.takeLast(10).joinToString("\n")
    this[AK.sentStories] = s.sentStories.takeLast(12).joinToString("\n")
    this[AK.askedNotif] = s.askedNotif
    this[AK.digest] = s.digest
    this[AK.highlights] = s.highlights
    this[AK.digestTimes] = s.digestTimes.sorted().joinToString(",")
    this[AK.lastDigestAt] = s.lastDigestAt
    this[AK.lastSeen] = s.lastSeen
    this[AK.batteryAskedAt] = s.batteryAskedAt
    this[AK.updateAskedFor] = s.updateAskedFor
    this[AK.updateAskedAt] = s.updateAskedAt
    this[AK.personalize] = s.personalize
    this[AK.adBlock] = s.adBlock
    this[AK.summaryLanguage] = s.summaryLanguage
    this[AK.aiSummary] = s.aiSummary
    this[AK.morning] = s.morning
    this[AK.morningTime] = s.morningTime
    this[AK.morningMinutes] = s.morningMinutes
    this[AK.voice] = s.voice.name
    this[AK.international] = s.international
    this[AK.digestSeen] = s.digestSeen.takeLast(100).joinToString("\n")
    this[AK.contentLanguage] = s.contentLanguage.name
}

/** Reads the latest settings, changes them and saves, in one step. */
suspend fun Context.editApp(change: (AppSettings) -> AppSettings) {
    appStore.edit { p -> p.putApp(change(p.appSettings())) }
}

/** The user's own outlets, by country. */
fun AppSettings.customMap(): Map<Region, List<Publisher>> = customOutlets.mapNotNull { line ->
    val p = line.split('\t')
    if (p.size < 3) null else runCatching { Region.valueOf(p[0]) to Publisher(p[1], p[2]) }.getOrNull()
}.groupBy({ it.first }, { it.second })

fun customLine(r: Region, p: Publisher) = "${r.name}\t${p.name.replace(Regex("\\s+"), " ").trim()}\t${p.url}"

/** What a new install's first step starts with: Gündem and Son haberler, which it doesn't offer, and nothing else. */
internal val freshTopics = listOf("TOP", LATEST)

/** Reset the setup wizard's choices without changing privacy preferences or deleting user content. */
internal fun AppSettings.resetSetup(): AppSettings {
    val defaults = AppSettings()
    return copy(
        onboarded = false, home = defaults.home, regions = defaults.regions,
        breakingRegions = defaults.breakingRegions, topics = freshTopics,
        muted = defaults.muted, density = defaults.density, readingDefault = defaults.readingDefault,
        openMode = defaults.openMode, international = defaults.international,
    )
}

// Derive the accepted wire types from the same keys that DataStore writes.
internal val settingTypes by lazy {
    androidx.datastore.preferences.core.mutablePreferencesOf().apply { putApp(AppSettings()) }
        .asMap().entries.associate { (key, value) ->
            key.name to when (value) {
                is Boolean -> "b"
                is Int -> "i"
                is Long -> "l"
                is String -> "s"
                else -> error("Unsupported setting: ${key.name}")
            }
        }
}

/** A new slot uses -1. Editing into an occupied slot must not silently remove the old reminder. */
internal fun AppSettings.withDigestTime(original: Int, minute: Int): AppSettings {
    if (minute !in 0..1439 || minute in digestTimes || (original != -1 && original !in digestTimes)) return this
    return copy(digestTimes = (digestTimes - original + minute).sorted())
}
