@file:OptIn(ExperimentalLayoutApi::class)

package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.ui.AnswerButton
import com.example.kidstracer.ui.Answers
import com.example.kidstracer.ui.FitPage
import com.example.kidstracer.ui.InPage
import com.example.kidstracer.ui.LessonStageIndicator
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.enters
import com.example.kidstracer.ui.art.StoryArt
import com.example.kidstracer.ui.art.StoryStage
import kotlin.random.Random

/** One story that fits the child, its questions, and then its pictures. See [StoryShelf]. */
@Composable
fun StoryShelfScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    fun text(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }
    val content = remember { runCatching { Content.parse(text("learning_journeys.json")) }.getOrNull() }
    val shelf = remember { runCatching { StoryShelf.parse(text("story_shelf.json")) }.getOrNull() }
    val store = remember { SharedPrefsStore(context) }
    val learner = remember { ProgressRepository(store).current().id }
    val book = remember { ShelfBook(store) }
    val voice = rememberLessonVoice()

    fun pick(): String? = shelf?.next(book.of(learner), StoryShelf.start(MasteryTracker(store).all(learner)))?.id
    var storyId by rememberSaveable { mutableStateOf(pick()) }
    var seed by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    // 0 is the reading, then one for each question, then the end.
    var step by rememberSaveable { mutableIntStateOf(0) }
    var heard by rememberSaveable { mutableIntStateOf(0) }
    // One letter for each question: r when the first pick was right, n when not.
    var answers by rememberSaveable { mutableStateOf("") }
    // The line that tells an answer: r when found at the first try, n when not, empty when it was not asked.
    var proof by rememberSaveable { mutableStateOf("") }
    // False when the story was read a few days ago, so that remembering it is not counted.
    var counts by rememberSaveable { mutableStateOf(true) }
    // On after the story, when the child reads it to Tutu.
    var reading by rememberSaveable(storyId, seed) { mutableStateOf(false) }
    val story = shelf?.stories?.firstOrNull { it.id == storyId }

    FitPage(scroll = remember(storyId, step) { ScrollState(0) }, gap = 14.dp, align = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            if (story != null) LessonStageIndicator(listOf("Read") + story.questions.map { "Think" } + (if (story.order.isEmpty()) emptyList() else listOf("In order")) + "Pictures", step, Modifier.weight(1f))
        }
        if (story == null || content == null) Text("The stories could not be loaded.")
        else Column(Modifier.fillMaxWidth().enters("$storyId $step"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when {
                step == 0 -> {
                    LaunchedEffect(storyId, voice.ready) { voice.say("Here is a story just for you. Read it on your own.") }
                    Text(story.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    StoryText(story.lines, -1, voice, content.sounds) { heard++ }
                    if (voice.ready && voice.soundOn) {
                        Text("Stuck on a word? Tap it.", style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = { heard += StoryShelf.WORDS_HEARD + 1; voice.say(story.lines.joinToString(" "), slow = true) }) { Text("🔊 Read it to me") }
                    }
                    PrimaryActionButton("I read the story", { voice.stopSpeaking(); step = 1 }, Modifier.fillMaxWidth())
                }
                step <= story.questions.size -> {
                    val q = story.questions[step - 1]
                    ShelfQuestionCard(
                        id = "$storyId $step", q = q, options = remember(storyId, step, seed) { q.options(Random(seed + step)) }, story = story, voice = voice, sounds = content.sounds,
                        onHeard = { heard++ }, onFirst = { right -> answers += if (right) "r" else "n" }, onProof = { right -> proof = if (right) "r" else "n" },
                        onNext = {
                            voice.stopSpeaking()
                            if (step == story.questions.size) {
                                val now = System.currentTimeMillis(); val place = book.of(learner)
                                counts = shelf.isNew(place, story, now)
                                val after = shelf.after(place, story, answers.map { it == 'r' }, heard > StoryShelf.WORDS_HEARD, now)
                                book.save(learner, if (counts && proof.isNotEmpty()) shelf.proved(after, proof == "r", now) else after)
                            }
                            step++
                        },
                    )
                }
                step == story.questions.size + 1 && story.order.isNotEmpty() -> OrderStory(
                    "$storyId order", story, remember(storyId, seed) { story.mixed(Random(seed)) }, voice,
                    onDone = { right -> if (counts) book.save(learner, shelf.ordered(book.of(learner), right, System.currentTimeMillis())) },
                    onNext = { voice.stopSpeaking(); step++ },
                )
                // On a page of its own, so that the line, the microphone and the next line are all in sight, also with large letters.
                reading -> {
                    androidx.activity.compose.BackHandler { voice.stopSpeaking(); reading = false }
                    ReadToTutu(story.id, story.lines, voice, content.sounds, onClose = { reading = false })
                }
                else -> {
                    LaunchedEffect(storyId, voice.ready) { voice.say("You read ${story.title}! Now you can see the pictures.") }
                    InPage { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    MascotFeedback("You read \"${story.title}\"!", cheer = true)
                    StoryShow(remember(storyId) { StoryScene.of(story.lines, content.pictures + LetterTeams.pictures(content)) }, voice, content.sounds, story.show)
                    TellAgain(story, voice)
                    ReadSmoothly(story, voice)
                    // Listening needs speech recognition on this phone.
                    if (voice.canListen) ReadToTutu(story.id, story.lines, voice, content.sounds, onOpen = { reading = true })
                    } }
                    PrimaryActionButton("Another story", { storyId = pick(); seed++; answers = ""; proof = ""; heard = 0; step = 0 }, Modifier.fillMaxWidth())
                    TextButton(onClick = onBack) { Text("Stop here for today") }
                }
            }
        }
    }
}

