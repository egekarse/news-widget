package com.ege.newswidget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Open-source parts in Gözet, with their licences; the voice models' full texts come from the app's assets. */
private val LICENSES = listOf(
    Triple("Inter (The Inter Project Authors)", "SIL Open Font License 1.1. Cut to the letters Gözet uses.", listOf("licenses/inter-ofl.txt")),
    Triple("yazgı-tts-1 (Erkam Kavak)", "Apache License 2.0. Modified: converted to ONNX, int8 weights, sampling moved into Gözet.",
        listOf("licenses/yazgi/NOTICE", "licenses/yazgi/MODIFIED", "licenses/yazgi/LICENSE", "licenses/yazgi/ATTRIBUTION.md")),
    Triple("EMA Lightning (Canberk Aslan)", "Apache License 2.0. Modified: converted to ONNX for the phone.", listOf("licenses/ema.txt")),
    Triple("ONNX Runtime (Microsoft)", "MIT License", listOf("licenses/onnx.txt")),
    Triple("jsoup", "MIT License", listOf("licenses/jsoup.txt")),
    Triple("Coil", "Apache License 2.0", listOf("licenses/yazgi/LICENSE")),
    Triple("Android Jetpack, Jetpack Compose, Kotlin", "Apache License 2.0", listOf("licenses/yazgi/LICENSE")),
    Triple("Firebase Android SDK", "Apache License 2.0", listOf("licenses/yazgi/LICENSE")),
)

@Composable
fun LicensesDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf<List<String>?>(null) }
    AppFullScreenDialog(onDismissRequest = { if (open != null) open = null else onClose() }) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                TextButton(onClick = { if (open != null) open = null else onClose() }) { Text("← " + stringResource(R.string.back)) }
                val files = open
                if (files == null) LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
                    items(LICENSES) { (name, licence, f) ->
                        Column(Modifier.fillMaxWidth().clickable(enabled = f.isNotEmpty()) { open = f }.padding(vertical = 10.dp)) {
                            Text(name, style = MaterialTheme.typography.titleSmall)
                            Text(licence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    val lines = remember(files) {
                        files.flatMap { f -> listOf("── ${f.substringAfterLast('/')} ──") + runCatching { context.assets.open(f).bufferedReader().readLines() }.getOrDefault(emptyList()) + "" }
                    }
                    LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
                        items(lines) { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}
