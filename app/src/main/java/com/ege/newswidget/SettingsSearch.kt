package com.ege.newswidget

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.text.Normalizer

internal fun settingsSearchKey(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD)
    .lowercase().replace('ı', 'i').filterNot { it.category == CharCategory.NON_SPACING_MARK }.trim()

// Index only localised UI labels. Private values such as alert words and email never enter the index.
private fun settingsLabels(page: String, subscribed: Boolean, signedIn: Boolean): List<Int> = when (page) {
    "GENERAL" -> listOfNotNull(R.string.language.takeIf { Build.VERSION.SDK_INT >= 33 },
        R.string.background_toggle )
    "READING" -> listOf(R.string.theme, R.string.theme_dark, R.string.theme_light, R.string.density, R.string.balanced, R.string.compact,
        R.string.show_images)
    "TEXT_SIZE" -> listOf(R.string.text_size)
    "LANGUAGE" -> listOf(R.string.content_language, R.string.content_language_tr, R.string.content_language_en)
    "OPEN_WITH" -> listOf(R.string.open_with, R.string.open_reader, R.string.open_in_app_browser,
        R.string.ad_block, R.string.ai_summary_switch, R.string.summary_language)
    "WORDS" -> listOf(R.string.alert_words, R.string.tracking)
    "MUTED_WORDS" -> listOf(R.string.hidden_keywords, R.string.muted_words)
    "AUDIO" -> listOf(R.string.voice_title, R.string.listen_speed, R.string.briefing_length) +
        VoiceEngine.entries.map { it.labelRes }
    "NOTIFICATIONS" -> listOf(R.string.breaking_alerts, R.string.alert_sensitivity, R.string.alerts_per_hour,
        R.string.single_breaking, R.string.alert_words, R.string.keyword_setting, R.string.quiet_label, R.string.digest_title,
        R.string.digest_times)
    "OUTLETS" -> listOf(R.string.add_country, R.string.home_country, R.string.add_outlet, R.string.specialists,
        R.string.international_sources, R.string.hidden_sources)
    "TOPICS" -> listOf(R.string.hidden_keywords, R.string.muted_words, R.string.personalize_switch, R.string.you_like)
    "ACCOUNT" -> (if (signedIn) listOf(R.string.sign_out, R.string.delete_account)
        else listOf(R.string.email_login, R.string.sign_in_google, R.string.create_account, R.string.forgot_password)) +
        listOfNotNull(R.string.manage_plan.takeIf { subscribed })
    "ABOUT" -> listOf(R.string.licenses, R.string.revisit_setup)
    "LEGAL" -> listOf(R.string.legal_notice, R.string.legal_terms, R.string.legal_privacy, R.string.legal_delete) +
        listOfNotNull(R.string.legal_plan.takeIf { monetization?.sellsPlans == true })
    "AD_PREFS" -> listOf(R.string.ad_personal)
    "PREMIUM" -> listOf(R.string.remove_ads, R.string.restore_plan, R.string.ad_free_monthly, R.string.ad_free_yearly)
    else -> emptyList()
}

@Composable
internal fun SettingsSearch(pages: Map<String, Int>, onOpen: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.search_settings)
    IconButton(onClick = { open = true }) {
        Icon(painterResource(R.drawable.ic_search), label)
    }
    if (!open) return
    val subscribed = isSubscribed()
    val user by Account.user.collectAsState()
    PreferenceSheet(label, { open = false }) {
        var query by rememberSaveable { mutableStateOf("") }
        val focus = remember { FocusRequester() }
        OutlinedTextField(query, { query = it.take(80) }, Modifier.fillMaxWidth().focusRequester(focus),
            singleLine = true, shape = RoundedCornerShape(16.dp), placeholder = { Text(stringResource(R.string.search)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear_search))
                }
            })
        LaunchedEffect(focus) { focus.requestFocus() }
        val terms = settingsSearchKey(query).split(' ').filter { it.isNotEmpty() }
        var found = false
        for ((id, res) in pages) {
            if (id in listOf("TOUR", "LICENSES") || (subscribed && id == "PREMIUM") ||
                (id == "FEEDBACK" && !testDistribution && BuildConfig.FEEDBACK_DEPLOYMENT.isBlank())) continue
            val title = stringResource(res)
            val key = settingsSearchKey(title)
            val match = if (terms.all(key::contains)) "" else {
                settingsLabels(id, subscribed, user?.verified == true).map { stringResource(it) }
                    .firstOrNull { item -> terms.all((key + " " + settingsSearchKey(item))::contains) } ?: continue
            }
            if (found) PreferenceDivider()
            PreferenceLink(match.ifEmpty { title }, if (match.isEmpty()) "" else title) {
                open = false
                onOpen(id)
            }
            found = true
        }
        if (!found) Text(stringResource(R.string.no_settings), Modifier.padding(vertical = 18.dp))
    }
}
