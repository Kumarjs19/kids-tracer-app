package com.example.kidstracer.features.voice.ui

import com.example.kidstracer.ui.Text
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kidstracer.features.voice.data.PilotLanguage

/**
 * Kannada/English voice feasibility pilot. Developer/parent-facing for now:
 * it shows raw recogniser output so accuracy can be judged honestly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceQuizScreen(
    onBack: () -> Unit,
    vm: VoiceQuizViewModel = viewModel()
) {
    val s by vm.ui.collectAsState()
    val ctx = LocalContext.current

    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> micGranted = granted; if (granted) vm.startListening() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onBack) { Text("← Back") }
            Text("Voice pilot", style = MaterialTheme.typography.titleLarge)
        }

        if (!s.recognizerAvailable)
            Warn("No speech recogniser on this device. Install/enable the Google app.")
        if (s.ttsReady && !s.ttsHasLanguage)
            Warn("No ${s.language.label} text-to-speech voice installed. Install it in Settings > Text-to-speech.")

        // Language
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PilotLanguage.values().forEach { l ->
                FilterChip(
                    selected = s.language == l,
                    onClick = { vm.setLanguage(l) },
                    label = { Text(l.label) }
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = s.preferOffline, onCheckedChange = vm::setPreferOffline)
            Spacer(Modifier.width(8.dp))
            Text("Prefer on-device recognition")
        }
        OutlinedTextField(
            value = s.speakerTag, onValueChange = vm::setSpeaker,
            label = { Text("Speaker tag (e.g. child A, age 5)") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )

        // Question card
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val q = s.question
                Text(
                    text = if (q == null) "Press “Next question”" else "${q.a} + ${q.b} = ?",
                    style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center
                )
                if (s.questionText.isNotEmpty())
                    Text(s.questionText, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::nextQuestion) { Text("Next question") }
            OutlinedButton(onClick = vm::replay, enabled = s.question != null) { Text("Replay") }
        }

        // Push-to-talk. Mic is only open while this is LISTENING, with a visible indicator.
        val listening = s.phase == VoicePhase.LISTENING
        Button(
            onClick = {
                if (listening) vm.stopListening()
                else if (micGranted) vm.startListening()
                else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            enabled = s.question != null && s.phase != VoicePhase.SPEAKING,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (listening) Color(0xFFD32F2F) else MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.fillMaxWidth().height(72.dp)
        ) {
            Text(if (listening) "● Listening… tap to stop" else "🎤  Tap and answer", style = MaterialTheme.typography.titleLarge)
        }

        // Result
        s.lastCorrect?.let { ok ->
            Text(
                if (ok) "✓ Correct" else "✗ Not matched",
                color = if (ok) Color(0xFF2E7D32) else Color(0xFFC62828),
                style = MaterialTheme.typography.titleLarge
            )
            Text("Heard: “${s.lastHeard.ifEmpty { "(nothing)" }}”   parsed: ${s.lastParsed ?: "–"}")
            s.lastError?.let { Text("Recogniser error code: $it", color = Color(0xFFC62828)) }
        }

        Divider()

        // Stats
        val acc = if (s.trials == 0) "–" else "${(100 * s.correctCount / s.trials)}%"
        Text("Trials: ${s.trials}   Correct: ${s.correctCount}   Accuracy: $acc")
        Text("Median recognition latency: ${s.medianLatencyMs?.let { "$it ms" } ?: "–"}")

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { shareCsv(ctx, vm.csv()) }, enabled = s.trials > 0) { Text("Export CSV") }
            OutlinedButton(onClick = vm::clearLog, enabled = s.trials > 0) { Text("Clear log") }
        }
        Text(
            "Microphone opens only while you tap. No audio is saved.",
            style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun Warn(text: String) {
    Surface(color = Color(0xFFFFF3E0), shape = MaterialTheme.shapes.small) {
        Text(text, Modifier.padding(12.dp), color = Color(0xFFE65100))
    }
}

private fun shareCsv(ctx: Context, csv: String) {
    val i = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "KidsTracer voice pilot results")
        putExtra(Intent.EXTRA_TEXT, csv)
    }
    ctx.startActivity(Intent.createChooser(i, "Export pilot results"))
}
