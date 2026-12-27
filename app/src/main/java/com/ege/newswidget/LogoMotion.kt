package com.ege.newswidget

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign

/**
 * "Ad aşağıdan gelir" (Ege, Dec 27: "1 olsun"; ortak-tasarim/logo-gecisi.md) with the large title under the line and
 * the small name centred in the strip (kategori-basligi.md, "1 güzel"): one value p, 0 the full logo, 1 the G with the
 * name. "özet" fades in place, then the small name rises from under the line with the finger.
 */
internal object LogoMotion {
    const val START = 8f          // s in dp where the move begins

    /**
     * T: the large title's middle under the line (12 + half its line height, 28 at normal size) plus the strip's
     * name middle above the line (19), so 47 at normal size. [k] is headScale().
     */
    fun path(k: Float = 1f) = 31f + 16f * k
    fun clamp(x: Float) = x.coerceIn(0f, 1f)
    fun smooth(t: Float) = t * t * (3 - 2 * t)
    fun target(s: Float, path: Float = path()) = clamp((s - START) / path)
    /** "özet": opacity 1 - k, moved up 3k dp. */
    fun fade(p: Float) = smooth(clamp(p / 0.44f))
    /** The name's move down from its place in the strip, in dp. */
    fun nameDrop(p: Float, path: Float = path()) = path * (1 - p)
    /** Hareketi azalt: G and the name past 38, the full logo at 20 or less, longer with the path. */
    fun reducedOn(path: Float) = 38f * path / 47f
    fun reducedOff(path: Float) = 20f * path / 47f

    /** One frame toward [goal]: fast to catch a fling, slower to finish a move left halfway. */
    fun step(p: Float, goal: Float, dt: Float, settling: Boolean): Float {
        val diff = goal - p
        val t = dt.coerceAtMost(0.034f)
        val move = if (settling) t * (7 * abs(diff) + 1.4f) else t * (14 * abs(diff) + 3)
        return if (abs(diff) <= move) goal else p + sign(diff) * move
    }
}

/**
 * Drives p from the list's scroll ([s], in dp from the list's start, continuous) and draws the logo and the name.
 * [scrolling] says whether the list is moving; [reduced] is "hareketi azalt": no in-between, 24 / 4 dp.
 */
@Composable
internal fun MovingLogo(s: () -> Float, scrolling: () -> Boolean, title: String, onLogo: () -> Unit, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val k = headScale()
    val path = LogoMotion.path(k)
    val sNow by rememberUpdatedState(s); val moving by rememberUpdatedState(scrolling)
    val p = remember {
        mutableFloatStateOf(if (reduced) (if (s() > LogoMotion.reducedOn(path)) 1f else 0f) else if (LogoMotion.target(s(), path) >= .5f) 1f else 0f)
    }
    LaunchedEffect(reduced, path) {
        if (reduced) {
            snapshotFlow { sNow() }.collect { v ->
                if (v > LogoMotion.reducedOn(path)) p.floatValue = 1f else if (v <= LogoMotion.reducedOff(path)) p.floatValue = 0f
            }
            return@LaunchedEffect
        }
        var stillSince = 0L
        snapshotFlow { sNow() to moving() }.collect {
            // Frames run only until p is where it belongs.
            var last = 0L
            while (true) {
                val now = withFrameNanos { it }
                val dt = if (last == 0L) 0.016f else (now - last) / 1e9f
                last = now
                val goal = LogoMotion.target(sNow(), path)
                val still = !moving()
                if (!still) stillSince = 0L else if (stillSince == 0L) stillSince = now
                // Left halfway once the list has stood still 110 ms: finish to whichever end is nearer.
                val settling = still && now - stillSince > 110_000_000L
                val aim = if (settling) (if (goal >= .5f) 1f else 0f) else goal
                p.floatValue = LogoMotion.step(p.floatValue, aim, dt, settling)
                if (p.floatValue == aim && (!still || settling)) break
            }
        }
    }
    val wide = LocalGozetType.current.wide
    val (w, h) = LogoSize.image(wide)
    val gWidth = LogoSize.g(wide)
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val top = stringResource(R.string.back_to_top)
    val shown by remember { derivedStateOf { p.floatValue >= .5f } }
    Box(modifier.fillMaxSize()) {
        // The G stays; "özet" fades and rises 3 dp, never narrowed or cut (the full image drawn twice, each clipped).
        Box(Modifier.align(Alignment.CenterStart).padding(start = 46.dp).width(LogoSize.full(wide)).height(h)
            .clickable(onClickLabel = top, role = Role.Button, onClick = onLogo)) {
            val art = painterResource(if (dark) R.drawable.kesit_wordmark_dark else R.drawable.kesit_wordmark_light)
            Box(Modifier.width(gWidth).height(h).clipToBounds()) {
                Image(art, stringResource(R.string.app_name), Modifier.wrapContentWidth(Alignment.Start, unbounded = true).requiredSize(w, h))
            }
            Box(Modifier.padding(start = gWidth).width(LogoSize.full(wide) - gWidth).height(h).clipToBounds().graphicsLayer {
                val k = LogoMotion.fade(p.floatValue)
                alpha = 1 - k; translationY = -3.dp.toPx() * k
            }) {
                Image(art, null, Modifier.wrapContentWidth(Alignment.Start, unbounded = true).requiredSize(w, h).offset(x = -gWidth))
            }
        }
        // The small name, centred on the screen (not in the room left over) but never over the G or the buttons:
        // drawn in the area from the G's right + 10 to 96 from the right, which ends at the line and fades out over
        // its last 8 dp. Its place across is worked out once; it only moves up and down.
        if (title.isNotBlank()) {
            val left = 46.dp + gWidth + 10.dp
            val nameStyle = LocalGozetType.current.feedName.atScale(k)
            Box(Modifier.fillMaxSize().padding(start = left, end = 96.dp).clipToBounds()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    val f = 8.dp.toPx()
                    drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - f, size.height),
                        topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - f), size = size.copy(height = f), blendMode = BlendMode.DstIn)
                }) {
                Layout({
                    Text(title, Modifier
                        .graphicsLayer {
                            alpha = if (p.floatValue <= 0f) 0f else 1f
                            translationY = LogoMotion.nameDrop(p.floatValue, path).dp.toPx()
                        }
                        .semantics { if (shown) heading() else invisibleToUser() },
                        style = nameStyle, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }, Modifier.fillMaxSize()) { items, c ->
                    val text = items[0].measure(c.copy(minWidth = 0, minHeight = 0))
                    layout(c.maxWidth, c.maxHeight) {
                        val leftPx = left.roundToPx()
                        val screen = leftPx + c.maxWidth + 96.dp.roundToPx()
                        val x = (screen / 2 - text.width / 2 - leftPx).coerceIn(0, maxOf(0, c.maxWidth - text.width))
                        text.place(x, (c.maxHeight - text.height) / 2)
                    }
                }
            }
        }
    }
}
