package com.ege.newswidget

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.key
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** First run: pick a home country, topics and alerts, then start reading. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WelcomeScreen(s: AppSettings, onComplete: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun edit(change: (AppSettings) -> AppSettings) = scope.launch { context.editApp(change) }
    var section by rememberSaveable { mutableStateOf("") }
    var step by rememberSaveable { mutableStateOf(0) }
    androidx.activity.compose.BackHandler(step > 0) { step-- }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 620.dp).fillMaxSize()) {
                key(step) { Column(
                    Modifier.weight(1f).pageEntrance(step).verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val darkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                    Image(
                        painterResource(if (darkSurface) R.drawable.kesit_wordmark_dark else R.drawable.kesit_wordmark_light),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier.size(156.dp, 48.dp),
                    )
                    Text("${step + 1} / 3", color = MaterialTheme.colorScheme.primary)
                    val titles = listOf(R.string.welcome_title, R.string.pick_sources, R.string.pick_style)
                    Text(stringResource(titles[step]), style = MaterialTheme.typography.headlineSmall)
                    when (step) {
                    0 -> {
                    Text(
                        stringResource(R.string.welcome_text), style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    WelcomeChoice(
                        stringResource(R.string.home_country), "${s.home.flag} ${regionName(s.home)}",
                        section == "country", { section = if (section == "country") "" else "country" },
                    ) {
                        ChoiceChips(Region.entries, s.home, { "${it.flag} ${regionName(it)}" }, { r ->
                            edit { it.copy(home = r, breakingRegions = listOf(r)) }
                            section = ""
                        })
                    }
                    Text(stringResource(R.string.selected_count, s.topics.size), style = MaterialTheme.typography.labelLarge)
                    val cards = PRESET_TOPICS.filter { it.id != ForYou.ID }
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        cards.forEach { topic ->
                            val selected = topic.id in s.topics
                            val tint = androidx.compose.animation.animateColorAsState(
                                if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
                            )
                            Surface(
                                selected = selected,
                                onClick = { edit { old ->
                                    val ids = if (topic.id in old.topics) old.topics - topic.id else old.topics + topic.id
                                    if (ids.isEmpty()) old else old.copy(topics = ids)
                                } },
                                shape = RoundedCornerShape(14.dp),
                                color = tint.value,
                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            ) {
                                Row(
                                    Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(if (selected) "✓" else "＋", Modifier.widthIn(min = 18.dp).clearAndSetSemantics {}, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                                    Text(topicName(topic), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                    }
                    1 -> {
                        Hint(stringResource(R.string.pick_sources_hint))
                        OutletChoices(s, Feeds.outlets(s.home)) { name -> edit { it.toggleOutlet(name) } }
                        SectorMenu(s, true) { name -> edit { it.toggleOutlet(name) } }
                    }
                    2 -> {
                        Hint(stringResource(R.string.pick_style_hint))
                        DensityPicker(s) { v -> edit { it.copy(density = v) } }
                        ArticleOpeningPicker(s) { edit(it) }
                        SectionTitle(stringResource(R.string.notifications))
                        SwitchRow(stringResource(R.string.breaking_alerts), s.breaking) { v -> edit { it.copy(breaking = v) } }
                        SwitchRow(stringResource(R.string.digest_switch), s.digest) { v -> edit { it.copy(digest = v) } }
                    }
                    }
                } }
                androidx.compose.material3.HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (step > 0) TextButton(onClick = { step-- }) { Text(stringResource(R.string.back)) }
                    Button(onClick = {
                        if (step < 2) step++ else if (onComplete != null) onComplete() else edit {
                            it.copy(onboarded = true, alertsFrom = System.currentTimeMillis())
                        }
                    }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Text(stringResource(if (step == 2) R.string.start_reading else R.string.next))
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeChoice(title: String, summary: String, expanded: Boolean, toggle: () -> Unit, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column {
            Surface(onClick = toggle, color = Color.Transparent) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(summary, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(stringResource(if (expanded) R.string.collapse_choice else R.string.edit_choice),
                        color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge)
                }
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { content() }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun FeedGuide(spot: TourSpotlight, menuOpen: Boolean, change: (Int) -> Unit) {
    val step = spot.step
    val hints = listOf(R.string.tour_sources, R.string.tour_tabs, R.string.tour_follow, R.string.tour_save, R.string.tour_library)
    androidx.activity.compose.BackHandler(!menuOpen) { change(-1) }
    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp).onGloballyPositioned { spot.guide = it.boundsInRoot() }, shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.4f).dp)
            .verticalScroll(key(step) { rememberScrollState() }).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("${step + 1} / ${hints.size}   " + stringResource(R.string.quick_tour), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge)
            Text(stringResource(hints[step]), style = MaterialTheme.typography.bodyMedium)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { change(-1) }) { Text(stringResource(R.string.skip_tour)) }
                if (step > 0) TextButton(onClick = { change(step - 1) }) { Text(stringResource(R.string.back)) }
                val last = step == hints.lastIndex
                Button(onClick = { change(if (last) -1 else step + 1) }) {
                    Text(stringResource(if (last) R.string.start_reading else R.string.next))
                }
            }
        }
    }
}
