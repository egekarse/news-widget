package com.ege.newswidget

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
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
 * "Ad aşağıdan gelir" (Ege, Dec 27: "1 olsun"; ortak-tasarim/logo-gecisi.md): one value p, 0 the full logo, 1 the G
 * with the category's name. "özet" fades in place, then the name rises from under the line with the finger.
 */
internal object LogoMotion {
    const val START = 8f          // s in dp where the move begins
    const val PATH = 33.5f        // the feed's name row middle (65.5) to the strip's name middle (32)

    fun clamp(x: Float) = x.coerceIn(0f, 1f)
    fun smooth(t: Float) = t * t * (3 - 2 * t)
    fun target(s: Float) = clamp((s - START) / PATH)
    /** "özet": opacity 1 - k, moved up 3k dp. */
    fun fade(p: Float) = smooth(clamp(p / 0.44f))
    /** The name's move down from its place beside the G, in dp. */
    fun nameDrop(p: Float) = PATH * (1 - p)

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
    val sNow by rememberUpdatedState(s); val moving by rememberUpdatedState(scrolling)
    val p = remember { mutableFloatStateOf(if (reduced) (if (s() > 24f) 1f else 0f) else if (LogoMotion.target(s()) >= .5f) 1f else 0f) }
    LaunchedEffect(reduced) {
        if (reduced) {
            snapshotFlow { sNow() }.collect { v -> if (v > 24f) p.floatValue = 1f else if (v <= 4f) p.floatValue = 0f }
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
                val goal = LogoMotion.target(sNow())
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
    Box(modifier.fillMaxHeight()) {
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
        // The name, in a fixed area inside the strip that ends at the line and fades out over its last 8 dp.
        if (title.isNotBlank()) Box(Modifier.align(Alignment.CenterStart).padding(start = 46.dp + gWidth + 10.dp, end = 96.dp)
            .fillMaxHeight().clipToBounds()
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val f = 8.dp.toPx()
                drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - f, size.height),
                    topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - f), size = size.copy(height = f), blendMode = BlendMode.DstIn)
            }) {
            Text(title, Modifier.align(Alignment.CenterStart)
                .graphicsLayer {
                    alpha = if (p.floatValue <= 0f) 0f else 1f
                    translationY = LogoMotion.nameDrop(p.floatValue).dp.toPx()
                }
                .semantics { if (shown) heading() else invisibleToUser() },
                style = LocalGozetType.current.feedName, color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}
