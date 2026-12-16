package com.ege.newswidget

import android.text.format.DateUtils
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

enum class Region(
    val label: String, val flag: String,
    val hl: String, val gl: String, val ceid: String, val lang: String,
) {
    WORLD("World", "🌍", "en-US", "US", "US:en", "en"),
    TURKIYE("Türkiye", "🇹🇷", "tr", "TR", "TR:tr", "tr"),
    SPAIN("Spain", "🇪🇸", "es", "ES", "ES:es", "es"),
    UK("United Kingdom", "🇬🇧", "en-GB", "GB", "GB:en", "en"),
    USA("United States", "🇺🇸", "en-US", "US", "US:en", "en"),
    GERMANY("Germany", "🇩🇪", "de", "DE", "DE:de", "de"),
    FRANCE("France", "🇫🇷", "fr", "FR", "FR:fr", "fr"),
    ITALY("Italy", "🇮🇹", "it", "IT", "IT:it", "it"),
}

/** A news section: a Google News topic, a search preset, or the user's own keyword. */
data class Topic(
    val id: String,
    val label: String,
    val section: String? = null,
    val queries: Map<String, String>? = null,
    val keyword: String? = null,
) {
    val isCustom get() = keyword != null
}

private fun q(en: String, tr: String, es: String, de: String, fr: String, it: String) =
    mapOf("en" to en, "tr" to tr, "es" to es, "de" to de, "fr" to fr, "it" to it)

val PRESET_TOPICS = listOf(
    Topic("TOP", "Top stories"),
    Topic("WORLD", "World", section = "WORLD"),
    Topic("NATION", "National", section = "NATION"),
    Topic("BUSINESS", "Business", section = "BUSINESS"),
    Topic("TECHNOLOGY", "Technology", section = "TECHNOLOGY"),
    Topic("SCIENCE", "Science", section = "SCIENCE"),
    Topic("HEALTH", "Health", section = "HEALTH"),
    Topic("SPORTS", "Sports", section = "SPORTS"),
    Topic("ENTERTAINMENT", "Entertainment", section = "ENTERTAINMENT"),
    Topic("s:politics", "Politics", queries = q("politics", "siyaset", "política", "Politik", "politique", "politica")),
    Topic("s:economy", "Economy", queries = q("economy", "ekonomi", "economía", "Wirtschaft", "économie", "economia")),
    Topic("s:football", "Football", queries = q("football", "futbol", "fútbol", "Fußball", "football", "calcio")),
    Topic("s:aviation", "Aviation", queries = q("aviation", "havacılık", "aviación", "Luftfahrt", "aviation", "aviazione")),
    Topic("s:ai", "AI", queries = q("artificial intelligence", "yapay zeka", "inteligencia artificial", "künstliche Intelligenz", "intelligence artificielle", "intelligenza artificiale")),
    Topic("s:crypto", "Crypto", queries = q("cryptocurrency", "kripto para", "criptomonedas", "Kryptowährung", "cryptomonnaie", "criptovalute")),
    Topic("s:climate", "Climate", queries = q("climate", "iklim", "clima", "Klima", "climat", "clima")),
    Topic("s:travel", "Travel", queries = q("travel", "seyahat", "viajes", "Reisen", "voyage", "viaggi")),
    Topic("s:gaming", "Gaming", queries = q("video games", "video oyunları", "videojuegos", "Videospiele", "jeux vidéo", "videogiochi")),
    Topic("s:cars", "Cars", queries = q("cars", "otomobil", "coches", "Autos", "automobile", "auto")),
    Topic("s:space", "Space", queries = q("space exploration", "uzay", "espacio", "Raumfahrt", "espace", "spazio")),
    Topic("s:culture", "Culture", queries = q("culture", "kültür sanat", "cultura", "Kultur", "culture", "cultura")),
)

fun topicOf(id: String): Topic? =
    PRESET_TOPICS.find { it.id == id }
        ?: id.removePrefix("k:").takeIf { id.startsWith("k:") && it.isNotBlank() }
            ?.let { Topic(id, it, keyword = it) }

fun keywordTopicId(word: String) = "k:" + word.trim().replace(Regex("\\s+"), " ")

