package com.ege.newswidget

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

private const val LIMIT = 1500

/** The server selects the mailbox. No account, device identifiers or logs are attached. */
private suspend fun submitFeedback(issue: Boolean, message: String, id: String): Boolean = withContext(Dispatchers.IO) {
    val deployment = BuildConfig.FEEDBACK_DEPLOYMENT
    if (deployment.isBlank() || message.isBlank() || message.length > LIMIT) return@withContext false
    val form = Uri.Builder().appendQueryParameter("kind", if (issue) "issue" else "idea")
        .appendQueryParameter("message", message).appendQueryParameter("id", id).build().encodedQuery!!
    val connection = URL("https://script.google.com/macros/s/$deployment/exec").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8000
        connection.readTimeout = 15000
        connection.instanceFollowRedirects = true
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        connection.outputStream.use { it.write(form.toByteArray()) }
        connection.responseCode == 200 && connection.inputStream.bufferedReader().use { it.readLine() == "OK:$id" }
    } finally {
        connection.disconnect()
    }
}

@Composable
internal fun FeedbackPage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storage = remember { context.getSharedPreferences("feedback_draft", Context.MODE_PRIVATE) }
    var draft by remember { mutableStateOf(storage.contains("message")) }
    var issue by rememberSaveable { mutableStateOf(storage.getBoolean("issue", false)) }
    var message by rememberSaveable { mutableStateOf(storage.getString("message", "").orEmpty()) }
    var id by rememberSaveable { mutableStateOf(storage.getString("id", null) ?: UUID.randomUUID().toString()) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableIntStateOf(0) }
    val ready = BuildConfig.FEEDBACK_DEPLOYMENT.isNotBlank()
    fun changed() {
        notice = 0
        id = UUID.randomUUID().toString()
    }
    fun clear() {
        storage.edit().clear().apply()
        draft = false
        message = ""
        changed()
    }
    Column(Modifier.fillMaxWidth().imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ChoiceChips(listOf(false, true), issue, {
            stringResource(if (it) R.string.feedback_bug else R.string.feedback_idea)
        }, { if (!busy && it != issue) { issue = it; changed() } })
        OutlinedTextField(value = message, onValueChange = {
            if (it.length <= LIMIT) { message = it; changed() }
        }, modifier = Modifier.fillMaxWidth(), minLines = 5, maxLines = 9, enabled = !busy,
            shape = MaterialTheme.shapes.large,
            placeholder = { Text(stringResource(if (issue) R.string.feedback_bug_prompt else R.string.feedback_idea_prompt)) },
            supportingText = { Text(stringResource(R.string.feedback_privacy)) })
        if (!ready) Hint(stringResource(R.string.feedback_unavailable))
        if (notice != 0) Text(stringResource(notice), style = MaterialTheme.typography.bodyMedium,
            color = if (notice == R.string.feedback_failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        Button(enabled = !busy && message.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            onClick = {
                if (!ready) {
                    storage.edit().putString("message", message).putBoolean("issue", issue).putString("id", id).apply()
                    draft = true
                    notice = R.string.feedback_saved
                } else {
                    busy = true
                    notice = 0
                    scope.launch {
                        try {
                            if (submitFeedback(issue, message.trim(), id)) {
                                clear()
                                notice = R.string.feedback_sent
                            } else notice = R.string.feedback_failed
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            notice = R.string.feedback_failed
                        } finally {
                            busy = false
                        }
                    }
                }
            }) {
            Text(stringResource(when {
                busy -> R.string.feedback_sending
                ready -> R.string.feedback_send
                else -> R.string.feedback_save
            }))
        }
        if (draft) TextButton(enabled = !busy, onClick = ::clear) { Text(stringResource(R.string.feedback_clear)) }
    }
}
