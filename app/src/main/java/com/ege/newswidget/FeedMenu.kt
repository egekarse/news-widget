package com.ege.newswidget

import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min

/**
 * The feed's top strip (OLCULER.md, "Akışta ad ve tarih satırı"): menu button, the full logo, sorting and the bell,
 * all about 7 lower than the strip's middle; the line stays where it was. The name is in the row under the line.
 */
@Composable
internal fun FeedStrip(
    unread: Boolean, onMenu: () -> Unit, onLogo: () -> Unit, onBell: () -> Unit, menuModifier: Modifier = Modifier,
    sort: @Composable () -> Unit = {}, title: String = "", scrolled: () -> Float = { 0f }, scrolling: () -> Boolean = { false },
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        Box(Modifier.fillMaxWidth().height(50.dp).padding(top = 14.dp)) {
            IconButton(onClick = onMenu, modifier = menuModifier.align(Alignment.CenterStart).size(48.dp)) {
                Icon(painterResource(R.drawable.ic_menu), stringResource(R.string.menu), Modifier.size(24.dp), tint = colors.onSurface)
            }
            // Scrolling, "özet" fades and the category's name rises beside the G (logo-gecisi.md, davranis.md 27).
            MovingLogo(scrolled, scrolling, title, onLogo)
            // Sorting (centre 71 from the right) and the bell (centre 27), 44 × 48 touch areas side by side.
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 49.dp).size(44.dp, 48.dp), contentAlignment = Alignment.Center) { sort() }
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 5.dp).size(44.dp, 48.dp), contentAlignment = Alignment.Center) {
                val bell = stringResource(if (unread) R.string.notifications_unread else R.string.notifications)
                Box(Modifier.size(44.dp, 48.dp).clickable(role = Role.Button, onClick = onBell)
                    .semantics { contentDescription = bell }, contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_bell), null, Modifier.size(23.dp), tint = colors.onSurface)
                }
                if (unread) Box(Modifier.align(Alignment.Center).offset(x = 8.dp, y = (-8).dp).size(10.dp)
                    .background(colors.background, CircleShape).padding(1.5.dp).background(Color(0xFFEB4E2D), CircleShape))
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

/**
 * The row under the strip's line, scrolling with the stories (kategori-basligi.md, Ege Dec 27: "1 güzel"): the
 * category's name as a large page title 16 from the left, the date 16 from the right on the same baseline. The row is
 * 7 above, then 10 + the title's line height, so the name's middle sits 28 under the line. When room runs short the
 * date drops its day name, then goes; the name never takes two lines. It is the heading until the strip's name is.
 */
