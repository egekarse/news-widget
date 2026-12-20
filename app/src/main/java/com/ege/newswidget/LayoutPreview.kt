package com.ege.newswidget

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun supportsStoryThumbnail() = LocalDensity.current.fontScale < 1.25f &&
    LocalConfiguration.current.screenWidthDp >= 360

/** A scaled static story outline. No network, shimmering or tappable sample actions. */
@Composable
internal fun LayoutPreview(s: AppSettings) {
    val compact = s.density == 2
    val picture = !compact && s.showImages && supportsStoryThumbnail()
    val colors = MaterialTheme.colorScheme
    val bar = colors.onSurface.copy(alpha = .28f)
    val description = stringResource(when {
        compact -> R.string.layout_preview_compact
        picture -> R.string.layout_preview_image
        else -> R.string.layout_preview_text
    })
    Surface(Modifier.fillMaxWidth().animateContentSize(tween(180)).semantics { contentDescription = description },
        color = colors.surface, shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)) {
                        val line = Modifier.height(if (compact) 7.dp else 9.dp).background(bar, CircleShape)
                        Spacer(line.fillMaxWidth(.98f))
                        Spacer(line.fillMaxWidth(if (compact) .68f else .86f))
                        if (!compact) Spacer(line.fillMaxWidth(.56f))
                    }
                    if (picture) Spacer(Modifier.size(62.dp, 52.dp).background(colors.onSurface.copy(alpha = .14f), RoundedCornerShape(9.dp)))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Spacer(Modifier.size(11.dp).background(colors.secondary, RoundedCornerShape(3.dp)))
                    Spacer(Modifier.width(48.dp).height(5.dp).background(colors.secondary.copy(alpha = .68f), CircleShape))
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.width(34.dp).height(5.dp).background(bar, CircleShape))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 11.dp)) {
                Icon(painterResource(R.drawable.ic_more), null, Modifier.size(15.dp), tint = colors.onSurfaceVariant)
                Icon(painterResource(R.drawable.ic_save), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                if (s.personalize) HeartGlyph(Modifier.size(15.dp), colors.onSurfaceVariant, colors.secondary) { 0f }
            }
        }
    }
}
