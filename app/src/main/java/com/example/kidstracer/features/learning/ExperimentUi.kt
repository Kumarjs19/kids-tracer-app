package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.ui.AnswerButton
import com.example.kidstracer.ui.Answers
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton

/** The picture of an experiment at one moment. Things glide to their new place, so the child sees it happen. */
@Composable
internal fun ExperimentStage(e: Experiment, moment: Int) {
    BoxWithConstraints(
        Modifier.widthIn(max = 520.dp).fillMaxWidth().height(220.dp).clip(RoundedCornerShape(20.dp))
            .background(if (e.place == "floor") Color(0xFFFFF3E0) else Color(0xFFE1F5FE))
            .clearAndSetSemantics { contentDescription = "Picture: ${e.shows[moment]}"; liveRegion = LiveRegionMode.Polite },
    ) {
        val w = maxWidth; val h = maxHeight
        when (e.place) {
            "outside" -> Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(h * 0.3f).background(Color(0xFFA5D6A7)))
            "water" -> Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(h * WATER).background(Color(0xFF81D4FA)))
        }
        // Three drops need only one label.
        e.actors.forEachIndexed { i, a -> key(i) { ActorView(a, moment, w, h, label = a.emoji.isNotEmpty() && e.actors.indexOfFirst { it.name == a.name } == i) } }
    }
}

private const val WATER = 0.55f

@Composable
private fun BoxWithConstraintsScope.ActorView(a: Actor, moment: Int, w: Dp, h: Dp, label: Boolean) {
    val p = a.at[moment]
    val x by animateFloatAsState(p.x, tween(MOVE_MS), label = "x")
    val y by animateFloatAsState(p.y, tween(MOVE_MS), label = "y")
    val size by animateFloatAsState(p.size, tween(MOVE_MS), label = "size")
    val turn by animateFloatAsState(p.turn, tween(MOVE_MS), label = "turn")
    val drawn = a.emoji.isEmpty()
    val beam = a.name == "seesaw"
    val wide = if (beam) 230.dp else if (drawn) 110.dp else 80.dp; val high = if (beam) 12.dp else if (drawn) 26.dp else 80.dp
    Box(
        Modifier.offset(w * x - wide / 2, h * y - high / 2).size(wide, high).graphicsLayer { scaleX = size; scaleY = size; rotationZ = turn; alpha = if (size < 0.02f) 0f else 1f },
        contentAlignment = Alignment.Center,
    ) {
        if (drawn) Box(Modifier.fillMaxSize().clip(CircleShape).background(if (beam) Color(0xFF8D6E63) else if (a.name == "shadow") Color(0x88263238) else Color(0xFF4FC3F7)))
        // Not larger with a large font setting, because the picture would no longer fit.
        else Text(a.emoji, fontSize = with(LocalDensity.current) { 52.dp.toSp() })
    }
    // Beside the thing and never upside down with it.
    if (label && p.size > 0f) Box(Modifier.offset(w * x - 50.dp, (h * y + 30.dp * size).coerceIn(0.dp, h - 20.dp)).width(100.dp), contentAlignment = Alignment.Center) {
        Text(a.name, fontSize = with(LocalDensity.current) { 13.dp.toSp() }, color = Color(0xFF263238), maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xCCFFFFFF)).padding(horizontal = 4.dp))
    }
}

private const val MOVE_MS = 1800

/** What we have, before anything happens. */
@Composable
internal fun MeetExperiment(e: Experiment, title: String, voice: LessonVoice, onNext: () -> Unit) {
    val told = "${e.setup} First you guess. Then we try it."
    LaunchedEffect(title, voice.ready) { voice.say("$title $told") }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        ExperimentStage(e, 0)
        Text(told, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        HearAgain(voice) { slow -> voice.say("$title $told", slow) }
        PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
    }
}

@Composable
private fun HearAgain(voice: LessonVoice, speak: (slow: Boolean) -> Unit) {
    if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { speak(false) }) { Text("🔊 Hear it") }
        OutlinedButton(onClick = { speak(true) }) { Text("🐢 Slowly") }
    }
}

