package com.ege.newswidget

import kotlin.math.roundToInt
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
private fun storedTextSize(): TextSize {
    val context = LocalContext.current
    val sizes = remember(context) { context.appStore.data.map { it.appTextSize() }.distinctUntilChanged() }
    return sizes.collectAsState(initial = TextSize.NORMAL).value
}

@Composable
fun AppTheme(
    mode: AppThemeMode = AppThemeMode.WALLPAPER,
    textSize: TextSize = storedTextSize(),
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        AppThemeMode.WALLPAPER -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK, AppThemeMode.BLACK -> true
    }
    val scheme = kesitColors(dark, mode == AppThemeMode.BLACK)
    // Keep Android's text preference and the original dp scale for layout and touch targets.
    val system = LocalDensity.current
    val adjusted = remember(system, textSize) {
        if (textSize == TextSize.NORMAL) system else Density(system.density, system.fontScale * textSize.scale)
    }
    CompositionLocalProvider(LocalDensity provides adjusted) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

// A dialog gets a separate Compose root with Android's density. Carry the host's
// density into it once, including when the user is resizing the preview itself.
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun AppSheet(
    onDismissRequest: () -> Unit,
    sheetState: androidx.compose.material3.SheetState,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismissRequest, sheetState = sheetState) {
        CompositionLocalProvider(LocalDensity provides density) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppFullScreenDialog(onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    // Some dialog windows report a zero navigation bar inset. Reserve at least the
    // host's bars, without adding the same space twice when both report it.
    val hostBars = WindowInsets.systemBarsIgnoringVisibility
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismissRequest,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        CompositionLocalProvider(LocalDensity provides density) {
            Box(Modifier.background(MaterialTheme.colorScheme.surface)
                .windowInsetsPadding(WindowInsets.safeDrawing.union(hostBars))) { content() }
        }
    }
}

@Composable
internal fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit = {},
) {
    val density = LocalDensity.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { CompositionLocalProvider(LocalDensity provides density, content = title) },
        text = { CompositionLocalProvider(LocalDensity provides density, content = text) },
        confirmButton = { CompositionLocalProvider(LocalDensity provides density, content = confirmButton) },
        dismissButton = { CompositionLocalProvider(LocalDensity provides density, content = dismissButton) },
    )
}

@Composable
fun regionName(r: Region) = stringResource(r.labelRes)

@Composable
fun topicName(t: Topic) = t.labelRes?.let { stringResource(it) } ?: t.keyword.orEmpty()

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

