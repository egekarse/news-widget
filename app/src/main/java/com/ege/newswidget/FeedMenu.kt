package com.ege.newswidget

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
 * The feed's top strip (OLCULER.md, "Akışın üst şeridi"): menu button, logo, the screen's name in the screen's middle,
 * bell. The logo becomes its G only when the name would come closer than 8 to it, so every default category keeps
 * the full logo at 360 dp ("Son haberler" leaves about 11.5) and only long names like "Savunma sanayii" take the G.
 */
@Composable
internal fun FeedStrip(
    name: String, unread: Boolean, onMenu: () -> Unit, onLogo: () -> Unit, onBell: () -> Unit, menuModifier: Modifier = Modifier,
) {
    val type = LocalGozetType.current
    val colors = MaterialTheme.colorScheme
    val screen = LocalConfiguration.current.screenWidthDp.dp
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val nameWidth = remember(name, type.screenTitle, density) {
        with(density) { measurer.measure(name, type.screenTitle, maxLines = 1, softWrap = false).size.width.toDp() }
    }
    val logoStart = 46.dp
    val fullEnd = logoStart + LogoSize.full(type.wide)
    val gEnd = logoStart + LogoSize.g(type.wide)
    val gap = 8.dp
    val onlyG = screen / 2 - nameWidth / 2 - fullEnd < gap
    // With the G too, a name that still doesn't fit ends in "…", kept centred on the screen.
    val nameMax = screen - (maxOf(gEnd + gap, 39.dp + gap)) * 2
    Column(Modifier.fillMaxWidth().background(colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        Box(Modifier.fillMaxWidth().height(50.dp)) {
            IconButton(onClick = onMenu, modifier = menuModifier.align(Alignment.CenterStart).size(48.dp)) {
                Icon(painterResource(R.drawable.ic_menu), stringResource(R.string.menu), Modifier.size(24.dp), tint = colors.onSurface)
            }
            val top = stringResource(R.string.back_to_top)
            GozetLogo(onlyG, Modifier.align(Alignment.CenterStart).padding(start = logoStart)
                .clickable(onClickLabel = top, role = Role.Button, onClick = onLogo))
            Text(name, Modifier.align(Alignment.Center).width(min(nameWidth + 1.dp, nameMax)).semantics { heading() },
                style = type.screenTitle, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Bell 23 with its centre 27,5 from the right edge; a 48 touch area around it.
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 3.5.dp)) {
                IconButton(onClick = onBell, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_bell), stringResource(if (unread) R.string.notifications_unread else R.string.notifications),
                        Modifier.size(23.dp), tint = colors.onSurface)
                }
                if (unread) Box(Modifier.align(Alignment.Center).offset(x = 8.dp, y = (-8).dp).size(10.dp)
                    .background(colors.background, CircleShape).padding(1.5.dp).background(Color(0xFFEB4E2D), CircleShape))
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

/** The left menu's look, in one place until its drawing is chosen. */
internal object MenuStyle {
    val maxWidth = 316.dp
    val screenGap = 76.dp
    val corner = 24.dp
    val scrim = Color.Black.copy(alpha = .5f)
    val rowHeight = 48.dp
    val rowCorner = 24.dp
    val sidePadding = 12.dp
    @Composable fun container() = MaterialTheme.colorScheme.background
    @Composable fun selected() = MaterialTheme.colorScheme.secondaryContainer
    @Composable fun onSelected() = MaterialTheme.colorScheme.onSecondaryContainer
    @Composable fun width(): Dp = min(LocalConfiguration.current.screenWidthDp.dp - screenGap, maxWidth)
}

/** The left menu's content: date, categories, sorting and "Kategorileri düzenle" (OLCULER.md, "Sol menü"). */
@Composable
internal fun FeedMenu(
    topics: List<Topic>, current: String, sort: SortMode,
    onTopic: (String) -> Unit, onSort: (SortMode) -> Unit, onEdit: () -> Unit,
) {
    val type = LocalGozetType.current
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.statusBars)
        .padding(horizontal = MenuStyle.sidePadding, vertical = 16.dp)) {
        TodayText(Modifier.padding(start = 12.dp, bottom = 4.dp))
        Text(stringResource(R.string.topics), Modifier.padding(start = 12.dp, top = 4.dp, bottom = 10.dp).semantics { heading() },
            style = type.sheetTitle, color = colors.onSurface)
        topics.forEach { t ->
            MenuRow(topicName(t), t.id == current, Role.Tab) { onTopic(t.id) }
        }
        HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), color = colors.outlineVariant)
        Text(stringResource(R.string.sort), Modifier.padding(start = 12.dp, bottom = 6.dp).semantics { heading() },
            style = type.groupTitle, color = colors.onSurfaceVariant)
        SortMode.entries.forEach { mode ->
            MenuRow(stringResource(mode.labelRes), mode == sort, Role.RadioButton) { onSort(mode) }
        }
        HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), color = colors.outlineVariant)
        Row(Modifier.fillMaxWidth().heightIn(min = MenuStyle.rowHeight).clickable(role = Role.Button, onClick = onEdit)
            .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_edit), null, Modifier.size(20.dp), tint = colors.secondary)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.edit_categories), style = type.sheetRow, color = colors.secondary)
        }
    }
}

@Composable
private fun MenuRow(label: String, selected: Boolean, role: Role, onClick: () -> Unit) {
    val type = LocalGozetType.current
    Box(Modifier.fillMaxWidth().heightIn(min = MenuStyle.rowHeight)
        .background(if (selected) MenuStyle.selected() else Color.Transparent, RoundedCornerShape(MenuStyle.rowCorner))
        .selectable(selected, role = role, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart) {
        Text(label, style = if (selected) type.sheetRow.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) else type.sheetRow,
            color = if (selected) MenuStyle.onSelected() else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
