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
import androidx.compose.foundation.layout.height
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
private fun storedTextSize(): AppTextSize {
    val context = LocalContext.current
    val sizes = remember(context) { context.appStore.data.map { it.appTextSize() }.distinctUntilChanged() }
    return sizes.collectAsState(initial = AppTextSize.NORMAL).value
}

@Composable
fun AppTheme(
    mode: AppThemeMode = AppThemeMode.WALLPAPER,
    textSize: AppTextSize = storedTextSize(),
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
        if (textSize == AppTextSize.NORMAL) system else Density(system.density, system.fontScale * textSize.scale)
    }
    val type = GozetType(wideScreen())
    // Resistance at the ends of lists and pages (RubberBand.kt), off with reduced motion.
    val reduce = rememberReducedMotion()
    val band = remember(system, reduce) { RubberBandFactory(with(system) { 110.dp.toPx() }, reduce) }
    CompositionLocalProvider(LocalDensity provides adjusted, LocalGozetType provides type,
        androidx.compose.foundation.LocalOverscrollFactory provides band) {
        MaterialTheme(colorScheme = scheme, typography = type.material) {
            androidx.compose.foundation.layout.Box { content(); MessageBar.Host() }
        }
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
    // Sheets are on the page colour with text in the main colour (drawings).
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismissRequest, sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onSurface) {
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
fun TopicPicker(selected: List<String>, app: Boolean = false, mine: Boolean = false, onChange: (List<String>) -> Unit) {
    fun toggle(id: String) {
        // A widget's Bana Özel is a whole feed of its own: picking it clears the others, and another clears it.
        val n = when {
            id in selected -> selected - id
            !app && id == ForYou.ID -> listOf(id)
            else -> selected - ForYou.ID + id
        }
        // In the app the last category can go too (davranis.md, 3): Bana Özel, Gündem and Son haberler always stay in
        // the menu, so they aren't offered here. A widget keeps at least one.
        if (app || n.isNotEmpty()) onChange(n)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Kaynaklarım is a widget choice once the user has added outlets (davranis.md, 25).
        PRESET_TOPICS.filter { (it.id != ForYou.ID || !app) && (it.id != MINE_TOPIC || (!app && mine)) && !(app && (it.id == "TOP" || it.id == LATEST)) }.forEach { t ->
            FilterChip(selected = t.id in selected, onClick = { toggle(t.id) }, label = { Text(topicName(t)) })
        }
    }
    if (!app && ForYou.ID in selected) Hint(stringResource(R.string.widget_foryou_hint))
    val custom = selected.mapNotNull { topicOf(it) }.filter { it.isCustom }
    WordEditor(
        custom.map { it.keyword.orEmpty() },
        onRemove = { toggle(keywordTopicId(it)) },
        onAdd = { val id = keywordTopicId(it); if (id !in selected) onChange(selected - ForYou.ID + id) },
    )
}

// docs/brand: use deeper/lighter orange for readable text on tinted surfaces.
internal fun kesitColors(dark: Boolean, black: Boolean = false): androidx.compose.material3.ColorScheme {
    fun tone(light: Long, night: Long) = Color(if (dark) night else light)
    val ink = tone(0xFF111317, 0xFFF4F1EA)
    val page = if (black) Color.Black else tone(0xFFFFFEFA, 0xFF111317)
    val panel = tone(0xFFF4F1EA, 0xFF23262B)
    val accent = tone(0xFFA23015, 0xFFFF997B)
    // Kil (Ege, Dec 25) in the light theme; on it text and icons take a darker tone, the accent is too light there.
    val selected = tone(0xFFDDB08E, 0xFF47261F)
    val onSelected = tone(0xFF6E1E0B, 0xFFFF997B)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = ink, onPrimary = tone(0xFFFFFFFF, 0xFF111317),
        primaryContainer = selected, onPrimaryContainer = onSelected, inversePrimary = page,
        secondary = accent, onSecondary = page,
        secondaryContainer = selected, onSecondaryContainer = onSelected,
        tertiary = accent, onTertiary = page,
        tertiaryContainer = selected, onTertiaryContainer = onSelected,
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

/** Gözet's mark, in the ink of the current theme. */
@Composable
internal fun GozetMark(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.let { (it.red + it.green + it.blue) / 3f < 0.5f }
    androidx.compose.foundation.Image(painterResource(if (dark) R.drawable.ic_gozet_mark_dark else R.drawable.ic_gozet_mark_light), null, modifier)
}

private val Kiremit = androidx.compose.ui.graphics.Color(0xFFEB4E2D)

/**
 * Play's update offer as a sheet: Gözet's mark, a headline, one line, the main button across the sheet and a quiet
 * "Daha sonra". [ready] is the downloaded update waiting for a restart, with no "Daha sonra".
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun UpdateSheet(ready: Boolean, onUpdate: () -> Unit, onLater: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AppSheet(onDismissRequest = onLater, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp)) {
            // Not Kil: the logo's orange would vanish on it (OLCULER.md), so the card colour.
            Box(Modifier.size(56.dp).background(colors.surfaceContainer, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center) { GozetMark(Modifier.size(40.dp)) }
            androidx.compose.foundation.layout.Spacer(Modifier.size(16.dp))
            Text(androidx.compose.ui.res.stringResource(if (ready) R.string.update_ready_title else R.string.update_sheet_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
            // The restart needs no explanation (Ege): mark, headline, button.
            if (!ready) {
                androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
                Text(androidx.compose.ui.res.stringResource(R.string.update_sheet_body),
                    style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            }
            androidx.compose.foundation.layout.Spacer(Modifier.size(if (ready) 24.dp else 28.dp))
            androidx.compose.material3.Button(
                onClick = onUpdate, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Kiremit, contentColor = androidx.compose.ui.graphics.Color.White),
            ) {
                Text(androidx.compose.ui.res.stringResource(if (ready) R.string.update_restart else R.string.update_now),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
            }
            if (ready) androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
            else TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(androidx.compose.ui.res.stringResource(R.string.update_later), color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

/** While the update downloads: a thin Kiremit line along the top of the menu, over no story. */
@Composable
internal fun UpdateProgress(fraction: Float?, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.outlineVariant
    if (fraction == null) androidx.compose.material3.LinearProgressIndicator(modifier.fillMaxWidth().height(3.dp), color = Kiremit, trackColor = track)
    else androidx.compose.material3.LinearProgressIndicator({ fraction }, modifier.fillMaxWidth().height(3.dp), color = Kiremit, trackColor = track,
        drawStopIndicator = {})
}

/** A short notice that rises from the top of the menu, in the sheet's colour, with one quiet action. */
@Composable
internal fun QuietNotice(message: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        modifier = modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = colors.surfaceContainerLow, contentColor = colors.onSurface,
    ) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onAction) { Text(action, color = colors.secondary, style = MaterialTheme.typography.titleSmall) }
        }
    }
}

/** Debug builds only: shows one notice state over the feed for screenshots (notice_preview extra). */
internal object NoticePreview {
    val state = androidx.compose.runtime.mutableStateOf<String?>(null)

    @Composable
    fun Show(modifier: Modifier) {
        when (state.value) {
            "available" -> UpdateSheet(false, {}, {})
            "ready" -> UpdateSheet(true, {}, {})
            "downloading" -> androidx.compose.ui.window.Popup(alignment = Alignment.BottomCenter) { UpdateProgress(0.42f, modifier) }
            "muted" -> androidx.compose.ui.window.Popup(alignment = Alignment.BottomCenter) {
                QuietNotice(androidx.compose.ui.res.stringResource(R.string.muted_notice), androidx.compose.ui.res.stringResource(R.string.settings), {}, modifier)
            }
        }
    }
}
