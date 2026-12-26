package com.ege.newswidget

import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Logo sizes: the letters are 21 dp high (23 on wide phones); the G alone is what stays when the feed scrolls. */
internal object LogoSize {
    // The wordmark's viewport is 208 × 64 with letters 59 high and the G 62 wide (kesit_wordmark_*.xml).
    fun unit(wide: Boolean) = (if (wide) 23f else 21f) / 59f
    fun full(wide: Boolean) = (211f * unit(wide)).dp
    fun g(wide: Boolean) = (63f * unit(wide)).dp
    fun image(wide: Boolean) = Pair((208f * unit(wide)).dp, (64f * unit(wide)).dp)
}

/** Gözet's wordmark; [onlyG] leaves the G, as on Kayıtlar, Ayarlar and a scrolled feed. */
@Composable
internal fun GozetLogo(onlyG: Boolean, modifier: Modifier = Modifier) {
    val wide = LocalGozetType.current.wide
    val reduce = rememberReducedMotion()
    val width by animateDpAsState(if (onlyG) LogoSize.g(wide) else LogoSize.full(wide),
        if (reduce) snap() else tween(180), label = "logo")
    val (w, h) = LogoSize.image(wide)
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Box(modifier.width(width).height(h).clipToBounds()) {
        Image(painterResource(if (dark) R.drawable.kesit_wordmark_dark else R.drawable.kesit_wordmark_light),
            stringResource(R.string.app_name),
            Modifier.wrapContentWidth(Alignment.Start, unbounded = true).requiredSize(w, h))
    }
}

@Composable
internal fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Fades the content into the page at the right edge only. */
internal fun Modifier.fadeEnd(end: Dp) = edgeFade(0.dp, end, Color.Unspecified)

/** Fades the content into the page at the left and right edges. */
private fun Modifier.edgeFade(start: Dp, end: Dp, page: Color) = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val s = start.toPx(); val e = end.toPx()
        if (s > 0f) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, s), size = size.copy(width = s), blendMode = BlendMode.DstIn)
        drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - e, size.width),
            topLeft = Offset(size.width - e, 0f), size = size.copy(width = e), blendMode = BlendMode.DstIn)
    }

