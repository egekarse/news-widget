package com.ege.newswidget

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedbackKind(issue: Boolean, enabled: Boolean, select: (Boolean) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = {
        focus.clearFocus()
        expanded = it
    }) {
        Row(Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled).fillMaxWidth()
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(if (issue) R.drawable.ic_feedback else R.drawable.ic_edit), null,
                modifier = Modifier.size(20.dp), tint = colors.secondary)
            Text(stringResource(if (issue) R.string.feedback_bug else R.string.feedback_idea),
                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            ExposedDropdownMenuDefaults.TrailingIcon(expanded)
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false },
            shape = MaterialTheme.shapes.large, containerColor = colors.surfaceContainerHigh) {
            for (problem in listOf(false, true)) {
                DropdownMenuItem(
                    text = { Text(stringResource(if (problem) R.string.feedback_bug else R.string.feedback_idea)) },
                    leadingIcon = { Icon(painterResource(if (problem) R.drawable.ic_feedback else R.drawable.ic_edit),
                        null, Modifier.size(20.dp)) },
                    colors = MenuDefaults.itemColors(
                        textColor = if (problem == issue) colors.secondary else colors.onSurface,
                        leadingIconColor = if (problem == issue) colors.secondary else colors.onSurfaceVariant),
                    onClick = { expanded = false; select(problem) },
                )
            }
        }
    }
}

@Composable
internal fun FeedbackPage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storage = remember { context.getSharedPreferences("feedback_draft", Context.MODE_PRIVATE) }
    var draft by remember { mutableStateOf(storage.contains("message")) }
    var issue by rememberSaveable { mutableStateOf(draft && storage.getBoolean("issue", false)) }
    var message by rememberSaveable { mutableStateOf(storage.getString("message", "").orEmpty()) }
    var id by rememberSaveable { mutableStateOf(storage.getString("id", null) ?: UUID.randomUUID().toString()) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableIntStateOf(0) }
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val ready = BuildConfig.FEEDBACK_DEPLOYMENT.isNotBlank()
    fun changed() {
        notice = 0
        id = UUID.randomUUID().toString()
    }
    fun clear() {
        storage.edit().clear().apply()
        draft = false
        issue = false
        message = ""
        changed()
    }
    Column(Modifier.fillMaxWidth().imePadding().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainer) {
            Column {
                FeedbackKind(issue, !busy) { selected ->
                    if (selected != issue) { issue = selected; changed() }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outlineVariant)
                TextField(value = message, onValueChange = {
                    if (it.length <= LIMIT) { message = it; changed() }
                }, modifier = Modifier.fillMaxWidth(), minLines = 6, maxLines = 10, enabled = !busy,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                    placeholder = { Text(stringResource(if (issue) R.string.feedback_bug_prompt else R.string.feedback_idea_prompt)) })
            }
        }
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.feedback_privacy), Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            if (message.length >= LIMIT - 100) Text("${message.length}/$LIMIT", style = MaterialTheme.typography.labelSmall,
                color = if (message.length == LIMIT) colors.error else colors.onSurfaceVariant)
        }
        if (notice == R.string.feedback_failed) Text(stringResource(notice),
            style = MaterialTheme.typography.bodyMedium, color = colors.error)
        Button(enabled = !busy && message.isNotBlank() && notice != R.string.feedback_saved,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), onClick = {
                focus.clearFocus()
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
                notice == R.string.feedback_saved || notice == R.string.feedback_sent -> notice
                ready -> R.string.feedback_send
                else -> R.string.feedback_save
            }))
        }
        if (draft) TextButton(modifier = Modifier.align(Alignment.CenterHorizontally), enabled = !busy, onClick = ::clear) { Text(stringResource(R.string.feedback_clear)) }
    }
}
