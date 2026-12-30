package com.ege.newswidget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Spacer
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import java.util.Date
import androidx.glance.color.ColorProvider as DayNight

class NewsWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    // The list layout shows only the stories that fit whole, so it needs the widget's real size.
    override val sizeMode = androidx.glance.appwidget.SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        Rights.init(context)
        provideContent { GlanceTheme { WidgetContent(appWidgetId) } }
    }
}

private class Palette(
    val bg: ColorProvider, val text: ColorProvider, val sub: ColorProvider,
    val accent: ColorProvider, val card: ColorProvider,
    /** The hairline between stories. */
    val line: ColorProvider,
    /** Wordmark that reads on this background. widget_brand follows the phone's light or dark mode. */
    val brand: Int = R.drawable.widget_brand,
)

private fun fixed(c: Long, a: Float = 1f) = ColorProvider(Color(c).copy(alpha = a))
private fun dn(d: Long, n: Long, a: Float = 1f) = DayNight(Color(d).copy(alpha = a), Color(n).copy(alpha = a))

private fun palette(theme: WidgetTheme, opacity: Int): Palette {
    val a = opacity / 100f
    val ca = if (opacity >= 100) 1f else a.coerceAtLeast(0.35f)
    fun pal(bg: Long, text: Long, sub: Long, accent: Long, card: Long, light: Boolean) =
        Palette(fixed(bg, a), fixed(text), fixed(sub), fixed(accent), fixed(card, ca), fixed(text, if (light) .13f else .2f),
            if (light) R.drawable.kesit_wordmark_light else R.drawable.kesit_wordmark_dark)
    return when (theme) {
        WidgetTheme.SYSTEM -> Palette(
            dn(0xFFFFFFFF, 0xFF111317, a), dn(0xFF111317, 0xFFF4F1EA), dn(0xFF56514B, 0xFFCAC4BD),
            dn(0xFFA23015, 0xFFFF997B), dn(0xFFF4F1EA, 0xFF23262B, ca),
            DayNight(Color(0xFF111317).copy(alpha = .13f), Color(0xFFF4F1EA).copy(alpha = .2f)),
        )
        WidgetTheme.LIGHT -> pal(0xFFFFFFFF, 0xFF111317, 0xFF56514B, 0xFFA23015, 0xFFF4F1EA, true)
        WidgetTheme.DARK -> pal(0xFF111317, 0xFFF4F1EA, 0xFFCAC4BD, 0xFFFF997B, 0xFF23262B, false)
        WidgetTheme.BLACK -> pal(0xFF000000, 0xFFFFFFFF, 0xFF9E9E9E, 0xFFFF997B, 0xFF161616, false)
        WidgetTheme.PAPER -> pal(0xFFF6EEDC, 0xFF33291F, 0xFF7A6A55, 0xFFA0522D, 0xFFEDE2CA, true)
        WidgetTheme.MIDNIGHT -> pal(0xFF0E1A2B, 0xFFE6EDF7, 0xFF8FA3BF, 0xFF5EC2FF, 0xFF182A44, false)
        WidgetTheme.FOREST -> pal(0xFF14241C, 0xFFE4F1E8, 0xFF94B3A0, 0xFF7BD88F, 0xFF1E3528, false)
        WidgetTheme.ROSE -> pal(0xFFFFF0F3, 0xFF3A1F25, 0xFF8A5B66, 0xFFD6336C, 0xFFFFE0E7, true)
    }
}

private sealed interface Line
private data class Header(val text: String) : Line
private data class Note(val text: String) : Line
private data class Item(val a: Article, val index: Int) : Line