/** The whole story, one line under the other. The line [lit] is marked, to show where to look again. */
@Composable
private fun StoryText(lines: List<String>, lit: Int, voice: LessonVoice, sounds: Map<String, List<String>>, onHeard: () -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lines.forEachIndexed { i, l ->
            ReadLine(l, voice, sounds, 26.sp, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (i == lit) Color(0xFFFFE8A3) else Color.Transparent).padding(horizontal = 8.dp, vertical = 4.dp), onHeard)
        }
    }

/** The story stays on the screen, because looking back is what good readers do. After a wrong pick the line that helps is marked. */
@Composable
private fun ShelfQuestionCard(id: String, q: ShelfQuestion, options: List<String>, story: ShelfStory, voice: LessonVoice, sounds: Map<String, List<String>>, onHeard: () -> Unit, onFirst: (Boolean) -> Unit, onProof: (Boolean) -> Unit, onNext: () -> Unit) {
    var wrong by rememberSaveable(id) { mutableStateOf(listOf<Int>()) }
    var solved by rememberSaveable(id) { mutableStateOf(false) }
    // After a right answer the child shows the line that tells it. Not after a wrong one, because then the line was marked already.
    var proving by rememberSaveable(id) { mutableStateOf(false) }
    val right = options.indexOf(q.right)
    val lookAgain = if (q.kind == ReadingAsk.FIND) "Good try! Read the yellow line again. It tells you." else "Good try! Read the yellow line again and think about it."
    LaunchedEffect(id, voice.ready) { if (!solved && !proving) voice.say(q.ask) }

    if (proving) { ProveIt(id, q, story, voice, onFirst = onProof) { solved = true; proving = false; voice.say("Yes! ${q.because}") }; return }
    StoryText(story.lines, if (wrong.isNotEmpty() || solved) q.line else -1, voice, sounds, onHeard)
    Text(q.ask, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    if (voice.ready && voice.soundOn) OutlinedButton(onClick = { voice.say(q.ask, slow = true) }) { Text("🔊 Say the question again") }
    fun pick(i: Int) {
        if (solved || i in wrong) return
        if (wrong.isEmpty()) onFirst(i == right)
        if (i == right && q.prove && wrong.isEmpty()) proving = true
        else if (i == right) { solved = true; voice.say("Yes! ${q.because}") } else { wrong = wrong + i; voice.say(lookAgain) }
    }
    SpeakAnswer(id, remember(id) { Question(StepKind.READ, q.ask, "", options, right, "", "") }, voice, enabled = !solved, onPick = ::pick)
    Answers(options) { i, m ->
        key(id, i) {
            AnswerButton(options[i], { pick(i) }, enabled = !solved && i !in wrong, right = solved && i == right, wrong = i in wrong, modifier = m)
        }
    }
    if (solved) {
        MascotFeedback(if (wrong.isEmpty()) "⭐ Yes! ${q.because}" else "✔ That's it! ${q.because}", cheer = true)
        PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
    } else if (wrong.isNotEmpty()) MascotFeedback(lookAgain, thinking = true)
}

/** The story again, with every line to tap. Only one line tells the answer. After two wrong lines it is marked. */
@Composable
private fun ProveIt(id: String, q: ShelfQuestion, story: ShelfStory, voice: LessonVoice, onFirst: (Boolean) -> Unit, onFound: () -> Unit) {
    var missed by rememberSaveable("$id prove") { mutableStateOf(listOf<Int>()) }
    val ask = "Which line tells you? Tap it."
    val again = if (missed.size < 2) "Good try! Look for the line that tells you: ${q.right}" else "The yellow line tells you. Read it and tap it."
    LaunchedEffect(id, voice.ready) { if (missed.isEmpty()) voice.say("Yes! $ask") }

    InPage { MascotFeedback("⭐ Yes! You said: ${q.right}", cheer = true) }
    Text(q.ask, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    Text(ask, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    story.lines.forEachIndexed { i, l ->
        val no = i in missed; val lit = missed.size >= 2 && i == q.line
        Text(
            l, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (lit) Color(0xFFFFE8A3) else if (no) Color(0xFFF1ECE4) else Color.White).border(2.dp, Color(0xFFE0D6C8), RoundedCornerShape(16.dp))
                .clickable(enabled = !no) {
                    if (missed.isEmpty()) onFirst(i == q.line)
                    if (i == q.line) onFound() else { missed = missed + i; voice.say(if (missed.size < 2) "Good try! Look for the line that tells you: ${q.right}" else "The yellow line tells you. Read it and tap it.") }
                }.padding(horizontal = 14.dp, vertical = 12.dp),
            fontSize = 24.sp,
        )
    }
    if (missed.isNotEmpty()) MascotFeedback(again, thinking = true)
}

/** The story once more, in groups of words, so that it sounds like talking. Nobody marks it. */
@Composable
private fun ReadSmoothly(story: ShelfStory, voice: LessonVoice) {
    var open by rememberSaveable("${story.id} smooth") { mutableStateOf(false) }
    if (!open) { OutlinedButton(onClick = { open = true; voice.say("Read each group of words in one go, as if you are talking.") }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Read it like talking") }; return }
    val lines = story.aloud
    val all = remember(lines) { lines.flatten() }
    var now by remember(story) { mutableIntStateOf(-1) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Read each group of words in one go.", style = MaterialTheme.typography.titleMedium)
        if (voice.ready && voice.soundOn) OutlinedButton(onClick = { voice.sayInParts(all) { now = it } }) { Text("🔊 Listen first") }
        lines.forEachIndexed { row, groups ->
            val before = lines.take(row).sumOf { it.size }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                groups.forEachIndexed { i, g ->
                    val me = before + i
                    Text(g, Modifier.clip(RoundedCornerShape(12.dp)).background(if (me == now) Color(0xFFFFE082) else Color(0xFFE6F2FB)).clickable { now = -1; voice.say(g) }.padding(horizontal = 12.dp, vertical = 10.dp), fontSize = 24.sp)
                }
            }
        }
        Text("Now read it to someone.", style = MaterialTheme.typography.bodyLarge)
    }
}

private val STEPS = listOf("First", "Then", "At the end")

/** Three things that happened, mixed up. The child taps them from first to last. The story itself is hidden, but can be read again. */
@Composable
private fun OrderStory(id: String, story: ShelfStory, mixed: List<Int>, voice: LessonVoice, onDone: (Boolean) -> Unit, onNext: () -> Unit) {
    var done by rememberSaveable(id) { mutableIntStateOf(0) }
    var slips by rememberSaveable(id) { mutableIntStateOf(0) }
    var look by rememberSaveable(id) { mutableStateOf(false) }
    val all = story.order.size
    val art = remember(story) { StoryArt.of(story.show) }
    val ask = "Which part comes first in the story? Tap all three in order."
    val tryAgain = if (done == 0) "Good try! Think back. How did it begin?" else "Good try! What came next?"
    LaunchedEffect(id, voice.ready) { if (done == 0) voice.say(ask) }

    Text("Put the story in order", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    Text(ask, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    mixed.forEach { n ->
        val place = story.order.indexOf(n); val placed = place < done
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (placed) Color(0xFFDFF5DC) else Color.White).border(2.dp, if (placed) Color(0xFF2E7D32) else Color(0xFFE0D6C8), RoundedCornerShape(20.dp))
                .clickable(enabled = !placed) {
                    if (place == done) {
                        done++
                        if (done == all) { onDone(slips == 0); voice.say("That is the story! " + story.order.joinToString(" ") { story.lines[it] }) } else voice.say(story.lines[n])
                    } else { slips++; voice.say(tryAgain) }
                }.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            art[n]?.let { StoryStage(it, Modifier.width(116.dp).clearAndSetSemantics { }) }
            Column(Modifier.weight(1f)) {
                if (placed) Text("${place + 1}. ${STEPS[place]}", fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                Text(story.lines[n], fontSize = 20.sp)
            }
        }
    }
    if (done == all) {
        MascotFeedback("You put the story in order!", cheer = true)
        PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
    } else {
        if (slips > 0) MascotFeedback(tryAgain, thinking = true)
        if (look) Text(story.lines.joinToString("\n"), fontSize = 18.sp) else TextButton(onClick = { look = true }) { Text("Look at the story again") }
    }
}

/** Telling a story in one's own words. Nobody marks it and nothing is recorded: it is for the child and whoever listens. */
@Composable
private fun TellAgain(story: ShelfStory, voice: LessonVoice) {
    var open by rememberSaveable(story.id) { mutableStateOf(false) }
    if (!open) { OutlinedButton(onClick = { open = true; voice.say("Now you tell the story! Look at the pictures. What happened first? Then what? And at the end?") }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Now you tell the story") }; return }
    val art = remember(story) { StoryArt.of(story.show) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Tell it to someone in your own words.", style = MaterialTheme.typography.titleMedium)
        story.parts.forEachIndexed { i, n ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                art[n]?.let { StoryStage(it, Modifier.width(150.dp).clearAndSetSemantics { }) }
                Text("${STEPS[i]} ...", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
