@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.kidstracer.features.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.ui.TracingScreen
import com.example.kidstracer.features.worksheet.ui.rememberStrokeLibrary
import kotlin.random.Random

private fun levelColor(m: Mastery?): Color = when (m) {
    null -> Color(0xFFEEEEEE)
    Mastery.INTRODUCED -> Color(0xFFE3F2FD)
    Mastery.PRACTISING -> Color(0xFFFFF3E0)
    Mastery.DEVELOPING -> Color(0xFFFFF59D)
    Mastery.MASTERED -> Color(0xFFC8E6C9)
    Mastery.RETAINED -> Color(0xFF81C784)
}

private fun daysUntil(ms: Long, now: Long): Int = (((ms - now) + MasteryTracker.DAY_MS - 1) / MasteryTracker.DAY_MS).toInt().coerceAtLeast(0)

/**
 * Guided learning. A lesson is not "trace it ten times": the child meets the idea, counts or sees it,
 * traces it, finds it among look-alikes and finally remembers it with nothing to copy. What they
 * can do alone (not how fast) sets their level, and things they know come back after 1, 3, 7, 14 and 30 days.
 */
@Composable
fun LearnScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val content = remember {
        runCatching { Content.parse(context.assets.open("learning_journeys.json").bufferedReader().use { it.readText() }) }.getOrNull()
    }
    val progress = remember { ProgressRepository(SharedPrefsStore(context)) }
    val student = remember { progress.current() }
    val tracker = remember { MasteryTracker(SharedPrefsStore(context)) }
    var journeyId by rememberSaveable { mutableStateOf<String?>(null) }
    var itemId by rememberSaveable { mutableStateOf<String?>(null) }
    var revision by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }

    if (content == null) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("The lessons could not be loaded.")
        }
        return
    }
    val journey = content.journey(journeyId ?: "")
    val item = journey?.items?.firstOrNull { it.id == itemId }

    if (journey != null && item != null) {
        LessonScreen(
            journey = journey, item = item, revision = revision, tracker = tracker, learner = student.id,
            onExit = { itemId = null; refresh++ },
            onNext = { next -> itemId = next; revision = false; refresh++ },
        )
        return
    }

    val levels = remember(refresh) { tracker.all(student.id) }
    val due = remember(refresh) { tracker.due(student.id) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (journey != null) journeyId = null else onBack() }) { Text("‹ Back") }
            Text(journey?.title ?: "Learn", style = MaterialTheme.typography.titleLarge)
        }
        if (journey == null) {
            Text("Hello, ${student.name}! 👋", style = MaterialTheme.typography.headlineSmall)
            Text("What would you like to learn today?")
            val dueItems = due.mapNotNull { r -> content.journeys.firstNotNullOfOrNull { j -> j.items.firstOrNull { it.id == r.itemId }?.let { j to it } } }
            if (dueItems.isNotEmpty()) {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1))) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("⏰ Time to remember!", style = MaterialTheme.typography.titleMedium)
                        Text("These are ready to practise again:", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            dueItems.take(6).forEach { (j, due1) ->
                                AssistChip(onClick = { journeyId = j.id; itemId = due1.id; revision = true }, label = { Text(due1.symbol, fontSize = 20.sp) })
                            }
                        }
                    }
                }
            }
            content.journeys.forEach { j ->
                val mastered = j.items.count { (levels[it.id]?.level ?: Mastery.INTRODUCED) >= Mastery.MASTERED }
                Card(Modifier.fillMaxWidth().clickable { journeyId = j.id }) {
                    Column(Modifier.padding(16.dp)) {
                        Text("${j.emoji}  ${j.title}", style = MaterialTheme.typography.titleLarge)
                        Text(j.blurb, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(progress = mastered / j.items.size.toFloat(), modifier = Modifier.fillMaxWidth())
                        Text("$mastered of ${j.items.size} mastered", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Text("Each lesson: meet it → trace it → find it → remember it. Hints are fine; a level goes up when a child gets it right alone.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text(journey.blurb)
            // Rows of five tiles; colour shows the level.
            journey.items.chunked(5).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { it ->
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                                .background(levelColor(levels[it.id]?.level)).clickable { itemId = it.id; revision = false },
                            contentAlignment = Alignment.Center,
                        ) { Text(it.symbol, fontSize = 28.sp) }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Colours:  grey = new · blue = seen · orange = practising · yellow = developing · green = mastered", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LessonScreen(
    journey: Journey, item: LearningItem, revision: Boolean, tracker: MasteryTracker, learner: String,
    onExit: () -> Unit, onNext: (String?) -> Unit,
) {
    val library = rememberStrokeLibrary()
    val rnd = remember(item.id) { Random(System.nanoTime()) }
    // Revision starts with remembering, not with being shown the answer again.
    val steps = remember(item.id, revision) {
        QuestionFactory.lessonSteps(journey, item).let { s -> if (revision) s.filter { it != StepKind.MEET } else s }
    }
    var stepIdx by rememberSaveable(item.id) { mutableIntStateOf(0) }
    val answers = remember(item.id) { mutableStateListOf<Boolean>() }
    var hints by remember(item.id) { mutableIntStateOf(0) }
    var traced by remember(item.id) { mutableStateOf(false) }
    var outcome by remember(item.id) { mutableStateOf<ItemRecord?>(null) }
    val nextItem = journey.items.getOrNull(journey.items.indexOfFirst { it.id == item.id } + 1)

    fun finish() {
        if (outcome == null) outcome = tracker.apply(learner, LessonOutcome(item.id, answers.toList(), hints, traced))
    }

    val kind = steps.getOrNull(stepIdx)
    if (kind == null) {
        LaunchedEffect(item.id) { finish() }
        val rec = outcome
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("🎉", fontSize = 64.sp)
            Text("${item.symbol} lesson done!", style = MaterialTheme.typography.headlineMedium)
            if (rec != null) {
                Text("Level: ${rec.level.label}", style = MaterialTheme.typography.titleLarge)
                Text(rec.level.blurb)
                if (rec.dueMs > 0) {
                    val d = daysUntil(rec.dueMs, System.currentTimeMillis())
                    Text(if (d == 0) "We'll practise it again very soon." else "We'll practise it again in $d day(s).", style = MaterialTheme.typography.bodyMedium)
                }
                if (hints > 0 || answers.any { !it }) Text("Practising with help is how we learn. Try again to do it all on your own!", textAlign = TextAlign.Center)
            }
            if (nextItem != null) Button(onClick = { onNext(nextItem.id) }, Modifier.fillMaxWidth().height(56.dp)) { Text("Next: ${nextItem.symbol}") }
            OutlinedButton(onClick = onExit, Modifier.fillMaxWidth().height(52.dp)) { Text("Back to the list") }
        }
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onExit) { Text("‹ Stop") }
            Spacer(Modifier.weight(1f))
            Text("Step ${stepIdx + 1} of ${steps.size}  ·  ${kind.label}")
        }
        LinearProgressIndicator(progress = (stepIdx + 1f) / steps.size, modifier = Modifier.fillMaxWidth())

        when (kind) {
            StepKind.MEET -> Meet(item) { stepIdx++ }
            StepKind.TRACE -> {
                if (library == null) Text("Tracing is not available.") else {
                    val spec = remember(item.id) { AssignmentSpec(title = item.symbol, input = item.symbol, repeats = 1, showNameLine = false) }
                    Box(Modifier.height(640.dp)) {
                        TracingScreen(spec = spec, library = library, onBack = { traced = true; stepIdx++ }, saveProgress = false)
                    }
                }
            }
            else -> {
                val q = remember(item.id, kind) { QuestionFactory.forStep(kind, item, journey.items, rnd) }
                if (q == null) LaunchedEffect(kind) { stepIdx++ } else QuestionCard(
                    q = q,
                    onHint = { hints++ },
                    onResult = { firstTryCorrect -> answers.add(firstTryCorrect) },
                    onNext = { stepIdx++ },
                )
            }
        }
    }
}

@Composable
private fun Meet(item: LearningItem, onNext: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(item.symbol, fontSize = 120.sp)
        if (item.quantity > 0) {
            Text(QuestionFactory.row(item.emoji, item.quantity), fontSize = 36.sp, textAlign = TextAlign.Center)
            Text("This is the number ${item.symbol}. It means ${item.quantity}.", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        } else {
            Text(item.emoji, fontSize = 72.sp)
            Text("${item.symbol} is for ${item.cue}", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text("Say it out loud: ${item.cue}! Listen to the first sound.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        Button(onClick = onNext, Modifier.fillMaxWidth().height(56.dp)) { Text("Next") }
    }
}

@Composable
private fun QuestionCard(q: Question, onHint: () -> Unit, onResult: (Boolean) -> Unit, onNext: () -> Unit) {
    var wrongPicks by remember(q) { mutableStateOf(setOf<Int>()) }
    var solved by remember(q) { mutableStateOf(false) }
    var showHint by remember(q) { mutableStateOf(false) }
    var reported by remember(q) { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(q.prompt, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (q.stimulus.isNotEmpty()) Text(q.stimulus, fontSize = 40.sp, textAlign = TextAlign.Center)
        q.options.forEachIndexed { i, o ->
            val isRight = i == q.answerIndex
            Button(
                enabled = !solved && i !in wrongPicks,
                onClick = {
                    if (isRight) {
                        if (!reported) { onResult(wrongPicks.isEmpty()); reported = true }
                        solved = true
                    } else {
                        if (!reported && wrongPicks.isEmpty()) { onResult(false); reported = true }
                        wrongPicks = wrongPicks + i
                    }
                },
                modifier = Modifier.fillMaxWidth().height(64.dp),
                colors = if (solved && isRight) ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)) else ButtonDefaults.buttonColors(),
            ) { Text(o, fontSize = 28.sp) }
        }
        if (wrongPicks.isNotEmpty() && !solved) {
            Text(q.explanation, style = MaterialTheme.typography.bodyLarge, color = Color(0xFFE65100), textAlign = TextAlign.Center)
            Text("Try again!", style = MaterialTheme.typography.bodyMedium)
        }
        if (!solved) {
            TextButton(onClick = { if (!showHint) onHint(); showHint = true }) { Text("💡 Hint") }
            if (showHint) Text(q.hint, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        } else {
            Text(if (wrongPicks.isEmpty()) "⭐ Yes! Well done!" else "✔ That's it! Now you know.", style = MaterialTheme.typography.titleLarge)
            Button(onClick = onNext, Modifier.fillMaxWidth().height(56.dp)) { Text("Next") }
        }
    }
}