@Composable
private fun WidgetContent(appWidgetId: Int) {
    val context = LocalContext.current
    val prefs = currentState<Preferences>()
    val s = prefs.widgetSettings()
    val p = palette(s.theme, s.opacity)
    val error = prefs[Keys.error]
    val updated = prefs[Keys.updatedAt]
    fun sz(v: Float): TextUnit = (v * s.textSize.scale).sp

    val lines = buildList {
        val showNames = s.showSectionNames && s.sections.size > 1
        for (r in s.sections) {
            if (showNames) add(Header(context.getString(r.labelRes).uppercase()))
            val list = decode(prefs[Keys.items(r)])
            if (list.isEmpty()) add(Note(if (error != null) context.getString(R.string.couldnt_load_region, context.getString(r.labelRes)) else context.getString(R.string.loading)))
            else list.forEachIndexed { i, a -> add(Item(a, i)) }
        }
    }

    val settingsIntent = Intent(context, SettingsActivity::class.java)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        .setData(Uri.parse("headlines://settings/$appWidgetId"))

    val openApp = actionStartActivity(Intent(context, MainActivity::class.java))
    Column(
        GlanceModifier.fillMaxSize()
            .appWidgetBackground()
            .background(p.bg)
            .cornerRadius(24.dp)
            .padding(start = 4.dp, end = 4.dp, top = if (s.showHeader) 6.dp else 10.dp, bottom = 4.dp)
    ) {
        if (s.showHeader) {
            // As on the iPhone (Ege, Dec 27): the time on the left, a small wordmark in the middle, then refresh and
            // settings on the right (Ege, Dec 28: "ayarlar butonu da geri gelsin"). On a narrow widget the time gives
            // way and the wordmark moves to the left, so the two buttons keep their full touch areas.
            val narrow = androidx.glance.LocalSize.current.width < 230.dp
            // Under 280 dp the two buttons sit closer (Ege, Dec 28): narrower touch areas side by side, still 40 tall.
            val close = androidx.glance.LocalSize.current.width < 280.dp
            Row(GlanceModifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                val refreshing = prefs[Keys.refreshing]?.let { System.currentTimeMillis() - it in 0..120_000L } == true
                val status = when {
                    refreshing -> context.getString(R.string.widget_refreshing)
                    updated == null -> context.getString(R.string.loading)
                    else -> DateFormat.getTimeFormat(context).format(Date(updated)) +
                        if (error != null) " · " + context.getString(R.string.offline) else ""
                }
                val brand = context.getString(R.string.app_name)
                if (narrow) {
                    Image(provider = ImageProvider(p.brand), contentDescription = brand,
                        modifier = GlanceModifier.padding(start = 12.dp).size(64.dp, 20.dp).clickable(openApp))
                    Spacer(GlanceModifier.defaultWeight())
                } else {
                    Box(GlanceModifier.defaultWeight().padding(start = 12.dp, end = 6.dp).clickable(openApp), contentAlignment = Alignment.CenterStart) {
                        Text(status, maxLines = 1, style = TextStyle(color = p.sub, fontSize = sz(11.5f), fontWeight = FontWeight.Medium))
                    }
                    Image(provider = ImageProvider(p.brand), contentDescription = brand,
                        modifier = GlanceModifier.size(64.dp, 20.dp).clickable(openApp))
                }
                val w = if (close) 32.dp else 40.dp
                // The last icon's right edge lines up with the pictures' right edge (16 from the widget's side).
                Row(
                    (if (narrow) GlanceModifier else GlanceModifier.defaultWeight()).padding(end = 12.dp - (w - 20.dp) / 2),
                    horizontalAlignment = Alignment.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(R.drawable.ic_refresh, context.getString(R.string.refresh), p.sub, actionRunCallback<RefreshAction>(), w)
                    IconButton(R.drawable.ic_settings, context.getString(R.string.widget_settings), p.sub, actionStartActivity(settingsIntent), w)
                }
            }
        }
        if (s.layout == WidgetLayout.LIST) {
            // Only the stories that fit whole, with a hairline between them (no story cut in half at the bottom).
            val size = androidx.glance.LocalSize.current
            val k = s.textSize.scale * context.resources.configuration.fontScale
            val room = size.height.value - (if (s.showHeader) 46f else 14f) - 4f
            val story = maxOf(if (s.showThumbs) 52f else 0f, 54f * k) + 17f
            val header = 26f * k
            var used = 0f
            val shown = buildList {
                for (line in lines) {
                    val h = when (line) { is Item -> story; is Header -> header; is Note -> 30f * k }
                    if (used + h > room && isNotEmpty()) break
                    used += h; add(line)
                }
            }.dropLastWhile { it is Header }.take(10)   // Glance takes at most ten children in a column
            Column(GlanceModifier.fillMaxSize().padding(start = 12.dp, end = 12.dp)) {
                shown.forEachIndexed { i, line ->
                    when (line) {
                        is Header -> Text(line.text, modifier = GlanceModifier.padding(top = 8.dp, bottom = 2.dp),
                            style = TextStyle(color = p.accent, fontSize = sz(11f), fontWeight = FontWeight.Bold))
                        is Note -> Text(line.text, modifier = GlanceModifier.padding(vertical = 6.dp),
                            style = TextStyle(color = p.sub, fontSize = sz(13f)))
                        // The stories share the height evenly, as on the iPhone, so no empty strip is left at the bottom.
                        is Item -> Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
                            Box(GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.CenterStart) {
                                ListStory(line.a, s, p, ::sz)
                            }
                            if (shown.getOrNull(i + 1) is Item) Box(GlanceModifier.fillMaxWidth().height(1.dp).background(p.line)) {}
                        }
                    }
                }
            }
        } else LazyColumn(GlanceModifier.fillMaxSize().padding(start = 10.dp, end = 10.dp)) {
            items(lines) { line ->
                when (line) {
                    is Header -> Text(
                        line.text,
                        modifier = GlanceModifier.padding(top = 10.dp, bottom = 2.dp),
                        style = TextStyle(color = p.accent, fontSize = sz(11f), fontWeight = FontWeight.Bold),
                    )
                    is Note -> Text(
                        line.text,
                        modifier = GlanceModifier.padding(vertical = 6.dp),
                        style = TextStyle(color = p.sub, fontSize = sz(13f)),
                    )
                    is Item -> ArticleItem(line, s, p, ::sz)
                }
            }
        }
    }
}