data class Article(val title: String, val link: String, val source: String, val time: Long)

fun encode(list: List<Article>) = list.joinToString("\n") { "${it.title}\t${it.link}\t${it.source}\t${it.time}" }

fun decode(s: String?): List<Article> = s.orEmpty().lines().mapNotNull { l ->
    val f = l.split('\t')
    if (f.size < 2 || f[0].isBlank()) null
    else Article(f[0], f[1], f.getOrElse(2) { "" }, f.getOrNull(3)?.toLongOrNull() ?: 0L)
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
    s?.split('\n')?.filter { topicOf(it) != null }?.takeIf { it.isNotEmpty() }

// ---------- Widget settings ----------

enum class WidgetLayout(val label: String) {
    LIST("List"), COMPACT("Compact"), CARDS("Cards"), FEATURED("Featured"), NUMBERED("Numbered"),
}

enum class WidgetTheme(val label: String, val swatch: Long?) {
    WALLPAPER("Wallpaper colors", null),
    SYSTEM("Light / dark auto", 0xFF9AA0A6),
    LIGHT("Light", 0xFFFFFFFF),
    DARK("Dark", 0xFF202124),
    BLACK("Black", 0xFF000000),
    PAPER("Paper", 0xFFF6EEDC),
    MIDNIGHT("Midnight", 0xFF0E1A2B),
    FOREST("Forest", 0xFF14241C),
    ROSE("Rose", 0xFFFFE0E7),
}

enum class TextSize(val label: String, val scale: Float) {
    SMALL("Small", 0.88f), NORMAL("Normal", 1f), LARGE("Large", 1.15f), HUGE("Huge", 1.3f),
}

val COUNT_OPTIONS = listOf(1, 2, 3, 5, 7, 10, 15, 20)

data class WidgetSettings(
    val topics: List<String> = listOf("TOP"),
    val regions: List<Region> = listOf(Region.WORLD, Region.TURKIYE),
    val count: Int = 5,
    val layout: WidgetLayout = WidgetLayout.LIST,
    val theme: WidgetTheme = WidgetTheme.WALLPAPER,
    val textSize: TextSize = TextSize.NORMAL,
    val opacity: Int = 100,
    val showHeader: Boolean = true,
    val showSource: Boolean = true,
    val showTime: Boolean = false,
    val showSectionNames: Boolean = true,
    val title: String = "Headlines",
)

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
    val title = stringPreferencesKey("title")
    val updatedAt = longPreferencesKey("updated_at")
    val error = stringPreferencesKey("error")
    fun items(r: Region) = stringPreferencesKey("items_${r.name}")
}

fun Preferences.widgetSettings(): WidgetSettings {
    val d = WidgetSettings()
    return WidgetSettings(
        topics = topicsOf(this[Keys.topics]) ?: d.topics,
        regions = regionsOf(this[Keys.regions]) ?: d.regions,
        count = this[Keys.count] ?: d.count,
        layout = enumOr(this[Keys.layout], d.layout),
        theme = enumOr(this[Keys.theme], d.theme),
        textSize = enumOr(this[Keys.textSize], d.textSize),
        opacity = this[Keys.opacity] ?: d.opacity,
        showHeader = this[Keys.showHeader] ?: d.showHeader,
        showSource = this[Keys.showSource] ?: d.showSource,
        showTime = this[Keys.showTime] ?: d.showTime,
        showSectionNames = this[Keys.showSectionNames] ?: d.showSectionNames,
        title = this[Keys.title] ?: d.title,
    )
}

fun MutablePreferences.put(s: WidgetSettings) {
    this[Keys.topics] = s.topics.joinToString("\n")
    this[Keys.regions] = s.regions.joinToString(",") { it.name }
    this[Keys.count] = s.count
    this[Keys.layout] = s.layout.name
    this[Keys.theme] = s.theme.name
    this[Keys.textSize] = s.textSize.name
    this[Keys.opacity] = s.opacity
    this[Keys.showHeader] = s.showHeader
    this[Keys.showSource] = s.showSource
    this[Keys.showTime] = s.showTime
    this[Keys.showSectionNames] = s.showSectionNames
    this[Keys.title] = s.title
}
