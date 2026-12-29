package com.example.kidstracer.features.learning

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.kidstracer.ui.Text

/**
 * Answering by voice, the same on every page with a few answers: the microphone, what the app heard, and "did you say…?" when the
 * words were only nearly one of the answers. With [confirm] it always asks, for pages where an answer cannot be tried again. Not understanding is never a wrong answer. [onPick] gets the answer that was said.
 */
@Composable
internal fun SpeakAnswer(id: Any, q: Question, voice: LessonVoice, enabled: Boolean, confirm: Boolean = false, practice: Boolean = false, onPick: (Int) -> Unit) {
    if (!voice.canListen) return
    if (!q.canSay) { if (enabled) Text("👆 Tap your answer for this one.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center); return }
    var note by remember(id) { mutableStateOf("") }
    var maybe by remember(id) { mutableStateOf<Int?>(null) }
    val pick by rememberUpdatedState(onPick)
    val ctx = LocalContext.current
    DisposableEffect(id) { onDispose { voice.cancelListening() } }

    fun listen() {
        note = ""; maybe = null
        voice.listen(VoiceAnswers.sayable(q)) { words, err ->
            val r = VoiceAnswers.match(q, words).let { if (confirm && it is VoiceAnswers.Result.Picked) VoiceAnswers.Result.Maybe(it.index, it.heard) else it }
            note = VoiceAnswers.note(r, words, err, practice)
            when (r) {
                is VoiceAnswers.Result.Picked -> pick(r.index)
                is VoiceAnswers.Result.Maybe -> { maybe = r.index; voice.say("Did you say ${VoiceAnswers.sayable(q)[r.index]}?") }
                VoiceAnswers.Result.NotSure -> voice.say(if (words.isEmpty()) "Please say it once more." else "I heard ${words.first()}. Please say it once more.")
            }
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) listen() else note = VoiceAnswers.note(VoiceAnswers.Result.NotSure, emptyList(), 9, practice)
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (enabled) Button(
            enabled = !voice.listening, modifier = Modifier.heightIn(min = 52.dp),
            onClick = {
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
                else ask.launch(Manifest.permission.RECORD_AUDIO)
            },
        ) { Text(if (voice.micOpen) "👂 Speak now…" else if (voice.listening) "One moment…" else "🎤 Say it") }
        // While the child speaks the words appear as the phone hears them. Afterwards they stay, also when the answer was right.
        val shown = if (voice.listening && enabled) voice.hearing.takeIf { it.isNotBlank() }?.let { "“$it”" }.orEmpty() else note
        if (shown.isNotEmpty()) Text(shown, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        maybe?.takeIf { enabled && !voice.listening }?.let { i ->
            OutlinedButton(onClick = { maybe = null; note = ""; pick(i) }, Modifier.heightIn(min = 52.dp)) { Text("Yes, I said ${VoiceAnswers.sayable(q)[i]}") }
        }
    }
}