/**
 * The feed's one-line top: logo at the left, the categories to its right (OLCULER.md, "Üst satır"). Once the list or
 * this row scrolls, the logo shrinks to its G and the categories move left.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun FeedTopBar(
    names: List<String>, current: Int, collapsed: Boolean, onSelect: (Int) -> Unit, onEdit: () -> Unit,
    modifier: Modifier = Modifier, onRowScrolled: (Boolean) -> Unit = {},
) {
    val type = LocalGozetType.current
    val colors = MaterialTheme.colorScheme
    val row = rememberScrollState()
    LaunchedEffect(row.value > 0) { onRowScrolled(row.value > 0) }
    Column(modifier.fillMaxWidth().background(colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.fillMaxWidth().height(50.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            GozetLogo(collapsed)
            Row(Modifier.weight(1f).fillMaxHeight().edgeFade(16.dp, 28.dp, colors.background).horizontalScroll(row)
                .padding(start = 18.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(if (type.wide) 22.dp else 18.dp)) {
                names.forEachIndexed { i, name ->
                    val bring = remember { BringIntoViewRequester() }
                    LaunchedEffect(current) { if (i == current) bring.bringIntoView() }
                    val selected = i == current
                    // The 3 dp line is drawn, not laid out: in a scrolling row a full-width child would have no width.
                    val line = colors.secondary
                    Box(Modifier.fillMaxHeight().bringIntoViewRequester(bring)
                        .drawBehind {
                            if (selected) drawRoundRect(line, topLeft = Offset(0f, size.height - 3.dp.toPx()),
                                size = androidx.compose.ui.geometry.Size(size.width, 3.dp.toPx()),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx()))
                        }
                        .selectable(selected, role = Role.Tab) { onSelect(i) }, contentAlignment = Alignment.Center) {
                        Text(name, style = if (selected) type.tabSelected else type.tab, maxLines = 1,
                            color = if (selected) colors.onSurface else colors.onSurfaceVariant)
                    }
                }
                Box(Modifier.fillMaxHeight().clickable(role = Role.Button, onClick = onEdit), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.edit_countries), style = type.tab, color = colors.secondary, maxLines = 1)
                }
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

/** Kayıtlar and Ayarlar: the G where the feed has it, the screen's name in the middle, optional actions at the right. */
@Composable
internal fun ScreenHeader(title: String, actions: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        Box(Modifier.fillMaxWidth().height(50.dp)) {
            GozetLogo(true, Modifier.align(Alignment.CenterStart).padding(start = 16.dp))
            Text(title, style = LocalGozetType.current.screenTitle, color = colors.onSurface, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.Center).padding(horizontal = 64.dp))
            Row(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) { actions() }
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

/** The date row, 46 dp, that scrolls with the list: the date (or Bana Özel's followed words) and, at the right, actions. */
@Composable
internal fun DateRow(lead: @Composable (Modifier) -> Unit, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().height(46.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        lead(Modifier.weight(1f))
        actions()
    }
}

@Composable
internal fun TodayText(modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = LocalGozetType.current.dateRow) {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val date = java.time.LocalDate.now()
    val today = remember(locale, date) {
        date.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM EEEE", locale))
    }
    Text(today, modifier, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
}

internal data class BarItem(val key: Any, val icon: Int, val label: Int, val tour: TourStep? = null)

/** The bottom bar's numbers, shared with the story's bottom row (OLCULER.md, "Alt bar ve köşeler"). */
internal object BarSize {
    val top = 10.dp         // from the line to the pill (Ege confirmed, Dec 25)
    val pillWidth = 56.dp
    val pillHeight = 28.dp
    val gap = 2.dp          // pill to name
    val height = 55.dp      // the bar itself, the touch area
    val intoGesture = 5.dp  // how far the bar reaches into the gesture area
    val below = 4.dp        // least room under the names
}

/** The story screen's bottom row: its own size, between the old row and the bar (Ege, Dec 25; OLCULER.md). */
internal object StoryRowSize {
    val top = 10.dp         // from the line to the icon
    val iconBox = 24.dp
    val gap = 4.dp          // icon to name
    val height = 53.dp
    val pastGesture = 1.dp  // with gestures the room under it is the system area plus 1
}

/**
 * Room under the bar. With gesture navigation (no tappable system bar) the bar reaches 5 into the system area, the
 * story row stops 1 past it, leaving at least 4; with three buttons it stays above them, plus 4. Never a fixed 24: the phone tells its own area.
 */
@Composable
internal fun Modifier.barBottom(story: Boolean = false): Modifier {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val nav = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val buttons = WindowInsets.tappableElement.getBottom(density) > 0
    val gesture = if (story) nav + StoryRowSize.pastGesture else nav - BarSize.intoGesture
    return padding(bottom = if (buttons) nav + BarSize.below else gesture.coerceAtLeast(BarSize.below))
}

/** The bottom bar: 55 dp, four equal cells, a 56 × 28 pill behind the selected icon, the colour reaching under the system area. */
@Composable
internal fun GozetBottomBar(items: List<BarItem>, selected: Any, onSelect: (Any) -> Unit) {
    val type = LocalGozetType.current
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().barBottom()) {
            HorizontalDivider(color = colors.outlineVariant)
            Row(Modifier.fillMaxWidth().heightIn(min = BarSize.height - 1.dp).padding(horizontal = 8.dp)) {
                items.forEach { item ->
                    val on = item.key == selected
                    Column(Modifier.weight(1f).tourFocus(item.tour)
                        .selectable(on, role = Role.Tab) { onSelect(item.key) }.padding(top = BarSize.top - 1.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(BarSize.pillWidth, BarSize.pillHeight)
                            .background(if (on) colors.secondaryContainer else Color.Transparent, RoundedCornerShape(BarSize.pillHeight / 2)),
                            contentAlignment = Alignment.Center) {
                            Icon(painterResource(item.icon), null, Modifier.size(24.dp), tint = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(BarSize.gap))
                        Text(stringResource(item.label), style = if (on) type.barLabelSelected else type.barLabel,
                            color = if (on) colors.onSurface else colors.onSurfaceVariant, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
