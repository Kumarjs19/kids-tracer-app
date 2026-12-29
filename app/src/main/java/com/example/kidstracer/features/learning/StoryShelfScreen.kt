package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.ui.AnswerButton
import com.example.kidstracer.ui.LessonStageIndicator
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.enters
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
    val story = shelf?.stories?.firstOrNull { it.id == storyId }

    Column(
        Modifier.fillMaxSize().verticalScroll(remember(storyId, step) { ScrollState(0) }).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            if (story != null) LessonStageIndicator(listOf("Read") + story.questions.map { "Think" } + "Pictures", step, Modifier.weight(1f))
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
                        onHeard = { heard++ }, onFirst = { right -> answers += if (right) "r" else "n" },
                        onNext = {
                            voice.stopSpeaking()
                            if (step == story.questions.size) book.save(learner, shelf.after(book.of(learner), story, answers.map { it == 'r' }, heard > StoryShelf.WORDS_HEARD, System.currentTimeMillis()))
                            step++
                        },
                    )
                }
                else -> {
                    LaunchedEffect(storyId, voice.ready) { voice.say("You read ${story.title}! Now you can see the pictures.") }
                    MascotFeedback("You read \"${story.title}\"!", cheer = true)
                    StoryShow(remember(storyId) { StoryScene.of(story.lines, content.pictures + LetterTeams.pictures(content)) }, voice, content.sounds, story.show)
                    PrimaryActionButton("Another story", { storyId = pick(); seed++; answers = ""; heard = 0; step = 0 }, Modifier.fillMaxWidth())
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
private fun ShelfQuestionCard(id: String, q: ShelfQuestion, options: List<String>, story: ShelfStory, voice: LessonVoice, sounds: Map<String, List<String>>, onHeard: () -> Unit, onFirst: (Boolean) -> Unit, onNext: () -> Unit) {
    var wrong by rememberSaveable(id) { mutableStateOf(listOf<Int>()) }
    var solved by rememberSaveable(id) { mutableStateOf(false) }
    val right = options.indexOf(q.right)
    val lookAgain = if (q.kind == ReadingAsk.FIND) "Good try! Read the yellow line again. It tells you." else "Good try! Read the yellow line again and think about it."
    LaunchedEffect(id, voice.ready) { if (!solved) voice.say(q.ask) }

    StoryText(story.lines, if (wrong.isNotEmpty() || solved) q.line else -1, voice, sounds, onHeard)
    Text(q.ask, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    if (voice.ready && voice.soundOn) OutlinedButton(onClick = { voice.say(q.ask, slow = true) }) { Text("🔊 Say the question again") }
    fun pick(i: Int) {
        if (solved || i in wrong) return
        if (wrong.isEmpty()) onFirst(i == right)
        if (i == right) { solved = true; voice.say("Yes! ${q.because}") } else { wrong = wrong + i; voice.say(lookAgain) }
    }
    SpeakAnswer(id, remember(id) { Question(StepKind.READ, q.ask, "", options, right, "", "") }, voice, enabled = !solved, onPick = ::pick)
    options.forEachIndexed { i, o ->
        key(id, i) {
            AnswerButton(o, { pick(i) }, enabled = !solved && i !in wrong, right = solved && i == right, wrong = i in wrong)
        }
    }
    if (solved) {
        MascotFeedback(if (wrong.isEmpty()) "⭐ Yes! ${q.because}" else "✔ That's it! ${q.because}", cheer = true)
        PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
    } else if (wrong.isNotEmpty()) MascotFeedback(lookAgain, thinking = true)
}
