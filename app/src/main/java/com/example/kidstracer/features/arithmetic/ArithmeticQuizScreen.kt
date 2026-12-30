@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.kidstracer.features.arithmetic

import com.example.kidstracer.ui.Text
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.BackHandler
import android.Manifest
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.kidstracer.ui.PlayPage
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kidstracer.features.common.NumberPad
import com.example.kidstracer.features.voice.data.PilotLanguage

@Composable
fun ArithmeticQuizScreen(onBack: () -> Unit, vm: ArithmeticQuizViewModel = viewModel()) {
    val s by vm.ui.collectAsState()
    val ctx = LocalContext.current
    var micGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micGranted = ok
        if (ok) vm.startListening()
    }

    BackHandler(enabled = s.phase == QuizPhase.RUNNING) { vm.backToSetup() }
    val top = @Composable {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (s.phase == QuizPhase.RUNNING) vm.backToSetup() else onBack() }) {
                Text(if (s.phase == QuizPhase.RUNNING) "‹ Stop" else "‹ Back")
            }
            Text("Maths Quiz", Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            if (s.studentName.isNotEmpty()) Text(s.studentName, style = MaterialTheme.typography.labelLarge)
        }
    }
    key(s.phase) {
        when (s.phase) {
            QuizPhase.SETUP -> PlayPage(head = {}, picture = { top(); Sums(s, vm) }, rest = { Rounds(s, vm) })
            QuizPhase.RUNNING -> PlayPage(
                head = {}, picture = { top(); Running(s, vm) { if (micGranted) vm.startListening() else permLauncher.launch(Manifest.permission.RECORD_AUDIO) } },
                rest = { NumberPad(onDigit = vm::typeDigit, onBackspace = vm::backspace, onOk = vm::submitTyped) },
            )
            QuizPhase.DONE -> PlayPage(head = {}, picture = { top(); Done(s) }, rest = { AfterQuiz(vm, onBack) })
        }
    }
}

@Composable
private fun Sums(s: ArithmeticUi, vm: ArithmeticQuizViewModel) {
    Text("Language", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PilotLanguage.values().forEach { l ->
            FilterChip(selected = s.language == l, onClick = { vm.setLanguage(l) }, label = { Text(l.label) })
        }
    }
    Text("Sums to practise", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Op.values().forEach { op ->
            FilterChip(selected = op in s.ops, onClick = { vm.toggleOp(op) }, label = { Text("${op.symbol}  ${op.label}") })
        }
    }
    Text("Numbers", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Level.values().forEach { l ->
            FilterChip(selected = s.level == l, onClick = { vm.setLevel(l) }, label = { Text(l.label) })
        }
    }
    if (Op.MUL in s.ops || Op.DIV in s.ops) {
        Text("Times tables: " + when (s.level) {
            Level.L1 -> "1 to 3"; Level.L2 -> "2 to 5"; Level.L3 -> "2 to 10"
        }, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Rounds(s: ArithmeticUi, vm: ArithmeticQuizViewModel) {
    Text("Questions", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(5, 10, 20).forEach { n ->
            FilterChip(selected = s.count == n, onClick = { vm.setCount(n) }, label = { Text("$n") })
        }
    }
    Spacer(Modifier.height(8.dp))
    Button(onClick = vm::start, modifier = Modifier.fillMaxWidth().height(60.dp)) { Text("▶  Start quiz", fontSize = 20.sp) }
    Text(
        if (vm.micWaitsForGrownUp) "The app asks aloud. Answer by typing. A grown-up can switch on speaking in the Parent dashboard."
        else "The app asks aloud. Answer by tapping the mic and speaking, or by typing.", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Running(s: ArithmeticUi, vm: ArithmeticQuizViewModel, onMic: () -> Unit) {
    val q = s.question ?: return
    LinearProgressIndicator(progress = s.index.toFloat() / s.count, modifier = Modifier.fillMaxWidth())
    Text("Question ${s.index + 1} of ${s.count}", style = MaterialTheme.typography.bodySmall)
    Text("${q.a} ${q.op.symbol} ${q.b} = ?", fontSize = 48.sp, fontWeight = FontWeight.Bold)
    Text(if (s.typed.isEmpty()) "—" else s.typed, fontSize = 36.sp)
    // These lines keep their place when empty, so that the keys below never move away from a finger.
    Text(if (s.heard.isEmpty()) "" else "Heard: ${s.heard}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(s.message, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, minLines = 2)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = vm::speakQuestion, modifier = Modifier.weight(1f).height(52.dp)) { Text("🔊 Again") }
        if (vm.recognizerAvailable) {
            Button(
                onClick = { if (s.listening) vm.stopListening() else onMic() },
                modifier = Modifier.weight(1f).height(52.dp),
            ) { Text(if (s.listening) "👂 Listening…" else "🎤 Speak") }
        }
        OutlinedButton(onClick = vm::skip, modifier = Modifier.weight(1f).height(52.dp)) { Text("Skip ›") }
    }
}

@Composable
private fun Done(s: ArithmeticUi) {
    Text("★".repeat(s.stars) + "☆".repeat(3 - s.stars), fontSize = 44.sp)
    Text("Quiz finished!", style = MaterialTheme.typography.headlineSmall)
    s.scores.forEach {
        Text("${it.op.symbol} ${it.op.label}: ${it.correct} of ${it.total} right first time", style = MaterialTheme.typography.bodyLarge)
    }
    Text("Saved to the progress dashboard.", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun AfterQuiz(vm: ArithmeticQuizViewModel, onBack: () -> Unit) {
    Button(onClick = vm::start, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Play again") }
    OutlinedButton(onClick = vm::backToSetup, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Change settings") }
    TextButton(onClick = onBack) { Text("Home") }
}