/** A guess before trying. Every guess is welcome, so nothing here is right or wrong and nothing is counted. */
@Composable
internal fun GuessCard(e: Experiment, q: Question, voice: LessonVoice, onGuess: (String) -> Unit) {
    LaunchedEffect(q, voice.ready) { voice.say(q.speak) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ExperimentStage(e, 0)
        Text(q.prompt, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        HearAgain(voice) { slow -> voice.say(q.speak, slow) }
        SpeakAnswer(q, q, voice, enabled = true) { voice.stopSpeaking(); onGuess(q.options[it]) }
        Answers(q.options) { i, m -> val o = q.options[i]; key(q, o) { AnswerButton(o, { voice.stopSpeaking(); onGuess(o) }, enabled = true, right = false, wrong = false, modifier = m) } }
        Text("Any guess is a good guess. We will try it and see!", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

/** The experiment itself, as often as the child wants to see it. The question comes only after it has been seen once. */
@Composable
internal fun WatchCard(id: String, e: Experiment, guess: String, voice: LessonVoice, question: @Composable () -> Unit) {
    var at by rememberSaveable(id) { mutableIntStateOf(0) }
    var seen by rememberSaveable(id) { mutableStateOf(false) }
    val last = e.moments.lastIndex
    LaunchedEffect(id, at, voice.ready) { if (!seen) voice.say(e.moments[at]) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ExperimentStage(e, at)
        if (guess.isNotEmpty()) Text("You guessed: $guess.", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (!seen) {
            Text(e.moments[at], style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            PrimaryActionButton(if (at < last) "Try it!" else "I saw it", { if (at < last) at++ else { voice.stopSpeaking(); seen = true } }, Modifier.fillMaxWidth())
        } else {
            OutlinedButton(onClick = { at = if (at == last) 0 else at + 1 }) { Text(if (at == last) "↺ Watch again" else "▶ Go on") }
            question()
        }
    }
}

/** How to choose the true sentence, with one example that is read aloud. The real ones never are, unless the child asks. */
@Composable
internal fun MeetTruths(title: String, withText: Boolean, voice: LessonVoice, onNext: () -> Unit) {
    val told = if (withText) "First read the lines at the top. Then find the sentence that is true. There are no pictures to help you."
        else "One sentence is true. The others are silly. There are no pictures to help you, so read every word."
    val text = "The hat is red. The cat is on it."
    val yes = if (withText) "The cat is on a red hat." else "A cat can run."; val no = if (withText) "The cat is red." else "A hat can run."
    LaunchedEffect(voice.ready) { voice.say("$told Look. ${if (withText) "$text " else ""}$yes That is true! $no ${if (withText) "The lines do not say that." else "That is silly!"}") }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        if (withText) TextToRead(text)
        Text("✔ $yes", fontSize = 28.sp, color = Color(0xFF2E7D32), textAlign = TextAlign.Center)
        Text((if (withText) "✘ " else "🙃 ") + no, fontSize = 28.sp, textAlign = TextAlign.Center)
        Text(told, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
    }
}

/** One line for each sentence, so a child can keep the place. */
@Composable
private fun TextToRead(text: String) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFF8E1)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    text.split(". ").forEach { Text(it.removeSuffix(".") + ".", fontSize = 28.sp, lineHeight = 36.sp, color = Color(0xFF3E2723)) }
}

/** Sets of three sentences, one after another. Each set is counted on its own, by the first pick, with the help it needed. */
@Composable
internal fun TruthCard(id: String, tasks: List<Question>, voice: LessonVoice, onHint: () -> Unit, onResult: (part: Int, right: Boolean, slip: Slip?, helped: Boolean) -> Unit, onNext: () -> Unit) {
    var at by rememberSaveable(id) { mutableIntStateOf(0) }
    var solved by rememberSaveable(id) { mutableStateOf(false) }
    var helped by rememberSaveable(id, at) { mutableStateOf(false) }
    var wrong by rememberSaveable(id, at) { mutableStateOf(setOf<Int>()) }
    var slip by rememberSaveable(id, at) { mutableStateOf<Slip?>(null) }
    val q = tasks[at]; val last = at == tasks.lastIndex
    fun again() = listOfNotNull("Good try!", slip?.say, q.explanation).joinToString(" ")
    fun help() { helped = true; onHint() }

    fun pick(i: Int) {
        if (solved || i in wrong) return
        if (i == q.answerIndex) {
            solved = true
            if (wrong.isEmpty()) onResult(at, true, null, helped)
            voice.say(q.praise)
        } else {
            if (wrong.isEmpty()) { slip = Slip.ofSentence(q.options[q.answerIndex], q.options[i]); onResult(at, false, slip, helped) }
            wrong = wrong + i
            voice.say(again())
        }
    }

    LaunchedEffect(id, at, voice.ready) { if (!solved) voice.say(q.prompt) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(q.prompt, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text("${at + 1} of ${tasks.size}", style = MaterialTheme.typography.bodyMedium)
        if (q.stimulus.isNotEmpty()) TextToRead(q.stimulus)
        Answers(q.options) { i, m ->
            key(id, at, i) { AnswerButton(q.options[i], { pick(i) }, enabled = !solved && i !in wrong, right = solved && i == q.answerIndex, wrong = i in wrong, modifier = m) }
        }
        if (!solved) {
            if (wrong.isNotEmpty()) MascotFeedback(again(), thinking = true)
            if (voice.ready && voice.soundOn) OutlinedButton(onClick = { help(); voice.say((listOf(q.stimulus) + q.options).joinToString(" ").trim(), slow = true) }) { Text("🔊 Read them to me") }
            var showHint by remember(id, at) { mutableStateOf(false) }
            TextButton(onClick = { if (!showHint) help(); showHint = true }) { Text("💡 Hint") }
            if (showHint) Text(q.hint, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        } else {
            MascotFeedback(if (wrong.isEmpty()) "⭐ Yes! You read it, and it is true." else "✔ That's it! That one is true.", cheer = true)
            PrimaryActionButton(if (last) "Next" else "Next one", { if (last) onNext() else { solved = false; at++ } }, Modifier.fillMaxWidth())
        }
    }
}
