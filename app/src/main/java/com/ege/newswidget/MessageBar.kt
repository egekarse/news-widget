package com.ege.newswidget

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Short messages ("Bağlantı açılamadı", "Takip ettiklerine eklendi") in Gözet's own pill instead of Android's grey
 * toast (Ege, Dec 27). With no Gözet screen open, as after a notification button, Android's toast stays.
 */
internal object MessageBar {
    private val messages = MutableSharedFlow<Pair<String, Boolean>>(extraBufferCapacity = 4)
    @Volatile private var hosts = 0

    fun show(context: Context, id: Int, long: Boolean = false) = show(context, context.getString(id), long)

    fun show(context: Context, text: String, long: Boolean = false) {
        if (hosts > 0 && messages.tryEmit(text to long)) return
        Toast.makeText(context.applicationContext, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    /** Laid over every Gözet screen by AppTheme, above the bottom bar. */
    @Composable
    fun Host() {
        DisposableEffect(Unit) { hosts++; onDispose { hosts-- } }
        var current by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) {
            messages.collect { (text, long) -> current = text; delay(if (long) 4_000 else 2_500); current = null }
        }
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
            AnimatedVisibility(current != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
                val c = MaterialTheme.colorScheme
                Surface(shape = RoundedCornerShape(24.dp), color = c.primary, contentColor = c.background, shadowElevation = 4.dp,
                    modifier = Modifier.widthIn(max = 520.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(current.orEmpty(), Modifier.padding(horizontal = 20.dp, vertical = 14.dp), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
