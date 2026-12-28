package com.example.kidstracer.features.learning

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.ui.AnswerButton
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton

/** How to read a word nobody has read to you, shown with one the child knows. The new words themselves stay hidden. */
@Composable
internal fun MeetSoundingOut(voice: LessonVoice, known: List<String>, onNext: () -> Unit) {
    val told = "These words are new. You can read them on your own! Say each sound. Then push the sounds together."
    fun speak(slow: Boolean = false) =
        if (voice.canPlay(known)) voice.perform(listOf(Say.Words("$told Like this.")) + known.map { Say.Sound(it) } + Say.Words("cat!"), slow) else voice.say(told, slow)
    LaunchedEffect(voice.ready) { speak() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Read new words", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text("c  ·  a  ·  t", fontSize = 48.sp)
        Text("⬇", fontSize = 32.sp)
        Text("cat 🐱", fontSize = 48.sp)
        Text(told, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { speak() }) { Text("🔊 Hear it again") }
            OutlinedButton(onClick = { speak(slow = true) }) { Text("🐢 Slowly") }
        }
        PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
    }
}

/**
 * New words, one after another. The voice never says a word before it has been read. A letter can be tapped for its recorded
 * sound, which counts as help. All words together are one answer: right only without a wrong picture.
 */
@Composable
internal fun DecodeCard(id: String, tasks: List<Question>, words: List<LearningItem>, voice: LessonVoice, onHint: () -> Unit, onResult: (Boolean) -> Unit, onNext: () -> Unit) {
    var at by rememberSaveable(id) { mutableIntStateOf(0) }
    var solved by rememberSaveable(id) { mutableStateOf(false) }
    var missed by rememberSaveable(id) { mutableStateOf(false) }
    var wrong by remember(id, at) { mutableStateOf(setOf<Int>()) }
    val q = tasks[at]; val w = words[at]
    val last = at == tasks.lastIndex
    val soundsOut = w.blend.map { Say.Sound(it) }

    fun pick(i: Int) {
        if (solved || i in wrong) return
        if (i == q.answerIndex) {
            solved = true
            if (last && !missed) onResult(true)
            if (voice.canPlay(w.blend)) voice.perform(listOf(Say.Words("Yes!")) + soundsOut + Say.Words("${w.symbol}!")) else voice.say("Yes! It says ${w.symbol}!")
        } else {
            if (!missed) onResult(false)
            missed = true; wrong = wrong + i
            val again = "Good try! Look at every letter, from the first to the last."
            if (voice.canPlay(w.blend)) voice.perform(listOf(Say.Words(again)) + soundsOut, slow = true) else voice.say(again)
        }
    }

    LaunchedEffect(id, at, voice.ready) { if (!solved) voice.say("Read this new word. Which picture is it?") }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Read this new word. Which picture is it?", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text("Word ${at + 1} of ${tasks.size}", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            w.symbol.forEachIndexed { i, c ->
                val sound = listOf(w.blend[i])
                Box(
                    Modifier.size(76.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFF3E0))
                        .clickable(enabled = !solved && voice.canPlay(sound), onClickLabel = "Hear the sound") { onHint(); voice.perform(listOf(Say.Sound(sound[0]))) },
                    contentAlignment = Alignment.Center,
                ) { Text("$c", fontSize = 44.sp, color = Color(0xFF3E2723)) }
            }
        }
        if (!solved && w.blend.any { voice.canPlay(listOf(it)) }) Text("Stuck? Tap a letter to hear its sound.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        q.options.forEachIndexed { i, o ->
            key(id, at, i) { AnswerButton(o, { pick(i) }, enabled = !solved && i !in wrong, right = solved && i == q.answerIndex, wrong = i in wrong) }
        }
        var showHint by remember(id, at) { mutableStateOf(false) }
        if (!solved) {
            TextButton(onClick = { if (!showHint) onHint(); showHint = true }) { Text("💡 Hint") }
            if (showHint) Text(q.hint, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        if (solved) {
            MascotFeedback("⭐ You read ${w.symbol} on your own!".takeIf { wrong.isEmpty() } ?: "✔ That's it! It says ${w.symbol}.", cheer = true)
            PrimaryActionButton(if (last) "Next" else "Next word", { if (last) onNext() else { solved = false; at++ } }, Modifier.fillMaxWidth())
        } else if (wrong.isNotEmpty()) MascotFeedback("Good try! Look at every letter, from the first to the last.", thinking = true)
    }
}
