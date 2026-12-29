@file:OptIn(ExperimentalLayoutApi::class)

package com.example.kidstracer.features.learning

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.Text

/**
 * The child reads a story to the owl, line by line, and sees which words the phone made out. There is no score, nothing is kept, and the
 * next line is always open. See [ReadCoach]. [listen] opens the microphone for one line; a test puts its own words there.
 */
@Composable
internal fun ReadToTutu(
    id: String, lines: List<String>, voice: LessonVoice, sounds: Map<String, List<String>>,
    listen: (String, (List<String>, Int?) -> Unit) -> Unit = { line, done -> voice.listen(listOf(line), reading = true, onHeard = done) }, micAllowed: Boolean? = null,
    /** Opens it on a page of its own instead of here. */ onOpen: (() -> Unit)? = null, /** Given when this is that page. */ onClose: (() -> Unit)? = null,
) {
    var open by rememberSaveable("$id tutu") { mutableStateOf(onClose != null) }
    if (!open) { OutlinedButton(onClick = { if (onOpen != null) onOpen() else open = true; voice.say("Read the story to me! Tap the microphone and read the line.") }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("🎤 Read it to Tutu") }; return }
    var at by rememberSaveable("$id line") { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (at >= lines.size) {
            MascotFeedback("You read me the whole story. Thank you!", cheer = true)
            LaunchedEffect(Unit) { voice.say("You read me the whole story. Thank you!") }
            TextButton(onClick = { at = 0 }) { Text("Read it again") }
            if (onClose != null) PrimaryActionButton("Back to the story", onClose, Modifier.fillMaxWidth())
        } else key(at) { OneLine("$id $at", lines[at], "Line ${at + 1} of ${lines.size}", voice, sounds, listen, micAllowed, last = at == lines.lastIndex) { voice.cancelListening(); voice.stopSpeaking(); at++ } }
    }
}

@Composable
private fun OneLine(id: String, line: String, where: String, voice: LessonVoice, sounds: Map<String, List<String>>, listen: (String, (List<String>, Int?) -> Unit) -> Unit, micAllowed: Boolean?, last: Boolean, onNext: () -> Unit) {
    val ctx = LocalContext.current
    var tries by remember(id) { mutableIntStateOf(0) }
    var heard by remember(id) { mutableStateOf<ReadCoach.Heard?>(null) }
    var note by remember(id) { mutableStateOf("") }
    DisposableEffect(id) { onDispose { voice.cancelListening() } }

    fun start() {
        note = ""
        listen(line) { words, error ->
            if (words.isEmpty()) note = ReadCoach.silent(error)
            else {
                tries++; val now = ReadCoach.listen(line, words)?.with(heard); if (now != null) heard = now
                note = ReadCoach.reply(line, now, tries)
                voice.say(note.replace("“", "").replace("”", ""))
            }
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) start() else note = ReadCoach.silent(9) }

    Text(where, style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // The full stop stays with its word.
        line.split(' ').forEachIndexed { i, w ->
            val ok = heard?.caught?.getOrNull(i); val shape = RoundedCornerShape(12.dp)
            Text(
                w, fontSize = 30.sp,
                modifier = Modifier.clip(shape).background(if (ok == true) Color(0xFFDFF5DC) else Color.Transparent)
                    .then(if (ok == false) Modifier.border(3.dp, Color(0xFF1565C0), shape) else Modifier)
                    .clickable(onClickLabel = "Hear it") { voice.sayWord(line, i, sounds[ReadAlong.word(line, i)]) }.padding(horizontal = 8.dp, vertical = 8.dp)
                    .semantics { if (ok != null) contentDescription = if (ok) "$w, heard" else "$w, read it again" },
            )
        }
    }
    if (voice.listening && voice.hearing.isNotBlank()) Text("“${voice.hearing}”", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    if (note.isNotEmpty()) MascotFeedback(note, cheer = heard?.all == true, thinking = heard?.all != true)
    if (heard?.all != true) PrimaryActionButton(
        if (voice.micOpen) "👂 Read now…" else if (voice.listening) "One moment…" else if (tries == 0) "🎤 Read this line" else "🎤 Read it once more", enabled = !voice.listening, modifier = Modifier.fillMaxWidth(),
        onClick = { if (micAllowed ?: (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)) start() else ask.launch(Manifest.permission.RECORD_AUDIO) },
    )
    val next = if (last) "I read it all" else "Next line"
    if (heard?.all == true) PrimaryActionButton(next, onNext, Modifier.fillMaxWidth()) else TextButton(onClick = onNext) { Text(next) }
}
