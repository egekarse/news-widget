package com.ege.newswidget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

internal enum class SummaryLanguage(val label: String, val prompt: String) {
    ORIGINAL("", ""), TR("Türkçe", "Turkish"), EN("English", "English"),
    ES("Español", "Spanish"), DE("Deutsch", "German"), FR("Français", "French"),
    IT("Italiano", "Italian"), NL("Nederlands", "Dutch"), SV("Svenska", "Swedish"),
    PT("Português", "Portuguese"), AR("العربية", "Arabic")
}

internal fun summaryLanguage(value: String) = SummaryLanguage.entries.find { it.name == value }

@Composable
internal fun SummaryLanguagePicker(current: String, onPick: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val original = stringResource(R.string.summary_original)
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(summaryLanguage(current)?.label.orEmpty().ifEmpty { original }, Modifier.weight(1f))
            Text("▾")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            SummaryLanguage.entries.forEach { option ->
                DropdownMenuItem(text = { Text(option.label.ifEmpty { original }) }, onClick = {
                    expanded = false
                    onPick(option.name)
                })
            }
        }
    }
}

@Composable
internal fun FirstSummaryDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var choice by rememberSaveable { mutableStateOf(SummaryLanguage.ORIGINAL.name) }
    AppAlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.summary_language)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.summary_language_hint))
            SummaryLanguagePicker(choice) { choice = it }
        } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        confirmButton = { Button(onClick = { onPick(choice) }) { Text(stringResource(R.string.show_summary)) } })
}
