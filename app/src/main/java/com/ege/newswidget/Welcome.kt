package com.ege.newswidget

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** First run: pick a home country, topics and alerts, then start reading. */
@Composable
fun WelcomeScreen(s: AppSettings, onComplete: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun edit(change: (AppSettings) -> AppSettings) = scope.launch { context.editApp(change) }
    var section by rememberSaveable { mutableStateOf("") }
    var step by rememberSaveable { mutableStateOf(0) }
    androidx.activity.compose.BackHandler(step > 0) { step-- }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding().imePadding()) {
            key(step) { Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(
                        painterResource(R.drawable.ic_launcher_fg), contentDescription = null,
                        modifier = Modifier.size(56.dp).background(Color(0xFF111317), CircleShape),
                    )
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                }
                Text("${step + 1} / 4", color = MaterialTheme.colorScheme.primary)
                val titles = listOf(R.string.welcome_title, R.string.pick_sources, R.string.pick_style, R.string.quick_tour)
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
                WelcomeChoice(
                    stringResource(R.string.topics), stringResource(R.string.selected_count, s.topics.size),
                    section == "topics", { section = if (section == "topics") "" else "topics" },
                ) {
                    Hint(stringResource(R.string.foryou_hint))
                    TopicPicker(s.topics) { l -> edit { it.copy(topics = l) } }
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
                    SwitchRow(stringResource(R.string.reading_default), s.readingDefault) { v -> edit { it.copy(readingDefault = v) } }
                    SectionTitle(stringResource(R.string.notifications))
                    SwitchRow(stringResource(R.string.breaking_alerts), s.breaking) { v -> edit { it.copy(breaking = v) } }
                    SwitchRow(stringResource(R.string.digest_switch), s.digest) { v -> edit { it.copy(digest = v) } }
                }
                else -> {
                    listOf(R.string.tour_tabs, R.string.tour_sources, R.string.tour_save, R.string.tour_follow).forEachIndexed { i, text ->
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                            Text("${i+1}   " + stringResource(text), Modifier.padding(14.dp))
                        }
                    }
                }
                }
            } }
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) TextButton(onClick = { step-- }) { Text(stringResource(R.string.back)) }
                Button(onClick = {
                    if (step < 3) step++ else if (onComplete != null) onComplete() else edit { it.copy(onboarded = true) }
                }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Text(stringResource(if (step == 3) R.string.start_reading else R.string.next))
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
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                }
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { content() }
            }
        }
    }
}
