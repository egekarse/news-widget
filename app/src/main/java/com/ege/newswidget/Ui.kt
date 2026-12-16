package com.ege.newswidget

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun AppTheme(mode: AppThemeMode = AppThemeMode.WALLPAPER, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = when (mode) {
        AppThemeMode.WALLPAPER -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK, AppThemeMode.BLACK -> true
    }
    var scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    if (mode == AppThemeMode.BLACK) scheme = scheme.copy(background = Color.Black, surface = Color.Black)
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = 20.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(
    options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit,
    swatch: ((T) -> Color?)? = null,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val color = swatch?.invoke(o)
            FilterChip(
                selected = o == selected,
                onClick = { onSelect(o) },
                label = { Text(label(o)) },
                leadingIcon = if (swatch == null) null else {
                    {
                        Box(
                            Modifier.size(14.dp).clip(CircleShape)
                                .background(color ?: MaterialTheme.colorScheme.primary)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        )
                    }
                },
            )
        }
    }
}

/** Countries, kept in the order they're listed. Never lets the list go empty. */
@Composable
fun RegionPicker(selected: List<Region>, onChange: (List<Region>) -> Unit) {
    Region.entries.forEach { r ->
        val on = r in selected
        Row(
            Modifier.fillMaxWidth().clickable {
                val n = if (on) selected - r else (selected + r).sortedBy { it.ordinal }
                if (n.isNotEmpty()) onChange(n)
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = on, onCheckedChange = null, modifier = Modifier.padding(12.dp))
            Text("${r.flag}  ${r.label}", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Preset sections plus the user's own keywords. Never lets the list go empty. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopicPicker(selected: List<String>, onChange: (List<String>) -> Unit) {
    fun toggle(id: String) {
        val n = if (id in selected) selected - id else selected + id
        if (n.isNotEmpty()) onChange(n)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PRESET_TOPICS.forEach { t ->
            FilterChip(selected = t.id in selected, onClick = { toggle(t.id) }, label = { Text(t.label) })
        }
    }
    val custom = selected.mapNotNull { topicOf(it) }.filter { it.isCustom }
    if (custom.isNotEmpty()) {
        Hint("Your keywords (tap to remove)")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            custom.forEach { t ->
                FilterChip(selected = true, onClick = { toggle(t.id) }, label = { Text("${t.label}  ✕") })
            }
        }
    }
    var word by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = word,
                onValueChange = { word = it.take(60) },
                label = { Text("Add a keyword, e.g. Barcelona") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                enabled = word.isNotBlank(),
                onClick = {
                    val id = keywordTopicId(word)
                    if (id !in selected) onChange(selected + id)
                    word = ""
                },
            ) { Text("Add") }
        }
    }
}
