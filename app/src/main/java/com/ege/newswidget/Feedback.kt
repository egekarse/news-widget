package com.ege.newswidget

import android.content.Context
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
import kotlinx.coroutines.launch
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

private const val LIMIT = 1500

/** Never attach account information, device identifiers, logs or a recipient. Null when it can't be sent. */
internal fun feedbackData(issue: Boolean, message: String): Map<String, Any>? {
    val body = message.trim()
    if (body.isEmpty() || body.length > LIMIT) return null
    return mapOf("k" to if (issue) "issue" else "idea", "m" to body, "at" to FieldValue.serverTimestamp())
}

/**
 * Stores the message in Firestore (feedback/{id}); Ege reads it in the Firebase console. The rules allow
 * only a create, so a retry of a message that already arrived is refused. [retry] treats that as sent.
 */
internal suspend fun submitFeedback(issue: Boolean, message: String, id: UUID, retry: Boolean): Boolean {
    val data = feedbackData(issue, message) ?: return false
    return withTimeoutOrNull(15_000) {
        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser == null) auth.signInAnonymously().await()
        try {
            FirebaseFirestore.getInstance().collection("feedback").document(id.toString()).set(data).await()
            true
        } catch (e: FirebaseFirestoreException) {
            if (retry && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) true else throw e
        }
    } ?: false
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
    var id by rememberSaveable { mutableStateOf(storage.getString("id", null)) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableIntStateOf(0) }
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val ready = true
    fun changed() {
        notice = 0
        id = null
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
        if (!ready || notice == R.string.feedback_failed) {
            Text(stringResource(if (ready) R.string.feedback_failed else R.string.feedback_unavailable),
                style = MaterialTheme.typography.bodyMedium, color = colors.error)
        }
        Button(enabled = ready && !busy && message.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), onClick = {
                if (busy) return@Button
                focus.clearFocus()
                val retry = id != null
                val requestId = id?.let { runCatching { UUID.fromString(it) }.getOrNull() } ?: UUID.randomUUID()
                id = requestId.toString()
                // A timeout can occur after Firestore has stored the message. Manual retries must
                // keep the same id, even after leaving this screen. Never send on page load.
                storage.edit().putString("message", message).putBoolean("issue", issue).putString("id", id).apply()
                draft = true
                busy = true
                notice = 0
                scope.launch {
                    try {
                        if (submitFeedback(issue, message, requestId, retry)) {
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
            }) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                Spacer(Modifier.width(8.dp))
            }
            Text(stringResource(when {
                busy -> R.string.feedback_sending
                notice == R.string.feedback_sent -> R.string.feedback_sent
                else -> R.string.feedback_send
            }))
        }
        if (draft && !busy) TextButton(modifier = Modifier.align(Alignment.CenterHorizontally), onClick = ::clear) { Text(stringResource(R.string.feedback_clear)) }
    }
}
