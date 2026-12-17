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
fun WelcomeScreen(s: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun edit(change: (AppSettings) -> AppSettings) = scope.launch { context.editApp(change) }
    var section by rememberSaveable { mutableStateOf("") }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding().imePadding()) {
            Column(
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
                Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.welcome_text), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                WelcomeChoice(
                    stringResource(R.string.home_country), "${s.home.flag} ${regionName(s.home)}",
                    section == "country", { section = if (section == "country") "" else "country" },
                ) {
                    ChoiceChips(Region.entries, s.home, { "${it.flag} ${regionName(it)}" }, { r ->
                        edit { it.copy(home = r) }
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
                SectionTitle(stringResource(R.string.notifications))
                SwitchRow(stringResource(R.string.breaking_alerts), s.breaking) { v -> edit { it.copy(breaking = v) } }
                SwitchRow(stringResource(R.string.digest_switch), s.digest) { v -> edit { it.copy(digest = v) } }
            }
            Button(
                onClick = { edit { it.copy(onboarded = true) } },
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp).fillMaxWidth().heightIn(min = 52.dp),
            ) { Text(stringResource(R.string.start_reading)) }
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