/** Only scale the Material track and thumb. Input and semantics belong to the full-size parent. */
@Composable
internal fun KesitSwitch(checked: Boolean) {
    Switch(checked = checked, onCheckedChange = null, modifier = Modifier.scale(.78f))
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .toggleable(checked, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f).padding(end = 6.dp), style = MaterialTheme.typography.bodyLarge)
        KesitSwitch(checked)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(
    options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit,
    swatch: ((T) -> Color?)? = null,
    marker: (@Composable (T) -> Unit)? = null,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val color = swatch?.invoke(o)
            FilterChip(
                selected = o == selected,
                onClick = { onSelect(o) },
                label = { Text(label(o)) },
                leadingIcon = if (marker != null) { { marker(o) } } else if (swatch == null) null else {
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

/** The first tab stays pinned when a home-country selector is present. */
@Composable
fun RegionPicker(selected: List<Region>, changeHome: (() -> Unit)? = null, onChange: (List<Region>) -> Unit) {
    val pinFirst = changeHome != null
    val start = if (pinFirst) 1 else 0
    var order by remember(selected) { mutableStateOf(selected) }
    var dragging by remember(selected) { mutableStateOf<Region?>(null) }
    var offset by remember(selected) { mutableStateOf(0f) }
    val save by rememberUpdatedState(onChange)
    order.forEachIndexed { i, r -> key(r) {
        Row(Modifier.fillMaxWidth().zIndex(if (dragging == r) 1f else 0f)
            .graphicsLayer { translationY = if (dragging == r) offset else 0f }
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (pinFirst && i >= start && selected.size > start + 1) {
                val name = regionName(r)
                val up = stringResource(R.string.move_region_up, name)
                val down = stringResource(R.string.move_region_down, name)
                Icon(painterResource(R.drawable.ic_reorder), stringResource(R.string.drag_country),
                    Modifier.size(48.dp).semantics {
                        customActions = buildList {
                            if (i > start) add(CustomAccessibilityAction(up) { save(selected.moved(i, i - 1)); true })
                            if (i < selected.lastIndex) add(CustomAccessibilityAction(down) { save(selected.moved(i, i + 1)); true })
                        }
                    }.pointerInput(r, selected) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { dragging = r; offset = 0f },
                            onDragEnd = { dragging = null; if (order != selected) save(order) },
                            onDragCancel = { dragging = null; order = selected },
                        ) { event, delta ->
                            event.consume()
                            val pos = order.indexOf(r)
                            val step = size.height + 4.dp.toPx()
                            offset = (offset + delta.y).coerceIn((start - pos) * step, (order.lastIndex - pos) * step)
                            val dest = pos + (offset / step).roundToInt()
                            if (dest != pos) {
                                order = order.moved(pos, dest)
                                offset -= (dest - pos) * step
                            }
                        }
                    }.padding(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            CountryMark(r)
            Text(regionName(r), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 10.dp))
            if (changeHome != null && i == 0) {
                TextButton(onClick = changeHome) {
                    Text(stringResource(R.string.home_country) + "  ▾", color = MaterialTheme.colorScheme.secondary)
                }
            } else {
                val name = regionName(r)
                @Composable
                fun action(symbol: String, label: Int, enabled: Boolean, click: () -> Unit) {
                    val description = stringResource(label, name)
                    androidx.compose.material3.IconButton(onClick = click, enabled = enabled) {
                        Text(symbol, Modifier.clearAndSetSemantics { contentDescription = description })
                    }
                }
                val canReorder = !pinFirst && selected.size > 1
                if (canReorder) action("↑", R.string.move_region_up, i > (if (pinFirst) 1 else 0)) {
                    onChange(selected.toMutableList().apply { add(i - 1, removeAt(i)) })
                }
                if (canReorder) action("↓", R.string.move_region_down, i < selected.lastIndex) {
                    onChange(selected.toMutableList().apply { add(i + 1, removeAt(i)) })
                }
                action("✕", R.string.remove_region, selected.size > 1) { onChange(selected - r) }
            }
        }
    } }
    AddRegionButton(selected, onChange)
}

@Composable
internal fun AddRegionButton(selected: List<Region>, onChange: (List<Region>) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    TextButton(onClick = { adding = true }) { Text("+  " + stringResource(R.string.add_country)) }
    if (adding) AddCountryDialog(selected, onDismiss = { adding = false }) { r -> adding = false; onChange(selected + r) }
}

@Composable
fun AddCountryDialog(selected: List<Region>, onDismiss: () -> Unit, onAdd: (Region) -> Unit) {
    val left = COUNTRIES.filter { it !in selected }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_country)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (left.isEmpty()) Text(stringResource(R.string.add_country_none))
                left.forEach { r ->
                    Row(Modifier.fillMaxWidth().clickable { onAdd(r) }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CountryMark(r)
                        Text(regionName(r), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Removable word chips plus a field to add one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordEditor(words: List<String>, onRemove: (String) -> Unit, onAdd: (String) -> Unit) {
    if (words.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            words.forEach { w -> FilterChip(selected = true, onClick = { onRemove(w) }, label = { Text("$w  ✕") }) }
        }
    }
    var word by remember { mutableStateOf("") }
    fun submit() {
        if (word.isBlank()) return
        onAdd(word.trim().replace(Regex("\\s+"), " "))
        word = ""
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = word,
            onValueChange = { word = it.take(60) },
            label = { Text(stringResource(R.string.add_keyword)) },
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = {
                submit()
                defaultKeyboardAction(androidx.compose.ui.text.input.ImeAction.Done)
            }),
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            enabled = word.isNotBlank(),
            onClick = ::submit,
        ) { Text(stringResource(R.string.add)) }
    }
}

/** Preset topics plus the user's own keywords. Never lets the list go empty. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopicPicker(selected: List<String>, onChange: (List<String>) -> Unit) {
    fun toggle(id: String) {
        val n = if (id in selected) selected - id else selected + id
        if (n.isNotEmpty()) onChange(n)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PRESET_TOPICS.filter { it.id != ForYou.ID }.forEach { t ->
            FilterChip(selected = t.id in selected, onClick = { toggle(t.id) }, label = { Text(topicName(t)) })
        }
    }
    val custom = selected.mapNotNull { topicOf(it) }.filter { it.isCustom }
    WordEditor(
        custom.map { it.keyword.orEmpty() },
        onRemove = { toggle(keywordTopicId(it)) },
        onAdd = { val id = keywordTopicId(it); if (id !in selected) onChange(selected + id) },
    )
}

// docs/brand: use deeper/lighter orange for readable text on tinted surfaces.
internal fun kesitColors(dark: Boolean, black: Boolean = false): androidx.compose.material3.ColorScheme {
    fun tone(light: Long, night: Long) = Color(if (dark) night else light)
    val ink = tone(0xFF111317, 0xFFF4F1EA)
    val page = if (black) Color.Black else tone(0xFFFFFEFA, 0xFF111317)
    val panel = tone(0xFFF4F1EA, 0xFF23262B)
    val accent = tone(0xFFA23015, 0xFFFF997B)
    val selected = tone(0xFFFFE6DC, 0xFF47261F)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = ink, onPrimary = tone(0xFFFFFFFF, 0xFF111317),
        primaryContainer = selected, onPrimaryContainer = accent, inversePrimary = page,
        secondary = accent, onSecondary = page,
        secondaryContainer = selected, onSecondaryContainer = accent,
        tertiary = accent, onTertiary = page,
        tertiaryContainer = selected, onTertiaryContainer = accent,
        background = page, onBackground = ink, surface = page, onSurface = ink,
        surfaceVariant = panel, onSurfaceVariant = tone(0xFF56514B, 0xFFCAC4BD),
        surfaceTint = Color.Transparent, inverseSurface = ink, inverseOnSurface = page,
        outline = tone(0xFF79736C, 0xFF99938D), outlineVariant = tone(0xFFDEDAD3, 0xFF414349),
        surfaceBright = tone(0xFFFFFFFF, 0xFF383A40), surfaceDim = tone(0xFFE2DFD9, 0xFF111317),
        surfaceContainerLowest = tone(0xFFFFFFFF, 0xFF0C0D10),
        surfaceContainerLow = panel, surfaceContainer = panel,
        surfaceContainerHigh = tone(0xFFEEEAE3, 0xFF2B2E33),
        surfaceContainerHighest = tone(0xFFE7E3DC, 0xFF34373D),
    )
}

/**
 * A short notice that floats over the bottom of the feed, in Gözet's card style: the app's raised surface with a hairline
 * border, the message on its own line, and the actions under it on the right, the main one filled. It reads the same in
 * every theme, and the actions wrap under each other at large font sizes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FloatingNotice(
    message: String, icon: Int, primary: String, onPrimary: () -> Unit,
    secondary: String? = null, onSecondary: () -> Unit = {}, filled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        color = colors.surfaceContainerHigh, contentColor = colors.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant),
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Surface(shape = CircleShape, color = colors.primaryContainer) {
                    Icon(painterResource(icon), null, Modifier.padding(7.dp).size(18.dp), tint = colors.onPrimaryContainer)
                }
                androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
                Text(message, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (secondary != null) androidx.compose.material3.TextButton(onClick = onSecondary) {
                    Text(secondary, color = colors.onSurfaceVariant)
                }
                if (filled) androidx.compose.material3.Button(onClick = onPrimary) { Text(primary) }
                else androidx.compose.material3.TextButton(onClick = onPrimary) { Text(primary, color = colors.primary) }
            }
        }
    }
}

/** Play's update bar: a new version is out, or it is downloaded and waits for a restart. */
@Composable
internal fun UpdateNotice(ready: Boolean, onLater: () -> Unit, onUpdate: () -> Unit, modifier: Modifier = Modifier) =
    FloatingNotice(
        message = androidx.compose.ui.res.stringResource(if (ready) R.string.play_update_ready else R.string.play_update_available),
        icon = if (ready) R.drawable.ic_refresh else R.drawable.ic_download,
        primary = androidx.compose.ui.res.stringResource(if (ready) R.string.update_restart else R.string.update_now), onPrimary = onUpdate,
        secondary = if (ready) null else androidx.compose.ui.res.stringResource(R.string.update_later), onSecondary = onLater,
        modifier = modifier,
    )

/** Debug builds only: shows one notice state over the feed for screenshots (notice_preview extra). */
internal object NoticePreview {
    val state = androidx.compose.runtime.mutableStateOf<String?>(null)

    @Composable
    fun Show(modifier: Modifier) {
        when (state.value) {
            "available" -> UpdateNotice(false, {}, {}, modifier)
            "ready" -> UpdateNotice(true, {}, {}, modifier)
            "old" -> androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.inverseSurface, modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(androidx.compose.ui.res.stringResource(R.string.play_update_available), Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = {}) { Text(androidx.compose.ui.res.stringResource(R.string.update_later), color = MaterialTheme.colorScheme.inverseOnSurface) }
                    TextButton(onClick = {}) { Text(androidx.compose.ui.res.stringResource(R.string.update_now), color = MaterialTheme.colorScheme.inversePrimary) }
                }
            }
            "muted" -> FloatingNotice(androidx.compose.ui.res.stringResource(R.string.muted_notice), R.drawable.ic_info,
                androidx.compose.ui.res.stringResource(R.string.settings), {}, filled = false, modifier = modifier)
        }
    }
}
