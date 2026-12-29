package com.example.kidstracer.features.worksheet.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.learning.Confetti
import com.example.kidstracer.features.learning.rememberLessonVoice
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.WritingBook
import com.example.kidstracer.features.worksheet.engine.WritingPath
import com.example.kidstracer.features.worksheet.engine.WritingStage
import com.example.kidstracer.features.worksheet.engine.WritingStep
import com.example.kidstracer.ui.ChunkyButton
import com.example.kidstracer.ui.FitPage
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.Text
import com.example.kidstracer.ui.art.PrizeScene

private const val AGAIN = "again"
/** Letters in one round of "Practise again". */
private const val AGAIN_MOST = 5

/** The writing journey: seven stages, the letters that come back today, and the way to the worksheets. */
@Composable
fun WritingScreen(onBack: () -> Unit, onWorksheets: () -> Unit) {
    val context = LocalContext.current
    val library = rememberStrokeLibrary()
    val store = remember { SharedPrefsStore(context) }
    val learner = remember { ProgressRepository(store).current().id }
    val book = remember { WritingBook(store) }
    val voice = rememberLessonVoice()
    var stage by rememberSaveable { mutableStateOf<WritingStage?>(null) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // The letters of a round are chosen when it starts, because each one that is written is no longer due.
    var again by rememberSaveable { mutableStateOf("") }
    var finished by rememberSaveable { mutableStateOf(false) }
    val done = remember(open, finished) { book.done(learner) }

    fun leave() { voice.stopSpeaking(); open = null; finished = false }
    fun start(s: WritingStep) { finished = false; stage = s.stage; open = s.id }
    val step = open?.let(WritingPath::step)
    when {
        library == null -> Column(Modifier.padding(16.dp)) { TextButton(onClick = onBack) { Text("‹ Back") }; Text("The letters could not be loaded.") }
        finished -> {
            BackHandler { leave() }
            val next = if (open == AGAIN) null else WritingPath.next(done + setOfNotNull(open))
            LaunchedEffect(open) { voice.say("Well done!") }
            FitPage(gap = 14.dp, align = Alignment.CenterHorizontally) {
                TextButton(onClick = { leave() }, Modifier.align(Alignment.Start)) { Text("‹ Back") }
                PrizeScene { Confetti(true) }
                Text("Well done!", style = MaterialTheme.typography.headlineMedium)
                step?.let { book.ink(learner, it.id) }?.let { (first, last) ->
                    if (last != null) { Text("Your first time", style = MaterialTheme.typography.titleMedium); KeptInk(first, library, Modifier.widthIn(max = 420.dp)) }
                    Text("Today", style = MaterialTheme.typography.titleMedium); KeptInk(last ?: first, library, Modifier.widthIn(max = 420.dp))
                }
                if (next != null) PrimaryActionButton("Next: ${next.title}", { start(next) }, Modifier.fillMaxWidth()) else PrimaryActionButton("Back to writing", { leave() }, Modifier.fillMaxWidth())
            }
        }
        open == AGAIN || step?.kind == WritingStep.Kind.TRACE -> key(open) {
            val spec = remember { if (step == null) AssignmentSpec(title = "Practise again", input = again, repeats = 1) else AssignmentSpec(title = step.title, input = step.input, repeats = step.repeats) }
            TracingScreen(spec, library, onBack = { leave() }, saveProgress = false, onDone = { all -> if (all) { step?.let { book.finish(learner, it.id) }; finished = true } else leave() })
        }
        step != null -> LineWritingScreen(step, library, onSay = { voice.say(it) }, onBack = { leave() }) { ink ->
            book.keepInk(learner, step.id, ink); book.finish(learner, step.id)
            ProgressRepository(store).record(Activity.TRACE, step.input.ifEmpty { "own sentence" }, 1, 1)
            finished = true
        }
        stage != null -> { BackHandler { stage = null }; Steps(stage!!, done, onBack = { stage = null }, ::start) }
        else -> {
            BackHandler { onBack() }
            Stages(done, remember(open) { book.due(learner).take(AGAIN_MOST) }, onBack, onWorksheets, onAgain = { again = it.joinToString(" "); open = AGAIN }, onStage = { stage = it }, onStep = ::start)
        }
    }
}

@Composable
private fun Stages(done: Set<String>, due: List<Char>, onBack: () -> Unit, onWorksheets: () -> Unit, onAgain: (List<Char>) -> Unit, onStage: (WritingStage) -> Unit, onStep: (WritingStep) -> Unit) {
    val next = WritingPath.next(done)
    FitPage(gap = 8.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Writing", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            TextButton(onClick = onWorksheets) { Text("📄 Worksheets") }
        }
        if (due.isNotEmpty()) ChunkyButton({ onAgain(due) }, Modifier.fillMaxWidth(), face = Color(0xFFFFE9A8), edge = Color(0xFFD9BE6A)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("🔁  Practise again", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = KidsColors.slate)
                Text(due.joinToString("  "), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = KidsColors.slate)
            }
        }
        WritingStage.values().forEach { st ->
            val all = WritingPath.of(st); val n = all.count { it.id in done }
            ChunkyButton({ onStage(st) }, Modifier.fillMaxWidth(), face = if (st == next?.stage) Color(0xFFDFF5DC) else Color.White) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(st.emoji, fontSize = 28.sp)
                    Column(Modifier.weight(1f)) {
                        Text("${st.ordinal + 1}. ${st.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = KidsColors.slate)
                        Text(st.about, style = MaterialTheme.typography.bodySmall, color = KidsColors.slate)
                    }
                    Text(if (n == all.size) "⭐" else if (n > 0) "$n of ${all.size}" else "", color = KidsColors.slate)
                }
            }
        }
        if (next != null) PrimaryActionButton("Next: ${next.title}", { onStep(next) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Steps(stage: WritingStage, done: Set<String>, onBack: () -> Unit, onStep: (WritingStep) -> Unit) = FitPage(gap = 8.dp) {
    TextButton(onClick = onBack) { Text("‹ Back") }
    Text("${stage.emoji}  ${stage.title}", style = MaterialTheme.typography.headlineSmall)
    val all = WritingPath.of(stage); val columns = if (all.size > 12) 3 else if (all.size > 6 || all.all { it.title.length <= 14 }) 2 else 1
    all.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { s ->
                val did = s.id in done
                ChunkyButton({ onStep(s) }, Modifier.weight(1f).semantics { contentDescription = s.title + if (did) ", done" else "" }, face = if (did) Color(0xFFDFF5DC) else Color.White, side = if (s.picture.isEmpty()) 16.dp else 4.dp) {
                    // Steps with a picture are too long to write out in three columns: the picture, and what to write for it.
                    val short = s.picture + "\n" + when { s.kind == WritingStep.Kind.OWN -> "sentence"; s.input.length == 1 -> "letter"; else -> "word" }
                    Text(if (s.picture.isEmpty()) s.title else short, fontSize = if (columns == 3) 20.sp else 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = KidsColors.slate)
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if (stage >= WritingStage.SENTENCES) Text("Draft texts: a teacher has not checked them yet.", style = MaterialTheme.typography.bodySmall)
}
