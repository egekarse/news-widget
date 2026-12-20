package com.ege.newswidget

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun ArticleHeart(
    article: Article, modifier: Modifier = Modifier, iconSize: Dp = 24.dp, iconOffset: Dp = 0.dp,
    onGuidedLike: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val id = remember(article.link) { heartId(article.link) }
    val hearts by Interests.liked.collectAsState()
    val liked = id in hearts
    val label = stringResource(if (liked) R.string.unlike_story else R.string.like_story)
    val ink = LocalContentColor.current
    val accent = MaterialTheme.colorScheme.secondary
    val progress = animateFloatAsState(if (liked) 1f else 0f, tween(270), label = "heart")
    IconToggleButton(checked = liked, onCheckedChange = { checked ->
        // Replaying the tour must never undo an existing like.
        if (checked || onGuidedLike == null) Interests.rate(context, article, if (checked) Interests.Signal.LIKE else null)
        onGuidedLike?.invoke()
    },
        modifier = modifier.semantics { contentDescription = label }) {
        HeartGlyph(Modifier.offset(y = iconOffset).size(iconSize), ink, accent) { progress.value }
    }
}

@Composable
internal fun HeartGlyph(modifier: Modifier, ink: Color, accent: Color, progress: () -> Float) {
    androidx.compose.foundation.layout.Spacer(modifier.drawWithCache {
        val unit = size.width / 24f
        val heart = Path().apply {
            moveTo(12 * unit, 21 * unit)
            cubicTo(10 * unit, 19 * unit, 2 * unit, 14 * unit, 2 * unit, 8.5f * unit)
            cubicTo(2 * unit, 3 * unit, 8.5f * unit, 1 * unit, 12 * unit, 6 * unit)
            cubicTo(15.5f * unit, 1 * unit, 22 * unit, 3 * unit, 22 * unit, 8.5f * unit)
            cubicTo(22 * unit, 14 * unit, 14 * unit, 19 * unit, 12 * unit, 21 * unit)
            close()
        }
        val outline = Stroke(width = 1.9f * unit, join = StrokeJoin.Round)
        onDrawBehind {
            val t = progress()
            scale(1f + 0.52f * t * (1 - t)) {
                clipRect(top = (21 - 18 * t) * unit) { drawPath(heart, accent) }
                drawPath(heart, lerp(ink, accent, t), style = outline)
            }
        }
    })
}
