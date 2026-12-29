package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton

/** Finds where a child should start. It never says "wrong": the check simply ends at the first new thing. */
@Composable
fun StartCheckScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val content = remember { runCatching { Content.parse(context.assets.open("learning_journeys.json").bufferedReader().use { it.readText() }) }.getOrNull() }
    val store = remember { SharedPrefsStore(context) }
    val learner = remember { ProgressRepository(store).current().id }
    val voice = rememberLessonVoice()
    // The parts of a StartCheck, so turning the phone does not start it again.
    var pathId by rememberSaveable { mutableStateOf<String?>(null) }
    var seed by rememberSaveable { mutableLongStateOf(0L) }
    var stage by rememberSaveable { mutableIntStateOf(0) }
    var asked by rememberSaveable { mutableIntStateOf(0) }
    var done by rememberSaveable { mutableStateOf(false) }
    val path = content?.paths?.firstOrNull { it.id == pathId }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Find my starting place", style = MaterialTheme.typography.titleLarge)
        }
        if (content == null) Text("The lessons could not be loaded.")
        else if (path == null) {
            LaunchedEffect(voice.ready) { voice.say("What shall we look at first?") }
            MascotFeedback("Let's see what you know already. Some questions will be new, and that is fine!")
            content.paths.filter { StartCheck.canCheck(content, it) }.forEach { p ->
                PrimaryActionButton("${p.emoji}  ${p.title}", { seed = System.currentTimeMillis(); stage = 0; asked = 0; done = false; pathId = p.id }, Modifier.fillMaxWidth())
            }
        } else {
            val check = StartCheck(path, seed, stage, asked, done)
            fun answered(right: Boolean) {
                val next = check.answer(content, right)
                if (next.done) Placement(store).save(learner, path.id, next.start(content))
                stage = next.stage; asked = next.asked; done = next.done
            }
            val q = remember(check) { check.question(content) }
            if (q == null) {
                val start = content.journey(check.start(content))
                val words = "Your starting place is ${start?.title}."
                LaunchedEffect(voice.ready) { voice.say("Well done! $words") }
                Text("🧭", fontSize = 64.sp)
                MascotFeedback("Well done! $words", cheer = true)
                Text("You can still open every other lesson.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                PrimaryActionButton("Finish", onBack, Modifier.fillMaxWidth())
                OutlinedButton(onClick = { pathId = null }, Modifier.fillMaxWidth()) { Text("Look at something else") }
            } else {
                PlainQuestion(q, voice) { answered(it) }
            }
        }
    }
}

/** A question with no hint and no "right" or "wrong", for finding out what a child can do alone. */
@Composable
private fun PlainQuestion(q: Question, voice: LessonVoice, onAnswer: (right: Boolean) -> Unit) {
    fun ask() = voice.say(VoiceAnswers.spoken(q))
    LaunchedEffect(q, voice.ready) { ask() }
    Text(q.prompt, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    if (voice.ready) OutlinedButton(onClick = { ask() }) { Text("🔊 Hear it") }
    q.dots?.let { TenFrames(it) }
    q.line?.let { NumberLineView(it) }
    if (q.stimulus.isNotEmpty()) Text(q.stimulus, fontSize = 40.sp, lineHeight = 48.sp, textAlign = TextAlign.Center)
    SpeakAnswer(q, q, voice, enabled = true, confirm = true) { onAnswer(it == q.answerIndex) }
    q.options.forEachIndexed { i, o ->
        Button(onClick = { onAnswer(i == q.answerIndex) }, Modifier.fillMaxWidth().height(64.dp)) { Text(o, fontSize = 28.sp) }
    }
    // Better than a guess, which would make the child look further on than they are.
    OutlinedButton(onClick = { onAnswer(false) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("I don't know this yet") }
}

/** New questions about things already practised. See [CheckUp]. */
@Composable
fun CheckUpScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val content = remember { runCatching { Content.parse(context.assets.open("learning_journeys.json").bufferedReader().use { it.readText() }) }.getOrNull() }
    val store = remember { SharedPrefsStore(context) }
    val learner = remember { ProgressRepository(store).current().id }
    val voice = rememberLessonVoice()
    val seed by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    // One letter for each answer, so turning the phone keeps them: r right, n not yet.
    var answers by rememberSaveable { mutableStateOf("") }
    // Taken once: saving the results changes the records, and must not change the questions.
    val questions = remember { content?.let { CheckUp.questions(it, MasteryTracker(store).all(learner), seed) }.orEmpty() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Show what you know", style = MaterialTheme.typography.titleLarge)
        }
        val q = questions.getOrNull(answers.length)
        when {
            questions.isEmpty() -> MascotFeedback("Do a few more lessons first. Then come back and show what you know!")
            q != null -> {
                Text("${answers.length + 1} of ${questions.size}", style = MaterialTheme.typography.bodyMedium)
                key(answers.length) {
                    PlainQuestion(q.question, voice) { right ->
                        answers += if (right) "r" else "n"
                        if (answers.length == questions.size) CheckUpBook(store).finish(learner, questions, answers.map { it == 'r' })
                    }
                }
            }
            else -> {
                val right = answers.count { it == 'r' }
                val words = if (right == questions.size) "You did all $right by yourself!" else "You did $right new ones by yourself. We will practise the others together."
                LaunchedEffect(voice.ready) { voice.say("Well done! $words") }
                Text("🏅", fontSize = 64.sp)
                MascotFeedback("Well done! $words", cheer = true)
                PrimaryActionButton("Finish", onBack, Modifier.fillMaxWidth())
            }
        }
    }
}
