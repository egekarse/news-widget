package com.ege.newswidget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** First run: pick a home country, topics and alerts, then start reading. */
@Composable
fun WelcomeScreen(s: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun edit(change: (AppSettings) -> AppSettings) = scope.launch { context.editApp(change) }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Text("Pulse", fontSize = 44.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.welcome_text), style = MaterialTheme.typography.bodyLarge)

            SectionTitle(stringResource(R.string.home_country))
            ChoiceChips(Region.entries, s.home, { "${it.flag} ${regionName(it)}" }, { r -> edit { it.copy(home = r) } })

            SectionTitle(stringResource(R.string.topics))
            Hint(stringResource(R.string.foryou_hint))
            TopicPicker(s.topics) { l -> edit { it.copy(topics = l) } }

            SectionTitle(stringResource(R.string.notifications))
            SwitchRow(stringResource(R.string.breaking_alerts), s.breaking) { v -> edit { it.copy(breaking = v) } }
            SwitchRow(stringResource(R.string.digest_switch), s.digest) { v -> edit { it.copy(digest = v) } }

            Spacer(Modifier.height(24.dp))
            Button(onClick = { edit { it.copy(onboarded = true) } }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.start_reading))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