/** One story of the list layout, as on the iPhone: the title in medium weight, the outlet under it, the picture right. */
@Composable
private fun ListStory(a: Article, s: WidgetSettings, p: Palette, sz: (Float) -> TextUnit) {
    val open = actionStartActivity(OpenArticle.intent(LocalContext.current, a))
    val meta = listOfNotNull(
        a.source.takeIf { s.showSource && it.isNotBlank() },
        timeAgo(a.time).takeIf { s.showTime && it.isNotBlank() },
    ).joinToString(" · ")
    Row(GlanceModifier.fillMaxWidth().padding(vertical = 8.dp).clickable(open), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight()) {
            Text(a.title, maxLines = 2, style = TextStyle(color = p.text, fontSize = sz(14f), fontWeight = FontWeight.Medium))
            if (meta.isNotEmpty()) Text(meta, maxLines = 1, modifier = GlanceModifier.padding(top = 2.dp),
                style = TextStyle(color = p.sub, fontSize = sz(11.5f)))
        }
        if (s.showThumbs) {
            Spacer(GlanceModifier.width(12.dp))
            Thumb(a, p, 52.dp, 8.dp)
        }
    }
}

@Composable
private fun Thumb(a: Article, p: Palette, size: Dp, corner: Dp = 10.dp) {
    val context = LocalContext.current
    val bmp = Thumbs.load(context, a)
    if (bmp != null) {
        Image(
            provider = ImageProvider(bmp), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = GlanceModifier.size(size).cornerRadius(corner),
        )
    } else {
        Box(GlanceModifier.size(size).background(p.card).cornerRadius(corner), contentAlignment = Alignment.Center) {
            Text(
                a.source.take(1).uppercase().ifBlank { "•" },
                style = TextStyle(color = p.accent, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
private fun ArticleItem(line: Item, s: WidgetSettings, p: Palette, sz: (Float) -> TextUnit) {
    val a = line.a
    val open = actionStartActivity(OpenArticle.intent(LocalContext.current, a))
    val meta = listOfNotNull(
        a.source.takeIf { s.showSource && it.isNotBlank() },
        timeAgo(a.time).takeIf { s.showTime && it.isNotBlank() },
    ).joinToString(" · ")
    val thumbs = s.showThumbs

    @Composable
    fun Title(size: Float, lines: Int, weight: FontWeight = FontWeight.Normal) =
        Text(a.title, maxLines = lines, style = TextStyle(color = p.text, fontSize = sz(size), fontWeight = weight))

    @Composable
    fun Meta() {
        if (meta.isNotEmpty()) Text(meta, maxLines = 1, style = TextStyle(color = p.sub, fontSize = sz(11f)))
    }

    @Composable
    fun WithThumb(size: Dp, content: @Composable () -> Unit) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (thumbs) {
                Thumb(a, p, size)
                Spacer(GlanceModifier.width(10.dp))
            }
            Column(GlanceModifier.defaultWeight()) { content() }
        }
    }

    when (s.layout) {
        WidgetLayout.COMPACT -> Box(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp).clickable(open)) {
            WithThumb(22.dp) { Title(12.5f, 1) }
        }
        WidgetLayout.CARDS -> Box(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Box(GlanceModifier.fillMaxWidth().background(p.card).cornerRadius(16.dp).padding(10.dp).clickable(open)) {
                WithThumb(52.dp) { Title(13.5f, 3, FontWeight.Medium); Meta() }
            }
        }
        WidgetLayout.NUMBERED -> Row(
            GlanceModifier.fillMaxWidth().padding(vertical = 5.dp).clickable(open),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${line.index + 1}",
                modifier = GlanceModifier.width(26.dp),
                style = TextStyle(color = p.accent, fontSize = sz(18f), fontWeight = FontWeight.Bold),
            )
            Column(GlanceModifier.defaultWeight()) { Title(13f, 2); Meta() }
            if (thumbs) {
                Spacer(GlanceModifier.width(8.dp))
                Thumb(a, p, 40.dp)
            }
        }
        WidgetLayout.FEATURED -> if (line.index == 0) {
            Box(GlanceModifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp).clickable(open)) {
                WithThumb(68.dp) { Title(16f, 3, FontWeight.Bold); Meta() }
            }
        } else {
            Box(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp).clickable(open)) {
                WithThumb(36.dp) { Title(13f, 2); Meta() }
            }
        }
        WidgetLayout.LIST -> Box(GlanceModifier.fillMaxWidth().padding(vertical = 5.dp).clickable(open)) {
            WithThumb(42.dp) { Title(13f, 2); Meta() }
        }
    }
}

@Composable
private fun IconButton(res: Int, label: String, tint: ColorProvider, action: Action, width: Dp = 40.dp) {
    Image(
        provider = ImageProvider(res),
        contentDescription = label,
        colorFilter = ColorFilter.tint(tint),
        modifier = GlanceModifier.size(width, 40.dp).padding(horizontal = (width - 20.dp) / 2, vertical = 10.dp).cornerRadius(20.dp).clickable(action),
    )
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        // Say "updating" straight away; the worker clears it when the new headlines are in.
        updateAppWidgetState(context, glanceId) { it[Keys.refreshing] = System.currentTimeMillis() }
        NewsWidget().update(context, glanceId)
        Refresh.now(context, GlanceAppWidgetManager(context).getAppWidgetId(glanceId))
    }
}

class NewsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NewsWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        Refresh.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        Refresh.cancel(context)
    }
}
