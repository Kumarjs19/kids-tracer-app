package com.example.kidstracer.features.learning

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val MAX_MS = 2500

/** Records until [keepGoing] is false or [MAX_MS] has passed. Null when the microphone cannot be opened. */
@SuppressLint("MissingPermission") // The screen asks for the permission before it calls this.
private fun recordClip(keepGoing: () -> Boolean): ShortArray? {
    val min = AudioRecord.getMinBufferSize(SoundClip.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    if (min <= 0) return null
    val rec = AudioRecord(MediaRecorder.AudioSource.MIC, SoundClip.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 2)
    try {
        if (rec.state != AudioRecord.STATE_INITIALIZED) return null
        val all = ShortArray(SoundClip.RATE * MAX_MS / 1000)
        var n = 0
        rec.startRecording()
        while (n < all.size && keepGoing()) {
            val got = rec.read(all, n, minOf(1024, all.size - n))
            if (got <= 0) break
            n += got
        }
        return all.copyOf(n)
    } finally {
        rec.release()
    }
}

private fun shareSounds(ctx: Context, files: List<File>) {
    val zip = File(File(ctx.cacheDir, "sounds").apply { mkdirs() }, "kidstracer-letter-sounds.zip")
    ZipOutputStream(zip.outputStream()).use { z ->
        files.forEach { f -> z.putNextEntry(ZipEntry(f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
    }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", zip)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "Share letter sounds"))
}

/** For a teacher or parent: record each letter sound once, clearly. Lessons use a sound once the adult has confirmed that it is not a whole word. */
@Composable
fun RecordSoundsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val phonemes = remember {
        runCatching { Content.parse(ctx.assets.open("learning_journeys.json").bufferedReader().use { it.readText() }).phonemes }.getOrDefault(emptyList())
    }
    val sounds = remember { PhonemeSounds(ctx.applicationContext) }
    DisposableEffect(sounds) { onDispose { sounds.stop() } }
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var recording by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf(mapOf<String, String>()) }
    var micOk by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micOk = it }
    val done = remember(version) { phonemes.filter { sounds.has(it.id) }.map { it.id }.toSet() }
    val here = remember(version) { sounds.files() }

    fun record(p: Phoneme) {
        sounds.stop()
        recording = p.id
        notes = notes - p.id
        scope.launch {
            val raw = withContext(Dispatchers.IO) { runCatching { recordClip { recording == p.id } }.getOrNull() }
            val clip = raw?.let { SoundClip.tidy(it) }
            if (clip == null) {
                notes = notes + (p.id to if (raw == null) "The microphone could not be used." else "Too quiet. Hold the phone closer and try again.")
            } else {
                withContext(Dispatchers.IO) { sounds.save(p.id, SoundClip.wav(clip)) }
                SoundClip.advice(p.kind, SoundClip.millis(clip))?.let { notes = notes + (p.id to it) }
                sounds.play(p.id, unchecked = true)
            }
            if (recording == p.id) recording = null
            version++
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) { Text("‹ Back") }
                    Text("Record letter sounds", style = MaterialTheme.typography.titleLarge)
                }
                Text("${done.size} of ${phonemes.size} sounds ready", style = MaterialTheme.typography.titleMedium)
                Text("Best done by an early-years teacher, in a quiet room. Say only the sound, never the whole word: for b, just the very start of \"ball\", and not \"buh\". Until a sound is recorded, lessons use whole words instead.")
                val waiting = here.count { !sounds.checked(it.nameWithoutExtension) }
                if (waiting > 0) Text("$waiting recording(s) need checking below. Lessons do not use them yet.", color = MaterialTheme.colorScheme.error)
                Text("An adult's voice only. Recordings stay on this phone unless you share them.", style = MaterialTheme.typography.bodySmall)
                if (!micOk) Button(onClick = { ask.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Allow the microphone") }
                if (here.isNotEmpty()) OutlinedButton(onClick = { shareSounds(ctx, here) }) { Text("📤 Share recordings (${here.size})") }
            }
        }
        items(phonemes, key = { it.id }) { p ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("/${p.ipa}/  ${p.part}" + if (p.id in done) "  ✓" else "", style = MaterialTheme.typography.titleMedium)
                    Text(p.guide, style = MaterialTheme.typography.bodyMedium)
                    notes[p.id]?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                    val unchecked = remember(version, p.id) { sounds.recordedHere(p.id) && !sounds.checked(p.id) }
                    if (unchecked && recording == null) {
                        Text("Play it. Do you hear only the sound, or the word \"${p.word}\"?", style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = { sounds.play(p.id, unchecked = true) }) { Text("▶ Play") }
                        Button(onClick = { sounds.confirm(p.id); notes = notes - p.id; version++ }) { Text("Only the sound: use it") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (recording == p.id) Button(onClick = { recording = null }) { Text("■ Stop") }
                        else OutlinedButton(enabled = micOk && recording == null, onClick = { record(p) }) { Text(if (sounds.recordedHere(p.id)) "● Again" else "● Record") }
                        if (p.id in done) OutlinedButton(enabled = recording == null, onClick = { sounds.play(p.id, unchecked = true) }) { Text("▶ Play") }
                        if (sounds.recordedHere(p.id)) TextButton(enabled = recording == null, onClick = { sounds.delete(p.id); notes = notes - p.id; version++ }) { Text("Delete") }
                    }
                }
            }
        }
    }
}
