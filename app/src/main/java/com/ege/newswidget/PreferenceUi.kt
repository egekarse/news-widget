package com.ege.newswidget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun PreferenceGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(vertical = 6.dp), shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), content = content)
    }
}

@Composable
internal fun PreferenceDivider() {
    HorizontalDivider(thickness = .5.dp, color = MaterialTheme.colorScheme.outlineVariant)
}

// Keep the value beside its label when it fits, and let it move below on narrow screens.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PreferenceLink(label: String, value: String = "", onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 52.dp).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, Modifier.padding(end = 10.dp), style = MaterialTheme.typography.bodyLarge)
            if (value.isNotBlank()) Text(value, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.CenterVertically), color = MaterialTheme.colorScheme.secondary,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PreferenceToggle(label: String, checked: Boolean, icon: Int? = null, detail: String? = null,
    onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
        .heightIn(min = 54.dp).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f).padding(end = 6.dp)) {
            Text(label, style = if (icon == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium)
            if (detail != null) Hint(detail)
        }
        KesitSwitch(checked)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PreferenceSheet(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AppSheet(dismiss, rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = dismiss) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.done_legal))
                }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 24.dp),
                content = content)
        }
    }
}

@Composable
internal fun PreferenceEditor(label: String, value: String, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    PreferenceLink(label, value) { open = true }
    if (open) PreferenceSheet(label, { open = false }, content)
}

@Composable
internal fun <T> PreferenceChoice(label: String, options: List<T>, selected: T,
    name: @Composable (T) -> String, marker: (@Composable (T) -> Unit)? = null, onSelect: (T) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    PreferenceLink(label, name(selected)) { open = true }
    if (open) PreferenceSheet(label, { open = false }) {
        Column(Modifier.selectableGroup()) {
            options.forEach { option ->
                Row(Modifier.fillMaxWidth().selectable(option == selected, role = Role.RadioButton) {
                    open = false
                    if (option != selected) onSelect(option)
                }.heightIn(min = 52.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    marker?.invoke(option)
                    Text(name(option), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    RadioButton(selected = option == selected, onClick = null)
                }
            }
        }
    }
}

@Composable
internal fun selectionSummary(items: List<String>): String = when (items.size) {
    0 -> stringResource(R.string.add)
    1 -> items.first()
    else -> stringResource(R.string.selection_summary, items.first(), items.size - 1)
}
