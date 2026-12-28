package com.ege.newswidget

import android.content.Context
import android.text.format.DateUtils
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

// shared with the server build (server/)
enum class Region(
    val labelRes: Int,
    val hl: String, val gl: String, val ceid: String, val lang: String,
) {
    WORLD(R.string.region_world, "en-US", "US", "US:en", "en"),
    TURKIYE(R.string.region_turkiye, "tr", "TR", "TR:tr", "tr"),
    SPAIN(R.string.region_spain, "es", "ES", "ES:es", "es"),
    UK(R.string.region_uk, "en-GB", "GB", "GB:en", "en"),
    USA(R.string.region_usa, "en-US", "US", "US:en", "en"),
    GERMANY(R.string.region_germany, "de", "DE", "DE:de", "de"),
    FRANCE(R.string.region_france, "fr", "FR", "FR:fr", "fr"),
    ITALY(R.string.region_italy, "it", "IT", "IT:it", "it"),
    NETHERLANDS(R.string.region_netherlands, "nl", "NL", "NL:nl", "nl"),
    AUSTRIA(R.string.region_austria, "de", "AT", "AT:de", "de"),
    BELGIUM(R.string.region_belgium, "nl", "BE", "BE:nl", "nl"),
    SWEDEN(R.string.region_sweden, "sv", "SE", "SE:sv", "sv"),
    /** A country choice before the shared design, kept only so old stored values still read. */
    KKTC(R.string.region_kktc, "tr", "TR", "TR:tr", "tr"),
}

// end shared

// shared with the server build (server/)
/** A news section: a Google News topic, a search preset, or the user's own keyword. */
data class Topic(
    val id: String,
    val labelRes: Int? = null,
    val section: String? = null,
    val queries: Map<String, String>? = null,
    val keyword: String? = null,
) {
    val isCustom get() = keyword != null
// end shared
    fun label(ctx: Context) = labelRes?.let { ctx.getString(it) } ?: keyword.orEmpty()
// shared with the server build (server/)
}

private fun q(en: String, tr: String, es: String, de: String, fr: String, it: String) =
    mapOf("en" to en, "tr" to tr, "es" to es, "de" to de, "fr" to fr, "it" to it)

// end shared
// WORLD remains a feed namespace and a legacy preference value, never a country choice.
val COUNTRIES = Region.entries.filterNot { it == Region.WORLD }
// shared with the server build (server/)
const val WORLD_TOPIC = "WORLD"
const val LATEST = "LATEST"
/** The KKTC category, removed on Dec 28 (Ege: "gerek yok gibi"): a stored choice is dropped when read. */
const val KKTC_TOPIC = "s:kktc"
/** Kaynaklarım: the outlets the person added, in any language (davranis.md, 2). */
const val MINE_TOPIC = "MINE"

val PRESET_TOPICS = listOf(
    Topic(ForYou.ID, R.string.topic_foryou),
    Topic("TOP", R.string.topic_top),
    Topic(LATEST, R.string.topic_latest),
    Topic(MINE_TOPIC, R.string.topic_mine),
    Topic("WORLD", R.string.topic_world, section = "WORLD"),
    Topic("NATION", R.string.topic_nation, section = "NATION"),
    Topic("BUSINESS", R.string.topic_business, section = "BUSINESS"),
    Topic("TECHNOLOGY", R.string.topic_technology, section = "TECHNOLOGY"),
    Topic("SCIENCE", R.string.topic_science, section = "SCIENCE"),
    Topic("HEALTH", R.string.topic_health, section = "HEALTH"),
    Topic("SPORTS", R.string.topic_sports, section = "SPORTS"),
    Topic("ENTERTAINMENT", R.string.topic_entertainment, section = "ENTERTAINMENT"),
    Topic("s:politics", R.string.topic_politics, queries = q("politics", "siyaset", "política", "Politik", "politique", "politica")),
    Topic("s:economy", R.string.topic_economy, queries = q("economy", "ekonomi", "economía", "Wirtschaft", "économie", "economia")),

    Topic("s:aviation", R.string.topic_aviation, queries = q("aviation OR space exploration", "havacılık OR uzay", "aviación OR espacio", "Luftfahrt OR Raumfahrt", "aviation OR espace", "aviazione OR spazio")),
    Topic("s:ai", R.string.topic_ai, queries = q("artificial intelligence", "yapay zeka", "inteligencia artificial", "künstliche Intelligenz", "intelligence artificielle", "intelligenza artificiale")),
    Topic("s:crypto", R.string.topic_crypto, queries = q("cryptocurrency", "kripto para", "criptomonedas", "Kryptowährung", "cryptomonnaie", "criptovalute")),
    Topic("s:climate", R.string.topic_climate, queries = q("climate", "iklim", "clima", "Klima", "climat", "clima")),
    Topic("s:travel", R.string.topic_travel, queries = q("travel", "seyahat", "viajes", "Reisen", "voyage", "viaggi")),
    Topic("s:gaming", R.string.topic_gaming, queries = q("video games", "video oyunları", "videojuegos", "Videospiele", "jeux vidéo", "videogiochi")),
    Topic("s:cars", R.string.topic_cars, queries = q("cars", "otomobil", "coches", "Autos", "automobile", "auto")),
    Topic("s:startups", R.string.topic_startups, queries = mapOf("tr" to "Girişimler", "en" to "Startups")),
    Topic("s:energy", R.string.topic_energy, queries = mapOf("tr" to "Enerji", "en" to "Energy")),
    // Northern Cyprus has no Google edition: Turkish-language news about it, with its own papers (TRADE_FEEDS).
    Topic("s:defense", R.string.topic_defense, queries = mapOf("tr" to "Savunma sanayii", "en" to "Defence industry")),
    Topic("s:logistics", R.string.topic_logistics, queries = mapOf("tr" to "Lojistik", "en" to "Logistics")),
    Topic("s:marketing", R.string.topic_marketing, queries = mapOf("tr" to "Pazarlama", "en" to "Marketing")),
    Topic("s:culture", R.string.topic_culture, queries = q("culture", "kültür sanat", "cultura", "Kultur", "culture", "cultura")),
)
// end shared

