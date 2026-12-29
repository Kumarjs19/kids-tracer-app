package com.example.kidstracer.features.mathteacher.ui

import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.Text
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.kidstracer.features.mathteacher.data.AnswerKind
import com.example.kidstracer.features.mathteacher.data.MathTeacherSwitch
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.PinGate
import com.example.kidstracer.features.voice.data.PilotLanguage

/** Off until a grown-up has read what is sent and switched it on with the PIN. */
@Composable
fun MathTeacherScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val switch = remember { MathTeacherSwitch(SharedPrefsStore(ctx)) }
    var on by remember { mutableStateOf(switch.on) }
    var asking by rememberSaveable { mutableStateOf(false) }
    when {
        on -> Teacher(onBack, onOff = { switch.on = false; on = false; asking = false })
        asking -> PinGate(onUnlocked = { switch.on = true; on = true }, onBack = { asking = false })
        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TextButton(onClick = onBack) { Text("← Back") }
            Text("The Maths Teacher is off", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("It answers maths questions with the help of the internet. The words of each question go to the maths server that is set up for this app, and from there numbers and sum words may go to an AI service. The child's name is not added, and no sound is sent.")
            Text("All lessons work without it.")
            Button(onClick = { asking = true }, Modifier.fillMaxWidth().height(56.dp)) { Text("Switch on with the PIN") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun Teacher(onBack: () -> Unit, onOff: () -> Unit, vm: MathTeacherViewModel = viewModel()) {
    val s by vm.ui.collectAsState()
    val ctx = LocalContext.current
    var showParents by remember { mutableStateOf(false) }
    var micGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micGranted = ok
        if (ok) vm.onMicTapped()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back") }
            TextButton(onClick = { showParents = true }) { Text("🔒 Parents") }
        }

        Text("Maths Teacher", fontSize = 30.sp, fontWeight = FontWeight.Bold)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PilotLanguage.values().forEach { l ->
                FilterChip(selected = s.language == l, onClick = { vm.setLanguage(l) },
                    label = { Text(l.label, fontSize = 20.sp) })
            }
        }

        if (s.ttsReady && !s.ttsHasLanguage) {
            Notice("No ${s.language.label} voice is installed, so I can only show answers. Ask a grown-up to install it in Settings > Text-to-speech.")
        }

        // Big push-to-talk button with a clearly visible recording state.
        val listening = s.phase == TeacherPhase.LISTENING
        val busy = s.phase == TeacherPhase.PROCESSING
        val color = when {
            listening -> Color(0xFFD32F2F)
            busy -> Color(0xFF9E9E9E)
            else -> Color(0xFF3F51B5)
        }
        Box(
            Modifier.size(150.dp).clip(CircleShape).background(color)
                .semantics { contentDescription = if (listening) "Stop listening" else "Ask a maths question" }
                .clickable(enabled = !busy) {
                    if (micGranted || listening) vm.onMicTapped()
                    else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
            contentAlignment = Alignment.Center,
        ) {
            if (busy) CircularProgressIndicator(color = Color.White)
            else Text(if (listening) "■" else "🎤", fontSize = 64.sp, color = Color.White)
        }

        Text(
            when (s.phase) {
                TeacherPhase.IDLE -> if (s.answer == null) TeacherStrings.greeting(s.language) else ""
                TeacherPhase.LISTENING -> TeacherStrings.listening(s.language)
                TeacherPhase.PROCESSING -> TeacherStrings.thinking(s.language)
                TeacherPhase.SPEAKING -> TeacherStrings.speaking(s.language)
                TeacherPhase.ERROR -> s.message
            },
            fontSize = 22.sp, textAlign = TextAlign.Center,
            color = if (s.phase == TeacherPhase.ERROR) MaterialTheme.colorScheme.error else Color.Unspecified,
        )

        if (s.question.isNotEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(if (s.language == PilotLanguage.KANNADA) "ನೀವು ಕೇಳಿದ್ದು" else "You asked", style = MaterialTheme.typography.labelLarge)
                    Text("“${s.question}”", fontSize = 22.sp)
                }
            }
        }

        s.answer?.let { a ->
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
                containerColor = if (a.kind == AnswerKind.REDIRECT || a.kind == AnswerKind.ERROR || a.kind == AnswerKind.LIMIT)
                    Color(0xFFFFF3E0) else Color(0xFFE8F5E9))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (a.kind == AnswerKind.ANSWER || a.kind == AnswerKind.NUMBER) {
                        a.expression?.let { Text(prettyExpression(it), fontSize = 26.sp, fontWeight = FontWeight.Medium) }
                        Text(a.answerText, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                        a.steps.forEach { Text("• $it", fontSize = 20.sp) }
                    } else {
                        Text(a.spokenText, fontSize = 22.sp)
                    }
                }
            }
        }

        // Replay / Stop / New topic. On a narrow phone the last one goes to the next line.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            Button(onClick = vm::replay, enabled = s.answer != null || s.phase == TeacherPhase.ERROR) { Text("▶ Replay", fontSize = 18.sp) }
            OutlinedButton(onClick = vm::stopSpeaking, enabled = s.phase == TeacherPhase.SPEAKING) { Text("■ Stop", fontSize = 18.sp) }
            OutlinedButton(onClick = vm::newTopic) { Text("New", fontSize = 18.sp) }
        }

        Text("Questions left today: ${s.remaining} of ${s.dailyLimit}",
            style = MaterialTheme.typography.labelLarge)
        Text("The microphone listens only after you tap it. Nothing you say is saved.",
            style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }

    if (showParents) {
        ParentControlsDialog(pin = vm.pin, limiter = vm.limiter, api = vm.api,
            onChanged = vm::refreshUsage, onOff = { showParents = false; onOff() }, onDismiss = { showParents = false; vm.refreshUsage() })
    }
}

private fun prettyExpression(e: String): String =
    e.replace("*", " × ").replace("/", " ÷ ").replace("+", " + ").replace("-", " − ")

@Composable
private fun Notice(text: String) {
    Surface(color = Color(0xFFFFF3E0), shape = MaterialTheme.shapes.small) {
        Text(text, Modifier.padding(12.dp), color = KidsColors.warning)
    }
}
