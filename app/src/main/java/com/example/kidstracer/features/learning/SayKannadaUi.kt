package com.example.kidstracer.features.learning

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.Text

/** The child says the word and hears if it was understood. It is practice: nothing is counted and nothing is kept. */
@Composable
internal fun SayItInKannada(id: String, word: String, voice: LessonVoice) {
    val ctx = LocalContext.current
    val ear = remember { KannadaListener(ctx) }
    var state by remember(id) { mutableIntStateOf(0) }   // 0 waits, 1 opens, 2 listens, 3 thinks
    var tries by remember(id) { mutableIntStateOf(0) }
    var heard by remember(id) { mutableStateOf<KannadaHeard?>(null) }
    var note by remember(id) { mutableStateOf("") }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(id, owner) {
        // The microphone never stays open when the child leaves the page or the app.
        val look = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { ear.cancel(); state = 0 } }
        owner.lifecycle.addObserver(look); onDispose { owner.lifecycle.removeObserver(look); ear.cancel() }
    }
    fun start() {
        voice.stopSpeaking(); note = ""; heard = null; state = 1
        ear.listen(word, onOpen = { state = 2 }, onThinking = { state = 3 }) { h -> state = 0; heard = h; if (h is KannadaHeard.NotYet || h is KannadaHeard.Yes) tries++; note = SayKannada.reply(h, word, tries) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) start() else note = SayKannada.REFUSED }
    Button(enabled = state == 0, modifier = Modifier.heightIn(min = 52.dp), onClick = {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start() else ask.launch(Manifest.permission.RECORD_AUDIO)
    }) { Text(when (state) { 1 -> "One moment…"; 2 -> "👂 Speak now…"; 3 -> "Thinking…"; else -> if (tries == 0) "🎤 Say $word" else "🎤 Say it again" }) }
    if (note.isNotEmpty()) MascotFeedback(note, cheer = heard is KannadaHeard.Yes, thinking = heard !is KannadaHeard.Yes)
}