fun topicOf(id: String): Topic? =
    PRESET_TOPICS.find { it.id == id }
        ?: id.removePrefix("k:").takeIf { id.startsWith("k:") && it.isNotBlank() }
            ?.let { Topic(id, keyword = it) }

private val spaces = Regex("\\s+")
fun keywordTopicId(word: String) = "k:" + word.trim().replace(spaces, " ")

// shared with the server build (server/)
data class Article(
    val title: String, val link: String, val source: String, val time: Long,
    /** Plain-text summary from the feed. */
    val summary: String = "",
    /** Full article HTML, when the feed carries it. Not stored. */
    val content: String = "",
    /** Picture for lists, from the feed. */
    val image: String = "",
    /** The outlet's web address, for its icon. */
    val site: String = "",
) {
    /** The outlet's own icon, used where a story has no picture. */
    val icon: String
        get() {
            val host = runCatching { java.net.URI(site.ifBlank { link }).host }.getOrNull()
            return if (host.isNullOrBlank() || host.contains("news.google.com")) ""
            else "https://www.google.com/s2/favicons?domain=$host&sz=128"
        }
}

// end shared

// A feed may contain formatting whitespace. One story must always occupy exactly one line.
private val fieldBreak = Regex("[\\r\\n\\t]+")
private fun field(text: String) = text.replace(fieldBreak, " ")

fun encode(list: List<Article>) = list.joinToString("\n") {
    "${field(it.title)}\t${field(it.link)}\t${field(it.source)}\t${it.time}\t" +
        it.summary.replace(spaces, " ").take(600) + "\t" + field(it.image) + "\t" + field(it.site)
}

fun decode(s: String?): List<Article> = s.orEmpty().lines().mapNotNull { l ->
    val f = l.split('\t')
    if (f.size < 2 || f[0].isBlank()) null
    else Article(f[0], f[1], f.getOrElse(2) { "" }, f.getOrNull(3)?.toLongOrNull() ?: 0L, f.getOrElse(4) { "" }, image = f.getOrElse(5) { "" }, site = f.getOrElse(6) { "" })
}