@Composable
internal fun FeedNameRow(name: String, scrolled: () -> Float = { 0f }) {
    val type = LocalGozetType.current
    val k = headScale()
    val title = type.feedTitle.atScale(k)
    val dateStyle = type.feedDate.atScale(k)
    val line = 32f * k
    val path = LogoMotion.path(k)
    val big by remember(path) { derivedStateOf { LogoMotion.target(scrolled(), path) < .5f } }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val day = java.time.LocalDate.now()
    val full = remember(locale, day) { day.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM EEEE", locale)) }
    val short = remember(locale, day) { day.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", locale)) }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height((17f + line).dp)
        .padding(start = 16.dp, end = 16.dp, top = 7.dp)) {
        val room = constraints.maxWidth
        val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.roundToPx() }
        val date = remember(name, title, dateStyle, room, full, short) {
            fun w(t: String, st: androidx.compose.ui.text.TextStyle) = measurer.measure(t, st, maxLines = 1, softWrap = false).size.width
            val n = w(name, title)
            when { n + gap + w(full, dateStyle) <= room -> full; n + gap + w(short, dateStyle) <= room -> short; else -> null }
        }
        Box(Modifier.fillMaxWidth().height((10f + line).dp), contentAlignment = Alignment.CenterStart) {
            Row(Modifier.fillMaxWidth()) {
                Text(name, Modifier.weight(1f).alignByBaseline().semantics { if (big) heading() },
                    style = title, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (date != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(date, Modifier.alignByBaseline(), style = dateStyle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** The left menu's look (OLCULER.md, "Sol menü": the icon list Ege chose on Dec 25). */
internal object MenuStyle {
    val maxWidth = 316.dp
    val screenGap = 76.dp
    val corner = 24.dp
    val scrim = Color.Black.copy(alpha = .5f)
    val top = 50.dp           // logo and date, under the status bar; 14 dp top padding puts them level with the strip
    val edge = 16.dp          // cards from the panel's sides
    val cardCorner = 16.dp
    val cardInset = 4.dp      // inside a card, above and below its rows
    val rowHeight = 48.dp
    val iconSize = 22.dp
    val iconStart = 14.dp     // from the card's left
    val nameStart = 48.dp
    val selectedInset = 4.dp
    val selectedCorner = 12.dp
    @Composable fun container() = MaterialTheme.colorScheme.background
    @Composable fun card() = MaterialTheme.colorScheme.surfaceContainer
    @Composable fun selected() = MaterialTheme.colorScheme.secondaryContainer
    @Composable fun onSelected() = MaterialTheme.colorScheme.onSecondaryContainer
    @Composable fun width(): Dp = min(LocalConfiguration.current.screenWidthDp.dp - screenGap, maxWidth)
}

/** Each category's icon (kaynak/ikon); words someone added get the keyword icon. */
internal fun categoryIcon(id: String): Int = when {
    id == ForYou.ID -> R.drawable.ic_person
    id == "TOP" -> R.drawable.ic_feed
    id == MINE_TOPIC -> R.drawable.ic_cat_mine
    id == LATEST -> R.drawable.ic_cat_latest
    id == WORLD_TOPIC -> R.drawable.ic_globe
    id.startsWith("k:") -> R.drawable.ic_cat_keyword
    else -> when (id) {
        "NATION" -> R.drawable.ic_cat_nation
        "BUSINESS" -> R.drawable.ic_cat_business
        "TECHNOLOGY" -> R.drawable.ic_cat_technology
        "SCIENCE" -> R.drawable.ic_cat_science
        "HEALTH" -> R.drawable.ic_cat_health
        "SPORTS" -> R.drawable.ic_cat_sports
        "ENTERTAINMENT" -> R.drawable.ic_cat_entertainment
        "s:politics" -> R.drawable.ic_cat_politics
        "s:economy" -> R.drawable.ic_cat_economy
        "s:aviation" -> R.drawable.ic_cat_aviation
        "s:ai" -> R.drawable.ic_cat_ai
        "s:crypto" -> R.drawable.ic_cat_crypto
        "s:climate" -> R.drawable.ic_cat_climate
        "s:travel" -> R.drawable.ic_cat_travel
        "s:gaming" -> R.drawable.ic_cat_gaming
        "s:cars" -> R.drawable.ic_cat_cars
        "s:startups" -> R.drawable.ic_cat_startups
        "s:energy" -> R.drawable.ic_cat_energy
        "s:kktc" -> R.drawable.ic_cat_kktc
        "s:defense" -> R.drawable.ic_cat_defense
        "s:logistics" -> R.drawable.ic_cat_logistics
        "s:marketing" -> R.drawable.ic_cat_marketing
        "s:culture" -> R.drawable.ic_cat_culture
        else -> R.drawable.ic_cat_other
    }
}

/**
 * The left menu: logo and date on top, then a card with Bana Özel, Gündem and Son haberler, the "Kategoriler" title
 * with Düzenle, and a card with the person's own categories in their order.
 */
@Composable
internal fun FeedMenu(topics: List<Topic>, current: String, onTopic: (String) -> Unit, onEdit: () -> Unit) {
    val type = LocalGozetType.current
    val colors = MaterialTheme.colorScheme
    val fixed = setOf(ForYou.ID, "TOP", LATEST, MINE_TOPIC)
    val first = topics.filter { it.id in fixed }
    val own = topics.filter { it.id !in fixed }
    Column(Modifier.fillMaxHeight().background(MenuStyle.container())) {
        Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).height(MenuStyle.top).padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
            GozetLogo(false, Modifier.align(Alignment.CenterStart))
            TodayText(Modifier.align(Alignment.CenterEnd), style = type.menuDate)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 10.dp)
            .windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 12.dp)) {
            if (first.isNotEmpty()) MenuCard(first, current, onTopic)
            // The title 16 under the first card, the second card 7 under it; Düzenle's 48 touch area reaches past the line.
            Row(Modifier.fillMaxWidth().padding(start = MenuStyle.edge + MenuStyle.iconStart, end = MenuStyle.edge - 6.dp,
                top = if (first.isNotEmpty()) 16.dp else 0.dp).height(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.topics), Modifier.weight(1f).semantics { heading() }, style = type.groupTitle, color = colors.onSurfaceVariant)
                Box(Modifier.requiredHeight(48.dp).clickable(role = Role.Button, onClick = onEdit).padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.edit_countries), style = type.groupTitle, color = colors.secondary)
                }
            }
            if (own.isNotEmpty()) Box(Modifier.padding(top = 7.dp)) { MenuCard(own, current, onTopic) }
        }
    }
}

@Composable
private fun MenuCard(topics: List<Topic>, current: String, onTopic: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = MenuStyle.edge)
        .background(MenuStyle.card(), RoundedCornerShape(MenuStyle.cardCorner)).padding(vertical = MenuStyle.cardInset)) {
        topics.forEach { t -> MenuRow(t, t.id == current) { onTopic(t.id) } }
    }
}

@Composable
private fun MenuRow(t: Topic, selected: Boolean, onClick: () -> Unit) {
    val type = LocalGozetType.current
    val colors = MaterialTheme.colorScheme
    val ink = if (selected) MenuStyle.onSelected() else colors.onSurface
    Box(Modifier.fillMaxWidth().height(MenuStyle.rowHeight).padding(horizontal = MenuStyle.selectedInset)
        .background(if (selected) MenuStyle.selected() else Color.Transparent, RoundedCornerShape(MenuStyle.selectedCorner))
        .clip(RoundedCornerShape(MenuStyle.selectedCorner))
        .selectable(selected, role = Role.Tab, onClick = onClick), contentAlignment = Alignment.CenterStart) {
        Icon(painterResource(categoryIcon(t.id)), null, Modifier.padding(start = MenuStyle.iconStart - MenuStyle.selectedInset).size(MenuStyle.iconSize),
            tint = if (selected) ink else colors.onSurfaceVariant)
        Text(topicName(t), Modifier.padding(start = MenuStyle.nameStart - MenuStyle.selectedInset, end = 12.dp),
            style = if (selected) type.settingRow.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) else type.settingRow,
            color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
