package com.ege.newswidget

import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
internal fun VoiceChoices(selected: VoiceEngine, select: (VoiceEngine) -> Unit) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var playing by remember { mutableStateOf<VoiceEngine?>(null) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) playing = null
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    VoiceEngine.entries.forEach { voice ->
        val active = voice == playing
        val label = stringResource(voice.labelRes)
        val size = when (voice) {
            VoiceEngine.YAZGI -> YazgiFiles.MEGABYTES
            VoiceEngine.EMA -> 35
            VoiceEngine.PHONE -> null
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).selectable(voice == selected, role = Role.RadioButton) { select(voice) }
                .heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = voice == selected, onClick = null, modifier = Modifier.padding(12.dp))
                Column {
                    Text(label, style = MaterialTheme.typography.titleMedium)
                    if (size != null) Text("$size MB", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            FilledTonalIconButton(onClick = {
                failed = false
                if (!active && Briefing.state.value?.playing == true) Briefing.command(ctx, BriefingService.TOGGLE)
                playing = if (active) null else voice
            }) {
                Icon(painterResource(if (active) R.drawable.ic_stop else R.drawable.ic_play),
                    stringResource(if (active) R.string.stop_sample else R.string.play_sample, label))
            }
        }
    }
    if (failed) Hint(stringResource(R.string.sample_error))
    // The natural samples are short recordings from the actual engines, independent of model downloads.
    DisposableEffect(playing) {
        val main = Handler(Looper.getMainLooper())
        var disposed = false
        var audio: MediaPlayer? = null
        var tts: TextToSpeech? = null
        fun finish(error: Boolean) {
            main.post { if (!disposed) { failed = error; playing = null } }
        }
        val voice = playing
        if (voice != null) main.postDelayed({ if (!disposed) finish(true) }, 15_000)
        if (voice != null) runCatching {
            if (voice == VoiceEngine.PHONE) {
                tts = TextToSpeech(ctx.applicationContext) { status ->
                    main.post {
                        if (disposed) return@post
                        val engine = tts
                        if (status != TextToSpeech.SUCCESS || engine == null) finish(true)
                        else runCatching {
                            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(id: String?) = Unit
                                override fun onDone(id: String?) = finish(false)
                                @Deprecated("Legacy TTS callback")
                                override fun onError(id: String?) = finish(true)
                            })
                            val text = ctx.getString(R.string.sample_text)
                            Voice.prepare(engine, text, 100)
                            if (engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sample") != TextToSpeech.SUCCESS) finish(true)
                        }.onFailure { finish(true) }
                    }
                }
            } else {
                val player = checkNotNull(MediaPlayer.create(ctx,
                    if (voice == VoiceEngine.YAZGI) R.raw.sample_yazgi else R.raw.sample_ema))
                audio = player
                player.setOnCompletionListener { finish(false) }
                player.setOnErrorListener { _, _, _ -> finish(true); true }
                player.start()
            }
        }.onFailure { finish(true) }
        onDispose {
            disposed = true
            main.removeCallbacksAndMessages(null)
            audio?.release()
            tts?.stop()
            tts?.shutdown()
        }
    }
}
