package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton

/** The word alone and nothing else to read, so its look is what the child remembers. The sentence is only heard: it comes back as a question. */
@Composable
internal fun MeetLittleWord(word: String, gap: Gap, voice: LessonVoice, onNext: () -> Unit) {
    fun speak(slow: Boolean = false) = voice.say("This little word says $word. Listen: ${gap.with(word)} $word.", slow)
    LaunchedEffect(word, voice.ready) { speak() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(word, fontSize = 88.sp)
        Text("You will see this little word again and again. Look at it, say it, and look again.", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { speak() }) { Text("🔊 Hear it again") }
            OutlinedButton(onClick = { speak(slow = true) }) { Text("🐢 Slowly") }
        }
        PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
    }
}

/** Shows the first change of the chain, so the child knows what the game is. */
@Composable
internal fun MeetChain(words: List<LearningItem>, voice: LessonVoice, onNext: () -> Unit) {
    val (a, b) = words
    val at = WordChain.place(a.symbol, b.symbol) ?: 0
    val told = "This word says ${a.symbol}. Change one letter, and it says ${b.symbol}!"
    LaunchedEffect(a.id, voice.ready) { voice.say(told) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LetterBoxes(a.symbol, at)
        Text(a.emoji, fontSize = 44.sp)
        Text("⬇", fontSize = 32.sp)
        LetterBoxes(b.symbol, at)
        Text(b.emoji, fontSize = 44.sp)
        Text(told, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (voice.ready) OutlinedButton(onClick = { voice.say(told, slow = true) }) { Text("🐢 Slowly") }
        PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
    }
}

/** One word in boxes. The box at [mark] has a thick border as well as another colour, for a child who does not see the colour. */
@Composable
private fun LetterBoxes(word: String, mark: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        word.forEachIndexed { i, c ->
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).background(if (i == mark) Color(0xFFFFF3E0) else Color(0xFFEEEEEE))
                    .then(if (i == mark) Modifier.border(3.dp, Color(0xFFE65100), RoundedCornerShape(14.dp)) else Modifier),
                contentAlignment = Alignment.Center,
            ) { Text("$c", fontSize = 40.sp, color = Color(0xFF3E2723)) }
        }
    }
}

/** The child hears the next word and picks the letter that makes it. The whole chain is one answer: right only without a wrong letter. */
@Composable
internal fun ChangeCard(key: String, changes: List<WordChange>, voice: LessonVoice, onHint: () -> Unit, onResult: (Boolean) -> Unit, onNext: () -> Unit) {
    var at by rememberSaveable(key) { mutableIntStateOf(0) }
    var made by rememberSaveable(key) { mutableStateOf(false) }
    var missed by rememberSaveable(key) { mutableStateOf(false) }
    var wrong by remember(key, at) { mutableStateOf(setOf<Char>()) }
    var showHint by remember(key, at) { mutableStateOf(false) }
    val c = changes[at]
    val last = at == changes.lastIndex

    fun ask(slow: Boolean = false) {
        val words = "This says ${c.from.symbol}. Make it say ${c.to.symbol}."
        if (voice.canPlay(c.to.blend)) voice.perform(listOf(Say.Words(words)) + c.to.blend.map { Say.Sound(it) } + Say.Words(c.to.symbol), slow) else voice.say(words, slow)
    }

    fun pick(letter: Char) {
        if (made) return
        if (letter == c.answer) {
            made = true
            if (last && !missed) onResult(true)
            voice.say("Yes! Now it says ${c.to.symbol}.")
        } else {
            if (!missed) onResult(false)
            missed = true; wrong = wrong + letter
            voice.say("Good try! Listen to the ${c.part}: ${c.to.symbol}.", slow = true)
        }
    }

    LaunchedEffect(key, at, voice.ready) { if (!made) ask() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Change one letter to make this word.", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text("${at + 1} of ${changes.size}", style = MaterialTheme.typography.bodyMedium)
        Text(c.to.emoji, fontSize = 64.sp)
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { ask() }) { Text("🔊 Hear it") }
            OutlinedButton(onClick = { ask(slow = true) }) { Text("🐢 Slowly") }
        }
        LetterBoxes(if (made) c.to.symbol else c.from.symbol, c.place)
        if (made) {
            MascotFeedback("⭐ Now it says ${c.to.symbol}!", cheer = true)
            PrimaryActionButton(if (last) "Next" else "Next word", { if (last) onNext() else { made = false; at++ } }, Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                c.tiles.forEach { t ->
                    Button(onClick = { pick(t) }, enabled = t !in wrong, modifier = Modifier.size(80.dp), contentPadding = PaddingValues(0.dp)) { Text("$t", fontSize = 36.sp) }
                }
            }
            if (wrong.isNotEmpty()) MascotFeedback("Good try! Listen to the ${c.part} of the word again.", thinking = true)
            TextButton(onClick = { if (!showHint) onHint(); showHint = true }) { Text("💡 Hint") }
            if (showHint) Text("Say ${c.from.symbol}, then say the new word. Which sound is new at the ${c.part}?", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}
