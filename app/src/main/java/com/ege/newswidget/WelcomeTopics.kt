package com.ege.newswidget

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.text.Collator
import java.util.Locale

private val starterTopics = listOf("TOP", LATEST)
/** The categories the first step offers; one of them has to be picked before Next. */
internal val welcomeIds by lazy { PRESET_TOPICS.map { it.id }.filterNot { it == ForYou.ID || it == MINE_TOPIC || it in starterTopics }.toSet() }

// Apply only at the end of initial setup. Replaying the tour must respect later removals.
internal fun AppSettings.completeWelcome(now: Long) = if (onboarded) this else copy(
    topics = (starterTopics + topics).distinct(), onboarded = true, alertsFrom = now,
    askedNotif = askedNotif || wantsAlerts(),
)

internal fun welcomeChoices(locale: Locale, label: (Topic) -> String): List<Topic> {
    val collator = Collator.getInstance(locale)
    return PRESET_TOPICS.filterNot { it.id == ForYou.ID || it.id == MINE_TOPIC || it.id in starterTopics }
        .sortedWith(compareBy(collator) { label(it) })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WelcomeTopics(selected: List<String>, toggle: (String) -> Unit) {
    val ctx = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val choices = remember(ctx, locale) { welcomeChoices(locale) { it.label(ctx) } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.topics), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.selected_count, choices.count { it.id in selected }),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
    }
    FlowRow(Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { topic ->
            val active = topic.id in selected
            val colors = MaterialTheme.colorScheme
            val fill by animateColorAsState(if (active) colors.secondaryContainer else colors.surfaceContainerLow)
            val stroke by animateColorAsState(if (active) colors.secondary.copy(alpha = .48f) else colors.outlineVariant.copy(alpha = .36f))
            Surface(checked = active, onCheckedChange = { toggle(topic.id) }, shape = CircleShape,
                color = fill, border = BorderStroke(1.dp, stroke),
                contentColor = if (active) colors.onSecondaryContainer else colors.onSurface) {
                Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 13.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TopicMarker(active)
                    Text(topicName(topic), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun TopicMarker(selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    val progress by animateFloatAsState(if (selected) 1f else 0f, label = "topic")
    Canvas(Modifier.size(16.dp)) {
        val d = size.minDimension
        val t = progress.coerceIn(0f, 1f)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, alpha: Float) {
            drawLine(if (selected) colors.onSecondary else colors.onSurfaceVariant,
                Offset(d * x1, d * y1), Offset(d * x2, d * y2), d * .105f, StrokeCap.Round, alpha = alpha)
        }
        drawCircle(colors.secondary, alpha = t)
        line(.18f, .5f, .82f, .5f, 1 - t)
        line(.5f, .18f, .5f, .82f, 1 - t)
        line(.25f, .52f, .43f, .69f, t)
        line(.43f, .69f, .75f, .34f, t)
    }
}