fun timeAgo(t: Long): String =
    if (t <= 0) "" else DateUtils.getRelativeTimeSpanString(
        t, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()

inline fun <reified T : Enum<T>> enumOr(name: String?, def: T): T =
    enumValues<T>().find { it.name == name } ?: def

fun regionsOf(s: String?): List<Region>? =
    s?.split(',')?.mapNotNull { n -> Region.entries.find { it.name == n } }?.takeIf { it.isNotEmpty() }

fun topicsOf(s: String?): List<String>? =
    s?.split('\n')?.let { saved ->
        saved.map { when (it) { "s:space" -> "s:aviation"; "s:football" -> "SPORTS"; else -> it } }
            .filter { topicOf(it) != null }.distinct().takeIf { it.isNotEmpty() }
            // A list that held only removed categories reads as nothing picked, not as the defaults.
            ?: if ("s:agriculture" in saved || KKTC_TOPIC in saved) listOf("TOP") else null
    }

// ---------- Widget settings ----------

enum class WidgetLayout(val labelRes: Int) {
    LIST(R.string.layout_list), COMPACT(R.string.layout_compact), CARDS(R.string.layout_cards),
    FEATURED(R.string.layout_featured), NUMBERED(R.string.layout_numbered),
}

enum class WidgetTheme(val labelRes: Int, val swatch: Long?) {
    SYSTEM(R.string.theme_system, 0xFF9AA0A6),
    LIGHT(R.string.theme_light, 0xFFFFFFFF),
    DARK(R.string.theme_dark, 0xFF202124),
    BLACK(R.string.theme_black, 0xFF000000),
    PAPER(R.string.theme_paper, 0xFFF6EEDC),
    MIDNIGHT(R.string.theme_midnight, 0xFF0E1A2B),
    FOREST(R.string.theme_forest, 0xFF14241C),
    ROSE(R.string.theme_rose, 0xFFFFE0E7),
}

/** The app's own text size (app_text_size_v2); the widget keeps [TextSize]. */
enum class AppTextSize(val labelRes: Int, val scale: Float) {
    SMALL(R.string.size_small, 0.88f), NORMAL(R.string.size_normal, 1f),
    LARGE(R.string.size_large, 1.15f), HUGE(R.string.size_huge, 1.3f), MAX(R.string.size_max, 1.47f),
}

enum class TextSize(val labelRes: Int, val scale: Float) {
    SMALL(R.string.size_small, 0.88f), NORMAL(R.string.size_normal, 1f),
    LARGE(R.string.size_large, 1.15f), HUGE(R.string.size_huge, 1.3f),
}

val COUNT_OPTIONS = listOf(1, 2, 3, 5, 7, 10, 15, 20)

data class WidgetSettings(
    val topics: List<String> = listOf("TOP"),
    val regions: List<Region> = listOf(Region.TURKIYE),
    val count: Int = 5,
    val layout: WidgetLayout = WidgetLayout.LIST,
    // The wallpaper colours are gone (Ege, Dec 25): a stored WALLPAPER no longer matches and reads as SYSTEM, our own
    // colours following the phone's light or dark setting, with the person's opacity kept.
    val theme: WidgetTheme = WidgetTheme.SYSTEM,
    val textSize: TextSize = TextSize.NORMAL,
    val opacity: Int = 100,
    val showHeader: Boolean = true,
    val showSource: Boolean = true,
    val showTime: Boolean = false,
    val showSectionNames: Boolean = true,
    val showThumbs: Boolean = true,
) {
    // The world edition is shared across countries. Fetch and display it just once.
    val sections: List<Region> get() = when {
        WORLD_TOPIC !in topics -> regions
        topics.all { it == WORLD_TOPIC } -> listOf(Region.WORLD)
        else -> regions + Region.WORLD
    }

    fun topicsFor(section: Region) = if (section == Region.WORLD) listOf(WORLD_TOPIC) else topics - WORLD_TOPIC
}

object Keys {
    val topics = stringPreferencesKey("topics")
    val regions = stringPreferencesKey("regions")
    val count = intPreferencesKey("count")
    val layout = stringPreferencesKey("layout")
    val theme = stringPreferencesKey("theme")
    val textSize = stringPreferencesKey("text_size")
    val opacity = intPreferencesKey("opacity")
    val showHeader = booleanPreferencesKey("show_header")
    val showSource = booleanPreferencesKey("show_source")
    val showTime = booleanPreferencesKey("show_time")
    val showSectionNames = booleanPreferencesKey("show_section_names")
    val showThumbs = booleanPreferencesKey("show_thumbs")
    val title = stringPreferencesKey("title")
    val updatedAt = longPreferencesKey("updated_at")
    /** When a refresh started, so the widget can say it is updating until new headlines arrive. */
    val refreshing = longPreferencesKey("refreshing")
    val error = stringPreferencesKey("error")
    fun items(r: Region) = stringPreferencesKey(if (r == Region.WORLD) "items_world_category" else "items_${r.name}")
}

fun Preferences.widgetSettings(): WidgetSettings {
    val d = WidgetSettings()
    val previous = regionsOf(this[Keys.regions]) ?: d.regions
    val topics = topicsOf(this[Keys.topics]) ?: d.topics
    return WidgetSettings(
        topics = when {
            previous == listOf(Region.WORLD) -> (listOf(WORLD_TOPIC) + (topics - "TOP")).distinct()
            Region.WORLD in previous && WORLD_TOPIC !in topics -> topics + WORLD_TOPIC
            else -> topics
        },
        // No countries any more: a widget that showed another country shows Türkiye; the old choice stays stored.
        regions = d.regions,
        count = this[Keys.count] ?: d.count,
        layout = enumOr(this[Keys.layout], d.layout),
        theme = enumOr(this[Keys.theme], d.theme),
        textSize = enumOr(this[Keys.textSize], d.textSize),
        opacity = this[Keys.opacity] ?: d.opacity,
        showHeader = this[Keys.showHeader] ?: d.showHeader,
        showSource = this[Keys.showSource] ?: d.showSource,
        showTime = this[Keys.showTime] ?: d.showTime,
        showSectionNames = this[Keys.showSectionNames] ?: d.showSectionNames,
        showThumbs = this[Keys.showThumbs] ?: d.showThumbs,
    )
}

fun MutablePreferences.put(s: WidgetSettings) {
    this[Keys.topics] = s.topics.joinToString("\n")
    this[Keys.count] = s.count
    this[Keys.layout] = s.layout.name
    this[Keys.theme] = s.theme.name
    // The widget's own, local list: Türkiye now, so a legacy World choice is not read again.
    this[Keys.regions] = s.regions.joinToString(",") { it.name }
    this[Keys.textSize] = s.textSize.name
    this[Keys.opacity] = s.opacity
    this[Keys.showHeader] = s.showHeader
    this[Keys.showSource] = s.showSource
    this[Keys.showTime] = s.showTime
    this[Keys.showSectionNames] = s.showSectionNames
    this[Keys.showThumbs] = s.showThumbs
}
